package ge.usltd.kavshiri

import ge.usltd.kavshiri.adaptor.*
import ge.usltd.kavshiri.capture.CaptureLog
import org.junit.Test
import org.junit.Assert.*
import java.net.URI

internal object Fixture : PortalAdaptor {
    val info = ExtensionInfo("ge.usltd.kavshiri.extension.example", "1.0", 1L,
        "Tbilisi Loves You", "delta-comm.connect", "a".repeat(64), "b".repeat(64), 1000L)
    override val modes = listOf(LoginMode("normal", "Normal", "shield"),
        LoginMode("fast", "Fast", "bolt", fast = true), LoginMode("visible", "Visible only", "eye", true))
    override val portalHost = info.host
    override fun displayName() = info.name
    override fun id() = info.pkg
    override fun apiVersion() = PortalAdaptor.API_VERSION
    override fun matchesNetwork(ssid: String?, open: Boolean) = open && ssid == displayName()
    override fun isPortal(uri: URI?) = false
    override fun openSession(redirect: URI?, mode: LoginMode): PortalSession = error("UI fixture")
}

class AdaptorTest {
    @Test fun noImplicitExtension() {
        val name = Fixture.displayName()
        assertNull(AdaptorRegistry.find(name, true, emptyList()))
        assertNull(AdaptorRegistry.find(name, false, listOf(Fixture)))
        assertSame(Fixture, AdaptorRegistry.find(name, true, listOf(Fixture)))
        assertNull(AdaptorRegistry.find(name, true, listOf(Fixture, Fixture)))
        PrivateApks.validate(Fixture, Fixture.info)
        assertThrows(IllegalArgumentException::class.java) { PrivateApks.validate(Fixture, Fixture.info.copy(host = "other.net")) }
    }

    @Test fun noDowngradeOrSignerChange() {
        val old = Fixture.info
        Adapters.checkUpdate(old, old.copy(code = 2))
        for (next in listOf(old, old.copy(code = 0), old.copy(code = 2, signer = "x"),
            old.copy(code = 2, pkg = "other"))) {
            assertThrows(IllegalArgumentException::class.java) { Adapters.checkUpdate(old, next) }
        }
    }

    @Test fun checkCatalogBoundaries() {
        val raw = """{"schema":1,"extensions":[{"package":"ge.usltd.kavshiri.extension.example",
            "name":"Airport","host":"example.org","api":1,"file":"apk/airport-1.apk","versionName":"1.0",
            "versionCode":1,"size":1000,"sha256":"${"1".repeat(64)}","signer":"${"2".repeat(64)}","channel":"release"}]}"""
        assertEquals("Airport", PrivateApks.parseCatalog(raw).single().info.name)
        assertTrue(PrivateApks.parseCatalog(raw.replace("\"api\":1","\"api\":2")).isEmpty())
        for (path in listOf("../bad.apk", "https://evil.test/x.apk", "apk/a.apk?body", "apk/a.json")) {
            assertThrows(IllegalArgumentException::class.java) { PrivateApks.parseCatalog(raw.replace("apk/airport-1.apk", path)) }
        }
    }

    @Test fun captureExportsOnlyOrigins() {
        assertEquals("https://example.org:444", CaptureLog.origin("https://user:pwd@example.org:444/a?q=secret#test"))
        assertEquals("redacted", CaptureLog.origin("data:text/plain,test"))
    }
}
