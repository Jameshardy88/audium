package app.homeplay.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Works out listening stats from Audium's own log plus Audiobookshelf's history. */
object Stats {
    data class Finished(val itemId: String, val episodeId: String, val at: Long)
    data class Data(val plays: List<Play>, val finished: List<Finished>, val topAlbums: List<Album>, val absHistory: Boolean)

    suspend fun load(ctx: Context): Data = coroutineScope {
        val abs = async {
            if (!Prefs.absConfigured) null
            else runCatching { Abs.listeningSessions(ctx) }.getOrNull()
        }
        val progress = async { if (Prefs.absConfigured) runCatching { Abs.refreshProgress() }.getOrDefault(Abs.progress) else emptyMap() }
        val albums = async { if (Prefs.ndConfigured) runCatching { Navidrome.albums("frequent", 10) }.getOrDefault(emptyList()) else emptyList() }
        val local = ListenLog.all()
        // Sessions Audium already sent to Audiobookshelf are counted from the phone's own log.
        val other = abs.await().orEmpty().filterNot { it.id.startsWith("audium-") }
        val finished = progress.await().mapNotNull { (key, p) ->
            if (!p.isFinished || p.finishedAt <= 0) return@mapNotNull null
            val parts = key.split("/")
            Finished(parts[0], parts.getOrElse(1) { "" }, p.finishedAt)
        }
        Data((local + other).sortedBy { it.started }, finished, albums.await().filter { it.playCount > 0 }, abs.await() != null)
    }

    enum class Range(val label: String, val noun: String) {
        WEEK("Week", "week"), MONTH("Month", "month"), YEAR("Year", "year"), ALL("All Time", "")
    }

    data class Bucket(val label: String, val longLabel: String, val values: Map<String, Double>) {
        val total get() = values.values.sum()
    }

    data class Rank(val key: String, val name: String, val sub: String, val seconds: Double, val count: Int, val art: String?)

    data class Achievement(val title: String, val detail: String, val earned: Boolean, val progress: String)

    private val zone: ZoneId get() = ZoneId.systemDefault()
    fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    private fun startOf(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    /** Everything one stats page shows, for one section ("all", "book", "podcast", "music", "radio") and range. */
    class View(data: Data, val section: String, val range: Range, today: LocalDate = LocalDate.now()) {
        val sectionPlays = data.plays.filter { section == "all" || it.kind == section }

        private val from: LocalDate
        private val to: LocalDate = today
        private val prevFrom: LocalDate?
        private val prevTo: LocalDate?

        init {
            when (range) {
                Range.WEEK -> { from = today.minusDays(6); prevFrom = from.minusDays(7); prevTo = from.minusDays(1) }
                Range.MONTH -> { from = today.withDayOfMonth(1); prevFrom = from.minusMonths(1); prevTo = from.minusDays(1) }
                Range.YEAR -> { from = today.withDayOfYear(1); prevFrom = from.minusYears(1); prevTo = from.minusDays(1) }
                Range.ALL -> { from = sectionPlays.firstOrNull()?.let { day(it.started) } ?: today; prevFrom = null; prevTo = null }
            }
        }

        private fun inRange(p: Play, a: LocalDate, b: LocalDate) = p.started >= startOf(a) && p.started < startOf(b.plusDays(1))

        val plays = sectionPlays.filter { inRange(it, from, to) }
        val total = plays.sumOf { it.seconds }
        val previous: Double? = if (prevFrom != null && prevTo != null) sectionPlays.filter { inRange(it, prevFrom, prevTo) }.sumOf { it.seconds } else null
        val change: Double? = previous?.takeIf { it > 60 }?.let { (total - it) / it }

        private val byDay: Map<LocalDate, Double> = plays.groupBy { day(it.started) }.mapValues { (_, v) -> v.sumOf { it.seconds } }
        val daysInRange = (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1).toInt().coerceAtLeast(1)
        val listeningDays = byDay.count { it.value >= 60 }
        val dailyAverage = total / daysInRange
        val biggestDay: Pair<LocalDate, Double>? = byDay.maxByOrNull { it.value }?.toPair()
        val longest: Play? = plays.maxByOrNull { it.seconds }

        val buckets: List<Bucket> = run {
            fun sum(list: List<Play>) = list.groupBy { it.kind }.mapValues { (_, v) -> v.sumOf { it.seconds } }
            when (range) {
                Range.WEEK, Range.MONTH -> {
                    val days = (0 until daysInRange).map { from.plusDays(it.toLong()) }
                    val grouped = plays.groupBy { day(it.started) }
                    days.map { d ->
                        val label = if (range == Range.WEEK) d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        else if (d.dayOfMonth == 1 || d.dayOfMonth % 7 == 1) d.dayOfMonth.toString() else ""
                        Bucket(label, "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}", sum(grouped[d].orEmpty()))
                    }
                }
                Range.YEAR -> {
                    val grouped = plays.groupBy { day(it.started).monthValue }
                    (1..12).map { m ->
                        val name = java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        Bucket(name.take(1), "$name ${from.year}", sum(grouped[m].orEmpty()))
                    }
                }
                Range.ALL -> {
                    val months = java.time.temporal.ChronoUnit.MONTHS.between(from.withDayOfMonth(1), to.withDayOfMonth(1)).toInt() + 1
                    if (months <= 24) {
                        val grouped = plays.groupBy { day(it.started).withDayOfMonth(1) }
                        (0 until months).map { i ->
                            val m = from.withDayOfMonth(1).plusMonths(i.toLong())
                            val name = m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                            Bucket(if (m.monthValue == 1 || i == 0) "$name ${m.year % 100}" else "", "$name ${m.year}", sum(grouped[m].orEmpty()))
                        }
                    } else {
                        val grouped = plays.groupBy { day(it.started).year }
                        (from.year..to.year).map { y -> Bucket(y.toString(), y.toString(), sum(grouped[y].orEmpty())) }
                    }
                }
            }
        }
        val bucketIsDay = range == Range.WEEK || range == Range.MONTH

        val byKind: List<Pair<String, Double>> =
            listOf("book", "podcast", "music", "radio").map { k -> k to plays.filter { it.kind == k }.sumOf { it.seconds } }

        /** Monday first. */
        val weekdays: List<Pair<String, Double>> = DayOfWeek.entries.map { dow ->
            dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()) to plays.filter { day(it.started).dayOfWeek == dow }.sumOf { it.seconds }
        }

        val timeOfDay: List<Pair<String, Double>> = run {
            fun hour(p: Play) = Instant.ofEpochMilli(p.started).atZone(zone).hour
            listOf(
                "Morning" to plays.filter { hour(it) in 5..11 },
                "Afternoon" to plays.filter { hour(it) in 12..16 },
                "Evening" to plays.filter { hour(it) in 17..21 },
                "Night" to plays.filter { hour(it) >= 22 || hour(it) < 5 },
            ).map { (n, l) -> n to l.sumOf { it.seconds } }
        }

        /** Groups plays by [key] and ranks them by time listened. */
        fun top(limit: Int = 5, key: (Play) -> List<String>, sub: (List<Play>) -> String = { "" }, art: (Play) -> String? = { null }): List<Rank> {
            val groups = HashMap<String, MutableList<Play>>()
            for (p in plays) for (k in key(p)) if (k.isNotBlank()) groups.getOrPut(k) { mutableListOf() } += p
            return groups.map { (k, list) -> Rank(k, k, sub(list), list.sumOf { it.seconds }, list.size, art(list.last())) }
                .sortedByDescending { it.seconds }.take(limit)
        }

        /** Songs ranked by how many times they were played (at least half a minute each). */
        fun topSongs(limit: Int = 5): List<Rank> = plays.filter { it.kind == "music" && it.seconds >= 30 }
            .groupBy { it.item.ifEmpty { it.title } }
            .map { (k, l) -> Rank(k, l.last().title, l.last().creator, l.sumOf { it.seconds }, l.size, null) }
            .sortedWith(compareByDescending<Rank> { it.count }.thenByDescending { it.seconds }).take(limit)

        val songPlays = plays.count { it.kind == "music" && it.seconds >= 30 }

        val finished = data.finished.filter { f ->
            f.at >= startOf(from) && f.at < startOf(to.plusDays(1)) &&
                (section == "all" || (section == "book" && f.episodeId.isEmpty()) || (section == "podcast" && f.episodeId.isNotEmpty()))
        }.sortedByDescending { it.at }
        val booksFinished = finished.count { it.episodeId.isEmpty() }
        val episodesFinished = finished.count { it.episodeId.isNotEmpty() }

        /** Title for a finished book, from anything heard of it. */
        private val titles = data.plays.filter { it.episode.isEmpty() }.associate { it.item to it.title }
        fun titleOf(itemId: String) = titles[itemId] ?: Abs.details[itemId]?.item?.title ?: ""

        val streak: Pair<Int, Int> = run {
            val days = sectionPlays.groupBy { day(it.started) }.filter { (_, v) -> v.sumOf { it.seconds } >= 60 }.keys.sorted()
            var longest = 0
            var run = 0
            var prev: LocalDate? = null
            for (d in days) {
                run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
                longest = maxOf(longest, run)
                prev = d
            }
            val last = days.lastOrNull()
            val current = if (last != null && (last == today || last == today.minusDays(1))) run else 0
            current to longest
        }

        val achievements: List<Achievement> = run {
            val all = data.plays
            val hours = all.sumOf { it.seconds } / 3600
            val booksDone = data.finished.count { it.episodeId.isEmpty() }
            val perDay = all.groupBy { day(it.started) }.mapValues { (_, v) -> v.sumOf { it.seconds } }
            val bestDay = (perDay.values.maxOrNull() ?: 0.0) / 3600
            val allStreak = run {
                val days = perDay.filter { it.value >= 60 }.keys.sorted()
                var best = 0; var r = 0; var p: LocalDate? = null
                for (d in days) { r = if (p != null && p.plusDays(1) == d) r + 1 else 1; best = maxOf(best, r); p = d }
                best
            }
            fun hourOf(p: Play) = Instant.ofEpochMilli(p.started).atZone(zone).hour
            val artists = all.filter { it.kind == "music" }.map { it.creator }.filter { it.isNotBlank() }.toSet().size
            val stations = all.filter { it.kind == "radio" }.map { it.item }.toSet().size
            val shows = all.filter { it.kind == "podcast" }.map { it.item }.toSet().size
            fun n(v: Double) = v.toInt().toString()
            listOf(
                Achievement("First Hour", "Listen for 1 hour", hours >= 1, "${n(hours)} of 1 hr"),
                Achievement("Dedicated", "Listen for 100 hours", hours >= 100, "${n(hours)} of 100 hrs"),
                Achievement("Devoted", "Listen for 500 hours", hours >= 500, "${n(hours)} of 500 hrs"),
                Achievement("Legend", "Listen for 1,000 hours", hours >= 1000, "${n(hours)} of 1,000 hrs"),
                Achievement("On a Roll", "Listen 7 days in a row", allStreak >= 7, "Best: $allStreak days"),
                Achievement("Unstoppable", "Listen 30 days in a row", allStreak >= 30, "Best: $allStreak days"),
                Achievement("Marathon", "5 hours in one day", bestDay >= 5, "Best: ${"%.1f".format(bestDay)} hrs"),
                Achievement("Bookworm", "Finish 10 books", booksDone >= 10, "$booksDone of 10"),
                Achievement("Bibliophile", "Finish 50 books", booksDone >= 50, "$booksDone of 50"),
                Achievement("Night Owl", "Listen between midnight and 4am", all.any { hourOf(it) in 0..3 }, ""),
                Achievement("Early Bird", "Listen before 6am", all.any { hourOf(it) in 4..5 }, ""),
                Achievement("Explorer", "Hear 50 different artists", artists >= 50, "$artists of 50"),
                Achievement("Tuned In", "Listen to 5 radio stations", stations >= 5, "$stations of 5"),
                Achievement("Subscriber", "Listen to 10 podcast shows", shows >= 10, "$shows of 10"),
            )
        }
    }
}
