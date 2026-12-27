package ge.usltd.autoconnect

import ge.usltd.autoconnect.ui.EventType
import ge.usltd.autoconnect.ui.recentEvents
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityFeedTest {
    @Test fun validationAndPrivateDiagnostics() {
        val prefix = "2026-12-27 14:01:02.123 +0400 [12111] "
        val events = recentEvents(listOf(
            "Status: Connected — waiting for Android validation",
            "Capabilities 4: SSID=Private; BSSID=hidden",
            "[attempt 4 observed=59] HTTPS 204; 5.76 s after Continue",
            "Status: Connected — Android validated"
        ).joinToString("\n") { prefix + it })
        assertEquals(listOf(EventType.ONLINE, EventType.ONLINE, EventType.VERIFY), events.map { it.type })
        assertEquals("14:01:02", events.first().time)
        assertEquals("Internet validated", events.first().title)
        assertEquals("Android validated", events.first().detail)
        assertEquals("5.76 s after Continue", events[1].detail)
    }
}
