package app.homeplay

import app.homeplay.data.OfflineStore
import app.homeplay.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException
import java.net.ConnectException

@RunWith(RobolectricTestRunner::class)
class OfflineStoreTest {
    @Before fun setUp() { Prefs.init(RuntimeEnvironment.getApplication()); OfflineStore.clear() }

    private fun fetch(get: () -> String) = OfflineStore.fetch("nd", "getAlbum?id=1", OfflineStore::isConnectionProblem, get) { it }

    @Test fun savesAndUsesCopyWithNoSignal() {
        assertEquals("fresh", fetch { "fresh" })
        assertEquals("fresh", fetch { throw ConnectException("Failed to connect") })
        assertEquals("newer", fetch { "newer" })
        assertEquals("newer", fetch { throw java.net.UnknownHostException("arrakis") })
    }

    @Test fun noCopyGivesClearMessage() {
        val e = assertThrows(IOException::class.java) { fetch { throw ConnectException("Failed to connect") } }
        assert(e.message!!.startsWith("No signal"))
    }

    @Test fun serverRefusalsStillShow() {
        fetch { "fresh" }
        val e = assertThrows(IOException::class.java) { fetch { throw IOException("Wrong username or password") } }
        assertEquals("Wrong username or password", e.message)
    }

    @Test fun findsSavedPagesByKind() {
        fetch { "album" }
        OfflineStore.fetch("nd", "getArtists?", OfflineStore::isConnectionProblem, { "artists" }) { it }
        assertEquals(listOf("album"), OfflineStore.all("nd", "getAlbum").toList())
    }
}
