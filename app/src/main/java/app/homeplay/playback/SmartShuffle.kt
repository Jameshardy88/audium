package app.homeplay.playback

import androidx.media3.common.Player
import kotlin.random.Random

/**
 * Shuffles so the same artist doesn't come up twice in a row (where the queue allows),
 * and artists are spread through the list rather than bunched together.
 */
object SmartShuffle {
    /** Returns a play order (queue positions), starting with [first]. */
    fun order(artists: List<String>, first: Int, random: Random = Random.Default): IntArray {
        val n = artists.size
        if (n == 0) return IntArray(0)
        // Group by artist, shuffle within each artist, then give each song a spread-out slot.
        val groups = (0 until n).filter { it != first }.groupBy { artists[it].lowercase().trim() }
        val placed = mutableListOf<Pair<Double, Int>>()
        for ((_, idx) in groups) {
            val songs = idx.shuffled(random)
            val step = 1.0 / songs.size
            val offset = random.nextDouble() * step
            songs.forEachIndexed { k, i -> placed += (offset + k * step + random.nextDouble() * step * 0.3) to i }
        }
        val order = mutableListOf(first)
        order += placed.sortedBy { it.first }.map { it.second }
        // Final pass: swap away any repeats that are left.
        for (i in 1 until order.size) {
            if (artists[order[i]].equals(artists[order[i - 1]], ignoreCase = true)) {
                val j = (i + 1 until order.size).firstOrNull { j ->
                    !artists[order[j]].equals(artists[order[i - 1]], ignoreCase = true) &&
                        (i + 1 >= order.size || !artists[order[j]].equals(artists[order.getOrNull(i + 1) ?: order[j]], ignoreCase = true) || j == i + 1)
                } ?: continue
                val t = order[i]; order[i] = order[j]; order[j] = t
            }
        }
        return order.toIntArray()
    }

    fun artistsOf(p: Player): List<String> = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaMetadata.artist?.toString().orEmpty() }
}
