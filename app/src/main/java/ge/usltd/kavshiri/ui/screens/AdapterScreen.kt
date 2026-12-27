package ge.usltd.kavshiri.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import ge.usltd.kavshiri.CatalogItem
import ge.usltd.kavshiri.Proposal
import ge.usltd.kavshiri.PrivateApks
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ge.usltd.kavshiri.adaptor.LoginMode
import ge.usltd.kavshiri.Adapters
import ge.usltd.kavshiri.AdapterEntry
import ge.usltd.kavshiri.ui.StatusUiState
import ge.usltd.kavshiri.ui.UpdatesUiState
import ge.usltd.kavshiri.ui.components.*
import ge.usltd.kavshiri.ui.theme.AutoConnectColors as C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ModePicker(entry: AdapterEntry, select: (LoginMode) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        entry.adapter.modes.forEach { mode ->
            val selected = mode == entry.mode
            val (icon, accent) = when (mode.icon) {
                "bolt" -> Icons.Filled.Bolt to C.Amber
                "eye" -> Icons.Filled.Visibility to C.Purple
                "shield" -> Icons.Filled.Shield to C.Blue
                "timer" -> Icons.Filled.Timer to C.Green
                else -> Icons.Filled.Extension to C.Cyan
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

data class ExtensionActions(val browse: () -> Unit, val importFile: () -> Unit)

@Composable
fun rememberImportExtension(installed: List<AdapterEntry>, onInstalled: () -> Unit): ExtensionActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var proposal by remember { mutableStateOf<Proposal?>(null) }
    var catalog by remember { mutableStateOf<List<CatalogItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var currentJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun discard() { proposal?.file?.delete(); proposal = null }
    DisposableEffect(Unit) { onDispose { discard() } }
    fun runJob(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        currentJob = scope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: LinkageError) {
                error = "This extension is incompatible with Kavshiri."
            } catch (e: Exception) {
                error = when (e) {
                    is java.io.IOException -> "Could not read the APK or reach the catalog. Check your connection and try again."
                    is IllegalArgumentException, is IllegalStateException -> e.message?.takeUnless { it == "Failed requirement." }
                    else -> null
                } ?: "Invalid or incompatible Kavshiri extension."
            } finally {
                busy = null
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runJob("Checking APK") {
            proposal = withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openInputStream(uri)).use { PrivateApks.fromFile(context, it) }
            }
        }
    }
    busy?.let { label ->
        val cancelable = label != "Installing"
        AlertDialog(onDismissRequest = { if (cancelable) currentJob?.cancel() }, title = { Text(label) },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {
                if (cancelable) TextButton(onClick = { currentJob?.cancel() }) { Text("Cancel") }
            })
    }
    error?.let { message ->
        AlertDialog(onDismissRequest = { error = null }, title = { Text("Extensions") },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { error = null }) { Text("Close") } })
    }
    catalog?.let { available ->
        AlertDialog(onDismissRequest = { catalog = null }, title = { Text("Browse extensions") },
            text = {
                if (available.isEmpty()) Text("No compatible extensions")
                else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(available, key = { it.info.pkg }) { item ->
                        val info = item.info
                        val current = installed.firstOrNull { it.info.pkg == info.pkg }?.info
                        val installedHere = current != null && current.code >= info.code
                        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            SectionHeader(Icons.Filled.Wifi, info.name)
                            Text(info.host, color = C.Muted, fontSize = 13.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusBadge("v" + info.version, C.Blue, icon = Icons.Filled.Extension)
                                if (item.development) StatusBadge("Dev", C.Amber, icon = Icons.Filled.Science)
                                StatusBadge("${info.bytes / 1024} KiB", C.Cyan, icon = Icons.Filled.Storage)
                            }
                            if (installedHere) {
                                StatusBadge("Installed", C.Green, icon = Icons.Filled.CheckCircle)
                            } else {
                                TextButton(onClick = {
                                    catalog = null
                                    runJob("Downloading APK") {
                                        proposal = withContext(Dispatchers.IO) { PrivateApks.download(context, item) }
                                    }
                                }) {
                                    Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                                    Text(if (current == null) " Download" else " Update")
                                }
                            }
                            PanelDivider()
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { catalog = null }) { Text("Close") } })
    }
    proposal?.let { pending ->
        val info = pending.info
        AlertDialog(onDismissRequest = { discard() }, title = { Text("Trust this extension?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(Icons.Filled.Wifi, info.name)
                    Text(info.host + " · v" + info.version, color = C.Cyan)
                    Text(info.pkg, color = C.Muted, fontSize = 12.sp)
                    StatusBadge(if (pending.fromCatalog) "Catalog verified" else "Local APK",
                        if (pending.fromCatalog) C.Green else C.Amber,
                        icon = if (pending.fromCatalog) Icons.Filled.Verified else Icons.Filled.FileOpen)
                    Text("Signer SHA-256", fontWeight = FontWeight.Bold)
                    Text(info.signer.chunked(8).joinToString(" "), fontSize = 12.sp, lineHeight = 16.sp, color = C.Muted)
                    Text("Extension code runs with Kavshiri’s permissions. Automatic sign-in stays off until you enable this extension.")
                }
            },
            confirmButton = { TextButton(onClick = {
                proposal = null
                runJob("Installing") {
                    try {
                        withContext(Dispatchers.IO) { Adapters.install(context.applicationContext, pending) }
                        onInstalled()
                    } finally {
                        pending.file.delete()
                    }
                }
            }) { Text("Trust & install") } },
            dismissButton = { TextButton(onClick = { discard() }) { Text("Cancel") } })
    }
    return ExtensionActions(
        browse = { runJob("Loading catalog") { catalog = withContext(Dispatchers.IO) { PrivateApks.catalog() } } },
        importFile = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }
    )
}

@Composable
private fun ExtensionButtons(actions: ExtensionActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Button(onClick = actions.browse, shape = RoundedCornerShape(7.dp), modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(6.dp)) {
            Icon(Icons.Filled.ManageSearch, null, Modifier.size(19.dp))
            Spacer(Modifier.width(5.dp))
            Text("Browse")
        }
        OutlinedButton(onClick = actions.importFile, shape = RoundedCornerShape(7.dp),
            modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
            Icon(Icons.Filled.FileOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text("Import APK")
        }
    }
}

@Composable
fun ExtensionSetup(actions: ExtensionActions) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionHeader(Icons.Filled.Extension, "No extensions installed")
        Text("Install a private extension to sign in automatically.", color = C.Muted, style = MaterialTheme.typography.bodyMedium)
        ExtensionButtons(actions)
    }
}

@Composable
fun AdapterScreen(entries: List<AdapterEntry>, actions: ExtensionActions) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<AdapterEntry?>(null) }
    LazyColumn {
        item {
            if (Adapters.hasUnavailable()) {
                TextButton(onClick = { Adapters.removeUnavailable(context) }) {
                    Text("Remove unreadable extensions", color = C.Amber)
                }
            }
            if (entries.isEmpty()) ExtensionSetup(actions) else {
                ExtensionButtons(actions)
                PanelDivider()
            }
        }
        items(entries, key = { it.adapter.id() }) { entry ->
            val a = entry.adapter
            SwitchSettingRow(Icons.Filled.Wifi, a.displayName(), entry.enabled, {
                Adapters.save(context, entry.copy(enabled = it))
            }, "enabled." + a.id())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge("Private", C.Purple, icon = Icons.Filled.Lock)
                Text(a.portalHost + " · v${entry.info.version}", Modifier.weight(1f), color = C.Muted, style = MaterialTheme.typography.bodyMedium)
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
    val prefs = ge.usltd.kavshiri.State.prefs(LocalContext.current)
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
