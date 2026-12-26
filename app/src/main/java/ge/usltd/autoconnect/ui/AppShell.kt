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
import androidx.compose.material.icons.filled.Download

import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    if (state.activeTab != AppTab.STATUS) {
        BackHandler {
            onSelectTab(AppTab.STATUS)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                        state = state, onSelectTab = onSelectTab,
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TabContent(
                        onOpenSettings = onOpenSettings,
                        onSelectTab = onSelectTab,
                        state = state,
                        onToggleAutoConnect = onToggleAutoConnect,
                        onRetry = onRetry,
                        onToggleBackgroundLogin = onToggleBackgroundLogin,
                        onToggleStartOnBoot = onToggleStartOnBoot,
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
                        onTogglePrereleases = onTogglePrereleases,
                        onCheckUpdates = onCheckUpdates,
                        onDownloadOrInstall = onDownloadOrInstall,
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
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppHeader(state = state, onSelectTab = onSelectTab)
                CompactTabBar(
                    activeTab = state.activeTab,
                    onSelectTab = onSelectTab
                )
                TabContent(
                    onOpenSettings = onOpenSettings,
                    onSelectTab = onSelectTab,
                    state = state,
                    onToggleAutoConnect = onToggleAutoConnect,
                    onRetry = onRetry,
                    onToggleBackgroundLogin = onToggleBackgroundLogin,
                    onToggleStartOnBoot = onToggleStartOnBoot,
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
                    onTogglePrereleases = onTogglePrereleases,
                    onCheckUpdates = onCheckUpdates,
                    onDownloadOrInstall = onDownloadOrInstall,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AppHeader(
    state: MainUiState,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when (state.activeTab) {
                    AppTab.UPDATES -> "Updates"
                    AppTab.SETTINGS -> "Settings"
                    else -> state.updates.installedLabel
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(
            onClick = { onSelectTab(AppTab.UPDATES) },
            colors = IconButtonDefaults.iconButtonColors(containerColor = AutoConnectColors.Button),
            modifier = Modifier.testTag("app_updates_button")
        ) {
            val tint = when {
                state.updates.isError -> AutoConnectColors.Red
                state.updates.availableRelease != null -> AutoConnectColors.Green
                state.updates.busy -> AutoConnectColors.Amber
                else -> AutoConnectColors.Blue
            }
            Icon(Icons.Filled.Download, stringResource(R.string.tab_updates), Modifier.size(22.dp), tint)
        }
        IconButton(
            onClick = { onSelectTab(AppTab.SETTINGS) },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = AutoConnectColors.Button,
                contentColor = AutoConnectColors.Blue
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .testTag("app_settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.action_settings_desc),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun CompactTabBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = null,
                        tint = when (item.tab) {
                            AppTab.DIAGNOSTICS -> AutoConnectColors.Green
                            AppTab.LOGS -> AutoConnectColors.Amber
                            AppTab.ADAPTERS -> androidx.compose.ui.graphics.Color(0xFFC5A4FF)
                            else -> AutoConnectColors.Blue
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(item.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) AutoConnectColors.Blue else AutoConnectColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    onOpenSettings: () -> Unit,
    onSelectTab: (AppTab) -> Unit,
    state: MainUiState,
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
    onDownloadOrInstall: () -> Unit,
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
                onToggleAutoConnect = onToggleAutoConnect,
                onRetry = onRetry,
                onAdapters = { onSelectTab(AppTab.ADAPTERS) }
            )
            AppTab.ADAPTERS -> AdapterScreen()
            AppTab.SETTINGS -> SettingsScreen(
                state.status, onToggleBackgroundLogin, onToggleStartOnBoot, onOpenSettings,
                state.updates, onTogglePrereleases
            )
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
            AppTab.UPDATES -> UpdatesScreen(
                state = state.updates,
                onTogglePrereleases = onTogglePrereleases,
                onCheckUpdates = onCheckUpdates,
                onDownloadOrInstall = onDownloadOrInstall
            )
        }
    }
}
