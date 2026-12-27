package ge.usltd.kavshiri

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.http.SslError
import android.net.wifi.WifiInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import ge.usltd.kavshiri.adaptor.AdaptorRegistry
import ge.usltd.kavshiri.adaptor.PortalAdaptor
import ge.usltd.kavshiri.adaptor.PortalSession
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

internal class LoginEngine(
    private val context: Context,
    private val browser: FrameLayout,
    private val attemptId: Long,
    private val requested: Network?,
    fast: Boolean,
    private val host: Host
) {
    interface Host {
        fun stage(line: String)
        fun state(value: String)
        fun result(ok: Boolean, reason: String)
    }

    private val requestedMode = if (fast) 5 else 1
    private var reported = false
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val logWorker = Executors.newSingleThreadExecutor()
    private val networks = LinkedHashMap<Network, NetworkCapabilities>()
    private val seen = HashSet<String>()
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var web: WebView? = null
    private var bound: Network? = null
    private var generation = 0
    private var mode = 0
    private var begin = 0L
    private var clickAt = 0L
    private var running = false
    private var clicked = false
    private var portalSeen = false
    private var probeBusy = false
    private var portalReady = false

    @Volatile
    private var selectedMode: ge.usltd.kavshiri.adaptor.LoginMode? = null
    private var adaptor: PortalAdaptor? = null

    @Volatile
    private var session: PortalSession? = null

    @Volatile
    private var activeGeneration = 0
    private var destroyed = false

    fun start() {
        val target = requested
        if (target == null || !MonitorService.owns(attemptId)) {
            end("Invalid or expired request", false)
            return
        }
        val cb = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
                ui.post {
                    if (destroyed || reported) return@post
                    networks[n] = c
                    if (target != n) return@post
                    if (running && !matches(c)) {
                        finish("Network identity changed")
                        return@post
                    }
                    refresh()
                    if (!running && matches(c)) {
                        if (cap(c, NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                            end("Already online — Android validated", true)
                            return@post
                        }
                        if (cap(c, NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
                            runAttempt(n, requestedMode)
                        }
                    }
                }
            }

            override fun onLost(n: Network) {
                ui.post {
                    if (destroyed || reported) return@post
                    networks.remove(n)
                    if (target == n) end("Wi-Fi lost", false)
                    refresh()
                }
            }
        }
        callback = cb
        try {
            cm?.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                cb
            )
        } catch (e: RuntimeException) {
            end("Network callback failed: ${Diagnostics.exception(e)}", false)
            return
        }
        refresh()
        ui.postDelayed({
            if (!running && !reported) end("Target captive Wi-Fi not ready", false)
        }, 8_000L)
    }

    private fun match(c: NetworkCapabilities?): AdapterEntry? {
        val wifiInfo = c?.transportInfo as? WifiInfo ?: return null
        return Adapters.match(context, wifiInfo.ssid, wifiInfo.currentSecurityType == WifiInfo.SECURITY_TYPE_OPEN)
    }

    private fun matches(c: NetworkCapabilities?): Boolean {
        val a = match(c)?.adapter ?: return false
        val current = adaptor
        return current == null || current === a
    }

    private fun cap(c: NetworkCapabilities?, capability: Int): Boolean =
        c != null && c.hasCapability(capability)

    private fun refresh() {
        val modeLabel = selectedMode?.label ?: "Sign-in"
        val phase = if (running) "Authenticating" else "Waiting for Wi-Fi"
        host.state("$modeLabel · $phase")
    }

    private fun say(s: String) {
        val elapsed = if (begin == 0L) 0.0 else (SystemClock.elapsedRealtime() - begin) / 1000.0
        host.stage(String.format(Locale.US, "%6.2fs  %s\n", elapsed, s))
        detail(s)
    }

    private fun detail(s: String) {
        val observed = SystemClock.elapsedRealtime()
        if (!logWorker.isShutdown) {
            logWorker.execute {
                State.log(context.applicationContext, "[attempt $attemptId observed=$observed] $s")
            }
        }
    }

    private fun current(t: Int): Boolean =
        running && generation == t && !destroyed && !reported && MonitorService.owns(attemptId)

    private fun runAttempt(n: Network, choice: Int) {
        val caps = networks[n]
        if (running || reported || !MonitorService.owns(attemptId) || !matches(caps)) return
        val entry = match(caps) ?: return
        val matched = entry.adapter
        selectedMode = if (entry.mode.fast && choice != 5) matched.modes.first() else entry.mode
        mode = choice
        begin = SystemClock.elapsedRealtime()
        clickAt = 0L
        clicked = false
        portalSeen = false
        portalReady = false
        probeBusy = false
        adaptor = matched
        session = null
        seen.clear()
        running = true
        bound = n
        val t = ++generation
        activeGeneration = t
        say("--- ${selectedMode?.label} · ${matched.displayName()} ---")
        refresh()
        if (cap(caps, NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            end("Already online — Android validated", true)
            return
        }
        say("Android captive=${cap(caps, NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)}; validated=false")
        val lp = cm?.getLinkProperties(n)
        if (lp != null) {
            say("DNS servers: ${lp.dnsServers.size}; private DNS=${lp.isPrivateDnsActive}")
        }
        try {
            open(t, n, HTTP_PROBE)
        } catch (e: RuntimeException) {
            end("WebView initialization failed: ${Diagnostics.exception(e)}", false)
            return
        }
        ui.postDelayed({
            if (current(t)) {
                finish(
                    if (portalSeen) "TIMEOUT — no independently verified internet"
                    else "TIMEOUT — no portal redirect received"
                )
            }
        }, 45_000L)
    }

    private fun portal(u: Uri): Boolean {
        val a = adaptor ?: return false
        return a.isPortal(AdaptorRegistry.parse(u.toString()))
    }

    private fun discovery(u: Uri): Boolean = HTTP_PROBE == u.toString()

    private fun allowed(u: Uri): Boolean {
        val s = session
        val uri = AdaptorRegistry.parse(u.toString())
        return discovery(u) || portal(u) || (s != null && s.allows(uri))
    }

    private fun stage(u: Uri): String? = session?.stage(AdaptorRegistry.parse(u.toString()))

    @Suppress("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun open(t: Int, n: Network, url: String) {
        if (cm?.bindProcessToNetwork(n) != true) {
            finish("Unable to bind WebView to Wi-Fi")
            return
        }
        say("Wi-Fi bound; discovering portal in WebView; bound=${cm.boundNetworkForProcess}")
        val webView = WebView(context)
        web = webView
        browser.addView(webView, FrameLayout.LayoutParams(-1, -1))
        if (mode != 0) {
            webView.setOnTouchListener { _, _ -> true }
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val ok = allowed(r.url)
                if (r.isForMainFrame) {
                    ui.post {
                        if (current(t)) detail("Navigation: ${r.url}; allowed=$ok")
                    }
                }
                if (!ok && r.isForMainFrame) {
                    ui.post {
                        if (current(t)) say("Blocked unexpected main-frame redirect")
                    }
                }
                return !ok
            }

            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                val u = r.url
                ui.post {
                    if (current(t)) detail("Request ${r.method} $u; headers=${r.requestHeaders}")
                }
                if (!allowed(u)) {
                    return WebResourceResponse(
                        "text/plain",
                        "UTF-8",
                        403,
                        "Blocked",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                val k = stage(u)
                if (k != null) {
                    ui.post {
                        if (current(t) && seen.add(k)) {
                            say("Request: $k")
                            if (k == "brand-view" && !clicked) {
                                clicked = true
                                clickAt = SystemClock.elapsedRealtime()
                            }
                        }
                    }
                }
                return null
            }

            override fun onPageStarted(v: WebView, pageUrl: String, icon: Bitmap?) {
                if (!current(t)) return
                val u = Uri.parse(pageUrl)
                if (discovery(u)) {
                    say("HTTP discovery page started")
                    return
                }
                if (portal(u)) {
                    if (!portalSeen) {
                        val a = adaptor ?: return
                        try {
                            session = a.openSession(AdaptorRegistry.parse(pageUrl), requireNotNull(selectedMode))
                        } catch (ex: UnsupportedOperationException) {
                            finish("Unsupported portal protocol: ${ex.message}")
                            return
                        } catch (ex: IllegalArgumentException) {
                            finish("Unexpected or incomplete portal redirect: ${ex.message}")
                            return
                        }
                        say("Fresh portal redirect received; protocol=${session?.protocol()}")
                    }
                    if (portalSeen && portalReady && !clicked) {
                        finish("Portal unexpectedly reloaded before login")
                        return
                    }
                    if (portalSeen && clicked) {
                        finish("Portal reloaded — rejected or failed")
                        return
                    }
                    portalSeen = true
                }
            }

            override fun onPageFinished(v: WebView, pageUrl: String) {
                if (!current(t) || !portal(Uri.parse(pageUrl)) || portalReady) return
                inspect(t, 0)
            }

            override fun onReceivedHttpError(
                v: WebView,
                r: WebResourceRequest,
                e: WebResourceResponse
            ) {
                if (!current(t)) return
                detail("HTTP ${e.statusCode} at ${r.url}; headers=${e.responseHeaders}")
            }

            override fun onReceivedError(
                v: WebView,
                r: WebResourceRequest,
                e: WebResourceError
            ) {
                if (current(t) && r.isForMainFrame) {
                    val kind = when {
                        discovery(r.url) -> "discovery"
                        portal(r.url) -> "portal"
                        else -> "other"
                    }
                    say("Main page error: ${e.errorCode} ($kind)")
                    finish("Navigation failed; check Wi-Fi and Sign In notification")
                }
            }

            override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
                h.cancel()
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (current(t)) {
                    detail("Console ${m.messageLevel()}: ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                }
                return true
            }
        }
        webView.loadUrl(url)
        ui.postDelayed({ poll(t) }, 700L)
    }

    private fun inspect(t: Int, attempt: Int) {
        val webView = web ?: return
        val s = session ?: return
        if (!current(t) || portalReady) return
        if (cap(networks[bound], NetworkCapabilities.NET_CAPABILITY_VALIDATED) && !clicked) {
            end("Already online — Android validated", true)
            return
        }
        if (attempt >= 25) {
            finish("Portal script not recognized")
            return
        }
        // Read only the shape and timer, never session tokens or credentials.
        webView.evaluateJavascript(s.readinessScript()) { value ->
            if (!current(t)) return@evaluateJavascript
            if (value == null || !value.startsWith("\"ready:")) {
                ui.postDelayed({ inspect(t, attempt + 1) }, 200L)
                return@evaluateJavascript
            }
            portalReady = true
            val timer = value.substring(7, value.length - 1)
            say("Portal recognized; protocol=${s.protocol()}; original timer $timer s")
            if (mode == 0) {
                say("Tap Continue in the page")
                return@evaluateJavascript
            }
            applyContinue(t)
        }
    }

    private fun applyContinue(t: Int) {
        val webView = web ?: return
        val s = session ?: return
        if (!current(t) || clicked) return
        // Preserve the actual click handler, sessionReady, brand-view and all login requests.
        webView.evaluateJavascript(s.continueScript(mode == 5)) { value ->
            if (!current(t)) return@evaluateJavascript
            if ("\"clicked\"" == value) {
                if (!clicked) {
                    clicked = true
                    clickAt = SystemClock.elapsedRealtime()
                }
                say("Continue clicked automatically")
            } else {
                finish("Could not apply test; no automatic retry")
            }
        }
    }

    private fun poll(t: Int) {
        if (!current(t)) return
        val webView = web ?: return
        val s = session
        if (s != null) {
            webView.evaluateJavascript(s.statusScript()) { value ->
                if (!current(t)) return@evaluateJavascript
                if ("\"connected\"" == value && seen.add("portal-success")) {
                    say("Portal reports connected (not proof)")
                }
                if ("\"failed\"" == value && seen.add("portal-failure")) {
                    say("Portal error shown; waiting briefly for verification")
                    ui.postDelayed({
                        if (current(t)) finish("Portal reported failure; no verified internet")
                    }, 3_000L)
                }
            }
        }
        val target = bound
        if (clicked && !probeBusy && target != null) {
            probeBusy = true
            worker.execute {
                var result = -1
                try {
                    result = check(target, HTTPS_PROBE)
                } catch (error: Exception) {
                    val details = Diagnostics.exception(error)
                    ui.post { if (current(t)) say("HTTPS probe: $details") }
                }
                val code = result
                ui.post {
                    if (!current(t)) return@post
                    probeBusy = false
                    if (code == 204) {
                        val elapsed = SystemClock.elapsedRealtime() - clickAt
                        say(String.format(Locale.US, "HTTPS 204; %.2f s after Continue", elapsed / 1000.0))
                        try {
                            cm?.reportNetworkConnectivity(target, true)
                        } catch (_: Exception) {
                        }
                        end("PASS — internet verified on target Wi-Fi", true)
                    }
                }
            }
        }
        ui.postDelayed({ poll(t) }, 700L)
    }

    private fun finish(reason: String) {
        end(reason, false)
    }

    fun end(reason: String, success: Boolean) {
        if (reported) return
        reported = true
        say(reason)
        running = false
        activeGeneration = ++generation
        web?.let { w ->
            try {
                w.stopLoading()
                browser.removeView(w)
                w.destroy()
            } catch (e: RuntimeException) {
                detail("WebView cleanup: ${Diagnostics.exception(e)}")
            } finally {
                web = null
            }
        }
        bound?.let {
            try {
                cm?.bindProcessToNetwork(null)
            } catch (e: RuntimeException) {
                detail("Unbind failed: ${Diagnostics.exception(e)}")
            } finally {
                bound = null
            }
        }
        destroyed = true
        callback?.let {
            try {
                cm?.unregisterNetworkCallback(it)
            } catch (_: RuntimeException) {
            }
        }
        worker.shutdownNow()
        logWorker.shutdown()
        ui.removeCallbacksAndMessages(null)
        host.result(success, reason)
    }

    companion object {
        private const val HTTP_PROBE = "http://connectivitycheck.gstatic.com/generate_204"
        private const val HTTPS_PROBE = "https://www.google.com/generate_204"

        private fun configure(c: HttpURLConnection) {
            c.instanceFollowRedirects = false
            c.connectTimeout = 2500
            c.readTimeout = 2500
            c.useCaches = false
            c.setRequestProperty("Cache-Control", "no-cache")
        }

        private fun check(n: Network, url: String): Int {
            val c = n.openConnection(URL(url)) as HttpURLConnection
            return try {
                configure(c)
                c.responseCode
            } finally {
                c.disconnect()
            }
        }
    }
}
