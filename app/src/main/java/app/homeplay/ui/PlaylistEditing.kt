package app.homeplay.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Navidrome
import app.homeplay.data.PinnedMusic
import app.homeplay.data.Playlist
import app.homeplay.data.Song
import kotlinx.coroutines.launch

/** Songs waiting for a playlist to be picked for them. Opened from a song, album or mix, or the player. */
object PlaylistPicker {
    class Ask(val title: String, val songs: List<Song>)
    var asking by mutableStateOf<Ask?>(null)
}

@Composable
fun PlaylistPickerHost() {
    val ask = PlaylistPicker.asking ?: return
    AudiumSheet({ PlaylistPicker.asking = null }) { PlaylistPickerBody(ask) { PlaylistPicker.asking = null } }
}

private fun songsWord(n: Int) = if (n == 1) "1 song" else "$n songs"

@Composable
internal fun PlaylistPickerBody(ask: PlaylistPicker.Ask, onDone: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    @Suppress("UNCHECKED_CAST")
    var lists by remember { mutableStateOf(LoadCache.get("playlists") as? List<Playlist>) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        runCatching { Navidrome.playlists() }.onSuccess { lists = it; LoadCache.put("playlists", it) }.onFailure { trouble = friendlyError(it.message ?: "") }
    }
    /** [what] returns what to say once it's done. */
    fun go(what: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { what() }
                .onSuccess { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show(); onDone() }
                .onFailure { Toast.makeText(ctx, "That didn't work. ${friendlyError(it.message ?: "")}", Toast.LENGTH_LONG).show() }
            busy = false
        }
    }
    val ids = ask.songs.map { it.id }
    SheetTitle("Add to a Playlist", ask.title)
    val all = lists
    if (all == null) Text(trouble ?: "Loading…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
    all.orEmpty().filter { it.mine }.forEach { p ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).clickable {
                go {
                    val n = Navidrome.addToPlaylist(p.id, ids)
                    when {
                        n == 0 -> if (ids.size == 1) "Already in ${p.name}" else "They're all in ${p.name} already"
                        ids.size == 1 -> "Added to ${p.name}"
                        else -> "Added ${songsWord(n)} to ${p.name}"
                    }
                }
            }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(Navidrome.coverUrl(p.coverArt, 120), Modifier.size(48.dp), corner = 10.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(p.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(songsWord(p.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Text("Start a new one", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp))
    Column(Modifier.padding(horizontal = 20.dp)) {
        SheetField(name, { name = it }, "Name", Icons.AutoMirrored.Filled.PlaylistAdd)
        PillButton("Make playlist", onClick = {
            val n = name.trim()
            if (n.isEmpty()) Toast.makeText(ctx, "Give it a name first", Toast.LENGTH_SHORT).show()
            else go { Navidrome.newPlaylist(n, ids.distinct()); "Made $n" }
        }, primary = true, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/** A name for a new, empty playlist. [onMade] gets it once the server has made it. */
@Composable
internal fun NewPlaylistSheet(onDismiss: () -> Unit, onMade: (Playlist) -> Unit) = AudiumSheet(onDismiss) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    SheetTitle("New Playlist", "Then add songs from any song or album's menu")
    Column(Modifier.padding(horizontal = 20.dp)) {
        SheetField(name, { name = it }, "Name", Icons.AutoMirrored.Filled.PlaylistAdd)
        PillButton("Make playlist", onClick = {
            val n = name.trim()
            if (n.isEmpty()) Toast.makeText(ctx, "Give it a name first", Toast.LENGTH_SHORT).show()
            else {
                busy = true
                scope.launch {
                    runCatching { Navidrome.newPlaylist(n) }.onSuccess(onMade)
                        .onFailure { Toast.makeText(ctx, "That didn't work. ${friendlyError(it.message ?: "")}", Toast.LENGTH_LONG).show() }
                    busy = false
                }
            }
        }, primary = true, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/**
 * Changing a playlist: its name, the order of its songs and which are in it. Nothing is sent until Save.
 * [onDone] is given the new name and songs, or null if nothing was saved.
 */
@Composable
internal fun PlaylistEditor(p: Playlist, name: String, songs: List<Song>, onDone: (Pair<String, List<Song>>?) -> Unit, onDeleted: () -> Unit) {
    class Line(val id: Int, val song: Song)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // As it was when editing began. The page may refresh underneath, and saving over that would lose the newer changes.
    val was = remember { songs }
    val lines = remember { mutableStateListOf<Line>().apply { was.forEachIndexed { i, s -> add(Line(i, s)) } } }
    var title by remember { mutableStateOf(name) }
    var busy by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    fun send(after: () -> Unit, what: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { what() }.onSuccess { after() }
                .onFailure { Toast.makeText(ctx, "That didn't save. ${friendlyError(it.message ?: "")}", Toast.LENGTH_LONG).show() }
            busy = false
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            SheetField(title, { title = it }, "Name", Icons.Filled.Edit)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(if (busy) "Saving…" else "Save", onClick = {
                    val n = title.trim().ifEmpty { name }
                    val now = lines.map { it.song }
                    send({ onDone(n to now) }) { Navidrome.savePlaylist(p.id, n.takeIf { it != name }, was.map { it.id }, now.map { it.id }) }
                }, primary = true, enabled = !busy, modifier = Modifier.weight(1f))
                PillButton("Cancel", onClick = { onDone(null) }, enabled = !busy, modifier = Modifier.weight(1f))
            }
        }
        ReorderList(lines.toList(), id = { it.id }, onMove = { a, b -> lines.add(b, lines.removeAt(a)) }) { _, line, handle ->
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { lines.remove(line) }) { Icon(Icons.Filled.RemoveCircleOutline, "Remove ${line.song.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                Cover(Navidrome.coverUrl(line.song.coverArt, 120), Modifier.size(44.dp), corner = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(line.song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(line.song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                handle()
            }
        }
        TextButton(onClick = { sure = true }, enabled = !busy, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) { Text("Delete this playlist", color = MaterialTheme.colorScheme.error) }
    }
    if (sure) AlertDialog(
        onDismissRequest = { sure = false },
        title = { Text("Delete $name?") },
        text = { Text("The playlist goes from Navidrome for good. The songs in it stay in your library.") },
        confirmButton = {
            TextButton(onClick = {
                sure = false
                send(onDeleted) {
                    Navidrome.deletePlaylist(p.id)
                    if (PinnedMusic.isPinned("playlist:${p.id}")) PinnedMusic.setPinned(ctx, "playlist:${p.id}", false)
                }
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { sure = false }) { Text("Keep it") } },
    )
}
