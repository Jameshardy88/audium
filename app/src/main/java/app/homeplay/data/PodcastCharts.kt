package app.homeplay.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/** Apple's free top-podcast charts for the UK, overall and by category. */
object PodcastCharts {
    /** Apple's category numbers. 0 means all podcasts. */
    val GENRES = listOf(
        0 to "Top", 1303 to "Comedy", 1487 to "History", 1488 to "True Crime", 1489 to "News",
        1545 to "Sports", 1324 to "Society & Culture", 1533 to "Science", 1318 to "Technology",
        1321 to "Business", 1512 to "Health & Fitness", 1305 to "Kids & Family", 1309 to "TV & Film",
        1310 to "Music", 1483 to "Fiction", 1304 to "Education", 1301 to "Arts", 1502 to "Leisure",
        1314 to "Religion & Spirituality",
    )

    private fun get(url: String): String =
        Net.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Charts unavailable (${r.code})")
            r.body!!.string()
        }

    suspend fun top(genre: Int, country: String = "gb"): List<PodcastResult> = withContext(Dispatchers.IO) {
        val g = if (genre == 0) "" else "/genre=$genre"
        val feed = JSONObject(get("https://itunes.apple.com/$country/rss/toppodcasts/limit=50$g/json")).optJSONObject("feed")
        val entries = feed?.optJSONArray("entry")?.objects().orEmpty()
        val ranked = entries.mapNotNull { e ->
            val id = e.optJSONObject("id")?.optJSONObject("attributes")?.str("im:id") ?: return@mapNotNull null
            val images = e.optJSONArray("im:image")
            val img = images?.optJSONObject(images.length() - 1)?.str("label").orEmpty()
            Triple(id, e.optJSONObject("im:name")?.str("label").orEmpty() to e.optJSONObject("im:artist")?.str("label").orEmpty(), img)
        }
        if (ranked.isEmpty()) return@withContext emptyList()
        // The chart has no feed links, so look them up (one request for the lot).
        val looked = JSONObject(get("https://itunes.apple.com/lookup?id=${ranked.joinToString(",") { it.first }}&entity=podcast&country=$country"))
            .optJSONArray("results")?.objects().orEmpty().associateBy { it.optLong("collectionId").toString() }
        ranked.mapNotNull { (id, names, img) ->
            val l = looked[id] ?: return@mapNotNull null
            val feedUrl = l.str("feedUrl").ifEmpty { return@mapNotNull null }
            PodcastResult(
                title = names.first.ifEmpty { l.str("collectionName") },
                author = names.second.ifEmpty { l.str("artistName") },
                cover = l.str("artworkUrl600").ifEmpty { img.replace(Regex("""/\d+x\d+bb\."""), "/600x600bb.") },
                feedUrl = feedUrl,
                genres = listOfNotNull(l.str("primaryGenreName").ifEmpty { null }),
                episodeCount = l.optInt("trackCount", 0),
            )
        }
    }
}
