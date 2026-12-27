package ge.usltd.autoconnect.adaptor

import java.net.URI

/** Pure matcher. A caller must supply the user's enabled extensions. */
object AdaptorRegistry {
    fun find(ssid: String?, open: Boolean, candidates: List<PortalAdaptor>): PortalAdaptor? {
        if (ssid == null || !open) return null
        val normalized = ssid.removeSurrounding("\"")
        return candidates.singleOrNull { it.matchesNetwork(normalized, open) }
    }

    fun parse(value: String?): URI? = try {
        value?.let { URI.create(it) }
    } catch (_: IllegalArgumentException) {
        null
    }

}
