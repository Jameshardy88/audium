package app.homeplay.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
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
    val episodeId: String? = null,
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
        episodeId = ex?.getString(Items.EPISODE),
    )
}

@Composable
fun rememberSnap(c: Player? = Playback.controller): Snap? {
    // Read the state straight away, so the first frame already knows what's playing.
    val s by produceState<Snap?>(remember(c) { c?.let { runCatching { snap(it) }.getOrNull() } }, c) {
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

    val rise = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 300f)) }
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 40.dp.toPx() }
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
                    Cover(s.art, Modifier.size(48.dp).travelSpot(Travel.MINI, s.art, 12.dp).graphicsLayer { translationX = swipeAnim * 0.5f }, corner = 12.dp, elevation = 6.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp).graphicsLayer { translationX = swipeAnim; alpha = 1f - (kotlin.math.abs(swipeAnim) / 600f).coerceIn(0f, 0.6f) }) {
                        Text(s.title, maxLines = 1, style = MaterialTheme.typography.titleSmall, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 3000))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (s.isRadio) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Lime))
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
                        PlayPauseIcon(s.playWhenReady, 32.dp)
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
internal fun speedLabel(s: Float) = "%.2f".format(s).trimEnd('0').trimEnd('.') + "×"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlaying(onClose: () -> Unit, player: Player? = Playback.controller, startWithLyrics: Boolean = false) {
    val c = player
    val s = rememberSnap(c)
    if (s == null || c == null) {
        // Only give up if there's still nothing playing after a moment; the details can take a frame to arrive.
        LaunchedEffect(Unit) { delay(800); onClose() }
        Box(Modifier.fillMaxSize().background(Ink))
        return
    }

    var sheet by remember { mutableStateOf<String?>(null) } // "chapters", "queue", "speed", "sleep", "bookmarks"
    var showLyrics by rememberSaveable { mutableStateOf(startWithLyrics) }
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf<Float?>(null) }
    var pullDown by remember { mutableFloatStateOf(0f) }

    val tint = rememberArtColor(s.art) ?: Color(0xFF1C1D22)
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

        val sideways = isSideways()
        // The big cover, or the words of the song in its place.
        val showpiece: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            if (showLyrics && s.isMusic) {
                LyricsView(s, c, Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp))
            } else {
                Spacer(Modifier.weight(0.4f))
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                var swipe by remember { mutableFloatStateOf(0f) }
                val swipeAnim by animateFloatAsState(swipe, spring(dampingRatio = 0.7f, stiffness = 400f), label = "swipe")
                val tilt = rememberTilt()
                Box(
                    (if (sideways) Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true) else Modifier.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1f)).tiltTouch(tilt).then(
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
                        Modifier.fillMaxSize().travelSpot(Travel.FULL, s.art, 22.dp) { if (c.playWhenReady) 1f else 0.82f }.graphicsLayer {
                            scaleX = artScale; scaleY = artScale
                            translationX = swipeAnim
                            rotationZ = swipeAnim / 60f
                            alpha = 1f - (kotlin.math.abs(swipeAnim) / (size.width * 1.6f)).coerceIn(0f, 0.5f)
                        }.tilted(tilt, 22.dp),
                        corner = 22.dp,
                        elevation = if (s.playWhenReady) 40.dp else 14.dp,
                    )
                }
                Spacer(Modifier.weight(0.4f))
            }
        }
        // Title, progress and buttons.
        val controls: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            // Title
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.AnimatedVisibility(showLyrics && s.isMusic) {
                    Row {
                        Cover(s.art, Modifier.size(52.dp), corner = 10.dp, elevation = 8.dp)
                        Spacer(Modifier.width(14.dp))
                    }
                }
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
                    // The heart gives a little pop when you love a song.
                    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
                    var lastLoved by remember(songId) { mutableStateOf(loved) }
                    LaunchedEffect(loved) {
                        if (loved && !lastLoved) {
                            pop.animateTo(1.35f, tween(110))
                            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
                        }
                        lastLoved = loved
                    }
                    IconButton(onClick = {
                        PlaylistPicker.asking = PlaylistPicker.Ask(s.title, listOf(app.homeplay.data.Song(songId, s.title, s.subtitle, s.album, "", "", s.songSeconds, 0)))
                    }) { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to a playlist", tint = Color.White) }
                    IconButton(onClick = { scope.launch { runCatching { Navidrome.setLoved(songId, !loved) } } }) {
                        Icon(
                            if (loved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            if (loved) "Unlove" else "Love",
                            tint = if (loved) Lime else Color.White,
                            modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                        )
                    }
                }
            }
            Spacer(Modifier.height(if (sideways) 6.dp else 14.dp))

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
            Spacer(Modifier.height(if (sideways) 6.dp else 18.dp))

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
            if (s.kind == "podcast") SkipAdButton(c, s)
            else if (s.kind == "book") Box(Modifier.fillMaxWidth().padding(top = if (sideways) 4.dp else 14.dp).height(38.dp), contentAlignment = Alignment.Center) { UndoJump(c, s) }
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
                    SmallToggle(Icons.Filled.History, "Where you've been", false) { sheet = "places" }
                    if (chapters.isNotEmpty()) SmallToggle(Icons.AutoMirrored.Filled.FormatListBulleted, "Chapters", false) { sheet = "chapters" }
                    else if (s.kind != "podcast") Spacer(Modifier.size(48.dp))
                    if (s.kind == "podcast") SmallToggle(Icons.AutoMirrored.Filled.Notes, "Episode notes", false) {
                        EpisodeNotes.showing = app.homeplay.data.AbsEpisodeRef(
                            app.homeplay.data.AbsItem(s.itemId.orEmpty(), s.subtitle, "", 0.0, true),
                            app.homeplay.data.AbsEpisode(s.episodeId.orEmpty(), s.title, "", "", s.bookTotal, 0L),
                        )
                    }
                    if (s.kind == "podcast") SmallToggle(Icons.AutoMirrored.Filled.QueueMusic, "Up next", app.homeplay.data.UpNext.entries().isNotEmpty()) { sheet = "upnext" }
                }
            }
            if (Playback.sleepAt > 0) {
                val left by produceState(0L, Playback.sleepAt) {
                    while (true) { value = (Playback.sleepAt - System.currentTimeMillis()).coerceAtLeast(0); delay(1000) }
                }
                val stops = app.homeplay.playback.SleepTimer.chaptersLeft
                Text(
                    when (stops) {
                        0 -> "Sleep in ${fmt(left / 1000.0)}"
                        1 -> "Stops at the end of this chapter, in ${fmt(left / 1000.0)}"
                        else -> "Stops in $stops chapters, in ${fmt(left / 1000.0)}"
                    }, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 8.dp))
            }
        }

        if (sideways) {
            val edges = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().windowInsetsPadding(edges)) {
                Row(Modifier.fillMaxSize().padding(start = 52.dp, end = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.85f).fillMaxHeight().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { showpiece() }
                    Spacer(Modifier.width(36.dp))
                    Column(Modifier.weight(1f).fillMaxHeight().padding(top = 44.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.weight(0.3f))
                        controls()
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.padding(4.dp)) { Icon(Icons.Filled.KeyboardArrowDown, "Close", tint = Color.White) }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 20.dp).size(48.dp), contentAlignment = Alignment.Center) { CastButton() }
            }
        } else Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 620.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 26.dp),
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

            showpiece()
            controls()
        }
    }

    // ---------------- sheets
    if (sheet != null) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = sheet == "chapters" || sheet == "queue")
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = state,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            scrimColor = Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            dragHandle = {
                Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
            },
        ) {
            when (sheet) {
                "speed" -> ChoiceGrid("Playback speed", speedLabel(s.speed), if (s.isMusic) null else "Remembered for this book", SPEEDS.map { speedLabel(it) }, SPEEDS.indexOfFirst { kotlin.math.abs(it - s.speed) < 0.01f }) { i ->
                    c.setPlaybackSpeed(SPEEDS[i])
                    Prefs.setSpeedFor(s.itemId, s.itemId?.let { Abs.details[it]?.narrator }, SPEEDS[i])
                    sheet = null
                }
                "sleep" -> {
                    val options = mutableListOf("Off", "15 min", "30 min", "45 min", "1 hour")
                    // Only as many as the book has left.
                    val ends = if (chapter == null) 0 else minOf(3, chapters.size - chapterIndex)
                    for (n in 1..ends) options += if (n == 1) "Chapter end" else "$n chapters"
                    val stops = app.homeplay.playback.SleepTimer.chaptersLeft
                    val tickNow = rememberTicker()
                    val left = remember(tickNow, Playback.sleepAt) { if (Playback.sleepAt > 0) ((Playback.sleepAt - System.currentTimeMillis()) / 1000.0).coerceAtLeast(0.0) else 0.0 }
                    ChoiceGrid(
                        "Sleep timer",
                        if (Playback.sleepAt > 0) fmt(left) else "Off",
                        if (Playback.sleepAt > 0) if (stops > 0) "until the end of ${if (stops == 1) "this chapter" else "$stops chapters"}. Shake the phone to add another." else "until it fades out. Shake the phone to add 10 minutes." else "Fades out gently at the end.",
                        options,
                        if (Playback.sleepAt > 0) -1 else 0,
                    ) { i ->
                        if (i >= 5) s.itemId?.let { app.homeplay.playback.SleepTimer.startChapters(it, chapters, i - 4) }
                        else Playback.setSleepTimer(listOf(0.0, 15.0, 30.0, 45.0, 60.0)[i])
                        sheet = null
                    }
                }
                "places" -> PlacesSheet(s, chapters) { sheet = null }
                "chapters" -> {
                    val speedNote = if (kotlin.math.abs(s.speed - 1f) > 0.01f) " at ${speedLabel(s.speed)}" else ""
                    SheetTitle(
                        "Chapters",
                        "${fmtLong((s.bookTotal - s.bookPosition) / s.speed)} left in the book$speedNote" +
                            (chapter?.let { " · this one ends in ${fmtLong(((it.end - s.bookPosition) / s.speed).coerceAtLeast(0.0))}" } ?: ""),
                    )
                    val listState = androidx.compose.foundation.lazy.rememberLazyListState((chapterIndex - 2).coerceAtLeast(0))
                    val lime = MaterialTheme.colorScheme.primary
                    LazyColumn(Modifier.fillMaxWidth().height(520.dp), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                        itemsIndexed(chapters) { i, ch ->
                            val current = i == chapterIndex
                            val past = i < chapterIndex
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(18.dp))
                                    .background(if (current) lime.copy(alpha = 0.10f) else Color.Transparent)
                                    .clickable { Playback.seekBook(ch.start); sheet = null }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.width(34.dp)) {
                                        if (current) PlayingBars(lime, Modifier.size(16.dp), s.playWhenReady)
                                        else Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (past) 0.5f else 1f))
                                    }
                                    Text(
                                        ch.title.ifEmpty { "Chapter ${i + 1}" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = when { current -> lime; past -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f); else -> MaterialTheme.colorScheme.onSurface },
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
                                if (current) {
                                    val f = ((s.bookPosition - ch.start) / (ch.end - ch.start).coerceAtLeast(0.001)).toFloat().coerceIn(0f, 1f)
                                    Box(Modifier.padding(start = 34.dp, top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(lime.copy(alpha = 0.18f))) {
                                        Box(Modifier.fillMaxWidth(f).height(4.dp).clip(CircleShape).background(lime))
                                    }
                                }
                            }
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
internal fun QueueSheet(c: Player, onDone: () -> Unit) {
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
    val lime = MaterialTheme.colorScheme.primary
    SheetTitle("Queue", if (upcoming.isEmpty()) "Nothing else queued" else "${upcoming.size} song${if (upcoming.size == 1) "" else "s"} to come" + if (c.shuffleModeEnabled) " · shuffled" else "")
    // Now playing
    val now = c.currentMediaItem?.mediaMetadata
    if (now != null) {
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(lime.copy(alpha = 0.10f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Cover(now.artworkUri?.toString(), Modifier.size(56.dp), corner = 12.dp, elevation = 6.dp)
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.4f)))
                PlayingBars(lime, Modifier.size(20.dp), c.playWhenReady)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.Bold), color = lime)
                Text(now.title?.toString() ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.artist?.toString() ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (upcoming.isEmpty()) return
    Text(
        "UP NEXT",
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 4.dp),
    )
    // Our own copy of the order, so a dragged song stays under your finger while the player catches up.
    class Line(val id: Int, val song: androidx.media3.common.MediaMetadata)
    val lines = remember(upcoming) { androidx.compose.runtime.mutableStateListOf<Line>().apply { upcoming.forEachIndexed { n, index -> add(Line(n, c.getMediaItemAt(index).mediaMetadata)) } } }
    // Shuffled songs play in an order of their own, so only a plain queue can be rearranged.
    val inOrder = !c.shuffleModeEnabled
    Column(Modifier.fillMaxWidth().height(440.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 12.dp)) {
        ReorderList(lines.toList(), id = { it.id }, onMove = { from, to ->
            lines.add(to, lines.removeAt(from))
            c.moveMediaItem(upcoming[from], upcoming[to])
        }) { n, line, handle ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { c.seekTo(upcoming[n], 0); onDone() }.padding(start = 12.dp, end = 0.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(line.song.artworkUri?.toString(), Modifier.size(48.dp), corner = 10.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(line.song.title?.toString() ?: "", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(line.song.artist?.toString() ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (n == 0) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text("Next", style = MaterialTheme.typography.labelMedium, color = lime, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
                if (inOrder) handle() else Spacer(Modifier.width(12.dp))
            }
        }
    }
}

/** A sheet's heading: big bold title with a quieter line underneath. */
@Composable
internal fun SheetTitle(title: String, sub: String? = null) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em))
        if (!sub.isNullOrEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Choose one of a few options: a big readout of the current value, then a grid of pills. */
@Composable
internal fun ChoiceGrid(title: String, big: String, note: String?, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val lime = MaterialTheme.colorScheme.primary
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    SheetTitle(title)
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(big, style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.04).em), color = lime)
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        val perRow = if (options.size > 8) 5 else 3
        options.chunked(perRow).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { j, label ->
                    val i = r * perRow + j
                    val on = i == selected
                    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Surface(
                        onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onPick(i) },
                        shape = RoundedCornerShape(50),
                        color = if (on) Lime else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (on) Ink else MaterialTheme.colorScheme.onSurface,
                        interactionSource = source,
                        modifier = Modifier.weight(1f).height(48.dp).pressScale(source, 0.92f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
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
            PlayPauseIcon(playing, 44.dp)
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
private fun SkipAdButton(c: Player, s: Snap) {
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
        } else {
            Spacer(Modifier.width(10.dp))
            UndoJump(c, s)
        }
    }
}

/** For a little while after any jump: one tap back to where you were. */
@Composable
private fun UndoJump(c: Player, s: Snap) {
    val key = Abs.progressKey(s.itemId ?: return, s.episodeId)
    val jump = app.homeplay.playback.JumpLog.last?.takeIf { it.key == key }
    // Kept while it fades away, so the words don't vanish first.
    var shown by remember { mutableStateOf(jump) }
    if (jump != null) shown = jump
    LaunchedEffect(jump) {
        if (jump == null) return@LaunchedEffect
        delay((20_000 - (System.currentTimeMillis() - jump.at)).coerceAtLeast(0))
        app.homeplay.playback.JumpLog.clear()
    }
    androidx.compose.animation.AnimatedVisibility(jump != null, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
        shown?.let { j -> TextPill("Back to ${fmt(j.from)}") { Playback.undoJump(c, j) } }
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


// ---------------------------------------------------------------- where you've been

/** Day by day: each stretch you listened to and each big jump, with both ends to tap. */
@Composable
internal fun PlacesSheet(s: Snap, chapters: List<AbsChapter>, onDone: () -> Unit) {
    val key = Abs.progressKey(s.itemId ?: return, s.episodeId)
    val entries = remember(key, app.homeplay.data.PlaceHistory.version) { app.homeplay.data.PlaceHistory.of(key) }
    SheetTitle("Where You've Been", "Lost your place? Tap a time to go back to it.")
    if (entries.isEmpty()) {
        Text(
            "Nothing here yet. As you listen, Audium notes each stretch and any big jumps on this phone.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        )
        return
    }
    val clock = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.UK) }
    val lime = MaterialTheme.colorScheme.primary
    fun chapterAt(p: Double) = chapters.indexOfLast { it.start <= p + 0.01 }.takeIf { it >= 0 }?.let { chapters[it].title.ifEmpty { "Chapter ${it + 1}" } }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
        items(entries.size) { i ->
            val e = entries[i]
            val day = dayLabel(e.startedAt)
            if (i == 0 || dayLabel(entries[i - 1].startedAt) != day) Text(
                day, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = lime,
                modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp),
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    when {
                        e.jump -> "Jumped ${if (e.to > e.from) "ahead" else "back"} at ${clock.format(e.startedAt)}"
                        clock.format(e.startedAt) == clock.format(e.endedAt) -> "Listened at ${clock.format(e.startedAt)}"
                        else -> "Listened ${clock.format(e.startedAt)} to ${clock.format(e.endedAt)}"
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                )
                val where = chapterAt(e.from)
                val until = chapterAt(e.to)
                val note = listOfNotNull(if (where == until) where else "$where to $until", "sleep timer stopped it".takeIf { e.asleep }).joinToString(" · ")
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip(fmt(e.from)) { Playback.seekBook(e.from); onDone() }
                    Text("to", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Chip(fmt(e.to)) { Playback.seekBook(e.to); onDone() }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun dayLabel(at: Long): String {
    val day = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val today = java.time.LocalDate.now()
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.UK))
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
        Text("Bookmarks", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em), modifier = Modifier.weight(1f))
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
    val lyrics by produceState<Lyrics?>(songId?.let { LyricsSource.cached(it) }, songId) {
        value = songId?.let { LyricsSource.cached(it) }
        if (songId != null && value == null) value = LyricsSource.find(songId, s.subtitle, s.title, s.album, s.songSeconds) ?: Lyrics(false, emptyList(), "")
    }
    val l = lyrics
    var textSize by remember { androidx.compose.runtime.mutableIntStateOf(Prefs.lyricsSize) }
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            l == null -> PlayingBars(Lime, Modifier.size(28.dp), true)
            l.lines.isEmpty() -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Lyrics, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(10.dp))
                Text("No lyrics for this one", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                Text("Just enjoy the music.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f))
            }
            else -> {
                val list = rememberLazyListState()
                val current = if (l.synced) l.lines.indexOfLast { it.ms <= s.positionMs + 250 } else -1
                val density = androidx.compose.ui.platform.LocalDensity.current
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // Keep the line being sung about a third of the way down.
                    val offset = with(density) { -(maxHeight * 0.3f).roundToPx() }
                    LaunchedEffect(current) {
                        if (current >= 0) list.animateScrollToItem(current + 1, offset)
                    }
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item { Spacer(Modifier.height(maxHeight * 0.3f)) }
                        items(l.lines.size) { i ->
                            val line = l.lines[i]
                            val dist = if (current < 0) 0 else kotlin.math.abs(i - current)
                            val active = !l.synced || i == current
                            val alpha by animateFloatAsState(
                                when { !l.synced -> 0.92f; active -> 1f; i < current -> 0.28f; else -> (0.5f - dist * 0.06f).coerceAtLeast(0.22f) },
                                tween(450), label = "la",
                            )
                            val scale by animateFloatAsState(if (active || !l.synced) 1f else 0.94f, tween(450), label = "ls")
                            // How far through this line the singer is, for the fill.
                            val fill = if (active && l.synced) {
                                val end = l.lines.getOrNull(i + 1)?.ms ?: (line.ms + 4000)
                                ((s.positionMs - line.ms).toFloat() / (end - line.ms).coerceAtLeast(1)).coerceIn(0f, 1f)
                            } else 1f
                            val fillAnim by animateFloatAsState(fill, tween(300, easing = androidx.compose.animation.core.LinearEasing), label = "fill")
                            val gap = l.synced && line.text.isBlank()
                            Box(
                                Modifier.fillMaxWidth()
                                    .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f); this.alpha = alpha }
                                    .let { m -> if (l.synced && dist >= 3) m.blur((dist - 2).coerceAtMost(3).dp) else m }
                                    .clip(RoundedCornerShape(14.dp))
                                    .let { m -> if (l.synced) m.clickable { c.seekTo(line.ms) } else m }
                                    .padding(horizontal = 4.dp, vertical = if (l.synced) 9.dp else 3.dp),
                            ) {
                                if (gap) {
                                    if (active) PlayingBars(Lime, Modifier.size(26.dp), s.playWhenReady) else Text("•  •  •", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                                } else {
                                    val fontSize = listOf(22, 28, 34)[textSize.coerceIn(0, 2)]
                                    val base = if (l.synced) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em, fontSize = fontSize.sp, lineHeight = (fontSize * 1.28f).sp)
                                        else MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = (fontSize - 6).sp, lineHeight = ((fontSize - 6) * 1.4f).sp)
                                    Text(
                                        line.text,
                                        style = if (active && l.synced && fillAnim < 1f) base.copy(
                                            brush = Brush.horizontalGradient(
                                                0f to Color.White,
                                                fillAnim to Color.White,
                                                (fillAnim + 0.08f).coerceAtMost(1f) to Color.White.copy(alpha = 0.45f),
                                                1f to Color.White.copy(alpha = 0.45f),
                                            ),
                                        ) else base,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                        item {
                            Row(Modifier.padding(top = 24.dp, bottom = 120.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(
                                    onClick = { textSize = (textSize + 1) % 3; Prefs.lyricsSize = textSize },
                                    shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.1f), contentColor = Lime,
                                ) {
                                    Text(listOf("Aa  Small", "Aa  Medium", "Aa  Large")[textSize.coerceIn(0, 2)], style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                }
                                Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.1f), contentColor = Color.White.copy(alpha = 0.7f)) {
                                    Text(
                                        (if (l.synced) "Synced · " else "") + "Lyrics from ${l.source}",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
