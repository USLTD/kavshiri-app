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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import ge.usltd.autoconnect.adaptor.LoginMode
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

    private val profile get() = File("../extensions/tbilisi-loves-you.json").readText()

    @Test fun privateOnlyLifecycle() {
        val c = compose.activity
        val prefs = State.prefs(c)
        prefs.edit().putBoolean("enabled", true).putBoolean("fastAuthorized", true)
            .putBoolean("adapter.enabled.ge.tbilisi.loves-you", true).apply()
        Adapters.reconcile(c)
        assertTrue(Adapters.entries(c).isEmpty())
        assertFalse(prefs.getBoolean("enabled", true))
        assertNull(Adapters.match(c, "Tbilisi Loves You", true))
        Adapters.install(c, profile)
        assertFalse(Adapters.entries(c).single().enabled)
        assertTrue(runCatching { Adapters.install(c, profile) }.isFailure)
        assertNull(Adapters.match(c, "Tbilisi Loves You", true))
        val entry = Adapters.entries(c).single()
        Adapters.save(c, entry.copy(enabled = true, mode = LoginMode.VISIBLE))
        assertEquals(LoginMode.VISIBLE, Adapters.match(c, "Tbilisi Loves You", true)?.mode)
        assertNull(Adapters.match(c, "Tbilisi Loves You", false))
        prefs.edit().putBoolean("enabled", true).apply()
        Adapters.remove(c, entry.adapter)
        assertFalse(prefs.getBoolean("enabled", true))
        assertTrue(Adapters.entries(c).isEmpty())
        Adapters.install(c, profile)
        assertEquals(LoginMode.NORMAL, Adapters.entries(c).single().mode)
        assertFalse(Adapters.anyEnabled(c))
    }

    @Test fun onlineDashboardHasReadableText() = checkScreen(true)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun noBundledProfiles() = checkScreen(false)

    @Test
    @Config(qualifiers = "w320dp-h700dp-xhdpi")
    fun narrowDashboard() = checkScreen(true, narrow = true)

    private fun checkScreen(online: Boolean, narrow: Boolean = false) {
        val tab = androidx.compose.runtime.mutableStateOf(AppTab.STATUS)
        val status = if (online) StatusUiState(enabled = true,
            extensions = listOf(AdapterEntry(Adapters.parse(profile), true, LoginMode.NORMAL)),
            statusTag = StatusTag.ONLINE, statusText = "Connected — Android validated",
            wifi = WifiSnapshot(InternetState.VALIDATED, "Tbilisi Loves You", true, 5180, -57, 866, "192.168.1.42"))
        else StatusUiState(wifi = WifiSnapshot(InternetState.DISCONNECTED))
        val events = if (online) listOf(
            MonitorEvent("13:51:08", "Internet validated", EventType.ONLINE),
            MonitorEvent("13:51:07", "HTTPS 204", EventType.ONLINE, "5.76 s after Continue"),
            MonitorEvent("13:51:02", "Sign-in started", EventType.AUTH, "Normal"),
            MonitorEvent("13:51:01", "Portal detected", EventType.PORTAL, "Cambium"),
            MonitorEvent("13:51:00", "Wi-Fi connected", EventType.WIFI),
            MonitorEvent("13:47:21", "Wi-Fi disconnected", EventType.WIFI),
            MonitorEvent("13:47:14", "Retry cooldown", EventType.WARNING),
            MonitorEvent("13:47:12", "Portal page failed", EventType.ERROR),
            MonitorEvent("13:47:09", "Sign-in started", EventType.AUTH),
            MonitorEvent("13:47:05", "Wi-Fi connected", EventType.WIFI),
            MonitorEvent("13:46:58", "Monitor started", EventType.MONITOR)
        ).map { it.copy(day = java.time.LocalDate.now().toString()) } else emptyList()
        val diagnostics = DiagnosticsUiState(rows = listOf(
            Diagnostics.Row("Precise location", "Granted", Diagnostics.GOOD),
            Diagnostics.Row("Location services", "On", Diagnostics.GOOD),
            Diagnostics.Row("Notifications", "Allowed", Diagnostics.GOOD),
            Diagnostics.Row("Battery exemption", "Not granted", Diagnostics.WARN)
        ))
        compose.setContent {
            WifiAutoConnectorTheme {
                AppShell(
                    state = MainUiState(activeTab = tab.value, status = status, events = events, diagnostics = diagnostics),
                    onSelectTab = { tab.value = it }, onOpenSettings = {}, onToggleAutoConnect = {},
                    onRetry = {}, onToggleBackgroundLogin = {}, onToggleStartOnBoot = {},
                    onToggleDiagnosticsFilter = {}, hasDiagnosticAction = { false },
                    onDiagnosticClick = {}, onCopyLogs = {}, onExportLogs = {},
                    onSnapshot = {}, onClearLogs = {}, onFollowChange = {}, onOlderLogs = {},
                    onNewerLogs = {}, onLatestLogs = {}, onTogglePrereleases = {},
                    onCheckUpdates = {}, onDownloadOrInstall = {}
                )
            }
        }
        val updates = compose.onNodeWithTag("app_updates_button", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val settings = compose.onNodeWithTag("app_settings_button", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals("Updates directly before Settings", updates.right, settings.left, 1f)
        fun capture(name: String): Bitmap {
            // Draw the Compose host directly. Robolectric has no hardware PixelCopy callback.
            val bitmap = compose.runOnIdle {
                val view = compose.activity.findViewById<android.view.View>(android.R.id.content)
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }
            val preview = File("build/reports", "$name.png")
            preview.parentFile?.mkdirs()
            preview.outputStream().use {
                Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            return bitmap
        }
        val bitmap = capture(if (narrow) "narrow" else if (online) "online" else "setup")
        val labels = if (online) listOf("AutoConnector", "Tbilisi Loves You", "Internet validated")
            else listOf("AutoConnector", "No extensions installed", "No Wi-Fi connection")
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
        if (online) {
            compose.onNodeWithText("Android validated").assertDoesNotExist()
            if (narrow) compose.onNodeWithContentDescription("Issues").performClick()
            else compose.onNodeWithText("Issues").performClick()
            compose.onNodeWithText("Portal page failed").assertIsDisplayed()
            compose.onNodeWithText("Internet validated").assertDoesNotExist()
            compose.onNode(hasSetTextAction()).performTextInput("offline")
            compose.onNodeWithText("No matching events").assertIsDisplayed()
            compose.onNodeWithTag("tab_adapters", useUnmergedTree = true).performTouchInput { click() }
            compose.onNodeWithText("Private").assertIsDisplayed()
            compose.onNodeWithText("Visible only").assertIsDisplayed()
            if (!narrow) capture("extensions")
        } else {
            compose.onNodeWithText("Tbilisi Loves You").assertDoesNotExist()
            compose.onNodeWithTag("auto_connect_switch").assertDoesNotExist()
            compose.onNodeWithText("Import JSON").assertIsDisplayed()
        }
    }
}
