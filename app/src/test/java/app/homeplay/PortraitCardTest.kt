package app.homeplay

import app.homeplay.ui.cardCorners
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitCardTest {
    /** However far the photo tilts, its edges must stay outside the frame, or a gap would show. */
    @Test fun alwaysCoversTheFrame() {
        val frames = listOf(1200f to 1344f, 1080f to 1000f, 572f to 440f, 600f to 260f)
        val photos = listOf(1000f to 1000f, 600f to 1000f, 1600f to 900f, 1000f to 1120f)
        for ((fw, fh) in frames) for ((pw, ph) in photos) for (xi in -10..10) for (yi in -4..4) {
            val c = cardCorners(fw, fh, pw, ph, xi / 10f, yi / 10f)
            val at = "frame $fw x $fh, photo $pw x $ph, tilt $xi $yi"
            assertTrue(at, c[0] <= 0 && c[6] <= 0)        // left
            assertTrue(at, c[2] >= fw && c[4] >= fw)      // right
            assertTrue(at, c[1] <= 0 && c[3] <= 0)        // top
            assertTrue(at, c[5] >= fh && c[7] >= fh)      // bottom
        }
    }
}
