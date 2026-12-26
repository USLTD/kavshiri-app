package ge.usltd.autoconnect.adaptor.tbilisi

import ge.usltd.autoconnect.adaptor.PortalAdaptor
import ge.usltd.autoconnect.adaptor.PortalSession
import ge.usltd.autoconnect.adaptor.LoginMode
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Known Tbilisi Loves You portal family; GET and POST are performed by the provider page. */
class TbilisiLovesYouAdaptor(
    private val ssid: String = "Tbilisi Loves You",
    override val modes: List<LoginMode> = listOf(LoginMode.NORMAL, LoginMode.FAST, LoginMode.VISIBLE),
    override val privateExtension: Boolean = false
) : PortalAdaptor {

    override fun id(): String = if (privateExtension) "private.$ssid" else "ge.tbilisi.loves-you"

    override fun displayName(): String = ssid

    override fun matchesNetwork(ssid: String?, open: Boolean): Boolean = open && this.ssid == ssid

    override fun isPortal(uri: URI?): Boolean =
        uri != null &&
            "http".equals(uri.scheme, ignoreCase = true) &&
            HOST.equals(uri.host, ignoreCase = true) &&
            uri.rawUserInfo == null &&
            (uri.port == -1 || uri.port == 80)

    override fun openSession(redirect: URI?): PortalSession {
        if (redirect == null || !isPortal(redirect)) {
            throw IllegalArgumentException("Unexpected portal origin")
        }
        val q = parseQuery(redirect)
        if (ssid == q["wlan"] && q.containsKey("switch_url")) {
            throw UnsupportedOperationException("Cisco-style WebAuth")
        }
        val controller = q["ga_srvr"]
        if (ssid != q["ga_ssid"] || !isPrivateIp(controller)) {
            throw IllegalArgumentException("Incomplete Cambium redirect")
        }
        return CambiumSession(controller!!)
    }

    private inner class CambiumSession(private val controller: String) : PortalSession {
        override fun protocol(): String = "Cambium"

        override fun allows(uri: URI?): Boolean =
            isPortal(uri) || (
                uri != null &&
                    "http".equals(uri.scheme, ignoreCase = true) &&
                    controller == uri.host &&
                    uri.rawUserInfo == null &&
                    uri.port == 880 &&
                    "/cgi-bin/hotspot_login.cgi" == uri.path
                )

        override fun stage(uri: URI?): String? {
            if (uri == null || !allows(uri)) return null
            val path = uri.path ?: return null
            if (path == "/cgi-bin/hotspot_login.cgi" && controller == uri.host) return "AP login"
            if (!isPortal(uri)) return null
            return when {
                path == "/connect/started" -> "session started"
                path.startsWith("/connect/brand-view/") -> "brand-view"
                path.startsWith("/connect/confirm/") -> "confirmation"
                path == "/connect/form" -> "login form"
                path.startsWith("/connect/check/") -> "portal verification"
                else -> null
            }
        }

        override fun readinessScript(): String =
            "(function(){try{if(location.hostname!=='delta-comm.connect'||typeof connect==='undefined'||typeof button==='undefined'||!button||typeof sessionReady==='undefined'||typeof waitThenConnect!=='function'||typeof afterBrandTransition!=='function'||connect.vendor!=='cambium'||connect.preview||!connect.can_submit||typeof connect.timer!=='number')return 'not-ready';return 'ready:'+connect.timer;}catch(e){return 'not-ready';}})()"

        override fun continueScript(fast: Boolean): String {
            // Existing opt-in fast mode is retained; normal mode preserves provider timing.
            val edits = if (fast) "afterBrandTransition=function(fn){fn();};connect.timer=0;" else ""
            return "(function(){try{if(location.hostname!=='delta-comm.connect'||button.disabled||window.__portalTestClicked)return 'not-clicked';${edits}window.__portalTestClicked=true;button.click();return 'clicked';}catch(e){return 'error';}})()"
        }

        override fun statusScript(): String =
            "(function(){if(location.hostname!=='delta-comm.connect')return '';let e=document.getElementById('connected-text'),f=document.getElementById('error');if(e&&getComputedStyle(e).display!=='none'&&e.getClientRects().length)return 'connected';if(f&&getComputedStyle(f).display!=='none'&&f.getClientRects().length&&f.textContent.trim())return 'failed';return '';})()"
    }

    companion object {
        private const val HOST = "delta-comm.connect"
        private val IPV4_REGEX = Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")

        private fun parseQuery(uri: URI): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            val rawQuery = uri.rawQuery ?: return result
            for (item in rawQuery.split("&")) {
                val eq = item.indexOf('=')
                val key = decode(if (eq < 0) item else item.substring(0, eq))
                val value = decode(if (eq < 0) "" else item.substring(eq + 1))
                if (result.containsKey(key)) {
                    throw IllegalArgumentException("Duplicate query parameter")
                }
                result[key] = value
            }
            return result
        }

        private fun decode(value: String): String =
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())

        private fun isPrivateIp(ip: String?): Boolean {
            if (ip == null || !IPV4_REGEX.matches(ip)) return false
            val parts = ip.split(".").map { it.toInt() }
            if (parts.any { it > 255 }) return false
            val x = parts[0]
            val y = parts[1]
            return x == 10 || (x == 192 && y == 168) || (x == 172 && y in 16..31)
        }
    }
}
