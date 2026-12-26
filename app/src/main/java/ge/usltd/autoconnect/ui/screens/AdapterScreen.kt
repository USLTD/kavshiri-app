package ge.usltd.autoconnect.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ge.usltd.autoconnect.Adapters
import ge.usltd.autoconnect.AdapterEntry
import ge.usltd.autoconnect.ui.StatusUiState
import ge.usltd.autoconnect.ui.UpdatesUiState
import ge.usltd.autoconnect.ui.components.*
import ge.usltd.autoconnect.ui.theme.AutoConnectColors as C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdapterSummary(open: () -> Unit) {
    val context = LocalContext.current
    val enabled = remember { Adapters.entries(context).filter { it.enabled } }
    PanelCard(Modifier.clickable(onClick = open)) {
        SectionHeader(Icons.Filled.Extension, "Adapters") {
            Icon(Icons.Filled.ChevronRight, "Manage adapters", tint = C.Blue)
        }
        if (enabled.isEmpty()) Text("No adapters enabled", color = C.Amber)
        enabled.forEach { entry ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(entry.adapter.displayName(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                StatusBadge(entry.mode.label, C.Green)
            }
        }
    }
}

@Composable
fun AdapterScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(Adapters.entries(context)) }
    var pending by remember { mutableStateOf<AdapterEntry?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun refresh() {
        entries = Adapters.entries(context)
        message = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val buffer = ByteArray(4097)
                        var used = 0
                        while (used < buffer.size) {
                            val count = input.read(buffer, used, buffer.size - used)
                            if (count <= 0) break
                            used += count
                        }
                        buffer.copyOf(used)
                    }
                    require(bytes.size <= 4096)
                    bytes.decodeToString(throwOnInvalidSequence = true)
                }
                Adapters.install(context, raw)
                refresh()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                message = "Cannot import. Check the profile format and use a unique Wi-Fi name."
            }
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge("${entries.count { it.enabled }} enabled", C.Green)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { picker.launch(arrayOf("application/json", "text/plain")) }) {
                    Icon(Icons.Filled.FileOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import private")
                }
            }
            message?.let { Text(it, color = C.Red) }
        }
        items(entries, key = { it.adapter.id() }) { entry ->
            val a = entry.adapter
            PanelCard {
                SwitchSettingRow(Icons.Filled.Wifi, a.displayName(), entry.enabled, {
                    Adapters.save(context, entry.copy(enabled = it))
                    refresh()
                }, "enabled." + a.id())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (a.privateExtension) {
                        StatusBadge("Private", C.Amber)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { pending = entry }) {
                            Icon(Icons.Filled.DeleteOutline, "Remove " + a.displayName(), tint = C.Red)
                        }
                    } else StatusBadge("Built-in", C.Blue)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    a.modes.forEach { mode ->
                        FilterChip(selected = mode == entry.mode, onClick = {
                            Adapters.save(context, entry.copy(mode = mode))
                            refresh()
                        }, label = { Text(mode.label) }, leadingIcon = {
                            if (mode == entry.mode) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), C.Green)
                        })
                    }
                }
            }
        }
    }
    pending?.let { entry ->
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text("Remove " + entry.adapter.displayName() + "?") },
            confirmButton = { TextButton(onClick = {
                Adapters.remove(context, entry.adapter)
                pending = null
                refresh()
            }) { Text("Remove", color = C.Red) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } })
    }
}

@Composable
fun SettingsScreen(
    status: StatusUiState, background: (Boolean) -> Unit, boot: (Boolean) -> Unit,
    androidSettings: () -> Unit, updates: UpdatesUiState, prereleases: (Boolean) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PanelCard {
                SwitchSettingRow(Icons.Filled.Layers, "Background sign-in", status.backgroundLogin, background, "background_signin_switch")
                PanelDivider()
                SwitchSettingRow(Icons.Filled.RestartAlt, "Start on boot", status.startOnBoot, boot, "start_on_boot_switch")
                PanelDivider()
                SwitchSettingRow(Icons.Filled.Science, "Include pre-releases", updates.includePrereleases, prereleases, "settings_pre", !updates.busy)
            }
        }
        item {
            TextButton(onClick = androidSettings) {
                Icon(Icons.Filled.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Android app settings")
            }
        }
    }
}
