package de.jackbeback.pocketquest.core.content

import de.jackbeback.pocketquest.core.model.Catalog
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class CatalogParseException(message: String, cause: Throwable) : Exception(message, cause)

// allowStructuredMapKeys: docs/60-overworld-exploration.md's OverworldMapDef.tileTextures keys by
// GridPos (a data class, not a primitive/enum) — same reason every writer of this JSON
// (:designer's FileIo.kt/mcp tools, :data's repositories for the sibling RunState.markers shape)
// already sets this. An empty tileTextures map decodes fine either way, but once any entries are
// painted and saved (as [key1, value1, key2, value2, ...] arrays, the only valid JSON shape for a
// non-primitive map key), decoding them back requires this flag too — a plain `Json` decoded them
// (this file's own earlier state) purely because every existing catalog's tileTextures happened to
// still be empty, not because it actually worked.
private val JSON = Json { allowStructuredMapKeys = true }

/**
 * Turns authored JSON text into a [Catalog]. Parsing alone does not
 * guarantee the catalog is playable — dangling id references (an action
 * naming a status that was never defined) parse just fine and only fail
 * much later, deep in the resolver. Run [CatalogValidator] over the result
 * before trusting it. Reading the JSON off disk/assets/bundle is a platform
 * concern left to :app/:data — this module only turns text into data.
 */
object CatalogLoader {

    fun parse(text: String): Catalog =
        try {
            JSON.decodeFromString(Catalog.serializer(), text)
        } catch (e: SerializationException) {
            throw CatalogParseException("Malformed catalog JSON: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw CatalogParseException("Malformed catalog JSON: ${e.message}", e)
        }
}
