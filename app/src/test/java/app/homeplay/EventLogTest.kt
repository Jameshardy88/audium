package app.homeplay

import app.homeplay.data.EventLog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventLogTest {
    @Test fun removesAddressesAndSecrets() {
        val raw = "Playback stopped: ERROR_CODE_IO_NETWORK_CONNECTION_FAILED http://arrakis:4533/rest/stream?u=james&t=abc123&s=salt&id=9 Bearer eyJhbGc token=xyz"
        val out = EventLog.scrub(raw)
        listOf("arrakis", "james", "abc123", "salt", "eyJhbGc", "xyz").forEach { assertFalse("leaked $it: $out", out.contains(it)) }
        assertTrue(out.contains("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"))
    }
}
