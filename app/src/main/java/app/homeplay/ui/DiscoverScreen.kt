package app.homeplay.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.homeplay.data.Discover
import app.homeplay.data.Lidarr
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.playback.Playback
import kotlinx.coroutines.launch

/** On the Music tab: a card into Discover, once Lidarr is set up. */
@Composable
fun DiscoverCard(preview: Boolean = false) {
    if (!preview && !Prefs.lidarrConfigured) return
    val nav = LocalNav.current
    val d by Discover.data
    LaunchedEffect(Unit) { if (!preview) Discover.current() }
    val ready = d.trials.count { it.state == Discover.State.READY }
    val coming = d.trials.count { it.state == Discover.State.FETCHING }
    val lime = MaterialTheme.colorScheme.primary
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .background(Brush.linearGradient(listOf(lime.copy(alpha = 0.22f), Color.Transparent)))
            .clickable { nav.push(Screen.Discover) }.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(lime), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Explore, null, tint = Ink, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Discover", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em))
            Text(
                when {
                    !Prefs.discoverReady && !preview -> "Finish setting up"
                    ready > 0 -> "$ready new song${if (ready == 1) "" else "s"} to try" + if (coming > 0) " · $coming on the way" else ""
                    coming > 0 -> "$coming on the way"
                    else -> "New music picked for you"
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (ready > 0) Surface(
            onClick = { playAll(d.trials) }, shape = CircleShape, color = lime, contentColor = Ink, modifier = Modifier.size(44.dp),
        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, "Play all") } }
    }
}

private fun playAll(trials: List<Discover.Trial>, start: Discover.Trial? = null) {
    app.homeplay.data.AppScope.launch {
        val ready = trials.filter { it.state == Discover.State.READY }
        val songs = ready.mapNotNull { Navidrome.song(it.songId) }
        if (songs.isEmpty()) return@launch
        val i = start?.let { s -> songs.indexOfFirst { it.id == s.songId } }?.coerceAtLeast(0) ?: 0
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { Playback.playSongs(songs, i) }
    }
}

/** The Discover page: trial songs to play, with Keep, Remove and Not for me on each. */
@Composable
fun DiscoverScreen(preview: Discover.Data? = null) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val live by Discover.data
    val d = preview ?: live
    var checking by remember { mutableStateOf(false) }
    var onlySingle by remember { mutableStateOf<Discover.Trial?>(null) }
    var busy by remember { mutableStateOf(setOf<Int>()) }
    LaunchedEffect(Unit) {
        if (preview != null) return@LaunchedEffect
        Discover.current()
        checking = true
        Discover.run(ctx, topUp = true)
        checking = false
    }
    fun act(t: Discover.Trial, block: suspend () -> Unit) {
        busy = busy + t.albumId
        scope.launch {
            try { block() } catch (e: Exception) { Toast.makeText(ctx, "Couldn't do that: ${friendlyError(e.message.orEmpty())}", Toast.LENGTH_LONG).show() }
            busy = busy - t.albumId
        }
    }

    val ready = d.trials.filter { it.state == Discover.State.READY }
    val coming = d.trials.filter { it.state == Discover.State.FETCHING }
    val keeping = d.trials.filter { it.state == Discover.State.KEEPING }

    ScreenScaffold(title = "Discover") {
        if (preview == null && !Prefs.discoverReady) {
            item {
                Message(
                    if (!Prefs.lidarrConfigured) "Discover uses Lidarr to fetch trial songs onto your NAS. Add Lidarr in Settings, under Servers, to get started."
                    else "Nearly there. Choose which folders Discover should use.",
                    "Open settings", Icons.Filled.Explore,
                ) { nav.push(Screen.SettingsPage(if (!Prefs.lidarrConfigured) "servers" else "discover")) }
            }
            return@ScreenScaffold
        }
        item {
            Text(
                buildString {
                    append(if (ready.isEmpty()) "Nothing to try just yet." else "${ready.size} song${if (ready.size == 1) "" else "s"} to try.")
                    if (coming.isNotEmpty()) append(" ${coming.size} on the way.")
                    if (d.kept > 0) append(" ${d.kept} kept so far.")
                },
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            if (ready.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Play all", { playAll(d.trials) }, primary = true, icon = Icons.Filled.PlayArrow)
                }
            }
            if (d.lastNote.isNotEmpty() && ready.isEmpty() && coming.isEmpty()) {
                Text(d.lastNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
        }
        items(ready.size, key = { "r" + ready[it].albumId }) { i ->
            val t = ready[i]
            TrialCard(t, busy = t.albumId in busy,
                onPlay = { playAll(d.trials, t) },
                onKeep = { act(t) {
                    when (val r = Discover.keep(t)) {
                        is Discover.KeepResult.Fetching -> Toast.makeText(ctx, "Getting the full album: ${r.album}", Toast.LENGTH_LONG).show()
                        Discover.KeepResult.OnlySingle -> onlySingle = t
                    }
                } },
                onRemove = { act(t) { Discover.remove(t, notForMe = false) } },
                onNotForMe = { act(t) { Discover.remove(t, notForMe = true); Toast.makeText(ctx, "Got it. Fewer like this.", Toast.LENGTH_SHORT).show() } },
            )
        }
        if (keeping.isNotEmpty()) {
            item { SmallHeading("GETTING THE FULL ALBUM") }
            items(keeping.size, key = { "k" + keeping[it].albumId }) { i ->
                val t = keeping[i]
                WaitingRow(t.cover, t.keepAlbumTitle.ifEmpty { t.title }, t.artist, "Into your library")
            }
        }
        if (coming.isNotEmpty() || checking) {
            item { SmallHeading("ON THE WAY") }
            items(coming.size, key = { "c" + coming[it].albumId }) { i ->
                val t = coming[i]
                WaitingRow(t.cover, t.title, t.artist, "Because you like ${t.seed}")
            }
            if (checking) item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Checking with Lidarr…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text(
                "Trial songs live in their own folder, separate from your collection. Keep fetches the whole album into your library. When fewer than ${Prefs.discoverLow} are left, more are fetched.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
            Spacer(Modifier.height(60.dp))
        }
    }

    onlySingle?.let { t ->
        AlertDialog(
            onDismissRequest = { onlySingle = null },
            title = { Text("Only a single") },
            text = { Text("\"${t.title}\" was never on one of ${t.artist}'s albums. Keep it as a single, or remove it?") },
            confirmButton = { TextButton(onClick = { onlySingle = null; act(t) { Discover.keepSingle(t) } }) { Text("Keep as single") } },
            dismissButton = { TextButton(onClick = { onlySingle = null; act(t) { Discover.remove(t, notForMe = false) } }) { Text("Remove") } },
        )
    }
}

@Composable
internal fun SmallHeading(text: String) = Text(
    text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, letterSpacing = 0.12.em,
    modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 6.dp),
)

@Composable
private fun TrialCard(t: Discover.Trial, busy: Boolean, onPlay: () -> Unit, onKeep: () -> Unit, onRemove: () -> Unit, onNotForMe: () -> Unit) {
    val art = t.cover.ifEmpty { null }
    val tint = rememberArtColor(art) ?: MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth().easeIn().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.35f), Color.Transparent)))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onPlay)) {
                Cover(art, Modifier.fillMaxSize(), corner = 0.dp)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(t.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Because you like ${t.seed}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (busy) {
            Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text("Telling Lidarr…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrialButton("Keep", Icons.Filled.Check, true, onKeep, Modifier.weight(1f))
                TrialButton("Remove", Icons.Filled.Close, false, onRemove, Modifier.weight(1f))
                TrialButton("Not for me", Icons.Filled.ThumbDown, false, onNotForMe, Modifier.weight(1.25f))
            }
        }
    }
}

@Composable
internal fun TrialButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, primary: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        onClick = onClick, shape = RoundedCornerShape(50), interactionSource = source,
        color = if (primary) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.height(44.dp).pressScale(source, 0.95f),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
            Icon(icon, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun WaitingRow(cover: String, title: String, artist: String, note: String) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))) {
            Cover(cover.ifEmpty { null }, Modifier.fillMaxSize(), corner = 0.dp)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                PlayingBars(Color.White, Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$artist · $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Settings, then Discover: which folders to use, and how many trial songs to keep waiting. */
@Composable
fun DiscoverSettingsPage() {
    val nav = LocalNav.current
    if (!Prefs.lidarrConfigured) {
        Message("Add Lidarr first, in Settings, under Servers.", "Open Servers", Icons.Filled.Explore) { nav.push(Screen.SettingsPage("servers")) }
        return
    }
    var discoverRoot by remember { mutableStateOf(Prefs.discoverRoot) }
    var mainRoot by remember { mutableStateOf(Prefs.mainRoot) }
    var ndMain by remember { mutableStateOf(Prefs.ndMainFolder) }
    var ndDisc by remember { mutableStateOf(Prefs.ndDiscoverFolder) }
    var target by remember { mutableStateOf(Prefs.discoverTarget) }
    Column {
        GroupTitle("LIDARR FOLDERS")
        Loader("lidarr-roots", load = { Lidarr.rootFolders() }) { roots ->
            Column {
                if (roots.size < 2) {
                    GroupFooter("Lidarr needs two root folders: your music, and one for trial songs. In Lidarr, go to Settings, then Media Management, then Add Root Folder, and add your Discover folder.")
                }
                Text("Your music", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 6.dp))
                ChipRow(roots.map { it.path }, mainRoot) { mainRoot = it; Prefs.mainRoot = it }
                Text("Trial songs", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp))
                ChipRow(roots.map { it.path }, discoverRoot) { discoverRoot = it; Prefs.discoverRoot = it }
                if (discoverRoot.isNotEmpty() && discoverRoot == mainRoot) GroupFooter("These need to be different folders.")
            }
        }
        if (Prefs.ndConfigured) {
            GroupTitle("NAVIDROME LIBRARIES")
            Loader("nd-folders", load = { Navidrome.musicFolders() }) { folders ->
                Column {
                    if (folders.size < 2) {
                        GroupFooter("Navidrome shows only one library, so trial songs will appear alongside your music until you add the Discover folder as a second library. On Navidrome's website, go to Settings, then Libraries.")
                    } else {
                        Text("Your music", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 6.dp))
                        ChipRow(folders.map { it.second }, folders.firstOrNull { it.first == ndMain }?.second.orEmpty()) { n ->
                            ndMain = folders.first { it.second == n }.first; Prefs.ndMainFolder = ndMain; LoadCache.clear()
                        }
                        Text("Trial songs", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp))
                        ChipRow(folders.map { it.second }, folders.firstOrNull { it.first == ndDisc }?.second.orEmpty()) { n ->
                            ndDisc = folders.first { it.second == n }.first; Prefs.ndDiscoverFolder = ndDisc
                        }
                    }
                }
            }
        }
        GroupTitle("HOW MANY AT A TIME")
        ChipRow(listOf("5", "10", "15", "20", "30"), target.toString()) { target = it.toInt(); Prefs.discoverTarget = target }
        GroupFooter("Audium keeps this many trial songs waiting, and fetches more when fewer than ${(target * 2 / 3).coerceAtLeast(1)} are left.")
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> Chip(o, selected = o == selected) { onPick(o) } }
    }
}
