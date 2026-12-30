package app.homeplay

import app.homeplay.data.AbsChapter
import app.homeplay.data.PlaceHistory
import app.homeplay.playback.ChapterStop
import app.homeplay.playback.JumpLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The chapter sleep timer, undoing jumps, and the list of where you've been. */
@RunWith(RobolectricTestRunner::class)
class PlaceTest {
    // Ten chapters of 10 minutes.
    private val chapters = (0 until 10).map { AbsChapter(it * 600.0, (it + 1) * 600.0, "") }

    @Before fun clean() { JumpLog.clear(); PlaceHistory.reload() }

    @Test fun stopsAtTheChapterEndWhateverYouDo() {
        val stop = ChapterStop(chapters, 700.0, 1)
        assertEquals(499.0, stop.left(701.0), 0.01)
        // Forward 30, then back 10: still the same chapter's end.
        assertEquals(469.0, stop.left(731.0), 0.01)
        assertEquals(479.0, stop.left(721.0), 0.01)
    }

    @Test fun playingPastTheEndStops() {
        val stop = ChapterStop(chapters, 1195.0, 1)
        assertTrue(stop.left(1200.1) <= 0)
    }

    @Test fun nudgingBackOverAChapterStartKeepsTheSameEnd() {
        val stop = ChapterStop(chapters, 605.0, 1)
        assertEquals(605.0, stop.left(595.0), 0.01)
    }

    @Test fun skippingPastTheEndMovesToTheNextOne() {
        val stop = ChapterStop(chapters, 1190.0, 1)
        assertEquals(1800 - 1220.0, stop.left(1220.0), 0.01)
    }

    @Test fun goingFarAwayCountsFromThere() {
        val stop = ChapterStop(chapters, 100.0, 2)
        assertEquals(2, stop.chaptersLeft)
        assertEquals(4200 - 3100.0, stop.left(3100.0), 0.01)
        assertEquals(2, stop.chaptersLeft)
        stop.addChapter()
        assertEquals(3, stop.chaptersLeft)
    }

    @Test fun neverRunsPastTheBook() {
        val stop = ChapterStop(chapters, 5500.0, 3)
        assertEquals(500.0, stop.left(5500.0), 0.01)
        assertTrue(!stop.addChapter())
    }

    @Test fun quickSkipsUndoTogether() {
        JumpLog.add("b1", 100.0, 130.0, now = 1_000_000)
        JumpLog.add("b1", 131.0, 161.0, now = 1_002_000)
        assertEquals(100.0, JumpLog.last!!.from, 0.0)
        // A later one stands alone, and a different book never joins on.
        JumpLog.add("b1", 200.0, 900.0, now = 1_020_000)
        assertEquals(200.0, JumpLog.last!!.from, 0.0)
        JumpLog.add("b2", 5.0, 50.0, now = 1_021_000)
        assertEquals(5.0, JumpLog.last!!.from, 0.0)
        // Audium's own little rewinds aren't offered.
        JumpLog.clear()
        JumpLog.quiet(now = 2_000_000)
        assertNull(JumpLog.add("b1", 300.0, 285.0, now = 2_000_100))
        assertNull(JumpLog.last)
    }

    @Test fun historyJoinsStretchesAndSurvivesARestart() {
        val t = 1_700_000_000_000L
        PlaceHistory.played("b9", 0.0, 60.0, t, t + 60_000)
        PlaceHistory.played("b9", 60.0, 120.0, t + 60_000, t + 120_000)
        PlaceHistory.jumped("b9", 120.0, 150.0, t + 121_000) // too small to list
        PlaceHistory.jumped("b9", 150.0, 3000.0, t + 200_000)
        PlaceHistory.jumped("b9", 150.0, 3030.0, t + 202_000)
        PlaceHistory.played("b9", 3030.0, 3100.0, t + 203_000, t + 273_000, asleep = true)
        PlaceHistory.reload()
        val e = PlaceHistory.of("b9")
        assertEquals(3, e.size)
        assertTrue(e[0].asleep)
        assertTrue(e[1].jump); assertEquals(3030.0, e[1].to, 0.0)
        assertEquals(0.0, e[2].from, 0.0); assertEquals(120.0, e[2].to, 0.0)
        assertTrue(PlaceHistory.of("other").isEmpty())
    }
}
