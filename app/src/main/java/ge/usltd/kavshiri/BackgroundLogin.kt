package ge.usltd.kavshiri

import ge.usltd.kavshiri.adaptor.LoginMode
import android.app.Presentation
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.FrameLayout

/** Own-content-only display: no screen capture, overlay, or Activity launch. */
internal class BackgroundLogin(
    private val service: MonitorService,
    private val id: Long
) {
    private val ui = Handler(Looper.getMainLooper())
    private var display: VirtualDisplay? = null
    private var sink: ImageReader? = null
    private var presentation: Presentation? = null
    private var engine: LoginEngine? = null
    private var wake: PowerManager.WakeLock? = null
    private var done = false

    fun start(network: Network, mode: LoginMode) {
        try {
            val pm = service.getSystemService(PowerManager::class.java)
            wake = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AutoConnect:login")?.apply {
                setReferenceCounted(false)
                acquire(60_000L)
            }
            val dm = service.resources.displayMetrics
            // Keep phone-like CSS viewport, while bounding off-screen framebuffer memory.
            val density = dm.densityDpi.coerceIn(160, 320)
            val width = Math.round(420 * density / 160f).coerceAtLeast(360)
            val height = Math.round(760 * density / 160f)

            val imageSink = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            sink = imageSink
            imageSink.setOnImageAvailableListener({ reader ->
                try {
                    reader.acquireLatestImage()?.close()
                } catch (_: IllegalStateException) {
                }
            }, ui)

            val manager = service.getSystemService(DisplayManager::class.java)
            val vd = manager?.createVirtualDisplay(
                "AutoConnect private browser",
                width,
                height,
                density,
                imageSink.surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
                object : VirtualDisplay.Callback() {
                    override fun onStopped() {
                        if (!done) abort("Background host: display stopped")
                    }
                },
                ui
            )
            if (vd?.display == null) {
                throw IllegalStateException("No private display returned")
            }
            display = vd

            val pres = Presentation(service, vd.display)
            presentation = pres
            val browser = FrameLayout(pres.context)
            pres.setContentView(browser)
            pres.setOnDismissListener {
                if (!done) abort("Background host: presentation dismissed")
            }
            pres.show()
            State.log(
                service,
                "[attempt $id] Private presentation shown; display=${vd.display.displayId}; " +
                    "size=${width}x$height; density=$density"
            )

            val ready = object : Runnable {
                var tries = 0
                override fun run() {
                    if (done) return
                    if (!MonitorService.owns(id)) {
                        abort("Background host: expired request")
                        return
                    }
                    if (browser.isAttachedToWindow && browser.width > 0 && browser.height > 0) {
                        State.log(
                            service,
                            "[attempt $id] Background window attached; " +
                                "size=${browser.width}x${browser.height}; " +
                                "visibility=${browser.windowVisibility}"
                        )
                        try {
                            engine = LoginEngine(
                                pres.context,
                                browser,
                                id,
                                network,
                                mode,
                                object : LoginEngine.Host {
                                    override fun stage(line: String) {}
                                    override fun state(value: String) {}
                                    override fun result(ok: Boolean, reason: String) {
                                        finish(ok, reason)
                                    }
                                }
                            ).also { it.start() }
                        } catch (e: RuntimeException) {
                            abort("Background host: ${Diagnostics.exception(e)}")
                        }
                        return
                    }
                    if (++tries >= 30) {
                        abort("Background host: window did not attach/layout")
                        return
                    }
                    ui.postDelayed(this, 100L)
                }
            }
            ui.post(ready)
        } catch (e: RuntimeException) {
            abort("Background host: ${Diagnostics.exception(e)}")
        }
    }

    fun abort(reason: String) {
        if (done) return
        val currentEngine = engine
        if (currentEngine != null) {
            currentEngine.end(reason, false)
        } else {
            finish(false, reason)
        }
    }

    private fun finish(ok: Boolean, reason: String) {
        if (done) return
        done = true
        ui.removeCallbacksAndMessages(null)
        presentation?.let {
            try {
                it.dismiss()
            } catch (_: RuntimeException) {
            }
            presentation = null
        }
        display?.let {
            try {
                it.release()
            } catch (_: RuntimeException) {
            }
            display = null
        }
        sink?.let {
            try {
                it.close()
            } catch (_: RuntimeException) {
            }
            sink = null
        }
        wake?.let {
            try {
                if (it.isHeld) it.release()
            } catch (_: RuntimeException) {
            }
            wake = null
        }
        engine = null
        MonitorService.complete(id, ok, reason)
    }
}
