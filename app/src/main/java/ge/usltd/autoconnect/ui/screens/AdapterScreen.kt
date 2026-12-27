package ge.usltd.autoconnect.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
fun ModePicker(entry: AdapterEntry, select: (LoginMode) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        entry.adapter.modes.forEach { mode ->
            val selected = mode == entry.mode
            val icon = when (mode) {
                LoginMode.FAST -> Icons.Filled.Bolt
                LoginMode.VISIBLE -> Icons.Filled.Visibility
                LoginMode.NORMAL -> Icons.Filled.Shield
            }
            val accent = when (mode) {
                LoginMode.NORMAL -> C.Blue
                LoginMode.FAST -> C.Amber
                LoginMode.VISIBLE -> C.Purple
            }
            val shape = RoundedCornerShape(6.dp)
            Box(Modifier.weight(if (mode.visibleOnly) 1.35f else 1f)
                .heightIn(min = 48.dp)
                .selectable(selected, enabled = entry.adapter.modes.size > 1, role = Role.RadioButton) { select(mode) },
                contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp)
                    .background(if (selected) C.tint(accent) else C.Background, shape)
                    .border(1.dp, if (selected) accent else C.Line, shape)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(16.dp), accent)
                    Text(mode.label, fontWeight = FontWeight.SemiBold, color = if (selected) C.Ink else C.Muted,
                        fontSize = 13.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}

/** Both the dashboard and the manager use this review step. No implicit installation or activation. */
@Composable
fun rememberImportExtension(onInstalled: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var proposal by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val buffer = ByteArray(Adapters.MAX_BYTES + 1)
                        var used = 0
                        while (used < buffer.size) {
                            val count = input.read(buffer, used, buffer.size - used)
                            if (count <= 0) break
                            used += count
                        }
                        buffer.copyOf(used)
                    }
                    require(bytes.size <= Adapters.MAX_BYTES)
                    bytes.decodeToString(throwOnInvalidSequence = true)
                }
                val next = Adapters.parse(raw)
                if (Adapters.entries(context).any { it.adapter.id() == next.id() }) {
                    error = "This Wi-Fi network already has an extension. Remove the existing one before replacing it."
                } else proposal = raw
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                error = "Choose a valid Wi-Fi extension JSON file up to 4 KiB."
            }
        }
    }
    proposal?.let { raw ->
        val next = remember(raw) { Adapters.parse(raw) }
        AlertDialog(onDismissRequest = { proposal = null },
            title = { Text("Import extension?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionHeader(Icons.Filled.Wifi, next.displayName())
                    Text(next.portalHost, color = C.Cyan)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        next.modes.forEach { StatusBadge(it.label, C.Blue) }
                    }
                    Text("Saved in this app. Enable it after import to allow sign-in.")
                }
            },
            confirmButton = { TextButton(onClick = {
                proposal = null
                try {
                    Adapters.install(context, raw)
                    onInstalled()
                } catch (e: IllegalArgumentException) {
                    error = e.message ?: "Import failed."
                }
            }) { Text("Import") } },
            dismissButton = { TextButton(onClick = { proposal = null }) { Text("Cancel") } })
    }
    error?.let { message ->
        AlertDialog(onDismissRequest = { error = null }, title = { Text("Import failed") },
            text = { Text(message) }, confirmButton = {
                TextButton(onClick = { error = null }) { Text("Close") }
            })
    }
    return { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
}

@Composable
fun ExtensionSetup(onImport: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionHeader(Icons.Filled.Extension, "No extensions installed")
        Text("Import a network profile to sign in automatically.", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Button(onClick = onImport, shape = RoundedCornerShape(7.dp), modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(7.dp)) {
                Icon(Icons.Filled.FileOpen, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import JSON")
            }
            OutlinedButton(onClick = {
                val url = "https://github.com/USLTD/wifi-autoconnect/releases"
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: android.content.ActivityNotFoundException) {
                    android.widget.Toast.makeText(context, "No browser available", android.widget.Toast.LENGTH_SHORT).show()
                }
            }, shape = RoundedCornerShape(7.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(7.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Find profiles")
            }
        }
    }
}

@Composable
fun AdapterScreen(entries: List<AdapterEntry>, onImport: () -> Unit) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<AdapterEntry?>(null) }
    LazyColumn {
        if (entries.isEmpty()) item { ExtensionSetup(onImport) }
        else item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatusBadge("${entries.count { it.enabled }} of ${entries.size} enabled", C.Cyan, icon = Icons.Filled.Extension)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onImport) {
                    Icon(Icons.Filled.FileOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import JSON")
                }
            }
            PanelDivider()
        }
        items(entries, key = { it.adapter.id() }) { entry ->
            val a = entry.adapter
            SwitchSettingRow(Icons.Filled.Wifi, a.displayName(), entry.enabled, {
                Adapters.save(context, entry.copy(enabled = it))
            }, "enabled." + a.id())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge("Private", C.Purple, icon = Icons.Filled.Lock)
                Text(a.portalHost, Modifier.weight(1f), color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { pending = entry }) {
                    Icon(Icons.Filled.DeleteOutline, "Remove " + a.displayName(), tint = C.Red)
                }
            }
            ModePicker(entry) { Adapters.save(context, entry.copy(mode = it)) }
            PanelDivider()
        }
    }
    pending?.let { entry ->
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text("Remove " + entry.adapter.displayName() + "?") },
            text = { Text("This also removes its saved sign-in mode.") },
            confirmButton = { TextButton(onClick = {
                Adapters.remove(context, entry.adapter)
                pending = null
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
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Android app settings")
            }
        }
    }
}
