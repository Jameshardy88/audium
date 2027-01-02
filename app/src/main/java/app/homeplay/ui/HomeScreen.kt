package app.homeplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.homeplay.data.Abs
import app.homeplay.data.AbsEpisodeRef
import app.homeplay.data.AbsItem
import app.homeplay.data.Album
import app.homeplay.data.Goal
import app.homeplay.data.HomeOrder
import app.homeplay.data.ListenLog
import app.homeplay.data.Mixes
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.data.Station
import app.homeplay.data.UpNext
import app.homeplay.data.WantToRead
import app.homeplay.playback.Items
import app.homeplay.playback.LastQueue
import app.homeplay.playback.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.LocalTime

/** Everything Home shows, loaded together. Each part is optional, so one server being down doesn't blank the page. */
data class HomeData(
    val book: AbsItem? = null,
    val books: List<AbsItem> = emptyList(),
    val upNext: UpNext.Entry? = null,
    val episodes: List<AbsEpisodeRef> = emptyList(),
    val podcastLibrary: String = "",
    val mixes: List<Mixes.Mix> = emptyList(),
    val rediscover: List<Album> = emptyList(),
    val station: Station? = null,
    val order: HomeOrder.Result = HomeOrder.Result(HomeOrder.KINDS, null),
    val goal: Goal.Week? = null,
    val weekSeconds: Double = 0.0,
)

/** What was playing last, for the big card at the top. */
data class LastPlayed(val kind: String, val title: String, val subtitle: String, val art: String?, val itemId: String?, val episodeId: String?)

suspend fun loadHome(ctx: android.content.Context): HomeData = coroutineScope {
    val plays = async(Dispatchers.IO) { ListenLog.all() }
    val bookLib = async {
        if (!Prefs.absConfigured) null
        else Prefs.bookLibraryId.ifEmpty { null } ?: runCatching { Abs.libraries("book").firstOrNull()?.id }.getOrNull()
    }
    val podLib = async {
        if (!Prefs.absConfigured || app.homeplay.data.People.kidsMode) null
        else Prefs.podcastLibraryId.ifEmpty { null } ?: runCatching { Abs.libraries("podcast").firstOrNull()?.id }.getOrNull()
    }
    val progress = async { if (Prefs.absConfigured) runCatching { Abs.refreshProgress() }.getOrNull() else null }
    val shelves = async { bookLib.await()?.let { runCatching { Abs.personalized(it) }.getOrNull() }.orEmpty() }
    val episodes = async { podLib.await()?.let { runCatching { Abs.recentEpisodes(it) }.getOrNull() }.orEmpty() }
    val mixes = async { if (Prefs.ndConfigured) runCatching { Mixes.daily(ctx) }.getOrDefault(emptyList()) else emptyList() }
    val random = async { if (Prefs.ndConfigured) runCatching { Navidrome.albums("random", 12) }.getOrDefault(emptyList()) else emptyList() }
    progress.await()
    val p = plays.await()
    val weekStart = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
    val reading = shelves.await().firstOrNull { it.id == "continue-listening" }?.items.orEmpty()
    // Unplayed episodes, newest first.
    val fresh = episodes.await().filter { Abs.progress[Abs.progressKey(it.item.id, it.episode.id)]?.isFinished != true }
    HomeData(
        book = reading.firstOrNull(),
        books = reading,
        upNext = if (app.homeplay.data.People.kidsMode) null else runCatching { UpNext.entries().firstOrNull() }.getOrNull(),
        episodes = fresh,
        podcastLibrary = podLib.await().orEmpty(),
        mixes = mixes.await(),
        rediscover = random.await(),
        station = if (app.homeplay.data.People.kidsMode) null else Playback.lastStation(),
        order = HomeOrder.compute(if (app.homeplay.data.People.kidsMode) p.filter { it.kind == "book" || it.kind == "music" } else p),
        goal = if (Prefs.dailyGoal > 0) Goal.week(p) else null,
        weekSeconds = p.filter { it.started >= weekStart }.sumOf { it.seconds },
    )
}

private fun greeting(now: LocalTime = LocalTime.now()) = when (now.hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..22 -> "Good evening"
    else -> "Late night"
}

private val kindNames = mapOf("book" to "books", "podcast" to "podcasts", "music" to "music", "radio" to "the radio")

@Composable
fun HomeScreen(preview: HomeData? = null, previewLast: LastPlayed? = null) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    ScreenScaffold(
        title = greeting(),
        actions = {
            IconButton(onClick = { nav.push(Screen.Stats("all")) }) { Icon(Icons.Filled.BarChart, "Listening stats", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.SearchAll) }) { Icon(Icons.Filled.Search, "Search everything", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Settings", tint = MaterialTheme.colorScheme.primary) }
            PersonButton()
        },
    ) {
        item {
            Loader("home", day = rememberToday(), skeleton = Skeleton.SHELVES, load = { preview ?: loadHome(ctx) }) { d -> HomeBody(d, previewLast) }
        }
    }
}

@Composable
private fun HomeBody(d: HomeData, previewLast: LastPlayed?) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val snap = rememberSnap()
    val saved by produceState<LastPlayed?>(previewLast) {
        if (previewLast != null) return@produceState
        value = withContext(Dispatchers.IO) {
            LastQueue.load(ctx)?.let { s ->
                val md = s.items[s.index].mediaMetadata
                val ex = md.extras
                LastPlayed(
                    ex?.getString(Items.KIND) ?: "music", md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(),
                    md.artworkUri?.toString(), ex?.getString(Items.ITEM), ex?.getString(Items.EPISODE),
                )
            }
        }
    }
    // What's loaded in the player now wins over what was saved last time.
    val last = snap?.let { LastPlayed(it.kind, it.title, it.subtitle, it.art, it.itemId, null) } ?: saved

    Column {
        d.order.usual?.let { kind ->
            Text(
                "You usually listen to ${kindNames[kind]} around now",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
            )
        }

        BackgroundCard()

        // 1. Jump back in
        if (last != null && last.title.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            val playing = snap?.playWhenReady == true
            HeroCard(
                art = last.art,
                label = if (playing) "PLAYING NOW" else "JUMP BACK IN",
                title = last.title,
                subtitle = last.subtitle,
                playLabel = if (playing) "Open" else "Resume",
                fallbackIcon = if (last.kind == "radio") Icons.Filled.Radio else null,
                onOpen = { if (!playing) Playback.resumeLast(ctx) },
                onPlay = { if (!playing) Playback.resumeLast(ctx) },
            )
        }

        // 2. Today
        TodayStrip(d) { nav.push(Screen.Stats("all")) }

        // 3. Carry on with each type, in time-of-day order
        val lastId = last?.itemId
        val cards = d.order.order.mapNotNull { kind ->
            when (kind) {
                "book" -> (d.books.firstOrNull { it.id != lastId } ?: d.book?.takeIf { lastId == null })?.let { b ->
                    val frac = (Abs.progress[b.id]?.progress ?: 0.0)
                    Carry("BOOK", Abs.coverUrl(b.id), b.title, if (b.duration > 0) timeLeft(b.duration * (1 - frac), b.id) else b.author, frac.toFloat()) {
                        scope.resume(ctx, b.id)
                    }
                }
                "podcast" -> d.upNext?.let { e ->
                    Carry("UP NEXT", Abs.coverUrl(e.itemId), e.title, e.show) { scope.resume(ctx, e.itemId, e.episodeId) }
                } ?: d.episodes.firstOrNull()?.let { r ->
                    Carry("NEW EPISODE", Abs.coverUrl(r.item.id), r.episode.title, r.item.title) { scope.resume(ctx, r.item.id, r.episode.id) }
                }
                "music" -> d.mixes.firstOrNull()?.let { m ->
                    Carry("TODAY'S MIX", Navidrome.coverUrl(m.coverArt, 400), m.title, m.subtitle) { Playback.playSongs(m.songs, 0) }
                }
                "radio" -> d.station?.let { s ->
                    Carry("RADIO", s.logo.ifEmpty { null }, s.name, "Listen live", tint = colourFor(s.name)) { Playback.playStation(s) }
                }
                else -> null
            }
        }
        if (cards.isNotEmpty()) {
            ShelfHeader("Carry On")
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(cards) { CarryCard(it) }
            }
        }

        // 4. The rest, also in time-of-day order
        d.order.order.forEach { kind ->
            when (kind) {
                "music" -> {
                    MixCards(d.mixes)
                    if (d.rediscover.isNotEmpty()) {
                        ShelfHeader("Rediscover") { nav.push(Screen.AlbumList("Rediscover", "random")) }
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(d.rediscover) { a ->
                                CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 140.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) }
                            }
                        }
                    }
                }
                "podcast" -> if (d.episodes.isNotEmpty()) {
                    ShelfHeader("New Episodes") { nav.push(Screen.NewEpisodes(d.podcastLibrary)) }
                    d.episodes.take(3).forEach { r -> EpisodeLine(r) { scope.resume(ctx, r.item.id, r.episode.id) } }
                }
                "book" -> {
                    val want = WantToRead.items
                    if (want.isNotEmpty()) {
                        ShelfHeader("Want to Read")
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(want.take(10)) { b -> BookTile(b, width = 130.dp) }
                        }
                    } else if (d.books.size > 2) {
                        ShelfHeader("Also Listening")
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(d.books.drop(1).take(10)) { b -> BookTile(b, width = 130.dp) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

private class Carry(
    val label: String, val art: String?, val title: String, val sub: String,
    val progress: Float = 0f, val tint: Color? = null, val onPlay: () -> Unit,
)

/** One "carry on" card: cover with a type label and a play button, then the title. */
@Composable
private fun CarryCard(c: Carry) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.width(156.dp).easeIn().pressScale(source, 0.95f).clickable(interactionSource = source, indication = null, onClick = c.onPlay)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            if (c.art != null) Cover(c.art, Modifier.fillMaxWidth().aspectRatio(1f), corner = 18.dp, elevation = 8.dp)
            else Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf((c.tint ?: LimeDeep).copy(alpha = 0.95f), (c.tint ?: LimeDeep).copy(alpha = 0.5f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Radio, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(44.dp)) }
            Surface(shape = RoundedCornerShape(8.dp), color = Ink.copy(alpha = 0.72f), contentColor = Paper, modifier = Modifier.padding(9.dp)) {
                Text(c.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.08.em), modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
            }
            Surface(
                onClick = c.onPlay, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(9.dp).size(40.dp),
            ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, "Play", modifier = Modifier.size(24.dp)) } }
        }
        // Always takes the same space, so titles line up whether or not there's progress to show.
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(if (c.progress > 0f) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)) {
            if (c.progress > 0f) {
                Box(Modifier.fillMaxWidth(c.progress.coerceIn(0f, 1f)).height(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(c.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(c.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Today's goal ring, streak and the week's listening, in one compact strip. */
@Composable
private fun TodayStrip(d: HomeData, onClick: () -> Unit) {
    val goal = Prefs.dailyGoal
    val w = d.goal
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth().easeIn().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (goal > 0 && w != null) {
            val done = w.today >= goal
            GoalRing((w.today / goal).toFloat(), Modifier.size(52.dp), stroke = 6f) {
                if (done) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                else Text("${w.today.toInt()}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (done) "Daily goal reached" else "${(goal - w.today).toInt().coerceAtLeast(1)} min to today's goal",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                val parts = listOfNotNull(
                    w.streak.takeIf { it >= 2 }?.let { "$it-day streak" },
                    "${fmtLong(d.weekSeconds)} this week".takeIf { d.weekSeconds >= 60 },
                )
                Text(parts.joinToString(" · ").ifEmpty { "$goal minutes a day" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(Modifier.weight(1f)) {
                Text("${fmtLong(d.weekSeconds)} this week", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text("Tap for your listening stats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Filled.BarChart, null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EpisodeLine(r: AbsEpisodeRef, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth().easeIn().clickable(onClick = onPlay).padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(Abs.coverUrl(r.item.id), Modifier.size(56.dp), corner = 12.dp, elevation = 4.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.item.title.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.06.em), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.episode.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (r.episode.duration > 0) Text(fmtLong(r.episode.duration), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(onClick = onPlay, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, "Play", modifier = Modifier.size(22.dp)) }
        }
    }
}
