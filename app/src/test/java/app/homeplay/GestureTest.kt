package app.homeplay

import app.homeplay.ui.Lime
import app.homeplay.ui.Ink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.geometry.Offset
import app.homeplay.data.Artist
import app.homeplay.data.UpNext
import app.homeplay.ui.HomeplayTheme
import app.homeplay.ui.LoadCache
import app.homeplay.ui.LocalNav
import app.homeplay.ui.Nav
import app.homeplay.ui.QuickMenu
import app.homeplay.ui.Screen
import app.homeplay.ui.SongRow
import app.homeplay.ui.SwipeRow
import app.homeplay.ui.SwipeSide
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** Swipes, drags and holds, done with a pretend finger. */
@Config(sdk = [34], qualifiers = "w400dp-h860dp-night-xhdpi")
class GestureTest : ScreenshotTest(-1) {
    private fun page(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HomeplayTheme { CompositionLocalProvider(LocalNav provides Nav({}, {}, true)) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            } }
        }
        step(250, 4)
    }

    @Test fun travel_swipeSongs() {
        val done = mutableListOf<String>()
        page {
            SwipeRow(
                SwipeSide("Play next", Icons.Filled.PlayArrow, Color(0xFF2A2B31), Lime) { done += "next" },
                SwipeSide("Love", Icons.Filled.Favorite, Lime, Ink) { done += "love" },
            ) { Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) { Text("A song", Modifier.padding(24.dp)) } }
            songs.forEach { SongRow(it, null, false) {} }
        }
        fun swipe(dx: Float, name: String? = null) {
            rule.onNodeWithText("A song").performTouchInput { down(center); repeat(20) { moveBy(Offset(dx, 0f)) } }
            step(30, 3)
            name?.let(::picture)
            rule.onNodeWithText("A song").performTouchInput { up() }
            step(50, 14)
        }
        swipe(4f)
        assertEquals("a small nudge does nothing", emptyList<String>(), done)
        swipe(22f, "swipe_right")
        swipe(-22f, "swipe_left")
        assertEquals(listOf("next", "love"), done)
    }

    @Test fun travel_dragUpNext() {
        UpNext.clear()
        listOf("One", "Two", "Three").forEachIndexed { i, t -> UpNext.add(UpNext.Entry("p$i", "e$i", t, "Show", 1800.0)) }
        page { app.homeplay.ui.UpNextScreen() }
        rule.onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true).onFirst().performTouchInput { down(center) }
        val finger = rule.onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true).onFirst()
        repeat(24) { finger.performTouchInput { moveBy(Offset(0f, 12f)) }; step(16) }
        picture("drag_up_next")
        // Carried 288 pixels down, past one row and most of another.
        assertEquals(listOf("Two", "Three", "One"), UpNext.list.map { it.title })
        finger.performTouchInput { up() }
        step(50, 8)
        UpNext.clear()
    }

    @Test fun travel_holdAlbum() {
        page { app.homeplay.ui.MusicHome() }
        QuickMenu.showing = null
        rule.onAllNodesWithText("Random Access Memories").onFirst().performTouchInput { longClick() }
        step(100, 8)
        val sheet = QuickMenu.showing
        assertEquals("Random Access Memories", sheet?.title)
        assertEquals(listOf("Play", "Shuffle", "Play next", "Add to queue", "Add to a playlist", "Keep on phone", "Go to Daft Punk"), sheet?.actions?.map { it.label })
        QuickMenu.showing = null
    }

    @Test fun travel_quickMenuPicture() {
        page { app.homeplay.ui.QuickMenuBody(app.homeplay.ui.albumMenu(albums[0], Nav({}, {}, false))) { _, _ -> } }
        picture("quick_menu")
    }

    @Test fun travel_letterStrip() {
        val names = listOf("ABBA", "Air", "Blur", "Bonobo", "Caribou", "Daft Punk", "Elbow", "Foals", "Gorillaz", "Hot Chip", "Idles", "Jungle", "Kasabian", "Leftfield", "M83", "Muse", "New Order", "Oasis", "Pulp", "Queen", "Radiohead", "Suede", "Tame Impala", "Underworld", "Vampire Weekend", "Weezer", "The xx", "Yes", "Zero 7", "ZZ Top")
        LoadCache.put("artists", names.mapIndexed { i, n -> Artist("a$i", n, 1 + i % 4, "c$i") })
        page { app.homeplay.ui.ArtistsScreen() }
        rule.onAllNodesWithText("Radiohead").assertCountEquals0()
        rule.onNodeWithContentDescription("Jump to a letter").performTouchInput { down(Offset(center.x, height * 17.5f / 26f)) }
        step(50, 8)
        picture("letter_strip")
        rule.onNodeWithText("Radiohead").assertIsDisplayed()
        LoadCache.put("artists", null)
    }

    @Test fun travel_pullToRefresh() {
        var loads = 0
        page {
            app.homeplay.ui.ScreenScaffold("Test") {
                item { app.homeplay.ui.Loader("pull-test", load = { loads++; "ready $loads" }) { androidx.compose.material3.Text(it) } }
            }
        }
        step(50, 6)
        assertEquals(1, loads)
        rule.onAllNodesWithText("Test", useUnmergedTree = true).onFirst().performTouchInput { down(center); repeat(30) { moveBy(Offset(0f, 30f)) } }
        step(50, 4)
        picture("pull_refresh")
        rule.onAllNodesWithText("Test", useUnmergedTree = true).onFirst().performTouchInput { up() }
        step(50, 20)
        assertEquals(2, loads)
        rule.onNodeWithText("ready 2").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals0() = assertEquals(0, fetchSemanticsNodes().size)
}
