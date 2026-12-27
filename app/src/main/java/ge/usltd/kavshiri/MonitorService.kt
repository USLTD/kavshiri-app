package ge.usltd.kavshiri

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import ge.usltd.kavshiri.adaptor.PortalAdaptor

class MonitorService : Service() {
    private val ui = Handler(Looper.getMainLooper())
    private val networks = LinkedHashMap<Network, NetworkCapabilities>()
    private val lastCaps = HashMap<Network, String>()
    private val lastLinks = HashMap<Network, String>()

    private lateinit var cm: ConnectivityManager
    private lateinit var prefs: SharedPreferences
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var selected: Network? = null
    private var selectedAdapter: AdapterEntry? = null
    private var activeId = 0L
    private var nextAttempt = 0L
    private var failures = 0
    private var closed = false
    private var preferNormal = false
    private var attemptFast = false
    private var unsupported = false
    private var unsupportedBssid: String? = null
    private var lastStatus = ""
    private var background: BackgroundLogin? = null
    private var activeBackground = false
    private var visibleFallback = false
    private var backgroundScheduled = false

    private val heartbeat = object : Runnable {
        override fun run() {
            if (closed || !alive) return
            evaluate()
            ui.postDelayed(this, 5_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = State.prefs(this)
        cm = getSystemService(ConnectivityManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (STOP == action || !prefs.getBoolean("enabled", false) || !Adapters.anyEnabled(this)) {
            prefs.edit().putBoolean("enabled", false).putString("status", "Disabled").apply()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!alive) {
            if (!State.fine(this) || !State.location(this)) {
                prefs.edit().putString("status", "Location permission/settings required").apply()
                stopSelf()
                return START_NOT_STICKY
            }
            try {
                getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        getString(R.string.notification_channel_name),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
                startForeground(
                    1,
                    notification("Starting monitor"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
                alive = true
                instance = this
                log("Monitor started — adaptor API v${PortalAdaptor.API_VERSION}; ${Adapters.entries(this).count { it.enabled }} active extensions")
                Diagnostics.snapshot(this, "Service start")
                val cb = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                    override fun onAvailable(n: Network) {
                        if (!closed) log("Wi-Fi network available: $n")
                    }

                    override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
                        if (closed) return
                        networks[n] = c
                        var summary = Diagnostics.caps(c)
                        val ti = c.transportInfo
                        if (ti is WifiInfo) {
                            summary += "; SSID=${ti.ssid}; BSSID=${ti.bssid}; " +
                                "client MAC=${ti.macAddress}; networkId=${ti.networkId}; " +
                                "security=${ti.currentSecurityType}; RSSI=${ti.rssi} dBm; " +
                                "frequency=${ti.frequency} MHz"
                        }
                        if (lastCaps.put(n, summary) != summary) {
                            log("Capabilities $n: $summary")
                        }
                        evaluate()
                    }

                    override fun onLinkPropertiesChanged(n: Network, lp: LinkProperties) {
                        if (closed) return
                        val desc = Diagnostics.link(lp)
                        if (lastLinks.put(n, desc) != desc) {
                            log("Link $n: $desc")
                        }
                    }

                    override fun onBlockedStatusChanged(n: Network, blocked: Boolean) {
                        if (!closed) log("Network $n blocked=$blocked")
                    }

                    override fun onLost(n: Network) {
                        if (closed) return
                        networks.remove(n)
                        lastCaps.remove(n)
                        lastLinks.remove(n)
                        log("Wi-Fi network lost: $n")
                        evaluate()
                    }
                }
                callback = cb
                cm.registerNetworkCallback(
                    NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                    cb,
                    ui
                )
                ui.post(heartbeat)
            } catch (e: RuntimeException) {
                log("Monitor start failed: ${Diagnostics.exception(e)}")
                stopSelf()
                return START_NOT_STICKY
            }
        }
        if (RETRY == action && activeId == 0L) {
            failures = 0
            nextAttempt = 0L
            preferNormal = false
            visibleFallback = false
            unsupported = false
            log("Manual retry requested")
        }
        evaluate()
        return START_STICKY
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, MonitorService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    getString(R.string.action_stop),
                    stop
                ).build()
            )
            .build()
    }

    private fun status(value: String) {
        if (value == lastStatus) return
        lastStatus = value
        log("Status: $value")
        prefs.edit().putString("status", value).apply()
        if (alive) {
            getSystemService(NotificationManager::class.java)?.notify(1, notification(value))
        }
    }

    private fun log(message: String) {
        State.log(this, message)
    }

    private fun bssid(): String? {
        val caps = networks[selected] ?: return null
        return (caps.transportInfo as? WifiInfo)?.bssid
    }

    private fun entry(c: NetworkCapabilities?): AdapterEntry? {
        val wifi = c?.transportInfo as? WifiInfo ?: return null
        return Adapters.match(this, wifi.ssid, wifi.currentSecurityType == WifiInfo.SECURITY_TYPE_OPEN)
    }

    private fun matches(c: NetworkCapabilities?) = entry(c) != null

    private fun allowBackground() = prefs.getBoolean("backgroundLogin", true) &&
        entry(networks[selected])?.mode?.visibleOnly == false

    private fun target(): Network? {
        val current = selected
        if (current != null && matches(networks[current])) return current
        return networks.entries.firstOrNull { matches(it.value) }?.key
    }

    private fun evaluate() {
        if (closed || !alive) return
        if (!prefs.getBoolean("enabled", false) || !Adapters.anyEnabled(this)) {
            cancel("Monitoring paused")
            stopSelf()
            return
        }
        if (!State.fine(this) || !State.location(this)) {
            cancel("Location permission/settings changed")
            status("Location permission/settings required")
            return
        }
        val n = target()
        val adapter = entry(networks[n])
        if (n != selected || selectedAdapter != adapter) {
            selectedAdapter = adapter
            cancel("Wi-Fi lost or identity changed")
            selected = n
            failures = 0
            nextAttempt = 0L
            preferNormal = false
            visibleFallback = false
            unsupported = false
            if (n != null) {
                log("Target open Wi-Fi detected; adaptor=${entry(networks[n])?.adapter?.id()}")
            }
        }
        if (n == null) {
            status("Waiting for supported Wi-Fi")
            return
        }
        val c = networks[n]
        if (activeId != 0L) {
            if (activeBackground && !allowBackground()) {
                cancel("Background login disabled")
                visibleFallback = true
            } else {
                return
            }
        }
        if (cap(c, NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            failures = 0
            nextAttempt = 0L
            status("Connected — Android validated")
            return
        }
        if (unsupported && unsupportedBssid != bssid()) {
            unsupported = false
            preferNormal = false
            visibleFallback = false
            nextAttempt = 0L
            failures = 0
        }
        if (unsupported) {
            status("Captive portal — unsupported; use Android sign-in")
            return
        }
        if (SystemClock.elapsedRealtime() < nextAttempt) {
            status(if (failures == 0) "Connected — waiting for Android validation" else "Retry cooldown")
            return
        }
        if (!cap(c, NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
            status("Target Wi-Fi — validation pending")
            return
        }
        if (!allowBackground() || visibleFallback) {
            status("Captive portal — open app to connect")
            return
        }
        status("Captive portal — connecting…")
        if (!backgroundScheduled) {
            backgroundScheduled = true
            ui.postDelayed({
                backgroundScheduled = false
                startBackground()
            }, 1200L)
        }
    }

    private fun ready(): Boolean {
        if (closed || !alive || unsupported ||
            !prefs.getBoolean("enabled", false) ||
            !State.fine(this) || !State.location(this) ||
            activeId != 0L || selected == null ||
            SystemClock.elapsedRealtime() < nextAttempt
        ) {
            return false
        }
        val c = networks[selected]
        return matches(c) &&
            !cap(c, NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            cap(c, NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
    }

    private fun startBackground() {
        val targetNetwork = selected ?: return
        if (!allowBackground() || visibleFallback || !ready()) return
        val id = ++serial
        activeId = id
        activeBackground = true
        attemptFast = entry(networks[targetNetwork])?.mode?.fast == true && !preferNormal
        val choice = entry(networks[targetNetwork])
        val label = if (preferNormal && choice?.mode?.fast == true) choice.adapter.modes.first().label else choice?.mode?.label
        status("Authenticating — ${label.orEmpty()}…")
        log("Launching private presentation; attempt=$id; network=$targetNetwork; mode=${if (attemptFast) "F" else "B"}")
        background = BackgroundLogin(this, id).also { it.start(targetNetwork, attemptFast) }
        watchdog(id)
    }

    private fun watchdog(id: Long) {
        ui.postDelayed({
            if (activeId == id) {
                val wasBackground = activeBackground
                cancel("Attempt watchdog expired")
                if (wasBackground) visibleFallback = true
                failures++
                nextAttempt = SystemClock.elapsedRealtime() + 15_000L
                status("Retry cooldown")
            }
        }, 60_000L)
    }

    private fun offerInternal(host: Activity) {
        evaluate()
        val targetNetwork = selected ?: return
        if (closed || unsupported ||
            !prefs.getBoolean("enabled", false) ||
            !State.fine(this) || !State.location(this) ||
            activeId != 0L ||
            SystemClock.elapsedRealtime() < nextAttempt
        ) {
            return
        }
        val c = networks[targetNetwork]
        if (!matches(c) ||
            cap(c, NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
            !cap(c, NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        ) {
            return
        }
        val id = ++serial
        activeId = id
        activeBackground = false
        attemptFast = entry(networks[targetNetwork])?.mode?.fast == true && !preferNormal
        val choice = entry(networks[targetNetwork])
        val label = if (preferNormal && choice?.mode?.fast == true) choice.adapter.modes.first().label else choice?.mode?.label
        status("Authenticating — ${label.orEmpty()}…")
        log("Launching attached Activity WebView; attempt=$id; network=$targetNetwork; mode=${if (attemptFast) "F" else "B"}")
        try {
            host.startActivity(
                Intent(host, LoginActivity::class.java)
                    .putExtra("attemptId", id)
                    .putExtra("network", targetNetwork)
                    .putExtra("fast", attemptFast)
            )
        } catch (e: RuntimeException) {
            complete(id, false, "Activity launch failed: ${Diagnostics.exception(e)}")
            return
        }
        watchdog(id)
    }

    private fun completed(ok: Boolean, reason: String) {
        val wasBackground = activeBackground
        activeId = 0L
        activeBackground = false
        background = null
        log("${if (wasBackground) "Background" else "Activity"} result: $reason")
        if (ok) {
            visibleFallback = false
            failures = 0
            nextAttempt = SystemClock.elapsedRealtime() + 90_000L
            status("Connected — ${if (reason.startsWith("PASS")) "HTTPS verified" else "Android validated"}")
            return
        }
        if (reason.startsWith("Unsupported portal protocol")) {
            unsupported = true
            unsupportedBssid = bssid()
            status("Captive portal — unsupported; use Android sign-in")
            return
        }
        val cancelled = reason.startsWith("Stopped") ||
            reason.startsWith("App left") ||
            reason.startsWith("Activity closed") ||
            reason.startsWith("Wi-Fi lost") ||
            reason.startsWith("Network identity")
        if (cancelled) {
            failures++
            nextAttempt = SystemClock.elapsedRealtime() + 15_000L
            status("Retry cooldown")
            return
        }
        if (wasBackground &&
            (reason.startsWith("Background host:") || reason.startsWith("WebView initialization failed"))
        ) {
            visibleFallback = true
            nextAttempt = 0L
            status("Captive portal — open app to connect")
            return
        }
        if (attemptFast) {
            preferNormal = true
            nextAttempt = 0L
            status("Fast login failed — retrying the default mode")
            return
        }
        if (wasBackground) {
            visibleFallback = true
            nextAttempt = 0L
            status("Captive portal — open app to connect")
            return
        }
        failures++
        val delay = when (failures) {
            1 -> 15_000L
            2 -> 45_000L
            else -> 300_000L
        }
        nextAttempt = SystemClock.elapsedRealtime() + delay
        log("Retry in ${delay / 1000} s if still captive")
        status("Retry cooldown")
    }

    private fun cancel(reason: String) {
        val id = activeId
        if (id != 0L) {
            activeId = 0L
            log(reason)
            val bg = background
            background = null
            activeBackground = false
            if (bg != null) {
                bg.abort(reason)
            } else {
                LoginActivity.abort(id, reason)
            }
        }
    }

    override fun onDestroy() {
        closed = true
        alive = false
        cancel("Monitor stopped")
        if (instance === this) instance = null
        callback?.let {
            try {
                cm.unregisterNetworkCallback(it)
            } catch (_: RuntimeException) {
            }
        }
        ui.removeCallbacksAndMessages(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (::prefs.isInitialized) {
            val statusText = if (prefs.getBoolean("enabled", false)) {
                "Monitor stopped — reopen app"
            } else {
                "Disabled"
            }
            prefs.edit().putString("status", statusText).apply()
            log("Monitor stopped")
        }
        super.onDestroy()
    }

    companion object {
        const val RETRY = "ge.usltd.kavshiri.RETRY"
        const val STOP = "ge.usltd.kavshiri.STOP"
        private const val CHANNEL = "monitor"

        @Volatile
        var alive = false
            private set

        private var instance: MonitorService? = null
        private var serial = 0L

        private fun cap(c: NetworkCapabilities?, capability: Int): Boolean =
            c != null && c.hasCapability(capability)


        fun extensionsChanged() {
            val service = instance ?: return
            service.ui.post { service.evaluate() }
        }

        fun currentNetwork(): Network? = instance?.selected

        fun retrySeconds(): Long {
            val s = instance ?: return 0
            return if (s.failures == 0) 0 else ((s.nextAttempt - SystemClock.elapsedRealtime() + 999L) / 1000L).coerceAtLeast(0)
        }

        // Called only by the resumed, focused dashboard. Never launch activities from background.
        fun offer(host: Activity) {
            val s = instance ?: return
            if (!alive || !host.hasWindowFocus() || host.isFinishing) return
            s.offerInternal(host)
        }

        fun owns(id: Long): Boolean {
            val s = instance ?: return false
            return alive && !s.closed && s.activeId == id && id != 0L
        }

        fun complete(id: Long, ok: Boolean, reason: String) {
            val s = instance ?: return
            if (s.activeId == id) s.completed(ok, reason)
        }
    }
}
