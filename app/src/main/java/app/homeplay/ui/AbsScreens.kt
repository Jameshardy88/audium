package app.homeplay.ui

import app.homeplay.data.MissingBooks
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.PaddingValues
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import app.homeplay.data.UpNext
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import app.homeplay.data.Abs
import app.homeplay.data.WantToRead
import app.homeplay.data.AbsAuthor
import app.homeplay.data.AbsDetail
import app.homeplay.data.AbsEpisodeRef
import app.homeplay.data.AbsItem
import app.homeplay.data.AbsLibrary
import app.homeplay.data.AbsSeries
import app.homeplay.data.Downloads
import app.homeplay.data.Downloads.DlFile
import app.homeplay.data.Downloads.DlState
import app.homeplay.data.Pace
import app.homeplay.data.Prefs
import app.homeplay.data.ServerProgress
import app.homeplay.playback.Playback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun friendlyLabel(id: String, label: String) = when (id) {
    "recommended" -> "Suggested for You"
    "continue-series" -> "Next in Your Series"
    "listen-again" -> "Listen Again"
    "discover" -> "Discover"
    else -> label
}

internal fun CoroutineScope.resume(ctx: Context, itemId: String, episodeId: String? = null) = launch {
    runCatching { Playback.resume(ctx, itemId, episodeId) }
        .onFailure { Toast.makeText(ctx, "Couldn't start: ${it.message}", Toast.LENGTH_LONG).show() }
}

// ---------------------------------------------------------------- tiles

@Composable
fun BookTile(item: AbsItem, width: Dp = 140.dp, showPlay: Boolean = false) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Abs.progress[item.id]
    val sub = when {
        p?.isFinished == true -> "Finished"
        p != null && p.progress > 0.005 && item.duration > 0 -> timeLeft(item.duration * (1 - p.progress), item.id)
        else -> item.author
    }
    CoverTile(
        url = Abs.coverUrl(item.id),
        title = item.title,
        subtitle = sub,
        width = width,
        progress = p?.takeIf { !it.isFinished }?.progress?.toFloat(),
        onPlay = if (showPlay) { { scope.resume(ctx, item.id) } } else null,
        menu = if (item.isPodcast) null else { { bookMenu(item) } },
    ) { nav.push(if (item.isPodcast) Screen.PodcastPage(item) else Screen.BookPage(item)) }
}

@Composable
internal fun EpisodeTile(ref: AbsEpisodeRef, showPlay: Boolean) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Abs.progress[Abs.progressKey(ref.item.id, ref.episode.id)]
    val sub = when {
        p?.isFinished == true -> "Played"
        p != null && p.progress > 0.005 && ref.episode.duration > 0 -> timeLeft(ref.episode.duration * (1 - p.progress), ref.item.id, null)
        else -> ref.item.title
    }
    CoverTile(
        url = Abs.coverUrl(ref.item.id),
        title = ref.episode.title,
        subtitle = sub,
        width = 150.dp,
        progress = p?.takeIf { !it.isFinished }?.progress?.toFloat(),
        onPlay = if (showPlay) { { scope.resume(ctx, ref.item.id, ref.episode.id) } } else null,
        menu = { episodeMenu(ref, it) },
    ) { nav.push(Screen.PodcastPage(ref.item)) }
}

@Composable
private fun SeriesTile(libraryId: String, s: AbsSeries, width: Dp = 140.dp) {
    val nav = LocalNav.current
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        Modifier.width(width).pressScale(source, 0.96f).clickable(interactionSource = source, indication = null) { nav.push(Screen.SeriesPage(libraryId, s)) },
    ) {
        FannedCovers(s.books.take(3).map { Abs.coverUrl(it.id) }, Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(8.dp))
        Text(s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (s.books.isNotEmpty()) Text(if (s.books.size == 1) "1 book" else "${s.books.size} books", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Up to three covers stacked and fanned, like books on a table. */
@Composable
internal fun FannedCovers(urls: List<String?>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val size = maxWidth * 0.74f
        val n = urls.size.coerceAtLeast(1)
        val shown = if (urls.isEmpty()) listOf(null) else urls
        // Back to front: last cover furthest back.
        shown.indices.reversed().forEach { i ->
            val step = if (n == 1) 0f else (i - (n - 1) / 2f)
            Cover(
                shown[i],
                Modifier.size(size)
                    .graphicsLayer {
                        rotationZ = step * 7f
                        translationX = step * (this@BoxWithConstraints.maxWidth.toPx() * 0.12f)
                        translationY = kotlin.math.abs(step) * 6.dp.toPx()
                        scaleX = 1f - kotlin.math.abs(step) * 0.06f
                        scaleY = 1f - kotlin.math.abs(step) * 0.06f
                    },
                corner = 12.dp,
                elevation = if (i == 0) 14.dp else 6.dp,
            )
        }
    }
}

@Composable
private fun AuthorTile(libraryId: String, a: AbsAuthor) {
    val nav = LocalNav.current
    CoverTile(Abs.authorImageUrl(a.id), a.name, null, width = 110.dp, circle = true) {
        nav.push(Screen.AuthorPage(libraryId, a))
    }
}

@Composable
internal fun <T> TileRow(list: List<T>, tile: @Composable (T) -> Unit) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) { items(list) { tile(it) } }
}

// ---------------------------------------------------------------- library picker shared by both tabs

@Composable
private fun LibraryHome(
    mediaType: String,
    offline: List<AbsItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    body: @Composable (libraryId: String) -> Unit,
) {
    Loader(
        cacheKey = "libs-$mediaType",
        skeleton = Skeleton.SHELVES, load = { Abs.libraries(mediaType) },
        error = { msg, retry ->
            Column {
                if (offline.isNotEmpty()) {
                    ShelfHeader("On This Phone")
                    TileRow(offline) { BookTile(it, showPlay = !it.isPodcast) }
                }
                ErrorState("Can't reach Audiobookshelf right now. $msg", retry)
            }
        },
    ) { libs: List<AbsLibrary> ->
        if (libs.isEmpty()) {
            val nav = LocalNav.current
            if (mediaType == "book") Message("No audiobook library found on your Audiobookshelf server.")
            else Message("Your Audiobookshelf server has no podcast library yet. Audium can create it for you.", "Set up podcasts") { nav.push(Screen.PodcastSetup) }
        } else {
            val current = libs.firstOrNull { it.id == selectedId } ?: libs.first()
            Column {
                if (libs.size > 1) {
                    ChipRow { items(libs) { l -> Chip(l.name, l.id == current.id) { onSelect(l.id) } } }
                }
                body(current.id)
            }
        }
    }
}

// ---------------------------------------------------------------- Books tab

@Composable
fun BooksHome() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    ScreenScaffold(
        title = "Books",
        actions = {
            IconButton(onClick = { nav.push(Screen.Stats("book")) }) { Icon(Icons.Filled.BarChart, "Listening stats", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.SearchAll) }) { Icon(Icons.Filled.Search, "Search everything", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Settings", tint = MaterialTheme.colorScheme.primary) }
        },
    ) {
        if (!Prefs.absConfigured) {
            item { Message("Add your Audiobookshelf server in Settings to see your books.", "Open Settings") { nav.push(Screen.SettingsPage("servers")) } }
            return@ScreenScaffold
        }
        item {
            val offline = remember { Downloads.downloadedItems(ctx).filter { !it.isPodcast } }
            var libId by rememberSaveable { mutableStateOf(Prefs.bookLibraryId) }
            LibraryHome("book", offline, libId, { libId = it; Prefs.bookLibraryId = it }) { id -> BooksLibraryBody(id, offline) }
        }
    }
}

@Composable
private fun WantToReadShelf(libraryId: String) {
    val list = WantToRead.items.filter { it.libraryId.isEmpty() || it.libraryId == libraryId }
    if (list.isEmpty()) return
    ShelfHeader("Want to Read")
    TileRow(list) { BookTile(it) }
}

internal data class BooksHomeData(val shelves: List<app.homeplay.data.AbsShelf>, val genres: List<String>)

@Composable
private fun BooksLibraryBody(libraryId: String, offline: List<AbsItem>) {
    val nav = LocalNav.current
    Loader(
        cacheKey = "books-home-$libraryId",
        skeleton = Skeleton.SHELVES, load = {
            coroutineScope {
                val shelves = async { Abs.personalized(libraryId) }
                val filters = async { runCatching { Abs.filterData(libraryId) }.getOrNull() }
                runCatching { Abs.refreshProgress() }
                BooksHomeData(shelves.await(), filters.await()?.genres ?: emptyList())
            }
        },
    ) { d ->
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        Column {
            QuickLinks(listOfNotNull(
                QuickLink("All Books", Icons.AutoMirrored.Filled.LibraryBooks) { nav.push(Screen.BookGrid("All Books", libraryId, null, "media.metadata.title", false)) },
                if (app.homeplay.data.People.kidsMode) null else QuickLink("Recommended", Icons.Filled.AutoAwesome) { nav.push(Screen.Recommended(libraryId)) },
                QuickLink("Series", Icons.Filled.AutoStories) { nav.push(Screen.SeriesList(libraryId)) },
                QuickLink("Authors", Icons.Filled.Person) { nav.push(Screen.AuthorList(libraryId)) },
                QuickLink("Collections", Icons.Filled.CollectionsBookmark) { nav.push(Screen.Collections(libraryId)) },
                QuickLink("In Progress", Icons.Filled.HourglassTop) { nav.push(Screen.BookGrid("In Progress", libraryId, Abs.filter("progress", "in-progress"), "media.metadata.title", false)) },
                QuickLink("New", Icons.Filled.NewReleases) { nav.push(Screen.BookGrid("Recently Added", libraryId, null, "addedAt", true)) },
                QuickLink("Finished", Icons.Filled.TaskAlt) { nav.push(Screen.BookGrid("Finished", libraryId, Abs.filter("progress", "finished"), "media.metadata.title", false)) },
            ))
            val current = d.shelves.firstOrNull { it.id == "continue-listening" }?.items?.firstOrNull()
            if (current != null) {
                val p = Abs.progress[current.id]
                val frac = (p?.progress ?: 0.0).toFloat()
                Spacer(Modifier.height(20.dp))
                HeroCard(
                    art = Abs.coverUrl(current.id),
                    label = "KEEP LISTENING",
                    title = current.title,
                    subtitle = current.author,
                    progress = frac,
                    timeLeft = if (current.duration > 0) timeLeft(current.duration * (1 - frac), current.id) else null,
                    playLabel = "Resume",
                    onOpen = { nav.push(Screen.BookPage(current)) },
                    onPlay = { scope.resume(ctx, current.id) },
                    menu = { bookMenu(current) },
                )
            }
            d.shelves.forEachIndexed { i, shelf ->
                val label = friendlyLabel(shelf.id, shelf.label)
                when {
                    shelf.items.isNotEmpty() -> {
                        val continuing = shelf.id == "continue-listening"
                        val rest = if (continuing) shelf.items.drop(1) else shelf.items
                        if (rest.isNotEmpty()) {
                            ShelfHeader(if (continuing) "Also Listening" else label)
                            TileRow(rest) { BookTile(it, width = if (i <= 1) 160.dp else 140.dp, showPlay = continuing) }
                        }
                    }
                    shelf.series.isNotEmpty() -> {
                        ShelfHeader(label) { nav.push(Screen.SeriesList(libraryId)) }
                        TileRow(shelf.series) { SeriesTile(libraryId, it) }
                    }
                    shelf.authors.isNotEmpty() -> {
                        ShelfHeader(label) { nav.push(Screen.AuthorList(libraryId)) }
                        TileRow(shelf.authors) { AuthorTile(libraryId, it) }
                    }
                }
                if (i == 0) WantToReadShelf(libraryId)
                if (i == 0 && !app.homeplay.data.People.kidsMode) BooksToGetShelf(libraryId)
                if (i == 0 && offline.isNotEmpty()) {
                    ShelfHeader("On This Phone")
                    TileRow(offline) { BookTile(it, showPlay = true) }
                }
            }
            if (d.shelves.isEmpty() && offline.isNotEmpty()) {
                ShelfHeader("On This Phone")
                TileRow(offline) { BookTile(it, showPlay = true) }
            }

            if (d.genres.isNotEmpty()) {
                ShelfHeader("Genres")
                ChipRow {
                    items(d.genres) { g ->
                        Chip(g) { nav.push(Screen.BookGrid(g, libraryId, Abs.filter("genres", g), "media.metadata.title", false)) }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private val bookSorts = listOf(
    "media.metadata.title" to "Title",
    "media.metadata.authorName" to "Author",
    "addedAt" to "Recently added",
    "media.duration" to "Length",
)

@Composable
fun BookGridScreen(s: Screen.BookGrid) {
    val cols = gridColumns()
    var sort by rememberSaveable { mutableStateOf(s.sort) }
    var desc by rememberSaveable { mutableStateOf(s.desc) }
    val list = rememberLazyListState()
    val refresh = remember { PageRefresh() }
    val books = rememberLoaded("grid-${s.libraryId}-${s.filter}-$sort-$desc", refresh) { Abs.items(s.libraryId, s.filter, sort, desc) }
    val all = (books.state as? Load.Ok)?.value
    ScreenScaffold(title = s.title, largeTitle = false, state = list, refresh = refresh, overlay = {
        // Letters only make sense when the list is in order of something with letters.
        if (all != null && (sort == "media.metadata.title" || sort == "media.metadata.authorName")) {
            LetterStrip(remember(all) { all.map { if (sort == "media.metadata.title") it.title else it.author } }, list) { 2 + it / cols }
        }
    }) {
        item {
            if (all == null) CollectionBanner(s.title, emptyList(), null)
            else CollectionBanner(s.title, all.take(3).map { Abs.coverUrl(it.id) }, "${all.size} ${if (all.size == 1) "book" else "books"} · ${fmtLong(all.sumOf { it.duration })}")
        }
        item {
            ChipRow {
                items(bookSorts) { (key, label) ->
                    Chip(label + if (sort == key) (if (desc) " ↓" else " ↑") else "", sort == key) {
                        if (sort == key) desc = !desc else { sort = key; desc = key == "addedAt" }
                    }
                }
            }
        }
        loaded(books, Skeleton.GRID) { found ->
            if (found.isEmpty()) item { Message("Nothing here yet.") }
            else items(found.chunked(cols)) { row -> BookGridRow(row, cols) }
        }
    }
}

/** The top of a genre or collection page: big title, a count, and its first covers fanned out beside a glow. */
@Composable
internal fun CollectionBanner(title: String, covers: List<String?>, sub: String?) {
    val lime = MaterialTheme.colorScheme.primary
    val colors = rememberArtPalette(covers.firstOrNull())
    Box(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 8.dp).fillMaxWidth().height(190.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf((colors?.getOrNull(0) ?: LimeDeep).copy(alpha = 0.55f), MaterialTheme.colorScheme.surfaceContainer)))
            .background(Brush.radialGradient(listOf(lime.copy(alpha = 0.16f), Color.Transparent), center = Offset(0f, 600f), radius = 600f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(28.dp)),
    ) {
        if (covers.isNotEmpty()) {
            FannedCovers(covers, Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(176.dp).graphicsLayer { rotationZ = 4f })
        }
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp).fillMaxWidth(0.58f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em),
                color = Paper,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Lime, maxLines = 1)
        }
    }
}

@Composable
internal fun BookGridRow(row: List<AbsItem>, cols: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        row.forEach { Box(Modifier.weight(1f)) { BookTile(it, width = 1000.dp) } }
        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
fun SeriesListScreen(libraryId: String) {
    val cols = gridColumns()
    ScreenScaffold(title = "Series") {
        item {
            Loader("series-$libraryId", skeleton = Skeleton.GRID, load = { Abs.seriesList(libraryId) }) { list ->
                Column {
                    list.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { Box(Modifier.weight(1f)) { SeriesTile(libraryId, it, width = 1000.dp) } }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SeriesScreen(libraryId: String, series: AbsSeries) {
    ScreenScaffold(title = series.name, largeTitle = false) {
        item {
            Loader("series-books-${series.id}", skeleton = Skeleton.GRID, load = { Abs.seriesBooks(libraryId, series.id) }) { books ->
                val ctx = LocalContext.current
                val scope = rememberCoroutineScope()
                val lime = MaterialTheme.colorScheme.primary
                val colors = rememberArtPalette(books.firstOrNull()?.let { Abs.coverUrl(it.id) })
                val finished = books.count { Abs.progress[it.id]?.isFinished == true }
                Column {
                    Box(Modifier.fillMaxWidth()) {
                        AuroraBackground(colors ?: listOf(LimeDeep, Ink, Color(0xFF1C1D22), LimeDeep), playing = false, modifier = Modifier.matchParentSize())
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            FannedCovers(books.take(3).map { Abs.coverUrl(it.id) }, Modifier.fillMaxWidth(0.72f).aspectRatio(1.05f))
                            Spacer(Modifier.height(10.dp))
                            Text("SERIES", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.14.em, fontWeight = FontWeight.SemiBold), color = lime)
                            Text(
                                series.name,
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                            books.firstOrNull()?.author?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.titleMedium, color = lime)
                            }
                        }
                    }
                    // Series progress
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp).fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("$finished of ${books.size}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (finished > 0) lime else MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.width(8.dp))
                            Text("finished · ${fmtLong(books.sumOf { it.duration })} in all", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            books.forEach { b ->
                                val p = Abs.progress[b.id]
                                val f = when { p?.isFinished == true -> 1f; else -> (p?.progress ?: 0.0).toFloat() }
                                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(lime.copy(alpha = 0.16f))) {
                                    Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(lime))
                                }
                            }
                        }
                    }
                    val next = books.firstOrNull { Abs.progress[it.id]?.isFinished != true }
                    if (next != null) {
                        val started = (Abs.progress[next.id]?.progress ?: 0.0) > 0
                        PillButton(
                            if (started) "Continue: ${next.title}" else if (finished == 0) "Start the series" else "Next: ${next.title}",
                            onClick = { scope.resume(ctx, next.id) },
                            icon = Icons.Filled.PlayArrow,
                            primary = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(54.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    books.forEachIndexed { i, b ->
                        BookListRow(b, number = b.series.substringAfterLast('#', "").trim().ifEmpty { "${i + 1}" }, first = i == 0, last = i == books.lastIndex, isNext = b.id == next?.id)
                    }
                    if (!app.homeplay.data.People.kidsMode) MissingFromSeries(series, books)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Books in the series you don't have: fetched only when asked, then remembered. */
@Composable
private fun MissingFromSeries(series: AbsSeries, owned: List<AbsItem>) {
    val scope = rememberCoroutineScope()
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    var found by remember { mutableStateOf(MissingBooks.saved(series.id)) }
    var busy by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }
    fun check() {
        if (busy) return
        busy = true; trouble = null
        scope.launch {
            runCatching { MissingBooks.check(series, owned) }.onSuccess { found = it }.onFailure { trouble = it.message?.takeIf { m -> m.startsWith("Audible") } ?: friendlyError(it.message ?: "") }
            busy = false
        }
    }
    val r = found
    val missing = remember(r, owned) { r?.let { MissingBooks.stillMissing(it, series.name, owned) }.orEmpty() }
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        for ((label, some) in listOf("Not in Your Library" to missing.filter { !it.notOutYet }, "Coming Soon" to missing.filter { it.notOutYet })) {
            if (some.isEmpty()) continue
            Text(label, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp))
            some.forEach { b ->
                Row(
                    Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Open on Audible") { runCatching { links.openUri(b.link) } }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(b.number, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(40.dp))
                    Spacer(Modifier.width(10.dp))
                    Cover(b.cover.ifEmpty { null }, Modifier.padding(vertical = 8.dp).size(68.dp).graphicsLayer { alpha = 0.6f }, corner = 12.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val date = runCatching { java.time.LocalDate.parse(b.release) }.getOrNull()
                        val whenOut = when {
                            date == null -> ""
                            b.notOutYet -> "Out " + date.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.UK))
                            else -> "${date.year}"
                        }
                        if (whenOut.isNotEmpty()) Text(whenOut, style = MaterialTheme.typography.bodySmall, color = if (b.notOutYet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        val said = when {
            trouble != null -> trouble!!
            busy -> "Checking Audible…"
            r != null && missing.isEmpty() -> "You have every numbered book in this series that Audible lists."
            r != null -> "Tap a book to see it on Audible."
            else -> "See if there are books in this series you don't have, or new ones on the way."
        }
        Text(said, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
        PillButton(
            if (busy) "Checking…" else if (r == null) "Find missing books" else "Check again",
            onClick = { check() }, icon = Icons.Filled.Search,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

/** One book in a series: a numbered stop on a line running down the page. */
@Composable
private fun BookListRow(b: AbsItem, number: String?, first: Boolean = false, last: Boolean = false, isNext: Boolean = false) {
    val nav = LocalNav.current
    val p = Abs.progress[b.id]
    val lime = MaterialTheme.colorScheme.primary
    val done = p?.isFinished == true
    val going = p != null && !done && p.progress > 0.005
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(20.dp))
            .background(if (isNext) lime.copy(alpha = 0.08f) else Color.Transparent)
            .clickable { nav.push(Screen.BookPage(b)) }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The line and the stop
        Box(Modifier.width(40.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val line = MaterialTheme.colorScheme.outlineVariant
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(2.dp).weight(1f).background(if (first) Color.Transparent else line))
                Box(Modifier.width(2.dp).weight(1f).background(if (last) Color.Transparent else line))
            }
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .background(if (done) Lime else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(if (going || isNext) 2.dp else 0.dp, if (going || isNext) lime else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Icon(Icons.Filled.Check, null, tint = Ink, modifier = Modifier.size(16.dp))
                else Text(number ?: "", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = if (going || isNext) lime else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Spacer(Modifier.width(10.dp))
        Cover(Abs.coverUrl(b.id), Modifier.padding(vertical = 10.dp).size(68.dp), corner = 12.dp, elevation = 6.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (isNext) Text(if (going) "LISTENING NOW" else "UP NEXT", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.Bold), color = lime)
            Text(b.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (done) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f) else MaterialTheme.colorScheme.onSurface)
            Text(
                when {
                    done -> "Finished"
                    going -> timeLeft(b.duration * (1 - p!!.progress), b.id)
                    else -> fmtLong(b.duration)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (done) lime else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (going) {
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(0.7f).height(4.dp).clip(CircleShape).background(lime.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth(p!!.progress.toFloat().coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(lime))
                }
            }
        }
    }
}

@Composable
private fun ThinProgress(fraction: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.height(3.dp).clip(CircleShape),
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        drawStopIndicator = {},
        gapSize = 0.dp,
    )
}

@Composable
fun AuthorListScreen(libraryId: String) {
    val nav = LocalNav.current
    val list = rememberLazyListState()
    val refresh = remember { PageRefresh() }
    val authors = rememberLoaded("authors-$libraryId", refresh) { Abs.authors(libraryId) }
    ScreenScaffold(title = "Authors", state = list, refresh = refresh, overlay = {
        val all = (authors.state as? Load.Ok)?.value
        if (all != null) LetterStrip(remember(all) { all.map { it.name } }, list) { 1 + it }
    }) {
        loaded(authors, Skeleton.ROWS) { all ->
            items(all) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.push(Screen.AuthorPage(libraryId, a)) }.padding(horizontal = 20.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(56.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(a.name.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Cover(Abs.authorImageUrl(a.id), Modifier.size(56.dp), shape = CircleShape)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall)
                        Text(if (a.numBooks == 1) "1 book" else "${a.numBooks} books", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun AuthorScreen(libraryId: String, author: AbsAuthor) {
    val cols = gridColumns()
    val scroll = rememberLazyListState()
    ScreenScaffold(title = author.name, largeTitle = false, state = scroll, barAfter = portraitBarAfter()) {
        item {
            Loader("author-${author.id}", skeleton = Skeleton.GRID, load = { Abs.items(libraryId, Abs.filter("authors", author.id)) }) { list ->
                Column {
                    AuthorHero(author, list, scroll)
                    Loader("author-bio-${author.id}", load = { Abs.authorBio(author.id) }, error = { _, _ -> }, loading = {}) { Bio(it) }
                    // Books grouped by series, in reading order, then everything else.
                    val bySeries = list.filter { it.series.isNotEmpty() }
                        .groupBy { it.series.substringBefore(" #").trim() }
                        .mapValues { (_, b) -> b.sortedBy { it.series.substringAfter(" #", "").toDoubleOrNull() ?: 999.0 } }
                    bySeries.forEach { (name, books) ->
                        ShelfHeader(name)
                        TileRow(books) { b ->
                            Box {
                                BookTile(b)
                                b.series.substringAfter(" #", "").takeIf { it.isNotEmpty() }?.let { n ->
                                    Surface(shape = RoundedCornerShape(50), color = Ink.copy(alpha = 0.8f), contentColor = Lime, modifier = Modifier.padding(8.dp)) {
                                        Text("#$n", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                            }
                        }
                    }
                    val others = list.filter { it.series.isEmpty() }
                    if (others.isNotEmpty()) {
                        ShelfHeader(if (bySeries.isEmpty()) "Books" else "Other Books")
                        others.chunked(cols).forEach { row -> BookGridRow(row, cols) }
                    }
                    if (!app.homeplay.data.People.kidsMode) MissingByAuthor(author, list)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun AuthorHero(author: AbsAuthor, books: List<AbsItem>, scroll: androidx.compose.foundation.lazy.LazyListState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lime = MaterialTheme.colorScheme.primary
    val colors = rememberArtPalette(Abs.authorImageUrl(author.id))
    val finished = books.count { Abs.progress[it.id]?.isFinished == true }
    val inProgress = books.filter { val p = Abs.progress[it.id]; p != null && !p.isFinished && p.progress > 0.005 }
        .maxByOrNull { Abs.progress[it.id]?.lastUpdate ?: 0L }
    PortraitHero(Abs.authorImageUrl(author.id, 1000), author.name, "AUTHOR", colors, scroll) {
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.4f))
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val facts = listOf("BOOKS" to "${books.size}", "LISTENING" to fmtLong(books.sumOf { it.duration }), "FINISHED" to "$finished")
            facts.forEachIndexed { i, (k, v) ->
                if (i > 0) Box(Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(k, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.em, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(v, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (i == 2 && finished > 0) lime else MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }
        }
        if (inProgress != null) {
            PillButton(
                "Continue: ${inProgress.title}",
                onClick = { scope.resume(ctx, inProgress.id) },
                icon = Icons.Filled.PlayArrow,
                primary = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- book page

@Composable
fun BookScreen(item: AbsItem) {
    val cover = Abs.coverUrl(item.id)
    ScreenScaffold(title = item.title, largeTitle = false) {
        item {
            PageHero(cover, item.title, item.author, coverFraction = 0.62f)
        }
        item {
            val ctx = LocalContext.current
            Loader(
                "book-${item.id}",
                load = { Abs.detail(ctx, item.id) to runCatching { Abs.progress(item.id, null) }.getOrNull() },
            ) { (d, serverProgress) -> BookBody(d, serverProgress) }
        }
    }
}

@Composable
private fun BookBody(d: AbsDetail, fetched: ServerProgress?) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val tick = rememberTicker()
    val id = d.item.id
    val server = Abs.progress[id] ?: fetched
    val resume = remember(tick, server) { Playback.resumePosition(id, server) }
    val finished = server?.isFinished == true
    val files = remember(d) { d.tracks.map { DlFile(it.ino, it.ext, d.item.title) } }
    val dl = remember(tick, id) { Downloads.summary(ctx, id, files) }
    val total = d.item.duration
    val started = resume > 5 && !finished

    val lime = MaterialTheme.colorScheme.primary
    val current = if (started) d.chapters.indexOfLast { it.start <= resume } else -1
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        if (d.narrator.isNotEmpty()) {
            Narrators(d)
        }
        val places = d.inSeries.map { it to (it.name + if (it.number.isNotEmpty()) ", book ${it.number}" else "") }
            .ifEmpty { if (d.item.series.isEmpty()) emptyList() else listOf(null to d.item.series.replace(" #", ", book ")) }
        places.forEach { (series, label) ->
            val open = series != null && d.item.libraryId.isNotEmpty()
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = lime) {
                    Row(Modifier.clickable(enabled = open, onClickLabel = "Open the series") { nav.push(Screen.SeriesPage(d.item.libraryId, AbsSeries(series!!.id, series.name, emptyList()))) }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.LibraryBooks, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (open) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        // Facts strip
        val facts = listOfNotNull(
            ("LENGTH" to fmtLong(total)).takeIf { total > 0 },
            ("YEAR" to d.year).takeIf { d.year.isNotEmpty() },
            ("CHAPTERS" to "${d.chapters.size}").takeIf { d.chapters.size > 1 },
        )
        if (facts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(20.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                facts.forEachIndexed { i, (k, v) ->
                    if (i > 0) Box(Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(k, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.em, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        if (d.tracks.isEmpty()) {
            Message("This book has no audio files.")
            return@Column
        }

        // Progress card
        if (started && total > 0) {
            val f = (resume / total).toFloat().coerceIn(0f, 1f)
            val speed = Prefs.speedFor(id, d.narrator)
            val usual by androidx.compose.runtime.produceState<Pace.Usual?>(null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Pace.usual(app.homeplay.data.ListenLog.all()) }
            }
            val finish = usual?.let { Pace.finishDay((total - resume) / speed, it) }
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .background(Brush.radialGradient(listOf(lime.copy(alpha = 0.12f), Color.Transparent), center = Offset(900f, 0f), radius = 700f))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${(f * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em), color = lime)
                    Spacer(Modifier.width(10.dp))
                    Text(timeLeft(total - resume, id, d.narrator) + (if (kotlin.math.abs(speed - 1f) > 0.01f) " at ${speedLabel(speed)}" else ""), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 5.dp))
                }
                finish?.let {
                    Text("At your usual pace, you'll finish ${Pace.say(it)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(bottom = 2.dp))
                }
                d.chapters.getOrNull(current)?.let { ch ->
                    Text("You're on: ${ch.title.ifEmpty { "Chapter ${current + 1}" }}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(lime.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(LimeDeep, lime))))
                }
            }
        }

        PillButton(
            text = when {
                started -> "Resume"
                finished -> "Listen Again"
                else -> "Play"
            },
            onClick = { Playback.playBook(ctx, d, if (finished) 0.0 else resume) },
            icon = Icons.Filled.PlayArrow,
            primary = true,
            modifier = Modifier.fillMaxWidth().height(54.dp),
        )
        Spacer(Modifier.height(18.dp))
        // Round action buttons
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            when {
                dl.complete -> RoundAction(Icons.Filled.DownloadDone, "On phone", on = true) { Downloads.deleteItem(ctx, id) }
                dl.active -> RoundAction(Icons.Filled.Download, "Saving ${(dl.fraction * 100).toInt()}%", progress = dl.fraction) {}
                else -> RoundAction(Icons.Filled.Download, "Download") {
                    scope.launch {
                        runCatching { Downloads.download(ctx, id, files) }
                            .onFailure { Toast.makeText(ctx, "Download failed: ${it.message}", Toast.LENGTH_LONG).show() }
                    }
                }
            }
            RoundAction(if (finished) Icons.Filled.Replay else Icons.Filled.TaskAlt, if (finished) "Unfinish" else "Finished", on = finished) {
                scope.launch {
                    runCatching { Abs.setFinished(id, null, total, !finished) }
                        .onSuccess { if (!finished) Finished.show(id); if (!finished && Prefs.autoDeleteBooks) Downloads.deleteItem(ctx, id) }
                        .onFailure { Toast.makeText(ctx, "Couldn't update: ${it.message}", Toast.LENGTH_LONG).show() }
                }
            }
            if (!started && !finished) {
                val wanted = WantToRead.contains(id)
                RoundAction(if (wanted) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd, if (wanted) "On your list" else "Want to Read", on = wanted) { WantToRead.toggle(d.item) }
            }
            if (d.item.libraryId.isNotEmpty()) RoundAction(Icons.Filled.CollectionsBookmark, "Collections") { CollectionPicker.book = d.item }
        }

        if (d.genres.isNotEmpty() && d.item.libraryId.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                d.genres.take(3).forEach { g ->
                    Chip(g) { nav.push(Screen.BookGrid(g, d.item.libraryId, Abs.filter("genres", g), "media.metadata.title", false)) }
                }
            }
        }

        if (d.description.isNotBlank()) {
            var expanded by remember { mutableStateOf(false) }
            Spacer(Modifier.height(24.dp))
            Text("About", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold))
            Spacer(Modifier.height(8.dp))
            Text(
                HtmlCompat.fromHtml(d.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim(),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expanded = !expanded },
            )
            Text(if (expanded) "Less" else "More", style = MaterialTheme.typography.labelLarge, color = lime, modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 6.dp))
        }

        if (d.chapters.size > 1) {
            var all by remember { mutableStateOf(false) }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Chapters", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.weight(1f))
                Text("${d.chapters.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            val start = if (!all && current > 3) current - 2 else 0
            val shown = if (all) d.chapters else d.chapters.drop(start).take(8)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(22.dp)).padding(6.dp),
            ) {
                shown.forEachIndexed { k, ch ->
                    val i = if (all) k else start + k
                    val isNow = i == current
                    val past = current >= 0 && i < current
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (isNow) lime.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { Playback.playBook(ctx, d, ch.start) }.padding(horizontal = 12.dp, vertical = 11.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(30.dp)) {
                                if (isNow) PlayingBars(lime, Modifier.size(14.dp), rememberSnap()?.let { it.itemId == id && it.playWhenReady } == true)
                                else Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (past) 0.5f else 1f))
                            }
                            Text(
                                ch.title.ifEmpty { "Chapter ${i + 1}" },
                                style = MaterialTheme.typography.titleSmall,
                                color = when { isNow -> lime; past -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f); else -> MaterialTheme.colorScheme.onSurface },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(fmt(ch.end - ch.start), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isNow) {
                            val cf = ((resume - ch.start) / (ch.end - ch.start).coerceAtLeast(0.001)).toFloat().coerceIn(0f, 1f)
                            Box(Modifier.padding(start = 30.dp, top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(lime.copy(alpha = 0.18f))) {
                                Box(Modifier.fillMaxWidth(cf).height(4.dp).clip(CircleShape).background(lime))
                            }
                        }
                    }
                }
            }
            if (!all && d.chapters.size > shown.size) {
                Text("Show all ${d.chapters.size} chapters", style = MaterialTheme.typography.labelLarge, color = lime, modifier = Modifier.clickable { all = true }.padding(vertical = 12.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    MoreByAuthor(d)
    Spacer(Modifier.height(24.dp))
}

/** Who reads it. Each name opens everything else they've read. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Narrators(d: AbsDetail) {
    val nav = LocalNav.current
    val names = remember(d.narrator) { d.narrator.split(", ").map { it.trim() }.filter { it.isNotEmpty() } }
    // A full cast can run to dozens.
    var all by remember { mutableStateOf(false) }
    val shown = if (all || names.size <= 4) names else names.take(3)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodyMedium
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text("Narrated by ", style = style, color = quiet, modifier = Modifier.padding(vertical = 8.dp))
        shown.forEachIndexed { i, n ->
            Text(
                n + if (i < shown.lastIndex) ", " else "", style = style.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(enabled = d.item.libraryId.isNotEmpty(), onClickLabel = "More read by $n") {
                    nav.push(Screen.BookGrid("Read by $n", d.item.libraryId, Abs.filter("narrators", n), "media.metadata.title", false))
                }.padding(vertical = 8.dp),
            )
        }
        if (shown.size < names.size) Text(" and ${names.size - shown.size} more", style = style, color = quiet, modifier = Modifier.clickable { all = true }.padding(vertical = 8.dp))
    }
}

/** Other books by the same author, under the book page. */
@Composable
private fun MoreByAuthor(d: AbsDetail) {
    val libId = d.item.libraryId
    val name = d.item.author.split(",").firstOrNull()?.trim().orEmpty()
    if (libId.isEmpty() || name.isEmpty()) return
    val nav = LocalNav.current
    Loader("more-by-$libId-$name", load = {
        val a = Abs.authors(libId).firstOrNull { it.name.equals(name, ignoreCase = true) }
        a to (a?.let { Abs.items(libId, Abs.filter("authors", it.id)) }.orEmpty().filter { it.id != d.item.id })
    }, error = { _, _ -> }, loading = {}) { (author, books) ->
        if (author != null && books.isNotEmpty()) {
            Column {
                ShelfHeader("More by ${author.name}") { nav.push(Screen.AuthorPage(libId, author)) }
                TileRow(books.take(12)) { BookTile(it) }
            }
        } else if (author != null) {
            PillButton("Find more by ${author.name}", onClick = { nav.push(Screen.AuthorPage(libId, author)) }, icon = Icons.Filled.Search, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
        }
    }
}

/** A round button with a label underneath, like the row under a book. */
@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean = false, progress: Float? = null, onClick: () -> Unit) {
    val lime = MaterialTheme.colorScheme.primary
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp)) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (on) lime.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (on) lime else MaterialTheme.colorScheme.onSurface,
            border = if (on) androidx.compose.foundation.BorderStroke(1.dp, lime.copy(alpha = 0.5f)) else null,
            interactionSource = source,
            modifier = Modifier.size(54.dp).pressScale(source, 0.9f),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val smooth by animateFloatAsState(progress ?: 0f, tween(500), label = "dl")
                if (progress != null) CircularProgressIndicator(progress = { smooth }, strokeWidth = 2.dp, color = lime, trackColor = Color.Transparent, modifier = Modifier.size(50.dp))
                Icon(icon, null, modifier = Modifier.size(24.dp))
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) lime else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------------------------------------------------------------- Podcasts tab

@Composable
fun PodcastsHome() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    ScreenScaffold(
        title = "Podcasts",
        actions = {
            if (Prefs.absConfigured) {
                IconButton(onClick = { nav.push(Screen.Stats("podcast")) }) { Icon(Icons.Filled.BarChart, "Listening stats", tint = MaterialTheme.colorScheme.primary) }
            }
            IconButton(onClick = { nav.push(Screen.SearchAll) }) { Icon(Icons.Filled.Search, "Search everything", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Settings", tint = MaterialTheme.colorScheme.primary) }
        },
    ) {
        if (!Prefs.absConfigured) {
            item { Message("Add your Audiobookshelf server in Settings to see your podcasts.", "Open Settings") { nav.push(Screen.SettingsPage("servers")) } }
            return@ScreenScaffold
        }
        item {
            val offline = remember { Downloads.downloadedItems(ctx).filter { it.isPodcast } }
            var libId by rememberSaveable { mutableStateOf(Prefs.podcastLibraryId) }
            LibraryHome("podcast", offline, libId, { libId = it; Prefs.podcastLibraryId = it }) { id -> PodcastLibraryBody(id, offline) }
        }
    }
}

internal data class PodcastHomeData(val shelves: List<app.homeplay.data.AbsShelf>, val shows: List<AbsItem>, val fresh: List<AbsEpisodeRef> = emptyList())

@Composable
private fun PodcastLibraryBody(libraryId: String, offline: List<AbsItem>) {
    val cols = gridColumns()
    val ctx = LocalContext.current
    Loader(
        cacheKey = "pod-home-$libraryId",
        skeleton = Skeleton.SHELVES, load = {
            coroutineScope {
                runCatching { Abs.fixMissingPodcastCovers(libraryId) }
                val shelves = async { runCatching { Abs.personalized(libraryId) }.getOrDefault(emptyList()) }
                val shows = async { Abs.items(libraryId) }
                val fresh = async { runCatching { Abs.recentEpisodes(libraryId) }.getOrDefault(emptyList()) }
                runCatching { Abs.refreshProgress() }
                PodcastHomeData(shelves.await(), shows.await(), fresh.await())
            }
        },
    ) { d ->
        val nav = LocalNav.current
        val scope = rememberCoroutineScope()
        Column {
            QuickLinks(listOf(
                QuickLink("Up Next", Icons.AutoMirrored.Filled.PlaylistPlay) { nav.push(Screen.UpNext) },
                QuickLink("New Episodes", Icons.Filled.NewReleases) { nav.push(Screen.NewEpisodes(libraryId)) },
                QuickLink("Find Podcasts", Icons.Filled.AddCircleOutline) { nav.push(Screen.PodcastSearch) },
            ))
            val continuing = d.shelves.firstOrNull { it.id == "continue-listening" }?.episodes.orEmpty()
            val heroEp = continuing.firstOrNull() ?: unplayed(d.fresh).firstOrNull()
            if (heroEp != null) {
                val p = Abs.progress[Abs.progressKey(heroEp.item.id, heroEp.episode.id)]
                val frac = (p?.progress ?: 0.0).toFloat()
                Spacer(Modifier.height(20.dp))
                HeroCard(
                    art = Abs.coverUrl(heroEp.item.id),
                    label = if (frac > 0.005f) "CONTINUE LISTENING" else "NEW EPISODE",
                    title = heroEp.episode.title,
                    subtitle = heroEp.item.title,
                    progress = if (frac > 0.005f) frac else null,
                    timeLeft = if (frac > 0.005f && heroEp.episode.duration > 0) timeLeft(heroEp.episode.duration * (1 - frac), heroEp.item.id, null) else null,
                    playLabel = if (frac > 0.005f) "Resume" else "Play",
                    onOpen = { nav.push(Screen.PodcastPage(heroEp.item)) },
                    onPlay = { scope.resume(ctx, heroEp.item.id, heroEp.episode.id) },
                    menu = { episodeMenu(heroEp, it) },
                )
            }
            val newOnes = unplayed(d.fresh).filter { e -> e.episode.id != heroEp?.episode?.id && d.shelves.none { it.id == "continue-listening" && it.episodes.any { x -> x.episode.id == e.episode.id } } }
            if (newOnes.isNotEmpty()) {
                ShelfHeader("New Episodes") { nav.push(Screen.NewEpisodes(libraryId)) }
                TileRow(newOnes.take(15)) { EpisodeTile(it, showPlay = true) }
            }
            d.shelves.filter { it.episodes.isNotEmpty() && it.id != "newest-episodes" }.forEach { shelf ->
                val eps = shelf.episodes.filter { it.episode.id != heroEp?.episode?.id }
                if (eps.isNotEmpty()) {
                    ShelfHeader(if (shelf.id == "continue-listening") "Also Listening" else friendlyLabel(shelf.id, shelf.label))
                    TileRow(eps) { EpisodeTile(it, showPlay = true) }
                }
            }
            if (offline.isNotEmpty()) {
                ShelfHeader("On This Phone")
                TileRow(offline) { BookTile(it) }
            }
            ShelfHeader("Your Shows")
            d.shows.chunked(cols).forEach { row -> BookGridRow(row, cols) }
        }
    }
}

// ---------------------------------------------------------------- podcast page

@Composable
fun PodcastScreen(item: AbsItem) {
    val cover = Abs.coverUrl(item.id)
    val ctx = LocalContext.current
    ScreenScaffold(title = item.title, largeTitle = false) {
        item {
            PageHero(cover, item.title, item.author, coverFraction = 0.52f)
        }
        item {
            Loader("podcast-${item.id}", load = { Abs.detail(ctx, item.id) }) { d -> PodcastBody(d) }
        }
    }
}

@Composable
private fun PodcastBody(d: AbsDetail) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tick = rememberTicker()
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val playingId = rememberSnap()?.mediaId

    val lime = MaterialTheme.colorScheme.primary
    var filter by rememberSaveable(d.item.id) { mutableStateOf("All") }
    Column {
        val latest = d.episodes.firstOrNull()
        val unplayedCount = d.episodes.count { Abs.progress[Abs.progressKey(d.item.id, it.id)]?.isFinished != true }
        Text(
            "${d.episodes.size} episode${if (d.episodes.size == 1) "" else "s"}" + if (unplayedCount > 0) " · $unplayedCount unplayed" else " · all played",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textAlign = TextAlign.Center,
        )
        if (latest != null) {
            PillButton(
                "Latest Episode",
                onClick = { Playback.playEpisode(ctx, d, latest, Playback.resumePosition(Abs.progressKey(d.item.id, latest.id), Abs.progress[Abs.progressKey(d.item.id, latest.id)])) },
                icon = Icons.Filled.PlayArrow,
                primary = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        if (d.description.isNotBlank()) {
            var expanded by remember { mutableStateOf(false) }
            Column(Modifier.clickable { expanded = !expanded }.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text(
                    HtmlCompat.fromHtml(d.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(if (expanded) "Less" else "More", style = MaterialTheme.typography.labelLarge, color = lime, modifier = Modifier.padding(top = 4.dp))
            }
        }
        ShelfHeader("Episodes")
        val filters = listOf("All", "Unplayed", "In progress", "On phone")
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            items(filters) { f -> Chip(f, filter == f) { filter = f } }
        }
        val shown = d.episodes.filter { ep ->
            val p = Abs.progress[Abs.progressKey(d.item.id, ep.id)]
            when (filter) {
                "Unplayed" -> p?.isFinished != true
                "In progress" -> p != null && !p.isFinished && p.progress > 0.005
                "On phone" -> Downloads.state(ctx, d.item.id, ep.ino, ep.ext) == DlState.Done
                else -> true
            }
        }
        if (shown.isEmpty()) {
            Text(
                when (filter) { "Unplayed" -> "You've played every episode."; "In progress" -> "Nothing half-finished."; "On phone" -> "No episodes saved on this phone."; else -> "No episodes yet." },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
        }
        shown.forEach { ep ->
            val key = Abs.progressKey(d.item.id, ep.id)
            val p = Abs.progress[key]
            val state = remember(tick, ep.id) { Downloads.state(ctx, d.item.id, ep.ino, ep.ext) }
            val playing = playingId == "absp:${d.item.id}:${ep.id}"
            val played = p?.isFinished == true
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(if (playing) lime.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable { Playback.playEpisode(ctx, d, ep, Playback.resumePosition(key, p)) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (ep.publishedAt > 0) {
                    Text(
                        dateFormat.format(Date(ep.publishedAt)).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.em, fontWeight = FontWeight.SemiBold),
                        color = if (playing) lime else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    ep.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = when { playing -> lime; played -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f); else -> MaterialTheme.colorScheme.onSurface },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                NotesPreview(AbsEpisodeRef(d.item, ep), Modifier.padding(bottom = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (playing) Lime else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (playing) Ink else if (played) MaterialTheme.colorScheme.onSurfaceVariant else lime,
                    ) {
                        Row(Modifier.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (playing) PlayingBars(Ink, Modifier.size(14.dp), rememberSnap()?.playWhenReady == true)
                            else Icon(if (played) Icons.Filled.Check else Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                when {
                                    played -> "Played"
                                    p != null && p.progress > 0.005 -> timeLeft(ep.duration * (1 - p.progress), d.item.id, null)
                                    else -> fmtLong(ep.duration)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                    if (p != null && !played && p.progress > 0.005) {
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width(56.dp).height(4.dp).clip(CircleShape).background(lime.copy(alpha = 0.18f))) {
                            Box(Modifier.fillMaxWidth(p.progress.toFloat().coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(lime))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    UpNextButton(UpNext.Entry(d.item.id, ep.id, ep.title, d.item.title, ep.duration))
                    when (state) {
                        DlState.Done -> IconButton(onClick = { Downloads.deleteFile(ctx, d.item.id, ep.ino, ep.ext) }) {
                            Icon(Icons.Filled.DownloadDone, "Saved on phone, tap to remove", tint = lime)
                        }
                        is DlState.Active -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            val smooth by animateFloatAsState(state.fraction, tween(500), label = "dl")
                            CircularProgressIndicator(progress = { smooth }, strokeWidth = 2.dp, color = lime, trackColor = lime.copy(alpha = 0.18f), modifier = Modifier.size(22.dp))
                        }
                        DlState.None -> IconButton(onClick = {
                            scope.launch {
                                runCatching { Downloads.download(ctx, d.item.id, listOf(DlFile(ep.ino, ep.ext, ep.title))) }
                                    .onFailure { Toast.makeText(ctx, "Download failed: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        }) {
                            Icon(Icons.Filled.Download, "Save to phone", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
