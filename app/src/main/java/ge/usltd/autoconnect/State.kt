package ge.usltd.autoconnect

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object State {
    private const val TAIL_BYTES = 48_000
    private const val MAX_LOG_BYTES = 8L * 1024L * 1024L

    fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences("state", Context.MODE_PRIVATE)

    fun fine(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun background(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun location(c: Context): Boolean {
        val lm = c.getSystemService(LocationManager::class.java)
        return lm != null && lm.isLocationEnabled
    }

    private fun logFile(c: Context): File = File(c.filesDir, "verbose.log")
    private fun previousFile(c: Context): File = File(c.filesDir, "verbose.previous.log")

    private fun append(f: File, s: String) {
        FileOutputStream(f, true).use { out ->
            out.write(s.toByteArray(StandardCharsets.UTF_8))
        }
    }

    @Synchronized
    fun log(c: Context, message: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val line = "$timestamp [${SystemClock.elapsedRealtime()}] $message\n"
        // Full diagnostics are private to the app and explicit user exports.
        val p = prefs(c)
        val f = logFile(c)
        try {
            val old = p.getString("log", "") ?: ""
            if (old.isNotEmpty()) {
                append(f, old)
                p.edit().remove("log").apply()
            }
            if (f.length() > MAX_LOG_BYTES) {
                val prev = previousFile(c)
                if (prev.exists()) prev.delete()
                if (!f.renameTo(prev)) throw IOException("rotate")
            }
            append(f, line)
        } catch (e: IOException) {
            Log.e("AutoConnect", "Log write failed", e)
        }
        p.edit().putLong("logRevision", p.getLong("logRevision", 0L) + 1L).apply()
    }

    private fun read(f: File): String {
        if (!f.exists()) return ""
        return try {
            FileInputStream(f).use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var n: Int
                while (input.read(buf).also { n = it } != -1) {
                    out.write(buf, 0, n)
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            }
        } catch (_: IOException) {
            "[Log read failed]\n"
        }
    }

    @Synchronized
    fun full(c: Context): String =
        read(previousFile(c)) + read(logFile(c)) + (prefs(c).getString("log", "") ?: "")

    @Synchronized
    fun tail(c: Context): String {
        val f = logFile(c)
        if (!f.exists()) return prefs(c).getString("log", "") ?: ""
        return try {
            RandomAccessFile(f, "r").use { raf ->
                val offset = (raf.length() - TAIL_BYTES).coerceAtLeast(0L)
                raf.seek(offset)
                val bytes = ByteArray((raf.length() - offset).toInt())
                raf.readFully(bytes)
                val s = String(bytes, StandardCharsets.UTF_8)
                val nl = s.indexOf('\n')
                if (offset == 0L || nl < 0) s else s.substring(nl + 1)
            }
        } catch (_: IOException) {
            prefs(c).getString("log", "") ?: ""
        }
    }

    @Synchronized
    fun hasOlder(c: Context): Boolean =
        previousFile(c).length() > 0L || logFile(c).length() > TAIL_BYTES

    @Synchronized
    fun clear(c: Context) {
        logFile(c).delete()
        previousFile(c).delete()
        val p = prefs(c)
        p.edit().remove("log").putLong("logRevision", p.getLong("logRevision", 0L) + 1L).apply()
    }
}
