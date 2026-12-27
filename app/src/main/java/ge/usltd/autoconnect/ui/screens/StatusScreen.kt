package ge.usltd.autoconnect.ui.screens

import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ge.usltd.autoconnect.Adapters
import ge.usltd.autoconnect.ui.*
import ge.usltd.autoconnect.ui.components.*
import ge.usltd.autoconnect.ui.theme.AutoConnectColors as C
import ge.usltd.autoconnect.ui.theme.JetBrainsMonoFontFamily

fun StatusTag.indicator(): Pair<ImageVector, Color> = when (this) {
    StatusTag.ONLINE -> Icons.Filled.Verified to C.Green
    StatusTag.VERIFYING -> Icons.Filled.NetworkCheck to C.Cyan
    StatusTag.WORKING -> Icons.Filled.Sync to C.Blue
    StatusTag.SIGN_IN -> Icons.Filled.LockOpen to C.Amber
    StatusTag.RETRY -> Icons.Filled.Timer to C.Amber
    StatusTag.INACTIVE -> Icons.Filled.Warning to C.Red
    StatusTag.WAITING -> Icons.Filled.Wifi to C.Cyan
    StatusTag.IDLE -> Icons.Filled.PauseCircle to C.Muted
}

@Composable
fun StatusScreen(
    state: StatusUiState,
    onSelectTab: (AppTab) -> Unit,
    events: List<MonitorEvent>,
    onToggleAutoConnect: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onAdapters: () -> Unit,
    onLogs: () -> Unit,
    onChecks: () -> Unit
) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val entries = remember(revision) { Adapters.entries(context).filter { it.enabled } }
    val active = entries.firstOrNull { it.adapter.displayName() == state.network }
    val entry = active ?: entries.singleOrNull()
    val scope = rememberCoroutineScope()
    val compact = LocalConfiguration.current.screenWidthDp < 840
    var query by rememberSaveable { mutableStateOf("") }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val shown = events.filter { it.title.contains(query, true) || it.time.contains(query) || it.type.name.contains(query, true) }
    val (symbol, tint) = state.statusTag.indicator()
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = listState) {
            item {
                if (state.enabled) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onChecks),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Filled.Wifi, null, Modifier.size(20.dp), C.Blue)
                        Text(state.network ?: if (state.statusTag == StatusTag.INACTIVE) "Monitor unavailable" else "No matching Wi-Fi",
                            Modifier.weight(1f), color = C.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (active != null) StatusBadge("OPEN", C.Cyan, icon = Icons.Filled.LockOpen)
                        Icon(Icons.Filled.Info, "Network checks", Modifier.size(18.dp), C.Muted)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.frequency?.let { StatusBadge("$it MHz", C.Blue, icon = Icons.Filled.CellTower) }
                        state.signal?.let { StatusBadge("$it dBm", if (it < -75) C.Amber else C.Green, icon = Icons.Filled.SignalWifi4Bar) }
                        state.speed?.let { StatusBadge("$it Mbps", C.Cyan, icon = Icons.Filled.Speed) }
                        state.address?.let { StatusBadge(it, C.Muted, icon = Icons.Filled.Lan) }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(true, false).forEach { on ->
                        val selected = state.enabled == on
                        val color = if (selected) C.Blue else C.Muted
                        Surface(
                            onClick = { if (!selected) onToggleAutoConnect(on) },
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag(if (on) "auto_connect_switch" else "pause_monitor"),
                            shape = RoundedCornerShape(7.dp),
                            color = if (selected) Color(0xFF003256) else Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) C.Blue else C.Line)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(if (on) Icons.Filled.PowerSettingsNew else Icons.Filled.PauseCircle,
                                    null, Modifier.size(17.dp), color)
                                Spacer(Modifier.width(6.dp))
                                Text(if (on) "Auto on" else "Paused", color = if (selected) C.Ink else C.Muted,
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).clickable(onClick = onAdapters),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Filled.Extension, null, Modifier.size(18.dp), C.Purple)
                    Text(entry?.adapter?.displayName() ?: "Adapters", Modifier.weight(1f), color = C.Ink, fontSize = 14.sp)
                    if (entry == null) StatusBadge("${entries.size} enabled", C.Purple)
                    else SourceBadge(entry.adapter.privateExtension)
                    Icon(Icons.Filled.ChevronRight, "Manage adapters", Modifier.size(18.dp), C.Muted)
                }
                if (entry != null) ModePicker(entry) {
                    Adapters.save(context, entry.copy(mode = it))
                    revision++
                }
                if (state.enabled || state.statusTag == StatusTag.INACTIVE) {
                    Surface(shape = RoundedCornerShape(8.dp), color = C.Surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, C.Line)) {
                        Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(state.statusText, Modifier.weight(1f).testTag("status_message"), color = C.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Icon(symbol, null, Modifier.size(18.dp), tint)
                            }
                            if (state.enabled && state.network != null) {
                                val stage = when (state.statusTag) {
                                    StatusTag.ONLINE -> 4
                                    StatusTag.VERIFYING -> 3
                                    StatusTag.WORKING -> 2
                                    StatusTag.SIGN_IN -> 1
                                    else -> 0
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("Wi-Fi", "Portal", "Sign-in", "Verify", "Online").forEachIndexed { i, name ->
                                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(Modifier.fillMaxWidth().height(5.dp).background(
                                                when {
                                                    i == stage -> tint
                                                    i == 0 -> C.Green
                                                    else -> C.Line
                                                }, RoundedCornerShape(2.dp)))
                                            Text(name, fontSize = 11.sp, color = if (i == stage) tint else C.Muted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
            }
            if (compact) stickyHeader {
                Box(Modifier.background(if (state.amoled) Color.Black else C.Background).padding(vertical = 3.dp)) {
                    CompactTabBar(AppTab.STATUS, onSelectTab)
                }
            }
            if (shown.isEmpty()) item {
                Text(if (query.isEmpty()) "No recent activity" else "No matching events",
                    Modifier.padding(vertical = 14.dp), color = C.Muted)
            }
            items(shown) { event -> ActivityRow(event, state.density, onLogs) }
        }
        PanelDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, {
                query = it
                scope.launch { listState.scrollToItem(if (compact && it.isNotEmpty()) 1 else 0) }
            }, Modifier.weight(1f), singleLine = true,
                shape = RoundedCornerShape(8.dp),
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = C.Blue) },
                placeholder = { Text("Search activity", fontSize = 13.sp, color = C.Muted, maxLines = 1) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = C.Ink, unfocusedTextColor = C.Ink,
                    unfocusedContainerColor = C.Surface, unfocusedBorderColor = C.Line),
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear search") }
                }))
            if (state.canRetry) IconButton(onClick = onRetry, modifier = Modifier.testTag("retry_button")) {
                Icon(Icons.Filled.Refresh, "Retry", tint = C.Blue)
            }
            IconButton(onClick = onLogs) { Icon(Icons.Filled.History, "Full logs", tint = C.Amber) }
            IconButton(onClick = onAdapters) { Icon(Icons.Filled.Extension, "Adapters", tint = C.Purple) }
        }
    }
}

@Composable
private fun ActivityRow(event: MonitorEvent, density: Int, open: () -> Unit) {
    val (icon, color) = when (event.type) {
        EventType.ONLINE -> Icons.Filled.Verified to C.Green
        EventType.VERIFY -> Icons.Filled.NetworkCheck to C.Cyan
        EventType.PORTAL -> Icons.Filled.Public to C.Amber
        EventType.AUTH -> Icons.Filled.LockOpen to C.Blue
        EventType.WIFI -> Icons.Filled.Wifi to C.Cyan
        EventType.WARNING -> Icons.Filled.Warning to C.Amber
        EventType.ERROR -> Icons.Filled.ErrorOutline to C.Red
        EventType.MONITOR -> Icons.Filled.MonitorHeart to C.Purple
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 48.dp).padding(vertical = (5 + 4 * density).dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(3.dp, 38.dp).background(color, RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f)) {
            Text(event.time, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = color)
            Text(event.title, color = C.Ink, fontSize = 13.sp, lineHeight = 17.sp)
        }
        StatusBadge(event.type.name, color, icon = icon)
    }
    PanelDivider()
}
