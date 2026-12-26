package ge.usltd.autoconnect.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ErrorOutline
import ge.usltd.autoconnect.ui.components.StatusBadge
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ge.usltd.autoconnect.R
import ge.usltd.autoconnect.ui.UpdatesUiState
import ge.usltd.autoconnect.ui.components.PanelCard
import ge.usltd.autoconnect.ui.components.SectionHeader
import ge.usltd.autoconnect.ui.components.SwitchSettingRow
import ge.usltd.autoconnect.ui.theme.AutoConnectColors
import ge.usltd.autoconnect.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun UpdatesScreen(
    state: UpdatesUiState,
    onTogglePrereleases: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadOrInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val release = state.availableRelease

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PanelCard {
            SectionHeader(
                icon = Icons.Filled.Inventory2,
                title = stringResource(R.string.section_installed_version)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = state.installedLabel,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            SwitchSettingRow(
                icon = Icons.Filled.FilterList,
                label = stringResource(R.string.option_include_prereleases),
                checked = state.includePrereleases,
                onCheckedChange = onTogglePrereleases,
                enabled = !state.busy,
                testTag = "include_prereleases_switch"
            )
        }

        PanelCard {
            SectionHeader(
                icon = Icons.Filled.Download,
                title = stringResource(R.string.section_software_update)
            )
            Spacer(modifier = Modifier.height(8.dp))
            StatusBadge(
                label = state.message,
                color = when {
                    state.isError -> AutoConnectColors.Red
                    state.verifiedFile != null -> AutoConnectColors.Green
                    else -> AutoConnectColors.Blue
                },
                modifier = Modifier.testTag("update_status_text"),
                icon = when {
                    state.isError -> Icons.Filled.ErrorOutline
                    state.verifiedFile != null -> Icons.Filled.Verified
                    else -> Icons.Filled.Download
                }
            )

            if (release != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val channel = if (release.prerelease) "Prerelease" else "Stable"
                val sizeMb = String.format(Locale.US, "%.1f MB", release.size / 1_048_576.0)
                Text(
                    text = "${release.version} · $channel · $sizeMb",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AnimatedVisibility(visible = state.busy) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    val progress = state.progressPercent
                    if (progress == null) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = AutoConnectColors.Blue,
                            trackColor = AutoConnectColors.Line
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { (progress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = AutoConnectColors.Blue,
                            trackColor = AutoConnectColors.Line
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCheckUpdates,
                    enabled = !state.busy,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AutoConnectColors.Button,
                        contentColor = AutoConnectColors.Blue,
                        disabledContainerColor = AutoConnectColors.Button.copy(alpha = 0.5f),
                        disabledContentColor = AutoConnectColors.Muted
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("check_updates_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.update_check_btn),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (release != null) {
                    val isVerified = state.verifiedFile != null
                    Button(
                        onClick = onDownloadOrInstall,
                        enabled = !state.busy,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AutoConnectColors.Button,
                            contentColor = AutoConnectColors.Blue,
                            disabledContainerColor = AutoConnectColors.Button.copy(alpha = 0.5f),
                            disabledContentColor = AutoConnectColors.Muted
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("download_install_button")
                    ) {
                        Icon(
                            imageVector = if (isVerified) Icons.Filled.Inventory2 else Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isVerified) {
                                stringResource(R.string.update_install_btn)
                            } else {
                                stringResource(R.string.update_download_btn)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        if (release != null) {
            PanelCard {
                SectionHeader(
                    icon = Icons.AutoMirrored.Filled.Assignment,
                    title = stringResource(R.string.section_release_notes)
                )
                Spacer(modifier = Modifier.height(8.dp))
                SelectionContainer {
                    Text(
                        text = release.notes.ifEmpty { stringResource(R.string.update_no_notes) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
