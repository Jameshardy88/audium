package app.homeplay

import app.homeplay.data.HomeOrder
import app.homeplay.data.Play
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class HomeOrderTest {
    private fun play(kind: String, at: LocalDateTime, minutes: Int) = Play(
        "x$kind$at", kind, "i", "", "t", "c", "", emptyList(), "", at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        0L, minutes * 60.0, 0.0, 0.0, 0.0, 0,
    )

    @Test fun morningPodcastsEveningBooks() {
        val plays = (1..10).flatMap { d ->
            val day = LocalDateTime.of(2026, 12, 1, 0, 0).plusDays(d.toLong())
            listOf(play("podcast", day.withHour(8), 40), play("book", day.withHour(19), 60), play("music", day.withHour(13), 30))
        }
        val morning = HomeOrder.compute(plays, LocalDateTime.of(2026, 12, 14, 8, 30))
        assertEquals("podcast", morning.order.first())
        assertEquals("podcast", morning.usual)
        val evening = HomeOrder.compute(plays, LocalDateTime.of(2026, 12, 14, 20, 0))
        assertEquals("book", evening.order.first())
        val lunch = HomeOrder.compute(plays, LocalDateTime.of(2026, 12, 14, 12, 30))
        assertEquals("music", lunch.order.first())
    }

    @Test fun nothingYetKeepsDefaultOrder() {
        val r = HomeOrder.compute(emptyList(), LocalDateTime.of(2026, 12, 14, 9, 0))
        assertEquals(listOf("book", "podcast", "music", "radio"), r.order)
        assertNull(r.usual)
    }
}
