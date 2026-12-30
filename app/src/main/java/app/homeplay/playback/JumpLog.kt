package app.homeplay.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Remembers where you were before the last jump in a book or episode, so one tap takes you back. */
object JumpLog {
    data class Jump(val key: String, val from: Double, val to: Double, val at: Long)

    /** Several quick skips count as one jump, so Undo goes back to where the first began. */
    private const val TOGETHER_MS = 5_000L

    var last by mutableStateOf<Jump?>(null)
        private set

    private var quietUntil = 0L

    /** The next jump is Audium's own (rewinding after a pause, or the undo itself), so don't offer to undo it. */
    fun quiet(now: Long = System.currentTimeMillis()) { quietUntil = now + 700 }

    /** Returns the jump as it now stands, or null if there's nothing worth undoing. */
    fun add(key: String, from: Double, to: Double, now: Long = System.currentTimeMillis()): Jump? {
        if (now < quietUntil) { quietUntil = 0L; return null }
        val before = last?.takeIf { it.key == key && now - it.at < TOGETHER_MS }
        val jump = Jump(key, before?.from ?: from, to, now)
        last = if (kotlin.math.abs(jump.to - jump.from) < 2) null else jump
        return last
    }

    fun clear() { last = null }
}
