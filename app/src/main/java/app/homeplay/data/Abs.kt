package app.homeplay.data

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/** Talks to the Audiobookshelf server for books, podcasts and listening progress. */
object Abs {
    private val JSON = "application/json".toMediaType()

    class NotFound : IOException("Not found")

    /** Latest listening progress for everything, shared by all screens. */
    var progress by mutableStateOf<Map<String, ServerProgress>>(emptyMap())
        internal set

    /** Book details for things being played, so the player can show chapters. */
    val details = java.util.concurrent.ConcurrentHashMap<String, AbsDetail>()

    fun base() = Prefs.absUrl

    fun isAbsUrl(url: HttpUrl): Boolean {
        val b = base().toHttpUrlOrNull() ?: return false
        return b.host == url.host && b.port == url.port
    }

    fun coverUrl(itemId: String) = "${base()}/api/items/$itemId/cover?width=600"
    fun fileUrl(itemId: String, ino: String) = "${base()}/api/items/$itemId/file/$ino"
    fun authorImageUrl(authorId: String, width: Int = 300) = "${base()}/api/authors/$authorId/image?width=$width"
    fun progressKey(itemId: String, episodeId: String?) =
        if (episodeId.isNullOrEmpty()) itemId else "$itemId/$episodeId"

    /** Builds an Audiobookshelf list filter such as genres.<base64> */
    fun filter(group: String, value: String): String {
        val b64 = Base64.encodeToString(value.toByteArray(), Base64.NO_WRAP)
        return "$group.${URLEncoder.encode(b64, "UTF-8")}"
    }

    /** Signs in and stores the login token. Blocking: call from a background thread. */
    fun loginBlocking(): String {
        val body = JSONObject().put("username", Prefs.absUser).put("password", Prefs.absPass)
        val req = Request.Builder()
            .url("${base()}/login")
            .header("x-return-tokens", "true")
            .post(body.toString().toRequestBody(JSON))
            .build()
        Net.client.newCall(req).execute().use { r ->
            if (r.code == 401) throw IOException("Wrong username or password")
            if (!r.isSuccessful) throw IOException("Login failed (${r.code})")
            val user = JSONObject(r.body!!.string()).getJSONObject("user")
            // The older "token" never expires, so prefer it when the server still sends it.
            val token = user.str("token").ifEmpty { user.str("accessToken") }
            if (token.isEmpty()) throw IOException("Server did not return a login token")
            Prefs.absToken = token
            return token
        }
    }

    private fun getText(path: String): String = OfflineStore.fetch("abs", path, OfflineStore::isConnectionProblem, {
        if (Prefs.absToken.isEmpty()) loginBlocking()
        val req = Request.Builder().url(base() + path).build()
        Net.client.newCall(req).execute().use { r ->
            if (r.code == 404) throw NotFound()
            if (r.code >= 500) throw IOException("Server error ${r.code}")
            if (!r.isSuccessful) throw IOException("Audiobookshelf error ${r.code}")
            r.body!!.string()
        }
    }) { it }

    private fun getJson(path: String) = JSONObject(getText(path))
    private fun getArray(path: String) = JSONArray(getText(path))

    suspend fun test() = withContext(Dispatchers.IO) { loginBlocking(); Unit }

    suspend fun libraries(mediaType: String): List<AbsLibrary> = withContext(Dispatchers.IO) {
        getJson("/api/libraries").getJSONArray("libraries").objects()
            .map { AbsLibrary(it.str("id"), it.str("name"), it.str("mediaType").ifEmpty { "book" }) }
            .filter { it.mediaType == mediaType }
    }

    /** sort examples: media.metadata.title, media.metadata.authorName, addedAt, media.duration */
    suspend fun items(
        libraryId: String,
        filter: String? = null,
        sort: String = "media.metadata.title",
        desc: Boolean = false,
    ): List<AbsItem> = withContext(Dispatchers.IO) {
        val f = filter?.let { "&filter=$it" } ?: ""
        getJson("/api/libraries/$libraryId/items?limit=3000&sort=$sort&desc=${if (desc) 1 else 0}$f")
            .getJSONArray("results").objects().map(::parseSummary)
    }

    /** The same rows the Audiobookshelf home page shows. */
    suspend fun personalized(libraryId: String): List<AbsShelf> = withContext(Dispatchers.IO) {
        getArray("/api/libraries/$libraryId/personalized?limit=15").objects().map { s ->
            val ents = s.optJSONArray("entities")?.objects() ?: emptyList()
            val id = s.str("id")
            val label = s.str("label").ifEmpty { id.replace('-', ' ').replaceFirstChar { it.uppercase() } }
            when (s.str("type")) {
                "book", "podcast" -> AbsShelf(id, label, items = ents.map(::parseSummary))
                "series" -> AbsShelf(id, label, series = ents.map(::parseSeries))
                "authors" -> AbsShelf(id, label, authors = ents.map(::parseAuthor))
                "episode" -> AbsShelf(id, label, episodes = ents.mapNotNull { e ->
                    val ep = e.optJSONObject("recentEpisode")?.let(::parseEpisode) ?: return@mapNotNull null
                    AbsEpisodeRef(parseSummary(e), ep)
                })
                else -> AbsShelf(id, label)
            }
        }.filter { !it.isEmpty }
    }

    suspend fun filterData(libraryId: String): AbsFilterData = withContext(Dispatchers.IO) {
        val o = getJson("/api/libraries/$libraryId/filterdata")
        AbsFilterData(
            genres = o.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.optString(it) } }
                ?.filter { it.isNotBlank() }?.sorted() ?: emptyList(),
            authors = o.optJSONArray("authors")?.objects()?.map(::parseAuthor) ?: emptyList(),
            series = o.optJSONArray("series")?.objects()?.map { AbsSeries(it.str("id"), it.str("name"), emptyList()) } ?: emptyList(),
        )
    }

    suspend fun seriesList(libraryId: String): List<AbsSeries> = withContext(Dispatchers.IO) {
        getJson("/api/libraries/$libraryId/series?limit=1000&sort=name")
            .optJSONArray("results")?.objects()?.map(::parseSeries) ?: emptyList()
    }

    suspend fun authors(libraryId: String): List<AbsAuthor> = withContext(Dispatchers.IO) {
        getJson("/api/libraries/$libraryId/authors").optJSONArray("authors")?.objects()
            ?.map(::parseAuthor)?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    /** What the server knows about an author, if anything. */
    suspend fun authorBio(authorId: String): String = withContext(Dispatchers.IO) { getJson("/api/authors/$authorId").str("description").trim() }

    /** Audible's number for a book: from the book's own details, or else by asking the server to look it up. */
    suspend fun asin(b: AbsItem, seriesName: String): String? = withContext(Dispatchers.IO) {
        if (rawMeta[b.id] == null) runCatching { detail(Prefs.app, b.id) }
        rawMeta[b.id]?.second?.str("asin")?.takeIf { it.isNotEmpty() } ?: runCatching {
            fun q(s: String) = URLEncoder.encode(s, "UTF-8")
            getArray("/api/search/books?provider=audible.uk&title=${q(b.title)}&author=${q(b.author.substringBefore(','))}").objects().firstOrNull { r ->
                r.optJSONArray("series")?.objects().orEmpty().any { it.str("series").equals(seriesName, ignoreCase = true) } ||
                    r.str("title").equals(b.title, ignoreCase = true)
            }?.str("asin")?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    // ---------- Collections and playlists

    /** Collections first, then your own playlists of books. */
    suspend fun collections(libraryId: String): List<AbsCollection> = withContext(Dispatchers.IO) {
        fun list(what: String) = getJson("/api/libraries/$libraryId/$what?limit=0").let { it.optJSONArray("results") ?: it.optJSONArray(what) }?.objects().orEmpty()
        val shared = list("collections").map { c ->
            AbsCollection(c.str("id"), c.str("name"), c.str("description"), c.optJSONArray("books")?.objects().orEmpty().map(::parseSummary), false)
        }
        // Playlists can hold podcast episodes too; those stay out of the books pages.
        val mine = list("playlists").map { p ->
            val books = p.optJSONArray("items")?.objects().orEmpty().filter { it.str("episodeId").isEmpty() }.mapNotNull { it.optJSONObject("libraryItem")?.let(::parseSummary) }
            AbsCollection(p.str("id"), p.str("name"), p.str("description"), books, true)
        }
        shared + mine
    }

    suspend fun setInCollection(c: AbsCollection, bookId: String, inside: Boolean) = withContext(Dispatchers.IO) {
        when {
            c.isPlaylist && inside -> send("POST", "/api/playlists/${c.id}/item", JSONObject().put("libraryItemId", bookId))
            c.isPlaylist -> send("DELETE", "/api/playlists/${c.id}/item/$bookId", null)
            inside -> send("POST", "/api/collections/${c.id}/book", JSONObject().put("id", bookId))
            else -> send("DELETE", "/api/collections/${c.id}/book/$bookId", null)
        }
        Unit
    }

    /** Collections are shared and need permission to edit the library; playlists are your own. */
    suspend fun newCollection(libraryId: String, name: String, bookId: String, playlist: Boolean) = withContext(Dispatchers.IO) {
        val o = JSONObject().put("libraryId", libraryId).put("name", name)
        if (playlist) send("POST", "/api/playlists", o.put("items", JSONArray().put(JSONObject().put("libraryItemId", bookId))))
        else send("POST", "/api/collections", o.put("books", JSONArray().put(bookId)))
        Unit
    }

    /** Books in a series, in reading order. */
    suspend fun seriesBooks(libraryId: String, seriesId: String): List<AbsItem> =
        items(libraryId, filter("series", seriesId)).sortedBy { seriesNumber(it.series) }

    private fun seriesNumber(s: String): Double =
        s.substringAfterLast('#', "").trim().toDoubleOrNull() ?: Double.MAX_VALUE

    fun parseSummary(o: JSONObject): AbsItem {
        val media = o.optJSONObject("media") ?: JSONObject()
        val md = media.optJSONObject("metadata") ?: JSONObject()
        val podcast = o.str("mediaType") == "podcast"
        val author = if (podcast) md.str("author") else md.str("authorName").ifEmpty {
            md.optJSONArray("authors")?.objects()?.joinToString(", ") { it.str("name") } ?: ""
        }
        return AbsItem(
            id = o.str("id"),
            title = md.str("title").ifEmpty { "Untitled" },
            author = author,
            duration = media.num("duration"),
            isPodcast = podcast,
            series = md.str("seriesName"),
            libraryId = o.str("libraryId"),
        )
    }

    private fun parseSeries(o: JSONObject) = AbsSeries(
        id = o.str("id"),
        name = o.str("name"),
        books = o.optJSONArray("books")?.objects()?.map(::parseSummary) ?: emptyList(),
    )

    private fun parseAuthor(o: JSONObject) = AbsAuthor(o.str("id"), o.str("name"), o.optInt("numBooks", 0))

    private fun ext(file: JSONObject): String =
        file.optJSONObject("metadata")?.str("ext")?.trimStart('.')?.ifEmpty { null } ?: "mp3"

    private fun parseEpisode(e: JSONObject): AbsEpisode? {
        val af = e.optJSONObject("audioFile") ?: return null
        return AbsEpisode(
            id = e.str("id"),
            title = e.str("title").ifEmpty { "Episode" },
            ino = af.str("ino"),
            ext = ext(af),
            duration = af.num("duration").takeIf { it > 0 } ?: e.num("duration"),
            publishedAt = e.optLong("publishedAt", 0L),
            notes = e.str("description").ifEmpty { e.str("subtitle") },
        )
    }

    /** Full details of a book or podcast. Falls back to the copy saved on the phone when offline. */
    suspend fun detail(context: Context, itemId: String): AbsDetail = withContext(Dispatchers.IO) {
        val json = try {
            getJson("/api/items/$itemId?expanded=1").also { Downloads.saveMeta(context, itemId, it) }
        } catch (e: IOException) {
            Downloads.loadMeta(context, itemId) ?: throw e
        }
        parseDetail(json).also { details[itemId] = it }
    }

    private fun parseDetail(o: JSONObject): AbsDetail {
        val summary = parseSummary(o)
        val media = o.optJSONObject("media") ?: JSONObject()
        val md = media.optJSONObject("metadata") ?: JSONObject()
        rawMeta[summary.id] = o.str("libraryId") to md

        val tracks = mutableListOf<AbsTrack>()
        var offset = 0.0
        media.optJSONArray("audioFiles")?.objects()
            ?.filter { !it.optBoolean("exclude", false) }
            ?.sortedBy { it.optInt("index", 0) }
            ?.forEach { f ->
                val d = f.num("duration")
                tracks += AbsTrack(f.str("ino"), ext(f), d, offset)
                offset += d
            }

        val chapters = media.optJSONArray("chapters")?.objects()?.map {
            AbsChapter(it.num("start"), it.num("end"), it.str("title"))
        }?.sortedBy { it.start } ?: emptyList()

        val episodes = media.optJSONArray("episodes")?.objects()?.mapNotNull(::parseEpisode)
            ?.sortedByDescending { it.publishedAt } ?: emptyList()

        val narrator = md.optJSONArray("narrators")?.let { a -> (0 until a.length()).joinToString(", ") { a.optString(it) } }
            ?: md.str("narratorName")
        val genres = md.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        val series = md.optJSONArray("series")?.objects()?.joinToString(", ") { s ->
            val seq = s.str("sequence")
            if (seq.isNotEmpty()) "${s.str("name")} #$seq" else s.str("name")
        } ?: summary.series

        val total = if (tracks.isNotEmpty()) tracks.sumOf { it.duration } else summary.duration
        return AbsDetail(
            item = summary.copy(duration = total, series = series),
            description = md.str("description"),
            narrator = narrator,
            year = md.str("publishedYear"),
            genres = genres.filter { it.isNotBlank() },
            tracks = tracks,
            chapters = chapters,
            episodes = episodes,
            inSeries = md.optJSONArray("series")?.objects().orEmpty().filter { it.str("id").isNotEmpty() }.map { SeriesPlace(it.str("id"), it.str("name"), it.str("sequence")) },
        )
    }

    /** Each item's library id and raw metadata, as Audiobookshelf describes it. */
    val rawMeta = java.util.concurrent.ConcurrentHashMap<String, Pair<String, JSONObject>>()

    private fun parseProgress(p: JSONObject) = ServerProgress(
        currentTime = p.num("currentTime"),
        progress = p.num("progress"),
        lastUpdate = p.optLong("lastUpdate", 0L),
        isFinished = p.optBoolean("isFinished", false),
        finishedAt = p.optLong("finishedAt", 0L),
    )

    /** Fetches listening progress for everything, keyed by [progressKey]. */
    suspend fun refreshProgress(): Map<String, ServerProgress> = withContext(Dispatchers.IO) {
        val map = getJson("/api/me").optJSONArray("mediaProgress")?.objects()?.associate { p ->
            progressKey(p.str("libraryItemId"), p.str("episodeId")) to parseProgress(p)
        } ?: emptyMap()
        progress = map
        runCatching {
            val playing = app.homeplay.playback.Playback.currentItemId
            Downloads.cleanUpFinished(Prefs.app, map, playing)
        }
        map
    }

    /** Books and podcasts you're part way through, most recent first. */
    suspend fun itemsInProgress(): List<AbsItem> = withContext(Dispatchers.IO) {
        getJson("/api/me/items-in-progress?limit=25").optJSONArray("libraryItems")?.objects().orEmpty().map(::parseSummary)
    }

    /** The next book in the same series, if there is one. */
    suspend fun nextInSeries(context: Context, itemId: String): AbsItem? = withContext(Dispatchers.IO) {
        if (rawMeta[itemId] == null) runCatching { detail(context, itemId) }
        val (libraryId, md) = rawMeta[itemId] ?: return@withContext null
        val series = md.optJSONArray("series")?.optJSONObject(0) ?: return@withContext null
        val seriesId = series.str("id").ifEmpty { return@withContext null }
        val books = seriesBooks(libraryId, seriesId)
        val i = books.indexOfFirst { it.id == itemId }
        if (i < 0) null else books.drop(i + 1).firstOrNull { progress[progressKey(it.id, null)]?.isFinished != true }
    }

    /** The newest episodes across every show in a podcast library, newest first. */
    suspend fun recentEpisodes(libraryId: String): List<AbsEpisodeRef> = withContext(Dispatchers.IO) {
        getJson("/api/libraries/$libraryId/recent-episodes?limit=60").optJSONArray("episodes")?.objects().orEmpty().mapNotNull { e ->
            val ep = parseEpisode(e) ?: return@mapNotNull null
            val podcast = e.optJSONObject("podcast")
            val md = podcast?.optJSONObject("metadata") ?: JSONObject()
            val itemId = e.str("libraryItemId").ifEmpty { podcast?.str("libraryItemId").orEmpty() }
            if (itemId.isEmpty()) return@mapNotNull null
            AbsEpisodeRef(
                AbsItem(itemId, md.str("title").ifEmpty { "Podcast" }, md.str("author"), 0.0, true, "", libraryId),
                ep,
            )
        }
    }

    /** Books, podcasts, authors and series matching a search. */
    suspend fun search(libraryId: String, q: String): List<AbsItem> = withContext(Dispatchers.IO) {
        val o = try {
            getJson("/api/libraries/$libraryId/search?q=${URLEncoder.encode(q, "UTF-8")}&limit=12")
        } catch (e: IOException) {
            if (e.message?.startsWith("No signal") != true) throw e
            // No signal: look through the book and show lists saved on the phone.
            val needle = q.trim().lowercase()
            return@withContext OfflineStore.all("abs", "_api_libraries_").mapNotNull { runCatching { JSONObject(it).optJSONArray("results") }.getOrNull() }
                .flatMap { it.objects() }.filter { it.str("libraryId") == libraryId }.map(::parseSummary)
                .filter { "${it.title} ${it.author} ${it.series}".lowercase().contains(needle) }
                .distinctBy { it.id }.take(24).toList()
        }
        listOf("book", "podcast").flatMap { k ->
            o.optJSONArray(k)?.objects().orEmpty().mapNotNull { it.optJSONObject("libraryItem")?.let(::parseSummary) }
        }
    }

    // ---------- Bookmarks (saved on the server, so they show in every Audiobookshelf app)

    var bookmarks by mutableStateOf<List<AbsBookmark>>(emptyList())
        private set

    suspend fun refreshBookmarks(): List<AbsBookmark> = withContext(Dispatchers.IO) {
        val list = getJson("/api/me").optJSONArray("bookmarks")?.objects()?.map(::parseBookmark) ?: emptyList()
        bookmarks = list
        list
    }

    private fun parseBookmark(o: JSONObject) =
        AbsBookmark(o.str("libraryItemId"), o.str("title"), o.num("time"), o.optLong("createdAt", 0L))

    suspend fun addBookmark(itemId: String, time: Double, title: String) = withContext(Dispatchers.IO) {
        val t = time.toInt()
        val body = JSONObject().put("time", t).put("title", title)
        send("POST", "/api/me/item/$itemId/bookmark", body)
        bookmarks = bookmarks.filterNot { it.itemId == itemId && it.time.toInt() == t } +
            AbsBookmark(itemId, title, t.toDouble(), System.currentTimeMillis())
    }

    suspend fun deleteBookmark(b: AbsBookmark) = withContext(Dispatchers.IO) {
        send("DELETE", "/api/me/item/${b.itemId}/bookmark/${b.time.toInt()}", null)
        bookmarks = bookmarks.filterNot { it.itemId == b.itemId && it.time == b.time }
    }

    private fun send(method: String, path: String, body: Any?): String {
        if (Prefs.absToken.isEmpty()) loginBlocking()
        val rb = body?.toString()?.toRequestBody(JSON)
        val req = Request.Builder().url(base() + path).method(method, rb).build()
        Net.client.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(text.take(200).ifBlank { "Audiobookshelf error ${r.code}" })
            return text
        }
    }

    // ---------- Setting up a podcast library from the app (needs an admin login)

    /** Folders the Audiobookshelf server can see (inside its Docker container). */
    suspend fun serverFolders(path: String = ""): List<String> = withContext(Dispatchers.IO) {
        val q = if (path.isEmpty()) "" else "?path=${URLEncoder.encode(path, "UTF-8")}"
        val text = try { send("GET", "/api/filesystem$q", null) } catch (e: IOException) {
            if (e.message?.contains("Forbidden", true) == true || e.message?.contains("403") == true)
                throw IOException("Your Audiobookshelf login isn't an admin, so it can't create libraries. Sign in with the admin (root) account in Settings, or create the library on the Audiobookshelf website.")
            throw e
        }
        val dirs = if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text).optJSONArray("directories") ?: JSONArray()
        dirs.objects().map { it.str("path").ifEmpty { it.str("fullPath") } }.filter { it.isNotEmpty() }.sorted()
    }

    /** Creates a library in Audiobookshelf. Returns its id. */
    suspend fun createLibrary(name: String, folder: String, mediaType: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("name", name)
            .put("folders", JSONArray().put(JSONObject().put("fullPath", folder)))
            .put("icon", if (mediaType == "podcast") "podcast" else "audiobookshelf")
            .put("mediaType", mediaType)
            .put("provider", if (mediaType == "podcast") "itunes" else "google")
        val o = JSONObject(send("POST", "/api/libraries", body))
        (o.optJSONObject("library") ?: o).str("id")
    }

    // ---------- Finding and adding podcasts

    suspend fun searchPodcasts(term: String): List<PodcastResult> = withContext(Dispatchers.IO) {
        getArray("/api/search/podcast?term=${URLEncoder.encode(term, "UTF-8")}").objects().map {
            PodcastResult(
                title = it.str("title"),
                author = it.str("artistName"),
                cover = it.str("cover"),
                feedUrl = it.str("feedUrl"),
                genres = it.optJSONArray("genres")?.let { a -> (0 until a.length()).map(a::optString) }.orEmpty(),
                episodeCount = it.optInt("trackCount", 0),
            )
        }.filter { it.feedUrl.isNotEmpty() }
    }

    /**
     * Adds a podcast to the Audiobookshelf library, turns on automatic downloads of new
     * episodes and fetches the latest few now. Returns the new show's id.
     */
    private fun setCoverFromUrl(itemId: String, url: String) {
        send("POST", "/api/items/$itemId/cover", JSONObject().put("url", url))
    }

    private var coversChecked = mutableSetOf<String>()

    /**
     * Shows added before this fix have no artwork. Finds them and asks Audiobookshelf to fetch it
     * (once per library each time the app starts). Returns how many were fixed.
     */
    suspend fun fixMissingPodcastCovers(libraryId: String): Int = withContext(Dispatchers.IO) {
        if (!coversChecked.add(libraryId)) return@withContext 0
        val list = JSONObject(send("GET", "/api/libraries/$libraryId/items?limit=3000", null)).optJSONArray("results")?.objects().orEmpty()
        var fixed = 0
        for (o in list) {
            val media = o.optJSONObject("media") ?: continue
            if (media.str("coverPath").isNotEmpty()) continue
            val md = media.optJSONObject("metadata") ?: continue
            var image = md.str("imageUrl")
            if (image.isEmpty() && md.str("feedUrl").isNotEmpty()) {
                image = runCatching {
                    val m = JSONObject(send("POST", "/api/podcasts/feed", JSONObject().put("rssFeed", md.str("feedUrl"))))
                        .getJSONObject("podcast").getJSONObject("metadata")
                    m.str("imageUrl").ifEmpty { m.str("image") }
                }.getOrDefault("")
            }
            if (image.isEmpty()) continue
            if (runCatching { setCoverFromUrl(o.str("id"), image) }.isSuccess) fixed++
        }
        fixed
    }

    suspend fun subscribe(libraryId: String, feedUrl: String, downloadLatest: Int = 3, cover: String = ""): String = withContext(Dispatchers.IO) {
        val feed = JSONObject(send("POST", "/api/podcasts/feed", JSONObject().put("rssFeed", feedUrl)))
            .getJSONObject("podcast")
        val meta = feed.getJSONObject("metadata")

        val libJson = getJson("/api/libraries/$libraryId")
        val folder = (libJson.optJSONObject("library") ?: libJson).optJSONArray("folders")?.objects()?.firstOrNull()
            ?: throw IOException("This library has no folder to save podcasts into")
        val title = meta.str("title").ifEmpty { "Podcast" }
        val safe = title.replace(Regex("""[\/:*?"<>|]"""), "").trim().trimEnd('.').ifEmpty { "Podcast" }

        val metadata = JSONObject()
        for (key in listOf("title", "author", "description", "releaseDate", "feedUrl", "imageUrl", "itunesPageUrl", "itunesId", "itunesArtistId", "language", "type")) {
            if (meta.has(key) && !meta.isNull(key)) metadata.put(key, meta.get(key))
        }
        if (!metadata.has("feedUrl")) metadata.put("feedUrl", feedUrl)
        // The feed calls its artwork "image"; Audiobookshelf downloads the cover from "imageUrl".
        val image = meta.str("imageUrl").ifEmpty { meta.str("image") }.ifEmpty { cover }
        if (image.isNotEmpty()) metadata.put("imageUrl", image)
        metadata.put("explicit", meta.optBoolean("explicit", false))
        metadata.put("genres", meta.optJSONArray("genres") ?: JSONArray())

        val body = JSONObject()
            .put("path", folder.str("fullPath").trimEnd('/', '\\') + "/" + safe)
            .put("folderId", folder.str("id"))
            .put("libraryId", libraryId)
            .put("media", JSONObject().put("metadata", metadata).put("autoDownloadEpisodes", true))
        val created = JSONObject(send("POST", "/api/podcasts", body))
        val id = created.str("id")
        if (id.isNotEmpty() && image.isNotEmpty() && created.optJSONObject("media")?.str("coverPath").isNullOrEmpty()) {
            runCatching { setCoverFromUrl(id, image) }
        }

        val episodes = feed.optJSONArray("episodes")?.objects().orEmpty().take(downloadLatest)
        if (id.isNotEmpty() && episodes.isNotEmpty()) {
            runCatching { send("POST", "/api/podcasts/$id/download-episodes", JSONArray(episodes)) }
        }
        id
    }

    suspend fun progress(itemId: String, episodeId: String?): ServerProgress? = withContext(Dispatchers.IO) {
        try {
            val path = "/api/me/progress/$itemId" + (episodeId?.let { "/$it" } ?: "")
            parseProgress(getJson(path))
        } catch (e: NotFound) {
            null
        }
    }

    /** Sends the listening position to the server. Blocking. */
    fun pushProgressBlocking(itemId: String, episodeId: String?, currentTime: Double, duration: Double, finished: Boolean) {
        if (Prefs.absToken.isEmpty()) loginBlocking()
        val body = JSONObject()
            .put("currentTime", currentTime)
            .put("duration", duration)
            .put("progress", if (duration > 0) (currentTime / duration).coerceIn(0.0, 1.0) else 0.0)
            .put("isFinished", finished)
        val path = "/api/me/progress/$itemId" + (episodeId?.let { "/$it" } ?: "")
        val req = Request.Builder().url(base() + path).patch(body.toString().toRequestBody(JSON)).build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Progress not saved (${r.code})")
        }
        val key = progressKey(itemId, episodeId)
        progress = progress + (key to ServerProgress(currentTime, if (duration > 0) currentTime / duration else 0.0, System.currentTimeMillis(), finished))
    }

    suspend fun setFinished(itemId: String, episodeId: String?, duration: Double, finished: Boolean) =
        withContext(Dispatchers.IO) {
            pushProgressBlocking(itemId, episodeId, if (finished) duration else 0.0, duration, finished)
            Prefs.saveLocalPosition(progressKey(itemId, episodeId), if (finished) duration else 0.0)
        }

    // ---------- Listening history for stats

    /**
     * Every listening session Audiobookshelf has recorded, from any app. Saved on the phone
     * so stats still open with no signal.
     */
    suspend fun listeningSessions(context: Context): List<Play> = withContext(Dispatchers.IO) {
        val cache = java.io.File(context.filesDir, "abs-sessions.json")
        try {
            val all = JSONArray()
            var page = 0
            while (true) {
                val o = getJson("/api/me/listening-sessions?itemsPerPage=1000&page=$page")
                val list = o.optJSONArray("sessions") ?: break
                for (i in 0 until list.length()) all.put(list.get(i))
                page++
                if (page >= o.optInt("numPages", 1) || list.length() == 0 || page > 50) break
            }
            cache.writeText(all.toString())
            parseSessions(all)
        } catch (e: Exception) {
            if (cache.exists()) parseSessions(JSONArray(cache.readText())) else throw e
        }
    }

    private fun names(a: JSONArray?): List<String> =
        a?.let { arr -> (0 until arr.length()).mapNotNull { i -> (arr.optJSONObject(i)?.str("name") ?: arr.optString(i)).takeIf { it.isNotBlank() } } }.orEmpty()

    private fun parseSessions(a: JSONArray): List<Play> = a.objects().mapNotNull { o ->
        val type = o.str("mediaType")
        val kind = if (type == "podcast") "podcast" else "book"
        val md = o.optJSONObject("mediaMetadata") ?: JSONObject()
        val secs = o.num("timeListening")
        if (secs <= 0) return@mapNotNull null
        Play(
            id = o.str("id"),
            kind = kind,
            item = o.str("libraryItemId"),
            episode = o.str("episodeId"),
            title = if (kind == "podcast") o.str("displayTitle") else md.str("title").ifEmpty { o.str("displayTitle") },
            creator = if (kind == "podcast") md.str("title").ifEmpty { o.str("displayAuthor") }
                else names(md.optJSONArray("authors")).joinToString(", ").ifEmpty { o.str("displayAuthor") },
            collection = if (kind == "podcast") md.str("title") else names(md.optJSONArray("series")).firstOrNull().orEmpty(),
            genres = names(md.optJSONArray("genres")),
            narrator = names(md.optJSONArray("narrators")).joinToString(", "),
            started = o.optLong("startedAt", 0L).takeIf { it > 0 } ?: o.optLong("updatedAt", 0L),
            updated = o.optLong("updatedAt", 0L),
            seconds = secs,
            startPos = o.num("startTime"),
            endPos = o.num("currentTime"),
            duration = o.num("duration"),
            synced = 1,
        )
    }

    /**
     * Sends listening recorded in Audium to Audiobookshelf as sessions, the same way its own
     * phone app reports offline listening, so the stats on its website include it.
     */
    suspend fun syncSessions(context: Context) = withContext(Dispatchers.IO) {
        val pending = ListenLog.unsynced(System.currentTimeMillis() - 60_000)
        if (pending.isEmpty()) return@withContext
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val dayFmt = java.text.SimpleDateFormat("EEEE", java.util.Locale.US)
        val device = JSONObject()
            .put("clientName", "Audium").put("clientVersion", app.homeplay.BuildConfig.VERSION_NAME)
            .put("manufacturer", android.os.Build.MANUFACTURER).put("model", android.os.Build.MODEL)
            .put("deviceName", android.os.Build.MODEL)
        val sessions = JSONArray()
        for (p in pending) {
            if (rawMeta[p.item] == null) runCatching { detail(context, p.item) }
            val (libraryId, meta) = rawMeta[p.item] ?: ("" to JSONObject())
            val episodeTitle = if (p.kind == "podcast") p.title else null
            sessions.put(
                JSONObject()
                    .put("id", p.id)
                    .put("libraryId", libraryId)
                    .put("libraryItemId", p.item)
                    .put("episodeId", p.episode.ifEmpty { JSONObject.NULL })
                    .put("mediaType", p.kind)
                    .put("mediaMetadata", meta)
                    .put("displayTitle", episodeTitle ?: p.title)
                    .put("displayAuthor", p.creator)
                    .put("duration", p.duration)
                    .put("playMethod", 3)
                    .put("mediaPlayer", "Audium")
                    .put("deviceInfo", device)
                    .put("date", fmt.format(java.util.Date(p.started)))
                    .put("dayOfWeek", dayFmt.format(java.util.Date(p.started)))
                    .put("timeListening", p.seconds)
                    .put("startTime", p.startPos)
                    .put("currentTime", p.endPos)
                    .put("startedAt", p.started)
                    .put("updatedAt", p.updated)
            )
        }
        val ok = runCatching {
            val res = JSONObject(send("POST", "/api/session/local-all", JSONObject().put("sessions", sessions)))
            res.optJSONArray("results")?.objects()?.associate { it.str("id") to it.optBoolean("success", false) }.orEmpty()
        }.getOrNull()
        for (p in pending) ListenLog.markSynced(p.id, ok?.get(p.id) == true)
    }
}
