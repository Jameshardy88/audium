package app.homeplay.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDate

/**
 * Finds the books in a series that aren't in your library, including ones not out yet, from
 * Audible's public catalogue. Only runs when asked, and sends nothing but Audible's own book numbers.
 */
object MissingBooks {
    data class Book(val asin: String, val title: String, val author: String, val number: String, val release: String, val cover: String, val link: String) {
        val notOutYet get() = runCatching { LocalDate.parse(release).isAfter(LocalDate.now()) }.getOrDefault(false)
    }
    data class Result(val checkedAt: Long, val books: List<Book>)

    /** The UK shop first, then the US one for series the UK doesn't list. */
    internal var shops = listOf("https://api.audible.co.uk", "https://api.audible.com")

    private fun file(seriesId: String) = File(File(Prefs.app.filesDir, "missing").apply { mkdirs() }, seriesId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    /** What the last check found, or null if this series hasn't been checked. */
    fun saved(seriesId: String): Result? = runCatching {
        val o = JSONObject(file(seriesId).readText())
        Result(o.getLong("at"), o.getJSONArray("books").objects().map {
            Book(it.str("asin"), it.str("title"), it.str("author"), it.str("number"), it.str("release"), it.str("cover"), it.str("link"))
        })
    }.getOrNull()

    /** Books found last time, less any you've added to the library since. */
    fun stillMissing(r: Result, seriesName: String, owned: List<AbsItem>) = r.books.filterNot { owns(owned, seriesName, it.number, it.title) }

    suspend fun check(series: AbsSeries, owned: List<AbsItem>): Result = withContext(Dispatchers.IO) {
        for (shop in shops) {
            val inSeries = try { seriesAt(shop, series.name, owned) } catch (e: IOException) { if (shop == shops.last()) throw e else null } ?: continue
            val all = details(shop, inSeries)
            val missing = all.filterNot { owns(owned, series.name, it.number, it.title) }
            val r = Result(System.currentTimeMillis(), missing)
            val books = JSONArray()
            missing.forEach { books.put(JSONObject().put("asin", it.asin).put("title", it.title).put("author", it.author).put("number", it.number).put("release", it.release).put("cover", it.cover).put("link", it.link)) }
            file(series.id).writeText(JSONObject().put("at", r.checkedAt).put("books", books).toString())
            return@withContext r
        }
        throw IOException("Audible doesn't seem to list this series")
    }

    /** Book number in the series, by Audible's id for each book. */
    private suspend fun seriesAt(shop: String, name: String, owned: List<AbsItem>): Map<String, String>? {
        // Any book you own leads to the series it's part of. Try a few, in case one isn't matched to Audible.
        for (b in owned.take(4)) {
            val asin = Abs.asin(b, name) ?: continue
            val parents = relationships(shop, asin).filter { it.str("relationship_to_product") == "parent" && it.str("relationship_type") == "series" }
            val parent = parents.firstOrNull { plain(it.str("title")) == plain(name) }
                ?: parents.firstOrNull { plain(it.str("title")).let { t -> t.isNotEmpty() && (t in plain(name) || plain(name) in t) } }
                ?: parents.singleOrNull() ?: continue
            val children = relationships(shop, parent.str("asin")).filter { it.str("relationship_to_product") == "child" && it.str("asin").isNotEmpty() }
            // No number, or a range like 1-3, means a box set or an extra rather than a book in the series.
            val numbered = children.filter { it.str("sequence").toDoubleOrNull() != null }
            if (numbered.isNotEmpty()) return numbered.associate { it.str("asin") to it.str("sequence") }
        }
        return null
    }

    internal fun relationships(shop: String, asin: String): List<JSONObject> =
        get("$shop/1.0/catalog/products/$asin?response_groups=relationships").optJSONObject("product")?.optJSONArray("relationships")?.objects().orEmpty()

    private fun details(shop: String, numbers: Map<String, String>): List<Book> {
        val products = numbers.keys.chunked(20).flatMap { some ->
            get("$shop/1.0/catalog/products?asins=${some.joinToString(",")}&num_results=50&image_sizes=500&response_groups=product_desc,product_attrs,media,contributors")
                .optJSONArray("products")?.objects().orEmpty()
        }.filter { it.str("title").isNotEmpty() }
        val english = products.filter { it.str("language").lowercase().let { l -> l.isEmpty() || l == "english" } }
        val site = shop.replace("api.", "www.")
        return english.ifEmpty { products }.map { p ->
            Book(
                asin = p.str("asin"), title = p.str("title"),
                author = p.optJSONArray("authors")?.objects()?.joinToString(", ") { it.str("name") }.orEmpty(),
                number = numbers[p.str("asin")].orEmpty(),
                release = p.str("release_date").ifEmpty { p.str("issue_date") }.take(10),
                cover = p.optJSONObject("product_images")?.let { i -> i.keys().asSequence().toList().lastOrNull()?.let(i::str) }.orEmpty(),
                link = "$site/pd/${p.str("asin")}",
            )
        }.sortedBy { it.release }.distinctBy { it.number.toDouble() }.sortedBy { it.number.toDouble() }
    }

    internal fun get(url: String): JSONObject =
        Net.client.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
            if (r.code == 404) return JSONObject()
            if (!r.isSuccessful) throw IOException("Audible error ${r.code}")
            JSONObject(r.body?.string().orEmpty())
        }

    internal fun plain(s: String) = s.lowercase().removePrefix("the ").removeSuffix(" series").replace(Regex("[^\\p{L}\\p{N}]"), "")

    /** A book's title without its subtitle or notes such as (Unabridged). */
    internal fun title(s: String) = plain(s.substringBefore(':').substringBefore('('))

    internal fun owns(owned: List<AbsItem>, series: String, number: String, name: String): Boolean {
        val n = number.toDoubleOrNull()
        return owned.any { b ->
            if (title(b.title) == title(name)) return@any true
            if (n == null) return@any false
            // "The Expanse #4, Another Series #1": look at the number for this series.
            val mine = Regex("(.*?) #([0-9.]+(?:-[0-9.]+)?)(?:, |$)").findAll(b.series).firstOrNull { plain(it.groupValues[1]) == plain(series) }?.groupValues?.get(2) ?: return@any false
            val ends = mine.split("-").mapNotNull { it.toDoubleOrNull() }
            when (ends.size) { 0 -> false; 1 -> ends[0] == n; else -> n in ends[0]..ends[1] }
        }
    }
}
