package ge.usltd.kavshiri

import ge.usltd.kavshiri.adaptor.LoginMode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Snapshot once per APK. Looking up the selection is independent of the number of modes. */
class ModeCatalog(source: List<LoginMode>) {
    val all = source.toList()
    private val positions = HashMap<String, Int>()
    val default get() = all.first()
    val hasChoice get() = all.size > 1
    val searchable get() = all.size > 6

    init {
        require(all.isNotEmpty()) { "An extension must supply at least one mode." }
        val id = Regex("[a-z][a-z0-9_-]{0,63}")
        all.forEachIndexed { index, mode ->
            require(id.matches(mode.name) && positions.put(mode.name, index) == null) {
                "Mode IDs must be unique."
            }
            require(mode.label.isNotBlank() && mode.label.length <= 160 &&
                mode.label.none { it.isISOControl() })
        }
    }

    fun position(name: String) = positions[name] ?: 0
    fun find(name: String?) = name?.let { positions[it] }?.let { all[it] }

    suspend fun search(raw: String): List<LoginMode> {
        if (raw.isBlank()) return all
        val terms = raw.trim().split(Regex("\\s+"))
        val context = currentCoroutineContext()
        return all.filterIndexed { index, item ->
            if (index % 256 == 0) context.ensureActive()
            terms.all { item.label.contains(it, ignoreCase = true) || item.name.contains(it, ignoreCase = true) }
        }
    }
}
