package ge.usltd.kavshiri.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ge.usltd.kavshiri.Diagnostics
import ge.usltd.kavshiri.R
import ge.usltd.kavshiri.ui.components.*
import ge.usltd.kavshiri.ui.screens.*
import ge.usltd.kavshiri.ui.theme.AutoConnectColors as C
import ge.usltd.kavshiri.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class Panel { SETTINGS, UPDATES }

private data class Page(val id: AppTab, val title: Int, val icon: ImageVector, val color: Color)

private val pages = listOf(
    Page(AppTab.STATUS, R.string.tab_status, Icons.Filled.Wifi, C.Blue),
    Page(AppTab.DIAGNOSTICS, R.string.tab_diagnostics, Icons.Filled.MonitorHeart, C.Green),
    Page(AppTab.LOGS, R.string.tab_logs, Icons.Filled.Terminal, C.Cyan),
    Page(AppTab.ADAPTERS, R.string.tab_adapters, Icons.Filled.Extension, C.Purple)
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
    state: MainUiState,
    onSelectTab: (AppTab) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onToggleBackgroundLogin: (Boolean) -> Unit,
    onToggleStartOnBoot: (Boolean) -> Unit,
    onToggleDiagnosticsFilter: () -> Unit,
    hasDiagnosticAction: (Diagnostics.Row) -> Boolean,
    onDiagnosticClick: (Diagnostics.Row) -> Unit,
    onCopyLogs: (String) -> Unit,
    onExportLogs: () -> Unit,
    onSnapshot: () -> Unit,
    onClearLogs: () -> Unit,
    onFollowChange: (Boolean) -> Unit,
    onOlderLogs: () -> Unit,
    onNewerLogs: () -> Unit,
    onLatestLogs: () -> Unit,
    onTogglePrereleases: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadOrInstall: () -> Unit
) {
    val importExtension = rememberImportExtension(state.status.extensions) { onSelectTab(AppTab.ADAPTERS) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    panel?.let { tab ->
        ModalBottomSheet(
            onDismissRequest = { panel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = C.Background,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        ) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (tab == Panel.SETTINGS) Icons.Filled.Tune else Icons.Filled.SystemUpdate,
                        null, Modifier.size(21.dp), C.Blue)
                    Spacer(Modifier.width(8.dp))
                    Text(if (tab == Panel.SETTINGS) "Settings" else "Updates",
                        Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { panel = null }) { Icon(Icons.Filled.Close, "Close") }
                }
                ge.usltd.kavshiri.ui.components.PanelDivider()
                Spacer(Modifier.height(8.dp))
                if (tab == Panel.SETTINGS) {
                    SettingsScreen(state.status, onToggleBackgroundLogin, onToggleStartOnBoot,
                        onOpenSettings, state.updates, onTogglePrereleases)
                } else {
                    UpdatesScreen(state.updates, onTogglePrereleases, onCheckUpdates, onDownloadOrInstall)
                }
            }
        }
    }
    if (state.activeTab != AppTab.STATUS) {
        BackHandler {
            onSelectTab(AppTab.STATUS)
        }
    }


    BoxWithConstraints(Modifier.fillMaxSize()
        .background(if (state.status.amoled) Color.Black else C.Background)
        .windowInsetsPadding(WindowInsets.safeDrawing)) {
        val narrow = maxWidth < 350.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
        val wide = maxWidth >= 840.dp && maxHeight >= 380.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) NavigationRail(containerColor = C.Background) {
                pages.forEach { page ->
                    NavigationRailItem(selected = state.activeTab == page.id,
                        onClick = { onSelectTab(page.id) },
                        icon = { Icon(page.icon, null, Modifier.size(21.dp), page.color) },
                        label = { Text(stringResource(page.title)) })
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxSize().padding(horizontal = 10.dp)) {
                    AppHeader(state, { panel = it }, { onSelectTab(AppTab.STATUS) }, onToggleAutoConnect, narrow)
                    HorizontalDivider(color = C.Line)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (state.activeTab) {
                            AppTab.STATUS -> StatusScreen(state, onSelectTab, onRetry, importExtension,
                                hasDiagnosticAction, onDiagnosticClick, wide)
                            AppTab.ADAPTERS -> AdapterScreen(state.status.extensions, importExtension)
                            AppTab.DIAGNOSTICS -> DiagnosticsScreen(state.diagnostics, onToggleDiagnosticsFilter,
                                hasDiagnosticAction, onDiagnosticClick)
                            AppTab.LOGS -> LogsScreen(state.logs, onCopyLogs, onExportLogs, onSnapshot,
                                onClearLogs, onFollowChange, onOlderLogs, onNewerLogs, onLatestLogs)
                        }
                    }
                    if (!wide && (state.activeTab != AppTab.STATUS || state.events.isEmpty())) {
                        HorizontalDivider(color = C.Line)
                        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            pages.forEach { page ->
                                val selected = page.id == state.activeTab
                                val label = stringResource(page.title)
                                Box(Modifier.weight(if (page.id == AppTab.ADAPTERS) 1.24f else 1f)
                                    .heightIn(min = 56.dp)
                                    .selectable(selected, role = Role.Tab) { onSelectTab(page.id) },
                                    contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(40.dp, 26.dp)
                                            .background(if (selected) C.tint(page.color) else Color.Transparent, RoundedCornerShape(6.dp)),
                                            contentAlignment = Alignment.Center) {
                                            Icon(page.icon, null, Modifier.size(20.dp), page.color)
                                        }
                                        Text(label, fontSize = 11.sp, lineHeight = 15.sp,
                                            color = if (selected) C.Ink else C.Muted, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Clock() {
    val clock by produceState(initialValue = LocalTime.now()) {
        while (true) {
            delay(1000L * (60 - value.second))
            value = LocalTime.now()
        }
    }
    Text(clock.format(DateTimeFormatter.ofPattern("HH:mm")), color = C.Blue,
        fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
}

@Composable
private fun AppHeader(
    state: MainUiState, open: (Panel) -> Unit, back: () -> Unit, toggle: (Boolean) -> Unit, narrow: Boolean
) {
    val home = state.activeTab == AppTab.STATUS
    val monitor = home && state.status.extensions.any { it.enabled }
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        if (home && !(monitor && narrow)) {
            val shape = RoundedCornerShape(7.dp)
            Box(Modifier.size(28.dp).background(C.tint(C.Blue), shape).border(1.dp, C.Blue, shape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Wifi, null, Modifier.size(20.dp), C.Blue)
            }
            Spacer(Modifier.width(7.dp))
        } else if (!home) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Blue) }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val small = maxWidth < 122.dp || narrow
            val large = maxWidth >= (if (home) 145.dp else 208.dp) && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.1f
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (home) "Kavshiri" else stringResource(pages.first { it.id == state.activeTab }.title),
                    color = C.Ink, fontWeight = FontWeight.Bold, fontSize = if (small) 14.sp else 16.sp,
                    lineHeight = 18.sp)
                if (large) Clock()
            }
        }
        if (monitor) {
            val enabled = state.status.enabled
            val color = when {
                state.status.statusTag == StatusTag.INACTIVE -> C.Red
                enabled -> C.Green
                else -> C.Blue
            }
            val shape = RoundedCornerShape(7.dp)
            Box(Modifier.heightIn(min = 48.dp).testTag("auto_connect_switch")
                .semantics { contentDescription = "Automatic sign-in" }
                .toggleable(enabled, role = Role.Switch, onValueChange = toggle),
                contentAlignment = Alignment.Center) {
                Row(Modifier.background(C.tint(color), shape).border(1.dp, color.copy(alpha = .4f), shape)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(if (enabled) Icons.Filled.PowerSettingsNew else Icons.Filled.PlayArrow, null, Modifier.size(17.dp), color)
                    Text(if (enabled) "Auto on" else "Start", color = color,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        val update = state.updates
        Tool(Icons.Filled.SystemUpdate, "Updates", when {
            update.isError -> C.Red
            update.busy -> C.Amber
            update.availableRelease != null -> C.Green
            else -> C.Blue
        }, Modifier.testTag("app_updates_button"), if (update.availableRelease == null) 0 else 1) {
            open(Panel.UPDATES)
        }
        Tool(Icons.Filled.Tune, "Settings", C.Ink, Modifier.testTag("app_settings_button")) {
            open(Panel.SETTINGS)
        }
    }
}
