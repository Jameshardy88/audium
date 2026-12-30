package app.homeplay.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Where you've been in each book and episode: every stretch you listened to and every jump you made.
 * For finding your place again after falling asleep or a stray tap. Kept only on this phone.
 */
object PlaceHistory {
    /** [jump] is a leap from one place to another; otherwise it's a stretch that was played. */
    data class Entry(val key: String, val from: Double, val to: Double, val startedAt: Long, val endedAt: Long, val jump: Boolean, val asleep: Boolean = false)

    private const val KEEP = 600
    private var entries: MutableList<Entry>? = null
    private fun file() = File(Prefs.app.filesDir, "place-history.json")

    /** Goes up whenever something is added, so the list on screen redraws. */
    var version by mutableIntStateOf(0)
        private set

    @Synchronized
    private fun all(): MutableList<Entry> = entries ?: runCatching {
        val a = JSONArray(file().readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Entry(o.getString("k"), o.getDouble("f"), o.getDouble("t"), o.getLong("s"), o.getLong("e"), o.optBoolean("j"), o.optBoolean("z"))
        }.toMutableList()
    }.getOrDefault(mutableListOf()).also { entries = it }

    @Synchronized
    fun played(key: String, from: Double, to: Double, startedAt: Long, endedAt: Long, asleep: Boolean = false) {
        if (to - from < 3) return
        val list = all()
        val prev = list.lastOrNull()
        // A short pause (or the next file of the same book) carries on the same stretch.
        if (prev != null && !prev.jump && !prev.asleep && prev.key == key && startedAt - prev.endedAt < 120_000 && from >= prev.from && kotlin.math.abs(from - prev.to) < 35)
            list[list.lastIndex] = prev.copy(to = maxOf(to, prev.to), endedAt = endedAt, asleep = asleep)
        else list += Entry(key, from, to, startedAt, endedAt, false, asleep)
        save()
    }

    /** Quick taps in a row arrive as one jump that keeps growing, so it replaces the last entry. */
    @Synchronized
    fun jumped(key: String, from: Double, to: Double, at: Long) {
        val list = all()
        val prev = list.lastOrNull()
        if (prev != null && prev.jump && prev.key == key && prev.from == from && at - prev.endedAt < 6_000) list.removeAt(list.lastIndex)
        // Little skips are noise here: the stretches either side already show them.
        if (kotlin.math.abs(to - from) >= 60) list += Entry(key, from, to, at, at, true)
        save()
    }

    @Synchronized
    fun of(key: String): List<Entry> = all().filter { it.key == key }.reversed()

    /** Forgets what's in memory, so it's read again from the phone. */
    @Synchronized
    fun reload() { entries = null }

    private fun save() {
        val list = all()
        while (list.size > KEEP) list.removeAt(0)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("k", it.key).put("f", it.from).put("t", it.to).put("s", it.startedAt).put("e", it.endedAt).put("j", it.jump).put("z", it.asleep)) }
        runCatching { file().writeText(a.toString()) }
        version++
    }
}
