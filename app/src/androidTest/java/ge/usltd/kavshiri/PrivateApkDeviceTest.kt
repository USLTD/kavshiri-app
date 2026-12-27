package ge.usltd.kavshiri

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import ge.usltd.kavshiri.capture.CaptureActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** The signed fixture is downloaded only for androidTest on a disposable CI emulator. */
@RunWith(AndroidJUnit4::class)
class PrivateApkDeviceTest {
    @Test fun privateInstallAndRemove() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val file = inst.context.assets.open("sample.apk")
        assertEquals("ge.usltd.kavshiri", ctx.packageName)
        assertTrue(Adapters.entries(ctx).isEmpty())
        val pending = file.use { PrivateApks.fromFile(ctx, it) }
        assertEquals("492a5624a74319b52c52134335b6aa70bd359dcb83d5de2e67b31b31edfee618", pending.info.sha256)
        assertEquals("1ec9af77bd40481670433e6f913a7707add02d7f64bf2346682e7ab8646d1396", pending.info.signer)
        assertFalse(pending.file.canWrite())
        assertTrue(Adapters.entries(ctx).isEmpty())
        Adapters.install(ctx, pending)
        val entry = Adapters.entries(ctx).single()
        try {
            assertFalse(entry.enabled)
            assertNull(Adapters.match(ctx, entry.info.name, true))
            assertEquals(listOf("normal", "fast", "visible"), entry.adapter.modes.map { it.name })
            val choice = entry.choices.all.last()
            Adapters.save(ctx, entry.copy(enabled = true, mode = choice))
            val saved = Adapters.entries(ctx).single()
            assertSame(entry.choices, saved.choices)
            assertEquals(choice, saved.mode)
            Adapters.save(ctx, saved.copy(mode = choice.copy(name = "unknown")))
            assertEquals(choice, Adapters.entries(ctx).single().mode)
            Adapters.save(ctx, saved.copy(enabled = false))
            assertEquals(choice, Adapters.entries(ctx).single().mode)
            Adapters.save(ctx, saved.copy(enabled = true))
            assertTrue(Adapters.match(ctx, entry.info.name, true)!!.mode.visibleOnly)
            assertNull(Adapters.match(ctx, "Other", true))
            assertNull(Adapters.match(ctx, entry.info.name, false))
            @Suppress("DEPRECATION")
            assertTrue(runCatching { ctx.packageManager.getPackageInfo(entry.info.pkg, 0) }
                .exceptionOrNull() is PackageManager.NameNotFoundException)
        } finally {
            Adapters.remove(ctx, entry.adapter)
        }
        assertFalse(Adapters.anyEnabled(ctx))
        assertTrue(Adapters.entries(ctx).isEmpty())
    }

    @Test fun captureIsInternalAndOpensWithoutAnExtension() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val i = Intent(ctx, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        @Suppress("DEPRECATION")
        assertFalse(ctx.packageManager.getActivityInfo(i.component!!, 0).exported)
        val activity = inst.startActivitySync(i)
        inst.waitForIdleSync()
        assertTrue(activity is CaptureActivity)
        inst.runOnMainSync { activity.finish() }
    }
}
