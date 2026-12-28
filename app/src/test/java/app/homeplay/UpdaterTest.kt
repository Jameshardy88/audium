package app.homeplay

import app.homeplay.data.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdaterTest {
    @Test fun versions() {
        assertTrue(Updater.isNewer("0.6.1", "0.5.10"))
        assertTrue(Updater.isNewer("v0.6.12", "0.6.9"))
        assertFalse(Updater.isNewer("0.6.3", "0.6.3"))
        assertFalse(Updater.isNewer("0.5.9", "0.5.10"))
    }

    @Test fun release() {
        val r = Updater.parseRelease("""{"tag_name":"v0.6.2","body":"New stuff","assets":[{"name":"Audium.apk","browser_download_url":"https://x/Audium.apk","size":123}]}""")!!
        assertEquals("0.6.2", r.version)
        assertEquals("https://x/Audium.apk", r.apkUrl)
        assertEquals(123L, r.size)
    }
}
