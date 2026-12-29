package app.homeplay.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Finds lyrics: first from Navidrome, then (if allowed) from lrclib.net, a free lyrics library. */
object LyricsSource {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Lyrics>()
    private val none = Lyrics(false, emptyList(), "")

    /** Lyrics already looked up for this song, if any, without waiting. */
    fun cached(songId: String): Lyrics? = cache[songId]

    /** For tests: lyrics to use for a song without looking them up. */
    internal fun prime(songId: String, l: Lyrics) { cache[songId] = l }

    suspend fun find(songId: String, artist: String, title: String, album: String, durationSec: Int): Lyrics? =
        withContext(Dispatchers.IO) {
            cache[songId]?.let { return@withContext it.takeIf { l -> l !== none } }
            val found = runCatching { Navidrome.lyricsBlocking(songId, artist, title) }.getOrNull()
                ?: if (Prefs.onlineLyrics) runCatching { lrclib(artist, title, album, durationSec) }.getOrNull() else null
            cache[songId] = found ?: none
            found
        }

    private fun lrclib(artist: String, title: String, album: String, durationSec: Int): Lyrics? {
        val get = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", artist)
            .addQueryParameter("track_name", title)
            .apply { if (album.isNotBlank()) addQueryParameter("album_name", album) }
            .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
            .build()
        fetch(get.toString())?.let { fromLrclib(JSONObject(it)) }?.let { return it }

        val search = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", artist)
            .addQueryParameter("track_name", title)
            .build()
        val results = fetch(search.toString())?.let { JSONArray(it).objects() }.orEmpty()
        val best = results.sortedBy { kotlin.math.abs(it.optDouble("duration", 0.0) - durationSec) }
        return best.firstNotNullOfOrNull { fromLrclib(it) }
    }

    private fun fetch(url: String): String? {
        val req = Request.Builder().url(url).header("User-Agent", "Audium (self-hosted music player)").build()
        Net.client.newCall(req).execute().use { r -> return if (r.isSuccessful) r.body?.string() else null }
    }

    private fun fromLrclib(o: JSONObject): Lyrics? {
        if (o.optBoolean("instrumental")) return Lyrics(false, listOf(LyricLine(0, "Instrumental")), "lrclib.net")
        val synced = o.str("syncedLyrics")
        if (synced.isNotBlank()) parseLrc(synced).takeIf { it.isNotEmpty() }?.let { return Lyrics(true, it, "lrclib.net") }
        val plain = o.str("plainLyrics")
        if (plain.isNotBlank()) return Lyrics(false, plain.lines().map { LyricLine(0, it) }, "lrclib.net")
        return null
    }

    private val stamp = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")

    /** Reads the common ".lrc" format: "[01:23.45] a line of words". */
    fun parseLrc(text: String): List<LyricLine> = text.lines().flatMap { line ->
        val stamps = stamp.findAll(line).toList()
        if (stamps.isEmpty()) return@flatMap emptyList()
        val words = line.substring(stamps.last().range.last + 1).trim()
        stamps.map { m ->
            val ms = (m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong())
            LyricLine(ms, words)
        }
    }.sortedBy { it.ms }
}
