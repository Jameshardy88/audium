package app.homeplay.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

/**
 * Internet radio. Station lists come from radio-browser.info, a free, community-run
 * directory of about 50,000 stations, including UK digital stations such as Planet Rock.
 */
object Radio {
    // The directory runs on several volunteer servers; try each until one answers.
    private val servers = listOf(
        "all.api.radio-browser.info",
        "de1.api.radio-browser.info",
        "de2.api.radio-browser.info",
        "fi1.api.radio-browser.info",
        "nl1.api.radio-browser.info",
        "at1.api.radio-browser.info",
    )

    private fun get(path: String): JSONArray {
        var last: Exception? = null
        for (host in servers) {
            try {
                val req = Request.Builder().url("https://$host$path").header("User-Agent", "Audium/1.0").build()
                Net.client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) return JSONArray(r.body!!.string())
                    last = IOException("Radio directory error ${r.code}")
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("Radio directory unavailable")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun country() = Locale.getDefault().country.ifEmpty { "GB" }

    suspend fun popular(): List<Station> = withContext(Dispatchers.IO) {
        get("/json/stations/search?countrycode=${country()}&hidebroken=true&order=clickcount&reverse=true&limit=100").objects().map(::parse)
    }

    suspend fun search(query: String): List<Station> = withContext(Dispatchers.IO) {
        get("/json/stations/search?name=${enc(query)}&hidebroken=true&order=clickcount&reverse=true&limit=80").objects().map(::parse)
            .sortedByDescending { it.country.equals(country(), ignoreCase = true) }
    }

    private fun parse(o: JSONObject) = Station(
        id = o.str("stationuuid"),
        name = o.str("name").trim(),
        url = o.str("url_resolved").ifEmpty { o.str("url") },
        logo = o.str("favicon"),
        tags = o.str("tags").split(",").filter { it.isNotBlank() }.take(3).joinToString(", "),
        country = o.str("countrycode"),
        hls = o.optInt("hls", 0) == 1,
    )

    // ---------- Saved stations

    var favourites by mutableStateOf(load())
        private set

    private fun load(): List<Station> = runCatching {
        JSONArray(Prefs.radioFavs).objects().map {
            Station(it.str("id"), it.str("name"), it.str("url"), it.str("logo"), it.str("tags"), it.str("country"), it.optBoolean("hls"))
        }
    }.getOrDefault(emptyList())

    private fun save(list: List<Station>) {
        favourites = list
        Prefs.radioFavs = JSONArray(list.map {
            JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("logo", it.logo)
                .put("tags", it.tags).put("country", it.country).put("hls", it.hls)
        }).toString()
    }

    fun isFavourite(s: Station) = favourites.any { it.id == s.id }

    fun toggleFavourite(s: Station) =
        save(if (isFavourite(s)) favourites.filter { it.id != s.id } else favourites + s)

    fun remove(s: Station) = save(favourites.filter { it.id != s.id })

    /** A station added by pasting its stream link. */
    fun addCustom(name: String, url: String) {
        val clean = url.trim()
        val id = "custom-" + clean.hashCode().toUInt().toString(16)
        save(favourites.filter { it.id != id } + Station(id, name.trim().ifEmpty { "My station" }, clean, "", "", "", clean.contains(".m3u8")))
    }

    fun byId(id: String): Station? = favourites.firstOrNull { it.id == id }
}
