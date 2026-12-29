package app.homeplay.ui

import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.homeplay.data.Album
import app.homeplay.data.Mixes
import app.homeplay.data.Navidrome
import app.homeplay.playback.Playback
import kotlinx.coroutines.launch

/** The greeting above the Music page's content. */
@Composable
fun HomeGreeting() {
    Text(
        greeting(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 0.dp, bottom = 12.dp),
    )
}

/** Big glowing card for the album you were last listening to. */
@Composable
fun JumpBackInCard(album: Album, label: String = "JUMP BACK IN") {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    HeroCard(
        art = Navidrome.coverUrl(album.coverArt, 600),
        label = label,
        title = album.name,
        subtitle = album.artist,
        onOpen = { nav.push(Screen.AlbumPage(album)) },
        onPlay = { scope.launch { runCatching { Playback.playSongs(Navidrome.album(album.id).second, 0) } } },
        menu = { albumMenu(album, it) },
    )
}

/**
 * The large glowing card at the top of a tab: artwork, what it is, and a Play button.
 * With progress, shows how far through you are and the time left.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HeroCard(
    art: String?,
    label: String,
    title: String,
    subtitle: String,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    progress: Float? = null,
    playLabel: String = "Play",
    timeLeft: String? = null,
    fallbackIcon: ImageVector? = null,
    menu: ((Nav) -> QuickMenu.Sheet)? = null,
) {
    val palette = rememberArtPalette(art) ?: if (art == null) colourFor(title).let { listOf(it, it, it.copy(alpha = 0.6f), it) }
        else listOf(Ink, LimeDeep, Color(0xFF1C1D22), Lime)
    val source = remember { MutableInteractionSource() }
    val tile = rememberTravelKey()
    val nav = LocalNav.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // On a narrow screen, or with large text, the cover gives up space so the words and button fit.
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val room = cfg.screenWidthDp / cfg.fontScale.coerceAtLeast(1f)
    val coverSize = when { room < 330 -> 88.dp; room < 375 -> 112.dp; progress != null -> 132.dp; else -> 150.dp }
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .heightIn(min = 212.dp)
            .pressScale(source, 0.97f)
            .clip(RoundedCornerShape(28.dp))
            .combinedClickable(
                interactionSource = source, indication = null,
                onLongClick = menu?.let { m -> { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); QuickMenu.showing = m(nav) } },
                onLongClickLabel = if (menu != null) "More options" else null,
            ) { Travel.book(tile, Travel.HEADER + tile); onOpen() },
    ) {
        AuroraBackground(palette, playing = true, modifier = Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.0f), Color.Black.copy(alpha = 0.35f)))))
        Row(Modifier.fillMaxWidth().heightIn(min = 212.dp).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (art == null && fallbackIcon != null) {
                Box(
                    Modifier.size(coverSize).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(fallbackIcon, null, tint = Color.White, modifier = Modifier.size(64.dp)) }
            } else {
                Cover(art, Modifier.size(coverSize).travelSpot(tile, art, 16.dp), corner = 16.dp, elevation = 24.dp)
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.1.em), color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 25.sp, letterSpacing = (-0.025).em),
                    color = Color.White, maxLines = if (progress != null) 2 else 3, overflow = TextOverflow.Ellipsis,
                )
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress != null) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(Color.White))
                    }
                    if (timeLeft != null) Text(timeLeft, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(12.dp))
                val playSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = onPlay,
                    shape = CircleShape, color = Color.White, contentColor = Color.Black,
                    interactionSource = playSource,
                    modifier = Modifier.pressScale(playSource, 0.9f),
                ) {
                    Row(Modifier.padding(start = 12.dp, end = 18.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(playLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** One quick link pill. */
data class QuickLink(val label: String, val icon: ImageVector, val primary: Boolean = false, val go: () -> Unit)

/** A row of glassy pills for getting around a tab. */
@Composable
fun QuickLinks(links: List<QuickLink>) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 18.dp)) {
        items(links) { l -> Pill(l.label, l.icon, l.primary, l.go) }
    }
}

/** Shuffle plus quick ways into the library, as a row of glassy pills. */
@Composable
fun MusicQuickLinks(onShuffle: () -> Unit) {
    val nav = LocalNav.current
    QuickLinks(listOf(
        QuickLink("Shuffle", Icons.Filled.Shuffle, primary = true, go = onShuffle),
        QuickLink("Artists", Icons.Filled.Person) { nav.push(Screen.Artists) },
        QuickLink("Albums", Icons.Filled.Album) { nav.push(Screen.AlbumList("Albums", "alphabeticalByName")) },
        QuickLink("Playlists", Icons.AutoMirrored.Filled.QueueMusic) { nav.push(Screen.Playlists) },
        QuickLink("Loved", Icons.Filled.Favorite) { nav.push(Screen.LovedSongs) },
        QuickLink("Genres", Icons.Filled.Category) { nav.push(Screen.Genres) },
    ))
}

@Composable
private fun Pill(label: String, icon: ImageVector, primary: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (primary) Lime else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (primary) Ink else MaterialTheme.colorScheme.onSurface,
        interactionSource = source,
        modifier = Modifier.pressScale(source, 0.92f),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, modifier = Modifier.size(18.dp), tint = if (primary) Ink else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Daily Mixes as tall cards with the title written over the artwork. */
@Composable
fun MixCards(mixes: List<Mixes.Mix>) {
    if (mixes.isEmpty()) return
    val nav = LocalNav.current
    Column {
        ShelfHeader("Made for You")
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(mixes) { m ->
                val art = Navidrome.coverUrl(m.coverArt, 500)
                val tint = rememberArtColor(art) ?: Color(0xFF1C1D22)
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier.width(176.dp).aspectRatio(0.78f).pressScale(source, 0.95f).clip(RoundedCornerShape(22.dp))
                        .clickable(interactionSource = source, indication = null) { nav.push(Screen.MixPage(m)) },
                ) {
                    Cover(art, Modifier.fillMaxSize(), corner = 0.dp)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to tint.copy(alpha = 0.95f))))
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleLarge.copy(letterSpacing = (-0.02).em), color = Color.White)
                        Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(
                        onClick = { Playback.playSongs(m.songs, 0) },
                        shape = CircleShape, color = Color.White, contentColor = Color.Black,
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(38.dp),
                    ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, "Play", modifier = Modifier.size(22.dp)) } }
                }
            }
        }
    }
}

/**
 * Top of an album, book or show page: the artwork's colours drifting behind a large glowing
 * cover, then a big bold title. Fades into the page underneath.
 */
@Composable
fun PageHero(
    cover: String?,
    title: String,
    subtitle: String,
    meta: String = "",
    coverFraction: Float = 0.66f,
    onSubtitle: (() -> Unit)? = null,
) {
    val bg = MaterialTheme.colorScheme.background
    val palette = rememberArtPalette(cover)
    Box(Modifier.fillMaxWidth()) {
        if (palette != null) {
            AuroraBackground(palette, playing = true, modifier = Modifier.matchParentSize())
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to bg.copy(alpha = 0.1f), 0.55f to bg.copy(alpha = 0.55f), 1f to bg)))
        val wide = isWide()
        val side = if (wide) 0.dp else 28.dp
        val picture: @Composable (Modifier) -> Unit = { size ->
            Box(size.aspectRatio(1f), contentAlignment = Alignment.Center) {
                if (palette != null) ArtGlow(palette[1], playing = true, modifier = Modifier.matchParentSize().graphicsLayer { scaleX = 1.4f; scaleY = 1.4f })
                Cover(cover, Modifier.fillMaxSize().travelSpot(rememberHeaderKey(), cover, 20.dp), corner = 20.dp, elevation = 30.dp)
            }
        }
        val words: @Composable () -> Unit = {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em, lineHeight = 32.sp),
                textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = side),
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                    modifier = Modifier.padding(horizontal = side, vertical = 4.dp).let { if (onSubtitle != null) it.clickable(onClick = onSubtitle) else it },
                )
            }
            if (meta.isNotEmpty()) {
                Text(
                    meta.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.08.em),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                    modifier = Modifier.padding(horizontal = side, vertical = 2.dp),
                )
            }
        }
        if (wide) {
            // Cover on the left, details beside it, so the songs or chapters aren't pushed off the bottom.
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 28.dp, end = 28.dp, top = 56.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                picture(Modifier.width(if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480) 170.dp else 260.dp))
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f)) { words() }
            }
        } else Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 64.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            picture(Modifier.fillMaxWidth(coverFraction))
            Spacer(Modifier.height(24.dp))
            words()
        }
    }
}
