package ge.usltd.autoconnect.adaptor

import java.net.URI

/** API v1: trusted, bundled adaptors. The core owns Android networking and lifecycle. */
interface PortalAdaptor {
    fun id(): String
    fun displayName(): String
    fun apiVersion(): Int = API_VERSION
    fun matchesNetwork(ssid: String?, open: Boolean): Boolean
    fun isPortal(uri: URI?): Boolean

    /** Create fresh, attempt-local state; throw UnsupportedOperationException for an unsupported protocol. */
    fun openSession(redirect: URI?): PortalSession

    companion object {
        const val API_VERSION = 1
    }
}
