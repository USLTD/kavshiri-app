package ge.usltd.autoconnect.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import ge.usltd.autoconnect.MonitorService
import ge.usltd.autoconnect.State
import java.net.Inet4Address

enum class InternetState { OFF, DISCONNECTED, PENDING, CAPTIVE, VALIDATED, UNKNOWN }

data class WifiSnapshot(
    val internet: InternetState = InternetState.UNKNOWN,
    val name: String? = null,
    val open: Boolean? = null,
    val frequency: Int? = null,
    val signal: Int? = null,
    val speed: Int? = null,
    val address: String? = null
)

/** Passive while the activity is visible. Never binds a network or initiates sign-in. */
internal class WifiObservation(private val context: Context, private val refresh: () -> Unit) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val wifi = context.getSystemService(WifiManager::class.java)
    private val capabilities = linkedMapOf<Network, NetworkCapabilities>()
    private val addresses = mutableMapOf<Network, String?>()
    private var observer: ConnectivityManager.NetworkCallback? = null

    fun start() {
        if (observer != null || cm == null) return
        val flags = if (State.fine(context) && State.location(context))
            ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO else 0
        val callback = object : ConnectivityManager.NetworkCallback(flags) {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (this !== observer) return
                capabilities[network] = caps
                refresh()
            }
            override fun onLinkPropertiesChanged(network: Network, link: LinkProperties) {
                if (this !== observer) return
                addresses[network] = link.linkAddresses.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
                refresh()
            }
            override fun onLost(network: Network) {
                if (this !== observer) return
                addresses.remove(network)
                capabilities.remove(network)
                refresh()
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        runCatching {
            cm.registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
            observer = callback
        }
    }

    fun stop() {
        val previous = observer
        observer = null
        if (previous != null) runCatching { cm?.unregisterNetworkCallback(previous) }
        capabilities.clear()
        addresses.clear()
    }

    fun snapshot(allowIdentity: Boolean): WifiSnapshot {
        if (observer == null) return WifiSnapshot()
        val network = MonitorService.currentNetwork() ?: capabilities.keys.firstOrNull()
        val caps = capabilities[network] ?: return WifiSnapshot(
            if (wifi?.isWifiEnabled == false) InternetState.OFF else InternetState.DISCONNECTED)
        val info = caps.transportInfo as? WifiInfo
        val name = if (allowIdentity) info?.ssid?.removeSurrounding("\"")
            ?.takeUnless { it.isBlank() || it == WifiManager.UNKNOWN_SSID } else null
        val status = when {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> InternetState.VALIDATED
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) -> InternetState.CAPTIVE
            else -> InternetState.PENDING
        }
        return WifiSnapshot(status, name,
            info?.currentSecurityType?.takeIf { it >= 0 }?.let { it == WifiInfo.SECURITY_TYPE_OPEN },
            info?.frequency?.takeIf { it > 0 }, info?.rssi?.takeIf { it in -126..-1 },
            info?.linkSpeed?.takeIf { it > 0 }, addresses[network])
    }
}
