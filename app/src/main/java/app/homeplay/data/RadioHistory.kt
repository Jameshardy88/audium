package app.homeplay.data

import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Songs the radio stations announced while you listened, newest first. */
object RadioHistory {
    data class Entry(val stationId: String, val station: String, val text: String, val at: Long)

    val entries = mutableStateListOf<Entry>()
    private var loaded = false

    private fun file() = File(Prefs.app.filesDir, "radio-history.json")

    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            val a = JSONArray(file().readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                entries += Entry(o.getString("id"), o.optString("station"), o.getString("text"), o.getLong("at"))
            }
        }
    }

    fun add(stationId: String, station: String, text: String) {
        ensureLoaded()
        val clean = text.trim()
        if (clean.isEmpty() || clean.equals(station, ignoreCase = true)) return
        val last = entries.firstOrNull { it.stationId == stationId }
        if (last != null && last.text == clean) return
        entries.add(0, Entry(stationId, station, clean, System.currentTimeMillis()))
        while (entries.size > 300) entries.removeAt(entries.lastIndex)
        val a = JSONArray()
        entries.forEach { a.put(JSONObject().put("id", it.stationId).put("station", it.station).put("text", it.text).put("at", it.at)) }
        runCatching { file().writeText(a.toString()) }
    }

    fun forStation(id: String): List<Entry> { ensureLoaded(); return entries.filter { it.stationId == id } }
}
