package app.homeplay.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * Talks to Lidarr, which fetches music onto the NAS. Audium uses it for Discover:
 * trial songs go into a separate folder, and kept ones move to the main library as whole albums.
 */
object Lidarr {
    data class RootFolder(val id: Int, val path: String, val freeSpace: Long)
    data class LArtist(val id: Int, val name: String, val mbId: String, val rootFolder: String, val metadataProfileId: Int, val json: JSONObject)
    data class LAlbum(val id: Int, val title: String, val type: String, val trackCount: Int, val files: Int, val votes: Int, val released: String, val cover: String, val monitored: Boolean, val artistId: Int)
    data class LTrack(val title: String, val hasFile: Boolean, val trackFileId: Int)

    private val json = "application/json".toMediaType()
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun send(method: String, path: String, body: Any? = null): String {
        val url = Prefs.lidarrUrl.ifEmpty { throw IOException("Lidarr isn't set up") } + "/api/v1" + path
        val req = Request.Builder().url(url).header("X-Api-Key", Prefs.lidarrKey)
            .method(method, body?.toString()?.toRequestBody(json) ?: if (method == "GET" || method == "DELETE") null else "".toRequestBody(json))
            .build()
        Net.client.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.code == 401) throw IOException("Lidarr didn't accept the API key. Copy it again from Lidarr's Settings, then General.")
            if (!r.isSuccessful) throw IOException("Lidarr error ${r.code}")
            return text
        }
    }
    private fun getArr(path: String) = JSONArray(send("GET", path).ifEmpty { "[]" })
    private fun getObj(path: String) = JSONObject(send("GET", path))

    private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }

    suspend fun test(): String = withContext(Dispatchers.IO) { getObj("/system/status").optString("version") }

    suspend fun rootFolders(): List<RootFolder> = withContext(Dispatchers.IO) {
        getArr("/rootfolder").objs().map { RootFolder(it.optInt("id"), it.optString("path"), it.optLong("freeSpace")) }
    }

    private fun parseArtist(o: JSONObject) = LArtist(
        o.optInt("id"), o.optString("artistName"), o.optString("foreignArtistId"),
        o.optString("rootFolderPath").ifEmpty { o.optString("path").substringBeforeLast('/') },
        o.optInt("metadataProfileId"), o,
    )

    private fun parseAlbum(o: JSONObject): LAlbum {
        val stats = o.optJSONObject("statistics")
        val cover = o.optJSONArray("images")?.objs()?.firstOrNull { it.optString("coverType") == "cover" }
        return LAlbum(
            o.optInt("id"), o.optString("title"), o.optString("albumType"),
            stats?.optInt("totalTrackCount") ?: 0, stats?.optInt("trackFileCount") ?: 0,
            o.optJSONObject("ratings")?.optInt("votes") ?: 0, o.optString("releaseDate"),
            cover?.optString("remoteUrl").orEmpty(), o.optBoolean("monitored"), o.optInt("artistId"),
        )
    }

    /** Looks an artist up by name in Lidarr's catalogue. id is 0 if they aren't in Lidarr yet. */
    fun lookupArtist(name: String): LArtist? =
        getArr("/artist/lookup?term=${enc(name)}").objs().map(::parseArtist)
            .firstOrNull { norm(it.name) == norm(name) }

    fun artist(id: Int): LArtist? = runCatching { parseArtist(getObj("/artist/$id")) }.getOrNull()

    fun albums(artistId: Int): List<LAlbum> = getArr("/album?artistId=$artistId").objs().map(::parseAlbum)

    fun album(id: Int): LAlbum? = runCatching { parseAlbum(getObj("/album/$id")) }.getOrNull()

    fun tracks(albumId: Int): List<LTrack> = getArr("/track?albumId=$albumId").objs()
        .map { LTrack(it.optString("title"), it.optBoolean("hasFile"), it.optInt("trackFileId")) }

    /** Adds an artist without fetching anything, so Audium can choose exactly what to get. */
    fun addArtist(found: LArtist, rootFolder: String, metadataProfileId: Int): LArtist {
        val q = getArr("/qualityprofile").objs().firstOrNull()?.optInt("id") ?: 1
        val body = JSONObject(found.json.toString())
            .put("qualityProfileId", q)
            .put("metadataProfileId", metadataProfileId)
            .put("rootFolderPath", rootFolder)
            .put("monitored", true)
            .put("monitorNewItems", "none")
            .put("addOptions", JSONObject().put("monitor", "none").put("searchForMissingAlbums", false))
        return parseArtist(JSONObject(send("POST", "/artist", body)))
    }

    fun monitorAndSearch(albumIds: List<Int>) {
        send("PUT", "/album/monitor", JSONObject().put("albumIds", JSONArray(albumIds)).put("monitored", true))
        send("POST", "/command", JSONObject().put("name", "AlbumSearch").put("albumIds", JSONArray(albumIds)))
    }

    /** Stops wanting a release and deletes its files from the NAS. */
    fun dropAlbum(albumId: Int) {
        send("PUT", "/album/monitor", JSONObject().put("albumIds", JSONArray(listOf(albumId))).put("monitored", false))
        val files = getArr("/trackfile?albumId=$albumId").objs().map { it.optInt("id") }
        if (files.isNotEmpty()) send("DELETE", "/trackfile/bulk", JSONObject().put("trackFileIds", JSONArray(files)))
    }

    /** Removes the artist and their files. With exclude, Lidarr never adds them again. */
    fun deleteArtist(id: Int, exclude: Boolean) {
        send("DELETE", "/artist/$id?deleteFiles=true&addImportListExclusion=$exclude")
    }

    /** Moves an artist (and their files) to another folder, optionally with another metadata profile. */
    fun moveArtist(id: Int, rootFolder: String, metadataProfileId: Int?) {
        val body = JSONObject().put("artistIds", JSONArray(listOf(id))).put("rootFolderPath", rootFolder).put("moveFiles", true)
        if (metadataProfileId != null) body.put("metadataProfileId", metadataProfileId)
        send("PUT", "/artist/editor", body)
    }

    /**
     * Discover needs a metadata profile that lists singles. Uses one that already does,
     * or makes "Audium Discover" from the first profile with singles switched on.
     */
    fun discoverProfile(): Int {
        val profiles = getArr("/metadataprofile").objs()
        fun allowsSingles(p: JSONObject) = p.optJSONArray("primaryAlbumTypes")?.objs()
            ?.any { it.optJSONObject("albumType")?.optString("name") == "Single" && it.optBoolean("allowed") } == true
        profiles.firstOrNull { it.optString("name") == "Audium Discover" }?.let { return it.optInt("id") }
        val base = profiles.firstOrNull() ?: throw IOException("Lidarr has no metadata profiles")
        val copy = JSONObject(base.toString()).put("name", "Audium Discover")
        copy.remove("id")
        copy.optJSONArray("primaryAlbumTypes")?.objs()?.forEach {
            val n = it.optJSONObject("albumType")?.optString("name")
            if (n == "Single" || n == "Album" || n == "EP") it.put("allowed", true)
        }
        if (allowsSingles(base) && profiles.size == 1) return base.optInt("id")
        return JSONObject(send("POST", "/metadataprofile", copy)).optInt("id")
    }

    fun mainProfile(): Int = getArr("/metadataprofile").objs().firstOrNull { it.optString("name") != "Audium Discover" }?.optInt("id") ?: 1

    fun norm(s: String) = s.lowercase().replace(Regex("""\(.*?\)|\[.*?]|feat\..*|[^a-z0-9]"""), "")
}
