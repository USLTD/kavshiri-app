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

    @Test fun pausedDashboardHasReadableText() {
        compose.setContent {
            WifiAutoConnectorTheme {
                AppShell(
                    state = MainUiState(events = listOf(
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
        val preview = File("build/reports/paused.png")
        preview.parentFile?.mkdirs()
        preview.outputStream().use {
            Bitmap.createScaledBitmap(bitmap, 412, 892, true).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        for (label in listOf("Wi-Fi AutoConnector", "Tbilisi Loves You", "Monitor stopped")) {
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
