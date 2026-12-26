package ge.usltd.autoconnect.adaptor

import ge.usltd.autoconnect.adaptor.tbilisi.TbilisiLovesYouAdaptor
import java.net.URI

/** Explicit registration; no external APKs or downloaded executable code. */
object AdaptorRegistry {
    private val adaptors: List<PortalAdaptor> = listOf(TbilisiLovesYouAdaptor())

    fun all(): List<PortalAdaptor> = adaptors

    fun find(ssid: String?, open: Boolean, candidates: List<PortalAdaptor> = adaptors): PortalAdaptor? {
        if (ssid == null || !open) return null
        val normalized = if (ssid.length >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
            ssid.substring(1, ssid.length - 1)
        } else {
            ssid
        }
        return candidates.firstOrNull { it.matchesNetwork(normalized, open) }
    }

    fun parse(value: String?): URI? = try {
        value?.let { URI.create(it) }
    } catch (_: IllegalArgumentException) {
        null
    }

    fun displayNames(): String = adaptors.joinToString(" · ") { it.displayName() }
}
