package app.homeplay

import app.homeplay.playback.SmartShuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SmartShuffleTest {
    @Test fun noRepeatsWhenPossible() {
        val artists = List(12) { "A" } + List(10) { "B" } + List(8) { "C" } + List(5) { "D" }
        repeat(200) { seed ->
            val order = SmartShuffle.order(artists, first = seed % artists.size, random = Random(seed))
            assertEquals(artists.size, order.toSet().size)
            assertEquals(seed % artists.size, order[0])
            val repeats = (1 until order.size).count { artists[order[it]] == artists[order[it - 1]] }
            assertTrue("seed $seed had $repeats repeats", repeats <= 1)
        }
    }
}
