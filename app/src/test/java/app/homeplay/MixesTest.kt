package app.homeplay

import app.homeplay.data.ListenLog
import app.homeplay.data.Mixes
import app.homeplay.data.Prefs
import app.homeplay.data.Song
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
import java.time.LocalDate
import kotlin.random.Random

/** Daily Mixes over several days, against a pretend server that always gives the same answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MixesTest {
    private val server = MockWebServer()
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val day = LocalDate.of(2027, 1, 2)
    @Volatile private var down = false

    /** Song "7-3" is artist 7's song 3. Each artist has 10, on 5 albums. */
    private fun song(artist: Int, n: Int) = JSONObject().put("id", "$artist-$n").put("title", "Song $n").put("artist", "Artist $artist")
        .put("artistId", "ar$artist").put("albumId", "al$artist-${n / 2}").put("coverArt", "al$artist-${n / 2}").put("genre", "Rock")

    private fun songs(key: String, l: List<JSONObject>) = MockResponse().setBody(
        JSONObject().put("subsonic-response", JSONObject().put("status", "ok").put(key, JSONObject().put("song", JSONArray(l)))).toString())

    @Before fun setUp() {
        Prefs.init(ctx)
        ctx.filesDir.listFiles().orEmpty().filter { it.name.startsWith("mixes-") }.forEach { it.delete() }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(r: RecordedRequest): MockResponse {
                if (down) return MockResponse().setResponseCode(503)
                val u = r.requestUrl!!
                val id = u.queryParameter("id").orEmpty()
                return when (u.encodedPath.substringAfterLast('/')) {
                    "getSong" -> MockResponse().setBody(JSONObject().put("subsonic-response", JSONObject().put("status", "ok")
                        .put("song", song(id.substringBefore('-').toInt(), id.substringAfter('-').toInt()))).toString())
                    "getTopSongs" -> u.queryParameter("artist")!!.removePrefix("Artist ").toInt().let { a -> songs("topSongs", (0..9).map { song(a, it) }) }
                    // Always the same songs, by made-up artists near this one.
                    "getSimilarSongs2" -> id.substringBefore('-').toInt().let { a -> songs("similarSongs2", (1..8).flatMap { o -> (0..9).map { song(100 * a + o, it) } }) }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        Prefs.ndUrl = server.url("/").toString().trimEnd('/'); Prefs.ndUser = "sam"; Prefs.ndPass = "x"
    }
    @After fun tearDown() = server.shutdown()

    /** Artist 1 is played most. Everyone has one clear favourite song. */
    private fun listen(artists: Int) = (1..artists).forEach { a ->
        ListenLog.addTime(ListenLog.start("music", "$a-0", "", "Song 0", "Artist $a", "", emptyList(), "", 0.0, 200.0), 2000.0 / a, 0.0)
    }

    @Test fun eachDayIsDifferent() = runBlocking {
        listen(12)
        val days = (0L..6L).map { Mixes.daily(ctx, day.plusDays(it)) }
        days.forEach { assertEquals(4, it.size) }
        days.zipWithNext { a, b ->
            assertTrue((a.map { it.songs[0].artist } intersect b.map { it.songs[0].artist }.toSet()).isEmpty())
            assertTrue((a.flatMap { it.songs } intersect b.flatMap { it.songs }.toSet()).isEmpty())
        }
        val openers = days.flatten().map { it.songs[0].id }
        assertEquals(openers.size, openers.toSet().size)
    }

    @Test fun fewArtistsStillGetNewSongsAndCovers() = runBlocking {
        listen(4)
        val a = Mixes.daily(ctx, day)
        val b = Mixes.daily(ctx, day.plusDays(1))
        assertEquals(4, b.size)
        assertTrue((a.map { it.coverArt } intersect b.map { it.coverArt }.toSet()).isEmpty())
        val again = (a.flatMap { it.songs }.map { it.id } intersect b.flatMap { it.songs }.map { it.id }.toSet()).size
        assertTrue("$again songs again", again < 30)
    }

    @Test fun sameAllDay() = runBlocking {
        listen(8)
        assertEquals(Mixes.daily(ctx, day), Mixes.daily(ctx, day))
    }

    @Test fun keepsTheLastOnesWhenTheServerIsDown() = runBlocking {
        listen(8)
        val a = Mixes.daily(ctx, day)
        down = true
        assertEquals(a, Mixes.daily(ctx, day.plusDays(1)))
        down = false
        assertTrue(a != Mixes.daily(ctx, day.plusDays(1)))
    }

    @Test fun favouritesComeUpMoreOften() {
        val played = (1..30).associate { "A$it" to 3000.0 / it }
        val first = (1..2000).map { Mixes.artistOrder(played, emptySet(), Random(it)).also { l -> assertEquals(20, l.size) }.take(4) }.flatten().groupingBy { it }.eachCount()
        assertTrue(first.getValue("A1") > first.getValue("A10"))
        assertTrue(first.getValue("A10") > 0)
        assertTrue("A21" !in first)
        assertEquals("A1", Mixes.artistOrder(mapOf("A1" to 9.0, "A2" to 1.0), setOf("a2"), Random(1)).first())
    }

    @Test fun oldSongsOnlyFillGaps() {
        val l = listOf("a", "b", "c", "d").map { Song(it, it, "", "", "", "", 0, 0) }
        assertEquals(listOf("b", "d", "a"), Mixes.freshFirst(l, setOf("a", "c"), 3).map { it.id })
    }
}
