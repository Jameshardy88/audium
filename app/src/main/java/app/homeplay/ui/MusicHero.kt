package app.homeplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    val art = Navidrome.coverUrl(album.coverArt, 600)
    val palette = rememberArtPalette(art) ?: listOf(Color(0xFF3A1430), Color(0xFFFF2D55), Color(0xFF5B2A86), Color(0xFFFF8A65))
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(212.dp)
            .pressScale(source, 0.97f)
            .clip(RoundedCornerShape(28.dp))
            .clickable(interactionSource = source, indication = null) { nav.push(Screen.AlbumPage(album)) },
    ) {
        AuroraBackground(palette, playing = true, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.0f), Color.Black.copy(alpha = 0.35f)))))
        Row(Modifier.fillMaxSize().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(art, Modifier.size(150.dp), corner = 16.dp, elevation = 24.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.12.em), color = Color.White.copy(alpha = 0.75f))
                Spacer(Modifier.height(6.dp))
                Text(
                    album.name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 25.sp, letterSpacing = (-0.025).em),
                    color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                Text(album.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                val playSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = { scope.launch { runCatching { Playback.playSongs(Navidrome.album(album.id).second, 0) } } },
                    shape = CircleShape, color = Color.White, contentColor = Color.Black,
                    interactionSource = playSource,
                    modifier = Modifier.pressScale(playSource, 0.9f),
                ) {
                    Row(Modifier.padding(start = 12.dp, end = 18.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Shuffle plus quick ways into the library, as a row of glassy pills. */
@Composable
fun MusicQuickLinks(onShuffle: () -> Unit) {
    val nav = LocalNav.current
    data class Link(val label: String, val icon: ImageVector, val go: () -> Unit)
    val links = listOf(
        Link("Artists", Icons.Filled.Person) { nav.push(Screen.Artists) },
        Link("Albums", Icons.Filled.Album) { nav.push(Screen.AlbumList("Albums", "alphabeticalByName")) },
        Link("Playlists", Icons.AutoMirrored.Filled.QueueMusic) { nav.push(Screen.Playlists) },
        Link("Loved", Icons.Filled.Favorite) { nav.push(Screen.LovedSongs) },
        Link("Genres", Icons.Filled.Category) { nav.push(Screen.Genres) },
    )
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 18.dp)) {
        item { Pill("Shuffle", Icons.Filled.Shuffle, primary = true, onClick = onShuffle) }
        items(links) { l -> Pill(l.label, l.icon, onClick = l.go) }
    }
}

@Composable
private fun Pill(label: String, icon: ImageVector, primary: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (primary) Color.White else MaterialTheme.colorScheme.onSurface,
        interactionSource = source,
        modifier = Modifier.pressScale(source, 0.92f),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, modifier = Modifier.size(18.dp), tint = if (primary) Color.White else MaterialTheme.colorScheme.primary)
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
                val tint = rememberArtColor(art) ?: Color(0xFF333340)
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
