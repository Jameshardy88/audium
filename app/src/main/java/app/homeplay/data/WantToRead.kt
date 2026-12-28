package app.homeplay.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Books you want to listen to next. Kept on the phone (and in backups). */
object WantToRead {
    var items by mutableStateOf(load())
        private set

    private fun load(): List<AbsItem> = runCatching {
        val a = JSONArray(Prefs.wantToRead.ifEmpty { "[]" })
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            AbsItem(o.getString("id"), o.optString("title"), o.optString("author"), o.optDouble("duration", 0.0), false, o.optString("series"), o.optString("lib"))
        }
    }.getOrDefault(emptyList())

    fun reload() { items = load() }

    fun contains(id: String) = items.any { it.id == id }

    fun toggle(item: AbsItem) {
        items = if (contains(item.id)) items.filter { it.id != item.id } else listOf(item) + items
        save()
    }

    /** Taken off the list once you start listening. */
    fun remove(id: String) {
        if (!contains(id)) return
        items = items.filter { it.id != id }
        save()
    }

    private fun save() {
        val a = JSONArray()
        items.forEach {
            a.put(JSONObject().put("id", it.id).put("title", it.title).put("author", it.author).put("duration", it.duration).put("series", it.series).put("lib", it.libraryId))
        }
        Prefs.wantToRead = a.toString()
    }
}
