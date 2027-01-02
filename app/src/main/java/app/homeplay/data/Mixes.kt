package app.homeplay.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.math.pow
import kotlin.math.sqrt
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

    private const val PER_MIX = 30
    /** How many of your most played artists the mixes are chosen from. */
    private const val ARTIST_POOL = 20
    /** How long a song waits before it can open a mix again. */
    private const val OPENER_DAYS = 7L

    private val making = Mutex()

    private fun file(ctx: Context, day: LocalDate) = File(ctx.filesDir, "mixes-$day.json")

    /** Days with saved mixes, newest first. */
    private fun savedDays(ctx: Context): List<LocalDate> = ctx.filesDir.list().orEmpty()
        .filter { it.startsWith("mixes-") }
        .mapNotNull { runCatching { LocalDate.parse(it.removePrefix("mixes-").removeSuffix(".json")) }.getOrNull() }
        .sortedDescending()

    /**
     * Today's mixes: made once a day, then kept so they stay the same all day. The last week's are
     * kept too, so that new ones can be different. Home and Music can both ask at once, so they take turns.
     */
    suspend fun daily(ctx: Context, today: LocalDate = LocalDate.now()): List<Mix> = withContext(Dispatchers.IO) {
        making.withLock {
            val f = file(ctx, today)
            load(f)?.let { return@withLock it }
            val before = savedDays(ctx).filter { it < today && it >= today.minusDays(OPENER_DAYS) }.mapNotNull { load(file(ctx, it)) }
            val mixes = build(today, before)
            if (mixes.isNotEmpty()) {
                save(f, mixes)
                savedDays(ctx).filter { it > today || it < today.minusDays(OPENER_DAYS) }.forEach { file(ctx, it).delete() }
            }
            // Nothing could be made, most likely because the server can't be reached: the last ones are better than none.
            mixes.ifEmpty { before.firstOrNull().orEmpty() }
        }
    }

    /**
     * Shuffles your top artists, leaning towards the ones you play most. [played] is seconds listened to each.
     * Artists in [avoid] (lower case) go to the back, so they're only used when there's nobody else.
     */
    internal fun artistOrder(played: Map<String, Double>, avoid: Set<String>, rnd: Random): List<String> =
        played.entries.sortedByDescending { it.value }.take(ARTIST_POOL)
            // The square root stops one favourite from winning every day.
            .map { it.key to rnd.nextDouble().pow(1 / sqrt(it.value.coerceAtLeast(1.0))) }
            .sortedByDescending { it.second }.map { it.first }
            .sortedBy { it.lowercase() in avoid }

    /** Picks [count] songs, only using ones from [stale] to fill the gaps. */
    internal fun freshFirst(songs: List<Song>, stale: Set<String>, count: Int = PER_MIX): List<Song> =
        songs.distinctBy { it.id }.sortedBy { it.id in stale }.take(count)

    /** What recent mixes opened with, so new ones can open with something else. */
    private class Openers(before: List<List<Mix>>) {
        private val openers = before.flatten().mapNotNull { it.songs.firstOrNull() }
        private val ids = openers.map { it.id }.toSet()
        private val albums = openers.map { it.albumId }.filter { it.isNotEmpty() }.toSet()

        fun used(s: Song) = s.id in ids
        /** A different song with a different cover is best, then just a different song. */
        fun pick(songs: List<Song>, rnd: Random): Song? =
            songs.shuffled(rnd).minByOrNull { if (used(it)) 2 else if (it.albumId in albums) 1 else 0 }
    }

    /** A song by [artist] to open a mix with: one you've played, one of their popular ones, or anything of theirs you have. */
    private suspend fun opener(artist: String, playedIds: List<String>, openers: Openers, rnd: Random): Song? {
        val played = playedIds.shuffled(rnd).take(6).mapNotNull { Navidrome.song(it) }
        val known = (played + Navidrome.topSongs(artist, 10)).distinctBy { it.id }
        if (known.any { !openers.used(it) }) return openers.pick(known, rnd)
        val artistId = known.firstOrNull { it.artistId.isNotEmpty() }?.artistId ?: return openers.pick(known, rnd)
        val others = runCatching {
            Navidrome.artistAlbums(artistId).shuffled(rnd).take(3).flatMap { Navidrome.album(it.id).second }
        }.getOrDefault(emptyList()).filter { it.artist.equals(artist, ignoreCase = true) }
        return openers.pick(known + others, rnd)
    }

    /** [before] is the last week's mixes, newest first. */
    private suspend fun build(today: LocalDate, before: List<List<Mix>>): List<Mix> {
        val rnd = Random(today.toEpochDay())
        val last = before.firstOrNull().orEmpty()
        val lastSongs = last.flatMap { it.songs }.map { it.id }.toSet()
        val lastArtists = last.mapNotNull { it.songs.firstOrNull()?.artist?.lowercase() }.toSet()
        val openers = Openers(before)

        // What you've played most in the last 60 days, from Audium's own listening log.
        val since = System.currentTimeMillis() - 60L * 86_400_000
        val recent = ListenLog.all().filter { it.kind == "music" && it.started >= since && it.seconds >= 30 }
            .groupBy { it.creator.trim() }.filterKeys { it.isNotEmpty() }
        val artists = artistOrder(recent.mapValues { (_, v) -> v.sumOf { it.seconds } }, lastArtists, rnd)

        val used = mutableSetOf<String>()
        val usedArtists = mutableSetOf<String>()
        val mixes = mutableListOf<Mix>()

        suspend fun add(seed: Song) {
            if (!usedArtists.add(seed.artist.lowercase())) return
            // The seed, a few of the artist's popular songs, then songs that sound like them.
            val top = Navidrome.topSongs(seed.artist, 10).shuffled(rnd).sortedBy { it.id in lastSongs }.take(4)
            val similar = songRadio(seed, used, 100)
            val found = (top + similar).filter { it.id !in used && it.id != seed.id }
            // Mostly the same songs as last time? Then bring in others of the same genre.
            val more = if (seed.genre.isBlank() || found.distinctBy { it.id }.count { it.id !in lastSongs } >= 20) emptyList()
                else runCatching { Navidrome.randomSongs(60, seed.genre) }.getOrDefault(emptyList()).filter { it.id !in used && it.id != seed.id }
            val songs = listOf(seed) + freshFirst(found + more, lastSongs, PER_MIX - 1)
            if (songs.size < 8) return
            used += songs.map { it.id }
            val names = songs.map { it.artist }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key }
            mixes += Mix(
                id = "mix${mixes.size + 1}",
                title = "Daily Mix ${mixes.size + 1}",
                subtitle = names.take(3).joinToString(", ") + if (names.size > 3) " and more" else "",
                coverArt = seed.coverArt,
                songs = songs,
            )
        }

        for (artist in artists) {
            if (mixes.size >= 4) break
            opener(artist, recent.getValue(artist).map { it.item }.distinct(), openers, rnd)?.let { add(it) }
        }
        // Not much history yet: use loved songs and most played albums instead.
        if (mixes.size < 4) {
            val loved = runCatching { Navidrome.lovedSongs() }.getOrDefault(emptyList()).groupBy { it.artist }.values
                .shuffled(rnd).sortedBy { it.first().artist.lowercase() in lastArtists }
            for (songs in loved) {
                if (mixes.size >= 4) break
                if (songs.first().artist.lowercase() !in usedArtists) openers.pick(songs, rnd)?.let { add(it) }
            }
        }
        if (mixes.size < 4) {
            val albums = runCatching { Navidrome.albums("frequent", ARTIST_POOL) }.getOrDefault(emptyList())
                .shuffled(rnd).sortedBy { it.artist.lowercase() in lastArtists }
            for (a in albums) {
                if (mixes.size >= 4) break
                if (a.artist.lowercase() in usedArtists) continue
                runCatching { Navidrome.album(a.id).second }.getOrNull()?.let { openers.pick(it, rnd) }?.let { add(it) }
            }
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
