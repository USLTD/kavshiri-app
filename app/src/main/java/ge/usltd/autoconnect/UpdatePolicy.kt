package ge.usltd.autoconnect

import java.net.URI
import java.util.Locale

/** Pure Kotlin validation for GitHub release metadata and HTTPS download targets. */
internal object UpdatePolicy {
    const val REPO = "USLTD/wifi-autoconnect"
    const val PACKAGE = "ge.usltd.autoconnect"
    const val MAX_APK = 32L * 1024L * 1024L

    private val VERSION_REGEX = Regex("[0-9]+\\.[0-9]+\\.[0-9]+(?:-dev\\.[0-9]+)?")
    private val SHA256_REGEX = Regex("[a-fA-F0-9]{64}")

    fun version(value: String?): Boolean =
        value != null && value.length <= 80 && VERSION_REGEX.matches(value)

    fun hash(value: String?): Boolean =
        value != null && SHA256_REGEX.matches(value)

    fun supportedSize(bytes: Long): Boolean = bytes in 1L..MAX_APK

    fun eligible(
        installed: Long,
        candidate: Long,
        prerelease: Boolean,
        includePrereleases: Boolean
    ): Boolean = candidate in (installed + 1)..2_100_000_000L && (!prerelease || includePrereleases)

    fun apkName(version: String): String {
        if (!version(version)) throw IllegalArgumentException("Invalid release version")
        return "wifi-autoconnector-$version.apk"
    }

    fun releaseAsset(url: String?, version: String?, file: String?): Boolean {
        if (version == null || !version(version) || (file != "latest.json" && file != apkName(version))) {
            return false
        }
        return "https://github.com/$REPO/releases/download/v$version/$file" == url
    }

    fun trustedHttps(u: URI?): Boolean {
        if (u == null ||
            !"https".equals(u.scheme, ignoreCase = true) ||
            u.host == null ||
            u.rawUserInfo != null ||
            (u.port != -1 && u.port != 443) ||
            u.fragment != null
        ) {
            return false
        }
        val host = u.host.lowercase(Locale.ROOT)
        return host == "api.github.com" ||
            host == "github.com" ||
            host == "release-assets.githubusercontent.com" ||
            host == "objects.githubusercontent.com" ||
            host == "github-releases.githubusercontent.com"
    }
}
