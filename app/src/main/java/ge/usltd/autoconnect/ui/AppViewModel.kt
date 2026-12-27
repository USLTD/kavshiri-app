package ge.usltd.autoconnect.ui

import android.app.Application
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import ge.usltd.autoconnect.Diagnostics
import ge.usltd.autoconnect.AdapterEntry
import ge.usltd.autoconnect.Adapters
import ge.usltd.autoconnect.MonitorService
import ge.usltd.autoconnect.State
import ge.usltd.autoconnect.Updater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

enum class AppTab(val index: Int) {
    STATUS(0),
    DIAGNOSTICS(1),
    LOGS(2),
    ADAPTERS(3)
}

enum class StatusTag(val label: String) {
    IDLE("IDLE"),
    ONLINE("ONLINE"),
    VERIFYING("VERIFYING"),
    WORKING("WORKING"),
    SIGN_IN("SIGN IN"),
    RETRY("RETRY"),
    INACTIVE("INACTIVE"),
    WAITING("WAITING")
}

data class StatusUiState(
    val enabled: Boolean = false,
    val backgroundLogin: Boolean = true,
    val startOnBoot: Boolean = false,
    val amoled: Boolean = true,
    val density: Int = 0,
    val wifi: WifiSnapshot = WifiSnapshot(),
    val extensions: List<AdapterEntry> = emptyList(),
    val retrySeconds: Long = 0L,
    val statusText: String = "Disabled",
    val statusTag: StatusTag = StatusTag.IDLE,
    val canRetry: Boolean = false
)

data class DiagnosticsUiState(
    val showAll: Boolean = false,
    val rows: List<Diagnostics.Row> = emptyList(),
    val wifiConnected: Boolean = false,
    val error: Boolean = false
)

data class LogsUiState(
    val text: String = "",
    val follow: Boolean = true,
    val isHistory: Boolean = false,
    val hasOlder: Boolean = false,
    val hasNewer: Boolean = false
)

data class UpdatesUiState(
    val installedLabel: String = "",
    val includePrereleases: Boolean = true,
    val message: String = "Ready to check for updates",
    val isError: Boolean = false,
    val busy: Boolean = false,
    val progressPercent: Int? = null,
    val availableRelease: Updater.Release? = null,
    val verifiedFile: File? = null
)

data class MainUiState(
    val events: List<MonitorEvent> = emptyList(),
    val activeTab: AppTab = AppTab.STATUS,
    val status: StatusUiState = StatusUiState(),
    val diagnostics: DiagnosticsUiState = DiagnosticsUiState(),
    val logs: LogsUiState = LogsUiState(),
    val updates: UpdatesUiState = UpdatesUiState()
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val observation = WifiObservation(context) { refreshStatus() }
    fun observeWifi() = observation.start()
    fun stopObservingWifi() = observation.stop()

    private val prefs: SharedPreferences = State.prefs(context)
    val updater: Updater = Updater(context)

    private val _uiState = MutableStateFlow(
        MainUiState(
            updates = UpdatesUiState(
                installedLabel = updater.installedLabel(),
                includePrereleases = prefs.getBoolean("updatePrereleases", true)
            )
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var feedRevision = Long.MIN_VALUE

    private fun refreshFeed() {
        val revision = prefs.getLong("logRevision", 0L)
        if (revision == feedRevision) return
        feedRevision = revision
        val events = recentEvents(State.tail(context))
        _uiState.update { it.copy(events = events) }
    }

    private var renderedRevision: Long = Long.MIN_VALUE
    private var history: String? = null
    private var historyStart = 0
    private var historyEnd = 0

    init {
        prefs.edit().remove("success").remove("fail").remove("last").apply()
        Adapters.reconcile(context)
        refreshStatus()
        refreshDiagnostics()
        updateLiveLog(force = true)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
        refreshStatus()
        if (tab == AppTab.DIAGNOSTICS || tab == AppTab.STATUS) {
            refreshDiagnostics()
        } else if (tab == AppTab.LOGS && _uiState.value.logs.follow) {
            updateLiveLog(force = false)
        }
    }

    fun refreshStatus() {
        if (_uiState.value.activeTab == AppTab.STATUS) refreshFeed()
        val extensions = Adapters.entries(context)
        val desired = prefs.getBoolean("enabled", false) && extensions.any { it.enabled }
        val background = prefs.getBoolean("backgroundLogin", true)
        val boot = prefs.getBoolean("boot", false)
        val saved = prefs.getString("status", "Starting monitor…") ?: "Starting monitor…"
        val fineAndLocation = State.fine(context) && State.location(context)

        val st = when {
            !desired -> if (saved == "Android blocked service start") saved else "Disabled"
            !fineAndLocation -> "Location permission/settings required"
            MonitorService.alive -> saved
            saved.startsWith("Starting") -> "Starting monitor…"
            else -> "Monitor stopped — tap Retry"
        }

        val canRetry = desired && fineAndLocation && (
            st.contains("cooldown") ||
                st.contains("validation pending") ||
                st.startsWith("Captive portal") ||
                st.startsWith("Monitor stopped")
            )

        val tag = when {
            st.startsWith("Connected — waiting") || st.contains("validation pending") -> StatusTag.VERIFYING
            st.startsWith("Connected") -> StatusTag.ONLINE
            st.startsWith("Verifying") -> StatusTag.VERIFYING
            st.startsWith("Authenticating") || st.startsWith("Fast login") || st.startsWith("Starting") -> StatusTag.WORKING
            st.startsWith("Captive portal") -> StatusTag.SIGN_IN
            st.contains("cooldown") -> StatusTag.RETRY
            st.contains("required") || st.startsWith("Android blocked") || st.startsWith("Monitor stopped") -> StatusTag.INACTIVE
            desired -> StatusTag.WAITING
            else -> StatusTag.IDLE
        }

        val wifi = observation.snapshot(fineAndLocation)
        _uiState.update {
            it.copy(
                status = StatusUiState(
                    enabled = desired,
                    backgroundLogin = background,
                    startOnBoot = boot,
                    amoled = prefs.getBoolean("amoled", true),
                    density = prefs.getInt("rowDensity", 0).coerceIn(0, 2),
                    wifi = wifi,
                    extensions = extensions,
                    retrySeconds = if (tag == StatusTag.RETRY) MonitorService.retrySeconds() else 0L,
                    statusText = st,
                    statusTag = tag,
                    canRetry = canRetry
                )
            )
        }
    }


    fun setBackgroundLogin(enabled: Boolean) {
        prefs.edit().putBoolean("backgroundLogin", enabled).apply()
        refreshStatus()
    }

    fun setStartOnBoot(enabled: Boolean) {
        prefs.edit().putBoolean("boot", enabled).apply()
        refreshStatus()
        refreshDiagnostics()
    }

    fun setAutoConnectDisabled() {
        prefs.edit().putBoolean("enabled", false).putString("status", "Disabled").apply()
        refreshStatus()
    }

    fun setAutoConnectStarting() {
        val editor = prefs.edit().putBoolean("enabled", true)
        if (!MonitorService.alive) editor.putString("status", "Starting monitor…")
        editor.apply()
        refreshStatus()
    }

    fun setServiceStartBlocked() {
        prefs.edit()
            .putBoolean("enabled", false)
            .putString("status", "Android blocked service start")
            .apply()
        refreshStatus()
    }

    fun toggleDiagnosticsFilter() {
        _uiState.update {
            it.copy(diagnostics = it.diagnostics.copy(showAll = !it.diagnostics.showAll))
        }
        refreshDiagnostics()
    }

    fun refreshDiagnostics() {
        try {
            val allRows = Diagnostics.rows(context)
            val wifiConnected = allRows
                .firstOrNull { it.key == "Wi-Fi identity" }
                ?.let { it.value != "Not connected" } == true
            val showAll = _uiState.value.diagnostics.showAll
            val bootEnabled = prefs.getBoolean("boot", false)
            val filtered = allRows.filter { row ->
                showDiagnostic(row, wifiConnected, showAll, bootEnabled)
            }
            _uiState.update {
                it.copy(
                    diagnostics = it.diagnostics.copy(
                        rows = filtered,
                        wifiConnected = wifiConnected,
                        error = false
                    )
                )
            }
        } catch (_: RuntimeException) {
            _uiState.update {
                it.copy(
                    diagnostics = it.diagnostics.copy(
                        rows = emptyList(),
                        error = true
                    )
                )
            }
        }
    }

    private fun showDiagnostic(
        r: Diagnostics.Row,
        wifiConnected: Boolean,
        allDiagnostics: Boolean,
        bootEnabled: Boolean
    ): Boolean {
        if (allDiagnostics) return true
        return when (r.key) {
            "Background location" -> bootEnabled
            "App notifications permission" -> r.color != Diagnostics.GOOD
            "Wi-Fi validation" -> wifiConnected
            "Wi-Fi Private DNS", "Wi-Fi proxy" -> wifiConnected && r.color != Diagnostics.GOOD
            "Process binding" -> r.value != "System default"
            "Battery saver", "Device idle / Doze", "Data Saver", "VPN" ->
                r.color == Diagnostics.WARN || r.color == Diagnostics.BAD
            "Private DNS setting" -> r.color == Diagnostics.WARN
            "Airplane mode" -> r.value == "On"
            "Wi-Fi radio" -> r.value == "Off"
            "Cellular network", "WebView" -> false
            else -> true
        }
    }

    fun updateLiveLog(force: Boolean) {
        if (!_uiState.value.logs.follow && !force) return
        val revision = prefs.getLong("logRevision", 0L)
        if (!force && revision == renderedRevision) return
        renderedRevision = revision
        val next = State.tail(context)
        val hasOlder = State.hasOlder(context)
        _uiState.update {
            it.copy(
                logs = LogsUiState(
                    text = next,
                    follow = true,
                    isHistory = false,
                    hasOlder = hasOlder,
                    hasNewer = false
                )
            )
        }
    }

    fun setFollow(follow: Boolean) {
        if (follow) {
            history = null
            renderedRevision = Long.MIN_VALUE
            updateLiveLog(force = true)
        } else {
            val logs = _uiState.value.logs
            val hasOlder = if (history == null) State.hasOlder(context) else historyStart > 0
            val hasNewer = history != null && historyEnd < (history?.length ?: 0)
            _uiState.update {
                it.copy(
                    logs = logs.copy(
                        follow = false,
                        hasOlder = hasOlder,
                        hasNewer = hasNewer
                    )
                )
            }
        }
    }

    fun olderLogPage() {
        val currentText = _uiState.value.logs.text
        if (history == null) {
            val full = State.full(context)
            history = full
            val offset = if (currentText.isEmpty()) -1 else full.lastIndexOf(currentText)
            historyEnd = if (offset < 0) full.length else offset + currentText.length
            historyStart = if (offset < 0) (historyEnd - PAGE_CHARS).coerceAtLeast(0) else offset
            if (offset < 0 && historyStart > 0) {
                val nl = full.indexOf('\n', historyStart)
                if (nl >= 0) historyStart = nl + 1
            }
        }
        val full = history ?: return
        if (historyStart > 0) {
            historyEnd = historyStart
            historyStart = (historyEnd - PAGE_CHARS).coerceAtLeast(0)
            if (historyStart > 0) {
                val nl = full.indexOf('\n', historyStart)
                if (nl in 0 until (historyEnd - 1)) historyStart = nl + 1
            }
        }
        renderHistory()
    }

    fun newerLogPage() {
        val full = history ?: return
        if (historyEnd >= full.length) return
        historyStart = historyEnd
        historyEnd = (historyStart + PAGE_CHARS).coerceAtMost(full.length)
        if (historyEnd < full.length) {
            val nl = full.lastIndexOf('\n', historyEnd - 1)
            if (nl >= historyStart) historyEnd = nl + 1
        }
        renderHistory()
    }

    private fun renderHistory() {
        val full = history ?: return
        val slice = full.substring(historyStart, historyEnd)
        _uiState.update {
            it.copy(
                logs = LogsUiState(
                    text = slice,
                    follow = false,
                    isHistory = true,
                    hasOlder = historyStart > 0,
                    hasNewer = historyEnd < full.length
                )
            )
        }
    }

    fun clearLogs() {
        State.clear(context)
        history = null
        renderedRevision = Long.MIN_VALUE
        updateLiveLog(force = true)
    }

    fun recordSnapshot() {
        Diagnostics.snapshot(context, "Manual snapshot")
        if (_uiState.value.logs.follow) {
            updateLiveLog(force = true)
        }
    }

    fun setIncludePrereleases(include: Boolean) {
        prefs.edit().putBoolean("updatePrereleases", include).apply()
        _uiState.update {
            it.copy(
                updates = it.updates.copy(
                    includePrereleases = include,
                    availableRelease = null,
                    verifiedFile = null,
                    message = "Ready to check for updates",
                    isError = false,
                    busy = false,
                    progressPercent = null
                )
            )
        }
    }

    fun checkForUpdates() {
        val current = _uiState.value.updates
        if (current.busy) return
        _uiState.update {
            it.copy(
                updates = current.copy(
                    availableRelease = null,
                    verifiedFile = null,
                    message = "Checking GitHub Releases…",
                    isError = false,
                    busy = true,
                    progressPercent = null
                )
            )
        }
        updater.check(current.includePrereleases) { release, error ->
            if (error != null) {
                _uiState.update {
                    it.copy(
                        updates = it.updates.copy(
                            message = "Error: $error",
                            isError = true,
                            busy = false,
                            progressPercent = null
                        )
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        updates = it.updates.copy(
                            availableRelease = release,
                            message = if (release == null) "You are up to date" else "Update available",
                            isError = false,
                            busy = false,
                            progressPercent = null
                        )
                    )
                }
            }
        }
    }

    fun downloadUpdate() {
        val current = _uiState.value.updates
        val release = current.availableRelease ?: return
        if (current.busy) return
        _uiState.update {
            it.copy(
                updates = current.copy(
                    message = "Downloading update…",
                    isError = false,
                    busy = true,
                    progressPercent = 0
                )
            )
        }
        updater.download(
            release = release,
            progress = { percent ->
                _uiState.update {
                    it.copy(
                        updates = it.updates.copy(
                            message = "Downloading update · $percent%",
                            progressPercent = percent
                        )
                    )
                }
            },
            callback = { file, error ->
                if (error != null) {
                    _uiState.update {
                        it.copy(
                            updates = it.updates.copy(
                                message = "Error: $error",
                                isError = true,
                                busy = false,
                                progressPercent = null
                            )
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            updates = it.updates.copy(
                                verifiedFile = file,
                                message = "Verified — ready to install",
                                isError = false,
                                busy = false,
                                progressPercent = null
                            )
                        )
                    }
                }
            }
        )
    }

    fun setUpdateMessage(message: String, isError: Boolean = false) {
        _uiState.update {
            it.copy(
                updates = it.updates.copy(
                    message = message,
                    isError = isError
                )
            )
        }
    }

    override fun onCleared() {
        observation.stop()
        updater.close()
        super.onCleared()
    }

    companion object {
        private const val PAGE_CHARS = 48_000
    }
}
