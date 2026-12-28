package app.homeplay.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A Spotify Wrapped-style summary of one calendar year of listening. */
data class YearReview(
    val year: Int,
    val totalSeconds: Double,
    val byKind: Map<String, Double>,
    val daysListened: Int,
    val topBook: Pick?,
    val topAuthor: Pick?,
    val booksFinished: List<String>,
    val topArtist: Pick?,
    val topSong: Pick?,
    val artistCount: Int,
    val songCount: Int,
    val topShow: Pick?,
    val topStation: Pick?,
    val biggestDay: Pair<LocalDate, Double>?,
    val longestStreak: Int,
    val personality: Personality,
) {
    data class Pick(val name: String, val sub: String, val seconds: Double, val count: Int, val itemId: String)
    data class Personality(val title: String, val detail: String)

    companion object {
        private val zone get() = ZoneId.systemDefault()

        /** The year to show: this year from December, otherwise last year. */
        fun defaultYear(today: LocalDate = LocalDate.now()) = if (today.monthValue == 12) today.year else today.year - 1

        fun build(data: Stats.Data, year: Int): YearReview {
            fun yearOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).year
            val plays = data.plays.filter { yearOf(it.started) == year && it.seconds > 0 }
            val byKind = plays.groupBy { it.kind }.mapValues { (_, v) -> v.sumOf { it.seconds } }
            val perDay = plays.groupBy { Stats.day(it.started) }.mapValues { (_, v) -> v.sumOf { it.seconds } }

            fun top(kind: String, key: (Play) -> String, name: (List<Play>) -> String, sub: (List<Play>) -> String): Pick? =
                plays.filter { it.kind == kind && key(it).isNotBlank() }.groupBy(key)
                    .maxByOrNull { (_, v) -> v.sumOf { it.seconds } }
                    ?.let { (k, v) -> Pick(name(v), sub(v), v.sumOf { it.seconds }, v.size, k) }

            val titles = data.plays.filter { it.kind == "book" }.associate { it.item to it.title }
            val finished = data.finished.filter { it.episodeId.isEmpty() && yearOf(it.at) == year }
                .mapNotNull { titles[it.itemId] ?: Abs.details[it.itemId]?.item?.title }

            val streak = run {
                var best = 0; var run = 0; var prev: LocalDate? = null
                for (d in perDay.filter { it.value >= 60 }.keys.sorted()) {
                    run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
                    best = maxOf(best, run); prev = d
                }
                best
            }

            val music = plays.filter { it.kind == "music" && it.seconds >= 30 }
            return YearReview(
                year = year,
                totalSeconds = plays.sumOf { it.seconds },
                byKind = byKind,
                daysListened = perDay.count { it.value >= 60 },
                topBook = top("book", { it.item }, { it.first().title }, { it.first().creator }),
                topAuthor = top("book", { it.creator }, { it.first().creator }, { v -> "${v.map { it.item }.distinct().size} books" }),
                booksFinished = finished,
                topArtist = top("music", { it.creator }, { it.first().creator }, { v -> "${v.size} plays" }),
                topSong = top("music", { it.item }, { it.first().title }, { it.first().creator }),
                artistCount = music.map { it.creator }.filter { it.isNotBlank() }.toSet().size,
                songCount = music.map { it.item }.toSet().size,
                topShow = top("podcast", { it.item }, { it.first().collection.ifBlank { it.first().creator } }, { v -> "${v.map { it.episode }.distinct().size} episodes" }),
                topStation = top("radio", { it.item }, { it.first().title }, { "" }),
                biggestDay = perDay.maxByOrNull { it.value }?.toPair(),
                longestStreak = streak,
                personality = personality(plays, byKind),
            )
        }

        private fun personality(plays: List<Play>, byKind: Map<String, Double>): Personality {
            val total = byKind.values.sum().takeIf { it > 0 } ?: return Personality("Just Getting Started", "Your listening story starts here.")
            val hours = IntArray(24)
            plays.forEach { p -> hours[Instant.ofEpochMilli(p.started).atZone(zone).hour] += p.seconds.toInt() }
            val share = { range: IntRange -> range.sumOf { hours[it] }.toDouble() / total }
            val books = (byKind["book"] ?: 0.0) / total
            val music = (byKind["music"] ?: 0.0) / total
            return when {
                share(22..23) + share(0..3) > 0.35 -> Personality("Night Owl", "You do your best listening after dark.")
                share(4..7) > 0.3 -> Personality("Early Bird", "You're up and listening before most people are awake.")
                share(7..9) + share(16..18) > 0.5 -> Personality("Road Warrior", "Your commute is your listening time.")
                books > 0.6 -> Personality("Story Lover", "Most of your year was spent inside a good book.")
                music > 0.6 -> Personality("Music Head", "Your year had a soundtrack, and it was loud.")
                else -> Personality("All-Rounder", "Books, music and podcasts: you like a bit of everything.")
            }
        }
    }
}
