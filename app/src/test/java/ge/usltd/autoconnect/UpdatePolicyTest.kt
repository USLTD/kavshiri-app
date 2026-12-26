package ge.usltd.autoconnect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class UpdatePolicyTest {
    @Test fun oversizedHistoryDoesNotHideSupportedBuilds() {
        val sizes = listOf(44_805_656L, 0L, -1L, UpdatePolicy.MAX_APK + 1L, UpdatePolicy.MAX_APK, 74155L)
        org.junit.Assert.assertEquals(listOf(UpdatePolicy.MAX_APK, 74155L), sizes.filter(UpdatePolicy::supportedSize))
    }

    @Test
    fun validatesVersionsEligibilityAssetsHostsAndHashes() {
        assertTrue("Prerelease", UpdatePolicy.version("1.8.0-dev.6"))
        assertTrue("Stable", UpdatePolicy.version("1.8.0"))
        assertFalse("Invalid version", UpdatePolicy.version("../bad"))

        assertTrue("Newer prerelease", UpdatePolicy.eligible(1006, 1007, prerelease = true, includePrereleases = true))
        assertFalse("Stable channel", UpdatePolicy.eligible(1006, 1007, prerelease = true, includePrereleases = false))
        assertFalse("Same code", UpdatePolicy.eligible(1006, 1006, prerelease = false, includePrereleases = true))
        assertFalse("Downgrade", UpdatePolicy.eligible(1006, 1005, prerelease = false, includePrereleases = true))
        assertTrue("Newer stable", UpdatePolicy.eligible(1006, 1008, prerelease = false, includePrereleases = false))

        val url = "https://github.com/USLTD/wifi-autoconnect/releases/download/v1.8.0-dev.6/wifi-autoconnector-1.8.0-dev.6.apk"
        assertTrue("Expected asset", UpdatePolicy.releaseAsset(url, "1.8.0-dev.6", "wifi-autoconnector-1.8.0-dev.6.apk"))
        assertFalse("Other repository", UpdatePolicy.releaseAsset(url.replace("USLTD", "other"), "1.8.0-dev.6", "wifi-autoconnector-1.8.0-dev.6.apk"))
        assertFalse("Wrong release", UpdatePolicy.releaseAsset(url, "1.8.0", "wifi-autoconnector-1.8.0.apk"))

        assertTrue("CDN", UpdatePolicy.trustedHttps(URI.create("https://release-assets.githubusercontent.com/example?token=x")))
        assertFalse("HTTP", UpdatePolicy.trustedHttps(URI.create("http://github.com/example")))
        assertFalse("Lookalike", UpdatePolicy.trustedHttps(URI.create("https://github.com.evil.example/")))
        assertFalse("Userinfo", UpdatePolicy.trustedHttps(URI.create("https://user@github.com/")))
        assertFalse("Unexpected port", UpdatePolicy.trustedHttps(URI.create("https://github.com:444/")))

        assertTrue("SHA-256", UpdatePolicy.hash("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"))
        assertFalse("Short hash", UpdatePolicy.hash("0123"))
    }
}
