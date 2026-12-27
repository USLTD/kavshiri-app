package ge.usltd.autoconnect

import ge.usltd.autoconnect.adaptor.AdaptorRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.io.File
import ge.usltd.autoconnect.adaptor.LoginMode

class AdaptorTest {
    private fun u(s: String): URI = URI.create(s)

    private val profile = File("../extensions/tbilisi-loves-you.json").readText()
    private val installed = listOf(Adapters.parse(profile))

    @Test
    fun noImplicitExtension() {
        assertNull(AdaptorRegistry.find("Tbilisi Loves You", true, emptyList()))
        assertEquals(listOf(LoginMode.NORMAL, LoginMode.FAST, LoginMode.VISIBLE), installed.single().modes)
        assertTrue(Adapters.parse(profile.replace("delta-comm.connect", "guest.example"))
            .isPortal(u("http://guest.example/")))
        for (host in listOf("bad'host", "wrong/path", "test.example:90", "localhost", "x@a.b", "1.2.3.4", "x..net")) {
            assertTrue(runCatching { Adapters.parse(profile.replace("delta-comm.connect", host)) }.isFailure)
        }
    }

    @Test
    fun adaptorMatchingAndCambiumSessionIsolation() {
        val a = AdaptorRegistry.find("\"Tbilisi Loves You\"", true, installed)
        assertNotNull("Quoted SSID", a)
        assertEquals(2, a!!.apiVersion())
        assertNull("Protected network", AdaptorRegistry.find("Tbilisi Loves You", false, installed))
        assertNull("Unknown network", AdaptorRegistry.find("Other", true, installed))
        assertSame("Unquoted SSID", a, AdaptorRegistry.find("Tbilisi Loves You", true, installed))

        val root = "http://delta-comm.connect/"
        val first = a.openSession(u("${root}?ga_ssid=Tbilisi%20Loves%20You&ga_srvr=10.1.2.3&ga_nas_id=CNP-1234"))
        val second = a.openSession(u("${root}?ga_ssid=Tbilisi+Loves+You&ga_srvr=10.1.2.4&ga_nas_id=custom&ap_loc="))

        assertEquals("Cambium", first.protocol())
        assertTrue("POST controller", first.allows(u("http://10.1.2.3:880/cgi-bin/hotspot_login.cgi")))
        assertTrue("GET controller", second.allows(u("http://10.1.2.4:880/cgi-bin/hotspot_login.cgi?fixture=1")))
        assertFalse("Session isolation", first.allows(u("http://10.1.2.4:880/cgi-bin/hotspot_login.cgi")))
        assertFalse("Unexpected path", first.allows(u("http://10.1.2.3:880/other")))
        assertFalse("Unexpected port", first.allows(u("http://10.1.2.3:80/cgi-bin/hotspot_login.cgi")))
        assertFalse("Origin suffix", first.allows(u("http://delta-comm.connect.evil.example/")))
        assertFalse("User info", first.allows(u("http://fake@delta-comm.connect/")))
        assertEquals("portal verification", first.stage(u("${root}connect/check/123")))
        assertFalse("Normal preserves countdown", first.continueScript(false).contains("connect.timer=0"))
    }

    @Test(expected = UnsupportedOperationException::class)
    fun rejectsCiscoStyleWebAuth() {
        val a = AdaptorRegistry.find("Tbilisi Loves You", true, installed)!!
        a.openSession(u("http://delta-comm.connect/?wlan=Tbilisi%20Loves%20You&switch_url=http://2.2.2.2/login.html"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPublicControllerIp() {
        val a = AdaptorRegistry.find("Tbilisi Loves You", true, installed)!!
        a.openSession(u("http://delta-comm.connect/?ga_ssid=Tbilisi%20Loves%20You&ga_srvr=8.8.8.8"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateQueryParameter() {
        val a = AdaptorRegistry.find("Tbilisi Loves You", true, installed)!!
        a.openSession(u("http://delta-comm.connect/?ga_ssid=Tbilisi%20Loves%20You&ga_srvr=10.1.2.3&ga_srvr=10.1.2.4"))
    }

    @Test fun privateProfilesAreScoped() {
        val raw = """{"schema":1,"provider":"delta-comm-cambium","ssid":"Example","modes":["visible"]}"""
        val a = Adapters.parse(raw)
        assertEquals("private.Example", a.id())
        assertTrue(a.modes.single().visibleOnly)
        assertSame(a, AdaptorRegistry.find("Example", true, listOf(a)))
        assertNull(AdaptorRegistry.find("Example", false, listOf(a)))
        assertNull(AdaptorRegistry.find("Example", true, emptyList()))
        assertTrue(a.isPortal(u("http://delta-comm.connect/")))
        assertFalse(a.isPortal(u("http://example.org/")))
        for (bad in listOf(raw.replace("visible", "fast"), raw.replace("Example", "<unknown ssid>"),
            raw.replace("Example", ""), raw.replace("schema", "script"), raw.replace("cambium", "other"))) {
            assertTrue(runCatching { Adapters.parse(bad) }.isFailure)
        }
    }
}
