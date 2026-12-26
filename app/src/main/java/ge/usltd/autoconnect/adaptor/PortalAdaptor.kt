package ge.usltd.autoconnect.adaptor

import java.net.URI

enum class LoginMode(val label: String, val visibleOnly: Boolean = false, val fast: Boolean = false) {
    NORMAL("Normal"), VISIBLE("Visible only", visibleOnly = true), FAST("Fast", fast = true)
}

interface PortalAdaptor {
    val modes: List<LoginMode>
    val privateExtension: Boolean get() = false
    fun id(): String
    fun displayName(): String
    fun apiVersion(): Int = API_VERSION
    fun matchesNetwork(ssid: String?, open: Boolean): Boolean
    fun isPortal(uri: URI?): Boolean

    /** Create fresh, attempt-local state; throw UnsupportedOperationException for an unsupported protocol. */
    fun openSession(redirect: URI?): PortalSession

    companion object {
        const val API_VERSION = 2
    }
}
