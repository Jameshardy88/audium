package app.homeplay.data

import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** Podcast episodes lined up to play one after another. */
object UpNext {
    data class Entry(val itemId: String, val episodeId: String, val title: String, val show: String, val duration: Double)

    val list = mutableStateListOf<Entry>()
    private var loaded = false

    private fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            JSONArray(Prefs.upNextJson.ifEmpty { "[]" }).objects().forEach {
                list += Entry(it.str("i"), it.str("e"), it.str("t"), it.str("s"), it.num("d"))
            }
        }
    }

    private fun save() {
        Prefs.upNextJson = JSONArray(list.map {
            JSONObject().put("i", it.itemId).put("e", it.episodeId).put("t", it.title).put("s", it.show).put("d", it.duration)
        }).toString()
    }

    fun entries(): List<Entry> { load(); return list }

    fun contains(episodeId: String): Boolean { load(); return list.any { it.episodeId == episodeId } }

    fun add(e: Entry, first: Boolean = false) {
        load()
        list.removeAll { it.episodeId == e.episodeId }
        if (first) list.add(0, e) else list.add(e)
        save()
    }

    fun toggle(e: Entry) = if (contains(e.episodeId)) remove(e.episodeId) else add(e)

    fun remove(episodeId: String) {
        load()
        if (list.removeAll { it.episodeId == episodeId }) save()
    }

    fun move(from: Int, to: Int) {
        load()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        save()
    }

    fun clear() { load(); list.clear(); save() }

    /** Takes the next episode off the front of the list. */
    fun pop(): Entry? {
        load()
        val e = list.firstOrNull() ?: return null
        list.removeAt(0)
        save()
        return e
    }
}
