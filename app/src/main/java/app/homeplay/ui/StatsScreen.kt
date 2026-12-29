package app.homeplay.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.em
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Radio
import app.homeplay.data.Stats
import app.homeplay.data.Stats.Range
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val SECTIONS = listOf("all" to "All", "book" to "Books", "podcast" to "Podcasts", "music" to "Music", "radio" to "Radio")
private fun sectionName(k: String) = SECTIONS.firstOrNull { it.first == k }?.second ?: k

/** One fixed colour per section (checked for colour-blind and contrast safety), stepped for dark and light. */
@Composable
private fun sectionColor(kind: String): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (kind) {
        "book" -> if (dark) Lime else Color(0xFF5F7A0F)
        "podcast" -> if (dark) Paper else Ink
        "music" -> LimeDeep
        else -> PaperDim
    }
}

/** "3h 20m", "45m", "120h". */
fun fmtListen(seconds: Double): String {
    val m = (seconds / 60).roundToInt()
    return when {
        seconds < 30 -> "0m"
        m < 60 -> "${m}m"
        m < 6000 -> "${m / 60}h ${m % 60}m"
        else -> "${m / 60}h"
    }
}

@Composable
fun StatsScreen(start: String, preview: Stats.Data? = null) {
    val ctx = LocalContext.current
    var section by rememberSaveable { mutableStateOf(start) }
    var range by rememberSaveable { mutableStateOf(Range.MONTH) }
    ScreenScaffold(title = "Stats") {
        item {
            ChipRow { SECTIONS.forEach { (k, label) -> item { Chip(label, section == k) { section = k } } } }
            RangePicker(range) { range = it }
        }
        item {
            Loader("stats", skeleton = Skeleton.CARDS, load = { preview ?: Stats.load(ctx) }) { data ->
                val v = remember(data, section, range) { Stats.View(data, section, range) }
                StatsBody(v, data)
            }
        }
    }
}

/** Your year in review, as a slim row under the chart. */
@Composable
private fun YearBanner() {
    val year = app.homeplay.data.YearReview.defaultYear()
    val nav = LocalNav.current
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Lime, LimeDeep)))
            .clickable { nav.push(Screen.YearInReview) }
            .padding(18.dp),
    ) {
        Column {
            Text("Your $year in Review", color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Your year of listening, in a few swipes", color = Ink.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Week, month, year or all time, as one quiet joined-up control. */
@Composable
private fun RangePicker(range: Range, onPick: (Range) -> Unit) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
    ) {
        Range.entries.forEach { r ->
            val on = r == range
            val bg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent, tween(220), label = "range")
            Box(
                Modifier.weight(1f).clip(CircleShape).background(bg).clickable { onPick(r) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (r == Range.ALL) "All" else r.label, maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().easeIn().padding(horizontal = 16.dp, vertical = 6.dp),
    ) { Column(Modifier.padding(18.dp)) { content() } }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun StatsBody(v: Stats.View, data: Stats.Data) {
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        // ---------- Headline
        val lime = MaterialTheme.colorScheme.primary
        val counted = remember(v) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(v) { counted.animateTo(v.total.toFloat(), tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(lime.copy(alpha = 0.12f), Color.Transparent), center = Offset(900f, 0f), radius = 800f))
                .padding(22.dp),
        ) {
            Text("LISTENED", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.SemiBold), color = lime)
            Text(fmtListen(counted.value.toDouble()), style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.035).em), maxLines = 1)
            Text(
                when (v.range) {
                    Range.WEEK -> "listened in the last 7 days"
                    Range.MONTH -> "listened this month"
                    Range.YEAR -> "listened this year"
                    Range.ALL -> "listened in total"
                } + if (v.section == "all") "" else ", ${sectionName(v.section).lowercase()}",
                style = MaterialTheme.typography.bodyLarge,
                color = sub,
            )
            v.change?.let { c ->
                val pct = (kotlin.math.abs(c) * 100).roundToInt()
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = if (c >= 0) lime else MaterialTheme.colorScheme.onSurfaceVariant,
                    border = if (c >= 0) androidx.compose.foundation.BorderStroke(1.dp, lime.copy(alpha = 0.5f)) else null,
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Text(
                        (if (c >= 0) "▲ $pct% more" else "▼ $pct% less") + " than the ${if (v.range == Range.WEEK) "7 days before" else "last ${v.range.noun}"}",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (v.sectionPlays.isEmpty()) {
            Message(
                if (v.section == "music" || v.section == "radio") "Nothing yet. ${sectionName(v.section)} stats start counting as you listen in Audium."
                else "No listening recorded yet."
            )
            GoalCard()
            YearBanner()
            return
        }

        // ---------- Chart
        Card {
            CardTitle(if (v.bucketIsDay) "Day by Day" else if (v.range == Range.YEAR || v.buckets.firstOrNull()?.label?.length != 4) "Month by Month" else "Year by Year")
            ListeningBars(v)
        }
        GoalCard()
        YearBanner()

        // ---------- Tiles
        Row(Modifier.padding(horizontal = 14.dp)) {
            Tile("Daily average", fmtListen(v.dailyAverage), Modifier.weight(1f))
            Tile("Days listened", "${v.listeningDays}" + if (v.range != Range.ALL) " of ${v.daysInRange}" else "", Modifier.weight(1f))
        }
        Row(Modifier.padding(horizontal = 14.dp)) {
            Tile("Current streak", plural(v.streak.first, "day"), Modifier.weight(1f))
            Tile("Longest streak", plural(v.streak.second, "day"), Modifier.weight(1f))
        }
        Row(Modifier.padding(horizontal = 14.dp)) {
            when (v.section) {
                "book" -> {
                    Tile("Books finished", "${v.booksFinished}", Modifier.weight(1f))
                    Tile("Books listened to", "${v.plays.map { it.item }.toSet().size}", Modifier.weight(1f))
                }
                "podcast" -> {
                    Tile("Episodes finished", "${v.episodesFinished}", Modifier.weight(1f))
                    Tile("Shows", "${v.plays.map { it.item }.toSet().size}", Modifier.weight(1f))
                }
                "music" -> {
                    Tile("Songs played", "${v.songPlays}", Modifier.weight(1f))
                    Tile("Artists", "${v.plays.map { it.creator }.filter { it.isNotBlank() }.toSet().size}", Modifier.weight(1f))
                }
                "radio" -> {
                    Tile("Stations", "${v.plays.map { it.item }.toSet().size}", Modifier.weight(1f))
                    Tile("Sessions", "${v.plays.size}", Modifier.weight(1f))
                }
                else -> {
                    Tile("Books finished", "${v.booksFinished}", Modifier.weight(1f))
                    Tile("Songs played", "${v.songPlays}", Modifier.weight(1f))
                }
            }
        }

        // ---------- Split by section
        if (v.section == "all" && v.total > 0) {
            Card {
                CardTitle("Where Your Time Went")
                SplitBar(v.byKind)
                Spacer(Modifier.height(10.dp))
                v.byKind.filter { it.second > 0 }.sortedByDescending { it.second }.forEach { (k, secs) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(sectionColor(k)))
                        Spacer(Modifier.width(10.dp))
                        Text(sectionName(k), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(fmtListen(secs), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${(secs / v.total * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = sub,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(48.dp),
                        )
                    }
                }
            }
        }

        // ---------- Finished
        if (v.finished.any { it.episodeId.isEmpty() } && v.section != "podcast") {
            ShelfHeader("Books Finished")
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val fmt = DateTimeFormatter.ofPattern("d MMM")
                items(v.finished.filter { it.episodeId.isEmpty() }.size) { i ->
                    val f = v.finished.filter { it.episodeId.isEmpty() }[i]
                    Column(Modifier.width(110.dp)) {
                        Cover(Abs.coverUrl(f.itemId), Modifier.size(110.dp), corner = 8.dp)
                        Text(v.titleOf(f.itemId), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        Text(Stats.day(f.at).format(fmt), style = MaterialTheme.typography.labelSmall, color = sub)
                    }
                }
            }
        }

        // ---------- Top lists
        val color = sectionColor(v.section.takeIf { it != "all" } ?: "book")
        when (v.section) {
            "all" -> {
                TopList("Most Listened", v.top(key = { listOf(if (it.kind == "music") it.creator else if (it.kind == "podcast") it.collection.ifEmpty { it.creator } else it.title) }, sub = { l -> sectionName(l.first().kind).removeSuffix("s") }), null) { r ->
                    sectionColor(v.plays.firstOrNull { p -> r.key == (if (p.kind == "music") p.creator else if (p.kind == "podcast") p.collection.ifEmpty { p.creator } else p.title) }?.kind ?: "book")
                }
            }
            "book" -> {
                TopList("Top Books", v.top(key = { listOf(it.title) }, sub = { it.first().creator }, art = { Abs.coverUrl(it.item) }), color)
                TopList("Top Authors", v.top(key = { p -> p.creator.split(", ") }), color)
                TopList("Top Narrators", v.top(key = { p -> p.narrator.split(", ") }), color)
                TopList("Top Genres", v.top(key = { it.genres }), color)
                TopList("Top Series", v.top(key = { listOf(it.collection) }), color)
            }
            "podcast" -> {
                TopList("Top Shows", v.top(key = { listOf(it.collection.ifEmpty { it.creator }) }, art = { Abs.coverUrl(it.item) }), color)
                TopList("Top Episodes", v.top(key = { listOf(it.title) }, sub = { it.first().collection }), color)
                TopList("Top Genres", v.top(key = { it.genres }), color)
            }
            "music" -> {
                TopList("Top Songs", v.topSongs(), color, countLabel = "plays")
                TopList("Top Artists", v.top(key = { listOf(it.creator) }), color)
                TopList("Top Albums", v.top(key = { listOf(it.collection) }, sub = { it.first().creator }), color)
                TopList("Top Genres", v.top(key = { it.genres }), color)
                if (data.topAlbums.isNotEmpty()) {
                    TopList(
                        "Most Played Albums, All Time",
                        data.topAlbums.take(5).map { Stats.Rank(it.id, it.name, it.artist, it.playCount.toDouble(), it.playCount, Navidrome.coverUrl(it.coverArt, 200)) },
                        color,
                        countLabel = "plays",
                        byCount = true,
                    )
                }
            }
            "radio" -> TopList("Top Stations", v.top(key = { listOf(it.creator) }, art = { Radio.byId(it.item)?.logo?.ifEmpty { null } }), color)
        }

        // ---------- When you listen
        if (v.total > 0) {
            Card {
                CardTitle("When You Listen")
                SimpleBars(v.weekdays, if (v.section == "all") MaterialTheme.colorScheme.primary else color)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val most = v.timeOfDay.maxByOrNull { it.second }?.first
                    v.timeOfDay.forEach { (name, secs) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(name, style = MaterialTheme.typography.labelMedium, color = sub)
                            Text(
                                fmtListen(secs),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (name == most) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        // ---------- Records
        if (v.longest != null || v.biggestDay != null) {
            Card {
                CardTitle("Records")
                v.biggestDay?.let { (d, secs) ->
                    RecordRow("Biggest day", "${fmtListen(secs)} on ${d.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy"))}")
                }
                if (v.section != "music") v.longest?.let { p -> RecordRow("Longest session", "${fmtListen(p.seconds)}, ${p.title}") }
            }
        }

        // ---------- Achievements
        ShelfHeader("Achievements")
        val earned = v.achievements.count { it.earned }
        Text(
            "$earned of ${v.achievements.size} earned, across everything you listen to",
            style = MaterialTheme.typography.bodySmall,
            color = sub,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        v.achievements.sortedByDescending { it.earned }.chunked(2).forEach { row ->
            Row(Modifier.padding(horizontal = 14.dp)) {
                row.forEach { a -> AchievementTile(a, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Text(
            buildString {
                append("Music and radio stats count what you play in Audium. ")
                append(if (data.absHistory) "Book and podcast stats include listening in any Audiobookshelf app." else "Book and podcast history from Audiobookshelf couldn't be loaded right now.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = sub,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
        )
        Spacer(Modifier.height(40.dp))
    }
}

private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.padding(5.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AchievementTile(a: Stats.Achievement, modifier: Modifier) {
    val lime = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (a.earned) lime.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (a.earned) lime.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.padding(5.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (a.earned) Lime else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (a.earned) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
                    null,
                    tint = if (a.earned) Ink else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(a.title, style = MaterialTheme.typography.titleSmall, color = if (a.earned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(a.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                if (!a.earned && a.progress.isNotEmpty()) {
                    Text(a.progress, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A ranked list: position, name, time (or plays), and a thin bar against the leader. */
@Composable
private fun TopList(
    title: String,
    ranks: List<Stats.Rank>,
    color: Color?,
    countLabel: String? = null,
    byCount: Boolean = false,
    colorFor: (@Composable (Stats.Rank) -> Color)? = null,
) {
    if (ranks.isEmpty()) return
    ShelfHeader(title)
    val max = ranks.maxOf { if (countLabel != null) it.count.toDouble() else it.seconds }.coerceAtLeast(1.0)
    ranks.forEachIndexed { i, r ->
        val barColor = colorFor?.invoke(r) ?: color ?: MaterialTheme.colorScheme.primary
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${i + 1}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (i < 3) FontWeight.ExtraBold else FontWeight.Medium),
                color = if (i < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(26.dp),
            )
            if (r.art != null) {
                Cover(r.art, Modifier.size(46.dp), corner = 10.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(
                        if (countLabel != null) "${r.count} $countLabel" else fmtListen(r.seconds),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                if (r.sub.isNotEmpty()) {
                    Text(r.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val frac = ((if (countLabel != null) r.count.toDouble() else r.seconds) / max).toFloat().coerceIn(0.02f, 1f)
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(frac).height(5.dp).clip(RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.55f), barColor))))
            }
        }
    }
}

/** Proportion of time per section, with 2px gaps between segments. */
@Composable
private fun SplitBar(parts: List<Pair<String, Double>>) {
    val total = parts.sumOf { it.second }.coerceAtLeast(1.0)
    val colors = parts.map { sectionColor(it.first) }
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val gap = 2.dp.toPx()
        var x = 0f
        val shown = parts.indices.filter { parts[it].second > 0 }
        val usable = size.width - gap * (shown.size - 1).coerceAtLeast(0)
        shown.forEachIndexed { n, i ->
            val w = (parts[i].second / total * usable).toFloat()
            val first = n == 0
            val last = n == shown.lastIndex
            val r = CornerRadius(4.dp.toPx())
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = x, top = 0f, right = x + w, bottom = size.height,
                        topLeftCornerRadius = if (first) r else CornerRadius.Zero,
                        bottomLeftCornerRadius = if (first) r else CornerRadius.Zero,
                        topRightCornerRadius = if (last) r else CornerRadius.Zero,
                        bottomRightCornerRadius = if (last) r else CornerRadius.Zero,
                    )
                )
            }
            drawPath(path, colors[i])
            x += w + gap
        }
    }
}

/** The main chart: one bar per day, month or year. Stacked by section on the "All" page. Tap a bar for its numbers. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ListeningBars(v: Stats.View) {
    var selected by remember(v) { mutableStateOf<Int?>(null) }
    val kinds = listOf("book", "podcast", "music", "radio")
    val colors = kinds.associateWith { sectionColor(it) }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val axis = MaterialTheme.colorScheme.outline
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    val buckets = v.buckets
    val maxRaw = buckets.maxOfOrNull { it.total } ?: 0.0
    // Round the top of the scale up to a tidy number of hours or minutes.
    val top = when {
        maxRaw <= 0 -> 3600.0
        maxRaw < 3600 -> (kotlin.math.ceil(maxRaw / 900) * 900)
        else -> (kotlin.math.ceil(maxRaw / 3600) * 3600)
    }

    // Readout: the tapped bar, or the total
    val grow = remember(v) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(v) { grow.animateTo(1f, tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val s = selected?.let { buckets.getOrNull(it) }
    Text(
        if (s != null) "${s.longLabel}: ${fmtListen(s.total)}" else "Tap a bar for details",
        style = MaterialTheme.typography.labelLarge,
        color = if (s != null) MaterialTheme.colorScheme.onSurface else sub,
    )
    if (s != null && v.section == "all") {
        Text(
            kinds.filter { (s.values[it] ?: 0.0) > 0 }.joinToString(" · ") { "${sectionName(it)} ${fmtListen(s.values[it]!!)}" },
            style = MaterialTheme.typography.labelMedium,
            color = sub,
        )
    }
    Spacer(Modifier.height(10.dp))

    Row {
        Box(Modifier.weight(1f).height(170.dp)) {
            Canvas(
                Modifier.matchParentSize().pointerInput(buckets) {
                    detectTapGestures { pos ->
                        val i = (pos.x / size.width * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                        selected = if (selected == i) null else i
                    }
                }
            ) {
                val h = size.height
                // Recessive gridlines at half and full scale
                listOf(0.5f, 1f).forEach { f ->
                    val y = h - h * f
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                drawLine(axis, Offset(0f, h), Offset(size.width, h), strokeWidth = 1.dp.toPx())

                val slot = size.width / buckets.size.coerceAtLeast(1)
                val barW = (slot * 0.62f).coerceAtMost(28.dp.toPx()).coerceAtLeast(2.dp.toPx())
                val gap = 2.dp.toPx()
                val r = CornerRadius(minOf(4.dp.toPx(), barW / 2))
                buckets.forEachIndexed { i, b ->
                    val x = i * slot + (slot - barW) / 2
                    var y = h
                    val segs = kinds.mapNotNull { k -> b.values[k]?.takeIf { it > 0 }?.let { k to it } }
                    val dim = selected != null && selected != i
                    segs.forEachIndexed { n, (k, secs) ->
                        val segH = (secs / top * h).toFloat() * grow.value
                        val isTop = n == segs.lastIndex
                        val drawH = (segH - if (n > 0) gap else 0f).coerceAtLeast(1f)
                        val bottom = y - if (n > 0) gap else 0f
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = x, top = bottom - drawH, right = x + barW, bottom = bottom,
                                    topLeftCornerRadius = if (isTop) r else CornerRadius.Zero,
                                    topRightCornerRadius = if (isTop) r else CornerRadius.Zero,
                                )
                            )
                        }
                        val c = if (v.section == "all") colors.getValue(k) else colors[v.section] ?: colors.getValue("book")
                        drawPath(path, if (dim) c.copy(alpha = 0.35f) else c)
                        y -= segH
                    }
                }
            }
        }
        // Scale labels
        Column(Modifier.height(170.dp).padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(fmtScale(top), style = MaterialTheme.typography.labelSmall, color = sub)
            Text(fmtScale(top / 2), style = MaterialTheme.typography.labelSmall, color = sub)
            Text("0", style = MaterialTheme.typography.labelSmall, color = sub)
        }
    }
    // Axis labels (only some, so they never collide)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 30.dp)) {
        buckets.forEach { b ->
            Text(b.label, style = MaterialTheme.typography.labelSmall, color = sub, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).wrapContentWidth(unbounded = true))
        }
    }

    // Legend on the stacked chart
    if (v.section == "all") {
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            kinds.filter { k -> v.byKind.any { it.first == k && it.second > 0 } }.forEach { k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(colors.getValue(k)))
                    Spacer(Modifier.width(5.dp))
                    Text(sectionName(k), style = MaterialTheme.typography.labelMedium, color = sub)
                }
            }
        }
    }
}

private fun fmtScale(seconds: Double): String =
    if (seconds >= 3600) "${"%.0f".format(seconds / 3600).let { if (seconds % 3600 == 0.0) it else "%.1f".format(seconds / 3600) }}h" else "${(seconds / 60).roundToInt()}m"

/** A small single-colour bar chart with the value under each label (used for days of the week). */
@Composable
private fun SimpleBars(values: List<Pair<String, Double>>, color: Color) {
    val max = values.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    val best = values.maxByOrNull { it.second }?.first
    val axis = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(80.dp)) {
        val slot = size.width / values.size
        val barW = (slot * 0.5f).coerceAtMost(24.dp.toPx())
        val r = CornerRadius(4.dp.toPx())
        values.forEachIndexed { i, (_, secs) ->
            val bh = (secs / max * size.height).toFloat()
            if (bh > 0) {
                val x = i * slot + (slot - barW) / 2
                drawPath(Path().apply {
                    addRoundRect(RoundRect(x, size.height - bh, x + barW, size.height, topLeftCornerRadius = r, topRightCornerRadius = r))
                }, if (values[i].first == best) color else color.copy(alpha = 0.35f))
            }
        }
        drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        values.forEach { (name, secs) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, style = MaterialTheme.typography.labelSmall, fontWeight = if (name == best) FontWeight.Bold else FontWeight.Normal)
                Text(fmtListen(secs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
