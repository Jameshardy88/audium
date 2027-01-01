package app.homeplay

import app.homeplay.data.Pace
import app.homeplay.data.Play
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PaceTest {
    private val today = LocalDate.of(2027, 1, 20) // a Wednesday
    private fun play(daysAgo: Long, mins: Int, kind: String = "book") = Play(
        "x", kind, "b", "", "", "", "", emptyList(), "", today.minusDays(daysAgo).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), 0, mins * 60.0, 0.0, 0.0, 0.0, 1,
    )
    private fun usual(vararg p: Play) = Pace.usual(p.toList(), today, ZoneOffset.UTC)

    @Test fun needsAFewDays() {
        assertNull(usual(play(1, 60), play(2, 60)))
        assertNull(usual(play(1, 60), play(2, 60), play(0, 60)))
        assertNull(usual(play(1, 60, "music"), play(2, 60, "music"), play(3, 60, "music")))
    }

    @Test fun averagesOverQuietDaysToo() {
        // Long-time listener: 7 hours over the last 14 days.
        assertEquals(1800.0, usual(play(40, 60), play(1, 140), play(5, 140), play(9, 140))!!.perDay, 0.1)
        // New this week: only the days since starting count.
        assertEquals(3600.0, usual(play(3, 60), play(2, 60), play(1, 60), play(0, 10))!!.perDay, 0.1)
    }

    @Test fun picksTheDay() {
        val u = Pace.Usual(3600.0, 1800.0)
        fun on(mins: Int) = Pace.finishDay(mins * 60.0, u, today)?.let { Pace.say(it, today) }
        assertEquals("today", on(30))
        assertEquals("tomorrow", on(31))
        assertEquals("tomorrow", on(90))
        assertEquals("on Friday", on(91))
        assertEquals("around 3 February", on(30 + 14 * 60))
        assertNull(on(300 * 60))
        // Already done more than usual today.
        assertEquals("tomorrow", Pace.finishDay(600.0, Pace.Usual(3600.0, 9000.0), today)?.let { Pace.say(it, today) })
    }
}
