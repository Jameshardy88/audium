package app.homeplay

import app.homeplay.data.Discover
import app.homeplay.data.Lidarr
import app.homeplay.data.Prefs
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Runs Discover against a pretend Lidarr and Navidrome, start to finish:
 * picking artists, fetching singles, finding them once they arrive, then Keep and Remove.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiscoverTest {
    private val server = MockWebServer()
    private val calls = mutableListOf<String>()
    private var filesArrived = false
    private val added = mutableMapOf<String, Int>() // artist name -> lidarr id

    private fun json(o: Any) = MockResponse().setBody(o.toString()).setHeader("Content-Type", "application/json")
    private fun sub(o: JSONObject) = json(JSONObject().put("subsonic-response", o.put("status", "ok")))

    private fun album(id: Int, artistId: Int, title: String, type: String, votes: Int, tracks: Int, files: Int) = JSONObject()
        .put("id", id).put("artistId", artistId).put("title", title).put("albumType", type).put("releaseDate", "2020-01-01")
        .put("ratings", JSONObject().put("votes", votes)).put("monitored", false)
        .put("statistics", JSONObject().put("totalTrackCount", tracks).put("trackFileCount", files))

    @Before fun setUp() {
        Prefs.init(RuntimeEnvironment.getApplication())
        app.homeplay.data.EventLog.init(RuntimeEnvironment.getApplication())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(r: RecordedRequest): MockResponse {
                val path = r.path!!
                calls += "${r.method} ${path.substringBefore("?").substringAfter("/api/v1").substringAfter("/rest/")}" + (if (path.contains("addImportListExclusion=true")) " exclude" else "")
                // ---- Navidrome
                if (path.startsWith("/rest/")) {
                    val m = path.removePrefix("/rest/").substringBefore("?")
                    return when (m) {
                        "getStarred2" -> sub(JSONObject().put("starred2", JSONObject().put("song", JSONArray().put(
                            JSONObject().put("id", "s1").put("title", "Get Lucky").put("artist", "Daft Punk").put("artistId", "ar1"))))) 
                        "getAlbumList2" -> sub(JSONObject().put("albumList2", JSONObject().put("album", JSONArray().put(
                            JSONObject().put("id", "al1").put("name", "Discovery").put("artist", "Daft Punk").put("artistId", "ar1")))))
                        "getArtistInfo2" -> sub(JSONObject().put("artistInfo2", JSONObject().put("similarArtist", JSONArray()
                            .put(JSONObject().put("name", "Justice"))
                            .put(JSONObject().put("name", "Air").put("id", "ar9")) // already in the library
                            .put(JSONObject().put("name", "Cassius")))))
                        "getArtists" -> sub(JSONObject().put("artists", JSONObject().put("index", JSONArray().put(JSONObject().put("artist", JSONArray()
                            .put(JSONObject().put("id", "ar1").put("name", "Daft Punk")).put(JSONObject().put("id", "ar9").put("name", "Air")))))))
                        "search3" -> {
                            val q = java.net.URLDecoder.decode(path.substringAfter("query=").substringBefore("&"), "UTF-8")
                            val songs = JSONArray()
                            if (filesArrived && q.contains("D.A.N.C.E")) songs.put(JSONObject().put("id", "t1").put("title", "D.A.N.C.E.").put("artist", "Justice"))
                            if (filesArrived && q.contains("Feeling for You")) songs.put(JSONObject().put("id", "t2").put("title", "Feeling for You").put("artist", "Cassius"))
                            sub(JSONObject().put("searchResult3", JSONObject().put("song", songs)))
                        }
                        else -> sub(JSONObject())
                    }
                }
                // ---- Lidarr
                val p = path.substringAfter("/api/v1")
                return when {
                    p.startsWith("/system/status") -> json(JSONObject().put("version", "2.9"))
                    p.startsWith("/metadataprofile") && r.method == "GET" -> json(JSONArray().put(JSONObject().put("id", 1).put("name", "Standard")
                        .put("primaryAlbumTypes", JSONArray().put(JSONObject().put("albumType", JSONObject().put("name", "Single")).put("allowed", false)))))
                    p.startsWith("/metadataprofile") -> json(JSONObject().put("id", 7).put("name", "Audium Discover"))
                    p.startsWith("/qualityprofile") -> json(JSONArray().put(JSONObject().put("id", 2)))
                    p.startsWith("/artist/lookup") -> {
                        val term = java.net.URLDecoder.decode(p.substringAfter("term="), "UTF-8")
                        json(JSONArray().put(JSONObject().put("artistName", term).put("foreignArtistId", "mb-$term").put("id", 0)))
                    }
                    p == "/artist" && r.method == "POST" -> {
                        val name = JSONObject(r.body.readUtf8()).getString("artistName")
                        val id = if (name == "Justice") 100 else 101; added[name] = id
                        json(JSONObject().put("id", id).put("artistName", name).put("foreignArtistId", "mb-$name"))
                    }
                    p.startsWith("/album?artistId=100") -> json(JSONArray()
                        .put(album(1001, 100, "D.A.N.C.E.", "Single", 900, 3, if (filesArrived) 3 else 0))
                        .put(album(1002, 100, "D.A.N.C.E. (Remixes)", "Single", 2000, 6, 0))
                        .put(album(1003, 100, "Cross", "Album", 5000, 12, 0)))
                    p.startsWith("/album?artistId=101") -> json(JSONArray()
                        .put(album(2001, 101, "Feeling for You", "Single", 300, 2, if (filesArrived) 2 else 0)))
                    p.startsWith("/album/1001") -> json(album(1001, 100, "D.A.N.C.E.", "Single", 900, 3, if (filesArrived) 3 else 0))
                    p.startsWith("/album/2001") -> json(album(2001, 101, "Feeling for You", "Single", 300, 2, if (filesArrived) 2 else 0))
                    p.startsWith("/album/1003") -> json(album(1003, 100, "Cross", "Album", 5000, 12, 0))
                    p.startsWith("/track?albumId=1003") -> json(JSONArray().put(JSONObject().put("title", "Genesis")).put(JSONObject().put("title", "D.A.N.C.E.")))
                    p.startsWith("/track?albumId=") -> json(JSONArray())
                    p.startsWith("/trackfile?albumId=1001") -> json(JSONArray().put(JSONObject().put("id", 55)))
                    p.startsWith("/trackfile") && r.method == "GET" -> json(JSONArray())
                    else -> json(JSONObject())
                }
            }
        }
        server.start()
        val base = server.url("/").toString().trimEnd('/')
        Prefs.ndUrl = base; Prefs.ndUser = "u"; Prefs.ndPass = "p"
        Prefs.lidarrUrl = base; Prefs.lidarrKey = "k"
        Prefs.mainRoot = "/music"; Prefs.discoverRoot = "/discover"; Prefs.ndDiscoverFolder = "2"
        Prefs.discoverTarget = 2
        Prefs.discoverState = ""
    }

    @After fun tearDown() = server.shutdown()

    @Test fun fullCycle() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        Discover.run(ctx)
        var d = Discover.current()
        assertEquals(listOf("Cassius", "Justice"), d.trials.map { it.artist }.sorted())
        assertTrue("Air is already in the library", d.trials.none { it.artist == "Air" })
        // Picks the plain single, not the remixes, and asks Lidarr for it.
        assertEquals("D.A.N.C.E.", d.trials.first { it.artist == "Justice" }.title)
        assertTrue(calls.contains("POST /command"))
        assertTrue(d.trials.all { it.state == Discover.State.FETCHING })

        // Files arrive on the NAS: both become ready to play.
        filesArrived = true
        Discover.run(ctx, topUp = false)
        d = Discover.current()
        assertTrue(d.trials.all { it.state == Discover.State.READY })
        assertEquals("t1", d.trials.first { it.artist == "Justice" }.songId)

        // Keep: finds the album the song is on, moves the artist to the main library, deletes the trial single.
        calls.clear()
        val r = Discover.keep(d.trials.first { it.artist == "Justice" })
        assertEquals(Discover.KeepResult.Fetching("Cross"), r)
        assertTrue(calls.contains("DELETE /trackfile/bulk"))
        assertTrue(calls.contains("PUT /artist/editor"))
        assertEquals(Discover.State.KEEPING, Discover.current().trials.first { it.artist == "Justice" }.state)

        // Keep on a song that was never on an album asks what to do.
        assertEquals(Discover.KeepResult.OnlySingle, Discover.keep(Discover.current().trials.first { it.artist == "Cassius" }))

        // Not for me: deletes the artist with an exclusion, and remembers.
        calls.clear()
        Discover.remove(Discover.current().trials.first { it.artist == "Cassius" }, notForMe = true)
        assertTrue(calls.contains("DELETE /artist/101 exclude"))
        d = Discover.current()
        assertTrue("cassius" in d.rejected)
        assertEquals(1, d.penalties["daftpunk"])

        // Still 1 waiting (Justice is on its way to the library), so below the top-up mark: more would be fetched.
        assertEquals(1, d.trials.size)
    }

    @Test fun picksPlainSingleOverRemix() {
        fun a(t: String, type: String, v: Int) = Lidarr.LAlbum(1, t, type, 2, 0, v, "", "", false, 1)
        val pick = Discover.pickRelease(listOf(a("Song (Remix)", "Single", 999), a("Song", "Single", 10), a("Big Album", "Album", 5000)))
        assertEquals("Song", pick?.title)
        assertEquals(null, Discover.pickRelease(listOf(a("Big Album", "Album", 5000))))
    }
}
