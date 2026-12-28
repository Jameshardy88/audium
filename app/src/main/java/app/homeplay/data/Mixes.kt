package app.homeplay.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/**
 * Daily Mixes and song radio, built only from your own library.
 * Navidrome finds similar songs (it asks Last.fm which artists sound alike). Where it can't,
 * songs of the same genre are used instead.
 */
object Mixes {
    data class Mix(val id: String, val title: String, val subtitle: String, val coverArt: String, val songs: List<Song>)

    // ---------- Radio from a song

    /** A long queue of songs like [seed], starting with the seed itself. */
    suspend fun songRadio(seed: Song, exclude: Set<String> = emptySet(), count: Int = 50): List<Song> {
        val similar = Navidrome.similarSongs(seed.id, count)
            .ifEmpty { if (seed.artistId.isNotEmpty()) Navidrome.similarSongs(seed.artistId, count) else emptyList() }
        val more = if (similar.size >= 15) similar else similar + runCatching {
            Navidrome.randomSongs(count, seed.genre.ifBlank { null })
        }.getOrDefault(emptyList())
        return more.filter { it.id != seed.id && it.id !in exclude }.distinctBy { it.id }.let { smartOrder(it) }
    }

    /** Spreads artists out so the same one doesn't play twice in a row. */
    private fun smartOrder(list: List<Song>): List<Song> {
        if (list.size < 3) return list
        val order = app.homeplay.playback.SmartShuffle.order(list.map { it.artist }, Random.nextInt(list.size))
        return order.map { list[it] }
    }

    // ---------- Daily Mixes

    private fun file(ctx: Context, day: LocalDate) = File(ctx.filesDir, "mixes-$day.json")

    /** Today's mixes: made once a day, then kept so they stay the same all day. */
    suspend fun daily(ctx: Context, refresh: Boolean = false): List<Mix> = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val f = file(ctx, today)
        if (!refresh) load(f)?.let { return@withContext it }
        val mixes = build(today)
        if (mixes.isNotEmpty()) {
            ctx.filesDir.listFiles().orEmpty().filter { it.name.startsWith("mixes-") }.forEach { it.delete() }
            save(f, mixes)
        }
        mixes
    }

    private suspend fun build(today: LocalDate): List<Mix> {
        val rnd = Random(today.toEpochDay())
        // What you've played most in the last 60 days, from Audium's own listening log.
        val since = System.currentTimeMillis() - 60L * 86_400_000
        val recent = ListenLog.all().filter { it.kind == "music" && it.started >= since && it.seconds >= 30 }
        val byArtist = recent.groupBy { it.creator.trim() }.filterKeys { it.isNotEmpty() }
            .mapValues { (_, v) -> v.sumOf { it.seconds } }
            .entries.sortedByDescending { it.value }.map { it.key }

        // Seed songs: your most played song by each of your top artists.
        val seeds = mutableListOf<String>()
        for (artist in byArtist) {
            val song = recent.filter { it.creator.trim() == artist }.groupBy { it.item }.maxByOrNull { (_, v) -> v.size }?.key ?: continue
            seeds += song
            if (seeds.size >= 6) break
        }
        // Not much history yet: use loved songs and most played albums instead.
        if (seeds.size < 4) {
            runCatching { Navidrome.lovedSongs() }.getOrDefault(emptyList()).shuffled(rnd).distinctBy { it.artist }.take(4 - seeds.size).forEach { seeds += it.id }
        }
        if (seeds.size < 4) {
            runCatching { Navidrome.albums("frequent", 8) }.getOrDefault(emptyList()).forEach { a ->
                if (seeds.size >= 4) return@forEach
                runCatching { Navidrome.album(a.id).second.randomOrNull(rnd) }.getOrNull()?.let { seeds += it.id }
            }
        }

        val used = mutableSetOf<String>()
        val usedArtists = mutableSetOf<String>()
        val mixes = mutableListOf<Mix>()
        for (seedId in seeds.distinct()) {
            if (mixes.size >= 4) break
            val seed = Navidrome.song(seedId) ?: continue
            if (seed.artist.lowercase() in usedArtists) continue
            usedArtists += seed.artist.lowercase()
            // The seed, a few of the artist's popular songs, then songs that sound like them.
            val top = Navidrome.topSongs(seed.artist, 10)
            val similar = songRadio(seed, used, 60)
            val songs = (listOf(seed) + top.shuffled(rnd).take(4) + similar)
                .filter { it.id !in used }
                .distinctBy { it.id }
                .take(30)
            if (songs.size < 8) continue
            used += songs.map { it.id }
            val artists = songs.map { it.artist }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key }
            val names = artists.take(3)
            mixes += Mix(
                id = "mix${mixes.size + 1}",
                title = "Daily Mix ${mixes.size + 1}",
                subtitle = names.joinToString(", ") + if (artists.size > 3) " and more" else "",
                coverArt = seed.coverArt,
                songs = songs,
            )
        }
        return mixes
    }

    private fun songJson(s: Song) = JSONObject()
        .put("id", s.id).put("title", s.title).put("artist", s.artist).put("album", s.album)
        .put("albumId", s.albumId).put("coverArt", s.coverArt).put("duration", s.duration)
        .put("track", s.track).put("genre", s.genre).put("artistId", s.artistId)

    private fun songFrom(o: JSONObject) = Song(
        o.getString("id"), o.optString("title"), o.optString("artist"), o.optString("album"), o.optString("albumId"),
        o.optString("coverArt"), o.optInt("duration"), o.optInt("track"), genre = o.optString("genre"), artistId = o.optString("artistId"),
    )

    private fun save(f: File, mixes: List<Mix>) {
        val a = JSONArray()
        mixes.forEach { m ->
            a.put(JSONObject().put("id", m.id).put("title", m.title).put("subtitle", m.subtitle).put("cover", m.coverArt)
                .put("songs", JSONArray().apply { m.songs.forEach { put(songJson(it)) } }))
        }
        runCatching { f.writeText(a.toString()) }
    }

    private fun load(f: File): List<Mix>? = runCatching {
        if (!f.exists()) return null
        val a = JSONArray(f.readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val s = o.getJSONArray("songs")
            Mix(o.getString("id"), o.getString("title"), o.optString("subtitle"), o.optString("cover"), (0 until s.length()).map { songFrom(s.getJSONObject(it)) })
        }
    }.getOrNull()
}
