package app.homeplay.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.homeplay.data.Abs
import app.homeplay.data.AbsDetail
import app.homeplay.data.AbsEpisode
import app.homeplay.data.Downloads
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.data.ServerProgress
import app.homeplay.data.Song
import app.homeplay.data.Station
import app.homeplay.data.PinnedMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The app's remote control for the background player. */
object Playback {
    var controller by mutableStateOf<MediaController?>(null)
        private set

    /** The book or podcast playing now, if any (read from any thread). */
    @Volatile var currentItemId: String? = null

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun connect(context: Context) {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({ controller = runCatching { future.get() }.getOrNull() }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        controller?.release()
        controller = null
    }

    /** A ready-to-play queue: what to play, where to start and at what speed. */
    data class Plan(val items: List<MediaItem>, val index: Int, val positionMs: Long, val speed: Float)

    private fun queue(plan: Plan?, shuffle: Boolean = false) {
        val c = controller ?: return
        if (plan == null || plan.items.isEmpty()) return
        c.setShuffleModeEnabled(shuffle)
        c.setMediaItems(plan.items, plan.index.coerceIn(0, plan.items.lastIndex), plan.positionMs)
        c.setPlaybackSpeed(plan.speed)
        c.prepare()
        c.play()
    }

    // ---------- Music

    fun songItem(s: Song, radio: Boolean = false): MediaItem {
        val local = PinnedMusic.isOnPhone(Prefs.app, s.id)
        return Items.build(
            mediaId = "nd:${s.id}",
            uri = if (local) Uri.fromFile(PinnedMusic.file(Prefs.app, s.id)) else Uri.parse(Navidrome.streamUrl(s.id)),
            title = s.title,
            artist = s.artist,
            album = s.album,
            artwork = Navidrome.coverUrl(s.coverArt),
            extras = bundleOf(
                Items.KIND to "music",
                Items.SONG to s.id,
                Items.STARRED to s.starred,
                Items.DURATION to s.duration,
                Items.GENRE to s.genre,
                Items.SONG_RADIO to radio,
                Items.TRACK_GAIN to s.trackGain,
                Items.ALBUM_GAIN to s.albumGain,
            ),
        )
    }

    fun songsPlan(songs: List<Song>, index: Int) = Plan(songs.map(::songItem), index, 0L, 1f)

    fun playSongs(songs: List<Song>, index: Int, shuffle: Boolean = false) = queue(songsPlan(songs, index), shuffle)

    /** Shown when someone queues a song while a book, podcast or station is on. */
    const val NOT_MUSIC = "Start some music first, then line songs up"

    /** Songs can't be slotted into a book, podcast or station: they'd land between its chapters. */
    private fun musicIsOn(c: Player) = (c.currentMediaItem?.mediaMetadata?.extras?.getString(Items.KIND) ?: "music") == "music"

    fun playNext(song: Song) = playNext(listOf(song))
    fun addToQueue(song: Song) = addToQueue(listOf(song))

    /** Puts [songs] straight after the current one. False if music isn't what's playing. */
    fun playNext(songs: List<Song>): Boolean {
        val c = controller ?: return false
        if (c.mediaItemCount == 0) { playSongs(songs, 0); return true }
        if (!musicIsOn(c)) return false
        c.addMediaItems(c.currentMediaItemIndex + 1, songs.map(::songItem))
        return true
    }

    fun addToQueue(songs: List<Song>): Boolean {
        val c = controller ?: return false
        if (c.mediaItemCount == 0) { playSongs(songs, 0); return true }
        if (!musicIsOn(c)) return false
        c.addMediaItems(songs.map(::songItem))
        return true
    }

    /** Plays [seed] and then a long, self-refilling queue of similar songs from your library. */
    fun startSongRadio(seed: Song) {
        mainScope.launch {
            val more = runCatching { app.homeplay.data.Mixes.songRadio(seed) }.getOrDefault(emptyList())
            val items = (listOf(seed) + more).map { songItem(it, radio = true) }
            queue(Plan(items, 0, 0L, 1f))
        }
    }

    // ---------- Radio

    fun stationItem(s: Station): MediaItem = Items.build(
        mediaId = "radio:${s.id}",
        uri = Uri.parse(s.url),
        title = null, // filled in with the song name the station sends, when it sends one
        artist = s.name,
        album = null,
        artwork = s.logo.ifEmpty { null },
        extras = bundleOf(Items.KIND to "radio", Items.HLS to s.hls, Items.STATION to s.name),
    )

    fun playStation(s: Station) {
        Prefs.lastStation = org.json.JSONObject().put("id", s.id).put("name", s.name).put("url", s.url).put("logo", s.logo)
            .put("tags", s.tags).put("country", s.country).put("hls", s.hls).toString()
        queue(Plan(listOf(stationItem(s)), 0, 0L, 1f))
    }

    fun lastStation(): Station? = runCatching {
        val o = org.json.JSONObject(Prefs.lastStation)
        Station(o.getString("id"), o.getString("name"), o.getString("url"), o.optString("logo"), o.optString("tags"), o.optString("country"), o.optBoolean("hls"))
    }.getOrNull()

    /** Carries on with whatever was playing last, from where it stopped. */
    fun resumeLast(context: Context): Boolean {
        val c = controller ?: return false
        if (c.mediaItemCount > 0) { c.play(); return true }
        val saved = app.homeplay.playback.LastQueue.load(context) ?: return false
        queue(Plan(saved.items, saved.index, saved.positionMs, 1f))
        return true
    }

    // ---------- Books and podcasts

    /** Where to resume: whichever of the phone's or the server's position is newer. */
    fun resumePosition(key: String, server: ServerProgress?): Double {
        val local = Prefs.localPosition(key)
        val pos = when {
            server == null -> local?.first ?: 0.0
            local == null -> if (server.isFinished) 0.0 else server.currentTime
            local.second > server.lastUpdate -> local.first
            server.isFinished -> 0.0
            else -> server.currentTime
        }
        return pos.coerceAtLeast(0.0)
    }

    fun bookPlan(context: Context, d: AbsDetail, startSeconds: Double): Plan? {
        if (d.tracks.isEmpty()) return null
        val id = d.item.id
        Abs.details[id] = d
        val items = d.tracks.map { t ->
            val uri = if (Downloads.isOnPhone(context, id, t.ino, t.ext)) Uri.fromFile(Downloads.file(context, id, t.ino, t.ext))
            else Uri.parse(Abs.fileUrl(id, t.ino))
            Items.build(
                mediaId = "abs:$id:${t.ino}",
                uri = uri,
                title = d.item.title,
                artist = d.item.author,
                album = null,
                artwork = Abs.coverUrl(id),
                extras = bundleOf(
                    Items.KIND to "book",
                    Items.ITEM to id,
                    Items.OFFSET to t.startOffset,
                    Items.TOTAL to d.item.duration,
                ),
            )
        }
        val start = if (d.item.duration > 0 && startSeconds >= d.item.duration - 1) 0.0 else startSeconds
        val index = d.tracks.indexOfLast { it.startOffset <= start + 0.5 }.coerceAtLeast(0)
        val offsetMs = ((start - d.tracks[index].startOffset) * 1000).toLong().coerceAtLeast(0L)
        return Plan(items, index, offsetMs, Prefs.speedFor(d.item.id, d.narrator))
    }

    fun playBook(context: Context, d: AbsDetail, startSeconds: Double) = queue(bookPlan(context, d, startSeconds))

    fun episodePlan(context: Context, d: AbsDetail, ep: AbsEpisode, startSeconds: Double): Plan {
        val id = d.item.id
        val uri = if (Downloads.isOnPhone(context, id, ep.ino, ep.ext)) Uri.fromFile(Downloads.file(context, id, ep.ino, ep.ext))
        else Uri.parse(Abs.fileUrl(id, ep.ino))
        val item = Items.build(
            mediaId = "absp:$id:${ep.id}",
            uri = uri,
            title = ep.title,
            artist = d.item.title,
            album = null,
            artwork = Abs.coverUrl(id),
            extras = bundleOf(
                Items.KIND to "podcast",
                Items.ITEM to id,
                Items.EPISODE to ep.id,
                Items.OFFSET to 0.0,
                Items.TOTAL to ep.duration,
            ),
        )
        val start = if (ep.duration > 0 && startSeconds >= ep.duration - 1) 0.0 else startSeconds
        return Plan(listOf(item), 0, (start * 1000).toLong(), Prefs.speedFor(d.item.id, null))
    }

    fun playEpisode(context: Context, d: AbsDetail, ep: AbsEpisode, startSeconds: Double) =
        queue(episodePlan(context, d, ep, startSeconds))

    /** Works out where you left off (on any device) in a book or episode. */
    suspend fun resumePlan(context: Context, itemId: String, episodeId: String? = null): Plan? {
        val d = Abs.detail(context, itemId)
        val server = runCatching { Abs.progress(itemId, episodeId) }.getOrNull()
        val pos = resumePosition(Abs.progressKey(itemId, episodeId), server)
        return if (episodeId == null) {
            bookPlan(context, d, pos)
        } else {
            val ep = d.episodes.firstOrNull { it.id == episodeId } ?: return null
            episodePlan(context, d, ep, pos)
        }
    }

    /** Loads a book or podcast episode and starts it from wherever you left off. */
    suspend fun resume(context: Context, itemId: String, episodeId: String? = null) =
        queue(resumePlan(context, itemId, episodeId))

    /** Jumps to a point in the whole book, across however many files it has. */
    fun seekBook(seconds: Double) {
        val c = controller ?: return
        seekBook(c, seconds)
    }

    fun seekBook(p: Player, seconds: Double) {
        var target = 0
        for (i in 0 until p.mediaItemCount) {
            val off = p.getMediaItemAt(i).mediaMetadata.extras?.getDouble(Items.OFFSET) ?: 0.0
            if (off <= seconds + 0.01) target = i
        }
        val off = p.getMediaItemAt(target).mediaMetadata.extras?.getDouble(Items.OFFSET) ?: 0.0
        p.seekTo(target, ((seconds - off) * 1000).toLong().coerceAtLeast(0L))
    }

    // ---------- Sleep timer ----------

    /** When the sleep timer will pause playback (epoch millis), or 0 when off. */
    val sleepAt: Long get() = SleepTimer.endsAt

    fun setSleepTimer(minutes: Double) = SleepTimer.start(minutes)

    /** Takes you back to where you were before the last jump. */
    fun undoJump(p: Player, jump: JumpLog.Jump) {
        JumpLog.clear()
        JumpLog.quiet()
        seekBook(p, jump.from)
    }
}
