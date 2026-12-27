package ge.usltd.kavshiri

import androidx.activity.ComponentActivity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ge.usltd.kavshiri.ui.*
import ge.usltd.kavshiri.ui.screens.ModePicker
import ge.usltd.kavshiri.ui.theme.KavshiriTheme
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import ge.usltd.kavshiri.adaptor.LoginMode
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

    @Test fun unknownPrivateFilesStayInactive() {
        val c = compose.activity
        val prefs = State.prefs(c)
        prefs.edit().clear().putBoolean("enabled", true)
            .putStringSet("approved.apk.digests", setOf("0".repeat(64))).apply()
        Adapters.reconcile(c)
        assertTrue(Adapters.entries(c).isEmpty())
        assertFalse(prefs.getBoolean("enabled", true))
        assertNull(Adapters.match(c, "Tbilisi Loves You", true))
        assertTrue(Adapters.hasUnavailable())
        Adapters.removeUnavailable(c)
        assertFalse(Adapters.hasUnavailable())
    }

    @Test fun onlineDashboardHasReadableText() = checkScreen(true)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun noBundledProfiles() = checkScreen(false)

    @Test
    @Config(qualifiers = "w320dp-h700dp-xhdpi")
    fun narrowDashboard() = checkScreen(true, narrow = true)

    @Test fun pickerAdaptsToExtensionAndFindsOffscreenModes() {
        val many = List(10_000) { LoginMode("id_$it", "Guest $it", "lock") }
        fun entry(count: Int) = AdapterEntry(Fixture, true, many.first(), Fixture.info,
            ModeCatalog(many.take(count)))
        val current = androidx.compose.runtime.mutableStateOf(entry(1))
        compose.setContent {
            KavshiriTheme {
                ModePicker(current.value) { current.value = current.value.copy(mode = it) }
            }
        }
        val picker = compose.onNodeWithTag("mode_picker")
        val search = compose.onNodeWithTag("mode_search")
        picker.assertDoesNotExist()
        compose.runOnIdle { current.value = entry(6) }
        picker.performClick()
        search.assertDoesNotExist()
        compose.onNodeWithText("Guest 1").performClick()
        compose.runOnIdle { assertEquals("id_1", current.value.mode.name) }
        compose.runOnIdle { current.value = entry(10_000) }
        picker.performClick()
        search.assertIsDisplayed().performTextInput("no such mode")
        fun awaitText(label: String) {
            compose.waitUntil(5000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        }
        awaitText("No matching modes")
        compose.onNodeWithContentDescription("Clear search").performClick()
        search.performTextInput("guest 9999")
        awaitText("Guest 9999")
        compose.onNodeWithText("Guest 9999").performClick()
        search.assertDoesNotExist()
        compose.runOnIdle { assertEquals("id_9999", current.value.mode.name) }
        picker.performClick()
        compose.onNode(isSelected() and hasText("Guest 9999")).assertIsDisplayed()
    }

    @Test fun searchMenuOverActivity() = checkScreen(true, count = 24)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun noSelectorForOneMode() = checkScreen(true, count = 1)

    private fun checkScreen(online: Boolean, narrow: Boolean = false, count: Int = 3) {
        val modes = when (count) {
            1 -> Fixture.modes.take(1)
            3 -> Fixture.modes
            else -> listOf(
                LoginMode("city", "City guest", "shield"),
                LoginMode("commuter", "Commuter", "wifi"),
                LoginMode("evening", "Evening shift", "moon"),
                LoginMode("guest", "Guest pass", "star"),
                LoginMode("short", "Guest pass · 30 min", "timer"),
                LoginMode("quiet", "Quiet hours", "moon"),
                LoginMode("staff", "Staff access for the afternoon shift at the international terminal", "lock")
            ) + List(count - 7) { LoginMode("profile_$it", "Profile $it", "cloud") }
        }
        val fixture = AdapterEntry(Fixture, true, modes.first(), Fixture.info, ModeCatalog(modes))
        val tab = androidx.compose.runtime.mutableStateOf(AppTab.STATUS)
        val status = if (online) StatusUiState(enabled = true,
            extensions = listOf(fixture),
            statusTag = StatusTag.ONLINE, statusText = "Connected — Android validated",
            wifi = WifiSnapshot(InternetState.VALIDATED, "Tbilisi Loves You", true, 5180, -57, 866, "192.168.1.42"))
        else StatusUiState(wifi = WifiSnapshot(InternetState.DISCONNECTED))
        val events = if (online) listOf(
            MonitorEvent("13:51:08", "Internet validated", EventType.ONLINE),
            MonitorEvent("13:51:07", "HTTPS 204", EventType.ONLINE, "5.76 s after Continue"),
            MonitorEvent("13:51:02", "Sign-in started", EventType.AUTH, if (count == 1) "" else fixture.mode.label),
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
            KavshiriTheme {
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
        fun capture(name: String, overlay: android.view.View? = null): Bitmap {
            // Draw the Compose host directly. Robolectric has no hardware PixelCopy callback.
            val bitmap = compose.runOnIdle {
                val view = compose.activity.findViewById<android.view.View>(android.R.id.content)
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    val canvas = Canvas(it)
                    view.draw(canvas)
                    if (overlay != null) {
                        val origin = IntArray(2)
                        val anchor = IntArray(2)
                        view.getLocationOnScreen(origin)
                        overlay.getLocationOnScreen(anchor)
                        canvas.translate((anchor[0] - origin[0]).toFloat(), (anchor[1] - origin[1]).toFloat())
                        overlay.draw(canvas)
                    }
                }
            }
            val preview = File("build/reports", "$name.png")
            preview.parentFile?.mkdirs()
            preview.outputStream().use {
                Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            return bitmap
        }
        if (count == 1) {
            compose.onNodeWithTag("mode_picker").assertDoesNotExist()
            compose.onNodeWithText("Normal").assertDoesNotExist()
            capture("single")
            compose.onNodeWithTag("tab_adapters", useUnmergedTree = true).performTouchInput { click() }
            compose.onNodeWithTag("mode_picker").assertDoesNotExist()
            return
        }
        if (count > 6) {
            compose.onNodeWithTag("mode_picker").performClick()
            val search = compose.onNodeWithTag("mode_search").assertIsDisplayed()
            val popup = search.fetchSemanticsNode().root as? android.view.View
            capture("searchable", popup)
            search.performTextInput("afternoon")
            val longLabel = modes[6].label
            compose.waitUntil(5000) { compose.onAllNodesWithText(longLabel).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(longLabel).assertIsDisplayed()
            capture("filtered", popup)
            return
        }
        val bitmap = capture(if (narrow) "narrow" else if (online) "online" else "setup")
        val labels = if (online) listOf("Kavshiri", "Tbilisi Loves You", "Internet validated")
            else listOf("Kavshiri", "No extensions installed", "No Wi-Fi connection")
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
            compose.onNodeWithTag("mode_picker").assertIsDisplayed()
            if (!narrow) capture("extensions")
            compose.onNodeWithTag("mode_picker").performClick()
            compose.onNodeWithTag("mode_search").assertDoesNotExist()
            compose.onNodeWithText("Visible only").assertIsDisplayed()
        } else {
            compose.onNodeWithText("Tbilisi Loves You").assertDoesNotExist()
            compose.onNodeWithTag("auto_connect_switch").assertDoesNotExist()
            compose.onNodeWithText("Import APK").assertIsDisplayed()
            compose.onNodeWithText("Browse").assertIsDisplayed()
            compose.onNodeWithText("Portal capture").assertIsDisplayed()
        }
    }
}
