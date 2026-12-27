package ge.usltd.autoconnect

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ge.usltd.autoconnect.ui.*
import ge.usltd.autoconnect.ui.theme.WifiAutoConnectorTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashboardRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun pausedDashboardHasReadableText() {
        compose.setContent {
            WifiAutoConnectorTheme {
                AppShell(
                    state = MainUiState(events = listOf(
                        MonitorEvent("08:32:25", "Monitor stopped", EventType.MONITOR)
                    )),
                    onSelectTab = {}, onOpenSettings = {}, onToggleAutoConnect = {},
                    onRetry = {}, onToggleBackgroundLogin = {}, onToggleStartOnBoot = {},
                    onToggleDiagnosticsFilter = {}, hasDiagnosticAction = { false },
                    onDiagnosticClick = {}, onCopyLogs = {}, onExportLogs = {},
                    onSnapshot = {}, onClearLogs = {}, onFollowChange = {}, onOlderLogs = {},
                    onNewerLogs = {}, onLatestLogs = {}, onTogglePrereleases = {},
                    onCheckUpdates = {}, onDownloadOrInstall = {}
                )
            }
        }
        // Semantics alone passed even when labels were black on black.
        for (label in listOf("Wi-Fi AutoConnector", "Tbilisi Loves You", "Monitor stopped")) {
            val pixels = compose.onNodeWithText(label, useUnmergedTree = true)
                .assertIsDisplayed().captureToImage().toPixelMap()
            var ink = 0
            for (x in 0 until pixels.width) for (y in 0 until pixels.height) {
                val pixel = pixels[x, y]
                if (pixel.alpha > .8f && pixel.red > .7f && pixel.green > .7f && pixel.blue > .7f) ink++
            }
            assertTrue("No light foreground for $label ($ink pixels)", ink > 20)
        }
        compose.onNode(hasSetTextAction()).performTextInput("offline")
        compose.onNodeWithText("No matching events").assertIsDisplayed()
    }
}
