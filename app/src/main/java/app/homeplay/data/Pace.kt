package app.homeplay.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil

/** Works out when you'll finish a book from how much you've listened to books lately. */
object Pace {
    private const val DAYS = 14L

    /** [perDay] is seconds of book listening on a usual day, quiet days included. [today] is what's been done so far today. */
    data class Usual(val perDay: Double, val today: Double)

    /** Null until books have been played on at least 3 of the last 14 days: before that it's a guess. */
    fun usual(plays: List<Play>, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Usual? {
        val byDay = plays.filter { it.kind == "book" }
            .groupBy { Instant.ofEpochMilli(it.started).atZone(zone).toLocalDate() }
            .mapValues { (_, v) -> v.sumOf { it.seconds } }
        // Today isn't over, so it would drag the average down.
        val from = today.minusDays(DAYS)
        val recent = byDay.filterKeys { it >= from && it < today }
        if (recent.size < 3) return null
        // Someone who started using Audium last week is judged on that week.
        val span = ChronoUnit.DAYS.between(maxOf(from, byDay.keys.min()), today)
        return Usual(recent.values.sum() / span, byDay[today] ?: 0.0)
    }

    /** The day [left] seconds of listening will be done, or null if that's too far off to be worth saying. */
    fun finishDay(left: Double, usual: Usual, today: LocalDate = LocalDate.now()): LocalDate? {
        if (usual.perDay < 60) return null
        val restOfToday = (usual.perDay - usual.today).coerceAtLeast(0.0)
        if (left <= restOfToday) return today
        val days = ceil((left - restOfToday) / usual.perDay).toLong()
        return if (days > 180) null else today.plusDays(days)
    }

    /** "today", "tomorrow", "on Thursday" or "around 12 March". */
    fun say(day: LocalDate, today: LocalDate = LocalDate.now()): String = when (val n = ChronoUnit.DAYS.between(today, day)) {
        0L -> "today"
        1L -> "tomorrow"
        in 2L..6L -> "on " + day.format(DateTimeFormatter.ofPattern("EEEE", Locale.UK))
        else -> "around " + day.format(DateTimeFormatter.ofPattern(if (n > 0 && day.year != today.year) "d MMMM yyyy" else "d MMMM", Locale.UK))
    }
}
