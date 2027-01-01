package app.homeplay.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.AbsEpisodeRef
import app.homeplay.data.AbsItem
import app.homeplay.data.Album
import app.homeplay.data.Artist
import app.homeplay.data.Downloads
import app.homeplay.data.Mixes
import app.homeplay.data.Navidrome
import app.homeplay.data.PinnedMusic
import app.homeplay.data.Playlist
import app.homeplay.data.Prefs
import app.homeplay.data.Song
import app.homeplay.data.UpNext
import app.homeplay.data.WantToRead
import app.homeplay.playback.Playback
import kotlinx.coroutines.launch

/** Press and hold a cover for the things you'd most likely want to do with it. */
object QuickMenu {
    /** [run] returns a short message to show, or null to say nothing. */
    class Action(val label: String, val icon: ImageVector, val run: suspend (Context) -> String?)
    class Sheet(val cover: String?, val title: String, val subtitle: String, val actions: List<Action>)

    var showing by mutableStateOf<Sheet?>(null)
}

private fun songActions(title: String, songs: suspend () -> List<Song>): List<QuickMenu.Action> {
    suspend fun some() = songs().ifEmpty { error("There are no songs here") }
    return listOf(
        QuickMenu.Action("Play", Icons.Filled.PlayArrow) { Playback.playSongs(some(), 0); null },
        QuickMenu.Action("Shuffle", Icons.Filled.Shuffle) { val s = some(); Playback.playSongs(s, s.indices.random(), shuffle = true); null },
        QuickMenu.Action("Play next", Icons.AutoMirrored.Filled.PlaylistPlay) { if (Playback.playNext(some())) "Playing next" else Playback.NOT_MUSIC },
        QuickMenu.Action("Add to queue", Icons.AutoMirrored.Filled.PlaylistAdd) { if (Playback.addToQueue(some())) "Added to the queue" else Playback.NOT_MUSIC },
        QuickMenu.Action("Add to a playlist", Icons.Filled.LibraryAdd) { PlaylistPicker.asking = PlaylistPicker.Ask(title, some()); null },
    )
}

private fun keepAction(pin: String): QuickMenu.Action {
    val kept = PinnedMusic.isPinned(pin)
    return QuickMenu.Action(if (kept) "Stop keeping on phone" else "Keep on phone", if (kept) Icons.Filled.Delete else Icons.Filled.Download) { ctx ->
        PinnedMusic.setPinned(ctx, pin, !kept)
        if (kept) "No longer kept on this phone" else "Saving to your phone"
    }
}

fun albumMenu(a: Album, nav: Nav) = QuickMenu.Sheet(
    Navidrome.coverUrl(a.coverArt, 300), a.name, a.artist,
    songActions(a.name) { Navidrome.album(a.id).second } + keepAction("album:${a.id}") +
        listOfNotNull(
            if (a.artistId.isEmpty()) null
            else QuickMenu.Action("Go to ${a.artist}", Icons.Filled.Person) { nav.push(Screen.ArtistPage(Artist(a.artistId, a.artist, 0, a.coverArt))); null },
        ),
)

fun playlistMenu(p: Playlist) = QuickMenu.Sheet(
    Navidrome.coverUrl(p.coverArt, 300), p.name, "${p.songCount} songs",
    songActions(p.name) { Navidrome.playlistSongs(p.id) } + keepAction("playlist:${p.id}"),
)

fun mixMenu(m: Mixes.Mix) = QuickMenu.Sheet(Navidrome.coverUrl(m.coverArt, 300), m.title, m.subtitle, songActions(m.title) { m.songs })

fun bookMenu(b: AbsItem): QuickMenu.Sheet {
    val p = Abs.progress[b.id]
    val finished = p?.isFinished == true
    val started = !finished && (p?.progress ?: 0.0) > 0.005
    val wanted = WantToRead.contains(b.id)
    return QuickMenu.Sheet(
        Abs.coverUrl(b.id), b.title, b.author,
        listOfNotNull(
            QuickMenu.Action(if (started) "Resume" else "Play", Icons.Filled.PlayArrow) { ctx -> Playback.resume(ctx, b.id, null); null },
            QuickMenu.Action("Download", Icons.Filled.Download) { ctx ->
                val d = Abs.detail(ctx, b.id)
                val files = d.tracks.map { Downloads.DlFile(it.ino, it.ext, d.item.title) }
                if (Downloads.summary(ctx, b.id, files).complete) "Already on your phone"
                else { Downloads.download(ctx, b.id, files); "Downloading ${b.title}" }
            },
            if (started || finished) null
            else QuickMenu.Action(if (wanted) "Take off Want to Read" else "Want to Read", if (wanted) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd) { WantToRead.toggle(b); null },
            if (b.libraryId.isEmpty()) null
            else QuickMenu.Action("Add to a collection", Icons.AutoMirrored.Filled.PlaylistAdd) { CollectionPicker.book = b; null },
            QuickMenu.Action(if (finished) "Mark as not finished" else "Mark as finished", if (finished) Icons.Filled.Replay else Icons.Filled.TaskAlt) { ctx ->
                Abs.setFinished(b.id, null, b.duration, !finished)
                if (!finished && Prefs.autoDeleteBooks) Downloads.deleteItem(ctx, b.id)
                if (finished) "Back on your shelf" else "Marked as finished"
            },
        ),
    )
}

fun episodeMenu(r: AbsEpisodeRef, nav: Nav): QuickMenu.Sheet {
    val e = r.episode
    val lined = UpNext.contains(e.id)
    val played = Abs.progress[Abs.progressKey(r.item.id, e.id)]?.isFinished == true
    return QuickMenu.Sheet(
        Abs.coverUrl(r.item.id), e.title, r.item.title,
        listOf(
            QuickMenu.Action("Play", Icons.Filled.PlayArrow) { ctx -> Playback.resume(ctx, r.item.id, e.id); null },
            QuickMenu.Action("Episode notes", Icons.AutoMirrored.Filled.Notes) { EpisodeNotes.showing = r; null },
            QuickMenu.Action(if (lined) "Take off Up Next" else "Add to Up Next", Icons.AutoMirrored.Filled.PlaylistAdd) {
                UpNext.toggle(UpNext.Entry(r.item.id, e.id, e.title, r.item.title, e.duration))
                if (lined) null else "Added to Up Next"
            },
            QuickMenu.Action(if (played) "Mark as not played" else "Mark as played", if (played) Icons.Filled.Replay else Icons.Filled.TaskAlt) {
                Abs.setFinished(r.item.id, e.id, e.duration, !played)
                if (played) null else "Marked as played"
            },
            QuickMenu.Action("Go to ${r.item.title}", Icons.Filled.Podcasts) { nav.push(Screen.PodcastPage(r.item)); null },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickMenuHost() {
    CollectionPickerHost()
    PlaylistPickerHost()
    EpisodeNotesHost()
    val sheet = QuickMenu.showing ?: return
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = { QuickMenu.showing = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
        },
    ) { QuickMenuBody(sheet) { a, ctx ->
        QuickMenu.showing = null
        // Outlives the sheet, so a slow server doesn't cancel what you asked for.
        app.homeplay.data.AppScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            val said = try { a.run(ctx) } catch (e: Exception) { "That didn't work. ${friendlyError(e.message ?: "")}" }
            if (said != null) Toast.makeText(ctx, said, Toast.LENGTH_SHORT).show()
        }
    } }
}

@Composable
internal fun QuickMenuBody(sheet: QuickMenu.Sheet, onPick: (QuickMenu.Action, Context) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(sheet.cover, Modifier.size(64.dp), corner = 14.dp, elevation = 8.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(sheet.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sheet.subtitle.isNotEmpty()) Text(sheet.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        sheet.actions.forEach { a ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).clickable { onPick(a, ctx) }.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(a.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(18.dp))
                Text(a.label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
