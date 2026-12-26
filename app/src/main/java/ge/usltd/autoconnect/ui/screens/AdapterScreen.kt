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
import ge.usltd.autoconnect.adaptor.LoginMode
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
fun SourceBadge(privateProfile: Boolean) {
    if (privateProfile) StatusBadge("Private", C.Purple, icon = Icons.Filled.Lock)
    else StatusBadge("Built-in", C.Blue, icon = Icons.Filled.Extension)
}

@Composable
fun ModePicker(entry: AdapterEntry, select: (LoginMode) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        entry.adapter.modes.forEach { mode ->
            val selected = mode == entry.mode
            val icon = when (mode) {
                LoginMode.FAST -> Icons.Filled.Bolt
                LoginMode.VISIBLE -> Icons.Filled.Visibility
                LoginMode.NORMAL -> Icons.Filled.Shield
            }
            FilterChip(selected = selected, onClick = { select(mode) },
                label = { Text(mode.label) },
                leadingIcon = { Icon(icon, null, Modifier.size(16.dp),
                    if (selected) C.Blue else C.Muted) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = C.Button, selectedLabelColor = C.Blue))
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
                StatusBadge("${entries.count { it.enabled }} enabled", C.Green, icon = Icons.Filled.CheckCircle)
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
                        SourceBadge(true)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { pending = entry }) {
                            Icon(Icons.Filled.DeleteOutline, "Remove " + a.displayName(), tint = C.Red)
                        }
                    } else SourceBadge(false)
                }
                ModePicker(entry) {
                    Adapters.save(context, entry.copy(mode = it))
                    refresh()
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
    val prefs = ge.usltd.autoconnect.State.prefs(LocalContext.current)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PanelCard {
                SectionHeader(Icons.Filled.ViewAgenda, "Activity density")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Compact", "Balanced", "Comfortable").forEachIndexed { index, title ->
                        FilterChip(selected = index == status.density, onClick = {
                            prefs.edit().putInt("rowDensity", index).apply()
                        }, label = { Text(title) })
                    }
                }
                SwitchSettingRow(Icons.Filled.DarkMode, "AMOLED black", status.amoled, {
                    prefs.edit().putBoolean("amoled", it).apply()
                }, "amoled_switch")
            }
        }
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
