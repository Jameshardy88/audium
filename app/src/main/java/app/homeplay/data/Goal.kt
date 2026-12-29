package app.homeplay.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The daily listening goal, worked out from what's been played in Audium. */
object Goal {
    data class Week(val days: List<Pair<LocalDate, Double>>, val today: Double, val streak: Int)

    private val zone get() = ZoneId.systemDefault()

    /** Minutes listened on each of the last 7 days (oldest first), today's minutes, and the streak of days the goal was met. */
    fun week(plays: List<Play> = ListenLog.all(), goal: Int = Prefs.dailyGoal, today: LocalDate = LocalDate.now()): Week {
        val byDay = plays.groupBy { Instant.ofEpochMilli(it.started).atZone(zone).toLocalDate() }
            .mapValues { (_, v) -> v.sumOf { it.seconds } / 60.0 }
        val days = (6 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (byDay[it] ?: 0.0) }
        var streak = 0
        if (goal > 0) {
            var d = if ((byDay[today] ?: 0.0) >= goal) today else today.minusDays(1)
            while ((byDay[d] ?: 0.0) >= goal) { streak++; d = d.minusDays(1) }
        }
        return Week(days, byDay[today] ?: 0.0, streak)
    }
}
