package ge.usltd.kavshiri

import ge.usltd.kavshiri.ui.EventType
import ge.usltd.kavshiri.ui.recentEvents
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityFeedTest {
    @Test fun modeSelectionKeepsExtensionSpelling() {
        val prefix = "2026-12-27 14:01:02.123 +0400 [12111] Status: "
        val events = recentEvents(listOf("Authenticating…", "Authenticating — ePass · ღამე…",
            "Sign-in failed — retrying City guest").joinToString("\n") { prefix + it })
        assertEquals(listOf(EventType.WARNING, EventType.AUTH, EventType.AUTH), events.map { it.type })
        assertEquals("ePass · ღამე", events[1].detail)
        assertEquals("", events[2].detail)
    }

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
        assertEquals("", events.first().detail)
        assertEquals("5.76 s after Continue", events[1].detail)
    }
}
