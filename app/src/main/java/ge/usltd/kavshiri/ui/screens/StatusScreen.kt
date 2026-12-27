package ge.usltd.kavshiri.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ge.usltd.kavshiri.Adapters
import ge.usltd.kavshiri.Diagnostics
import ge.usltd.kavshiri.ui.*
import ge.usltd.kavshiri.ui.components.*
import ge.usltd.kavshiri.ui.theme.AutoConnectColors as C
import ge.usltd.kavshiri.ui.theme.JetBrainsMonoFontFamily
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class Mark(val label: String, val icon: ImageVector, val color: Color)

private fun InternetState.mark() = when (this) {
    InternetState.OFF -> Mark("Wi-Fi off", Icons.Filled.WifiOff, C.Amber)
    InternetState.DISCONNECTED -> Mark("Offline", Icons.Filled.WifiOff, C.Muted)
    InternetState.PENDING -> Mark("Checking", Icons.Filled.Sync, C.Cyan)
    InternetState.CAPTIVE -> Mark("Sign in", Icons.Filled.LockOpen, C.Amber)
    InternetState.VALIDATED -> Mark("Online", Icons.Filled.Verified, C.Green)
    InternetState.UNKNOWN -> Mark("Unknown", Icons.Filled.Info, C.Muted)
}

private fun EventType.mark() = when (this) {
    EventType.ONLINE -> Mark("Verified", Icons.Filled.Verified, C.Green)
    EventType.VERIFY -> Mark("Check", Icons.Filled.NetworkCheck, C.Cyan)
    EventType.PORTAL -> Mark("Portal", Icons.Filled.Public, C.Amber)
    EventType.AUTH -> Mark("Sign-in", Icons.Filled.LockOpen, C.Blue)
    EventType.WIFI -> Mark("Wi-Fi", Icons.Filled.Wifi, C.Cyan)
    EventType.WARNING -> Mark("Warning", Icons.Filled.Warning, C.Amber)
    EventType.ERROR -> Mark("Failed", Icons.Filled.ErrorOutline, C.Red)
    EventType.MONITOR -> Mark("Monitor", Icons.Filled.MonitorHeart, C.Purple)
}

private enum class Filter(val title: String, val icon: ImageVector, val color: Color) {
    ALL("All", Icons.Filled.History, C.Blue),
    NETWORK("Wi-Fi", Icons.Filled.Wifi, C.Cyan),
    ACCESS("Sign-in", Icons.Filled.LockOpen, C.Green),
    ISSUES("Issues", Icons.Filled.Warning, C.Amber);

    fun accepts(type: EventType) = when (this) {
        ALL -> true
        NETWORK -> type == EventType.WIFI || type == EventType.MONITOR
        ACCESS -> type == EventType.AUTH || type == EventType.PORTAL || type == EventType.VERIFY || type == EventType.ONLINE
        ISSUES -> type == EventType.ERROR || type == EventType.WARNING
    }
}

@Composable
private fun NetworkSummary(wifi: WifiSnapshot, open: () -> Unit) {
    val mark = wifi.internet.mark()
    val name = wifi.name ?: when (wifi.internet) {
        InternetState.DISCONNECTED -> "No Wi-Fi connection"
        InternetState.OFF -> "Wi-Fi"
        InternetState.UNKNOWN -> "Wi-Fi status"
        else -> "Wi-Fi connected"
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = open).padding(bottom = 5.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(if (wifi.open == false) Icons.Filled.WifiLock else Icons.Filled.Wifi,
                null, Modifier.size(21.dp), C.Blue)
            Text(name, Modifier.weight(1f), color = C.Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            StatusBadge(mark.label, mark.color, icon = mark.icon)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Wi-Fi settings", Modifier.size(18.dp), C.Muted)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 332.dp
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                wifi.frequency?.let {
                    val band = when (it) {
                        in 2400..2500 -> "2.4 GHz"
                        in 4900..5924 -> "5 GHz"
                        in 5925..7125 -> "6 GHz"
                        else -> "$it MHz"
                    }
                    Metric(Icons.Filled.CellTower, band, C.Cyan, compact)
                }
                wifi.signal?.let {
                    Metric(Icons.Filled.SignalWifi4Bar, "$it dBm", if (it < -75) C.Amber else C.Green, compact)
                }
                wifi.speed?.let { Metric(Icons.Filled.Speed, "$it Mbps", C.Blue, compact) }
                wifi.address?.let { Metric(Icons.Filled.Lan, it, C.Purple, compact) }
            }
        }
    }
}

@Composable
private fun Metric(icon: ImageVector, value: String, color: Color, compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, null, Modifier.size(if (compact) 14.dp else 15.dp), color)
        Text(value, fontSize = if (compact) 11.sp else 12.sp, lineHeight = 17.sp, color = C.Ink,
            fontFamily = JetBrainsMonoFontFamily)
    }
}

@Composable
private fun SignInSummary(status: StatusUiState, onImport: ExtensionActions, extensions: () -> Unit,
                          checks: () -> Unit, retry: () -> Unit) {
    val context = LocalContext.current
    val entries = status.extensions
    if (entries.isEmpty()) {
        ExtensionSetup(onImport)
        return
    }
    val enabled = entries.filter { it.enabled }
    val matched = enabled.firstOrNull { it.adapter.displayName() == status.wifi.name && status.wifi.open == true }
    val current = matched ?: enabled.singleOrNull()
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable(onClick = extensions),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Filled.Extension, null, Modifier.size(18.dp), C.Purple)
        Text(when {
            enabled.isEmpty() -> "Enable an extension"
            matched != null -> matched.adapter.portalHost
            current != null -> current.adapter.displayName()
            else -> "Private extensions"
        }, Modifier.weight(1f), color = C.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        if (enabled.isEmpty()) StatusBadge("Manage", C.Blue, icon = Icons.Filled.Tune)
        else if (current == null) StatusBadge("${enabled.size} enabled", C.Purple, icon = Icons.Filled.Lock)
        else if (current.mode.visibleOnly || !status.backgroundLogin)
            StatusBadge("Foreground", C.Cyan, icon = Icons.Filled.Visibility)
        else StatusBadge("Background", C.Purple, icon = Icons.Filled.Layers)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Manage extensions", Modifier.size(17.dp), C.Muted)
    }
    if (current != null) ModePicker(current) { Adapters.save(context, current.copy(mode = it)) }
    if (status.statusTag == StatusTag.ONLINE && status.wifi.internet == InternetState.VALIDATED) return
    if (status.enabled || status.statusTag == StatusTag.INACTIVE) {
        val (icon, color) = when (status.statusTag) {
            StatusTag.INACTIVE -> Icons.Filled.ErrorOutline to C.Red
            StatusTag.SIGN_IN, StatusTag.RETRY -> Icons.Filled.Timer to C.Amber
            StatusTag.ONLINE -> Icons.Filled.Verified to C.Green
            StatusTag.WORKING, StatusTag.VERIFYING -> Icons.Filled.Sync to C.Cyan
            else -> Icons.Filled.MonitorHeart to C.Blue
        }
        val message = when {
            status.retrySeconds > 0 -> "Retry in ${status.retrySeconds} s"
            status.statusTag == StatusTag.WAITING && status.wifi.open == false -> "Waiting for an open network"
            status.statusTag == StatusTag.WAITING && status.wifi.name != null && matched == null -> "No enabled extension matches this network"
            status.statusText == "Connected — waiting for Android validation" -> "Waiting for Android validation"
            else -> status.statusText.removePrefix("Connected — ")
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp)
            .background(C.tint(color), RoundedCornerShape(6.dp)).heightIn(min = 35.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(17.dp), color)
            Text(message, Modifier.weight(1f).testTag("status_message").padding(vertical = 5.dp),
                color = C.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (status.canRetry) TextButton(onClick = retry, modifier = Modifier.testTag("retry_button")) { Text("Retry") }
            else if (status.statusTag == StatusTag.INACTIVE) TextButton(onClick = checks) { Text("Checks") }
        }
    }
}

@Composable
private fun Filters(events: List<MonitorEvent>, filter: Filter, select: (Filter) -> Unit) {
    BoxWithConstraints {
        val small = maxWidth < 365.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Filter.entries.forEach { item ->
                val count = events.count { item.accepts(it.type) }
                val selected = item == filter
                val shape = RoundedCornerShape(6.dp)
                Box(Modifier.weight(if (item == Filter.ALL) 0.85f else 1f).heightIn(min = 48.dp)
                    .selectable(selected, role = Role.Tab) { select(item) }, contentAlignment = Alignment.Center) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp)
                        .background(if (selected) item.color else C.Background, shape)
                        .border(1.dp, if (selected) item.color else C.Line, shape)
                        .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                        val color = if (selected) Color.Black else item.color
                        val showTitle = !small || item == Filter.ALL
                        if (!small || item != Filter.ALL)
                            Icon(item.icon, if (showTitle) null else item.title, Modifier.size(15.dp), color)
                        if (showTitle) Text(item.title, color = if (selected) Color.Black else C.Ink,
                            fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp)
                        Text(count.toString(), color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRow(event: MonitorEvent, density: Int, details: () -> Unit) {
    val mark = event.type.mark()
    Row(Modifier.fillMaxWidth().clickable(onClick = details).heightIn(min = (48 + density * 8).dp)
        .padding(vertical = (5 + density * 3).dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(4.dp, if (event.detail.isEmpty()) 31.dp else 41.dp).background(mark.color, RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(event.time, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = C.Muted)
                Text(event.title, color = C.Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            if (event.detail.isNotBlank()) {
                val icon = when {
                    event.title == "HTTPS 204" -> Icons.Filled.Timer
                    event.title == "Sign-in started" -> Icons.Filled.Extension
                    event.type == EventType.PORTAL -> Icons.Filled.Language
                    else -> Icons.Filled.Info
                }
                Metric(icon, event.detail, mark.color)
            }
        }
        StatusBadge(mark.label, mark.color, icon = mark.icon)
    }
    HorizontalDivider(color = C.Line)
}

@Composable
fun StatusScreen(
    state: MainUiState,
    select: (AppTab) -> Unit,
    retry: () -> Unit,
    onImport: ExtensionActions,
    hasAction: (Diagnostics.Row) -> Boolean,
    openAction: (Diagnostics.Row) -> Unit,
    wide: Boolean
) {
    val status = state.status
    val list = rememberLazyListState()
    val background = if (status.amoled) Color.Black else C.Background
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf<MonitorEvent?>(null) }
    val matched = remember(query, state.events) {
        state.events.filter {
            query.isBlank() || listOf(it.title, it.time, it.detail, it.type.mark().label).any { value ->
                value.contains(query.trim(), ignoreCase = true)
            }
        }
    }
    val shown = matched.filter { filter.accepts(it.type) }
    val checks = state.diagnostics.rows
    val needsAttention = checks.count { it.color == Diagnostics.WARN || it.color == Diagnostics.BAD }
    val network = checks.firstOrNull { it.key == "Wi-Fi identity" }
    val showTips = state.events.isEmpty() || status.extensions.isEmpty()
    val today = LocalDate.now()
    val groups = shown.groupBy { it.day }
    LaunchedEffect(state.events.isEmpty()) {
        if (state.events.isEmpty()) {
            query = ""
            filter = Filter.ALL
        }
    }
    LaunchedEffect(query, filter) {
        if (query.isNotBlank() || filter != Filter.ALL) list.scrollToItem(1)
        else list.scrollToItem(0)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f), state = list) {
            item("summary") {
                NetworkSummary(status.wifi) {
                    if (network != null && hasAction(network)) openAction(network) else select(AppTab.DIAGNOSTICS)
                }
                HorizontalDivider(color = C.Line)
                SignInSummary(status, onImport, { select(AppTab.ADAPTERS) }, { select(AppTab.DIAGNOSTICS) }, retry)
                HorizontalDivider(color = C.Line)
            }
            stickyHeader(key = "filters") {
                Box(Modifier.background(background)) {
                    if (state.events.isNotEmpty()) Filters(matched, filter) { filter = it }
                    else SectionHeader(Icons.Filled.MonitorHeart, "Device checks", Modifier.heightIn(min = 46.dp)) {
                        TextButton(onClick = { select(AppTab.DIAGNOSTICS) }) { Text("View all") }
                    }
                }
            }
            if (showTips && query.isEmpty() && filter == Filter.ALL) {
                val selected = checks.filter {
                    it.key in setOf("Precise location", "Location services", "Notifications", "Battery exemption")
                }
                if (state.events.isNotEmpty() && selected.isNotEmpty()) item("checks") {
                    SectionHeader(Icons.Filled.MonitorHeart, "Device checks", Modifier.heightIn(min = 40.dp))
                }
                items(selected, key = { "check/" + it.key }) { row ->
                    val color = when (row.color) {
                        Diagnostics.GOOD -> C.Green
                        Diagnostics.BAD -> C.Red
                        else -> C.Amber
                    }
                    Row(Modifier.fillMaxWidth().clickable { if (hasAction(row)) openAction(row) else select(AppTab.DIAGNOSTICS) }
                        .heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(diagIcon(row.key), null, Modifier.size(18.dp), C.Blue)
                        Text(diagLabel(row.key), Modifier.weight(1f), color = C.Ink, fontSize = 14.sp)
                        StatusBadge(formatDiagValue(row), color, icon = if (row.color == Diagnostics.GOOD) Icons.Filled.CheckCircle else Icons.Filled.Info)
                    }
                    HorizontalDivider(color = C.Line)
                }
            }
            if (state.events.isEmpty()) item("capture") {
                ge.usltd.kavshiri.capture.CaptureShortcut()
            }
            if (shown.isEmpty()) item {
                Text(when {
                    state.events.isEmpty() -> "Connection activity will appear here."
                    query.isNotEmpty() -> "No matching events"
                    filter == Filter.ISSUES -> "No recent issues"
                    else -> "No recent events in this filter"
                }, Modifier.padding(vertical = 16.dp), color = C.Muted, fontSize = 13.sp)
            }
            groups.forEach { (day, records) ->
                if (day.isNotBlank()) item("date/$day") {
                    val date = runCatching { LocalDate.parse(day) }.getOrNull()
                    val label = when (date) {
                        today -> "Today"
                        today.minusDays(1) -> "Yesterday"
                        else -> date?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)) ?: day
                    }
                    Row(Modifier.fillMaxWidth().background(C.Background).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.Muted)
                        Spacer(Modifier.weight(1f))
                        Text(records.size.toString(), color = C.Muted, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
                    }
                }
                items(records) { event -> EventRow(event, status.density) { focused = event } }
            }
        }
        if (state.events.isNotEmpty()) {
            HorizontalDivider(color = C.Line)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = query, onValueChange = { query = it },
                    modifier = Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(7.dp),
                    leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(20.dp), C.Muted) },
                    placeholder = { Text("Search", color = C.Muted, maxLines = 1) },
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = C.Line,
                        focusedTextColor = C.Ink, unfocusedTextColor = C.Ink, unfocusedContainerColor = C.SurfaceElevated),
                    trailingIcon = if (query.isBlank()) null else ({
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear search") }
                    }))
                if (!wide) {
                    Tool(Icons.Filled.MonitorHeart, "Checks", if (needsAttention > 0) C.Amber else C.Green,
                        Modifier.testTag("tab_diagnostics"), needsAttention) { select(AppTab.DIAGNOSTICS) }
                    Tool(Icons.Filled.Terminal, "Logs", C.Cyan, Modifier.testTag("tab_logs")) { select(AppTab.LOGS) }
                    Tool(Icons.Filled.Extension, "Extensions", C.Purple,
                        Modifier.testTag("tab_adapters"), status.extensions.size) { select(AppTab.ADAPTERS) }
                }
            }
        }
    }
    focused?.let { event ->
        val mark = event.type.mark()
        AlertDialog(onDismissRequest = { focused = null },
            title = { Text(event.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge(mark.label, mark.color, icon = mark.icon)
                    Text("${event.day}  ${event.time}", fontFamily = JetBrainsMonoFontFamily)
                    if (event.detail.isNotEmpty()) Text(event.detail)
                }
            },
            confirmButton = { TextButton(onClick = { focused = null; select(AppTab.LOGS) }) { Text("Open logs") } },
            dismissButton = { TextButton(onClick = { focused = null }) { Text("Close") } })
    }
}
