package app.homeplay.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Works out what you usually listen to at this time of day, so Home can put that first.
 * Looks at the last 8 weeks of listening within two hours either side of now, counting
 * the same kind of day (weekday or weekend) more than the other.
 */
object HomeOrder {
    val KINDS = listOf("book", "podcast", "music", "radio")

    data class Result(val order: List<String>, val usual: String?)

    fun compute(plays: List<Play>, now: LocalDateTime = LocalDateTime.now()): Result {
        val zone = ZoneId.systemDefault()
        val since = now.minusWeeks(8).atZone(zone).toInstant().toEpochMilli()
        val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
        val score = mutableMapOf<String, Double>()
        for (p in plays) {
            if (p.started < since || p.kind !in KINDS) continue
            val t = Instant.ofEpochMilli(p.started).atZone(zone)
            val diff = Math.floorMod(t.hour - now.hour + 12, 24) - 12
            if (kotlin.math.abs(diff) > 2) continue
            val sameDayType = (t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY) == weekend
            val nearness = 1.0 - kotlin.math.abs(diff) * 0.25
            score[p.kind] = (score[p.kind] ?: 0.0) + p.seconds * nearness * (if (sameDayType) 1.0 else 0.4)
        }
        val total = score.values.sum()
        val default = listOf("book", "podcast", "music", "radio")
        val order = default.sortedByDescending { score[it] ?: 0.0 }
        // Only say "usually" when there's enough listening at this time to mean something.
        val top = order.first()
        val usual = if (total >= 3600 && (score[top] ?: 0.0) / total >= 0.45) top else null
        return Result(if (total > 0) order else default, usual)
    }
}
