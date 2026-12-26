package ge.usltd.autoconnect.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ge.usltd.autoconnect.R
import ge.usltd.autoconnect.ui.StatusTag
import ge.usltd.autoconnect.ui.StatusUiState
import ge.usltd.autoconnect.ui.components.PanelCard
import ge.usltd.autoconnect.ui.components.PanelDivider
import ge.usltd.autoconnect.ui.components.SectionHeader
import ge.usltd.autoconnect.ui.components.StatusBadge
import ge.usltd.autoconnect.ui.components.SwitchSettingRow
import ge.usltd.autoconnect.ui.components.autoConnectSwitchColors
import ge.usltd.autoconnect.ui.theme.AutoConnectColors

@Composable
fun StatusScreen(
    state: StatusUiState,
    onToggleAutoConnect: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onSetFastMode: (Boolean) -> Unit,
    onToggleBackgroundLogin: (Boolean) -> Unit,
    onToggleStartOnBoot: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (state.statusTag) {
        StatusTag.ONLINE -> AutoConnectColors.Green
        StatusTag.VERIFYING, StatusTag.WORKING, StatusTag.WAITING -> AutoConnectColors.Blue
        StatusTag.SIGN_IN, StatusTag.RETRY -> AutoConnectColors.Amber
        StatusTag.INACTIVE -> AutoConnectColors.Red
        StatusTag.IDLE -> AutoConnectColors.Muted
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PanelCard {
            SectionHeader(
                icon = Icons.Filled.Wifi,
                title = stringResource(R.string.section_wifi_status),
                trailing = {
                    StatusBadge(
                        label = state.statusTag.label,
                        color = badgeColor,
                        modifier = Modifier.testTag("status_badge")
                    )
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = state.statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("status_message")
                )
                AnimatedVisibility(
                    visible = state.canRetry,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AutoConnectColors.Button,
                            contentColor = AutoConnectColors.Blue
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_retry),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        PanelCard {
            SwitchSettingRow(
                icon = Icons.Filled.PowerSettingsNew,
                label = stringResource(R.string.option_auto_connect),
                checked = state.enabled,
                onCheckedChange = onToggleAutoConnect,
                testTag = "auto_connect_switch"
            )
            PanelDivider()
            ModeRow(
                fastMode = state.fastMode,
                onSetFastMode = onSetFastMode
            )
            PanelDivider()
            SwitchSettingRow(
                icon = Icons.Filled.Layers,
                label = stringResource(R.string.option_background_signin),
                checked = state.backgroundLogin,
                onCheckedChange = onToggleBackgroundLogin,
                testTag = "background_signin_switch"
            )
            PanelDivider()
            SwitchSettingRow(
                icon = Icons.Filled.RestartAlt,
                label = stringResource(R.string.option_start_on_boot),
                checked = state.startOnBoot,
                onCheckedChange = onToggleStartOnBoot,
                testTag = "start_on_boot_switch"
            )
        }
    }
}

@Composable
private fun ModeRow(
    fastMode: Boolean,
    onSetFastMode: (Boolean) -> Unit
) {
    val modeDesc = stringResource(R.string.mode_accessibility_desc)
    val stateDesc = if (fastMode) stringResource(R.string.mode_fast) else stringResource(R.string.mode_normal)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Bolt,
            contentDescription = null,
            tint = AutoConnectColors.Blue,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.option_signin_mode),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onSetFastMode(false) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp)
                .testTag("mode_normal_label"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.mode_normal),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (fastMode) AutoConnectColors.Muted else AutoConnectColors.Blue
            )
        }
        Switch(
            checked = fastMode,
            onCheckedChange = onSetFastMode,
            colors = autoConnectSwitchColors(),
            modifier = Modifier
                .semantics {
                    contentDescription = modeDesc
                    stateDescription = stateDesc
                }
                .testTag("signin_mode_switch")
        )
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onSetFastMode(true) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp)
                .testTag("mode_fast_label"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.mode_fast),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (fastMode) AutoConnectColors.Blue else AutoConnectColors.Muted
            )
        }
    }
}
