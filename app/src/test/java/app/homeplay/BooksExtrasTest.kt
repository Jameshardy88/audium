package app.homeplay

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.os.bundleOf
import app.homeplay.data.Abs
import app.homeplay.data.AbsItem
import app.homeplay.data.AbsSeries
import app.homeplay.data.MissingBooks
import app.homeplay.data.PlaceHistory
import app.homeplay.data.Prefs
import app.homeplay.playback.CarLibrary
import app.homeplay.playback.Items
import app.homeplay.playback.JumpLog
import app.homeplay.playback.PlaybackService
import app.homeplay.playback.PlayerWidget
import app.homeplay.playback.WidgetButtons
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate

/** Collections, missing books, browsing in the car, the widget, and the player's memory of jumps, against a pretend server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BooksExtrasTest {
    private val server = MockWebServer()
    private val calls = mutableListOf<String>()
    private var bookCount = 3
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun book(id: String, title: String, series: String = "", asin: String = "") = JSONObject().put("id", id).put("libraryId", "lib1").put("mediaType", "book")
        .put("media", JSONObject().put("duration", 3600).put("metadata", JSONObject().put("title", title).put("authorName", "James S. A. Corey").put("seriesName", series).put("asin", asin)))
    private fun json(o: Any) = MockResponse().setBody(o.toString()).setHeader("Content-Type", "application/json")
    private fun child(asin: String, n: String) = JSONObject().put("asin", asin).put("relationship_to_product", "child").put("relationship_type", "series").put("sequence", n)
    private fun product(asin: String, title: String, date: String) = JSONObject().put("asin", asin).put("title", title).put("language", "english").put("release_date", date)
        .put("authors", JSONArray().put(JSONObject().put("name", "James S. A. Corey"))).put("product_images", JSONObject().put("500", "http://x/$asin.jpg"))

    @Before fun setUp() {
        Prefs.init(ctx)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(r: RecordedRequest): MockResponse {
                val path = r.path!!
                val bare = path.substringBefore('?')
                calls += "${r.method} $bare " + r.body.readUtf8()
                return when {
                    bare == "/api/libraries" -> json(JSONObject().put("libraries", JSONArray().put(JSONObject().put("id", "lib1").put("name", "Books").put("mediaType", "book"))))
                    bare == "/api/libraries/lib1/collections" -> json(JSONObject().put("results", JSONArray().put(JSONObject().put("id", "c1").put("name", "Space").put("books", JSONArray().put(book("b1", "Leviathan Wakes"))))))
                    bare == "/api/libraries/lib1/playlists" -> json(JSONObject().put("results", JSONArray().put(JSONObject().put("id", "p1").put("name", "Holiday").put("items", JSONArray()
                        .put(JSONObject().put("libraryItemId", "b2").put("libraryItem", book("b2", "Caliban's War")))
                        .put(JSONObject().put("libraryItemId", "s1").put("episodeId", "e1").put("libraryItem", book("s1", "A podcast"))))))) 
                    bare == "/api/libraries/lib1/items" -> json(JSONObject().put("results", JSONArray().apply { repeat(bookCount) { put(book("n$it", "${listOf("Dune", "The Book", "Emma")[it % 3]} $it")) } }))
                    bare == "/api/items/e1" -> json(book("e1", "Leviathan Wakes", asin = "A1"))
                    bare == "/1.0/catalog/products/A1" -> json(JSONObject().put("product", JSONObject().put("relationships", JSONArray()
                        .put(JSONObject().put("asin", "SX").put("title", "Something Else").put("relationship_to_product", "parent").put("relationship_type", "series"))
                        .put(JSONObject().put("asin", "S1").put("title", "Expanse").put("relationship_to_product", "parent").put("relationship_type", "series")))))
                    bare == "/1.0/catalog/products/S1" -> json(JSONObject().put("product", JSONObject().put("relationships", JSONArray()
                        .put(child("A1", "1")).put(child("A2", "2")).put(child("A3", "3")).put(child("A9", "9")).put(child("BOX", "1-3")).put(child("X", "")))))
                    bare == "/1.0/catalog/products" -> json(JSONObject().put("products", JSONArray().put(product("A1", "Leviathan Wakes", "2011-06-15")).put(product("A2", "Caliban's War: The Expanse, Book 2", "2012-06-26"))
                        .put(product("A3", "Abaddon's Gate", "2013-06-04")).put(product("A9", "A New One", LocalDate.now().plusDays(60).toString()))))
                    else -> json(JSONObject())
                }
            }
        }
        server.start()
        Prefs.absUrl = server.url("/").toString().trimEnd('/')
        Prefs.absToken = "t"
        Prefs.bookLibraryId = "lib1"
        MissingBooks.shops = listOf(server.url("/").toString().trimEnd('/'))
        JumpLog.clear()
        PlaceHistory.reload()
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun collectionsAndPlaylists() = runBlocking {
        val all = Abs.collections("lib1")
        assertEquals(listOf("Space", "Holiday"), all.map { it.name })
        assertEquals("episodes stay out", listOf("b2"), all[1].books.map { it.id })
        calls.clear()
        Abs.setInCollection(all[0], "b5", true)
        Abs.setInCollection(all[0], "b5", false)
        Abs.setInCollection(all[1], "b5", true)
        Abs.setInCollection(all[1], "b5", false)
        assertEquals(
            listOf("POST /api/collections/c1/book {\"id\":\"b5\"}", "DELETE /api/collections/c1/book/b5 ", "POST /api/playlists/p1/item {\"libraryItemId\":\"b5\"}", "DELETE /api/playlists/p1/item/b5 "),
            calls.toList(),
        )
    }

    @Test fun findsMissingAndComingBooks() = runBlocking {
        val series = AbsSeries("s1", "The Expanse", emptyList())
        val owned = listOf(AbsItem("e1", "Leviathan Wakes", "James S. A. Corey", 1.0, false, "The Expanse #1", "lib1"))
        val r = MissingBooks.check(series, owned)
        assertEquals(listOf("2", "3", "9"), r.books.map { it.number })
        assertEquals(listOf(false, false, true), r.books.map { it.notOutYet })
        assertEquals("http://x/A2.jpg", r.books[0].cover)
        // Remembered, and a book added since drops off the list without asking again.
        val again = MissingBooks.saved("s1")!!
        val more = owned + AbsItem("e2", "Caliban's War", "", 1.0, false, "Other #7, The Expanse #2", "lib1")
        assertEquals(listOf("3", "9"), MissingBooks.stillMissing(again, "The Expanse", more).map { it.number })
        assertTrue(MissingBooks.owns(listOf(AbsItem("x", "Omnibus", "", 1.0, false, "The Expanse #1-3")), "The Expanse", "2", "Caliban's War"))
    }

    @Test fun browsingBooksInTheCar() = runBlocking {
        val tabs = CarLibrary.children(ctx, CarLibrary.ROOT)
        assertTrue("the car shows four tabs at most", tabs.size <= 4)
        assertTrue(CarLibrary.children(ctx, "books").any { it.mediaMetadata.title == "Series" })
        val lists = CarLibrary.children(ctx, "collections")
        assertEquals("one-list:cc1", lists[0].mediaId)
        assertEquals("car-book:b1", CarLibrary.children(ctx, lists[0].mediaId).single().mediaId)
        assertEquals(3, CarLibrary.children(ctx, "allbooks").size)
        // A long list is split by letter.
        bookCount = 90
        val letters = CarLibrary.children(ctx, "allbooks")
        assertEquals(listOf("allbooks:B", "allbooks:D", "allbooks:E"), letters.map { it.mediaId })
        assertEquals(30, CarLibrary.children(ctx, "allbooks:B").size)
    }

    @Test fun widgetShowsWhatsOn() {
        for ((layout, book) in listOf(R.layout.widget_wide to true, R.layout.widget_big to false, R.layout.widget_small to true)) {
            val s = PlayerWidget.State("Project Hail Mary", "Chapter 6", null, true, 400, book, false)
            val v = PlayerWidget.views(ctx, layout, s, null).apply(ctx, FrameLayout(ctx))
            assertEquals("Project Hail Mary", v.findViewById<TextView>(R.id.w_title).text)
            assertEquals("Pause", v.findViewById<ImageView>(R.id.w_play).contentDescription)
            v.findViewById<View>(R.id.w_back)?.let { assertEquals(if (book) "Back 10 seconds" else "Previous song", it.contentDescription) }
        }
        assertNotNull(PlayerWidget.views(ctx, R.layout.widget_wide, null, null).apply(ctx, FrameLayout(ctx)))
    }

    @Test fun thePlayerNotesJumpsAndTheWidgetSkips() {
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val p = WidgetButtons.live!!.invoke()!!
            // A book in two files of 1,000 seconds.
            p.setMediaItems((0..1).map {
                Items.build("abs:b1:$it", android.net.Uri.parse("http://127.0.0.1:9/$it"), "A Book", "Someone", null, null,
                    bundleOf(Items.KIND to "book", Items.ITEM to "b1", Items.OFFSET to it * 1000.0, Items.TOTAL to 2000.0))
            }, 0, 500_000)
            ShadowLooper.idleMainLooper()
            p.seekTo(1, 200_000)
            ShadowLooper.idleMainLooper()
            assertEquals(500.0, JumpLog.last!!.from, 0.01)
            assertEquals(1200.0, JumpLog.last!!.to, 0.01)
            assertTrue(PlaceHistory.of("b1").single().jump)
            app.homeplay.playback.Playback.undoJump(p, JumpLog.last!!)
            ShadowLooper.idleMainLooper()
            assertEquals(0, p.currentMediaItemIndex); assertEquals(500_000, p.currentPosition)
            assertEquals("undoing isn't itself a jump", null, JumpLog.last)
            WidgetButtons().onReceive(ctx, android.content.Intent(WidgetButtons.FORWARD))
            ShadowLooper.idleMainLooper()
            assertEquals(530_000, p.currentPosition)
            WidgetButtons().onReceive(ctx, android.content.Intent(WidgetButtons.PLAY))
            assertTrue(p.playWhenReady)
            WidgetButtons().onReceive(ctx, android.content.Intent(WidgetButtons.PLAY))
            assertFalse(p.playWhenReady)
        } finally { service.destroy() }
    }
}
