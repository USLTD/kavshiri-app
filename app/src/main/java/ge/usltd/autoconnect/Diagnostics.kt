package ge.usltd.autoconnect

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.webkit.WebView
import ge.usltd.autoconnect.adaptor.AdaptorRegistry
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Locale

object Diagnostics {
    const val GOOD = 0xFF187638.toInt()
    const val WARN = 0xFF9A5700.toInt()
    const val BAD = 0xFFB3261E.toInt()
    const val INFO = 0xFF475569.toInt()

    data class Row(
        val key: String,
        val value: String,
        val color: Int
    )

    fun granted(c: Context, permission: String): Boolean =
        c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun exempt(c: Context): Boolean =
        c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true

    fun xiaomi(): Boolean {
        val v = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.ROOT)
        return v.contains("xiaomi") || v.contains("redmi") || v.contains("poco")
    }

    fun hasPackage(c: Context, pkg: String): Boolean = try {
        c.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun webview(): String = try {
        val p = WebView.getCurrentWebViewPackage()
        if (p == null) "Unavailable" else "${p.packageName} ${p.versionName}"
    } catch (e: RuntimeException) {
        "Unknown (${e.javaClass.simpleName})"
    }

    fun transports(c: NetworkCapabilities?): String {
        if (c == null) return "none/unknown"
        val list = mutableListOf<String>()
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) list.add("Wi-Fi")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) list.add("Cellular")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) list.add("VPN")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) list.add("Ethernet")
        return if (list.isEmpty()) "other" else list.joinToString("+")
    }

    fun caps(c: NetworkCapabilities?): String {
        if (c == null) return "unknown"
        return "${transports(c)} internet=${c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)} " +
            "captive=${c.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)} " +
            "validated=${c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)} " +
            "notRestricted=${c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)}"
    }

    fun dnsMode(c: Context): String = try {
        Settings.Global.getString(c.contentResolver, "private_dns_mode") ?: "default/unknown"
    } catch (_: RuntimeException) {
        "unknown"
    }

    fun dns(p: LinkProperties?): String {
        if (p == null) return "unknown"
        val host = p.privateDnsServerName
        val status = if (p.isPrivateDnsActive) "active" else "inactive"
        val hostPart = if (host == null) "" else " ($host)"
        return "$status$hostPart; DNS servers=${p.dnsServers}"
    }

    fun link(p: LinkProperties?): String {
        if (p == null) return "link unavailable"
        val defaultRoute = p.routes.any { it.isDefaultRoute }
        return "interface=${p.interfaceName}; ${dns(p)}; addresses=${p.linkAddresses}; " +
            "routes=${p.routes}; default route=$defaultRoute; proxy=${p.httpProxy}"
    }

    fun device(c: Context): String =
        "Device: ${Build.MANUFACTURER} ${Build.MODEL}; brand=${Build.BRAND}; " +
            "Android=${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}; " +
            "build=${Build.DISPLAY}; security patch=${Build.VERSION.SECURITY_PATCH}; " +
            "WebView=${webview()}; Xiaomi services=" +
            "${hasPackage(c, "com.miui.securitycenter")}/${hasPackage(c, "com.miui.powerkeeper")}"

    @Suppress("DEPRECATION")
    fun rows(c: Context): List<Row> {
        val r = mutableListOf<Row>()
        val pm = c.getSystemService(PowerManager::class.java)
        val cm = c.getSystemService(ConnectivityManager::class.java)
        val nm = c.getSystemService(NotificationManager::class.java)
        val am = c.getSystemService(ActivityManager::class.java)
        val wm = c.applicationContext.getSystemService(WifiManager::class.java)

        val fine = State.fine(c)
        val bg = State.background(c)
        val boot = State.prefs(c).getBoolean("boot", false)

        r.add(Row("Precise location", if (fine) "Granted" else "Missing", if (fine) GOOD else BAD))
        r.add(Row("Location services", if (State.location(c)) "On" else "Off", if (State.location(c)) GOOD else BAD))
        r.add(
            Row(
                "Background location",
                when {
                    bg -> "Granted"
                    boot -> "Required for boot"
                    else -> "Optional (boot off)"
                },
                when {
                    bg -> GOOD
                    boot -> BAD
                    else -> INFO
                }
            )
        )

        val notify = nm?.areNotificationsEnabled() == true
        r.add(Row("Notifications", if (notify) "Allowed" else "Blocked", if (notify) GOOD else WARN))
        val isExempt = exempt(c)
        r.add(Row("Battery exemption", if (isExempt) "Granted" else "Not granted", if (isExempt) GOOD else WARN))

        val restricted = am?.isBackgroundRestricted == true
        r.add(
            Row(
                "Background restriction",
                if (restricted) "Restricted" else "Not restricted by Android",
                if (restricted) BAD else GOOD
            )
        )

        val powerSave = pm?.isPowerSaveMode == true
        r.add(Row("Battery saver", if (powerSave) "On" else "Off", if (powerSave) WARN else GOOD))
        val doze = pm?.isDeviceIdleMode == true
        r.add(Row("Device idle / Doze", if (doze) "Active" else "Inactive", if (doze) WARN else INFO))

        val active: Network? = cm?.activeNetwork
        val bound: Network? = cm?.boundNetworkForProcess
        val ac = active?.let { cm.getNetworkCapabilities(it) }
        r.add(Row("Default network", transports(ac), INFO))
        r.add(
            Row(
                "Process binding",
                if (bound == null) "System default" else transports(cm.getNetworkCapabilities(bound)),
                INFO
            )
        )

        var vpn = ac?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        var cell = false
        var wifi: Network? = null
        cm?.allNetworks?.forEach { n ->
            val nc = cm.getNetworkCapabilities(n) ?: return@forEach
            vpn = vpn || nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            cell = cell || nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                if (wifi == null || n == bound || n == active) {
                    wifi = n
                }
            }
        }

        r.add(Row("VPN", if (vpn) "Detected" else "None visible", if (vpn) WARN else GOOD))
        r.add(Row("Cellular network", if (cell) "Present" else "Not visible", INFO))

        val wifiEnabled = wm?.isWifiEnabled == true
        r.add(Row("Wi-Fi radio", if (wifiEnabled) "On" else "Off", if (wifiEnabled) GOOD else WARN))

        val wc = wifi?.let { cm?.getNetworkCapabilities(it) }
        val lp = wifi?.let { cm?.getLinkProperties(it) }
        var ssid = "Unknown"
        if (wifi != null && fine) {
            try {
                val ti = wc?.transportInfo as? WifiInfo
                val raw = ti?.ssid ?: wm?.connectionInfo?.ssid
                ssid = raw?.replace(Regex("^\"|\"$"), "") ?: "Unknown"
            } catch (_: RuntimeException) {
            }
        }
        val isOpen = (wc?.transportInfo as? WifiInfo)?.currentSecurityType == WifiInfo.SECURITY_TYPE_OPEN
        val wifiColor = when {
            wifi == null -> INFO
            AdaptorRegistry.find(ssid, isOpen) != null -> GOOD
            else -> INFO
        }
        r.add(Row("Wi-Fi identity", if (wifi == null) "Not connected" else ssid, wifiColor))

        val validationValue = when {
            wc == null -> "Unknown"
            wc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "Validated"
            wc.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) -> "Captive portal"
            else -> "Pending"
        }
        val validationColor = if (wc != null && wc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) GOOD else WARN
        r.add(Row("Wi-Fi validation", validationValue, validationColor))

        val mode = dnsMode(c)
        val modeColor = when (mode) {
            "hostname" -> WARN
            "off" -> GOOD
            else -> INFO
        }
        r.add(Row("Private DNS setting", mode, modeColor))

        val dnsColor = when {
            lp == null -> INFO
            lp.isPrivateDnsActive || lp.privateDnsServerName != null -> WARN
            else -> GOOD
        }
        r.add(Row("Wi-Fi Private DNS", if (lp == null) "Unknown" else dns(lp), dnsColor))

        val proxyColor = when {
            lp == null -> INFO
            lp.httpProxy != null -> WARN
            else -> GOOD
        }
        r.add(Row("Wi-Fi proxy", if (lp == null) "Unknown" else (lp.httpProxy?.toString() ?: "None"), proxyColor))

        val restrict = cm?.restrictBackgroundStatus ?: ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED
        val dataSaverValue = when (restrict) {
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "Restricted"
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "Exempt"
            else -> "Not restricted"
        }
        val dataSaverColor = if (restrict == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) WARN else GOOD
        r.add(Row("Data Saver", dataSaverValue, dataSaverColor))

        r.add(Row("WebView", webview(), INFO))
        val airplane = Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        r.add(Row("Airplane mode", if (airplane) "On" else "Off", INFO))

        val postNotifNeeded = Build.VERSION.SDK_INT >= 33
        val postNotifGranted = !postNotifNeeded || granted(c, Manifest.permission.POST_NOTIFICATIONS)
        r.add(
            Row(
                "App notifications permission",
                when {
                    !postNotifNeeded -> "Not required"
                    postNotifGranted -> "Granted"
                    else -> "Missing"
                },
                if (postNotifGranted) GOOD else WARN
            )
        )

        if (xiaomi()) {
            r.add(
                Row(
                    "Xiaomi background autostart",
                    if (hasPackage(c, "com.miui.securitycenter")) {
                        "Check manually — OEM state unavailable"
                    } else {
                        "OEM Security app not detected"
                    },
                    WARN
                )
            )
            r.add(Row("Xiaomi battery", "Check manually", WARN))
        }
        return r
    }

    fun snapshot(c: Context, reason: String) {
        State.log(c, "[DIAG] $reason | ${device(c)}")
        try {
            for (row in rows(c)) {
                State.log(c, "[DIAG] ${row.key}: ${row.value}")
            }
        } catch (e: RuntimeException) {
            State.log(c, "[DIAG] Partial snapshot: ${exception(e)}")
        }
    }

    fun raw(u: Uri?): String = u?.toString() ?: "(none)"

    fun exception(e: Throwable): String {
        val writer = StringWriter()
        e.printStackTrace(PrintWriter(writer))
        return writer.toString().trim()
    }
}
