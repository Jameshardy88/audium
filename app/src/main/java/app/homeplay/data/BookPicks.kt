package app.homeplay.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate

/** A book in Audible's public catalogue. */
data class ShopBook(
    val asin: String,
    val title: String,
    val subtitle: String,
    val authors: List<String>,
    val series: String,
    val number: String,
    val cover: String,
    val link: String,
    val release: String,
    val minutes: Int,
    val rating: Double,
    val ratings: Int,
    /** Broad genres (Science Fiction & Fantasy) and the narrower ones inside them (Epic). */
    val genres: Set<String>,
    val subgenres: Set<String>,
) {
    val author get() = authors.firstOrNull().orEmpty()
    val notOutYet get() = runCatching { LocalDate.parse(release).isAfter(LocalDate.now()) }.getOrDefault(false)
    /** One entry per series, so a ten-book series is suggested once. */
    val key get() = if (series.isNotEmpty()) "s:" + Shop.seriesKey(series) else "b:" + Shop.titleKey(title) + Shop.plain(author)
}

/** Looks books up in Audible's public catalogue. No account: only titles, authors and Audible's book numbers are sent. */
internal object Shop {
    private const val GROUPS = "product_desc,product_attrs,contributors,series,media,category_ladders,rating"
    /** Recordings that aren't simply the book: dramatised versions, box sets and the like. */
    private val odd = Regex("""(?i)dramati[sz]ed adaptation|dramati[sz]ation|full[- ]cast|\(\d+ of \d+\)|box ?set|boxed set|omnibus|\bcollection\b|complete series|\bbooks? \d+ ?(-|–|to|&|and) ?\d+|sleep (tales|stories)|summary of""")

    fun plain(s: String) = MissingBooks.plain(s)
    fun titleKey(s: String) = MissingBooks.title(s)
    fun seriesKey(s: String) = plain(s.trim().replace(Regex("(?i) (trilogy|saga|cycle|sequence|series)$"), ""))

    fun parse(p: JSONObject, shop: String): ShopBook? {
        val title = p.str("title")
        val lang = p.str("language").lowercase()
        if (title.isEmpty() || (lang.isNotEmpty() && lang != "english") || p.str("format_type") == "abridged") return null
        if (odd.containsMatchIn(title + " " + p.str("subtitle"))) return null
        val all = p.optJSONArray("series")?.objects().orEmpty()
        if (all.any { "(abridged)" in it.str("title").lowercase() }) return null
        // If it's in several series, one it has a whole number in, and Discworld rather than Discworld: Witches.
        val numbered = all.filter { it.str("sequence").toIntOrNull() != null }
        val s = numbered.firstOrNull { a -> numbered.any { it.str("title").startsWith(a.str("title") + ":") } } ?: numbered.firstOrNull() ?: all.firstOrNull()
        val ladders = p.optJSONArray("category_ladders")?.objects().orEmpty().map { l -> l.optJSONArray("ladder")?.objects().orEmpty().map { it.str("name") } }
        val stars = p.optJSONObject("rating")?.optJSONObject("overall_distribution")
        return ShopBook(
            asin = p.str("asin"), title = title, subtitle = p.str("subtitle"),
            authors = p.optJSONArray("authors")?.objects()?.map { it.str("name") }.orEmpty(),
            series = s?.str("title").orEmpty(), number = s?.str("sequence").orEmpty(),
            cover = p.optJSONObject("product_images")?.let { i -> i.keys().asSequence().toList().lastOrNull()?.let(i::str) }.orEmpty(),
            link = shop.replace("api.", "www.") + "/pd/" + p.str("asin"),
            release = p.str("release_date").ifEmpty { p.str("issue_date") }.take(10),
            minutes = p.optInt("runtime_length_min"),
            rating = stars?.num("average_rating") ?: 0.0, ratings = stars?.optInt("num_ratings") ?: 0,
            genres = ladders.mapNotNull { it.firstOrNull() }.toSet(),
            subgenres = ladders.flatMap { it.drop(1) }.toSet(),
        )
    }

    private fun products(shop: String, path: String, list: String): List<ShopBook> =
        MissingBooks.get("$shop/1.0/catalog/products$path&image_sizes=500&response_groups=$GROUPS").optJSONArray(list)?.objects().orEmpty().mapNotNull { parse(it, shop) }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")

    fun search(shop: String, title: String, author: String) =
        products(shop, "?title=${q(title.substringBefore(':').substringBefore('(').trim())}&author=${q(author)}&num_results=20", "products")

    fun similar(shop: String, asin: String) =
        products(shop, "/$asin/sims?similarity_type=RawSimilarities&num_results=25", "similar_products")

    /** Everything Audible lists by someone. Foreign editions fill a lot of pages, so this looks through several. */
    fun byAuthor(shop: String, name: String): List<ShopBook> {
        val out = mutableListOf<ShopBook>()
        for (page in 0..7) { // Audible counts pages from 0
            val o = MissingBooks.get("$shop/1.0/catalog/products?author=${q(name)}&num_results=50&page=$page&image_sizes=500&response_groups=$GROUPS")
            val raw = o.optJSONArray("products")?.objects().orEmpty()
            out += raw.mapNotNull { parse(it, shop) }
            if (raw.size < 50 || (page + 1) * 50 >= o.optInt("total_results")) break
        }
        return out.filter { b -> b.authors.any { plain(it) == plain(name) } }
    }

    /** The first book of the series a book belongs to, or null if it can't be found. */
    fun firstInSeries(shop: String, b: ShopBook): String? {
        val parent = MissingBooks.relationships(shop, b.asin).firstOrNull {
            it.str("relationship_to_product") == "parent" && it.str("relationship_type") == "series" && plain(it.str("title")) == plain(b.series)
        } ?: return null
        return MissingBooks.relationships(shop, parent.str("asin")).firstOrNull { it.str("relationship_to_product") == "child" && it.str("sequence") == "1" }?.str("asin")
    }

    fun byAsin(shop: String, asins: List<String>) = if (asins.isEmpty()) emptyList() else products(shop, "?asins=${asins.joinToString(",")}&num_results=50", "products")

    private fun names(author: String) = author.split(",", ";", "&").map { plain(it.trim()) }.filter { it.isNotEmpty() }

    /** What a library already has, for checking shop books against. */
    class Owned(items: List<AbsItem>) {
        private val titles = items.groupBy({ titleKey(it.title) }, { names(it.author) })
        private val series = items.flatMap { b -> b.series.split(", ").map { seriesKey(it.substringBefore(" #")) } }.filter { it.isNotEmpty() }.toSet()
        private val authors = items.flatMap { names(it.author) }.toSet()
        fun has(b: ShopBook) = titles[titleKey(b.title)].orEmpty().any { it.isEmpty() || b.authors.any { a -> plain(a) in it } }
        fun hasSeries(b: ShopBook) = b.series.isNotEmpty() && seriesKey(b.series) in series
        fun knows(b: ShopBook) = b.authors.any { plain(it) in authors }
    }

    fun toJson(b: ShopBook): JSONObject = JSONObject().put("asin", b.asin).put("title", b.title).put("subtitle", b.subtitle).put("authors", JSONArray(b.authors))
        .put("series", b.series).put("number", b.number).put("cover", b.cover).put("link", b.link).put("release", b.release)
        .put("minutes", b.minutes).put("rating", b.rating).put("ratings", b.ratings)

    fun fromJson(o: JSONObject) = ShopBook(
        o.str("asin"), o.str("title"), o.str("subtitle"), o.optJSONArray("authors")?.let { a -> (0 until a.length()).map(a::optString) }.orEmpty(),
        o.str("series"), o.str("number"), o.str("cover"), o.str("link"), o.str("release"),
        o.optInt("minutes"), o.num("rating"), o.optInt("ratings"), emptySet(), emptySet(),
    )

    fun file(folder: String, name: String) = File(File(Prefs.app.filesDir, folder).apply { mkdirs() }, name.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")
}

/**
 * Books you don't have that you might like, worked out from what you're listening to and what you
 * finished lately. Everyone who signs in to Audiobookshelf gets their own.
 */
object BookPicks {
    /** A book or series to try, and the book of yours that led to it. */
    data class Pick(val book: ShopBook, val because: String, val listening: Boolean, val knownAuthor: Boolean)
    data class Result(val checkedAt: Long, val from: List<String>, val picks: List<Pick>)
    /** One of your books, and how much it should count. */
    internal data class Seed(val book: AbsItem, val weight: Double, val listening: Boolean)
    internal class Found(val seed: Seed, val genres: Set<String>, val subgenres: Set<String>, val similar: List<ShopBook>)

    private const val SEEDS = 8
    private const val STALE = 7 * 86_400_000L

    private fun file(libraryId: String) = Shop.file("picks", "${Prefs.absUrl}_${Prefs.absUser}_$libraryId")

    fun saved(libraryId: String): Result? = runCatching {
        val o = JSONObject(file(libraryId).readText())
        val from = o.getJSONArray("from")
        Result(o.getLong("at"), (0 until from.length()).map(from::getString), o.getJSONArray("picks").objects().map {
            Pick(Shop.fromJson(it.getJSONObject("book")), it.str("because"), it.optBoolean("listening"), it.optBoolean("known"))
        })
    }.getOrNull()

    private fun save(libraryId: String, r: Result) {
        val picks = JSONArray()
        r.picks.forEach { picks.put(JSONObject().put("book", Shop.toJson(it.book)).put("because", it.because).put("listening", it.listening).put("known", it.knownAuthor)) }
        file(libraryId).writeText(JSONObject().put("at", r.checkedAt).put("from", JSONArray(r.from)).put("picks", picks).toString())
    }

    /** What to go on: up to four books on the go, then the latest finished. One per series, so a long series doesn't drown out the rest. */
    internal fun seeds(items: List<AbsItem>, progress: Map<String, ServerProgress>): List<Seed> {
        val going = items.filter { b -> progress[b.id]?.let { !it.isFinished && it.progress > 0.01 } == true }.sortedByDescending { progress[it.id]!!.lastUpdate }
        val done = items.filter { progress[it.id]?.isFinished == true }.sortedByDescending { b -> progress[b.id]!!.let { if (it.finishedAt > 0) it.finishedAt else it.lastUpdate } }
        fun line(b: AbsItem) = b.series.substringBefore(" #").ifEmpty { b.id }
        val first = going.distinctBy(::line).take(4)
        val rest = done.distinctBy(::line).filter { d -> first.none { line(it) == line(d) } }.take(SEEDS - first.size)
        return first.mapIndexed { i, b -> Seed(b, 1.0 / (1 + 0.15 * i), true) } + rest.mapIndexed { i, b -> Seed(b, 0.7 / (1 + 0.15 * i), false) }
    }

    /** Ranks what Audible suggests: near the top of several lists, in the same genres, and well liked. */
    internal fun rank(found: List<Found>, owned: Shop.Owned): List<Pick> {
        class Tally(var score: Double = 0.0, var best: Double = 0.0, var seed: Seed? = null, var book: ShopBook? = null)
        val all = HashMap<String, Tally>()
        for (f in found) f.similar.forEachIndexed { i, b ->
            if (owned.has(b) || owned.hasSeries(b) || b.notOutYet) return@forEachIndexed
            val shared = f.subgenres.count { it in b.subgenres }
            val fit = when {
                shared > 0 -> 0.5 + 0.5 * shared / f.subgenres.size
                f.genres.isEmpty() -> 0.5
                f.genres.any { it in b.genres } -> 0.3
                else -> return@forEachIndexed
            }
            // A handful of five-star ratings counts for less than thousands of fours.
            val liked = ((b.rating * b.ratings + 4.2 * 50) / (b.ratings + 50) - 3.2).coerceAtLeast(0.3)
            // Side stories and short extras make a poor place to start.
            val start = if (b.series.isNotEmpty() && (b.number.toDoubleOrNull() ?: 0.0) < 1) 0.5 else 1.0
            val v = f.seed.weight * (1 - i / (f.similar.size + 5.0)) * fit * liked * start
            val t = all.getOrPut(b.key) { Tally() }
            t.score += v
            if (v > t.best) { t.best = v; t.seed = f.seed }
            fun order(x: ShopBook) = x.number.toDoubleOrNull()?.takeIf { it >= 1 } ?: 99.0
            if (t.book == null || order(b) < order(t.book!!)) t.book = b
        }
        val top = all.values.maxOfOrNull { it.score } ?: return emptyList()
        val perAuthor = HashMap<String, Int>()
        return all.values.filter { it.score >= top * 0.1 }.sortedByDescending { it.score }
            .filter { t -> perAuthor.merge(Shop.plain(t.book!!.author), 1, Int::plus)!! <= 2 }
            .take(36).map { Pick(it.book!!, it.seed!!.book.title, it.seed!!.listening, owned.knows(it.book!!)) }
    }

    /** True once what you're listening to has changed, or after a week. */
    internal fun stale(r: Result, seeds: List<Seed>, now: Long = System.currentTimeMillis()) = now - r.checkedAt > STALE || r.from != seeds.map { it.book.id }

    /** Works out the picks, or gives the saved ones if they're still good and [force] is off. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun check(libraryId: String, force: Boolean = false): Result = withContext(Dispatchers.IO) {
        val items = Abs.items(libraryId)
        val seeds = seeds(items, Abs.refreshProgress())
        saved(libraryId)?.takeIf { !force && !stale(it, seeds) }?.let { return@withContext it }
        if (seeds.isEmpty()) return@withContext Result(System.currentTimeMillis(), emptyList(), emptyList())
        val owned = Shop.Owned(items)
        val few = Dispatchers.IO.limitedParallelism(5)
        var trouble: Exception? = null
        val found = coroutineScope {
            seeds.map { s -> async(few) {
                try { lookUp(s) } catch (e: CancellationException) { throw e } catch (e: Exception) { trouble = e; null }
            } }.awaitAll()
        }.filterNotNull()
        // Nothing got through: keep what was there before rather than wiping it.
        if (found.isEmpty()) trouble?.let { throw it }
        val shop = MissingBooks.shops.first()
        val picks = coroutineScope {
            rank(found, owned).map { p -> async(few) {
                // Suggest starting at the beginning of a series.
                if ((p.book.number.toDoubleOrNull() ?: 1.0) <= 1) p
                else runCatching { Shop.firstInSeries(shop, p.book)?.let { Shop.byAsin(shop, listOf(it)).firstOrNull() } }.getOrNull()?.let { p.copy(book = it.copy(series = p.book.series, number = "1")) } ?: p
            } }.awaitAll()
        }.filterNot { owned.has(it.book) }.distinctBy { it.book.key }
        // If some lookups failed, save it as already out of date, so it's tried again next time.
        Result(if (trouble == null) System.currentTimeMillis() else 0L, seeds.map { it.book.id }, picks).also { save(libraryId, it) }
    }

    private fun lookUp(s: Seed): Found? {
        val author = s.book.author.split(",", ";").first().trim()
        for (shop in MissingBooks.shops) {
            val editions = Shop.search(shop, s.book.title, author)
                .filter { Shop.titleKey(it.title) == Shop.titleKey(s.book.title) && (author.isEmpty() || it.authors.any { a -> Shop.plain(a) == Shop.plain(author) }) }
                .sortedByDescending { it.ratings }
            val main = editions.firstOrNull() ?: continue
            // New books and later ones in a series have thin lists, so ask about another edition and book 1 as well.
            val first = if ((main.number.toDoubleOrNull() ?: 1.0) > 1) Shop.firstInSeries(shop, main) else null
            val lists = (editions.take(2).map { it.asin } + listOfNotNull(first)).distinct().map { Shop.similar(shop, it) }
            val merged = lists.flatMap { l -> l.mapIndexed { i, b -> i to b } }.sortedBy { it.first }.map { it.second }.distinctBy { it.asin }
            if (merged.isNotEmpty()) return Found(s, main.genres, main.subgenres, merged)
        }
        return null
    }

    // ---------- Not for me

    private var changes by mutableIntStateOf(0)

    fun hidden(): Set<String> {
        changes // so screens redraw when something is hidden
        return runCatching { JSONArray(Prefs.booksNotForMe).let { a -> (0 until a.length()).map(a::getString).toSet() } }.getOrDefault(emptySet())
    }
    fun hide(p: Pick) { put(hidden() + p.book.key) }
    fun unhideAll() { put(emptySet()) }
    private fun put(keys: Set<String>) { Prefs.booksNotForMe = JSONArray(keys.toList()).toString(); changes++ }
}

/** Books by an author that aren't in your library, including ones not out yet. Only runs when asked. */
object AuthorBooks {
    data class Result(val checkedAt: Long, val books: List<ShopBook>)

    fun saved(authorId: String): Result? = runCatching {
        val o = JSONObject(Shop.file("authors", authorId).readText())
        Result(o.getLong("at"), o.getJSONArray("books").objects().map(Shop::fromJson))
    }.getOrNull()

    suspend fun check(author: AbsAuthor, owned: List<AbsItem>): Result = withContext(Dispatchers.IO) {
        var all = emptyList<ShopBook>()
        for (shop in MissingBooks.shops) { all = Shop.byAuthor(shop, author.name); if (all.isNotEmpty()) break }
        if (all.isEmpty()) throw IOException("Audible doesn't seem to list this author")
        val r = Result(System.currentTimeMillis(), stillMissing(all, owned))
        Shop.file("authors", author.id).writeText(JSONObject().put("at", r.checkedAt).put("books", JSONArray(r.books.map(Shop::toJson))).toString())
        r
    }

    /** One of each book, less the ones you have. */
    fun stillMissing(books: List<ShopBook>, owned: List<AbsItem>): List<ShopBook> {
        val have = Shop.Owned(owned)
        return books.filterNot { have.has(it) || (it.series.isNotEmpty() && MissingBooks.owns(owned, it.series, it.number, it.title)) }
            // A range such as 1-3 is a box set.
            .filterNot { Regex("""\d+ ?[-–] ?\d+""").containsMatchIn(it.number) }
            .sortedByDescending { it.ratings }.distinctBy { Shop.titleKey(it.title) }
    }

    /** Coming soon first, then each series in order, then everything else with the best known first. */
    fun groups(books: List<ShopBook>): List<Pair<String, List<ShopBook>>> {
        val (soon, out) = books.partition { it.notOutYet }
        val (inSeries, alone) = out.partition { it.series.isNotEmpty() }
        return (listOf("Coming Soon" to soon.sortedBy { it.release }) +
            inSeries.groupBy { Shop.seriesKey(it.series) }.values.sortedByDescending { l -> l.maxOf { it.ratings } }
                .map { l -> l.first().series to l.sortedBy { it.number.toDoubleOrNull() ?: 999.0 } } +
            listOf((if (inSeries.isEmpty()) "Books" else "Other Books") to alone.sortedByDescending { it.ratings })).filter { it.second.isNotEmpty() }
    }
}
