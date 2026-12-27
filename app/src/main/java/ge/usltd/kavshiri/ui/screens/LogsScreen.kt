package ge.usltd.kavshiri.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ge.usltd.kavshiri.R
import ge.usltd.kavshiri.ui.LogsUiState
import ge.usltd.kavshiri.ui.components.autoConnectSwitchColors
import ge.usltd.kavshiri.ui.theme.AutoConnectColors
import ge.usltd.kavshiri.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun LogsScreen(
    state: LogsUiState,
    onCopy: (String) -> Unit,
    onExport: () -> Unit,
    onSnapshot: () -> Unit,
    onClear: () -> Unit,
    onFollowChange: (Boolean) -> Unit,
    onOlder: () -> Unit,
    onNewer: () -> Unit,
    onLatest: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClear by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val coloredLog = remember(state.text) { colorizeLog(state.text) }

    LaunchedEffect(state.text, state.follow) {
        if (state.follow) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(stringResource(R.string.logs_clear_title)) },
            text = { Text(stringResource(R.string.logs_clear_message)) },
            dismissButton = {
                TextButton(
                    onClick = { confirmClear = false },
                    modifier = Modifier.testTag("clear_logs_cancel")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClear()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = AutoConnectColors.Red),
                    modifier = Modifier.testTag("clear_logs_confirm")
                ) {
                    Text(stringResource(R.string.logs_clear))
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LogActionButton(
                icon = Icons.Filled.ContentCopy,
                label = stringResource(R.string.logs_copy),
                description = stringResource(R.string.logs_copy_desc),
                onClick = { onCopy(state.text) },
                testTag = "logs_copy_button",
                modifier = Modifier.weight(1f)
            )
            LogActionButton(
                icon = Icons.Filled.Download,
                label = stringResource(R.string.logs_export),
                description = stringResource(R.string.logs_export_desc),
                onClick = onExport,
                testTag = "logs_export_button",
                modifier = Modifier.weight(1f)
            )
            LogActionButton(
                icon = Icons.AutoMirrored.Filled.Assignment,
                label = stringResource(R.string.logs_snapshot),
                description = stringResource(R.string.logs_snapshot_desc),
                onClick = onSnapshot,
                testTag = "logs_snapshot_button",
                modifier = Modifier.weight(1f)
            )
            LogActionButton(
                icon = Icons.Filled.Delete,
                label = stringResource(R.string.logs_clear),
                description = stringResource(R.string.logs_clear_desc),
                onClick = { confirmClear = true },
                testTag = "logs_clear_button",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ge.usltd.kavshiri.ui.components.StatusBadge(
                label = when {
                    state.isHistory -> stringResource(R.string.logs_label_history)
                    state.follow -> stringResource(R.string.logs_label_live)
                    else -> stringResource(R.string.logs_label_paused)
                },
                color = when {
                    state.isHistory -> AutoConnectColors.Amber
                    state.follow -> AutoConnectColors.Green
                    else -> AutoConnectColors.Muted
                },
                icon = if (state.follow) Icons.Filled.VerticalAlignBottom else Icons.Filled.KeyboardArrowUp
            )
            ge.usltd.kavshiri.capture.CaptureShortcut()
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.logs_follow),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = state.follow,
                onCheckedChange = onFollowChange,
                colors = autoConnectSwitchColors(),
                modifier = Modifier.testTag("logs_follow_switch")
            )
        }

        AnimatedVisibility(visible = state.hasOlder || state.hasNewer || !state.follow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.hasOlder) {
                    PaginationButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        label = stringResource(R.string.logs_older),
                        onClick = onOlder,
                        testTag = "logs_older_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (state.hasNewer) {
                    PaginationButton(
                        icon = Icons.Filled.KeyboardArrowDown,
                        label = stringResource(R.string.logs_newer),
                        onClick = onNewer,
                        testTag = "logs_newer_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!state.follow || state.isHistory) {
                    PaginationButton(
                        icon = Icons.Filled.VerticalAlignBottom,
                        label = stringResource(R.string.logs_latest),
                        onClick = onLatest,
                        testTag = "logs_latest_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(AutoConnectColors.LogBg)
                .border(1.dp, AutoConnectColors.Line, RoundedCornerShape(8.dp))
                .pointerInput(state.follow) {
                    detectTapGestures(onPress = {
                        if (state.follow) onFollowChange(false)
                        tryAwaitRelease()
                    })
                }
        ) {
            if (state.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.logs_empty),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AutoConnectColors.Muted,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                )
            } else {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = coloredLog,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = AutoConnectColors.Ink,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun LogActionButton(
    icon: ImageVector,
    label: String,
    description: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(testTag),
        shape = RoundedCornerShape(8.dp),
        color = AutoConnectColors.Button,
        border = BorderStroke(1.dp, AutoConnectColors.Line.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AutoConnectColors.Blue,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = AutoConnectColors.Blue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PaginationButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AutoConnectColors.Button,
            contentColor = AutoConnectColors.Blue
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
    }
}

private fun colorizeLog(value: String): AnnotatedString = buildAnnotatedString {
    append(value)
    var start = 0
    while (start < value.length) {
        var end = value.indexOf('\n', start)
        if (end < 0) end = value.length
        if (end > start) {
            val lower = value.substring(start, end).lowercase(Locale.ROOT)
            val color = when {
                lower.contains("console error") ||
                    lower.contains("exception") ||
                    lower.contains("timed out") ||
                    lower.contains("failed") ||
                    lower.contains("webview error") ||
                    lower.contains("http 400") -> AutoConnectColors.Red
                lower.contains("https 204") ||
                    lower.contains("android validated") ||
                    lower.contains("http 204") -> AutoConnectColors.Green
                lower.contains("console warning") ||
                    lower.contains("fallback") ||
                    lower.contains("cooldown") ||
                    lower.contains("retry") -> AutoConnectColors.Amber
                lower.contains("[diag]") -> AutoConnectColors.Muted
                lower.contains("status:") ||
                    lower.contains("request ") ||
                    lower.contains("portal completion") -> AutoConnectColors.Blue
                else -> AutoConnectColors.Ink
            }
            addStyle(SpanStyle(color = color), start, end)
        }
        start = end + 1
    }
}
