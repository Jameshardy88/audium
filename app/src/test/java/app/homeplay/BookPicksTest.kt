package app.homeplay

import app.homeplay.data.Abs
import app.homeplay.data.AbsAuthor
import app.homeplay.data.AbsItem
import app.homeplay.data.AuthorBooks
import app.homeplay.data.BookPicks
import app.homeplay.data.MissingBooks
import app.homeplay.data.Prefs
import app.homeplay.data.ServerProgress
import app.homeplay.data.Shop
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

/** Recommended books and more by an author, against a pretend Audiobookshelf and a pretend Audible. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BookPicksTest {
    private val server = MockWebServer()
    private val calls = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var audibleDown = false
    private var progress = JSONArray().put(going("b1", 10))

    private fun going(id: String, at: Long) = JSONObject().put("libraryItemId", id).put("progress", 0.4).put("lastUpdate", at).put("isFinished", false)
    private fun json(o: Any) = MockResponse().setBody(o.toString()).setHeader("Content-Type", "application/json")
    private fun owned(id: String, title: String, author: String, series: String = "") = JSONObject().put("id", id).put("libraryId", "lib1").put("mediaType", "book")
        .put("media", JSONObject().put("metadata", JSONObject().put("title", title).put("authorName", author).put("seriesName", series)))
    private fun product(
        asin: String, title: String, author: String, series: String = "", number: String = "", genre: String = "Epic", root: String = "Fantasy",
        language: String = "english", date: String = "2010-01-01", ratings: Int = 1000, subtitle: String = "", format: String = "unabridged",
    ) = JSONObject().put("asin", asin).put("title", title).put("subtitle", subtitle).put("language", language).put("release_date", date).put("format_type", format).put("runtime_length_min", 600)
        .put("authors", JSONArray().put(JSONObject().put("name", author))).put("product_images", JSONObject().put("500", "http://x/$asin.jpg"))
        .put("rating", JSONObject().put("overall_distribution", JSONObject().put("average_rating", 4.5).put("num_ratings", ratings)))
        .put("category_ladders", JSONArray().put(JSONObject().put("ladder", JSONArray().put(JSONObject().put("name", root)).put(JSONObject().put("name", genre)))))
        .apply { if (series.isNotEmpty()) put("series", JSONArray().put(JSONObject().put("asin", "S-$series").put("title", series).put("sequence", number))) }
    private fun link(asin: String, way: String, n: String = "", title: String = "") =
        JSONObject().put("asin", asin).put("relationship_to_product", way).put("relationship_type", "series").put("sequence", n).put("title", title)
    private fun list(key: String, vararg p: JSONObject) = json(JSONObject().put(key, JSONArray(p.toList())).put("total_results", p.size))

    private val similar = arrayOf(
        product("K2", "The Wise Man's Fear", "Patrick Rothfuss", "Kingkiller", "2"),
        product("X1", "Sleep Tales", "Someone", genre = "Other", root = "Kids"),
        product("X2", "A War History", "A Historian", genre = "Military", root = "History"),
        product("X3", "Mistborn (1 of 2) [Dramatized Adaptation]", "Brandon Sanderson"),
        product("X4", "Der Name des Windes", "Patrick Rothfuss", language = "german"),
        product("X5", "Before They Are Hanged", "Joe Abercrombie", "The First Law Trilogy", "2"),
        product("X6", "Assassin's Apprentice", "Robin Hobb", "Farseer", "1"),
        product("L1", "Locke Lamora", "Scott Lynch", "Gentleman Bastard", "1"),
        product("H1", "Ship of Magic", "Robin Hobb", "Liveship Traders", "1"),
        product("N1", "Battle Mage", "Peter Flannery"),
        product("X7", "Not Out Yet", "New Person", date = LocalDate.now().plusDays(40).toString()),
    )

    @Before fun setUp() {
        Prefs.init(RuntimeEnvironment.getApplication())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(r: RecordedRequest): MockResponse {
                val path = r.path!!; val bare = path.substringBefore('?')
                calls += path
                if (audibleDown && bare.startsWith("/1.0/")) return MockResponse().setResponseCode(503)
                return when {
                    bare == "/api/me" -> json(JSONObject().put("mediaProgress", progress))
                    bare == "/api/libraries/lib1/items" -> json(JSONObject().put("results", JSONArray()
                        .put(owned("b1", "The Blade Itself", "Joe Abercrombie", "The First Law #1")).put(owned("b2", "Assassin's Apprentice", "Robin Hobb", "Farseer #1"))))
                    bare == "/1.0/catalog/products/B1/sims" -> list("similar_products", *similar)
                    bare == "/1.0/catalog/products/K2" -> json(JSONObject().put("product", JSONObject().put("relationships", JSONArray().put(link("SK", "parent", "2", "Kingkiller")))))
                    bare == "/1.0/catalog/products/SK" -> json(JSONObject().put("product", JSONObject().put("relationships", JSONArray().put(link("K1", "child", "1")).put(link("K2", "child", "2")))))
                    path.contains("asins=K1") -> list("products", product("K1", "The Name of the Wind", "Patrick Rothfuss", "Kingkiller", "1"))
                    path.contains("title=The+Blade+Itself") -> list("products", product("B1", "The Blade Itself", "Joe Abercrombie", "The First Law Trilogy", "1"))
                    path.contains("author=Robin+Hobb") && !path.contains("page=0&") -> list("products")
                    path.contains("author=Robin+Hobb") -> list("products",
                        product("A1", "Assassin's Apprentice", "Robin Hobb", "The Farseer Trilogy", "1"),
                        product("A2", "Royal Assassin", "Robin Hobb", "The Farseer Trilogy", "2"),
                        product("A3", "Assassin's Quest", "Robin Hobb", "The Farseer Trilogy", "3"),
                        product("A4", "Der Weitseher", "Robin Hobb", language = "german"),
                        product("A5", "Royal Assassin", "Robin Hobb", "The Farseer Trilogy", "2", ratings = 3),
                        product("A6", "Farseer Box Set", "Robin Hobb", "The Farseer Trilogy", "1-3"),
                        product("A7", "A Lone Book", "Robin Hobb"),
                        product("A8", "Short Cut", "Robin Hobb", format = "abridged"),
                        product("A9", "Coming One", "Robin Hobb", date = LocalDate.now().plusDays(30).toString()),
                        product("A0", "By Someone Else", "Robin Hobbs"))
                    else -> json(JSONObject())
                }
            }
        }
        server.start()
        val at = server.url("/").toString().trimEnd('/')
        Prefs.absUrl = at; Prefs.absUser = "james"; Prefs.absToken = "t"
        MissingBooks.shops = listOf(at)
        BookPicks.unhideAll()
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun picksBooksYouDontHave() = runBlocking {
        val r = BookPicks.check("lib1")
        assertEquals("sent to the start of the series; nothing owned, foreign, dramatised, off-genre or unreleased",
            setOf("K1", "L1", "H1", "N1"), r.picks.map { it.book.asin }.toSet())
        assertEquals("The Blade Itself", r.picks[0].because)
        assertTrue(r.picks[0].listening)
        assertEquals(listOf("H1"), r.picks.filter { it.knownAuthor }.map { it.book.asin })
        assertEquals(r.picks.map { it.book.copy(genres = emptySet(), subgenres = emptySet()) to it.because }, BookPicks.saved("lib1")!!.picks.map { it.book to it.because })
    }

    @Test fun onlyAsksAudibleAgainWhenListeningChanges() = runBlocking {
        BookPicks.check("lib1")
        calls.clear()
        BookPicks.check("lib1")
        assertFalse(calls.any { it.startsWith("/1.0/") })
        progress.put(going("b2", 20))
        BookPicks.check("lib1")
        assertTrue(calls.any { it.startsWith("/1.0/") })
    }

    @Test fun keepsOldPicksWhenAudibleIsDown() = runBlocking {
        val before = BookPicks.check("lib1")
        audibleDown = true
        try { BookPicks.check("lib1", force = true); fail("should say it didn't work") } catch (_: IOException) { }
        assertEquals(before.picks.size, BookPicks.saved("lib1")!!.picks.size)
    }

    @Test fun eachPersonHasTheirOwn() = runBlocking {
        val p = BookPicks.check("lib1").picks[0]
        BookPicks.hide(p)
        assertTrue(p.book.key in BookPicks.hidden())
        Prefs.absUser = "edina"
        assertTrue(BookPicks.hidden().isEmpty())
        assertEquals(null, BookPicks.saved("lib1"))
        Prefs.absUser = "james"
        assertTrue(p.book.key in BookPicks.hidden())
        BookPicks.unhideAll()
        assertTrue(BookPicks.hidden().isEmpty())
    }

    @Test fun nothingListenedToMeansNothingAsked() = runBlocking {
        progress = JSONArray()
        assertTrue(BookPicks.check("lib1").from.isEmpty())
        assertFalse(calls.any { it.startsWith("/1.0/") })
    }

    @Test fun goesOnWhatYoureListeningToFirst() {
        fun b(id: String, s: String = "") = AbsItem(id, id, "x", 1.0, false, s, "lib1")
        val items = listOf(b("a", "S #1"), b("b", "S #2"), b("c"), b("d"), b("e"))
        val p = mapOf("a" to ServerProgress(1.0, 1.0, 5, true, 5), "b" to ServerProgress(1.0, 0.5, 9, false), "c" to ServerProgress(1.0, 1.0, 1, true, 100), "d" to ServerProgress(1.0, 1.0, 50, true, 0))
        assertEquals("book 1 of the same series isn't counted twice, unstarted books don't count", listOf("b", "c", "d"), BookPicks.seeds(items, p).map { it.book.id })
    }

    @Test fun moreByAnAuthor() = runBlocking {
        val mine = Abs.items("lib1").filter { it.author == "Robin Hobb" }
        val r = AuthorBooks.check(AbsAuthor("au1", "Robin Hobb", 1), mine)
        assertEquals(listOf("Coming Soon" to listOf("A9"), "The Farseer Trilogy" to listOf("A2", "A3"), "Other Books" to listOf("A7")),
            AuthorBooks.groups(r.books).map { (n, l) -> n to l.map { it.asin } })
        assertEquals(r.books.map { it.asin }, AuthorBooks.saved("au1")!!.books.map { it.asin })
        // One added since drops off without asking again.
        val more = mine + AbsItem("n", "Royal Assassin", "Robin Hobb", 1.0, false, "Farseer #2", "lib1")
        assertFalse(AuthorBooks.stillMissing(r.books, more).any { it.asin == "A2" })
        try { AuthorBooks.check(AbsAuthor("au2", "Nobody", 1), emptyList()); fail() } catch (e: IOException) { assertTrue(e.message!!.startsWith("Audible")) }
    }

    @Test fun seriesNamesMatchLoosely() {
        fun inSeries(vararg names: Pair<String, String>) = Shop.parse(product("D", "Mort", "Terry Pratchett").put("series", JSONArray(names.map { (t, n) -> JSONObject().put("title", t).put("sequence", n) })), "https://api.x")
        assertEquals("Discworld", inSeries("Discworld: Death" to "1", "Discworld" to "4")!!.series)
        assertEquals("the whole series wins over its parts", "4", inSeries("Discworld: Death" to "1", "Discworld" to "4")!!.number)
        assertEquals(null, inSeries("Discworld (abridged)" to "4"))
        assertEquals(Shop.seriesKey("The First Law"), Shop.seriesKey("First Law Trilogy"))
        assertEquals(Shop.seriesKey("The Expanse"), Shop.seriesKey("Expanse"))
    }
}
