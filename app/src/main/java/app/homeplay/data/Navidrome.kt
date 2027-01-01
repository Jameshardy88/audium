package app.homeplay.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest

/** Talks to Navidrome using the standard Subsonic API. */
object Navidrome {
    private fun base() = Prefs.ndUrl

    private fun md5(s: String) =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun auth(): String {
        val salt = Prefs.ndSalt
        return "u=${enc(Prefs.ndUser)}&t=${md5(Prefs.ndPass + salt)}&s=$salt&v=1.16.1&c=Audium&f=json"
    }

    /** Calls that list music take a library, so Discover's trial songs stay out of everything else. */
    private val libraryCalls = setOf("getAlbumList2", "getRandomSongs", "search3", "getArtists", "getStarred2", "getSongsByGenre")

    private fun url(method: String, params: String = ""): String {
        val lib = Prefs.ndMainFolder
        val p = if (lib.isNotEmpty() && method in libraryCalls && !params.contains("musicFolderId="))
            (if (params.isEmpty()) "" else "$params&") + "musicFolderId=$lib" else params
        return "${base()}/rest/$method?${auth()}" + if (p.isEmpty()) "" else "&$p"
    }

    /** Quick check that Navidrome answers and accepts the login. */
    fun pingBlocking(client: okhttp3.OkHttpClient) { call("ping", "", client) }

    /** Library pages worth keeping for offline browsing (not random picks, play reports or changes). */
    private fun keepsOffline(method: String) =
        (method.startsWith("get") || method == "search3") && method !in setOf("getRandomSongs", "getSimilarSongs2", "getTopSongs", "getLyricsBySongId", "getLyrics")

    private fun request(method: String, params: String): Request {
        // A long list of songs doesn't fit in a web address, so it goes in the body instead.
        if (params.length < 4000) return Request.Builder().url(url(method, params)).build()
        val form = params.toRequestBody("application/x-www-form-urlencoded".toMediaType())
        return Request.Builder().url(url(method)).post(form).build()
    }

    private fun call(method: String, params: String = "", client: okhttp3.OkHttpClient = Net.client): JSONObject {
        val fetchText = {
            client.newCall(request(method, params)).execute().use { r ->
                if (r.code >= 500) throw IOException("Server error ${r.code}")
                if (!r.isSuccessful) throw IOException("Navidrome error ${r.code}")
                val text = r.body!!.string()
                check(JSONObject(text).getJSONObject("subsonic-response"))
                text
            }
        }
        if (!keepsOffline(method) || client !== Net.client) return JSONObject(fetchText()).getJSONObject("subsonic-response")
        return OfflineStore.fetch("nd", "$method?$params", OfflineStore::isConnectionProblem, fetchText) {
            JSONObject(it).getJSONObject("subsonic-response")
        }
    }

    private fun check(res: JSONObject) {
        if (res.str("status") != "ok") {
            val err = res.optJSONObject("error")
            if (err?.optInt("code") == 40) {
                throw IOException("Wrong username or password. After a few wrong tries Navidrome blocks logins for a few minutes, so wait a bit before trying again.")
            }
            throw IOException(err?.str("message")?.ifEmpty { null } ?: "Navidrome error")
        }
    }

    /** Search with no signal: looks through everything saved for offline use. */
    private fun offlineSearch(query: String): SearchResult {
        val q = query.trim().lowercase()
        fun hit(vararg s: String) = s.any { it.lowercase().contains(q) }
        val artists = OfflineStore.all("nd", "getArtists").flatMap { body ->
            JSONObject(body).getJSONObject("subsonic-response").optJSONObject("artists")?.optJSONArray("index")?.objects().orEmpty()
                .flatMap { it.optJSONArray("artist")?.objects().orEmpty() }
                .map { Artist(it.str("id"), it.str("name"), it.optInt("albumCount", 0), it.str("coverArt")) }
        }.filter { hit(it.name) }.distinctBy { it.id }.take(10).toList()
        val albumPages = OfflineStore.all("nd", "getAlbum").mapNotNull { JSONObject(it).getJSONObject("subsonic-response").optJSONObject("album") }.toList()
        val listed = OfflineStore.all("nd", "getAlbumList2").flatMap {
            JSONObject(it).getJSONObject("subsonic-response").optJSONObject("albumList2")?.optJSONArray("album")?.objects().orEmpty()
        }
        val albums = (albumPages.asSequence() + listed).map(::parseAlbum).filter { hit(it.name, it.artist) }.distinctBy { it.id }.take(20).toList()
        val songs = albumPages.asSequence().flatMap { it.optJSONArray("song")?.objects().orEmpty() }.map(::parseSong)
            .filter { hit(it.title, it.artist, it.album) }.distinctBy { it.id }.take(60).toList()
        return SearchResult(artists, albums, songs)
    }

    suspend fun test() = withContext(Dispatchers.IO) { call("ping"); Unit }

    /** Navidrome's libraries (music folders). Recent versions can have several. */
    suspend fun musicFolders(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        call("getMusicFolders").optJSONObject("musicFolders")?.optJSONArray("musicFolder")?.objects()
            ?.map { it.str("id") to it.str("name") } ?: emptyList()
    }

    /** Artists similar to this one that aren't in your library (from Last.fm, through Navidrome). */
    fun similarAbsentBlocking(artistId: String, count: Int = 20): List<String> = runCatching {
        call("getArtistInfo2", "id=${enc(artistId)}&count=$count&includeNotPresent=true")
            .optJSONObject("artistInfo2")?.optJSONArray("similarArtist")?.objects()
            ?.filter { it.str("id").isEmpty() || it.str("id").startsWith("-") }
            ?.map { it.str("name") }?.filter { it.isNotBlank() }
    }.getOrNull() ?: emptyList()

    /** Songs in one library matching a search, for finding trial songs once they've arrived. */
    fun searchSongsInBlocking(query: String, folderId: String): List<Song> = runCatching {
        val folder = if (folderId.isNotEmpty()) "&musicFolderId=$folderId" else ""
        call("search3", "query=${enc(query)}&songCount=40&albumCount=0&artistCount=0$folder")
            .optJSONObject("searchResult3")?.optJSONArray("song")?.objects()?.map(::parseSong)
    }.getOrNull() ?: emptyList()

    /** Asks Navidrome to look for new files now (needs an admin login; ignored otherwise). */
    fun startScanBlocking() { runCatching { call("startScan") } }

    fun albumsBlocking(type: String, size: Int) = runCatching {
        call("getAlbumList2", "type=$type&size=$size").optJSONObject("albumList2")?.optJSONArray("album")?.objects()?.map(::parseAlbum)
    }.getOrNull() ?: emptyList()

    fun lovedBlocking() = runCatching {
        call("getStarred2").optJSONObject("starred2")?.optJSONArray("song")?.objects()?.map(::parseSong)
    }.getOrNull() ?: emptyList()

    fun artistNamesBlocking() = runCatching {
        call("getArtists", "musicFolderId=${Prefs.ndMainFolder}".takeIf { Prefs.ndMainFolder.isNotEmpty() } ?: "")
            .optJSONObject("artists")?.optJSONArray("index")?.objects()
            ?.flatMap { idx -> idx.optJSONArray("artist")?.objects() ?: emptyList() }?.map { it.str("name") }
    }.getOrNull() ?: emptyList()

    /** type: newest, alphabeticalByName, frequent, recent, random, starred */
    suspend fun albums(type: String, size: Int = 500): List<Album> = withContext(Dispatchers.IO) {
        call("getAlbumList2", "type=$type&size=$size").optJSONObject("albumList2")
            ?.optJSONArray("album")?.objects()?.map(::parseAlbum) ?: emptyList()
    }

    suspend fun albumsByGenre(genre: String): List<Album> = withContext(Dispatchers.IO) {
        call("getAlbumList2", "type=byGenre&genre=${enc(genre)}&size=500").optJSONObject("albumList2")
            ?.optJSONArray("album")?.objects()?.map(::parseAlbum) ?: emptyList()
    }

    suspend fun album(id: String): Pair<Album, List<Song>> = withContext(Dispatchers.IO) {
        val a = call("getAlbum", "id=${enc(id)}").getJSONObject("album")
        parseAlbum(a) to (a.optJSONArray("song")?.objects()?.map(::parseSong) ?: emptyList())
    }

    suspend fun artists(): List<Artist> = withContext(Dispatchers.IO) {
        call("getArtists").optJSONObject("artists")?.optJSONArray("index")?.objects()
            ?.flatMap { idx -> idx.optJSONArray("artist")?.objects() ?: emptyList() }
            ?.map { Artist(it.str("id"), it.str("name"), it.optInt("albumCount", 0), it.str("coverArt")) }
            ?: emptyList()
    }

    suspend fun artistAlbums(id: String): List<Album> = withContext(Dispatchers.IO) {
        call("getArtist", "id=${enc(id)}").optJSONObject("artist")
            ?.optJSONArray("album")?.objects()?.map(::parseAlbum)
            ?.sortedByDescending { it.year } ?: emptyList()
    }

    suspend fun genres(): List<Genre> = withContext(Dispatchers.IO) {
        call("getGenres").optJSONObject("genres")?.optJSONArray("genre")?.objects()
            ?.map { Genre(it.str("value"), it.optInt("albumCount", 0), it.optInt("songCount", 0)) }
            ?.filter { it.name.isNotBlank() && it.albumCount > 0 }
            ?.sortedByDescending { it.albumCount } ?: emptyList()
    }

    suspend fun playlists(): List<Playlist> = withContext(Dispatchers.IO) {
        call("getPlaylists").optJSONObject("playlists")
            ?.optJSONArray("playlist")?.objects()?.map(::parsePlaylist) ?: emptyList()
    }

    suspend fun playlistSongs(id: String): List<Song> = withContext(Dispatchers.IO) {
        call("getPlaylist", "id=${enc(id)}").optJSONObject("playlist")
            ?.optJSONArray("entry")?.objects()?.map(::parseSong) ?: emptyList()
    }

    // ---------- Making and changing playlists

    private fun ids(songs: List<String>, name: String = "songId") = songs.joinToString("") { "&$name=${enc(it)}" }

    suspend fun newPlaylist(name: String, songIds: List<String> = emptyList()): Playlist = withContext(Dispatchers.IO) {
        val made = call("createPlaylist", "name=${enc(name)}" + ids(songIds)).optJSONObject("playlist")
        made?.let(::parsePlaylist) ?: playlists().last { it.name == name }
    }

    /** Adds the songs that aren't in it already. Returns how many that was. */
    suspend fun addToPlaylist(id: String, songIds: List<String>): Int = withContext(Dispatchers.IO) {
        val there = freshSongs(id).toSet()
        val new = songIds.distinct().filter { it !in there }
        if (new.isNotEmpty()) call("updatePlaylist", "playlistId=${enc(id)}" + ids(new, "songIdToAdd"))
        new.size
    }

    /** What's in a playlist on the server right now, never the copy saved on the phone. */
    private fun freshSongs(id: String): List<String> {
        val text = Net.client.newCall(request("getPlaylist", "id=${enc(id)}")).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Navidrome error ${r.code}")
            r.body!!.string()
        }
        val res = JSONObject(text).getJSONObject("subsonic-response")
        check(res)
        return res.optJSONObject("playlist")?.optJSONArray("entry")?.objects()?.map { it.str("id") }.orEmpty()
    }

    /**
     * Saves a new name, order and set of songs. [was] is what the playlist held when editing began: if it's
     * been changed somewhere else since, nothing is saved, so those changes aren't lost.
     */
    suspend fun savePlaylist(id: String, name: String?, was: List<String>, now: List<String>) = withContext(Dispatchers.IO) {
        if (was != now) {
            if (freshSongs(id) != was) throw IOException("This playlist was changed somewhere else. Pull down to refresh, then try again.")
            // Navidrome takes an empty list to mean "leave the songs alone", so emptying one means removing each song.
            if (now.isEmpty()) call("updatePlaylist", "playlistId=${enc(id)}" + was.indices.joinToString("") { "&songIndexToRemove=$it" })
            else call("createPlaylist", "playlistId=${enc(id)}" + ids(now))
        }
        if (name != null) call("updatePlaylist", "playlistId=${enc(id)}&name=${enc(name)}")
        Unit
    }

    suspend fun deletePlaylist(id: String) = withContext(Dispatchers.IO) { call("deletePlaylist", "id=${enc(id)}"); Unit }

    /** A few lines about an artist, which Navidrome gets from Last.fm. Empty if it has none. */
    suspend fun artistBio(id: String): String = withContext(Dispatchers.IO) {
        call("getArtistInfo2", "id=${enc(id)}&count=1").optJSONObject("artistInfo2")?.str("biography").orEmpty()
            .replace(Regex("<a [^>]*>[^<]*Last\\.fm[^<]*</a>\\.?", RegexOption.IGNORE_CASE), "").trim()
    }

    suspend fun randomSongs(size: Int = 100): List<Song> = withContext(Dispatchers.IO) {
        call("getRandomSongs", "size=$size").optJSONObject("randomSongs")
            ?.optJSONArray("song")?.objects()?.map(::parseSong) ?: emptyList()
    }

    /** Songs from your library that sound like this song, artist or album (Navidrome asks Last.fm). */
    suspend fun similarSongs(id: String, count: Int = 50): List<Song> = withContext(Dispatchers.IO) {
        runCatching {
            call("getSimilarSongs2", "id=${enc(id)}&count=$count").optJSONObject("similarSongs2")
                ?.optJSONArray("song")?.objects()?.map(::parseSong)
        }.getOrNull() ?: emptyList()
    }

    /** An artist's most popular songs that you have. */
    suspend fun topSongs(artist: String, count: Int = 20): List<Song> = withContext(Dispatchers.IO) {
        runCatching {
            call("getTopSongs", "artist=${enc(artist)}&count=$count").optJSONObject("topSongs")
                ?.optJSONArray("song")?.objects()?.map(::parseSong)
        }.getOrNull() ?: emptyList()
    }

    suspend fun randomSongs(size: Int, genre: String?, fromYear: Int? = null, toYear: Int? = null): List<Song> = withContext(Dispatchers.IO) {
        val params = buildString {
            append("size=$size")
            if (!genre.isNullOrBlank()) append("&genre=${enc(genre)}")
            if (fromYear != null) append("&fromYear=$fromYear")
            if (toYear != null) append("&toYear=$toYear")
        }
        call("getRandomSongs", params).optJSONObject("randomSongs")?.optJSONArray("song")?.objects()?.map(::parseSong) ?: emptyList()
    }

    suspend fun song(id: String): Song? = withContext(Dispatchers.IO) {
        runCatching { call("getSong", "id=${enc(id)}").optJSONObject("song")?.let(::parseSong) }.getOrNull()
    }

    data class SearchResult(val artists: List<Artist>, val albums: List<Album>, val songs: List<Song>)

    suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        val r = try {
            call("search3", "query=${enc(query)}&albumCount=20&songCount=60&artistCount=10")
                .optJSONObject("searchResult3") ?: JSONObject()
        } catch (e: IOException) {
            if (e.message?.startsWith("No signal") == true) return@withContext offlineSearch(query) else throw e
        }
        SearchResult(
            artists = r.optJSONArray("artist")?.objects()
                ?.map { Artist(it.str("id"), it.str("name"), it.optInt("albumCount", 0), it.str("coverArt")) } ?: emptyList(),
            albums = r.optJSONArray("album")?.objects()?.map(::parseAlbum) ?: emptyList(),
            songs = r.optJSONArray("song")?.objects()?.map(::parseSong) ?: emptyList(),
        )
    }

    // ---------- Loves, ratings and play reports

    /** Loves changed in this session, so every screen shows the latest without reloading. */
    val loved = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    val ratings = androidx.compose.runtime.mutableStateMapOf<String, Int>()

    fun isLoved(s: Song) = loved[s.id] ?: s.starred
    fun ratingOf(s: Song) = ratings[s.id] ?: s.rating

    suspend fun setLoved(songId: String, on: Boolean) = withContext(Dispatchers.IO) {
        loved[songId] = on
        try {
            call(if (on) "star" else "unstar", "id=${enc(songId)}"); Unit
        } catch (e: Exception) {
            loved[songId] = !on
            throw e
        }
    }

    suspend fun setRating(songId: String, rating: Int) = withContext(Dispatchers.IO) {
        call("setRating", "id=${enc(songId)}&rating=$rating")
        ratings[songId] = rating
    }

    suspend fun lovedSongs(): List<Song> = withContext(Dispatchers.IO) {
        call("getStarred2").optJSONObject("starred2")?.optJSONArray("song")?.objects()?.map(::parseSong) ?: emptyList()
    }

    /**
     * Tells Navidrome a song is playing (submission = false) or was listened to (true).
     * Navidrome counts the play and passes it on to Last.fm or ListenBrainz if you linked them there.
     */
    fun scrobbleBlocking(songId: String, submission: Boolean, timeMs: Long) {
        call("scrobble", "id=${enc(songId)}&submission=$submission&time=$timeMs")
    }

    // ---------- Lyrics

    /** Synced or plain lyrics stored with the song in Navidrome, if any. */
    fun lyricsBlocking(songId: String, artist: String, title: String): Lyrics? {
        runCatching {
            val list = call("getLyricsBySongId", "id=${enc(songId)}").optJSONObject("lyricsList")
                ?.optJSONArray("structuredLyrics")?.objects().orEmpty()
            val best = list.firstOrNull { it.optBoolean("synced") } ?: list.firstOrNull()
            if (best != null) {
                val synced = best.optBoolean("synced")
                val lines = best.optJSONArray("line")?.objects()?.map { LyricLine(it.optLong("start", 0L), it.str("value")) }.orEmpty()
                if (lines.any { it.text.isNotBlank() }) return Lyrics(synced, lines, "Navidrome")
            }
        }
        runCatching {
            val text = call("getLyrics", "artist=${enc(artist)}&title=${enc(title)}").optJSONObject("lyrics")?.str("value").orEmpty()
            if (text.isNotBlank()) return Lyrics(false, text.lines().map { LyricLine(0, it) }, "Navidrome")
        }
        return null
    }

    fun streamUrl(songId: String) = url("stream", "id=${enc(songId)}")

    fun coverUrl(coverArt: String, size: Int = 500): String? =
        if (coverArt.isEmpty()) null else url("getCoverArt", "id=${enc(coverArt)}&size=$size")

    private fun parseAlbum(o: JSONObject) = Album(
        id = o.str("id"),
        name = o.str("name").ifEmpty { o.str("title") },
        artist = o.str("artist"),
        artistId = o.str("artistId"),
        coverArt = o.str("coverArt"),
        songCount = o.optInt("songCount", 0),
        year = o.optInt("year", 0),
        genre = o.str("genre"),
        duration = o.optInt("duration", 0),
        playCount = o.optInt("playCount", 0),
    )

    private fun parseSong(o: JSONObject) = Song(
        id = o.str("id"),
        title = o.str("title"),
        artist = o.str("artist"),
        album = o.str("album"),
        albumId = o.str("albumId"),
        coverArt = o.str("coverArt"),
        duration = o.optInt("duration", 0),
        track = o.optInt("track", 0),
        starred = o.has("starred") && !o.isNull("starred"),
        rating = o.optInt("userRating", 0),
        genre = o.str("genre"),
        artistId = o.str("artistId"),
        trackGain = o.optJSONObject("replayGain")?.optDouble("trackGain", Double.NaN) ?: Double.NaN,
        albumGain = o.optJSONObject("replayGain")?.optDouble("albumGain", Double.NaN) ?: Double.NaN,
    )

    private fun parsePlaylist(o: JSONObject) = Playlist(
        o.str("id"), o.str("name"), o.optInt("songCount", 0), o.str("coverArt"), o.optInt("duration", 0),
        mine = !o.optBoolean("readonly", false) && (o.str("owner").isEmpty() || o.str("owner").equals(Prefs.ndUser, ignoreCase = true)),
    )
}
