package app.homeplay.playback

import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import app.homeplay.data.Abs
import app.homeplay.data.AppScope
import app.homeplay.data.Downloads
import app.homeplay.data.WantToRead
import app.homeplay.data.RadioHistory
import app.homeplay.data.ListenLog
import app.homeplay.data.Navidrome
import app.homeplay.data.Net
import app.homeplay.data.Prefs
import app.homeplay.data.Radio
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Plays audio in the background, shows the media notification and lock screen controls,
 * and offers a browsable library to Android Auto.
 */
class PlaybackService : MediaLibraryService() {

    private var session: MediaLibrarySession? = null
    private lateinit var exo: ExoPlayer
    /** Whatever is playing right now: the phone's own player, or a Chromecast. */
    private lateinit var player: Player
    private var castPlayer: androidx.media3.cast.CastPlayer? = null
    private lateinit var listener: Player.Listener
    private lateinit var prefetcher: Prefetcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var deviceCallback: AudioDeviceCallback? = null
    private var pausedAt = 0L

    // Play reporting for music
    private var scrobbledId: String? = null
    private var nowPlayingSentFor: String? = null
    private var songStartedAt = 0L

    // Radio reconnects
    private var radioRetries = 0

    // ---------- Staying connected
    private var reconnectTries = 0
    private var waitingForNetwork = false
    private var stallStartedAt = 0L
    private var netCallback: android.net.ConnectivityManager.NetworkCallback? = null

    // Car and headphones
    private var pausedByDisconnect = false
    private var disconnectedAt = 0L
    private var userPausedAt = 0L

    // Listening log for stats
    private var logId: String? = null
    private var logItemId: String? = null
    private var logTickAt = 0L
    private var logPausedAt = 0L

    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(app.homeplay.data.PersonStorage(base))

    override fun onCreate() {
        super.onCreate()
        val cacheFactory = AppCache.dataSourceFactory(this)
        val normal = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, cacheFactory))
            .setLoadErrorHandlingPolicy(PatientRetries())
        // Live radio streams never end, so they skip the song cache.
        val live = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, OkHttpDataSource.Factory(Net.client)))
            .setLoadErrorHandlingPolicy(PatientRetries())

        exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(SplitSourceFactory(normal, live))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            // Pause the moment audio would switch from the car or headphones to the phone speaker.
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Keep up to 5 minutes of audio ready (at least 2), so short drops in signal are never heard.
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(120_000, 300_000, 2_500, 5_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        player = exo

        // A fixed audio session so the equaliser can attach before anything plays.
        val sessionId = Util.generateAudioSessionIdV21(this)
        exo.setAudioSessionId(sessionId)
        AudioFx.attach(sessionId)

        prefetcher = Prefetcher(exo, cacheFactory, scope)
        exo.addListener(prefetcher)
        listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                app.homeplay.data.EventLog.add((if (playWhenReady) "Play" else "Pause") + " (" + when (reason) {
                    Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "you, or the car or headphones"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "another app took over the sound"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "headphones or car disconnected"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "remote control"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "reached the end"
                    else -> "reason $reason"
                } + ")")
                if (!playWhenReady) {
                    userPausedAt = System.currentTimeMillis()
                    if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) markDisconnected()
                    LastQueue.save(this@PlaybackService, player)
                } else {
                    pausedByDisconnect = false
                    rewindAfterPause()
                    userPausedAt = 0L
                }
            }

            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_PLAYBACK_STATE_CHANGED))
                    updateWidget()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    endStretch()
                    logTick()
                    logPausedAt = System.currentTimeMillis()
                    saveProgress(finished = false)
                    pausedAt = System.currentTimeMillis()
                    syncSessionsSoon()
                } else {
                    startStretch()
                    maybeStartBedtimeTimer()
                    startFadeTicker()
                    logResume()
                    if (pausedAt > 0 && System.currentTimeMillis() - pausedAt > 30_000) catchUpWithServer()
                    reportNowPlaying()
                    radioRetries = 0
                }
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
                    app.homeplay.data.EventLog.add("Paused for a moment while another app speaks")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                noteStall(playbackState)
                if (playbackState == Player.STATE_READY) { reconnectTries = 0; waitingForNetwork = false }
                if (playbackState == Player.STATE_ENDED) {
                    saveProgress(finished = true)
                    player.currentMediaItem?.mediaMetadata?.extras?.takeIf { it.getString(Items.KIND) == "book" }?.getString(Items.ITEM)?.let(app.homeplay.ui.Finished::show)
                    removeFinishedDownload()
                    playUpNext()
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val ex = player.currentMediaItem?.mediaMetadata?.extras ?: return
                if (ex.getString(Items.KIND) != "radio") return
                val id = player.currentMediaItem?.mediaId?.removePrefix("radio:") ?: return
                // Stations send "Artist - Title" as the stream title.
                val text = mediaMetadata.title?.toString().orEmpty()
                RadioHistory.add(id, ex.getString(Items.STATION).orEmpty(), text)
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                val from = placeOf(oldPosition) ?: return
                val to = placeOf(newPosition)
                if (to?.first != from.first) { endStretch(from.second); return }
                if (reason != Player.DISCONTINUITY_REASON_SEEK) return
                val now = System.currentTimeMillis()
                endStretch(from.second)
                JumpLog.add(to.first, from.second, to.second, now)?.let { app.homeplay.data.PlaceHistory.jumped(it.key, it.from, it.to, now) }
                if (player.isPlaying) startStretch(to.first, to.second)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = applySmartShuffle(force = true)

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) applySmartShuffle(force = false)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                LastQueue.save(this@PlaybackService, player)
                topUpSongRadio()
                val prev = player.previousMediaItemIndex
                cameFromOtherAlbum = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    prev != androidx.media3.common.C.INDEX_UNSET && albumOf(prev) != mediaItem?.mediaMetadata?.albumTitle?.toString()
                applyAudioOptions()
                mediaItem?.mediaMetadata?.extras?.let { ex ->
                    if (ex.getString(Items.KIND) == "podcast") ex.getString(Items.EPISODE)?.let { app.homeplay.data.UpNext.remove(it) }
                }
                logTick()
                logId = null
                if (player.isPlaying) logResume()
                saveProgress(finished = false)
                songStartedAt = System.currentTimeMillis()
                scrobbledId = null
                reportNowPlaying()
                // Books keep your chosen speed; music and radio always play at normal speed.
                val kind = mediaItem?.mediaMetadata?.extras?.getString(Items.KIND)
                val itemId = mediaItem?.mediaMetadata?.extras?.getString(Items.ITEM)
                Playback.currentItemId = itemId
                if (kind == "book" && itemId != null) WantToRead.remove(itemId)
                val speed = if (kind == "book" || kind == "podcast") Prefs.speedFor(itemId, itemId?.let { Abs.details[it]?.narrator }) else 1f
                if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
            }

            override fun onPlayerError(error: PlaybackException) {
                app.homeplay.data.EventLog.add("Playback stopped: ${error.errorCodeName} ${error.cause?.javaClass?.simpleName.orEmpty()} ${error.message.orEmpty()}")
                reconnect(error)
            }
        }
        exo.addListener(listener)

        val bitmapLoader = DataSourceBitmapLoader(
            MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor()),
            OkHttpDataSource.Factory(Net.client),
        )
        session = MediaLibrarySession.Builder(this, BookButtons(exo), LibraryCallback())
            .setBitmapLoader(bitmapLoader)
            .build()
        setUpCasting()

        SleepTimer.init(this)
        SleepTimer.onFade = { applyAudioOptions() }
        SleepTimer.onEnd = { stoppedBySleep = true; player.pause() }
        SleepTimer.place = {
            player.currentMediaItem?.let { SleepTimer.Place(it.mediaMetadata.extras?.getString(Items.ITEM), position(it), player.playbackParameters.speed, player.isPlaying) }
        }

        WidgetButtons.live = { session?.player }
        watchAudioDevices()
        watchNetwork()

        scope.launch {
            while (isActive) {
                delay(5_000)
                applyAudioOptions()
                if (player.isPlaying) {
                    logTick()
                    checkScrobble()
                    // Written down every minute, so nothing is lost if Android closes Audium.
                    if (stretchKey != null && System.currentTimeMillis() - stretchTick > 60_000) { endStretch(); startStretch() }
                    if (System.currentTimeMillis() / 5_000 % 3 == 0L) saveProgress(finished = false)
                    if (System.currentTimeMillis() / 5_000 % 6 == 0L) updateWidget()
                }
            }
        }
    }

    /**
     * Second safety net next to the "becoming noisy" signal: if any Bluetooth, wired or USB
     * output disappears while we are playing, pause.
     */
    private fun watchAudioDevices() {
        val am = getSystemService(AudioManager::class.java)
        val cb = object : AudioDeviceCallback() {
            private var initialListSeen = false

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                val lostExternal = removedDevices.orEmpty().any { it.isSink && it.type in EXTERNAL_OUTPUTS }
                // While casting, the phone's own headphones coming and going doesn't matter.
                if (lostExternal && player === exo && player.playWhenReady) {
                    player.pause()
                    markDisconnected()
                }
            }

            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                // The first call just lists what's already connected; ignore it.
                if (!initialListSeen) { initialListSeen = true; return }
                val bluetooth = addedDevices.orEmpty().any { it.isSink && it.type in BLUETOOTH_OUTPUTS }
                if (!bluetooth || !pausedByDisconnect || !Prefs.autoResume || player !== exo) return
                if (player.playWhenReady || player.mediaItemCount == 0) return
                // Only carry on within 12 hours of the connection dropping.
                if (System.currentTimeMillis() - disconnectedAt > 12 * 3_600_000L) return
                scope.launch {
                    delay(2_000) // give the car a moment to switch its audio over
                    if (pausedByDisconnect && !player.playWhenReady) {
                        player.prepare()
                        player.play()
                    }
                }
            }
        }
        am.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        deviceCallback = cb
    }

    private fun updateWidget() {
        PlayerWidget.update(this, player, player.playWhenReady && player.playbackState != Player.STATE_ENDED)
    }

    // ---------- Podcast Up Next: when an episode ends, start the next one in the list

    private fun playUpNext() {
        val kind = player.currentMediaItem?.mediaMetadata?.extras?.getString(Items.KIND)
        if (kind != "podcast") return
        val next = app.homeplay.data.UpNext.pop() ?: return
        scope.launch {
            val plan = runCatching { Playback.resumePlan(this@PlaybackService, next.itemId, next.episodeId) }.getOrNull() ?: return@launch
            player.setMediaItems(plan.items, plan.index, plan.positionMs)
            player.setPlaybackSpeed(plan.speed)
            player.prepare()
            player.play()
        }
    }

    // ---------- Skip silence, voice boost, volume levelling and the sleep timer fade

    private fun applyAudioOptions() {
        val ex = player.currentMediaItem?.mediaMetadata?.extras
        val kind = ex?.getString(Items.KIND)
        val spoken = kind == "book" || kind == "podcast"
        if (exo.skipSilenceEnabled != (spoken && Prefs.skipSilence)) exo.skipSilenceEnabled = spoken && Prefs.skipSilence
        AudioFx.voiceBoost(spoken && Prefs.voiceBoost && player === exo)
        var level = 1f
        if (kind == "music" && Prefs.volumeLevelling) {
            val track = ex.getDouble(Items.TRACK_GAIN, Double.NaN)
            val album = ex.getDouble(Items.ALBUM_GAIN, Double.NaN)
            // Album gain keeps an album's quiet and loud songs as the artist meant; track gain suits shuffle.
            val gain = if (!player.shuffleModeEnabled && !album.isNaN()) album else track
            // Turns loud modern masters down towards older, quieter ones (it can't go above full volume).
            if (!gain.isNaN()) level = Math.pow(10.0, (gain + 6.0) / 20.0).toFloat().coerceIn(0.1f, 1f)
        }
        val v = level * SleepTimer.fade * transitionFade
        if (player.volume != v) player.volume = v
    }

    // Fade between songs: out over the last 4 seconds and in over the first 2, unless the next song is from the same album.
    private var transitionFade = 1f
    private var cameFromOtherAlbum = false
    private var fadeJob: kotlinx.coroutines.Job? = null

    private fun albumOf(i: Int): String? =
        if (i in 0 until player.mediaItemCount) player.getMediaItemAt(i).mediaMetadata.albumTitle?.toString() else null

    private fun startFadeTicker() {
        if (fadeJob?.isActive == true) return
        fadeJob = scope.launch {
            while (true) {
                val ex = player.currentMediaItem?.mediaMetadata?.extras
                val on = Prefs.smoothTransitions && ex?.getString(Items.KIND) == "music" && player.isPlaying
                var f = 1f
                if (on) {
                    val pos = player.currentPosition
                    val left = player.duration - pos
                    val next = player.nextMediaItemIndex
                    val here = albumOf(player.currentMediaItemIndex)
                    if (next != androidx.media3.common.C.INDEX_UNSET && albumOf(next) != here && player.duration > 0 && left < 4_000) {
                        f = (left / 4_000f).coerceIn(0.15f, 1f)
                    }
                    if (cameFromOtherAlbum && pos < 2_000) f = minOf(f, (pos / 2_000f).coerceIn(0.15f, 1f))
                }
                if (f != transitionFade) {
                    transitionFade = f
                    applyAudioOptions()
                }
                if (!player.isPlaying) break
                kotlinx.coroutines.delay(if (on) 100 else 1_000)
            }
            if (transitionFade != 1f) { transitionFade = 1f; applyAudioOptions() }
        }
    }

    private fun maybeStartBedtimeTimer() {
        if (!Prefs.bedtimeTimer || SleepTimer.endsAt > 0) return
        val hour = java.time.LocalTime.now().hour
        if (hour >= 22 || hour < 5) SleepTimer.start(Prefs.bedtimeMinutes.toDouble())
    }

    // ---------- Radio from a song: keep adding similar songs as the queue runs low

    private var toppingUp = false

    private fun topUpSongRadio() {
        val ex = player.currentMediaItem?.mediaMetadata?.extras ?: return
        if (!ex.getBoolean(Items.SONG_RADIO) || toppingUp) return
        if (player.mediaItemCount - player.currentMediaItemIndex > 5) return
        val songId = ex.getString(Items.SONG) ?: return
        val queued = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).mediaMetadata.extras?.getString(Items.SONG) }.toSet()
        toppingUp = true
        scope.launch {
            try {
                val seed = app.homeplay.data.Navidrome.song(songId) ?: return@launch
                val more = app.homeplay.data.Mixes.songRadio(seed, queued, 30)
                if (more.isNotEmpty()) player.addMediaItems(more.map { Playback.songItem(it, radio = true) })
            } catch (e: Exception) {
                // No signal: try again at the next song.
            } finally {
                toppingUp = false
            }
        }
    }

    // ---------- Casting to a Chromecast, Google speaker or TV

    private fun setUpCasting() {
        runCatching {
            com.google.android.gms.cast.framework.CastContext.getSharedInstance(this, java.util.concurrent.Executors.newSingleThreadExecutor())
                .addOnSuccessListener(androidx.core.content.ContextCompat.getMainExecutor(this)) { cast ->
                    val cp = androidx.media3.cast.CastPlayer(cast, CastConverter())
                    cp.addListener(listener)
                    cp.setSessionAvailabilityListener(object : androidx.media3.cast.SessionAvailabilityListener {
                        override fun onCastSessionAvailable() = switchTo(cp)
                        override fun onCastSessionUnavailable() = switchTo(exo)
                    })
                    castPlayer = cp
                    if (cp.isCastSessionAvailable) switchTo(cp)
                }
        }
    }

    /** Moves the queue, position and play state from one player to the other. */
    private fun switchTo(target: Player) {
        val from = player
        if (from === target) return
        logTick()
        saveProgress(finished = false)
        val items = (0 until from.mediaItemCount).map { from.getMediaItemAt(it) }
        val index = from.currentMediaItemIndex
        val position = from.currentPosition.coerceAtLeast(0L)
        val playing = from.playWhenReady
        val speed = from.playbackParameters.speed
        from.stop()
        player = target
        session?.player = BookButtons(target)
        if (items.isNotEmpty()) {
            target.setMediaItems(items, index.coerceIn(0, items.lastIndex), position)
            target.setPlaybackSpeed(speed)
            target.prepare()
            target.playWhenReady = playing
        }
    }

    // ---------- Smart shuffle

    private var shuffledFor = ""

    private fun applySmartShuffle(force: Boolean) {
        if (!player.shuffleModeEnabled || !Prefs.smartShuffle || player.mediaItemCount < 3) return
        val kind = player.currentMediaItem?.mediaMetadata?.extras?.getString(Items.KIND)
        if (kind != "music") return
        val signature = "${player.mediaItemCount}:${player.getMediaItemAt(0).mediaId}:${player.getMediaItemAt(player.mediaItemCount - 1).mediaId}"
        if (!force && signature == shuffledFor) return
        shuffledFor = signature
        val order = SmartShuffle.order(SmartShuffle.artistsOf(player), player.currentMediaItemIndex)
        (player as? ExoPlayer)?.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(order, System.nanoTime()))
    }

    // ---------- Tidy up downloads once played

    private fun removeFinishedDownload() {
        val item = player.currentMediaItem ?: return
        val ex = item.mediaMetadata.extras ?: return
        val itemId = ex.getString(Items.ITEM) ?: return
        val kind = ex.getString(Items.KIND)
        val ctx = this
        scope.launch {
            delay(3_000)
            if (kind == "podcast" && Prefs.autoDeleteEpisodes) {
                val path = item.localConfiguration?.uri?.takeIf { it.scheme == "file" }?.path ?: return@launch
                val f = java.io.File(path)
                Downloads.deleteFile(ctx, itemId, f.nameWithoutExtension, f.extension)
            } else if (kind == "book" && Prefs.autoDeleteBooks) {
                Downloads.deleteItem(ctx, itemId)
            }
        }
    }

    private fun markDisconnected() {
        pausedByDisconnect = true
        disconnectedAt = System.currentTimeMillis()
    }

    /**
     * Books and podcasts: go back a little after a pause so you don't lose the thread.
     * Under a minute: nothing. Up to 10 minutes: 5 seconds. Up to an hour: 15 seconds. Longer: 30 seconds.
     */
    private fun rewindAfterPause() {
        if (!Prefs.smartRewind || userPausedAt <= 0) return
        val kind = player.currentMediaItem?.mediaMetadata?.extras?.getString(Items.KIND)
        if (kind != "book" && kind != "podcast") return
        val paused = System.currentTimeMillis() - userPausedAt
        val back = when {
            paused < 60_000 -> return
            paused < 10 * 60_000 -> 5_000L
            paused < 60 * 60_000 -> 15_000L
            else -> 30_000L
        }
        JumpLog.quiet()
        player.seekTo((player.currentPosition - back).coerceAtLeast(0L))
    }

    // ---------- Listening log

    // Stretches listened to, for finding your place again
    private var stretchKey: String? = null
    private var stretchFrom = 0.0
    private var stretchAt = 0L
    private var stoppedBySleep = false
    private var stretchTick = 0L

    /** Which book or episode, and how many seconds into the whole of it. Null for music and radio. */
    private fun placeOf(p: Player.PositionInfo): Pair<String, Double>? {
        val ex = p.mediaItem?.mediaMetadata?.extras ?: return null
        val kind = ex.getString(Items.KIND)
        if (kind != "book" && kind != "podcast") return null
        val key = Abs.progressKey(ex.getString(Items.ITEM) ?: return null, ex.getString(Items.EPISODE))
        return key to ex.getDouble(Items.OFFSET) + p.positionMs / 1000.0
    }

    private fun startStretch() {
        val item = player.currentMediaItem ?: return
        val ex = item.mediaMetadata.extras
        val kind = ex?.getString(Items.KIND)
        if (kind != "book" && kind != "podcast") return
        startStretch(Abs.progressKey(ex.getString(Items.ITEM) ?: return, ex.getString(Items.EPISODE)), position(item))
    }

    private fun startStretch(key: String, at: Double) {
        stretchKey = key; stretchFrom = at; stretchAt = System.currentTimeMillis(); stretchTick = stretchAt
        stoppedBySleep = false
    }

    /** Notes the stretch just heard. */
    private fun endStretch(at: Double? = null) {
        val key = stretchKey ?: return
        stretchKey = null
        val now = System.currentTimeMillis()
        val end = at ?: player.currentMediaItem?.takeIf {
            val ex = it.mediaMetadata.extras
            ex?.getString(Items.ITEM)?.let { id -> Abs.progressKey(id, ex.getString(Items.EPISODE)) } == key
        }?.let(::position) ?: return
        app.homeplay.data.PlaceHistory.played(key, stretchFrom, end, stretchAt, now, stoppedBySleep)
        stoppedBySleep = false
    }

    /** Seconds into the whole book or episode (or the song) right now. */
    private fun position(item: MediaItem): Double {
        val ex = item.mediaMetadata.extras
        return (ex?.getDouble(Items.OFFSET) ?: 0.0) + player.currentPosition / 1000.0
    }

    /** Starts (or carries on) a listening record when playback starts. */
    private fun logResume() {
        val item = player.currentMediaItem ?: return
        val now = System.currentTimeMillis()
        val ex = item.mediaMetadata.extras
        val kind = ex?.getString(Items.KIND) ?: "music"
        val itemKey = item.mediaId
        // Same thing after a short pause: carry on the same record.
        if (logId != null && logItemId == itemKey && now - logPausedAt < 10 * 60_000) {
            logTickAt = now
            return
        }
        val md = item.mediaMetadata
        val itemId = ex?.getString(Items.ITEM)
        val detail = itemId?.let { Abs.details[it] }
        logId = when (kind) {
            "book" -> ListenLog.start(
                "book", itemId.orEmpty(), "", md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(),
                detail?.item?.series?.substringBefore(" #").orEmpty(), detail?.genres.orEmpty(), detail?.narrator.orEmpty(),
                position(item), ex?.getDouble(Items.TOTAL) ?: 0.0,
            )
            "podcast" -> ListenLog.start(
                "podcast", itemId.orEmpty(), ex?.getString(Items.EPISODE).orEmpty(), md.title?.toString().orEmpty(),
                md.artist?.toString().orEmpty(), md.artist?.toString().orEmpty(), detail?.genres.orEmpty(), "",
                position(item), ex?.getDouble(Items.TOTAL) ?: 0.0,
            )
            "radio" -> ListenLog.start(
                "radio", item.mediaId.removePrefix("radio:"), "", ex?.getString(Items.STATION).orEmpty(),
                ex?.getString(Items.STATION).orEmpty(), "", emptyList(), "", 0.0, 0.0,
            )
            else -> ListenLog.start(
                "music", ex?.getString(Items.SONG).orEmpty(), "", md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(),
                md.albumTitle?.toString().orEmpty(), listOfNotNull(ex?.getString(Items.GENRE)?.takeIf { it.isNotBlank() }), "",
                0.0, (ex?.getInt(Items.DURATION) ?: 0).toDouble(),
            )
        }
        logItemId = itemKey
        logTickAt = now
    }

    /** Adds the time listened since the last check to the current record. */
    private fun logTick() {
        val id = logId ?: return
        val item = player.currentMediaItem ?: return
        val now = System.currentTimeMillis()
        val secs = (now - logTickAt) / 1000.0
        logTickAt = now
        if (secs <= 0 || secs > 120) return
        ListenLog.addTime(id, secs, position(item))
    }

    private var lastSessionSync = 0L

    private fun syncSessionsSoon() {
        if (!Prefs.absConfigured) return
        val now = System.currentTimeMillis()
        if (now - lastSessionSync < 5 * 60_000) return
        lastSessionSync = now
        AppScope.launch {
            delay(65_000) // let the record settle first
            runCatching { Abs.syncSessions(this@PlaybackService) }
        }
    }

    /** Saves the book/podcast position on the phone and sends it to Audiobookshelf. */
    private fun saveProgress(finished: Boolean) {
        val item = player.currentMediaItem ?: return
        val extras = item.mediaMetadata.extras ?: return
        val kind = extras.getString(Items.KIND) ?: return
        if (kind != "book" && kind != "podcast") return
        val itemId = extras.getString(Items.ITEM) ?: return
        val episodeId = extras.getString(Items.EPISODE)
        val total = extras.getDouble(Items.TOTAL)
        val position = if (finished) total else extras.getDouble(Items.OFFSET) + player.currentPosition / 1000.0
        Prefs.saveLocalPosition(Abs.progressKey(itemId, episodeId), position)
        AppScope.launch {
            runCatching { Abs.pushProgressBlocking(itemId, episodeId, position, total, finished) }
        }
    }

    // ---------- Play reports to Navidrome (and on to Last.fm or ListenBrainz)

    private fun currentSongId(): String? {
        val ex = player.currentMediaItem?.mediaMetadata?.extras ?: return null
        return if (ex.getString(Items.KIND) == "music") ex.getString(Items.SONG) else null
    }

    private fun reportNowPlaying() {
        val id = currentSongId() ?: return
        if (nowPlayingSentFor == id) return
        nowPlayingSentFor = id
        AppScope.launch { runCatching { Navidrome.scrobbleBlocking(id, false, System.currentTimeMillis()) } }
    }

    /** Counts a play once half the song (or 4 minutes) has been heard, as Last.fm does. */
    private fun checkScrobble() {
        val id = currentSongId() ?: return
        if (scrobbledId == id) return
        val durMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (durMs < 30_000) return
        val threshold = minOf(durMs / 2, 240_000L)
        if (player.currentPosition < threshold) return
        scrobbledId = id
        val time = songStartedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
        AppScope.launch {
            val pending = Prefs.pendingScrobbles + "$id|$time"
            val left = pending.filterNot { entry ->
                val (sid, t) = entry.split("|").let { it[0] to (it.getOrNull(1)?.toLongOrNull() ?: 0L) }
                runCatching { Navidrome.scrobbleBlocking(sid, true, t) }.isSuccess
            }
            Prefs.pendingScrobbles = left
        }
    }

    /**
     * After a pause, check whether this book was listened to somewhere else (another app or
     * the Audiobookshelf website) since. If so, jump to that newer point.
     */
    private fun catchUpWithServer() {
        val extras = player.currentMediaItem?.mediaMetadata?.extras ?: return
        val kind = extras.getString(Items.KIND)
        if (kind != "book" && kind != "podcast") return
        val itemId = extras.getString(Items.ITEM) ?: return
        val episodeId = extras.getString(Items.EPISODE)
        val key = Abs.progressKey(itemId, episodeId)
        val localSavedAt = Prefs.localPosition(key)?.second ?: 0L
        scope.launch {
            val server = runCatching { Abs.progress(itemId, episodeId) }.getOrNull() ?: return@launch
            if (server.isFinished || server.lastUpdate <= localSavedAt + 5_000) return@launch
            val current = player.currentMediaItem?.mediaMetadata?.extras ?: return@launch
            if (current.getString(Items.ITEM) != itemId) return@launch
            val here = current.getDouble(Items.OFFSET) + player.currentPosition / 1000.0
            if (kotlin.math.abs(server.currentTime - here) > 5) {
                Playback.seekBook(player, server.currentTime)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    /**
     * Something went wrong while playing. If it looks like a lost connection, carry on from the
     * same spot: straight away when the phone's connection comes back, or else after a short wait,
     * for up to about 10 minutes.
     */
    private fun reconnect(error: PlaybackException) {
        if (!player.playWhenReady || player.mediaItemCount == 0) return
        val network = error.errorCode in 2000..2999
        val kind = player.currentMediaItem?.mediaMetadata?.extras?.getString(Items.KIND)
        if (!network && kind != "radio") return
        if (reconnectTries >= 12) {
            app.homeplay.data.EventLog.add("Gave up reconnecting after $reconnectTries tries")
            return
        }
        reconnectTries++
        waitingForNetwork = true
        val wait = listOf(2, 5, 10, 15, 30, 30, 60, 60, 90, 90, 120, 120)[reconnectTries - 1] * 1000L
        app.homeplay.data.EventLog.add("Reconnecting in ${wait / 1000}s (try $reconnectTries)")
        scope.launch {
            delay(wait)
            retryNow("timer")
        }
    }

    private fun retryNow(why: String) {
        if (!waitingForNetwork || !player.playWhenReady || player.playbackState != Player.STATE_IDLE) return
        app.homeplay.data.EventLog.add("Trying again ($why)")
        player.prepare()
    }

    /** Notes when audio stops arriving, and how long it took to come back. */
    private fun noteStall(state: Int) {
        val now = System.currentTimeMillis()
        if (state == Player.STATE_BUFFERING && player.playWhenReady) {
            if (stallStartedAt == 0L) {
                stallStartedAt = now
                scope.launch {
                    delay(5_000)
                    if (stallStartedAt != 0L && player.playbackState == Player.STATE_BUFFERING)
                        app.homeplay.data.EventLog.add("Waiting for audio from the server (no data for 5s)")
                }
            }
        } else if (stallStartedAt != 0L) {
            val secs = (now - stallStartedAt) / 1000
            if (secs >= 5) app.homeplay.data.EventLog.add("Audio flowing again after ${secs}s")
            stallStartedAt = 0L
        }
    }

    /** Watches the phone's connection, so a dropped stream picks up the moment it comes back. */
    private fun watchNetwork() {
        val cm = getSystemService(android.net.ConnectivityManager::class.java) ?: return
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                scope.launch {
                    app.homeplay.data.EventLog.add("Connection available")
                    delay(1_500) // give Tailscale a moment to reconnect
                    retryNow("connection back")
                }
            }
            override fun onLost(network: android.net.Network) {
                scope.launch { app.homeplay.data.EventLog.add("Connection lost") }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { netCallback = cb }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        if (::exo.isInitialized) {
            endStretch()
            logTick()
            saveProgress(finished = false)
            PlayerWidget.update(this, player, playing = false)
        }
        WidgetButtons.live = null
        SleepTimer.start(0.0)
        SleepTimer.place = { null }
        deviceCallback?.let { getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(it) }
        if (::prefetcher.isInitialized) prefetcher.cancel()
        AudioFx.release()
        scope.cancel()
        session?.run {
            castPlayer?.setSessionAvailabilityListener(null)
            castPlayer?.release()
            exo.release()
            release()
        }
        session = null
        netCallback?.let { runCatching { getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        super.onDestroy()
    }

    /** Puts back each item's link, which is lost on the way in from the app or the car. */
    private fun restore(item: MediaItem): MediaItem {
        val uri = item.requestMetadata.mediaUri ?: return item
        val b = item.buildUpon().setUri(uri)
        val ex = item.mediaMetadata.extras
        if (ex?.getString(Items.KIND) == "radio") {
            if (ex.getBoolean(Items.HLS) || uri.toString().contains(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        } else {
            b.setCustomCacheKey(item.mediaId)
        }
        return b.build()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            if (mediaItems.all { it.requestMetadata.mediaUri != null }) {
                return Futures.immediateFuture(mediaItems.map(::restore).toMutableList())
            }
            // Picked in Android Auto: work out what to play from the id.
            return scope.future {
                mediaItems.flatMap { item ->
                    item.requestMetadata.mediaUri?.let { listOf(restore(item)) }
                        ?: runCatching { CarLibrary.plan(this@PlaybackService, item.mediaId)?.items }.getOrNull().orEmpty().map(::restore)
                }.toMutableList()
            }
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (mediaItems.all { it.requestMetadata.mediaUri != null }) {
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(mediaItems.map(::restore), startIndex, startPositionMs)
                )
            }
            // A single pick from the car: expand it to the whole album, playlist or book.
            return scope.future {
                val id = mediaItems.getOrNull(startIndex.coerceAtLeast(0))?.mediaId ?: mediaItems.first().mediaId
                val plan = CarLibrary.plan(this@PlaybackService, id)
                    ?: throw IllegalStateException("Nothing to play")
                MediaSession.MediaItemsWithStartPosition(plan.items.map(::restore), plan.index, plan.positionMs)
            }
        }

        /** Something (usually the car) pressed play while Audium was closed: carry on from last time. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val saved = LastQueue.load(this@PlaybackService)
                ?: return Futures.immediateFailedFuture(IllegalStateException("Nothing played yet"))
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(saved.items.map(::restore), saved.index, saved.positionMs)
            )
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(CarLibrary.folder(CarLibrary.ROOT, "Audium"), params))

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(CarLibrary.folder(mediaId, mediaId), null))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val all = runCatching { CarLibrary.children(this@PlaybackService, parentId) }.getOrDefault(emptyList())
            val from = (page * pageSize).coerceAtMost(all.size)
            val to = (from + pageSize).coerceAtMost(all.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
        }
    }

    companion object {
        private val BLUETOOTH_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            26, // TYPE_BLE_HEADSET
            27, // TYPE_BLE_SPEAKER
        )

        private val EXTERNAL_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            26, // TYPE_BLE_HEADSET
            27, // TYPE_BLE_SPEAKER
            30, // TYPE_BLE_BROADCAST
        )
    }
}

/** Sends live radio to a source without the song cache, and everything else through it. */
private class SplitSourceFactory(
    private val normal: MediaSource.Factory,
    private val live: MediaSource.Factory,
) : MediaSource.Factory {
    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory {
        normal.setDrmSessionManagerProvider(provider); live.setDrmSessionManagerProvider(provider); return this
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory {
        normal.setLoadErrorHandlingPolicy(policy); live.setLoadErrorHandlingPolicy(policy); return this
    }

    override fun getSupportedTypes(): IntArray = live.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource =
        if (mediaItem.mediaId.startsWith("radio:")) live.createMediaSource(mediaItem) else normal.createMediaSource(mediaItem)
}

/**
 * Keeps trying to fetch audio for about two minutes when the connection drops, instead of
 * giving up after a few seconds. Errors that won't fix themselves (like a missing file) still stop straight away.
 */
private class PatientRetries : androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy() {
    override fun getMinimumLoadableRetryCount(dataType: Int) = 20

    override fun getRetryDelayMsFor(info: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val base = super.getRetryDelayMsFor(info)
        if (base == C.TIME_UNSET) return base
        return minOf(1_000L * info.errorCount, 8_000L)
    }
}
