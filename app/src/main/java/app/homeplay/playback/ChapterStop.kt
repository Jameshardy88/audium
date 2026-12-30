package app.homeplay.playback

import app.homeplay.data.AbsChapter

/**
 * Works out how much of a book is left before the sleep timer should stop it at the end of a chapter.
 * It follows the real position, so changing speed, pausing or skipping about can't make it stop in the wrong place.
 */
class ChapterStop(private val chapters: List<AbsChapter>, position: Double, count: Int) {
    private var target = (indexAt(position) + count - 1).coerceIn(0, chapters.lastIndex)
    private var last = position

    private fun indexAt(p: Double) = chapters.indexOfLast { it.start <= p + 0.01 }.coerceAtLeast(0)

    /** Chapters still to finish, counting the one playing. */
    val chaptersLeft get() = (target - indexAt(last) + 1).coerceAtLeast(1)

    /** One more chapter, unless the book ends first. */
    fun addChapter(): Boolean {
        if (target >= chapters.lastIndex) return false
        target++
        return true
    }

    /** Seconds of the book left before stopping. Zero or less means stop now. */
    fun left(position: Double): Double {
        val moved = position - last
        val wasLeft = chaptersLeft
        last = position
        val end = chapters[target].end
        val skippedPast = moved > SKIP && position >= end - 0.5
        val farAway = kotlin.math.abs(moved) > FAR
        // A nudge back or forward keeps the same stopping place. Going somewhere else starts the count again from there.
        if (farAway) target = (indexAt(position) + wasLeft - 1).coerceAtMost(chapters.lastIndex)
        else if (skippedPast) target = indexAt(position)
        return chapters[target].end - position
    }

    private companion object {
        const val SKIP = 9.0
        const val FAR = 60.0
    }
}
