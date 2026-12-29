package app.homeplay.ui

import android.content.Intent
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.MainActivity
import app.homeplay.data.Abs
import app.homeplay.data.AbsEpisodeRef
import app.homeplay.data.AbsItem
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.data.Radio
import app.homeplay.data.RadioHistory
import app.homeplay.data.ServerStatus
import app.homeplay.data.Station
import app.homeplay.data.WantToRead
import app.homeplay.playback.Playback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- server status bar

@Composable
fun ServerBanner(onOpenSettings: () -> Unit) {
    val issue = ServerStatus.issue ?: return
    val ctx = LocalContext.current
    val login = issue.title.contains("login")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable { if (login) onOpenSettings() else ServerStatus.checkSoon(ctx) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.CloudOff, null, tint = Lime, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(issue.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Text(issue.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- search everything

private data class AllResults(
    val books: List<AbsItem>,
    val podcasts: List<AbsItem>,
    val music: Navidrome.SearchResult?,
    val stations: List<Station>,
)

@Composable
fun SearchAllScreen() {
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<AllResults?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        if (query.isBlank()) { result = null; return@LaunchedEffect }
        delay(400)
        busy = true
        try {
            result = coroutineScope {
                val abs = async {
                    if (!Prefs.absConfigured) emptyList() else runCatching {
                        Abs.libraries("book").plus(Abs.libraries("podcast")).distinctBy { it.id }
                            .flatMap { lib -> runCatching { Abs.search(lib.id, query) }.getOrDefault(emptyList()) }
                    }.getOrDefault(emptyList())
                }
                val music = async { if (Prefs.ndConfigured) runCatching { Navidrome.search(query) }.getOrNull() else null }
                val radio = async { runCatching { Radio.search(query) }.getOrDefault(emptyList()).take(8) }
                val found = abs.await().distinctBy { it.id }
                AllResults(found.filter { !it.isPodcast }, found.filter { it.isPodcast }, music.await(), radio.await())
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            busy = false
        }
    }

    ScreenScaffold(title = "Search") {
        item { SearchField(query, { query = it }, "Books, podcasts, music, radio") }
        val r = result
        if (r == null) {
            if (busy) item { Message("Searching…") }
            return@ScreenScaffold
        }
        if (r.books.isNotEmpty()) {
            item { ShelfHeader("Books") }
            item { TileRow(r.books) { BookTile(it) } }
        }
        if (r.podcasts.isNotEmpty()) {
            item { ShelfHeader("Podcasts") }
            item { TileRow(r.podcasts) { BookTile(it) } }
        }
        val m = r.music
        if (m != null && m.artists.isNotEmpty()) {
            item { ShelfHeader("Artists") }
            item {
                TileRow(m.artists) { a ->
                    CoverTile(Navidrome.coverUrl(a.coverArt, 300), a.name, null, width = 110.dp, circle = true) { nav.push(Screen.ArtistPage(a)) }
                }
            }
        }
        if (m != null && m.albums.isNotEmpty()) {
            item { ShelfHeader("Albums") }
            item {
                TileRow(m.albums) { a ->
                    CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 140.dp) { nav.push(Screen.AlbumPage(a)) }
                }
            }
        }
        if (m != null && m.songs.isNotEmpty()) {
            val songs = m.songs.take(15)
            item { ShelfHeader("Songs") }
            songs.forEachIndexed { i, s -> item(key = "song-${s.id}-$i") { SongRow(s, index = null, playing = false) { Playback.playSongs(songs, i) } } }
        }
        if (r.stations.isNotEmpty()) {
            item { ShelfHeader("Radio") }
            r.stations.forEach { s -> item(key = "st-${s.id}") { StationRow(s, playing = false) } }
        }
        val nothing = r.books.isEmpty() && r.podcasts.isEmpty() && r.stations.isEmpty() &&
            (m == null || (m.artists.isEmpty() && m.albums.isEmpty() && m.songs.isEmpty()))
        if (nothing) item { Message("Nothing found for \"$query\".") }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

// ---------------------------------------------------------------- new episodes

/** Unplayed episodes from the newest list, for the Podcasts tab shelf and the full page. */
internal fun unplayed(list: List<AbsEpisodeRef>) =
    list.filter { Abs.progress[Abs.progressKey(it.item.id, it.episode.id)]?.isFinished != true }

@Composable
fun NewEpisodesScreen(libraryId: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    val dateFormat = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    ScreenScaffold(title = "New Episodes") {
        item {
            Loader("new-eps-$libraryId", load = {
                runCatching { Abs.refreshProgress() }
                Abs.recentEpisodes(libraryId)
            }) { all ->
                val list = unplayed(all).filter { it.episode.id !in hidden }
                Column {
                    if (list.isEmpty()) Message("You're all caught up. New episodes from your shows will appear here.")
                    list.forEach { ref ->
                        val p = Abs.progress[Abs.progressKey(ref.item.id, ref.episode.id)]
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.push(Screen.PodcastPage(ref.item)) }.padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(Abs.coverUrl(ref.item.id), Modifier.size(56.dp), corner = 8.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ref.episode.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val bits = listOfNotNull(
                                    ref.item.title,
                                    ref.episode.publishedAt.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) },
                                    when {
                                        p != null && p.progress > 0.005 && ref.episode.duration > 0 -> "${fmtLong(ref.episode.duration * (1 - p.progress))} left"
                                        ref.episode.duration > 0 -> fmtLong(ref.episode.duration)
                                        else -> null
                                    },
                                )
                                Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = {
                                hidden = hidden + ref.episode.id
                                scope.launch {
                                    runCatching { Abs.setFinished(ref.item.id, ref.episode.id, ref.episode.duration, true) }
                                        .onFailure { Toast.makeText(ctx, "Couldn't update: ${it.message}", Toast.LENGTH_LONG).show() }
                                }
                            }) { Icon(Icons.Filled.TaskAlt, "Mark played", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            UpNextButton(app.homeplay.data.UpNext.Entry(ref.item.id, ref.episode.id, ref.episode.title, ref.item.title, ref.episode.duration))
                            IconButton(onClick = { scope.resume(ctx, ref.item.id, ref.episode.id) }) {
                                Icon(Icons.Filled.PlayArrow, "Play", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 90.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- radio history (player sheet)

@Composable
fun RadioHistorySheet(stationId: String, stationName: String) {
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val list = RadioHistory.forStation(stationId)
    Text("Recently Played", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    if (list.isEmpty()) {
        Text(
            "Songs $stationName announces while you listen will be listed here. Some stations don't send song names.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        return
    }
    LazyColumn(Modifier.fillMaxWidth().height(460.dp)) {
        items(list) { e ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(12.dp))
                Text(time.format(Date(e.at)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

// ---------------------------------------------------------------- backup and restore

private const val BACKUP_VERSION = 1

@Composable
fun BackupGroup() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val stamp = remember { SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date()) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching {
                val o = JSONObject().put("audiumBackup", BACKUP_VERSION).put("settings", Prefs.exportAll())
                val files = JSONObject()
                listOf("radio-history.json").forEach { name ->
                    val f = File(ctx.filesDir, name)
                    if (f.exists()) files.put(name, f.readText())
                }
                o.put("files", files)
                val db = ctx.getDatabasePath("listening.db")
                if (db.exists()) o.put("listeningDb", Base64.encodeToString(db.readBytes(), Base64.NO_WRAP))
                ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(o.toString().toByteArray()) }
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                Toast.makeText(ctx, if (ok.isSuccess) "Backup saved" else "Couldn't save: ${ok.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching {
                val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                val o = JSONObject(text)
                require(o.has("audiumBackup")) { "That isn't an Audium backup file" }
                Prefs.importAll(o.getJSONObject("settings"))
                o.optJSONObject("files")?.let { files ->
                    for (name in files.keys()) if (!name.contains('/')) File(ctx.filesDir, name).writeText(files.getString(name))
                }
                o.optString("listeningDb").takeIf { it.isNotEmpty() }?.let { b64 ->
                    val db = ctx.getDatabasePath("listening.db")
                    db.parentFile?.mkdirs()
                    db.writeBytes(Base64.decode(b64, Base64.NO_WRAP))
                    File(db.path + "-journal").delete()
                    File(db.path + "-wal").delete()
                    File(db.path + "-shm").delete()
                }
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (ok.isSuccess) {
                    Toast.makeText(ctx, "Restored. Audium is restarting…", Toast.LENGTH_LONG).show()
                    delay(1200)
                    val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    ctx.startActivity(i)
                    android.os.Process.killProcess(android.os.Process.myPid())
                } else {
                    Toast.makeText(ctx, "Couldn't restore: ${ok.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    GroupTitle("BACKUP")
    Group {
        Column {
            Text("Save backup", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable { save.launch("Audium backup $stamp.json") }.padding(16.dp))
            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text("Restore from backup", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable { restore.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }.padding(16.dp))
        }
    }
    GroupFooter("Saves your servers and logins, settings, radio stations, Want to Read list, speeds and music listening history to one file. Keep it somewhere safe (such as Google Drive), as it includes your passwords. On a new phone, install Audium and tap Restore. Downloads aren't included.")
}

// ---------------------------------------------------------------- updates

@Composable
fun UpdateBanner() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = app.homeplay.data.Updater.state
    val release = when (st) {
        is app.homeplay.data.Updater.State.Available -> st.release
        is app.homeplay.data.Updater.State.Downloading -> st.release
        else -> return
    }
    if (release.version == Prefs.skippedUpdate && st !is app.homeplay.data.Updater.State.Downloading) return
    var hidden by remember(release.version) { mutableStateOf(false) }
    if (hidden) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { if (st !is app.homeplay.data.Updater.State.Downloading) scope.launch { app.homeplay.data.Updater.downloadAndInstall(ctx, release) } }
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Audium ${release.version} is ready", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (st is app.homeplay.data.Updater.State.Downloading) "Downloading… ${(st.fraction * 100).toInt()}%" else "Tap to update",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (st !is app.homeplay.data.Updater.State.Downloading) {
            IconButton(onClick = { app.homeplay.data.Updater.dismiss(release); hidden = true }) {
                Icon(Icons.Filled.Close, "Later", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun UpdatesGroup() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = app.homeplay.data.Updater.state
    GroupTitle("UPDATES")
    Group {
        Column {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("This version", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(app.homeplay.data.Updater.current, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            val (label, action) = when (st) {
                is app.homeplay.data.Updater.State.Available -> "Update to ${st.release.version}" to { scope.launch { app.homeplay.data.Updater.downloadAndInstall(ctx, st.release) }; Unit }
                is app.homeplay.data.Updater.State.Downloading -> "Downloading… ${(st.fraction * 100).toInt()}%" to {}
                app.homeplay.data.Updater.State.Checking -> "Checking…" to {}
                else -> "Check for updates" to { scope.launch { app.homeplay.data.Updater.check(force = true) }; Unit }
            }
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable { action() }.padding(16.dp))
        }
    }
    val footer = when (st) {
        is app.homeplay.data.Updater.State.Available -> "What's new in ${st.release.version}:\n" + st.release.notes.ifEmpty { "Fixes and improvements." }
        app.homeplay.data.Updater.State.UpToDate -> "You're on the latest version."
        is app.homeplay.data.Updater.State.Failed -> st.message
        else -> "Audium checks for a new version each time you open it (at most every few hours). The first time you update, Android asks you to allow Audium to install apps."
    }
    GroupFooter(footer)
}
