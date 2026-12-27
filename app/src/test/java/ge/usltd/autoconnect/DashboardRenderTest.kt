package ge.usltd.autoconnect

import androidx.activity.ComponentActivity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.File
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

    @Test fun pausedDashboardHasReadableText() = checkScreen(false)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun onlineDashboardHasReadableText() = checkScreen(true)

    private fun checkScreen(online: Boolean) {
        val status = if (online) StatusUiState(enabled = true, network = "Tbilisi Loves You",
            statusTag = StatusTag.ONLINE, statusText = "Connected — Android validated",
            signal = -57, frequency = 5180, speed = 866, address = "192.168.1.42")
        else StatusUiState()
        compose.setContent {
            WifiAutoConnectorTheme {
                AppShell(
                    state = MainUiState(status = status, updates = UpdatesUiState(installedLabel = "1.8.0-dev"), events = listOf(
                        MonitorEvent("08:32:25", "Monitor stopped", EventType.MONITOR),
                        MonitorEvent("08:32:21", "Wi-Fi network lost", EventType.WIFI),
                        MonitorEvent("08:31:23", "Authentication started", EventType.AUTH),
                        MonitorEvent("08:31:22", "Portal detected", EventType.PORTAL)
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
        // Draw the Compose host directly. Robolectric has no hardware PixelCopy callback.
        val bitmap = compose.runOnIdle {
            val view = compose.activity.findViewById<android.view.View>(android.R.id.content)
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }
        val preview = File("build/reports", if (online) "online.png" else "paused.png")
        preview.parentFile?.mkdirs()
        preview.outputStream().use {
            Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val labels = listOf("Wi-Fi AutoConnector", "Tbilisi Loves You", "Monitor stopped")
        for (label in labels) {
            val bounds = compose.onNodeWithText(label, useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            var ink = 0
            for (x in bounds.left.toInt() until bounds.right.toInt()) for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) > 200 && Color.red(pixel) > 175 &&
                    Color.green(pixel) > 175 && Color.blue(pixel) > 175) ink++
            }
            assertTrue("No light foreground for $label ($ink pixels)", ink > 20)
        }
        compose.onNode(hasSetTextAction()).performTextInput("offline")
        compose.onNodeWithText("No matching events").assertIsDisplayed()
    }
}
