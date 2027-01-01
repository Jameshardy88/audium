package app.homeplay

import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.ui.Finished
import app.homeplay.ui.notesHtml
import app.homeplay.ui.notesPreview
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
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

/** Making and changing playlists, bios and episode notes, against a pretend server that keeps one playlist. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistEditingTest {
    private val server = MockWebServer()
    private var held = mutableListOf("a", "b", "c")
    private var name = "Driving"
    private val writes = mutableListOf<String>()

    private fun ok(key: String? = null, o: Any? = null) = MockResponse().setBody(
        JSONObject().put("subsonic-response", JSONObject().put("status", "ok").apply { if (key != null) put(key, o) }).toString())

    @Before fun setUp() {
        Prefs.init(RuntimeEnvironment.getApplication())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(r: RecordedRequest): MockResponse {
                // Navidrome reads the address and the body alike.
                val body = r.body.readUtf8()
                val u: HttpUrl = r.requestUrl!!.newBuilder().apply { if (body.isNotEmpty() && r.method == "POST") encodedQuery(r.requestUrl!!.encodedQuery + "&" + body) }.build()
                val m = u.encodedPath.substringAfterLast('/')
                if (m.startsWith("create") || m.startsWith("update") || m.startsWith("delete")) writes += m
                return when {
                    m == "getPlaylist" -> ok("playlist", JSONObject().put("entry", JSONArray(held.map { JSONObject().put("id", it).put("title", it) })))
                    m == "createPlaylist" -> {
                        u.queryParameter("name")?.let { name = it }
                        val ids = u.queryParameterValues("songId").filterNotNull()
                        // As Navidrome does: no songs means leave them be.
                        if (ids.isNotEmpty() || u.queryParameter("playlistId") == null) held = ids.toMutableList()
                        ok("playlist", JSONObject().put("id", "p9").put("name", name).put("songCount", held.size))
                    }
                    m == "updatePlaylist" -> {
                        u.queryParameter("name")?.let { name = it }
                        u.queryParameterValues("songIndexToRemove").map { it!!.toInt() }.sortedDescending().forEach { held.removeAt(it) }
                        held += u.queryParameterValues("songIdToAdd").filterNotNull()
                        ok()
                    }
                    m == "getPlaylists" -> ok("playlists", JSONObject().put("playlist", JSONArray()
                        .put(JSONObject().put("id", "1").put("name", "Mine").put("owner", "Sam"))
                        .put(JSONObject().put("id", "2").put("name", "Theirs").put("owner", "alex"))
                        .put(JSONObject().put("id", "3").put("name", "Smart").put("owner", "sam").put("readonly", true))))
                    m == "getArtistInfo2" -> ok("artistInfo2", JSONObject().put("biography", "A French duo. <a target='_blank' href=\"https://www.last.fm/music/x\" rel=\"nofollow\">Read more on Last.fm</a>"))
                    u.encodedPath == "/api/authors/au1" -> MockResponse().setBody("""{"id":"au1","description":"Writes about space."}""")
                    u.encodedPath == "/api/authors/au2" -> MockResponse().setBody("""{"id":"au2","description":null}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        val at = server.url("/").toString().trimEnd('/')
        Prefs.ndUrl = at; Prefs.ndUser = "sam"; Prefs.ndPass = "x"
        Prefs.absUrl = at; Prefs.absToken = "t"
    }
    @After fun tearDown() = server.shutdown()

    @Test fun addsOnlyWhatIsNew() = runBlocking {
        assertEquals(1, Navidrome.addToPlaylist("p", listOf("b", "d", "d")))
        assertEquals(listOf("a", "b", "c", "d"), held)
        writes.clear()
        assertEquals(0, Navidrome.addToPlaylist("p", listOf("a")))
        assertTrue(writes.isEmpty())
    }

    @Test fun savesOrderNameAndRemovals() = runBlocking {
        Navidrome.savePlaylist("p", "Road Trip & More", listOf("a", "b", "c"), listOf("c", "a"))
        assertEquals(listOf("c", "a"), held)
        assertEquals("Road Trip & More", name)
        writes.clear()
        Navidrome.savePlaylist("p", null, listOf("c", "a"), listOf("c", "a"))
        assertTrue(writes.isEmpty())
        Navidrome.savePlaylist("p", null, listOf("c", "a"), emptyList())
        assertTrue(held.isEmpty())
    }

    @Test fun refusesToOverwriteSomeoneElsesChange() = runBlocking {
        held += "new"
        try { Navidrome.savePlaylist("p", "X", listOf("a", "b", "c"), listOf("a")); fail("should have refused") } catch (e: java.io.IOException) { assertTrue(e.message!!.contains("changed somewhere else")) }
        assertEquals(listOf("a", "b", "c", "new"), held)
        assertTrue(writes.isEmpty())
    }

    @Test fun veryLongPlaylists() = runBlocking {
        val many = (1..900).map { "song-with-a-long-id-$it" }
        assertEquals("p9", Navidrome.newPlaylist("Everything", many).id)
        assertEquals(many, held)
        Navidrome.savePlaylist("p9", null, many, many.reversed())
        assertEquals(many.reversed(), held)
    }

    @Test fun onlyYourOwnCanBeChanged() = runBlocking {
        assertEquals(listOf("Mine"), Navidrome.playlists().filter { it.mine }.map { it.name })
    }

    @Test fun bios() = runBlocking {
        assertEquals("A French duo.", Navidrome.artistBio("x"))
        assertEquals("Writes about space.", Abs.authorBio("au1"))
        assertEquals("", Abs.authorBio("au2"))
    }

    @Test fun notes() {
        assertEquals("Tea & cake with Sam", notesPreview("<p>Tea &amp; cake</p>\n<p>with <b>Sam</b></p>"))
        assertEquals("one<br>two", notesHtml("one\r\ntwo\n"))
        assertEquals("<p>one</p><br><p>two</p>", notesHtml("<p>one</p>\n<p>two</p>"))
    }

    @Test fun finishedIsRememberedUntilSeen() {
        Finished.show("b1")
        assertEquals("b1", Prefs.finishedBook)
        Finished.done()
        assertEquals("", Finished.book)
        assertEquals("", Prefs.finishedBook)
        assertFalse(Finished.book == "b1")
    }
}
