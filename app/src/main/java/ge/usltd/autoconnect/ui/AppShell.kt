package ge.usltd.autoconnect.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.filled.Extension
import ge.usltd.autoconnect.ui.screens.AdapterScreen
import ge.usltd.autoconnect.ui.screens.SettingsScreen
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.ui.unit.sp
import ge.usltd.autoconnect.ui.components.StatusBadge
import ge.usltd.autoconnect.ui.screens.indicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ge.usltd.autoconnect.Diagnostics
import ge.usltd.autoconnect.R
import ge.usltd.autoconnect.ui.screens.DiagnosticsScreen
import ge.usltd.autoconnect.ui.screens.LogsScreen
import ge.usltd.autoconnect.ui.screens.StatusScreen
import ge.usltd.autoconnect.ui.screens.UpdatesScreen
import ge.usltd.autoconnect.ui.theme.AutoConnectColors

private enum class Panel { SETTINGS, UPDATES }

private data class TabItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val APP_TABS = listOf(
    TabItem(AppTab.STATUS, R.string.tab_status, Icons.Filled.Wifi, Icons.Outlined.Wifi, "tab_status"),
    TabItem(AppTab.DIAGNOSTICS, R.string.tab_diagnostics, Icons.Filled.MonitorHeart, Icons.Outlined.MonitorHeart, "tab_diagnostics"),
    TabItem(AppTab.LOGS, R.string.tab_logs, Icons.Filled.Terminal, Icons.Outlined.Terminal, "tab_logs"),
    TabItem(AppTab.ADAPTERS, R.string.tab_adapters, Icons.Filled.Extension, Icons.Outlined.Extension, "tab_adapters")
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
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    panel?.let { tab ->
        ModalBottomSheet(
            onDismissRequest = { panel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AutoConnectColors.Background,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        ) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (tab == Panel.SETTINGS) Icons.Filled.Tune else Icons.Filled.SystemUpdate,
                        null, Modifier.size(21.dp), AutoConnectColors.Blue)
                    Spacer(Modifier.width(8.dp))
                    Text(if (tab == Panel.SETTINGS) "Settings" else "Updates",
                        Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { panel = null }) { Icon(Icons.Filled.Close, "Close") }
                }
                ge.usltd.autoconnect.ui.components.PanelDivider()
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (state.status.amoled) androidx.compose.ui.graphics.Color.Black else AutoConnectColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isExpanded = maxWidth >= 840.dp

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AutoConnectColors.Blue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = null,
                            tint = AutoConnectColors.Background,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    APP_TABS.forEach { item ->
                        val selected = state.activeTab == item.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTab(item.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelRes),
                                    maxLines = 1
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = AutoConnectColors.Blue,
                                selectedTextColor = AutoConnectColors.Blue,
                                indicatorColor = AutoConnectColors.Button,
                                unselectedIconColor = AutoConnectColors.Muted,
                                unselectedTextColor = AutoConnectColors.Muted
                            ),
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppHeader(
                        state = state, onSelectTab = { panel = it },
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TabContent(
                        onSelectTab = onSelectTab,
                        state = state,
                        onToggleAutoConnect = onToggleAutoConnect,
                        onRetry = onRetry,
                        onToggleDiagnosticsFilter = onToggleDiagnosticsFilter,
                        hasDiagnosticAction = hasDiagnosticAction,
                        onDiagnosticClick = onDiagnosticClick,
                        onCopyLogs = onCopyLogs,
                        onExportLogs = onExportLogs,
                        onSnapshot = onSnapshot,
                        onClearLogs = onClearLogs,
                        onFollowChange = onFollowChange,
                        onOlderLogs = onOlderLogs,
                        onNewerLogs = onNewerLogs,
                        onLatestLogs = onLatestLogs,
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 720.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                AppHeader(state = state, onSelectTab = { panel = it })
                if (state.activeTab != AppTab.STATUS) CompactTabBar(
                    activeTab = state.activeTab,
                    onSelectTab = onSelectTab
                )
                TabContent(
                    onSelectTab = onSelectTab,
                    state = state,
                    onToggleAutoConnect = onToggleAutoConnect,
                    onRetry = onRetry,
                    onToggleDiagnosticsFilter = onToggleDiagnosticsFilter,
                    hasDiagnosticAction = hasDiagnosticAction,
                    onDiagnosticClick = onDiagnosticClick,
                    onCopyLogs = onCopyLogs,
                    onExportLogs = onExportLogs,
                    onSnapshot = onSnapshot,
                    onClearLogs = onClearLogs,
                    onFollowChange = onFollowChange,
                    onOlderLogs = onOlderLogs,
                    onNewerLogs = onNewerLogs,
                    onLatestLogs = onLatestLogs,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AppHeader(
    state: MainUiState, onSelectTab: (Panel) -> Unit, modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Wifi, null, Modifier.size(23.dp), AutoConnectColors.Blue)
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text("Wi-Fi AutoConnector", color = AutoConnectColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                maxLines = 2, lineHeight = 17.sp, overflow = TextOverflow.Ellipsis)
            Text(state.updates.installedLabel, style = MaterialTheme.typography.labelSmall,
                color = AutoConnectColors.Blue, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val (symbol, tint) = state.status.statusTag.indicator()
        StatusBadge(state.status.statusTag.label, tint, icon = symbol)
        val update = state.updates
        IconButton(onClick = { onSelectTab(Panel.UPDATES) },
            modifier = Modifier.testTag("app_updates_button")) {
            Icon(Icons.Filled.SystemUpdate, if (update.availableRelease != null) "Update available" else "Updates",
                Modifier.size(22.dp), when {
                    update.isError -> AutoConnectColors.Red
                    update.busy -> AutoConnectColors.Amber
                    update.availableRelease != null -> AutoConnectColors.Green
                    else -> AutoConnectColors.Blue
                })
        }
        IconButton(onClick = { onSelectTab(Panel.SETTINGS) },
            modifier = Modifier.testTag("app_settings_button")) {
            Icon(Icons.Filled.Tune, "Settings", Modifier.size(22.dp), AutoConnectColors.Ink)
        }
    }
}

@Composable
internal fun CompactTabBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val inline = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 390 && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.05f
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        APP_TABS.forEach { item ->
            val selected = activeTab == item.tab
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectTab(item.tab) }
                    .testTag(item.testTag),
                shape = RoundedCornerShape(8.dp),
                color = if (selected) AutoConnectColors.Button else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) AutoConnectColors.Blue else AutoConnectColors.Line
                )
            ) {
                val tint = when (item.tab) {
                    AppTab.DIAGNOSTICS -> AutoConnectColors.Green
                    AppTab.LOGS -> AutoConnectColors.Amber
                    AppTab.ADAPTERS -> AutoConnectColors.Purple
                    else -> AutoConnectColors.Blue
                }
                val glyph: @Composable () -> Unit = {
                    Icon(if (selected) item.selectedIcon else item.unselectedIcon,
                        null, Modifier.size(16.dp), tint)
                }
                val label: @Composable () -> Unit = {
                    Text(stringResource(item.labelRes), fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) AutoConnectColors.Ink else AutoConnectColors.Muted)
                }
                if (inline) Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    glyph()
                    Spacer(Modifier.width(4.dp))
                    label()
                } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    glyph()
                    label()
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    onSelectTab: (AppTab) -> Unit,
    state: MainUiState,
    onToggleAutoConnect: (Boolean) -> Unit,
    onRetry: () -> Unit,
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
    modifier: Modifier = Modifier
) {
    Crossfade(
        targetState = state.activeTab,
        label = "tab_crossfade",
        modifier = modifier.fillMaxWidth()
    ) { tab ->
        when (tab) {
            AppTab.STATUS -> StatusScreen(
                state = state.status,
                events = state.events,
                onSelectTab = onSelectTab,
                onLogs = { onSelectTab(AppTab.LOGS) },
                onChecks = { onSelectTab(AppTab.DIAGNOSTICS) },
                onToggleAutoConnect = onToggleAutoConnect,
                onRetry = onRetry,
                onAdapters = { onSelectTab(AppTab.ADAPTERS) }
            )
            AppTab.ADAPTERS -> AdapterScreen()
            AppTab.DIAGNOSTICS -> DiagnosticsScreen(
                state = state.diagnostics,
                onToggleFilter = onToggleDiagnosticsFilter,
                hasAction = hasDiagnosticAction,
                onRowClick = onDiagnosticClick
            )
            AppTab.LOGS -> LogsScreen(
                state = state.logs,
                onCopy = onCopyLogs,
                onExport = onExportLogs,
                onSnapshot = onSnapshot,
                onClear = onClearLogs,
                onFollowChange = onFollowChange,
                onOlder = onOlderLogs,
                onNewer = onNewerLogs,
                onLatest = onLatestLogs
            )
        }
    }
}
