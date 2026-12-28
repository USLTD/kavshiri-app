package ge.usltd.kavshiri

import ge.usltd.kavshiri.adaptor.LoginMode
import ge.usltd.kavshiri.adaptor.PortalAdaptor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ModeCatalogTest {
    private val choices = List(10_000) {
        LoginMode("profile_$it", "Guest access $it", "star", fast = it % 2 == 0)
    }

    @Test fun uncappedCatalogAndStableSelection() = runBlocking {
        val extension = object : PortalAdaptor by Fixture { override val modes = choices }
        val catalog = PrivateApks.validate(extension, Fixture.info)
        assertSame(choices.last(), catalog.find("profile_9999"))
        assertEquals(9999, catalog.position("profile_9999"))
        assertNull(catalog.find("removed"))
        assertEquals(choices.last(), catalog.search("  9999  GuEsT ").single())
        assertEquals(choices.last(), catalog.search("PROFILE_9999").single())
        assertSame(catalog.all, catalog.search("  "))
        assertTrue(catalog.search("not-there").isEmpty())
        assertEquals(choices.first(), ModeCatalog(choices.reversed()).find("profile_0"))
    }

    @Test fun onlyAlternateAcceleratedModesCanRetryDefault() {
        val first = choices.first().copy(visibleOnly = true)
        val catalog = ModeCatalog(listOf(first, choices[1], choices[2]))
        val entry = AdapterEntry(Fixture, true, choices[2], Fixture.info, catalog)
        assertSame(choices[2], entry.effectiveMode(false))
        assertSame(first, entry.effectiveMode(true))
        assertTrue(entry.effectiveMode(true).visibleOnly)
        assertFalse(entry.copy(mode = first).canFallBack)
        assertSame(choices[1], entry.copy(mode = choices[1]).effectiveMode(true))
    }

    @Test fun attemptPreservesCustomModeAndOmitsSingleOptionFromStatus() {
        val single = AdapterEntry(Fixture, true, choices.first(), Fixture.info, ModeCatalog(choices.take(1)))
        val only = SignInAttempt(1, single, retryDefault = false, background = false)
        assertSame(choices.first(), only.mode)
        assertNull(only.label)
        assertEquals("Authenticating…", only.status)
        val many = single.copy(choices = ModeCatalog(choices), mode = choices[8296])
        for (background in listOf(false, true)) {
            val attempt = SignInAttempt(2, many, retryDefault = false, background = background)
            assertSame(choices[8296], attempt.mode)
            assertEquals("Authenticating — Guest access 8296…", attempt.status)
            val retry = SignInAttempt(3, many, retryDefault = true, background = background)
            assertSame(choices.first(), retry.mode)
            assertSame(choices[8296], attempt.mode)
        }
    }

    @Test fun boundariesAndValidation() {
        assertFalse(ModeCatalog(choices.take(1)).searchable)
        assertFalse(ModeCatalog(choices.take(6)).searchable)
        assertTrue(ModeCatalog(choices.take(7)).searchable)
        val one = choices.first()
        for (bad in listOf(emptyList(), listOf(one, one), listOf(one.copy(name = " ")),
            listOf(one.copy(label = "")), listOf(one.copy(label = "a\nb")))) {
            assertThrows(IllegalArgumentException::class.java) { ModeCatalog(bad) }
        }
    }
}
