package ge.usltd.autoconnect

import android.content.Context
import ge.usltd.autoconnect.adaptor.AdaptorRegistry
import ge.usltd.autoconnect.adaptor.CambiumProfile
import ge.usltd.autoconnect.adaptor.LoginMode
import ge.usltd.autoconnect.adaptor.PortalAdaptor
import org.json.JSONObject

data class AdapterEntry(val adapter: PortalAdaptor, val enabled: Boolean, val mode: LoginMode)

object Adapters {
    private const val EXTENSIONS = "private.extensions"
    const val MAX_BYTES = 4096
    private fun enabledKey(a: PortalAdaptor) = "adapter.enabled." + a.id()
    private fun modeKey(a: PortalAdaptor) = "adapter.mode." + a.id()

    fun parse(raw: String): PortalAdaptor {
        require(raw.toByteArray().size <= MAX_BYTES)
        val json = JSONObject(raw)
        val keys = json.keys().asSequence().toSet()
        val schema = json.get("schema")
        val host = when (schema) {
            // Preserve previously imported profiles without registering any provider.
            1 -> {
                require(keys == setOf("schema", "provider", "ssid", "modes"))
                require(json.get("provider") == "delta-comm-cambium")
                "delta-comm.connect"
            }
            2 -> {
                require(keys == setOf("schema", "protocol", "ssid", "portalHost", "modes"))
                require(json.get("protocol") == "cambium")
                json.get("portalHost") as String
            }
            else -> throw IllegalArgumentException("Unsupported extension version")
        }
        val ssid = json.get("ssid") as String
        require(ssid.isNotBlank() && ssid == ssid.trim() && ssid.toByteArray().size <= 32)
        require(ssid.none { it.isISOControl() || it == '"' || Character.getType(it) == Character.FORMAT.toInt() })
        require(!ssid.equals("<unknown ssid>", ignoreCase = true))
        val array = json.getJSONArray("modes")
        require(array.length() in 1..3)
        val modes = List(array.length()) {
            when (array.get(it)) {
                "normal" -> LoginMode.NORMAL
                "visible" -> LoginMode.VISIBLE
                "fast" -> LoginMode.FAST
                else -> throw IllegalArgumentException("Unsupported mode")
            }
        }
        require(modes.distinct().size == modes.size)
        if (LoginMode.FAST in modes) {
            require(schema == 2 && LoginMode.NORMAL in modes && modes.first() != LoginMode.FAST)
        }
        return CambiumProfile(ssid, host, modes)
    }

    private fun extensions(c: Context) = State.prefs(c).getStringSet(EXTENSIONS, emptySet()).orEmpty()
    private var cachedFiles = emptySet<String>()
    private var cachedAdapters = emptyList<PortalAdaptor>()

    @Synchronized
    private fun profiles(c: Context): List<PortalAdaptor> {
        val files = extensions(c)
        if (files != cachedFiles) {
            cachedAdapters = files.mapNotNull { runCatching { parse(it) }.getOrNull() }
                .sortedBy { it.displayName() }
            cachedFiles = files.toSet()
        }
        return cachedAdapters
    }

    fun entries(c: Context): List<AdapterEntry> {
        val prefs = State.prefs(c)
        return profiles(c).map { a ->
            val selected = prefs.getString(modeKey(a), null)
            AdapterEntry(a, prefs.getBoolean(enabledKey(a), false),
                a.modes.firstOrNull { it.name == selected } ?: a.modes.first())
        }
    }

    fun anyEnabled(c: Context) = entries(c).any { it.enabled }

    fun match(c: Context, ssid: String?, open: Boolean): AdapterEntry? {
        val enabled = entries(c).filter { it.enabled }
        val match = AdaptorRegistry.find(ssid, open, enabled.map { it.adapter }) ?: return null
        return enabled.first { it.adapter === match }
    }

    fun install(c: Context, raw: String) {
        val a = parse(raw)
        val current = extensions(c)
        require(current.size < 32) { "Remove an extension before importing another." }
        require(profiles(c).none { it.id() == a.id() }) { "An extension already handles this network." }
        State.prefs(c).edit().putStringSet(EXTENSIONS, current + raw)
            .remove(modeKey(a)).putBoolean(enabledKey(a), false).apply()
    }

    fun save(c: Context, entry: AdapterEntry) {
        val a = entry.adapter
        require(entry.mode in a.modes && profiles(c).any { it.id() == a.id() })
        State.prefs(c).edit().putBoolean(enabledKey(a), entry.enabled)
            .putString(modeKey(a), entry.mode.name).apply()
        reconcile(c)
    }

    fun remove(c: Context, a: PortalAdaptor) {
        val keep = extensions(c).filterNot { runCatching { parse(it).id() }.getOrNull() == a.id() }.toSet()
        State.prefs(c).edit().putStringSet(EXTENSIONS, keep)
            .remove(enabledKey(a)).remove(modeKey(a)).apply()
        reconcile(c)
    }

    /** Old monitoring preferences cannot start a service with an empty catalog. */
    fun reconcile(c: Context) {
        val prefs = State.prefs(c)
        if (!anyEnabled(c) && prefs.getBoolean("enabled", false)) {
            prefs.edit().putBoolean("enabled", false).putString("status", "Disabled").apply()
        }
        MonitorService.extensionsChanged()
    }
}
