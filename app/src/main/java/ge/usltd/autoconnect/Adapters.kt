package ge.usltd.autoconnect

import android.content.Context
import ge.usltd.autoconnect.adaptor.*
import ge.usltd.autoconnect.adaptor.tbilisi.TbilisiLovesYouAdaptor
import org.json.JSONObject

data class AdapterEntry(val adapter: PortalAdaptor, val enabled: Boolean, val mode: LoginMode)

object Adapters {
    private const val EXTENSIONS = "private.extensions"
    private fun enabledKey(a: PortalAdaptor) = "adapter.enabled." + a.id()
    private fun modeKey(a: PortalAdaptor) = "adapter.mode." + a.id()

    fun parse(raw: String): PortalAdaptor {
        val json = JSONObject(raw)
        require(json.keys().asSequence().toSet() == setOf("schema", "provider", "ssid", "modes"))
        require(json.get("schema") == 1 && json.get("provider") == "delta-comm-cambium")
        val ssid = json.get("ssid") as String
        require(ssid.isNotBlank() && ssid == ssid.trim() && ssid.toByteArray().size <= 32)
        require(ssid.none { it.isISOControl() || it == '"' || Character.getType(it) == Character.FORMAT.toInt() })
        require(ssid != "<unknown ssid>" && AdaptorRegistry.find(ssid, true) == null)
        val array = json.getJSONArray("modes")
        require(array.length() in 1..2)
        val modes = List(array.length()) {
            when (array.get(it)) {
                "normal" -> LoginMode.NORMAL
                "visible" -> LoginMode.VISIBLE
                else -> throw IllegalArgumentException("Unsupported mode")
            }
        }
        require(modes.distinct().size == modes.size)
        return TbilisiLovesYouAdaptor(ssid, modes, true)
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
        val local = profiles(c)
        return (AdaptorRegistry.all() + local).map { a ->
            val legacy = if (a.id() == "ge.tbilisi.loves-you" && prefs.getBoolean("fastAuthorized", false)) "FAST" else null
            val selected = prefs.getString(modeKey(a), legacy)
            AdapterEntry(a, prefs.getBoolean(enabledKey(a), !a.privateExtension),
                a.modes.firstOrNull { it.name == selected } ?: a.modes.first())
        }
    }

    fun match(c: Context, ssid: String?, open: Boolean): AdapterEntry? {
        val enabled = entries(c).filter { it.enabled }
        val match = AdaptorRegistry.find(ssid, open, enabled.map { it.adapter }) ?: return null
        return enabled.first { it.adapter === match }
    }

    fun install(c: Context, raw: String) {
        val a = parse(raw)
        val current = extensions(c)
        require(current.size < 32 && entries(c).none { it.adapter.id() == a.id() })
        State.prefs(c).edit().putStringSet(EXTENSIONS, current + raw)
            .putBoolean(enabledKey(a), false).apply()
    }

    fun save(c: Context, entry: AdapterEntry) {
        val a = entry.adapter
        require(entry.mode in a.modes)
        State.prefs(c).edit().putBoolean(enabledKey(a), entry.enabled)
            .putString(modeKey(a), entry.mode.name).apply()
    }

    fun remove(c: Context, a: PortalAdaptor) {
        require(a.privateExtension)
        val keep = extensions(c).filterNot { parse(it).id() == a.id() }.toSet()
        State.prefs(c).edit().putStringSet(EXTENSIONS, keep)
            .remove(enabledKey(a)).remove(modeKey(a)).apply()
    }
}
