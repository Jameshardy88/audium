package app.homeplay

import android.content.Context
import app.homeplay.data.ListenLog
import app.homeplay.data.People
import app.homeplay.data.Person
import app.homeplay.data.PersonStorage
import app.homeplay.data.Prefs
import app.homeplay.playback.CarLibrary
import app.homeplay.ui.Screen
import app.homeplay.ui.offLimits
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Several people on one phone: nothing of one person's shows up for another. */
@RunWith(RobolectricTestRunner::class)
class PeopleTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val raw: Context get() = app.baseContext
    private val good = People.Check("", "", listOf("1"))

    /** What restarting Audium as someone else does. */
    private fun become(id: String) {
        raw.getSharedPreferences("people", 0).edit().putString("current", id).commit()
        People.attach(raw); Prefs.init(app)
    }

    @Before fun setUp() {
        become("")
        Prefs.absUrl = "http://nas:13378"; Prefs.absUser = "owner"; Prefs.absPass = "a"
        Prefs.ndUrl = "http://nas:4533"; Prefs.ndUser = "owner"; Prefs.ndPass = "b"
        Prefs.ndMainFolder = "1"; Prefs.lidarrUrl = "http://nas:8686"; Prefs.lidarrKey = "k"
    }
    @After fun tidy() { become(""); People.all().forEach(People::remove) }

    @Test fun firstPersonKeepsTheOriginalStorage() {
        assertEquals(raw.filesDir, app.filesDir)
        assertEquals(raw.getExternalFilesDir(null), app.getExternalFilesDir(null))
        assertEquals(raw.getDatabasePath("listening.db"), app.getDatabasePath("listening.db"))
        assertEquals("owner", raw.getSharedPreferences("homeplay", 0).getString("absUser", ""))
        assertEquals(listOf(Person("", "Owner")), People.all())
    }

    @Test fun eachPersonHasTheirOwnThings() {
        Prefs.saveLocalPosition("b1", 500.0); Prefs.pins = setOf("album:1")
        File(app.filesDir, "last-queue.json").writeText("owner")
        val alex = People.add("alex", "pw", good)
        assertEquals("Alex", alex.name)

        become(alex.id)
        assertEquals("Alex", People.active().name)
        assertEquals("alex", Prefs.absUser); assertEquals("pw", Prefs.ndPass); assertEquals("http://nas:13378", Prefs.absUrl)
        assertEquals("1", Prefs.ndMainFolder)
        assertFalse("Lidarr's key must never be copied", Prefs.lidarrConfigured)
        assertNull(Prefs.localPosition("b1")); assertTrue(Prefs.pins.isEmpty())
        assertFalse(File(app.filesDir, "last-queue.json").exists())
        Prefs.saveLocalPosition("b1", 9.0)

        become("")
        assertEquals(500.0, Prefs.localPosition("b1")!!.first, 0.0)
        assertEquals("owner", File(app.filesDir, "last-queue.json").readText())
        assertEquals("owner", Prefs.absUser)
    }

    @Test fun screensAndThePlayerAgreeWithTheApp() {
        val p = People.add("sam", "pw", good)
        become(p.id)
        val screen = PersonStorage(raw) // what MainActivity and PlaybackService use
        assertEquals(app.filesDir, screen.filesDir)
        assertEquals(app.getExternalFilesDir(null), screen.getExternalFilesDir(null))
        assertEquals(app.getExternalFilesDir(null), app.getExternalFilesDirs(null).first())
        assertEquals(app.getDatabasePath("listening.db"), screen.getDatabasePath("listening.db"))
        assertEquals("sam", screen.getSharedPreferences("homeplay", 0).getString("absUser", ""))
        assertNotEquals(raw.filesDir, app.filesDir)
        assertEquals(raw.filesDir, People.sharedFiles())
        // Other databases, such as Android's own job list, stay where they are.
        assertEquals(raw.getDatabasePath("other.db"), app.getDatabasePath("other.db"))
    }

    @Test fun onlyServersThatAcceptedTheLoginAreSetUp() {
        val p = People.add("sam", "pw", People.Check("", "Wrong name or password"))
        become(p.id)
        assertTrue(Prefs.absConfigured); assertFalse(Prefs.ndConfigured)
    }

    @Test fun removingSomeoneClearsTheirThingsOnly() {
        val p = People.add("sam", "pw", good)
        become(p.id)
        File(app.filesDir, "x").writeText("t"); val dir = app.filesDir
        People.remove(p) // not while they're the one listening
        assertEquals(2, People.all().size)
        become("")
        People.remove(p)
        assertEquals(1, People.all().size); assertFalse(dir.exists())
        People.remove(People.all().first())
        assertEquals("owner", Prefs.absUser)
    }

    @Test fun aChildNeedsThePinToReachAGrownUp() {
        val sam = People.add("sam", "pw", good); val robin = People.add("robin", "pw", good)
        People.setKid(sam, true)
        assertFalse("no PIN yet, so no kids mode", People.all().any { it.kid })
        People.setPin("4821"); People.setKid(sam, true); People.setKid(robin, true); People.setKid(People.all().first(), true)
        assertEquals(listOf(false, true, true), People.all().map { it.kid })
        assertFalse(People.kidsMode); assertFalse(People.needsPin(People.all()[1]))

        become(sam.id)
        assertTrue(People.kidsMode)
        val (owner, _, other) = People.all()
        assertTrue(People.needsPin(owner)); assertFalse(People.needsPin(other))
        // Nothing in the child's profile can turn it off or change the PIN.
        People.setKid(other, false); People.setPin("0000")
        assertTrue(People.all()[2].kid); assertFalse(People.unlock("0000", 1_000))
        assertTrue(People.unlock("4821", 1_000))
        assertTrue("a forgotten PIN: the owner's password works", People.unlock("a", 1_000))
        assertFalse("but not the child's own", People.unlock("pw", 1_000))

        become("")
        People.setKid(People.all()[1], false)
        become(sam.id); assertFalse(People.kidsMode)
    }

    @Test fun guessingThePinMeansWaiting() {
        People.setPin("4821")
        repeat(5) { assertFalse(People.unlock("111$it", 1_000)) }
        assertEquals(60, People.pinWait(1_000))
        assertFalse("even the right one, until the wait is over", People.unlock("4821", 2_000))
        assertTrue(People.unlock("4821", 61_001)); assertEquals(0, People.pinWait(61_001))
    }

    @Test fun whatAChildCantOpen() {
        fun no(s: Screen) = offLimits(s)
        listOf("servers", "backup", "discover", "cast", "about").forEach { assertTrue(it, no(Screen.SettingsPage(it))) }
        assertTrue(no(Screen.Recommended("l"))); assertTrue(no(Screen.RadioHome)); assertTrue(no(Screen.PodcastsHome))
        assertFalse(no(Screen.BooksHome)); assertFalse(no(Screen.MusicHome)); assertFalse(no(Screen.SettingsPage("people")))
    }

    @Test fun theCarLeavesOutPodcastsAndRadioForAChild() = runBlocking {
        val sam = People.add("sam", "pw", good); People.setPin("4821"); People.setKid(sam, true)
        suspend fun tabs() = CarLibrary.children(app, "root").map { it.mediaMetadata.title.toString() }
        assertTrue("Podcasts & Radio" in tabs())
        become(sam.id)
        assertEquals(listOf("Continue", "Books", "Music"), tabs())
        assertTrue(CarLibrary.children(app, "radio").isEmpty())
        assertNull(CarLibrary.plan(app, "radio:x"))
    }

    @Test fun anUnknownPersonFallsBackToTheFirst() { become("gone"); assertEquals("", People.activeId); assertEquals("owner", Prefs.absUser) }

    /** A tiny stand-in for both servers: accepts only [user]. */
    private fun <T> fakeServer(user: String, use: (String) -> T): T = ServerSocket(0).use { s ->
        thread(isDaemon = true) {
            runCatching {
                while (true) s.accept().use { c ->
                    val r = c.getInputStream().bufferedReader()
                    val first = r.readLine()
                    var len = 0
                    while (true) { val h = r.readLine(); if (h.isNullOrEmpty()) break; if (h.startsWith("Content-Length", true)) len = h.substringAfter(":").trim().toInt() }
                    val body = CharArray(len).also { b -> var n = 0; while (n < len) n += r.read(b, n, len - n) }.concatToString()
                    val (code, out) = if ("/login" in first) {
                        if ("\"$user\"" in body) "200 OK" to "{\"user\":{}}" else "401 Unauthorized" to "no"
                    } else if ("u=$user&" in first) "200 OK" to """{"subsonic-response":{"status":"ok","musicFolders":{"musicFolder":[{"id":1,"name":"Music"}]}}}"""
                    else "200 OK" to """{"subsonic-response":{"status":"failed","error":{"code":40,"message":"x"}}}"""
                    c.getOutputStream().write("HTTP/1.1 $code\r\nContent-Length: ${out.length}\r\nConnection: close\r\n\r\n$out".toByteArray())
                }
            }
        }
        use("http://127.0.0.1:${s.localPort}")
    }

    @Test fun checksTheLoginOnBothServers() = fakeServer("alex") { url ->
        Prefs.absUrl = url; Prefs.ndUrl = url
        val ok = runBlocking { People.check("alex", "pw") }
        assertEquals(People.Check("", "", listOf("1")), ok)
        val bad = runBlocking { People.check("nobody", "pw") }
        assertFalse(bad.ok); assertEquals("Wrong name or password", bad.books); assertEquals("Wrong name or password", bad.music)
        assertEquals("the login in use is untouched", "owner", Prefs.absUser)
    }
}
