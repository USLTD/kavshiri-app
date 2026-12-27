package ge.usltd.kavshiri

import android.content.Context
import android.content.pm.PackageManager
import dalvik.system.PathClassLoader
import ge.usltd.kavshiri.adaptor.PortalAdaptor
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class ExtensionInfo(
    val pkg: String, val version: String, val code: Long, val name: String, val host: String,
    val sha256: String, val signer: String, val bytes: Long
)
data class CatalogItem(val info: ExtensionInfo, val file: String, val development: Boolean)
data class Proposal(val info: ExtensionInfo, val file: File, val entry: String, val fromCatalog: Boolean)

/** Review is metadata only. Loading is separate and requires explicit approval. */
object PrivateApks {
    private const val BASE = "https://raw.githubusercontent.com/USLTD/kavshiri-extensions/gh-pages/"
    private const val LIMIT = 8 * 1024 * 1024
    private val packagePattern = Regex("ge[.]usltd[.]kavshiri[.]extension[.][a-z][a-z0-9_]{0,63}")
    private val pathPattern = Regex("apk/[a-z0-9_-]{1,96}[.]apk")
    private val shaPattern = Regex("[a-f0-9]{64}")
    private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private fun checked(info: ExtensionInfo): ExtensionInfo {
        require(packagePattern.matches(info.pkg) && info.code in 1L..2100000000L)
        require(info.version.matches(Regex("[A-Za-z0-9.+_-]{1,48}")))
        require(info.name.isNotBlank() && info.name.toByteArray().size <= 32 &&
            info.name.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() })
        require(info.host.length in 3..253 && '.' in info.host &&
            info.host.split('.').all { it.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) })
        require(info.bytes in 1L..LIMIT.toLong() && shaPattern.matches(info.sha256) && shaPattern.matches(info.signer))
        return info
    }

    fun parseCatalog(raw: String): List<CatalogItem> {
        val root = JSONObject(raw)
        require(root.getInt("schema") == 1)
        val items = root.getJSONArray("extensions")
        require(items.length() <= 256)
        val result = (0 until items.length()).mapNotNull { index ->
            val j = items.getJSONObject(index)
            if (j.getInt("api") != PortalAdaptor.API_VERSION) return@mapNotNull null
            val file = j.getString("file")
            require(pathPattern.matches(file))
            val info = checked(ExtensionInfo(j.getString("package"), j.getString("versionName"),
                j.getLong("versionCode"), j.getString("name"), j.getString("host"),
                j.getString("sha256"), j.getString("signer"), j.getLong("size")))
            CatalogItem(info, file, j.getString("channel") == "development")
        }
        require(result.distinctBy { it.info.pkg }.size == result.size)
        return result
    }

    private fun read(input: InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(n > 0 && out.size() + n <= limit) { "File is empty or too large." }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun fetch(path: String, limit: Int): ByteArray {
        require(path == "index.json" || pathPattern.matches(path))
        val connection = URL(BASE + path).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            check(connection.responseCode == 200) { "Catalog unavailable (HTTP ${connection.responseCode})." }
            return connection.inputStream.use { read(it, limit) }
        } finally {
            connection.disconnect()
        }
    }

    fun catalog() = parseCatalog(fetch("index.json", 256 * 1024).decodeToString(throwOnInvalidSequence = true))
    fun download(c: Context, item: CatalogItem) = stage(c, fetch(item.file, LIMIT), item.info)
    fun fromFile(c: Context, input: InputStream) = stage(c, read(input, LIMIT), null)

    private fun stage(c: Context, bytes: ByteArray, expected: ExtensionInfo?): Proposal {
        if (expected != null) require(bytes.size.toLong() == expected.bytes && digest(bytes) == expected.sha256) {
            "Download checksum or size mismatch."
        }
        val file = File.createTempFile("review-", ".apk", c.cacheDir)
        try {
            file.outputStream().use { output ->
                check(file.setReadOnly())
                output.write(bytes)
                output.fd.sync()
            }
            val proposal = inspect(c, file, expected != null)
            require(expected == null || expected == proposal.info) { "The APK does not match the catalog." }
            Adapters.checkReplacement(c, proposal.info)
            return proposal
        } catch (t: Throwable) {
            file.delete()
            throw t
        }
    }

    @Suppress("DEPRECATION")
    internal fun inspect(c: Context, file: File, fromCatalog: Boolean = false): Proposal {
        require(file.isFile && file.length() in 1L..LIMIT.toLong() && !file.canWrite())
        val flags = PackageManager.GET_META_DATA or PackageManager.GET_SIGNING_CERTIFICATES
        val pkg = requireNotNull(c.packageManager.getPackageArchiveInfo(file.absolutePath, flags)) {
            "Choose a signed Kavshiri extension APK."
        }
        val cert = requireNotNull(pkg.signingInfo?.apkContentsSigners?.singleOrNull()) { "Missing unique APK signer." }
        val meta = requireNotNull(pkg.applicationInfo?.metaData) { "Missing extension metadata." }
        require(meta.getInt("kavshiri.api") == PortalAdaptor.API_VERSION) { "Incompatible extension API." }
        val entry = requireNotNull(meta.getString("kavshiri.entry"))
        require(entry.startsWith(pkg.packageName + ".") && entry.substringAfterLast('.').matches(Regex("[A-Za-z][A-Za-z0-9_]*")))
        val info = checked(ExtensionInfo(pkg.packageName, requireNotNull(pkg.versionName), pkg.longVersionCode,
            requireNotNull(meta.getString("kavshiri.ssid")), requireNotNull(meta.getString("kavshiri.host")),
            digest(file.readBytes()), digest(cert.toByteArray()), file.length()))
        return Proposal(info, file, entry, fromCatalog)
    }

    internal fun load(proposal: Proposal): PortalAdaptor {
        val loader = PathClassLoader(proposal.file.absolutePath, PortalAdaptor::class.java.classLoader)
        val cls = loader.loadClass(proposal.entry).asSubclass(PortalAdaptor::class.java)
        require(cls.classLoader === loader)
        val provider = cls.getConstructor().newInstance()
        validate(provider, proposal.info)
        return provider
    }

    internal fun validate(provider: PortalAdaptor, info: ExtensionInfo) {
        require(provider.apiVersion() == PortalAdaptor.API_VERSION && provider.id() == info.pkg &&
            provider.displayName() == info.name && provider.portalHost == info.host)
        val modes = provider.modes
        require(modes.size in 1..8 && modes.distinctBy { it.name }.size == modes.size)
        require(modes.all { it.name.matches(Regex("[a-z][a-z0-9_-]{0,31}")) &&
            it.label.isNotBlank() && it.label.length <= 32 && it.label.none { ch -> ch.isISOControl() } })
        require(!modes.first().fast) { "An extension must provide a default mode." }
    }
}
