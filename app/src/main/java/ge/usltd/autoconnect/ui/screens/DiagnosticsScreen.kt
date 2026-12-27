package ge.usltd.autoconnect.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ge.usltd.autoconnect.Diagnostics
import ge.usltd.autoconnect.R
import ge.usltd.autoconnect.ui.DiagnosticsUiState
import ge.usltd.autoconnect.ui.components.PanelCard
import ge.usltd.autoconnect.ui.components.PanelDivider
import ge.usltd.autoconnect.ui.components.SectionHeader
import ge.usltd.autoconnect.ui.components.StatusBadge
import ge.usltd.autoconnect.ui.theme.AutoConnectColors

@Composable
fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onToggleFilter: () -> Unit,
    hasAction: (Diagnostics.Row) -> Boolean,
    onRowClick: (Diagnostics.Row) -> Unit,
    modifier: Modifier = Modifier
) {
    val filterDesc = if (state.showAll) {
        stringResource(R.string.diagnostics_filter_relevant_desc)
    } else {
        stringResource(R.string.diagnostics_filter_all_desc)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp)
    ) {
        PanelCard {
            SectionHeader(
                icon = Icons.Filled.MonitorHeart,
                title = stringResource(R.string.section_diagnostics),
                trailing = {
                    Button(
                        onClick = onToggleFilter,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AutoConnectColors.Button,
                            contentColor = AutoConnectColors.Blue
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = filterDesc }
                            .testTag("diagnostics_filter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.showAll) {
                                stringResource(R.string.diagnostics_filter_relevant)
                            } else {
                                stringResource(R.string.diagnostics_filter_all)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (state.error) {
                Text(
                    text = stringResource(R.string.diagnostics_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = AutoConnectColors.Muted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                state.rows.forEachIndexed { index, row ->
                    val clickable = hasAction(row)
                    val value = formatDiagValue(row)
                    val badgeColor = when {
                        row.value.equals("Unknown", ignoreCase = true) || row.value == "default/unknown" ->
                            AutoConnectColors.Muted
                        row.color == Diagnostics.GOOD -> AutoConnectColors.Green
                        row.color == Diagnostics.BAD -> AutoConnectColors.Red
                        row.color == Diagnostics.WARN -> AutoConnectColors.Amber
                        else -> AutoConnectColors.Muted
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (clickable) {
                                    Modifier.clickable { onRowClick(row) }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = diagIcon(row.key),
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = diagLabel(row.key),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadge(
                            label = value,
                            color = badgeColor,
                            icon = when (badgeColor) {
                                AutoConnectColors.Green -> Icons.Filled.CheckCircle
                                AutoConnectColors.Red, AutoConnectColors.Amber -> Icons.Filled.Info
                                else -> null
                            },
                            modifier = Modifier.widthIn(max = 165.dp)
                        )
                        if (clickable) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = AutoConnectColors.Blue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (index < state.rows.lastIndex) {
                        PanelDivider()
                    }
                }
            }
        }
    }
}

internal fun formatDiagValue(r: Diagnostics.Row): String = when (r.key) {
    "Background location" -> when {
        r.value.startsWith("Optional") -> "Optional"
        r.value.startsWith("Required") -> "Missing"
        else -> r.value
    }
    "Background restriction" -> if (r.value.startsWith("Not restricted")) "Unrestricted" else r.value
    "Xiaomi background autostart" -> if (r.value.startsWith("Check")) "Manual check" else "Unavailable"
    "Private DNS setting" -> if (r.value == "default/unknown") "Unknown" else r.value
    "WebView" -> r.value.removePrefix("com.google.android.webview ")
    "Wi-Fi Private DNS" -> r.value.substringBefore("; DNS servers=")
    else -> r.value
}

internal fun diagLabel(key: String): String = when (key) {
    "Precise location" -> "Location permission"
    "Background location" -> "Background location"
    "Battery exemption" -> "Battery optimization exemption"
    "Background restriction" -> "Background restriction"
    "Device idle / Doze" -> "Device idle (Doze)"
    "Wi-Fi identity" -> "Connected Wi-Fi"
    "Wi-Fi validation" -> "Internet validation"
    "Private DNS setting" -> "Private DNS"
    "App notifications permission" -> "Notification permission"
    "Xiaomi background autostart" -> "Xiaomi autostart"
    else -> key
}

internal fun diagIcon(key: String): ImageVector = when (key) {
    "Precise location", "Location services", "Background location" -> Icons.Filled.LocationOn
    "Notifications", "App notifications permission" -> Icons.Filled.Notifications
    "Battery exemption", "Battery saver", "Xiaomi battery" -> Icons.Filled.BatteryChargingFull
    "Background restriction" -> Icons.Filled.Shield
    "Device idle / Doze" -> Icons.Filled.DarkMode
    "Default network", "Wi-Fi proxy" -> Icons.Filled.Hub
    "Process binding" -> Icons.Filled.Link
    "VPN" -> Icons.Filled.Lock
    "Cellular network", "Data Saver" -> Icons.Filled.SignalCellularAlt
    "Wi-Fi radio", "Wi-Fi identity" -> Icons.Filled.Wifi
    "Wi-Fi validation" -> Icons.Filled.CheckCircle
    "Private DNS setting", "Wi-Fi Private DNS" -> Icons.Filled.Public
    "WebView" -> Icons.Filled.Language
    "Airplane mode" -> Icons.Filled.AirplanemodeActive
    "Xiaomi background autostart" -> Icons.Filled.RestartAlt
    else -> Icons.Filled.Info
}
