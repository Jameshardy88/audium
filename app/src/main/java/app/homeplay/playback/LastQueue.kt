package app.homeplay.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Remembers what was last playing, so it can carry on even after Android has closed Audium
 * (for example when the car connects and asks for "play").
 */
object LastQueue {
    data class Saved(val items: List<MediaItem>, val index: Int, val positionMs: Long)

    private fun file(ctx: Context) = File(ctx.filesDir, "last-queue.json")

    fun save(ctx: Context, p: Player) {
        val count = p.mediaItemCount
        if (count == 0) return
        val current = p.currentMediaItemIndex.coerceIn(0, count - 1)
        // Keep at most 500 items around the current one.
        val from = (current - 100).coerceAtLeast(0)
        val to = (from + 500).coerceAtMost(count)
        val items = JSONArray()
        for (i in from until to) items.put(toJson(p.getMediaItemAt(i)))
        val o = JSONObject().put("items", items).put("index", current - from).put("position", p.currentPosition)
        runCatching { file(ctx).writeText(o.toString()) }
    }

    fun load(ctx: Context): Saved? = runCatching {
        val o = JSONObject(file(ctx).readText())
        val arr = o.getJSONArray("items")
        val items = (0 until arr.length()).mapNotNull { fromJson(arr.getJSONObject(it)) }
        // A child's profile never carries on a podcast or station from before kids mode was turned on.
        if (items.isEmpty() || (app.homeplay.data.People.kidsMode && items.any { it.mediaMetadata.extras?.getString(Items.KIND) in setOf("podcast", "radio") })) null else Saved(items, o.optInt("index").coerceIn(0, items.lastIndex), o.optLong("position"))
    }.getOrNull()

    private fun toJson(item: MediaItem): JSONObject {
        val md = item.mediaMetadata
        val extras = JSONObject()
        md.extras?.let { b ->
            for (k in b.keySet()) {
                @Suppress("DEPRECATION")
                when (val v = b.get(k)) {
                    is String -> extras.put(k, JSONObject().put("s", v))
                    is Double -> extras.put(k, JSONObject().put("d", v))
                    is Int -> extras.put(k, JSONObject().put("i", v))
                    is Boolean -> extras.put(k, JSONObject().put("b", v))
                }
            }
        }
        return JSONObject()
            .put("id", item.mediaId)
            .put("uri", (item.requestMetadata.mediaUri ?: item.localConfiguration?.uri)?.toString() ?: "")
            .put("title", md.title?.toString())
            .put("artist", md.artist?.toString() ?: "")
            .put("album", md.albumTitle?.toString())
            .put("art", md.artworkUri?.toString())
            .put("extras", extras)
    }

    private fun fromJson(o: JSONObject): MediaItem? {
        val uri = o.optString("uri").ifEmpty { return null }
        val b = Bundle()
        val ex = o.optJSONObject("extras") ?: JSONObject()
        for (k in ex.keys()) {
            val v = ex.getJSONObject(k)
            when {
                v.has("s") -> b.putString(k, v.getString("s"))
                v.has("d") -> b.putDouble(k, v.getDouble("d"))
                v.has("i") -> b.putInt(k, v.getInt("i"))
                v.has("b") -> b.putBoolean(k, v.getBoolean("b"))
            }
        }
        fun str(k: String) = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
        return Items.build(o.getString("id"), Uri.parse(uri), str("title"), o.optString("artist"), str("album"), str("art"), b)
    }
}
