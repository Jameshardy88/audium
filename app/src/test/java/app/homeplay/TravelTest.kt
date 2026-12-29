package app.homeplay

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.homeplay.ui.HomeplayTheme
import app.homeplay.ui.Travel
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Covers that glide between pages, driven through the whole app. */
class TravelTest : ScreenshotTest(-1) {
    private fun step(ms: Long, times: Int = 1) = repeat(times) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(40) }

    private fun picture(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        File("build/shots").apply { mkdirs() }.resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi")
    fun travel_albumThereAndBack() {
        app.homeplay.data.Prefs.startOnHome = false
        app.homeplay.data.Prefs.lastTab = 1
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeplayTheme { App() } }
        step(250, 8)
        picture("travel_0")
        rule.onAllNodesWithText("Random Access Memories").onFirst().performClick()
        var flew = false
        repeat(40) { i ->
            step(16)
            if (Travel.flying != null && !flew) { flew = true; step(16, 8); picture("travel_1") }
        }
        assertTrue("the cover glides to the album page", flew)
        step(100, 8)
        assertNull(Travel.flying); assertNull(Travel.booked)
        picture("travel_2")

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        flew = false
        repeat(40) {
            step(16)
            if (Travel.flying != null && !flew) { flew = true; step(16, 8); picture("travel_3") }
        }
        assertTrue("and back to its tile", flew)
        step(100, 8)
        assertNull(Travel.flying); assertNull(Travel.booked)
        picture("travel_4")
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi")
    fun travel_miniToFullPlayer() {
        app.homeplay.data.Prefs.startOnHome = false
        app.homeplay.data.Prefs.lastTab = 1
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(org.robolectric.RuntimeEnvironment.getApplication()).build()
        player.setMediaItem(
            app.homeplay.playback.Items.build(
                "absp:p1:e1", android.net.Uri.parse("http://127.0.0.1:9/x"), "The Fall of Rome, Part 2", "The Rest Is History", null,
                app.homeplay.data.Abs.coverUrl("p1"),
                androidx.core.os.bundleOf("kind" to "podcast", "itemId" to "p1", "episodeId" to "e1", "startOffset" to 0.0, "total" to 3500.0),
            ),
        )
        player.playWhenReady = true
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeplayTheme { App(player) } }
        step(250, 8)
        rule.onAllNodesWithText("The Fall of Rome, Part 2").onFirst().performClick()
        var flew = false
        repeat(40) {
            step(16)
            if (Travel.flying != null && !flew) { flew = true; step(16, 8); picture("travel_p1") }
        }
        assertTrue("the small cover grows into the player", flew)
        step(100, 10)
        picture("travel_p2")
        rule.onAllNodesWithText("PODCAST").onFirst().assertExists()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        flew = false
        repeat(40) {
            step(16)
            if (Travel.flying != null && !flew) { flew = true; step(16, 8); picture("travel_p3") }
        }
        assertTrue("and shrinks back", flew)
        step(100, 8)
        assertNull(Travel.flying); assertNull(Travel.booked)
        picture("travel_p4")
    }
}
