package de.jackbeback.pocketquest.designer.graph

import androidx.compose.runtime.compositionLocalOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * docs/64: where the user left each node. [kind] (the effect's type name, `"start"` for the start node) guards against a stale
 * entry: when the Form tab inserts an effect, ids shift (they are paths), and a position saved for a Heal must not be applied
 * to the DealDamage that now has its id.
 */
@Serializable
data class SavedPos(val x: Float, val y: Float, val kind: String)

/**
 * Designer-only sidecar (`content/graph-layout.json`: owner -> canonical node id -> position). Layout is deliberately not in
 * `catalog.json`: it would churn every catalog diff and ship in the player build. A missing or unreadable file means
 * auto-layout, never an error for the editor; a failed *write* is returned to the caller to show (never swallowed).
 */
class GraphLayoutStore(private val file: File?) {
    private val serializer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), SavedPos.serializer()))
    private val json = Json { prettyPrint = true }
    private var data: Map<String, Map<String, SavedPos>>? = null

    private fun loaded(): Map<String, Map<String, SavedPos>> = data ?: run {
        val read = try {
            file?.takeIf { it.isFile }?.let { json.decodeFromString(serializer, it.readText()) }
        } catch (e: Exception) {
            null // unreadable layout is just no layout
        }
        (read ?: emptyMap()).also { data = it }
    }

    fun positions(owner: String): Map<String, SavedPos> = loaded()[owner].orEmpty()

    /** Replaces [owner]'s positions. Returns the failure if the file could not be written, `null` on success (or no change). */
    fun save(owner: String, positions: Map<String, SavedPos>): Exception? {
        val current = loaded()
        if (current[owner] == positions) return null
        val next = (current + (owner to positions)).toSortedMap().mapValues { (_, v) -> v.toSortedMap() }
        val target = file ?: run { data = next; return null }
        return try {
            target.parentFile?.mkdirs()
            target.writeText(json.encodeToString(serializer, next))
            data = next
            null
        } catch (e: Exception) {
            e
        }
    }
}

/** Provided once at the designer root; `null` (the default, e.g. in tests) keeps layouts in memory only per editor. */
val LocalGraphLayoutStore = compositionLocalOf<GraphLayoutStore?> { null }
