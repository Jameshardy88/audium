package app.homeplay.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import app.homeplay.data.Lyrics
import app.homeplay.data.LyricsSource
import app.homeplay.data.Navidrome
import kotlinx.coroutines.launch
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import app.homeplay.data.Abs
import app.homeplay.data.AbsChapter
import app.homeplay.data.Prefs
import app.homeplay.playback.Items
import app.homeplay.playback.Playback
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/** A snapshot of what the player is doing, refreshed a few times a second for the screen. */
data class Snap(
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val art: String?,
    val playWhenReady: Boolean,
    val buffering: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val kind: String,
    val itemId: String?,
    val speed: Float,
    val shuffle: Boolean,
    val repeat: Int,
    val hasNext: Boolean,
    val hasPrevious: Boolean,
    val bookOffset: Double,
    val bookTotal: Double,
    val songId: String? = null,
    val starred: Boolean = false,
    val album: String = "",
    val songSeconds: Int = 0,
) {
    val isMusic get() = kind == "music"
    val isRadio get() = kind == "radio"
    val fraction get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    /** Seconds into the whole book or episode. */
    val bookPosition get() = bookOffset + positionMs / 1000.0
}

private fun snap(p: Player): Snap? {
    val item = p.currentMediaItem ?: return null
    val md = item.mediaMetadata
    val ex = md.extras
    val kind = ex?.getString(Items.KIND) ?: "music"
    // Radio: the station sends the current song name, which arrives in the player's live details.
    val liveTitle = if (kind == "radio") p.mediaMetadata.title?.toString()?.trim()?.takeIf { it.isNotEmpty() } else null
    val station = ex?.getString(Items.STATION) ?: md.artist?.toString() ?: ""
    return Snap(
        mediaId = item.mediaId,
        title = if (kind == "radio") liveTitle ?: station else md.title?.toString() ?: "",
        subtitle = if (kind == "radio") (if (liveTitle != null) station else "Live radio") else md.artist?.toString() ?: "",
        art = md.artworkUri?.toString(),
        playWhenReady = p.playWhenReady,
        buffering = p.playbackState == Player.STATE_BUFFERING,
        positionMs = p.currentPosition,
        durationMs = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
        kind = kind,
        itemId = ex?.getString(Items.ITEM),
        speed = p.playbackParameters.speed,
        shuffle = p.shuffleModeEnabled,
        repeat = p.repeatMode,
        hasNext = p.hasNextMediaItem(),
        hasPrevious = p.hasPreviousMediaItem(),
        bookOffset = ex?.getDouble(Items.OFFSET) ?: 0.0,
        bookTotal = ex?.getDouble(Items.TOTAL) ?: 0.0,
        songId = ex?.getString(Items.SONG),
        starred = ex?.getBoolean(Items.STARRED) ?: false,
        album = md.albumTitle?.toString() ?: "",
        songSeconds = ex?.getInt(Items.DURATION) ?: 0,
    )
}

@Composable
fun rememberSnap(c: Player? = Playback.controller): Snap? {
    val s by produceState<Snap?>(null, c) {
        if (c == null) {
            value = null
            return@produceState
        }
        while (true) {
            value = snap(c)
            delay(250)
        }
    }
    return s
}

// ---------------------------------------------------------------- mini player

@Composable
fun MiniPlayer(onOpen: () -> Unit, player: Player? = Playback.controller) {
    val c = player ?: return
    val s = rememberSnap(c) ?: return
    val palette = rememberArtPalette(s.art)
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val left by animateColorAsState(palette?.get(0)?.let { Color(it.red * 0.7f, it.green * 0.7f, it.blue * 0.7f) } ?: surface, tween(700), label = "miniL")
    val right by animateColorAsState(palette?.get(2)?.let { Color(it.red * 0.45f, it.green * 0.45f, it.blue * 0.45f) } ?: surface, tween(700), label = "miniR")
    val onBg = if (palette == null) MaterialTheme.colorScheme.onSurface else Color.White
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var swipe by remember { mutableFloatStateOf(0f) }
    val swipeAnim by animateFloatAsState(swipe, spring(dampingRatio = 0.7f, stiffness = 500f), label = "miniSwipe")
    val shape = RoundedCornerShape(22.dp)
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .pressScale(source, 0.97f)
            .shadow(20.dp, shape, ambientColor = left, spotColor = left)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(left, right)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))), shape)
            .clickable(interactionSource = source, indication = null, onClick = onOpen)
            .then(
                if (s.isMusic) Modifier.pointerInput(s.mediaId) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val limit = size.width * 0.22f
                            when {
                                swipe < -limit && s.hasNext -> { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); c.seekToNext() }
                                swipe > limit -> { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); c.seekToPrevious() }
                            }
                            swipe = 0f
                        },
                        onDragCancel = { swipe = 0f },
                    ) { _, dx -> swipe += dx }
                } else Modifier
            ),
    ) {
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides onBg) {
            Column {
                Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(s.art, Modifier.size(48.dp).graphicsLayer { translationX = swipeAnim * 0.5f }, corner = 12.dp, elevation = 6.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp).graphicsLayer { translationX = swipeAnim; alpha = 1f - (kotlin.math.abs(swipeAnim) / 600f).coerceIn(0f, 0.6f) }) {
                        Text(s.title, maxLines = 1, style = MaterialTheme.typography.titleSmall, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 3000))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (s.isRadio) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(s.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = onBg.copy(alpha = 0.72f))
                        }
                    }
                    val ppSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    IconButton(
                        onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); if (s.playWhenReady) c.pause() else c.play() },
                        interactionSource = ppSource,
                        modifier = Modifier.pressScale(ppSource, 0.8f),
                    ) {
                        androidx.compose.animation.Crossfade(s.playWhenReady, animationSpec = tween(160), label = "miniPP") { p ->
                            Icon(if (p) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (p) "Pause" else "Play", modifier = Modifier.size(32.dp))
                        }
                    }
                    if (s.isMusic) {
                        IconButton(onClick = { c.seekToNext() }, enabled = s.hasNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Next", modifier = Modifier.size(28.dp)) }
                    } else if (!s.isRadio) {
                        IconButton(onClick = { c.seekForward() }) { Icon(Icons.Filled.Forward30, contentDescription = "Forward 30 seconds", modifier = Modifier.size(26.dp)) }
                    }
                }
                if (!s.isRadio) {
                    val progress = if (!s.isMusic && s.bookTotal > 0) (s.bookPosition / s.bookTotal).toFloat().coerceIn(0f, 1f) else s.fraction
                    val smooth by animateFloatAsState(progress, tween(300), label = "miniProg")
                    Box(Modifier.fillMaxWidth().height(3.dp).background(onBg.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(smooth).height(3.dp).background(Brush.horizontalGradient(listOf(onBg.copy(alpha = 0.6f), onBg))))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- now playing

private val SPEEDS = listOf(0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.25f, 1.3f, 1.5f, 1.75f, 2f)
private fun speedLabel(s: Float) = "%.2f".format(s).trimEnd('0').trimEnd('.') + "×"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlaying(onClose: () -> Unit, player: Player? = Playback.controller) {
    val c = player
    val s = rememberSnap(c)
    if (s == null || c == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var sheet by remember { mutableStateOf<String?>(null) } // "chapters", "queue", "speed", "sleep", "bookmarks"
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf<Float?>(null) }
    var pullDown by remember { mutableFloatStateOf(0f) }

    val tint = rememberArtColor(s.art) ?: Color(0xFF2A2A30)
    val top by animateColorAsState(Color(tint.red * 0.85f, tint.green * 0.85f, tint.blue * 0.85f), label = "top")
    val bottom by animateColorAsState(Color(tint.red * 0.25f, tint.green * 0.25f, tint.blue * 0.25f), label = "bottom")
    val artScale by animateFloatAsState(if (s.playWhenReady) 1f else 0.82f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "art")

    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(s.itemId) {
        val id = s.itemId
        if (s.kind == "book" && id != null && Abs.details[id] == null) runCatching { Abs.detail(ctx, id) }
        if (s.kind == "book") runCatching { Abs.refreshBookmarks() }
    }
    val chapters: List<AbsChapter> = if (s.kind == "book") s.itemId?.let { Abs.details[it]?.chapters }.orEmpty() else emptyList()
    val chapterIndex = if (chapters.isNotEmpty()) chapters.indexOfLast { it.start <= s.bookPosition + 0.5 }.coerceAtLeast(0) else -1
    val chapter = chapters.getOrNull(chapterIndex)

    // The slider covers the current chapter for books with chapters, the whole book for books
    // without, and the song for music.
    val rangeStart: Double
    val rangeEnd: Double
    val pos: Double
    when {
        chapter != null -> { rangeStart = chapter.start; rangeEnd = chapter.end; pos = s.bookPosition }
        !s.isMusic && s.bookTotal > 0 -> { rangeStart = 0.0; rangeEnd = s.bookTotal; pos = s.bookPosition }
        else -> { rangeStart = 0.0; rangeEnd = s.durationMs / 1000.0; pos = s.positionMs / 1000.0 }
    }
    val span = (rangeEnd - rangeStart).coerceAtLeast(0.001)
    val frac = ((pos - rangeStart) / span).toFloat().coerceIn(0f, 1f)
    fun seekTo(f: Float) {
        val target = rangeStart + f * span
        if (s.isMusic) c.seekTo((target * 1000).toLong()) else Playback.seekBook(target)
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = pullDown.coerceAtLeast(0f) }
            .background(bottom)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (pullDown > 300f) onClose() else pullDown = 0f },
                    onDragCancel = { pullDown = 0f },
                ) { _, dy -> pullDown += dy }
            },
    ) {
        val palette = rememberArtPalette(s.art) ?: listOf(top, top, bottom, top)
        val animated = palette.map { androidx.compose.animation.animateColorAsState(it, tween(900), label = "pal").value }
        AuroraBackground(animated, s.playWhenReady)
        if (Build.VERSION.SDK_INT >= 31) {
            AsyncImage(
                model = s.art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(110.dp).graphicsLayer { alpha = 0.22f },
            )
        }

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Grabber
            Box(
                Modifier.padding(top = 8.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.35f)).clickable(onClick = onClose),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.KeyboardArrowDown, "Close", tint = Color.White) }
                Text(
                    when (s.kind) { "book" -> "AUDIOBOOK"; "podcast" -> "PODCAST"; "radio" -> "RADIO"; else -> "NOW PLAYING" },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CastButton() }
            }

            if (showLyrics && s.isMusic) {
                LyricsView(s, c, Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp))
            } else {
                Spacer(Modifier.weight(0.4f))
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                var swipe by remember { mutableFloatStateOf(0f) }
                val swipeAnim by animateFloatAsState(swipe, spring(dampingRatio = 0.7f, stiffness = 400f), label = "swipe")
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).then(
                        if (s.isMusic) Modifier.pointerInput(s.mediaId) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val limit = size.width * 0.28f
                                    when {
                                        swipe < -limit && s.hasNext -> { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); c.seekToNext() }
                                        swipe > limit -> { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); c.seekToPrevious() }
                                    }
                                    swipe = 0f
                                },
                                onDragCancel = { swipe = 0f },
                            ) { _, dx -> swipe += dx }
                        } else Modifier
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtGlow(animated[1], s.playWhenReady, Modifier.matchParentSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f })
                    Cover(
                        s.art,
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = artScale; scaleY = artScale
                            translationX = swipeAnim
                            rotationZ = swipeAnim / 60f
                            alpha = 1f - (kotlin.math.abs(swipeAnim) / (size.width * 1.6f)).coerceIn(0f, 0.5f)
                        },
                        corner = 22.dp,
                        elevation = if (s.playWhenReady) 40.dp else 14.dp,
                    )
                }
                Spacer(Modifier.weight(0.4f))
            }

            // Title
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        s.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp, letterSpacing = (-0.03).em),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500),
                    )
                    Text(
                        if (chapter != null) chapter.title.ifEmpty { "Chapter ${chapterIndex + 1}" } else s.subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val songId = s.songId
                if (s.isMusic && songId != null) {
                    val loved = Navidrome.loved[songId] ?: s.starred
                    IconButton(onClick = { scope.launch { runCatching { Navidrome.setLoved(songId, !loved) } } }) {
                        Icon(
                            if (loved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            if (loved) "Unlove" else "Love",
                            tint = Color.White,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            if (s.isRadio) {
                Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color.White.copy(alpha = 0.2f), contentColor = Color.White) {
                        Text("LIVE", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (s.buffering) "Connecting…" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
            } else {
            // Scrubber
            if (s.isMusic) WaveScrubber(
                value = dragging ?: frac,
                seed = s.mediaId,
                active = dragging != null,
                onChange = { dragging = it },
                onDone = {
                    dragging?.let { seekTo(it) }
                    dragging = null
                },
            ) else Scrubber(
                value = dragging ?: frac,
                active = dragging != null,
                onChange = { dragging = it },
                onDone = {
                    dragging?.let { seekTo(it) }
                    dragging = null
                },
            )
            val shown = dragging?.let { rangeStart + it * span } ?: pos
            Row(Modifier.fillMaxWidth()) {
                Text(fmt(shown - rangeStart), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
                Text(
                    when {
                        s.buffering -> "Loading…"
                        !s.isMusic && s.bookTotal > 0 -> "${fmtLong((s.bookTotal - s.bookPosition) / s.speed)} left"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text("-" + fmt(rangeEnd - shown), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
            }
            }
            Spacer(Modifier.height(18.dp))

            // Transport
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                if (s.isRadio) {
                    PlayPause(s.playWhenReady) { if (s.playWhenReady) c.pause() else { c.prepare(); c.play() } }
                } else if (s.isMusic) {
                    BigIcon(Icons.Filled.SkipPrevious, "Previous", 44) { c.seekToPrevious() }
                    PlayPause(s.playWhenReady) { if (s.playWhenReady) c.pause() else c.play() }
                    BigIcon(Icons.Filled.SkipNext, "Next", 44, enabled = s.hasNext) { c.seekToNext() }
                } else {
                    BigIcon(Icons.Filled.Replay10, "Back 10 seconds", 38) { c.seekBack() }
                    PlayPause(s.playWhenReady) { if (s.playWhenReady) c.pause() else c.play() }
                    BigIcon(Icons.Filled.Forward30, "Forward 30 seconds", 38) { c.seekForward() }
                }
            }
            if (s.kind == "podcast") SkipAdButton(c)
            Spacer(Modifier.weight(0.3f))

            // Bottom row of extras
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (s.isMusic) {
                    SmallToggle(Icons.Filled.Shuffle, "Shuffle", s.shuffle) { c.setShuffleModeEnabled(!s.shuffle) }
                    SmallToggle(
                        if (s.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        "Repeat",
                        s.repeat != Player.REPEAT_MODE_OFF,
                    ) {
                        c.setRepeatMode(
                            when (s.repeat) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                        )
                    }
                    SmallToggle(Icons.Filled.Lyrics, "Lyrics", showLyrics) { showLyrics = !showLyrics }
                    SmallToggle(Icons.Filled.Bedtime, "Sleep timer", Playback.sleepAt > 0) { sheet = "sleep" }
                    SmallToggle(Icons.AutoMirrored.Filled.QueueMusic, "Up next", false) { sheet = "queue" }
                } else if (s.isRadio) {
                    SmallToggle(Icons.Filled.History, "Recently played", false) { sheet = "radiohistory" }
                    SmallToggle(Icons.Filled.Bedtime, "Sleep timer", Playback.sleepAt > 0) { sheet = "sleep" }
                    Spacer(Modifier.size(48.dp))
                } else {
                    TextPill(speedLabel(s.speed)) { sheet = "speed" }
                    SmallToggle(Icons.Filled.Bedtime, "Sleep timer", Playback.sleepAt > 0) { sheet = "sleep" }
                    if (s.kind == "book") {
                        val marked = Abs.bookmarks.any { it.itemId == s.itemId }
                        SmallToggle(if (marked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, "Bookmarks", false) { sheet = "bookmarks" }
                    }
                    if (chapters.isNotEmpty()) SmallToggle(Icons.AutoMirrored.Filled.FormatListBulleted, "Chapters", false) { sheet = "chapters" }
                    else if (s.kind != "podcast") Spacer(Modifier.size(48.dp))
                    if (s.kind == "podcast") SmallToggle(Icons.AutoMirrored.Filled.QueueMusic, "Up next", app.homeplay.data.UpNext.entries().isNotEmpty()) { sheet = "upnext" }
                }
            }
            if (Playback.sleepAt > 0) {
                val left by produceState(0L, Playback.sleepAt) {
                    while (true) { value = (Playback.sleepAt - System.currentTimeMillis()).coerceAtLeast(0); delay(1000) }
                }
                Text("Sleep in ${fmt(left / 1000.0)}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 8.dp))
            }
        }
    }

    // ---------------- sheets
    if (sheet != null) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = sheet == "chapters" || sheet == "queue")
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = state) {
            when (sheet) {
                "speed" -> SheetList("Playback speed", SPEEDS.map { speedLabel(it) }, SPEEDS.indexOfFirst { kotlin.math.abs(it - s.speed) < 0.01f }) { i ->
                    c.setPlaybackSpeed(SPEEDS[i])
                    Prefs.setSpeedFor(s.itemId, s.itemId?.let { Abs.details[it]?.narrator }, SPEEDS[i])
                    sheet = null
                }
                "sleep" -> {
                    val options = mutableListOf("Off", "15 minutes", "30 minutes", "45 minutes", "1 hour")
                    if (chapter != null) options += "End of chapter"
                    SheetList("Sleep timer", options, if (Playback.sleepAt > 0) -1 else 0) { i ->
                        val minutes = when (i) {
                            0 -> 0.0; 1 -> 15.0; 2 -> 30.0; 3 -> 45.0; 4 -> 60.0
                            else -> chapter?.let { (it.end - s.bookPosition) / s.speed / 60.0 } ?: 0.0
                        }
                        Playback.setSleepTimer(minutes); sheet = null
                    }
                }
                "chapters" -> {
                    Text("Chapters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
                    val speedNote = if (kotlin.math.abs(s.speed - 1f) > 0.01f) " at ${speedLabel(s.speed)}" else ""
                    Text(
                        "${fmtLong((s.bookTotal - s.bookPosition) / s.speed)} left in the book$speedNote" +
                            (chapter?.let { " · this chapter ends in ${fmtLong(((it.end - s.bookPosition) / s.speed).coerceAtLeast(0.0))}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                    )
                    LazyColumn(Modifier.fillMaxWidth().height(520.dp)) {
                        itemsIndexed(chapters) { i, ch ->
                            Row(
                                Modifier.fillMaxWidth().clickable { Playback.seekBook(ch.start); sheet = null }.padding(horizontal = 20.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    ch.title.ifEmpty { "Chapter ${i + 1}" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (i == chapterIndex) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (i == chapterIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(fmt((ch.end - ch.start) / s.speed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (i > chapterIndex) {
                                        Text("in ${fmtLong(((ch.start - s.bookPosition) / s.speed).coerceAtLeast(0.0))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                                    }
                                }
                            }
                            HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                "queue" -> QueueSheet(c) { sheet = null }
                "upnext" -> app.homeplay.ui.UpNextSheet { sheet = null }
                "bookmarks" -> BookmarksSheet(s, chapter?.title.orEmpty()) { sheet = null }
                "radiohistory" -> app.homeplay.ui.RadioHistorySheet(s.mediaId.removePrefix("radio:"), if (s.subtitle != "Live radio") s.subtitle else s.title)
            }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

@Composable
private fun QueueSheet(c: Player, onDone: () -> Unit) {
    val upcoming = remember(c.currentMediaItemIndex, c.mediaItemCount, c.shuffleModeEnabled) {
        val tl = c.currentTimeline
        val list = mutableListOf<Int>()
        var i = c.currentMediaItemIndex
        if (!tl.isEmpty && i in 0 until tl.windowCount) {
            for (n in 0 until 100) {
                i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
                if (i == C.INDEX_UNSET) break
                list += i
            }
        }
        list
    }
    Text("Up Next", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    if (upcoming.isEmpty()) {
        Text("Nothing queued.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
        return
    }
    LazyColumn(Modifier.fillMaxWidth().height(520.dp)) {
        itemsIndexed(upcoming) { _, index ->
            val md = c.getMediaItemAt(index).mediaMetadata
            Row(
                Modifier.fillMaxWidth().clickable { c.seekTo(index, 0); onDone() }.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(md.artworkUri?.toString(), Modifier.size(44.dp), corner = 6.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(md.title?.toString() ?: "", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(md.artist?.toString() ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SheetList(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    options.forEachIndexed { i, label ->
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (i == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().clickable { onPick(i) }.padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun PlayPause(playing: Boolean, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Surface(
        onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onClick() },
        shape = CircleShape, color = Color.White, contentColor = Color.Black,
        interactionSource = source,
        shadowElevation = 18.dp,
        modifier = Modifier.size(82.dp).pressScale(source, 0.88f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.animation.Crossfade(playing, animationSpec = tween(180), label = "pp") { p ->
                Icon(
                    if (p) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (p) "Pause" else "Play",
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }
}

@Composable
private fun BigIcon(icon: ImageVector, label: String, size: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    IconButton(
        onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onClick() },
        enabled = enabled, interactionSource = source,
        modifier = Modifier.size((size + 20).dp).pressScale(source, 0.8f),
    ) {
        Icon(icon, contentDescription = label, tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f), modifier = Modifier.size(size.dp))
    }
}

@Composable
private fun SmallToggle(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.clip(CircleShape).background(if (active) Color.White.copy(alpha = 0.2f) else Color.Transparent)) {
        Icon(icon, contentDescription = label, tint = Color.White.copy(alpha = if (active) 1f else 0.7f))
    }
}

/**
 * Skip ad: each tap jumps 30 seconds ahead. For a few seconds afterwards it shows how much
 * you've skipped, with Undo in case you went past the end of the advert.
 */
@Composable
private fun SkipAdButton(c: Player) {
    var startedAt by remember { mutableStateOf(-1L) }
    var skipped by remember { mutableStateOf(0L) }
    var lastTap by remember { mutableStateOf(0L) }
    LaunchedEffect(lastTap) {
        if (lastTap == 0L) return@LaunchedEffect
        delay(5_000)
        startedAt = -1L; skipped = 0L
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        TextPill(if (skipped == 0L) "Skip ad  +30s" else "Skipped ${fmt(skipped / 1000.0)}  +30s") {
            if (startedAt < 0) startedAt = c.currentPosition
            val before = c.currentPosition
            c.seekForward()
            skipped += 30_000
            lastTap = System.currentTimeMillis()
            if (c.duration > 0 && before + 30_000 > c.duration) skipped = c.duration - startedAt
        }
        if (skipped > 0) {
            Spacer(Modifier.width(10.dp))
            TextPill("Undo") {
                if (startedAt >= 0) c.seekTo(startedAt)
                startedAt = -1L; skipped = 0L
            }
        }
    }
}

@Composable
private fun TextPill(text: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.15f), contentColor = Color.White) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}


/** Thin progress bar you can tap or drag; grows slightly while dragging. */
@Composable
private fun Scrubber(value: Float, active: Boolean, onChange: (Float) -> Unit, onDone: () -> Unit) {
    var width by remember { mutableStateOf(1) }
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val done by androidx.compose.runtime.rememberUpdatedState(onDone)
    val thickness by androidx.compose.animation.core.animateDpAsState(if (active) 10.dp else 5.dp, label = "scrub")
    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { change((it.x / width).coerceIn(0f, 1f)); done() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { change((it.x / width).coerceIn(0f, 1f)) },
                    onDragEnd = { done() },
                    onDragCancel = { done() },
                ) { ch, _ -> change((ch.position.x / width).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(thickness).clip(CircleShape).background(Color.White.copy(alpha = if (active) 1f else 0.85f)))
    }
}


// ---------------------------------------------------------------- bookmarks

@Composable
private fun BookmarksSheet(s: Snap, chapterTitle: String, onDone: () -> Unit) {
    val itemId = s.itemId ?: return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val marks = Abs.bookmarks.filter { it.itemId == itemId }.sortedBy { it.time }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Bookmarks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        PillButton(
            "Mark ${fmt(s.bookPosition)}",
            icon = Icons.Filled.BookmarkAdd,
            primary = true,
            onClick = {
                val title = chapterTitle.ifEmpty { "Bookmark" } + " at " + fmt(s.bookPosition)
                scope.launch {
                    runCatching { Abs.addBookmark(itemId, s.bookPosition, title) }
                        .onSuccess { android.widget.Toast.makeText(ctx, "Bookmark saved", android.widget.Toast.LENGTH_SHORT).show() }
                        .onFailure { android.widget.Toast.makeText(ctx, "Couldn't save: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
                }
            },
        )
    }
    if (marks.isEmpty()) {
        Text(
            "Mark moments you want to come back to. Bookmarks are saved to Audiobookshelf, so they show in its other apps too.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
        items(marks.size) { i ->
            val b = marks[i]
            Row(
                Modifier.fillMaxWidth().clickable { Playback.seekBook(b.time); onDone() }.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(fmt(b.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { scope.launch { runCatching { Abs.deleteBookmark(b) } } }) {
                    Icon(Icons.Filled.DeleteOutline, "Delete bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

// ---------------------------------------------------------------- lyrics

@Composable
private fun LyricsView(s: Snap, c: Player, modifier: Modifier) {
    val songId = s.songId
    val lyrics by produceState<Lyrics?>(null, songId) {
        value = null
        if (songId != null) value = LyricsSource.find(songId, s.subtitle, s.title, s.album, s.songSeconds) ?: Lyrics(false, emptyList(), "")
    }
    val l = lyrics
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            l == null -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            l.lines.isEmpty() -> Text(
                "No lyrics found for this song.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
            else -> {
                val list = rememberLazyListState()
                val current = if (l.synced) l.lines.indexOfLast { it.ms <= s.positionMs + 250 } else -1
                LaunchedEffect(current) {
                    if (current >= 0) list.animateScrollToItem((current - 2).coerceAtLeast(0))
                }
                LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                    items(l.lines.size) { i ->
                        val line = l.lines[i]
                        val active = !l.synced || i == current
                        Text(
                            line.text.ifBlank { "♪" },
                            style = if (l.synced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = if (active) 1f else 0.38f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .let { m -> if (l.synced) m.clickable { c.seekTo(line.ms) } else m }
                                .padding(vertical = if (l.synced) 8.dp else 3.dp),
                        )
                    }
                    item {
                        Text(
                            "Lyrics from ${l.source}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.padding(top = 20.dp, bottom = 40.dp),
                        )
                    }
                }
            }
        }
    }
}
