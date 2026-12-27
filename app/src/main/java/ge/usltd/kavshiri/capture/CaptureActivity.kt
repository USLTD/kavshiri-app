package ge.usltd.kavshiri.capture

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.*
import android.net.wifi.WifiInfo
import android.os.*
import android.provider.Settings
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ge.usltd.kavshiri.MonitorService
import ge.usltd.kavshiri.State
import ge.usltd.kavshiri.ui.components.StatusBadge
import ge.usltd.kavshiri.ui.theme.AutoConnectColors as C
import ge.usltd.kavshiri.ui.theme.KavshiriTheme
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.net.URI

/** Local Wi-Fi diagnostics for the visible, user-controlled WebView only. */
internal object CaptureLog {
    const val LIMIT = 16L * 1024 * 1024
    fun origin(url: String): String = runCatching {
        val uri = URI(url)
        require(uri.scheme == "http" || uri.scheme == "https")
        URI(uri.scheme, null, requireNotNull(uri.host), uri.port, null, null, null).toString()
    }.getOrDefault("redacted")
}

@Composable
fun CaptureShortcut() {
    val context = LocalContext.current
    var pause by remember { mutableStateOf(false) }
    fun open() = context.startActivity(Intent(context, CaptureActivity::class.java))
    TextButton(onClick = {
        if (State.prefs(context).getBoolean("enabled", false) || MonitorService.alive) pause = true else open()
    }) {
        Icon(Icons.Filled.FiberManualRecord, null, Modifier.size(16.dp), C.Red)
        Spacer(Modifier.width(5.dp))
        Text("Portal capture", fontSize = 13.sp)
    }
    if (pause) AlertDialog(onDismissRequest = { pause = false },
        title = { Text("Pause automatic sign-in?") },
        text = { Text("You control the portal while recording. Tap Start on the dashboard to resume monitoring afterward.") },
        confirmButton = { TextButton(onClick = {
            pause = false
            State.prefs(context).edit().putBoolean("enabled", false).putString("status", "Disabled").apply()
            context.stopService(Intent(context, MonitorService::class.java))
            open()
        }) { Text("Pause & open") } },
        dismissButton = { TextButton(onClick = { pause = false }) { Text("Cancel") } })
}

class CaptureActivity : ComponentActivity() {
    private val cm by lazy { getSystemService(ConnectivityManager::class.java)!! }
    private val log by lazy { File(noBackupFilesDir, "last-capture.jsonl") }
    private val networks = linkedMapOf<Network, NetworkCapabilities>()
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var network by mutableStateOf<Network?>(null)
    private var ssid by mutableStateOf("")
    private var note by mutableStateOf("")
    private var browser by mutableStateOf<WebView?>(null)
    private var previous by mutableStateOf(false)
    private var replace by mutableStateOf(false)
    private var needPermission by mutableStateOf(false)
    private var needLocation by mutableStateOf(false)
    private var bound: Network? = null
    @Volatile private var generation = 0
    private var output: OutputStream? = null
    private var total = 0L
    private var capped = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (State.fine(this)) watch()
        else note = "Allow precise location in app settings to identify the network."
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) note = runCatching {
            log.inputStream().use { input -> checkNotNull(contentResolver.openOutputStream(uri, "w")).use { input.copyTo(it) } }
            "Capture exported"
        }.getOrDefault("Export failed")
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        previous = log.length() > 0
        setContent { KavshiriTheme { Screen() } }
    }

    @Composable
    private fun Screen() {
        val web = browser
        Column(Modifier.fillMaxSize().background(C.Background).safeDrawingPadding().padding(horizontal = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Blue) }
                Text("Portal capture", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (web != null) StatusBadge("Recording", C.Red, icon = Icons.Filled.FiberManualRecord)
                else StatusBadge("Private", C.Purple, icon = Icons.Filled.Lock)
            }
            HorizontalDivider(color = C.Line)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Wifi, null, Modifier.size(20.dp), C.Cyan)
                Text(when {
                    needPermission -> "Precise location required"
                    needLocation -> "Turn on Location"
                    ssid.isBlank() -> "Waiting for open Wi-Fi"
                    else -> ssid
                }, Modifier.weight(1f), fontSize = 14.sp)
                if (web != null) Button(onClick = { stop("Finished") }) { Text("Finish") }
                else Button(enabled = network != null || needPermission || needLocation, onClick = {
                    when {
                        needPermission -> permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        needLocation -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        previous -> replace = true
                        else -> start()
                    }
                }) { Text(if (needPermission || needLocation) "Enable" else "Capture") }
            }
            if (note.isNotEmpty()) Text(note, Modifier.padding(vertical = 4.dp), color = C.Amber, fontSize = 13.sp)
            if (web != null) {
                AndroidView(factory = { web }, modifier = Modifier.weight(1f).fillMaxWidth())
            } else {
                Text("Join an open network that needs sign-in. Capture records connection changes, page origins, request methods and errors in this window.",
                    style = MaterialTheme.typography.bodyMedium, color = C.Muted)
                if (previous) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = C.Line)
                    Text("Last capture · ${log.length()} bytes", Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { export.launch("portal-capture-${System.currentTimeMillis()}.jsonl") }) {
                            Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                            Text(" Save JSONL")
                        }
                        TextButton(onClick = { copyLog() }) { Text("Copy log") }
                        IconButton(onClick = { if (log.delete()) { previous = false; note = "" } }) {
                            Icon(Icons.Filled.DeleteOutline, "Delete capture", tint = C.Red)
                        }
                    }
                }
            }
        }
        if (replace) AlertDialog(onDismissRequest = { replace = false },
            title = { Text("Replace the last capture?") },
            confirmButton = { TextButton(onClick = { replace = false; start() }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = { replace = false }) { Text("Cancel") } })
    }

    private fun copyLog() {
        if (log.length() > 300000) { note = "Use Save JSONL for large captures."; return }
        note = runCatching {
            val clip = ClipData.newPlainText("Kavshiri capture", log.readText())
            clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
            getSystemService(ClipboardManager::class.java)!!.setPrimaryClip(clip)
            "Copied"
        }.getOrDefault("Could not copy capture")
    }

    override fun onResume() { super.onResume(); watch() }

    private fun identity(caps: NetworkCapabilities?): String? {
        val wifi = caps?.transportInfo as? WifiInfo ?: return null
        if (wifi.currentSecurityType != WifiInfo.SECURITY_TYPE_OPEN) return null
        return wifi.ssid?.removeSurrounding("\"")?.takeUnless { it.isBlank() || it == "<unknown ssid>" }
    }

    private fun watch() {
        needPermission = !State.fine(this)
        needLocation = !State.location(this)
        if (needPermission || needLocation || callback != null) return
        val observer = object : ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
                if (callback !== this) return
                networks[n] = caps
                if (n == bound) {
                    if (ssid != identity(caps)) stop("Network changed")
                    else {
                        val valid = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        record("capabilities", "validated" to valid, "captive" to caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
                        if (valid) note = "Online · tap Finish to save"
                    }
                }
                select()
            }
            override fun onLost(n: Network) {
                if (callback !== this) return
                networks.remove(n)
                if (bound == n) stop("Wi-Fi disconnected")
                select()
            }
        }
        try {
            cm.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), observer, Handler(Looper.getMainLooper()))
            callback = observer
        } catch (_: Exception) { note = "Unable to observe Wi-Fi" }
    }

    private fun select() {
        val n = bound ?: networks.entries.firstOrNull {
            identity(it.value) != null && !it.value.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }?.key
        network = n
        ssid = identity(networks[n]).orEmpty()
    }

    @Synchronized private fun record(type: String, vararg pairs: Pair<String, Any?>) {
        val out = output ?: return
        if (capped) return
        val event = JSONObject().put("time", System.currentTimeMillis()).put("type", type)
            .put("data", JSONObject(pairs.toMap()))
        val bytes = (event.toString() + "\n").toByteArray()
        try {
            if (total + bytes.size > CaptureLog.LIMIT) {
                capped = true
                runOnUiThread { note = "16 MiB limit reached. Tap Finish." }
            } else {
                out.write(bytes)
                total += bytes.size
            }
        } catch (_: Exception) { capped = true; runOnUiThread { note = "Could not write capture" } }
    }

    private fun start() {
        val n = network ?: return
        if (bound != null || identity(networks[n]) != ssid) return
        if (MonitorService.alive || cm.boundNetworkForProcess != null) {
            note = "Waiting for network to be released. Try again."
            return
        }
        try {
            check(cm.bindProcessToNetwork(n))
            bound = n
            output = log.outputStream().buffered()
            total = 0
            capped = false
            val token = ++generation
            val wifi = networks[n]?.transportInfo as? WifiInfo
            record("start", "ssid" to ssid, "rssi" to wifi?.rssi, "frequency" to wifi?.frequency,
                "privateDns" to cm.getLinkProperties(n)?.isPrivateDnsActive)
            val view = WebView(this)
            browser = view
            view.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) =
                    r.url.scheme !in listOf("http", "https")

                override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                    if (generation == token) record("webview_request", "origin" to CaptureLog.origin(r.url.toString()),
                        "method" to r.method, "mainFrame" to r.isForMainFrame)
                    return null
                }
                override fun onPageStarted(v: WebView, url: String, icon: android.graphics.Bitmap?) {
                    if (generation == token) record("page_started", "origin" to CaptureLog.origin(url))
                }
                override fun onPageFinished(v: WebView, url: String) {
                    if (generation != token) return
                    note = CaptureLog.origin(url)
                    record("page_finished", "origin" to note)
                }
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (generation == token) record("webview_error", "origin" to CaptureLog.origin(r.url.toString()), "code" to e.errorCode)
                }
                override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                    if (generation == token) record("http_error", "origin" to CaptureLog.origin(r.url.toString()), "status" to e.statusCode)
                }
            }
            note = "Opening portal…"
            view.loadUrl("http://connectivitycheck.gstatic.com/generate_204")
        } catch (_: Exception) { stop("Could not open the portal") }
    }

    private fun stop(reason: String) {
        generation++
        record("finish", "reason" to reason)
        synchronized(this) { runCatching { output?.close() }; output = null }
        browser?.let { it.stopLoading(); it.destroy() }
        browser = null
        if (bound != null) runCatching { cm.bindProcessToNetwork(null) }
        bound = null
        previous = log.length() > 0
        note = reason
        select()
    }

    override fun onStop() {
        if (bound != null) stop("Capture closed")
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
        networks.clear()
        select()
        super.onStop()
    }
}
