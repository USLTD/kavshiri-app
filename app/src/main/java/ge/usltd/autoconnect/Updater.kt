package ge.usltd.autoconnect

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/** User-initiated GitHub release checks and downloads, isolated from captive portal WebViews. */
class Updater(c: Context) {
    data class Release(
        val version: String,
        val url: String,
        val sha256: String,
        val notes: String,
        val code: Long,
        val size: Long,
        val prerelease: Boolean
    )

    private val context: Context = c.applicationContext
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    @Volatile
    private var closed = false

    @Volatile
    private var active: HttpsURLConnection? = null

    private fun installed(): PackageInfo =
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )

    fun installedLabel(): String = try {
        val info = installed()
        "${info.versionName} (${info.longVersionCode})"
    } catch (_: Exception) {
        "Unknown version"
    }

    private fun ensureOpen() {
        if (closed || Thread.currentThread().isInterrupted) {
            throw IOException("Cancelled")
        }
    }

    private fun <T> submit(work: () -> T, callback: (T?, String?) -> Unit) {
        if (closed) return
        worker.execute {
            var result: T? = null
            var error: String? = null
            try {
                ensureOpen()
                result = work()
            } catch (e: Exception) {
                error = message(e)
                if (!closed) {
                    State.log(context, "Updater: ${e.javaClass.simpleName}: $error")
                }
            }
            val value = result
            val failure = error
            ui.post {
                if (!closed) callback(value, failure)
            }
        }
    }

    private fun internet(): Network {
        val cm = context.getSystemService(ConnectivityManager::class.java)
            ?: throw IOException("Connectivity service unavailable")
        val current = cm.activeNetwork
        if (validated(cm, current)) return current!!
        for (n in cm.allNetworks) {
            if (validated(cm, n)) return n
        }
        throw IOException("No validated internet connection")
    }

    private fun open(network: Network, url: String, accept: String): HttpsURLConnection {
        var uri = URI(url)
        for (i in 0 until 6) {
            ensureOpen()
            if (!UpdatePolicy.trustedHttps(uri)) {
                throw IOException("Unexpected update download host")
            }
            val raw = network.openConnection(uri.toURL())
            if (raw !is HttpsURLConnection) throw IOException("HTTPS required")
            active = raw
            raw.instanceFollowRedirects = false
            raw.connectTimeout = 12_000
            raw.readTimeout = 20_000
            raw.useCaches = false
            raw.setRequestProperty("User-Agent", "WI-FI-AutoConnector")
            raw.setRequestProperty("Accept", accept)
            raw.setRequestProperty("Accept-Encoding", "identity")
            val code = try {
                raw.responseCode
            } catch (e: Exception) {
                raw.disconnect()
                active = null
                throw e
            }
            if (code == 200) return raw
            val location = raw.getHeaderField("Location")
            raw.disconnect()
            active = null
            if (code in setOf(301, 302, 303, 307, 308)) {
                if (location == null) throw IOException("Missing download redirect")
                uri = uri.resolve(location)
                continue
            }
            val hint = if (code == 403 || code == 429) " — try again later" else ""
            throw IOException("GitHub HTTP $code$hint")
        }
        throw IOException("Too many download redirects")
    }

    private fun read(network: Network, url: String, max: Int, accept: String): String {
        val c = open(network, url, accept)
        try {
            c.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var count: Int
                while (input.read(buf).also { count = it } != -1) {
                    ensureOpen()
                    if (out.size() + count > max) {
                        throw IOException("Release metadata too large")
                    }
                    out.write(buf, 0, count)
                }
                return String(out.toByteArray(), StandardCharsets.UTF_8)
            }
        } finally {
            c.disconnect()
            active = null
        }
    }

    private fun findAsset(list: JSONArray, name: String): JSONObject? {
        var found: JSONObject? = null
        for (i in 0 until list.length()) {
            val a = list.getJSONObject(i)
            if (name == a.optString("name")) {
                if (found != null) throw IOException("Duplicate release asset")
                found = a
            }
        }
        return found
    }

    fun check(includePrereleases: Boolean, callback: (Release?, String?) -> Unit) {
        submit(
            work = {
                val network = internet()
                val installedCode = installed().longVersionCode
                val releases = JSONArray(
                    read(
                        network,
                        "https://api.github.com/repos/${UpdatePolicy.REPO}/releases?per_page=30",
                        2 * 1024 * 1024,
                        "application/vnd.github+json"
                    )
                )
                var best: Release? = null
                var examined = 0
                for (i in 0 until releases.length()) {
                    if (examined >= 8) break
                    ensureOpen()
                    val release = releases.getJSONObject(i)
                    val pre = release.optBoolean("prerelease")
                    if (release.optBoolean("draft") || (pre && !includePrereleases)) continue
                    val tag = release.optString("tag_name")
                    if (!tag.startsWith("v")) continue
                    val version = tag.substring(1)
                    if (!UpdatePolicy.version(version) || pre != version.contains("-dev.")) continue
                    val assets = release.getJSONArray("assets")
                    val name = UpdatePolicy.apkName(version)
                    val apk = findAsset(assets, name)
                    val metadata = findAsset(assets, "latest.json")
                    if (apk == null || metadata == null) continue
                    // Older unshrunk Compose builds exceed the download limit.
                    if (!UpdatePolicy.supportedSize(apk.optLong("size", -1L))) continue
                    examined++
                    val apkUrl = apk.getString("browser_download_url")
                    val metaUrl = metadata.getString("browser_download_url")
                    if (!UpdatePolicy.releaseAsset(apkUrl, version, name) ||
                        !UpdatePolicy.releaseAsset(metaUrl, version, "latest.json")
                    ) {
                        throw IOException("Unexpected release asset URL")
                    }
                    val data = JSONObject(read(network, metaUrl, 256 * 1024, "application/octet-stream"))
                    if (version != data.getString("version") ||
                        tag != data.getString("tag") ||
                        pre != data.getBoolean("prerelease")
                    ) {
                        throw IOException("Release metadata does not match tag")
                    }
                    var entry: JSONObject? = null
                    val items = data.getJSONArray("assets")
                    for (j in 0 until items.length()) {
                        val item = items.getJSONObject(j)
                        if ("wifi-autoconnector" == item.optString("app")) {
                            if (entry != null) throw IOException("Duplicate app metadata")
                            entry = item
                        }
                    }
                    if (entry == null ||
                        name != entry.getString("file") ||
                        UpdatePolicy.PACKAGE != entry.getString("package") ||
                        version != entry.getString("versionName")
                    ) {
                        throw IOException("Invalid app metadata")
                    }
                    val code = entry.getLong("versionCode")
                    val size = entry.getLong("size")
                    val hash = entry.getString("sha256")
                    if (size <= 0 ||
                        size > UpdatePolicy.MAX_APK ||
                        size != apk.getLong("size") ||
                        !UpdatePolicy.hash(hash)
                    ) {
                        throw IOException("Invalid APK size or checksum")
                    }
                    if (!UpdatePolicy.eligible(installedCode, code, pre, includePrereleases)) continue
                    var notes = release.optString("body", "")
                    if (notes.length > 6000) notes = notes.substring(0, 6000) + "\n…"
                    if (best == null || code > best.code) {
                        best = Release(version, apkUrl, hash, notes, code, size, pre)
                    }
                }
                best
            },
            callback = callback
        )
    }

    fun download(
        release: Release,
        progress: (Int) -> Unit,
        callback: (File?, String?) -> Unit
    ) {
        submit(
            work = {
                val network = internet()
                val directory = File(context.cacheDir, "updates")
                if (!directory.isDirectory && !directory.mkdirs()) {
                    throw IOException("Cannot create update directory")
                }
                val part = File.createTempFile("update-", ".apk", directory)
                val result = File(directory, "verified.apk")
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val c = open(network, release.url, "application/octet-stream")
                    try {
                        c.inputStream.use { input ->
                            FileOutputStream(part).use { out ->
                                val expected = c.contentLengthLong
                                if (expected >= 0 && expected != release.size) {
                                    throw IOException("Unexpected download size")
                                }
                                val buf = ByteArray(16_384)
                                var total = 0L
                                var count: Int
                                var last = -1
                                while (input.read(buf).also { count = it } != -1) {
                                    ensureOpen()
                                    total += count
                                    if (total > release.size || total > UpdatePolicy.MAX_APK) {
                                        throw IOException("APK exceeds expected size")
                                    }
                                    digest.update(buf, 0, count)
                                    out.write(buf, 0, count)
                                    val percent = (100L * total / release.size).toInt()
                                    if (percent != last) {
                                        last = percent
                                        ui.post { if (!closed) progress(percent) }
                                    }
                                }
                                if (total != release.size) {
                                    throw IOException("Incomplete APK download")
                                }
                                out.fd.sync()
                            }
                        }
                    } finally {
                        c.disconnect()
                        active = null
                    }
                    val hex = digest.digest().joinToString("") {
                        String.format(Locale.ROOT, "%02x", it.toInt() and 0xFF)
                    }
                    if (!release.sha256.equals(hex, ignoreCase = true)) {
                        throw IOException("APK checksum mismatch")
                    }
                    verifyArchive(part, release)
                    ensureOpen()
                    if (result.exists() && !result.delete()) {
                        throw IOException("Cannot replace previous update")
                    }
                    if (!part.renameTo(result)) {
                        throw IOException("Cannot store verified update")
                    }
                    State.log(context, "Update verified: ${release.version} (${release.code})")
                    result
                } finally {
                    if (part.exists()) part.delete()
                }
            },
            callback = callback
        )
    }

    private fun verifyArchive(apk: File, release: Release) {
        val current = installed()
        val info = context.packageManager.getPackageArchiveInfo(
            apk.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
        if (info == null ||
            context.packageName != info.packageName ||
            UpdatePolicy.PACKAGE != info.packageName
        ) {
            throw IOException("APK package identity mismatch")
        }
        if (info.longVersionCode != release.code ||
            release.version != info.versionName ||
            info.longVersionCode <= current.longVersionCode
        ) {
            throw IOException("APK version mismatch or downgrade")
        }
        val infoSigning = info.signingInfo
        val currentSigning = current.signingInfo
        if (infoSigning == null || currentSigning == null) {
            throw IOException("APK signing certificate unavailable")
        }
        val a = infoSigning.apkContentsSigners
        val b = currentSigning.apkContentsSigners
        if (a.isNullOrEmpty() || b.isNullOrEmpty() || a.toSet() != b.toSet()) {
            throw IOException("Signing certificate differs from installed app")
        }
    }

    fun install(activity: Activity, file: File) {
        val expected = File(File(context.cacheDir, "updates"), "verified.apk")
        if (expected != file || !file.isFile) {
            throw IOException("Verified update no longer available")
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(UpdateFileProvider.URI, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply {
                clipData = ClipData.newRawUri("Verified APK", UpdateFileProvider.URI)
            }
        activity.startActivity(intent)
    }

    fun close() {
        closed = true
        active?.disconnect()
        worker.shutdownNow()
        ui.removeCallbacksAndMessages(null)
    }

    companion object {
        fun message(e: Exception): String {
            val m = e.message
            return if (m.isNullOrEmpty()) e.javaClass.simpleName else m
        }

        private fun validated(cm: ConnectivityManager, n: Network?): Boolean {
            if (n == null) return false
            val caps = cm.getNetworkCapabilities(n) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }
}
