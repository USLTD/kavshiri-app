package ge.usltd.kavshiri.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import ge.usltd.kavshiri.AdapterEntry
import ge.usltd.kavshiri.adaptor.LoginMode
import ge.usltd.kavshiri.ui.components.StatusBadge
import ge.usltd.kavshiri.ui.theme.AutoConnectColors as C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val shape = RoundedCornerShape(7.dp)

@Composable
private fun ModeIcon(mode: LoginMode) {
    val (icon, accent) = when (mode.icon) {
        "bolt" -> Icons.Filled.Bolt to C.Amber
        "eye" -> Icons.Filled.Visibility to C.Purple
        "shield" -> Icons.Filled.Shield to C.Blue
        "timer" -> Icons.Filled.Timer to C.Green
        "wifi" -> Icons.Filled.Wifi to C.Cyan
        "lock" -> Icons.Filled.Lock to C.Green
        "star" -> Icons.Filled.Star to C.Amber
        "moon" -> Icons.Filled.DarkMode to C.Purple
        "cloud" -> Icons.Filled.Cloud to C.Cyan
        else -> Icons.Filled.Extension to C.Purple
    }
    Icon(icon, null, Modifier.size(19.dp), accent)
}

@Composable
fun ModePicker(entry: AdapterEntry, select: (LoginMode) -> Unit) {
    val catalog = entry.choices
    if (catalog.all.size == 1) return
    var open by remember(catalog) { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    val window = LocalWindowInfo.current.containerSize
    val top = insets.getTop(density)
    val bottom = window.height - insets.getBottom(density)
    val available = bottom - top
    val gap = with(density) { 4.dp.roundToPx() }
    val position = remember(gap, top, bottom) { ModePosition(gap, top, bottom) }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mode_picker")
            .semantics {
                contentDescription = "Sign-in mode"
                stateDescription = if (open) "Expanded" else "Collapsed"
            }
            .clickable(role = Role.DropdownList, onClickLabel = "Choose mode") { open = true },
            contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth().background(C.Surface, shape)
                .border(1.dp, if (open) C.Blue else C.Line, shape)
                .heightIn(min = 40.dp).padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ModeIcon(entry.mode)
                Text(entry.mode.label, Modifier.weight(1f), color = C.Ink, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                StatusBadge(catalog.all.size.toString(), C.Blue,
                    Modifier.clearAndSetSemantics { contentDescription = "${catalog.all.size} modes" },
                    Icons.AutoMirrored.Filled.List)
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    null, Modifier.size(20.dp), C.Blue)
            }
        }
        if (open && width > 0) {
            Popup(popupPositionProvider = position, onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true)) {
                Surface(Modifier.width(with(density) { width.toDp() })
                    .heightIn(max = with(density) { (available - gap * 2).toDp().coerceIn(112.dp, 348.dp) }),
                    color = C.Surface, shape = shape, border = BorderStroke(1.dp, C.Line),
                    shadowElevation = 10.dp) {
                    ModeMenu(entry) { chosen ->
                        open = false
                        if (entry.mode.name != chosen.name) select(chosen)
                    }
                }
            }
        }
    }
}

// A focused popup can move above its anchor or over it when the keyboard opens.
private class ModePosition(private val gap: Int, private val safeTop: Int, private val safeBottom: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
        layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val top = safeTop + gap
        val bottom = minOf(windowSize.height, safeBottom) - gap
        val below = anchorBounds.bottom
        val above = anchorBounds.top - popupContentSize.height
        val last = (bottom - popupContentSize.height).coerceAtLeast(top)
        val y = when {
            below <= last -> below
            above >= top -> above
            else -> last
        }
        val x = anchorBounds.left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        return IntOffset(x, y.coerceAtLeast(top))
    }
}

@Composable
private fun ModeMenu(entry: AdapterEntry, choose: (LoginMode) -> Unit) {
    val catalog = entry.choices
    var query by remember(catalog) { mutableStateOf("") }
    // Never let a stale result be selected while a subsequent query is being filtered.
    var results by remember(catalog, query) {
        mutableStateOf<List<LoginMode>?>(if (query.isBlank()) catalog.all else null)
    }
    LaunchedEffect(catalog, query) {
        if (query.isNotBlank()) {
            results = withContext(Dispatchers.Default) { catalog.search(query) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(1.dp)) {
        if (catalog.searchable) {
            val focus = LocalFocusManager.current
            TextField(query, { query = it }, Modifier.fillMaxWidth().testTag("mode_search"),
                singleLine = true, placeholder = { Text("Search modes", color = C.Muted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(20.dp), C.Blue) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        results?.let {
                            Text(if (query.isBlank()) "${it.size}" else "${it.size}/${catalog.all.size}",
                                color = C.Cyan, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                        }
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, "Clear search", Modifier.size(19.dp), C.Muted)
                        }
                    }
                },
                colors = TextFieldDefaults.colors(focusedContainerColor = C.Background,
                    unfocusedContainerColor = C.Background, unfocusedIndicatorColor = C.Line),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
        }
        val rows = results
        when {
            rows == null -> Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            rows.isEmpty() -> Text("No matching modes", Modifier.padding(16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, color = C.Muted, fontSize = 14.sp)
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).selectableGroup(),
                state = rememberLazyListState(if (query.isBlank()) catalog.position(entry.mode.name) else 0)) {
                items(rows, key = { it.name }) { mode ->
                    val active = entry.mode.name == mode.name
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .background(if (active) C.tint(C.Blue) else Color.Transparent)
                        .selectable(active, role = Role.RadioButton) { choose(mode) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModeIcon(mode)
                        Text(mode.label, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 19.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = C.Ink)
                        if (active) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), C.Blue)
                    }
                }
            }
        }
    }
}
