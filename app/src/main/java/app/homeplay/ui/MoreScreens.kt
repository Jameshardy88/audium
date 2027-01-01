package app.homeplay.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.key
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.History
import androidx.compose.ui.unit.em
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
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
                        Abs.libraries("book").plus(if (app.homeplay.data.People.kidsMode) emptyList() else Abs.libraries("podcast")).distinctBy { it.id }
                            .flatMap { lib -> runCatching { Abs.search(lib.id, query) }.getOrDefault(emptyList()) }
                    }.getOrDefault(emptyList())
                }
                val music = async { if (Prefs.ndConfigured) runCatching { Navidrome.search(query) }.getOrNull() else null }
                val radio = async { if (app.homeplay.data.People.kidsMode) emptyList() else runCatching { Radio.search(query) }.getOrDefault(emptyList()).take(8) }
                val found = abs.await().distinctBy { it.id }
                AllResults(found.filter { !it.isPodcast }, found.filter { it.isPodcast }, music.await(), radio.await())
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            busy = false
        }
    }

    var filter by rememberSaveable { mutableStateOf("All") }
    var recents by remember { mutableStateOf(Prefs.recentSearches()) }
    LaunchedEffect(result) {
        val r = result ?: return@LaunchedEffect
        if (!r.isEmpty) { delay(1500); Prefs.addRecentSearch(query); recents = Prefs.recentSearches() }
    }
    val lime = MaterialTheme.colorScheme.primary

    ScreenScaffold(title = "Search") {
        item { SearchField(query, { query = it }, if (app.homeplay.data.People.kidsMode) "Books and music" else "Books, podcasts, music, radio") }
        item {
            Box(Modifier.fillMaxWidth().padding(horizontal = 36.dp).height(3.dp)) {
                androidx.compose.animation.AnimatedVisibility(busy, enter = fadeIn(), exit = fadeOut()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = lime, trackColor = lime.copy(alpha = 0.15f))
                }
            }
        }
        val r = result
        if (r == null) {
            if (!busy) item { SearchStart(recents, onPick = { query = it }, onClear = { Prefs.clearRecentSearches(); recents = emptyList() }) }
            return@ScreenScaffold
        }
        val m = r.music
        val counts = listOf(
            "Books" to r.books.size,
            "Podcasts" to r.podcasts.size,
            "Music" to ((m?.artists?.size ?: 0) + (m?.albums?.size ?: 0) + (m?.songs?.size ?: 0)),
            "Radio" to r.stations.size,
        ).filter { it.second > 0 }
        if (counts.isEmpty()) {
            item { Message("Nothing found for \"$query\". Check the spelling, or try fewer words.") }
            return@ScreenScaffold
        }
        if (filter != "All" && counts.none { it.first == filter }) filter = "All"
        if (counts.size > 1) item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                item { Chip("All", filter == "All") { filter = "All" } }
                items(counts) { (k, n) -> Chip("$k  $n", filter == k) { filter = k } }
            }
        }
        val show = { k: String -> filter == "All" || filter == k }
        if (filter == "All") topResult(r, query)?.let { t -> item { TopResultCard(t) } }
        if (show("Books") && r.books.isNotEmpty()) {
            item { ShelfHeader("Books") }
            item { TileRow(r.books) { BookTile(it) } }
        }
        if (show("Podcasts") && r.podcasts.isNotEmpty()) {
            item { ShelfHeader("Podcasts") }
            item { TileRow(r.podcasts) { BookTile(it) } }
        }
        if (show("Music") && m != null && m.artists.isNotEmpty()) {
            item { ShelfHeader("Artists") }
            item {
                TileRow(m.artists) { a ->
                    CoverTile(Navidrome.coverUrl(a.coverArt, 300), a.name, null, width = 110.dp, circle = true) { nav.push(Screen.ArtistPage(a)) }
                }
            }
        }
        if (show("Music") && m != null && m.albums.isNotEmpty()) {
            item { ShelfHeader("Albums") }
            item {
                TileRow(m.albums) { a ->
                    CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 140.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) }
                }
            }
        }
        if (show("Music") && m != null && m.songs.isNotEmpty()) {
            val songs = m.songs.take(if (filter == "Music") 30 else 8)
            item { ShelfHeader("Songs") }
            songs.forEachIndexed { i, s -> item(key = "song-${s.id}-$i") { SongRow(s, index = null, playing = false) { Playback.playSongs(songs, i) } } }
        }
        if (show("Radio") && r.stations.isNotEmpty()) {
            item { ShelfHeader("Radio") }
            r.stations.forEach { s -> item(key = "st-${s.id}") { StationRow(s, playing = false) } }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

private val AllResults.isEmpty
    get() = books.isEmpty() && podcasts.isEmpty() && stations.isEmpty() &&
        (music == null || (music.artists.isEmpty() && music.albums.isEmpty() && music.songs.isEmpty()))

private class TopResult(val kind: String, val title: String, val sub: String, val art: String?, val circle: Boolean, val open: (Nav) -> Unit)

/** The single best match: an artist or book whose name starts with the search, otherwise the first thing found. */
private fun topResult(r: AllResults, q: String): TopResult? {
    val m = r.music
    fun starts(s: String) = s.startsWith(q.trim(), ignoreCase = true)
    val artist = m?.artists?.firstOrNull { starts(it.name) }?.let { a -> TopResult("ARTIST", a.name, "Artist", Navidrome.coverUrl(a.coverArt, 400), true) { it.push(Screen.ArtistPage(a)) } }
    val book = (r.books.firstOrNull { starts(it.title) } ?: r.books.firstOrNull())?.let { b -> TopResult("BOOK", b.title, b.author, Abs.coverUrl(b.id), false) { it.push(Screen.BookPage(b)) } }
    val album = m?.albums?.firstOrNull()?.let { a -> TopResult("ALBUM", a.name, a.artist, Navidrome.coverUrl(a.coverArt, 400), false) { it.push(Screen.AlbumPage(a)) } }
    val show = r.podcasts.firstOrNull()?.let { p -> TopResult("PODCAST", p.title, p.author, Abs.coverUrl(p.id), false) { it.push(Screen.PodcastPage(p)) } }
    return artist ?: r.books.firstOrNull { starts(it.title) }?.let { book } ?: album ?: book ?: show
}

@Composable
private fun TopResultCard(t: TopResult) {
    val nav = LocalNav.current
    val colors = rememberArtPalette(t.art)
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth().pressScale(source, 0.97f)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf((colors?.getOrNull(0) ?: LimeDeep).copy(alpha = 0.9f), MaterialTheme.colorScheme.surfaceContainer)))
            .clickable(interactionSource = source, indication = null) { t.open(nav) }
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(t.art, Modifier.size(96.dp), corner = if (t.circle) 48.dp else 14.dp, elevation = 10.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("TOP RESULT · ${t.kind}", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.Bold), color = Lime)
                Spacer(Modifier.height(4.dp))
                Text(t.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em), color = Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (t.sub.isNotBlank()) Text(t.sub, style = MaterialTheme.typography.bodyMedium, color = Paper.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Paper.copy(alpha = 0.7f))
        }
    }
}

/** For the screenshot test: a top-result card without searching. */
@Composable
internal fun TopResultPreview(kind: String, title: String, sub: String, art: String?, circle: Boolean) =
    TopResultCard(TopResult(kind, title, sub, art, circle) {})

/** What the search page shows before anything is typed. */
@Composable
internal fun SearchStart(recents: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    val lime = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth()) {
        if (recents.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("RECENT", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.SemiBold), color = lime, modifier = Modifier.weight(1f))
                TextButton(onClick = onClear) { Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            recents.forEach { q ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(q) }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(q, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.AutoMirrored.Filled.CallMade, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = -90f })
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(120.dp).background(Brush.radialGradient(listOf(lime.copy(alpha = 0.22f), Color.Transparent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Search, null, tint = lime, modifier = Modifier.size(30.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Everything, in one place", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text("Books, podcasts, music and radio", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
                val lime = MaterialTheme.colorScheme.primary
                Column {
                    if (list.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(120.dp).background(Brush.radialGradient(listOf(lime.copy(alpha = 0.22f), Color.Transparent))), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.TaskAlt, null, tint = lime, modifier = Modifier.size(30.dp))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("All caught up", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            Text("New episodes from your shows will appear here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    } else {
                        // Summary card with Play all
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .background(Brush.radialGradient(listOf(lime.copy(alpha = 0.12f), Color.Transparent), center = Offset(900f, 0f), radius = 700f))
                                .padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${list.size} new", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em), color = lime)
                                Text("${fmtLong(list.sumOf { it.episode.duration })} to catch up on", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            PillButton("Play all", {
                                val first = list.first()
                                list.drop(1).take(30).forEach { r -> app.homeplay.data.UpNext.add(app.homeplay.data.UpNext.Entry(r.item.id, r.episode.id, r.episode.title, r.item.title, r.episode.duration)) }
                                scope.resume(ctx, first.item.id, first.episode.id)
                                Toast.makeText(ctx, "The rest are in Up Next", Toast.LENGTH_SHORT).show()
                            }, icon = Icons.Filled.PlayArrow, primary = true)
                        }
                        Text(
                            "Swipe an episode left to mark it played",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                        )
                    }
                    val now = System.currentTimeMillis()
                    var lastGroup = ""
                    list.forEach { ref ->
                        val age = now - ref.episode.publishedAt
                        val group = when {
                            ref.episode.publishedAt <= 0 -> "Earlier"
                            age < 86_400_000L -> "Today"
                            age < 7 * 86_400_000L -> "This week"
                            age < 31 * 86_400_000L -> "This month"
                            else -> "Earlier"
                        }
                        if (group != lastGroup) {
                            lastGroup = group
                            Text(
                                group.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.SemiBold),
                                color = lime,
                                modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp),
                            )
                        }
                        val markPlayed = {
                            hidden = hidden + ref.episode.id
                            scope.launch {
                                runCatching { Abs.setFinished(ref.item.id, ref.episode.id, ref.episode.duration, true) }
                                    .onFailure { Toast.makeText(ctx, "Couldn't update: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                            Unit
                        }
                        key(ref.episode.id) {
                            val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { v -> if (v == SwipeToDismissBoxValue.EndToStart) { markPlayed(); true } else false })
                            SwipeToDismissBox(
                                swipe,
                                enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    if (swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(
                                        Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 2.dp).clip(RoundedCornerShape(20.dp)).background(Lime).padding(end = 24.dp),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Played", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Ink)
                                            Spacer(Modifier.width(8.dp))
                                            Icon(Icons.Filled.TaskAlt, null, tint = Ink)
                                        }
                                    }
                                },
                            ) {
                                NewEpisodeRow(ref, dateFormat, onOpen = { nav.push(Screen.PodcastPage(ref.item)) }, onPlay = { scope.resume(ctx, ref.item.id, ref.episode.id) })
                            }
                        }
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

@Composable
private fun NewEpisodeRow(ref: AbsEpisodeRef, dateFormat: SimpleDateFormat, onOpen: () -> Unit, onPlay: () -> Unit) {
    val lime = MaterialTheme.colorScheme.primary
    val p = Abs.progress[Abs.progressKey(ref.item.id, ref.episode.id)]
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onOpen).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(Abs.coverUrl(ref.item.id), Modifier.size(64.dp), corner = 14.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(ref.item.title.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.08.em, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ref.episode.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))
            val bits = listOfNotNull(
                ref.episode.publishedAt.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) },
                when {
                    p != null && p.progress > 0.005 && ref.episode.duration > 0 -> timeLeft(ref.episode.duration * (1 - p.progress), ref.item.id, null)
                    ref.episode.duration > 0 -> fmtLong(ref.episode.duration)
                    else -> null
                },
            )
            Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            NotesPreview(ref)
            if (p != null && p.progress > 0.005) {
                Box(Modifier.padding(top = 6.dp).width(80.dp).height(4.dp).clip(CircleShape).background(lime.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth(p.progress.toFloat().coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(lime))
                }
            }
        }
        UpNextButton(app.homeplay.data.UpNext.Entry(ref.item.id, ref.episode.id, ref.episode.title, ref.item.title, ref.episode.duration))
        val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Surface(
            onClick = onPlay, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.primary,
            interactionSource = source, modifier = Modifier.padding(end = 6.dp).size(42.dp).pressScale(source, 0.88f),
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, "Play", modifier = Modifier.size(24.dp)) }
        }
    }
}

// ---------------------------------------------------------------- radio history (player sheet)

@Composable
fun RadioHistorySheet(stationId: String, stationName: String) {
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val list = RadioHistory.forStation(stationId)
    SheetTitle("Recently Played", "Songs this station has played while you listened")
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
