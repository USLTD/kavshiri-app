package ge.usltd.kavshiri

import android.content.Context
import ge.usltd.kavshiri.adaptor.AdaptorRegistry
import ge.usltd.kavshiri.adaptor.LoginMode
import ge.usltd.kavshiri.adaptor.PortalAdaptor
import java.io.File

internal data class InstalledExtension(val adapter: PortalAdaptor, val info: ExtensionInfo, val choices: ModeCatalog)

data class AdapterEntry(
    val adapter: PortalAdaptor,
    val enabled: Boolean,
    val mode: LoginMode,
    val info: ExtensionInfo,
    val choices: ModeCatalog = ModeCatalog(adapter.modes)
) {
    val canFallBack get() = mode.fast && mode.name != choices.default.name
    fun effectiveMode(retryDefault: Boolean) = if (retryDefault && canFallBack) choices.default else mode
}

/** Both hosts use the same extension and mode for the lifetime of an attempt. */
internal class SignInAttempt(
    val id: Long,
    val entry: AdapterEntry,
    retryDefault: Boolean,
    val background: Boolean
) {
    val mode = entry.effectiveMode(retryDefault)
    val label = mode.label.takeIf { entry.choices.hasChoice }
    val status = label?.let { "Authenticating — $it…" } ?: "Authenticating…"
}

object Adapters {
    private const val APPROVED = "approved.apk.digests"
    private fun enabledKey(id: String) = "enabled.$id"
    private fun modeKey(id: String) = "mode.$id"
    private fun hashes(c: Context) = State.prefs(c).getStringSet(APPROVED, emptySet()).orEmpty().toSet()
    private val loaded = linkedMapOf<String, InstalledExtension>()
    private val unavailable = mutableSetOf<String>()

    private fun target(c: Context, hash: String): File {
        require(hash.matches(Regex("[a-f0-9]{64}")))
        return File(File(c.noBackupFilesDir, "extensions").also { it.mkdirs() }, "$hash.apk")
    }

    @Synchronized
    fun entries(c: Context): List<AdapterEntry> {
        val prefs = State.prefs(c)
        val approved = hashes(c)
        loaded.keys.retainAll(approved)
        unavailable.retainAll(approved)
        for (hash in approved) {
            if (hash in loaded || hash in unavailable) continue
            try {
                val p = PrivateApks.inspect(c, target(c, hash))
                check(p.info.sha256 == hash)
                loaded[hash] = PrivateApks.load(p)
            } catch (_: Exception) {
                unavailable += hash
            } catch (_: LinkageError) {
                unavailable += hash
            }
        }
        return loaded.values.map { (a, info, choices) ->
            val saved = prefs.getString(modeKey(info.pkg), null)
            val mode = choices.find(saved) ?: choices.default
            AdapterEntry(a, prefs.getBoolean(enabledKey(info.pkg), false), mode, info, choices)
        }.sortedBy { it.info.name }
    }

    @Synchronized fun hasUnavailable() = unavailable.isNotEmpty()

    @Synchronized fun removeUnavailable(c: Context) {
        val failed = unavailable.toSet()
        State.prefs(c).edit().putStringSet(APPROVED, hashes(c) - failed).apply()
        failed.forEach { target(c, it).delete() }
        unavailable.clear()
        reconcile(c)
    }

    fun anyEnabled(c: Context) = entries(c).any { it.enabled }

    fun match(c: Context, ssid: String?, open: Boolean): AdapterEntry? {
        val enabled = entries(c).filter { it.enabled && it.info.name == ssid?.removeSurrounding("\"") }
        val a = AdaptorRegistry.find(ssid, open, enabled.map { it.adapter }) ?: return null
        return enabled.first { it.adapter === a }
    }

    internal fun checkUpdate(old: ExtensionInfo, next: ExtensionInfo) {
        require(old.pkg == next.pkg && old.signer == next.signer) {
            "Publisher changed. Remove the old extension before trusting a new publisher."
        }
        require(next.code > old.code) { "This version or a newer one is already installed." }
    }

    internal fun checkReplacement(c: Context, next: ExtensionInfo): ExtensionInfo? {
        val entries = entries(c)
        val old = entries.firstOrNull { it.info.pkg == next.pkg }?.info
        if (old != null) checkUpdate(old, next)
        else require(hashes(c).size < 32) { "Remove an extension before installing another." }
        require(entries.none { it.info.pkg != next.pkg && it.info.name == next.name }) {
            "Another extension already handles this Wi-Fi network."
        }
        return old
    }

    /** Verify the final copy before executing approved code. New installations start disabled. */
    @Synchronized
    fun install(c: Context, proposal: Proposal) {
        val info = proposal.info
        val old = checkReplacement(c, info)
        val destination = target(c, info.sha256)
        check(info.sha256 !in hashes(c))
        check(proposal.file.renameTo(destination)) { "Could not store the APK." }
        try {
            val copy = PrivateApks.inspect(c, destination)
            check(copy.info == info && copy.entry == proposal.entry)
            val provider = PrivateApks.load(copy)
            val approved = hashes(c).toMutableSet()
            if (old != null) approved.remove(old.sha256)
            approved.add(info.sha256)
            val edit = State.prefs(c).edit().putStringSet(APPROVED, approved)
                .putBoolean(enabledKey(info.pkg), false)
            if (old == null) edit.remove(modeKey(info.pkg))
            check(edit.commit()) { "Could not store the extension approval." }
            loaded[info.sha256] = provider
        } catch (t: Throwable) {
            destination.delete()
            throw t
        }
        if (old != null) target(c, old.sha256).delete()
        reconcile(c)
    }

    @Synchronized
    fun save(c: Context, entry: AdapterEntry) {
        val a = entry.adapter
        val current = entries(c).firstOrNull { it.adapter === a } ?: return
        if (current.choices.find(entry.mode.name) != entry.mode) return
        State.prefs(c).edit().putBoolean(enabledKey(a.id()), entry.enabled)
            .putString(modeKey(a.id()), entry.mode.name).apply()
        reconcile(c)
    }

    @Synchronized
    fun remove(c: Context, a: PortalAdaptor) {
        val info = entries(c).firstOrNull { it.adapter === a }?.info ?: return
        State.prefs(c).edit().putStringSet(APPROVED, hashes(c) - info.sha256)
            .remove(enabledKey(info.pkg)).remove(modeKey(info.pkg)).apply()
        target(c, info.sha256).delete()
        reconcile(c)
    }

    fun reconcile(c: Context) {
        val prefs = State.prefs(c)
        if (!anyEnabled(c) && prefs.getBoolean("enabled", false)) {
            prefs.edit().putBoolean("enabled", false).putString("status", "Disabled").apply()
        }
        MonitorService.extensionsChanged()
    }
}
