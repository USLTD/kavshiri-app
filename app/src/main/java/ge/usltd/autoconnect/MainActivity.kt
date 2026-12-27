package ge.usltd.autoconnect

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ge.usltd.autoconnect.ui.AppShell
import ge.usltd.autoconnect.ui.AppTab
import ge.usltd.autoconnect.ui.AppViewModel
import ge.usltd.autoconnect.ui.theme.WifiAutoConnectorTheme
import java.io.IOException
import java.nio.charset.StandardCharsets

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()
    private lateinit var prefs: SharedPreferences
    private val ui = Handler(Looper.getMainLooper())

    private val renderLog = Runnable {
        if (viewModel.uiState.value.activeTab == AppTab.LOGS && viewModel.uiState.value.logs.follow) {
            viewModel.updateLiveLog(force = false)
        }
    }

    private val tick = object : Runnable {
        private var pass = 0
        override fun run() {
            viewModel.refreshStatus()
            if (viewModel.uiState.value.activeTab == AppTab.DIAGNOSTICS || ++pass % 10 == 0) {
                viewModel.refreshDiagnostics()
            }
            MonitorService.offer(this@MainActivity)
            ui.postDelayed(this, 1000L)
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "logRevision") {
            ui.removeCallbacks(renderLog)
            ui.postDelayed(renderLog, 200L)
        } else {
            ui.post { viewModel.refreshStatus() }
        }
    }

    private val enableLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (State.fine(this)) {
            viewModel.stopObservingWifi()
            viewModel.observeWifi()
            enableAutoConnect()
        } else {
            viewModel.selectTab(AppTab.DIAGNOSTICS)
            Toast.makeText(this, "Allow precise location to identify Wi-Fi networks.", Toast.LENGTH_LONG).show()
        }
    }

    private val bootLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshStatus()
        viewModel.refreshDiagnostics()
    }

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        enableAutoConnect()
    }

    private val exportLogLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(State.full(this).toByteArray(StandardCharsets.UTF_8))
                } ?: throw IOException("No output")
                Toast.makeText(this, getString(R.string.toast_log_saved), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                State.log(this, "Export failed: ${Diagnostics.exception(e)}")
                Toast.makeText(this, getString(R.string.toast_export_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        prefs = State.prefs(this)

        if (savedInstanceState != null) {
            val idx = savedInstanceState.getInt("tab", 0).coerceIn(0, AppTab.entries.lastIndex)
            viewModel.selectTab(AppTab.entries[idx])
        }

        setContent {
            WifiAutoConnectorTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                AppShell(
                    state = state,
                    onSelectTab = viewModel::selectTab,
                    onOpenSettings = ::openSettings,
                    onToggleAutoConnect = { on ->
                        if (on) {
                            enableAutoConnect()
                        } else {
                            viewModel.setAutoConnectDisabled()
                            stopService(Intent(this, MonitorService::class.java))
                        }
                    },
                    onRetry = { startMonitor(MonitorService.RETRY) },
                    onToggleBackgroundLogin = viewModel::setBackgroundLogin,
                    onToggleStartOnBoot = { on ->
                        if (on && (!State.fine(this) || !State.background(this))) {
                            viewModel.refreshStatus()
                            if (!State.fine(this)) {
                                bootLocationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                openSettings()
                            }
                        } else {
                            viewModel.setStartOnBoot(on)
                        }
                    },
                    onToggleDiagnosticsFilter = viewModel::toggleDiagnosticsFilter,
                    hasDiagnosticAction = { row -> diagnosticAction(row) != null },
                    onDiagnosticClick = { row -> diagnosticAction(row)?.invoke() },
                    onCopyLogs = ::copyLogs,
                    onExportLogs = { exportLogLauncher.launch("autoconnect-verbose.log") },
                    onSnapshot = viewModel::recordSnapshot,
                    onClearLogs = viewModel::clearLogs,
                    onFollowChange = viewModel::setFollow,
                    onOlderLogs = viewModel::olderLogPage,
                    onNewerLogs = viewModel::newerLogPage,
                    onLatestLogs = { viewModel.setFollow(true) },
                    onTogglePrereleases = viewModel::setIncludePrereleases,
                    onCheckUpdates = viewModel::checkForUpdates,
                    onDownloadOrInstall = ::handleDownloadOrInstall
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", viewModel.uiState.value.activeTab.index)
    }

    override fun onResume() {
        super.onResume()
        Adapters.reconcile(this)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        viewModel.observeWifi()
        viewModel.refreshStatus()
        viewModel.refreshDiagnostics()
        ui.removeCallbacks(tick)
        ui.post(tick)
        if (prefs.getBoolean("enabled", false)) {
            if (!MonitorService.alive && State.fine(this) && State.location(this)) {
                startMonitor(null)
            }
            maybeRequestBattery()
        }
    }

    override fun onPause() {
        ui.removeCallbacks(tick)
        ui.removeCallbacks(renderLog)
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        viewModel.stopObservingWifi()
        super.onPause()
    }

    private fun copyLogs(text: String) {
        val clip = ClipData.newPlainText("AutoConnect log (displayed)", text)
        val extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        clip.description.extras = extras
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        Toast.makeText(this, getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
    }

    private fun handleDownloadOrInstall() {
        val updates = viewModel.uiState.value.updates
        if (updates.busy || updates.availableRelease == null) return
        val verified = updates.verifiedFile
        if (verified != null) {
            try {
                if (!packageManager.canRequestPackageInstalls()) {
                    viewModel.setUpdateMessage(getString(R.string.update_allow_unknown))
                    launch(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:$packageName")
                        )
                    )
                    return
                }
                viewModel.updater.install(this, verified)
                viewModel.setUpdateMessage(getString(R.string.update_confirm_install))
            } catch (e: Exception) {
                viewModel.setUpdateMessage("Error: ${Updater.message(e)}", isError = true)
            }
            return
        }
        viewModel.downloadUpdate()
    }

    private fun enableAutoConnect() {
        if (!Adapters.anyEnabled(this)) {
            viewModel.selectTab(AppTab.ADAPTERS)
            return
        }
        if (!State.fine(this)) {
            viewModel.refreshStatus()
            enableLocationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }
        if (!State.location(this)) {
            viewModel.refreshStatus()
            launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("notificationAsked", false)
        ) {
            prefs.edit().putBoolean("notificationAsked", true).apply()
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        startMonitor(null)
        maybeRequestBattery()
    }

    private fun maybeRequestBattery() {
        if (!Diagnostics.exempt(this) && !prefs.getBoolean("batteryAsked", false)) {
            prefs.edit().putBoolean("batteryAsked", true).apply()
            requestBattery()
        }
    }

    private fun startMonitor(action: String?) {
        if (!Adapters.anyEnabled(this)) return
        if (!State.fine(this) || !State.location(this)) {
            enableAutoConnect()
            return
        }
        viewModel.setAutoConnectStarting()
        try {
            startForegroundService(Intent(this, MonitorService::class.java).setAction(action))
        } catch (e: RuntimeException) {
            viewModel.setServiceStartBlocked()
            State.log(this, Diagnostics.exception(e))
        }
        viewModel.refreshStatus()
    }

    private fun launch(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: RuntimeException) {
        State.log(this, "Settings shortcut unavailable: ${intent.action} ${Diagnostics.exception(e)}")
        false
    }

    private fun openSettings() {
        launch(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun requestBattery() {
        if (Diagnostics.exempt(this)) {
            Toast.makeText(this, getString(R.string.toast_already_exempt), Toast.LENGTH_SHORT).show()
            return
        }
        if (!launch(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        ) {
            launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun xiaomiAutostart() {
        if (launch(
                Intent().setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            )
        ) return
        if (launch(
                Intent("miui.intent.action.OP_AUTO_START").setPackage("com.miui.securitycenter")
            )
        ) return
        openSettings()
    }

    private fun xiaomiBattery() {
        val intent = Intent()
            .setClassName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            )
            .putExtra("package_name", packageName)
            .putExtra("package_label", getString(R.string.app_name))
        if (!launch(intent)) openSettings()
    }

    private fun diagnosticAction(r: Diagnostics.Row): (() -> Unit)? = when (r.key) {
        "Precise location",
        "Background location",
        "Notifications",
        "App notifications permission",
        "Background restriction" -> if (r.color == Diagnostics.GOOD) null else ::openSettings
        "Location services" -> if (r.color == Diagnostics.GOOD) null else {
            { launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        }
        "Battery exemption" -> if (r.color == Diagnostics.GOOD) null else ::requestBattery
        "Private DNS setting", "Wi-Fi Private DNS" -> {
            { launch(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        }
        "VPN" -> {
            { launch(Intent(Settings.ACTION_VPN_SETTINGS)) }
        }
        "Wi-Fi radio", "Wi-Fi identity" -> {
            { launch(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }
        "Xiaomi background autostart" -> ::xiaomiAutostart
        "Xiaomi battery" -> ::xiaomiBattery
        else -> null
    }
}
