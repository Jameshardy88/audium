package app.homeplay.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Discover: trial songs from artists you don't have yet, picked from what you love and play most.
 *
 * Lidarr fetches each one (a single, or a short EP) into a separate folder on the NAS, which
 * Navidrome shows as its own library, so trials never mix into your collection. Then:
 * Keep fetches the whole album into the main library and deletes the trial; Remove deletes it
 * and tells Lidarr never to add the artist again; Not for me does the same and suggests
 * fewer artists in that direction. Songs played through twice without a decision are swapped out.
 * More are fetched only when fewer than [Prefs.discoverLow] are left.
 */
object Discover {
    enum class State { FETCHING, READY, KEEPING }

    data class Trial(
        val artist: String,
        val lidarrArtistId: Int,
        val albumId: Int,
        val title: String,
        val cover: String,
        val seed: String,
        val addedAt: Long,
        val state: State,
        val songId: String = "",
        val keepAlbumId: Int = 0,
        val keepAlbumTitle: String = "",
    )

    /** Everything on screen: the trials, plus artists you've decided about. */
    data class Data(
        val trials: List<Trial> = emptyList(),
        val rejected: Set<String> = emptySet(),     // never suggest again (normalised names)
        val penalties: Map<String, Int> = emptyMap(), // seed artist -> "not for me" count
        val kept: Int = 0,
        val lastRun: Long = 0,
        val lastNote: String = "",
    )

    val data = mutableStateOf(Data())
    private val lock = Mutex()
    private var loaded = false

    // ---------- Saving

    private fun load() {
        if (loaded) return
        loaded = true
        data.value = runCatching { parse(JSONObject(Prefs.discoverState)) }.getOrDefault(Data())
    }

    fun current(): Data { load(); return data.value }

    private fun save(d: Data) {
        data.value = d
        Prefs.discoverState = toJson(d).toString()
    }

    fun toJson(d: Data): JSONObject = JSONObject()
        .put("trials", JSONArray(d.trials.map {
            JSONObject().put("artist", it.artist).put("la", it.lidarrArtistId).put("album", it.albumId).put("title", it.title)
                .put("cover", it.cover).put("seed", it.seed).put("added", it.addedAt).put("state", it.state.name)
                .put("song", it.songId).put("keep", it.keepAlbumId).put("keepTitle", it.keepAlbumTitle)
        }))
        .put("rejected", JSONArray(d.rejected.toList()))
        .put("penalties", JSONObject(d.penalties as Map<*, *>))
        .put("kept", d.kept).put("lastRun", d.lastRun).put("note", d.lastNote)

    fun parse(o: JSONObject): Data {
        val t = o.optJSONArray("trials") ?: JSONArray()
        val trials = (0 until t.length()).map { t.getJSONObject(it) }.map {
            Trial(
                it.optString("artist"), it.optInt("la"), it.optInt("album"), it.optString("title"), it.optString("cover"),
                it.optString("seed"), it.optLong("added"), runCatching { State.valueOf(it.optString("state")) }.getOrDefault(State.FETCHING),
                it.optString("song"), it.optInt("keep"), it.optString("keepTitle"),
            )
        }
        val r = o.optJSONArray("rejected") ?: JSONArray()
        val p = o.optJSONObject("penalties") ?: JSONObject()
        return Data(
            trials, (0 until r.length()).map { r.getString(it) }.toSet(),
            p.keys().asSequence().associateWith { p.optInt(it) }, o.optInt("kept"), o.optLong("lastRun"), o.optString("note"),
        )
    }

    // ---------- Choosing what to try

    /** How strongly each artist you have should steer suggestions: plays, loves and "not for me". */
    fun seedWeights(plays: List<Play>, loved: List<Song>, frequent: List<Album>, penalties: Map<String, Int>, now: Long = System.currentTimeMillis()): Map<Pair<String, String>, Double> {
        val w = HashMap<Pair<String, String>, Double>()
        val cutoff = now - 90L * 86_400_000
        val names = HashMap<String, String>() // artist name -> navidrome id
        (loved.map { it.artist to it.artistId } + frequent.map { it.artist to it.artistId }).forEach { (n, id) -> if (id.isNotEmpty()) names.putIfAbsent(n, id) }
        fun add(name: String, id: String, v: Double) { if (id.isNotEmpty()) w.merge(name to id, v, Double::plus) }
        plays.filter { it.kind == "music" && it.started >= cutoff }.forEach { p -> names[p.creator]?.let { add(p.creator, it, p.seconds / 600.0) } }
        loved.forEach { add(it.artist, it.artistId, 2.0) }
        frequent.forEachIndexed { i, a -> add(a.artist, a.artistId, 3.0 * (1 - i / 60.0).coerceAtLeast(0.2)) }
        return w.mapValues { (k, v) -> v * Math.pow(0.6, (penalties[Lidarr.norm(k.first)] ?: 0).toDouble()) }
    }

    /** Ranks artists you don't have by how many of your favourites point to them, and how strongly. */
    fun rankCandidates(similar: Map<String, List<String>>, weights: Map<String, Double>, exclude: Set<String>): List<Pair<String, String>> {
        val score = HashMap<String, Double>()
        val because = HashMap<String, Pair<String, Double>>()
        val display = HashMap<String, String>()
        for ((seed, list) in similar) {
            val sw = weights[seed] ?: continue
            list.forEachIndexed { i, name ->
                val key = Lidarr.norm(name)
                if (key.isEmpty() || key in exclude) return@forEachIndexed
                val v = sw * (1.0 - i / (list.size + 5.0))
                score.merge(key, v, Double::plus)
                display.putIfAbsent(key, name)
                if (v > (because[key]?.second ?: 0.0)) because[key] = seed to v
            }
        }
        return score.entries.sortedByDescending { it.value }.map { display[it.key]!! to because[it.key]!!.first }
    }

    /** The best single to try: popular, and not a remix, live or acoustic version. Else a short EP. */
    fun pickRelease(albums: List<Lidarr.LAlbum>): Lidarr.LAlbum? {
        val odd = Regex("""(?i)remix|live|acoustic|edit\)|version|instrumental|karaoke|demo|mix\)""")
        val singles = albums.filter { it.type.equals("Single", true) && !odd.containsMatchIn(it.title) }
        singles.maxWithOrNull(compareBy<Lidarr.LAlbum> { it.votes }.thenBy { it.released })?.let { return it }
        return albums.filter { it.type.equals("EP", true) && it.trackCount in 1..6 && !odd.containsMatchIn(it.title) }
            .maxByOrNull { it.votes }
    }

    // ---------- The work

    /** Checks on everything, then tops up if running low. Safe to call often. */
    suspend fun run(ctx: Context, topUp: Boolean = true) = withContext(Dispatchers.IO) {
        if (!Prefs.discoverReady) return@withContext
        lock.withLock {
            load()
            runCatching { refresh() }.onFailure { EventLog.add("Discover check failed: ${it.message}") }
            if (topUp) runCatching { refill() }.onFailure { EventLog.add("Discover top-up failed: ${it.message}"); save(data.value.copy(lastNote = it.message.orEmpty())) }
        }
    }

    private fun refresh() {
        var d = data.value
        val now = System.currentTimeMillis()
        val plays = ListenLog.all()
        val out = mutableListOf<Trial>()
        var scanned = false
        for (t in d.trials) {
            when (t.state) {
                State.FETCHING -> {
                    val a = Lidarr.album(t.albumId)
                    if (a != null && a.files > 0) {
                        if (!scanned) { Navidrome.startScanBlocking(); scanned = true }
                        val song = findSong(t)
                        out += if (song != null) t.copy(state = State.READY, songId = song.id, cover = t.cover) else t
                    } else if (now - t.addedAt > 4 * 86_400_000L) {
                        // Never arrived: drop it quietly.
                        runCatching { Lidarr.deleteArtist(t.lidarrArtistId, exclude = false) }
                        EventLog.add("Discover: ${t.artist} never arrived, dropped")
                    } else out += t
                }
                State.READY -> {
                    // Played all the way through twice without a decision: swap it out.
                    val full = plays.count { it.kind == "music" && it.item == t.songId && it.duration > 0 && it.seconds >= it.duration * 0.85 }
                    if (full >= 2) {
                        runCatching { Lidarr.deleteArtist(t.lidarrArtistId, exclude = true) }
                        d = d.copy(rejected = d.rejected + Lidarr.norm(t.artist))
                        EventLog.add("Discover: ${t.artist} played twice without a decision, swapped out")
                    } else out += t
                }
                State.KEEPING -> {
                    val a = Lidarr.album(t.keepAlbumId)
                    if (a != null && a.files >= a.trackCount && a.trackCount > 0) {
                        d = d.copy(kept = d.kept + 1)
                        EventLog.add("Discover: ${t.keepAlbumTitle} by ${t.artist} is in your library")
                    } else out += t
                }
            }
        }
        save(d.copy(trials = out))
    }

    private fun findSong(t: Trial): Song? {
        val want = Lidarr.norm(t.title)
        val results = Navidrome.searchSongsInBlocking("${t.artist} ${t.title}", Prefs.ndDiscoverFolder) +
            Navidrome.searchSongsInBlocking(t.title, Prefs.ndDiscoverFolder)
        val byArtist = results.filter { Lidarr.norm(it.artist).contains(Lidarr.norm(t.artist)) || Lidarr.norm(t.artist).contains(Lidarr.norm(it.artist)) }
        return byArtist.firstOrNull { Lidarr.norm(it.title) == want } ?: byArtist.firstOrNull { want.contains(Lidarr.norm(it.title)) || Lidarr.norm(it.title).contains(want) } ?: byArtist.firstOrNull()
    }

    private suspend fun refill() {
        var d = data.value
        val active = d.trials.count { it.state != State.KEEPING }
        if (active >= Prefs.discoverLow && d.trials.isNotEmpty()) return
        var need = Prefs.discoverTarget - active
        if (need <= 0) return

        val loved = Navidrome.lovedBlocking()
        val frequent = Navidrome.albumsBlocking("frequent", 60)
        val weights = seedWeights(ListenLog.all(), loved, frequent, d.penalties)
        val seeds = weights.entries.sortedByDescending { it.value }.take(14)
        if (seeds.isEmpty()) { save(d.copy(lastNote = "Play or love some music first, so Audium knows what you like.")); return }
        val similar = seeds.associate { (k, _) -> k.first to Navidrome.similarAbsentBlocking(k.second) }
        val have = Navidrome.artistNamesBlocking().map(Lidarr::norm).toSet()
        val exclude = have + d.rejected + d.trials.map { Lidarr.norm(it.artist) }
        val ranked = rankCandidates(similar, seeds.associate { it.key.first to it.value }, exclude)
        if (ranked.isEmpty()) { save(d.copy(lastNote = "Navidrome didn't suggest any similar artists. It needs Last.fm switched on to do this.")); return }

        val discoverProfile = Lidarr.discoverProfile()
        val added = mutableListOf<Trial>()
        // Mix it up a little, so it isn't always the same top few.
        val pool = (ranked.take(need * 2).shuffled() + ranked.drop(need * 2)).take(need * 4)
        for ((name, seed) in pool) {
            if (need <= 0) break
            val found = runCatching { Lidarr.lookupArtist(name) }.getOrNull() ?: continue
            if (found.id != 0) continue // already in Lidarr
            val artist = runCatching { Lidarr.addArtist(found, Prefs.discoverRoot, discoverProfile) }.getOrNull() ?: continue
            var albums = emptyList<Lidarr.LAlbum>()
            for (i in 0 until 18) { // Lidarr fills in the releases a few seconds after adding
                albums = runCatching { Lidarr.albums(artist.id) }.getOrDefault(emptyList())
                if (albums.isNotEmpty()) break
                delay(5_000)
            }
            val pick = pickRelease(albums)
            if (pick == null) {
                runCatching { Lidarr.deleteArtist(artist.id, exclude = false) }
                continue
            }
            runCatching { Lidarr.monitorAndSearch(listOf(pick.id)) }.onFailure { runCatching { Lidarr.deleteArtist(artist.id, false) }; return@onFailure }
            added += Trial(found.name, artist.id, pick.id, pick.title, pick.cover, seed, System.currentTimeMillis(), State.FETCHING)
            need--
            d = data.value.copy(trials = data.value.trials + added.last())
            save(d)
        }
        save(data.value.copy(lastRun = System.currentTimeMillis(), lastNote = if (added.isEmpty()) "Couldn't find anything new this time. Audium will try again later." else ""))
        EventLog.add("Discover: asked Lidarr for ${added.size} trial songs")
    }

    // ---------- Your decisions

    sealed interface KeepResult {
        data class Fetching(val album: String) : KeepResult
        data object OnlySingle : KeepResult
    }

    /** Fetches the whole album the song is from into the main library, then deletes the trial. */
    suspend fun keep(t: Trial): KeepResult = withContext(Dispatchers.IO) {
        lock.withLock {
            val want = Lidarr.norm(t.title.substringBefore(" (").substringBefore(" - "))
            val albums = Lidarr.albums(t.lidarrArtistId).filter { it.type.equals("Album", true) }.sortedBy { it.released }
            val home = albums.firstOrNull { a -> runCatching { Lidarr.tracks(a.id) }.getOrDefault(emptyList()).any { Lidarr.norm(it.title) == want } }
                ?: return@withLock KeepResult.OnlySingle
            Lidarr.dropAlbum(t.albumId)
            Lidarr.moveArtist(t.lidarrArtistId, Prefs.mainRoot, Lidarr.mainProfile())
            Lidarr.monitorAndSearch(listOf(home.id))
            update(t) { it.copy(state = State.KEEPING, keepAlbumId = home.id, keepAlbumTitle = home.title) }
            EventLog.add("Discover: keeping ${t.artist}, fetching ${home.title}")
            KeepResult.Fetching(home.title)
        }
    }

    /** For songs that were never on an album: keep the single itself. */
    suspend fun keepSingle(t: Trial) = withContext(Dispatchers.IO) {
        lock.withLock {
            Lidarr.moveArtist(t.lidarrArtistId, Prefs.mainRoot, null)
            val d = data.value
            save(d.copy(trials = d.trials.filter { it !== t && it.albumId != t.albumId }, kept = d.kept + 1))
        }
    }

    /** Deletes the trial and its artist. notForMe also steers future suggestions away from it. */
    suspend fun remove(t: Trial, notForMe: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { Lidarr.deleteArtist(t.lidarrArtistId, exclude = true) }
            val d = data.value
            val pen = if (notForMe) d.penalties + (Lidarr.norm(t.seed) to ((d.penalties[Lidarr.norm(t.seed)] ?: 0) + 1)) else d.penalties
            save(d.copy(trials = d.trials.filter { it.albumId != t.albumId }, rejected = d.rejected + Lidarr.norm(t.artist), penalties = pen))
        }
    }

    private fun update(t: Trial, f: (Trial) -> Trial) {
        val d = data.value
        save(d.copy(trials = d.trials.map { if (it.albumId == t.albumId) f(it) else it }))
    }

    // ---------- Running in the background

    class Worker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result {
            return try { run(applicationContext); Result.success() } catch (e: Exception) { Result.retry() }
        }
    }

    /** Checks every few hours. The NAS does the downloading, so the phone only sends a few small requests. */
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<Worker>(4, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("discover", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
