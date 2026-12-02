package de.jackbeback.pocketquest.designer.mcp

import de.jackbeback.pocketquest.core.content.CatalogValidationException
import de.jackbeback.pocketquest.core.content.CatalogValidator
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterPool
import de.jackbeback.pocketquest.core.model.EventPool
import de.jackbeback.pocketquest.core.model.ShopPool
import de.jackbeback.pocketquest.designer.DesignerFileIo
import de.jackbeback.pocketquest.designer.bakeMissingOsrHatch
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.builtins.ListSerializer
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import io.modelcontextprotocol.kotlin.sdk.types.error
import io.modelcontextprotocol.kotlin.sdk.types.success
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

// allowStructuredMapKeys: get_entity/upsert_entity can round-trip an OverworldMapDef, whose
// tileTextures keys by GridPos (a data class, not a primitive/enum) — same reason FileIo.kt's own
// PRETTY_JSON sets this.
private val JSON = Json { prettyPrint = true; allowStructuredMapKeys = true }

private fun CallToolRequest.stringArg(name: String): String? = arguments?.get(name)?.jsonPrimitive?.contentOrNull

private fun typeProp(description: String) = buildJsonObject {
    put("type", "string")
    put("description", description)
}

private const val ENTITY_TYPE_DESCRIPTION =
    "One of: archetypes, statuses, items, actions, features, aiProfiles, encounters, loot, props, events, shops, maps, campaigns, guidePages, actionUpgrades, itemUpgrades, overworldMaps, triggerZones."
private const val POOL_TYPE_DESCRIPTION = "One of: encounterPools, eventPools, shopPools."

/** docs/56-mcp-editor-server.md phase 1: generic catalog CRUD + validation + save, the tool surface every content type shares. Map/playtest-specific tools land in later phases. */
fun Server.registerDesignerTools() {
    addTool(
        name = "list_entity_types",
        description = "List every content type this catalog holds, split into id-keyed types (usable with list_entities/get_entity/upsert_entity/delete_entity) and pool types (usable with get_pools/set_pools).",
        inputSchema = ToolSchema(),
    ) {
        val body = buildJsonObject {
            put("keyedTypes", buildJsonArray { ENTITY_TYPES.keys.sorted().forEach { add(it) } })
            put("poolTypes", buildJsonArray { POOL_TYPES.sorted().forEach { add(it) } })
        }
        CallToolResult.success(JSON.encodeToString(JsonElement.serializer(), body))
    }

    addTool(
        name = "list_entities",
        description = "List every entity of one content type as {id, summary} pairs — a summary, not the full JSON (use get_entity for that).",
        inputSchema = ToolSchema(
            properties = buildJsonObject { put("type", typeProp(ENTITY_TYPE_DESCRIPTION)) },
            required = listOf("type"),
        ),
    ) { request ->
        val type = request.stringArg("type") ?: return@addTool CallToolResult.error("Missing required 'type' argument.")
        val handler = ENTITY_TYPES[type] ?: return@addTool CallToolResult.error("Unknown type '$type'. Call list_entity_types for the valid list.")
        CallToolResult.success(listEntities(handler, DesignerState.catalog.value))
    }

    addTool(
        name = "get_entity",
        description = "Get the full JSON of one entity by type + id.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                put("type", typeProp(ENTITY_TYPE_DESCRIPTION))
                put("id", typeProp("The entity's id (its XxxId.raw string)."))
            },
            required = listOf("type", "id"),
        ),
    ) { request ->
        val type = request.stringArg("type") ?: return@addTool CallToolResult.error("Missing required 'type' argument.")
        val id = request.stringArg("id") ?: return@addTool CallToolResult.error("Missing required 'id' argument.")
        val handler = ENTITY_TYPES[type] ?: return@addTool CallToolResult.error("Unknown type '$type'. Call list_entity_types for the valid list.")
        val json = getEntityJson(handler, DesignerState.catalog.value, id) ?: return@addTool CallToolResult.error("No '$type' entity with id '$id'.")
        CallToolResult.success(json)
    }

    addTool(
        name = "upsert_entity",
        description = "Create or replace one entity by type + id. `json` must be the entity's full shape (its own `id` field must match the `id` parameter). Rejected — leaving the catalog untouched — if the resulting catalog would fail CatalogValidator's referential checks.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                put("type", typeProp(ENTITY_TYPE_DESCRIPTION))
                put("id", typeProp("The entity's id (its XxxId.raw string) — must match json's own embedded id field."))
                putJsonObject("json") { put("type", "object"); put("description", "The entity's full JSON shape, matching that type's data class fields exactly.") }
            },
            required = listOf("type", "id", "json"),
        ),
    ) { request ->
        val type = request.stringArg("type") ?: return@addTool CallToolResult.error("Missing required 'type' argument.")
        val id = request.stringArg("id") ?: return@addTool CallToolResult.error("Missing required 'id' argument.")
        val jsonArg = request.arguments?.get("json") ?: return@addTool CallToolResult.error("Missing required 'json' argument.")
        val handler = ENTITY_TYPES[type] ?: return@addTool CallToolResult.error("Unknown type '$type'. Call list_entity_types for the valid list.")
        upsertEntity(handler, id, jsonArg)
    }

    addTool(
        name = "delete_entity",
        description = "Delete one entity by type + id. Does not check for dangling references first (matching how deleting something in the editor UI itself works) — call get_validation_problems afterward if you want to check.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                put("type", typeProp(ENTITY_TYPE_DESCRIPTION))
                put("id", typeProp("The entity's id (its XxxId.raw string)."))
            },
            required = listOf("type", "id"),
        ),
    ) { request ->
        val type = request.stringArg("type") ?: return@addTool CallToolResult.error("Missing required 'type' argument.")
        val id = request.stringArg("id") ?: return@addTool CallToolResult.error("Missing required 'id' argument.")
        val handler = ENTITY_TYPES[type] ?: return@addTool CallToolResult.error("Unknown type '$type'. Call list_entity_types for the valid list.")
        deleteEntity(handler, id)
    }

    addTool(
        name = "get_pools",
        description = "Get one of the 3 unkeyed content pools (encounterPools/eventPools/shopPools) as a JSON list.",
        inputSchema = ToolSchema(
            properties = buildJsonObject { put("type", typeProp(POOL_TYPE_DESCRIPTION)) },
            required = listOf("type"),
        ),
    ) { request ->
        val type = request.stringArg("type") ?: return@addTool CallToolResult.error("Missing required 'type' argument.")
        getPoolsJson(type) ?: CallToolResult.error("Unknown pool type '$type'. $POOL_TYPE_DESCRIPTION")
    }

    addTool(
        name = "set_pools",
        description = "Replace the WHOLE list for one pool type. Rejected if the result fails CatalogValidator.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                put("type", typeProp(POOL_TYPE_DESCRIPTION))
                putJsonObject("json") { put("type", "array"); put("description", "The whole replacement list for this pool type.") }
            },
            required = listOf("type", "json"),
        ),
    ) { request ->
        val type = request.stringArg("type") ?: return@addTool CallToolResult.error("Missing required 'type' argument.")
        val jsonArg = request.arguments?.get("json") ?: return@addTool CallToolResult.error("Missing required 'json' argument.")
        setPools(type, jsonArg)
    }

    addTool(
        name = "get_validation_problems",
        description = "List every referential problem CatalogValidator finds in the current catalog right now — the same list the editor's own header shows.",
        inputSchema = ToolSchema(),
    ) {
        val problems = try {
            CatalogValidator.validate(DesignerState.catalog.value)
            emptyList()
        } catch (e: CatalogValidationException) {
            e.problems
        }
        CallToolResult.success(if (problems.isEmpty()) "Valid — no referential problems." else problems.joinToString("\n") { "- $it" })
    }

    addTool(
        name = "save_catalog",
        description = "Write the current in-memory catalog to content/catalog.json — the same file and path the editor's own Save button writes to. Catalog edits made through other tools are NOT persisted until this is called (or the human clicks Save).",
        inputSchema = ToolSchema(),
    ) {
        val baked = bakeMissingOsrHatch(DesignerState.catalog.value)
        DesignerState.catalog.value = baked
        val file = DesignerFileIo.defaultCatalogFile()
        DesignerFileIo.save(file, baked)
        DesignerState.loadedFilePath.value = file.absolutePath
        CallToolResult.success("Saved to ${file.absolutePath}")
    }
}

private fun <T : Any> listEntities(handler: EntityTypeHandler<T>, catalog: Catalog): String {
    val entries = handler.get(catalog).values.sortedBy { handler.idOf(it) }.map { entity ->
        buildJsonObject {
            put("id", handler.idOf(entity))
            put("summary", handler.summaryOf(entity))
        }
    }
    return JSON.encodeToString(JsonElement.serializer(), JsonArray(entries))
}

private fun <T : Any> getEntityJson(handler: EntityTypeHandler<T>, catalog: Catalog, id: String): String? {
    val entity = handler.get(catalog)[id] ?: return null
    return JSON.encodeToString(handler.serializer, entity)
}

private fun <T : Any> upsertEntity(handler: EntityTypeHandler<T>, id: String, jsonArg: JsonElement): CallToolResult {
    val decoded = try {
        JSON.decodeFromJsonElement(handler.serializer, jsonArg)
    } catch (e: Exception) {
        return CallToolResult.error("Failed to parse 'json' for this type: ${e.message}")
    }
    val decodedId = handler.idOf(decoded)
    if (decodedId != id) {
        return CallToolResult.error("The json's own id ('$decodedId') does not match the id parameter ('$id') — they must agree.")
    }
    val current = DesignerState.catalog.value
    val updatedCatalog = handler.set(current, handler.get(current) + (id to decoded))
    val problems = validationProblems(updatedCatalog)
    if (problems.isNotEmpty()) {
        return CallToolResult.error("Rejected — this change would leave the catalog invalid:\n" + problems.joinToString("\n") { "- $it" })
    }
    DesignerState.catalog.value = updatedCatalog
    return CallToolResult.success("Saved '$id'.")
}

private fun <T : Any> deleteEntity(handler: EntityTypeHandler<T>, id: String): CallToolResult {
    val current = DesignerState.catalog.value
    if (id !in handler.get(current)) return CallToolResult.error("No entity with id '$id' in this type.")
    DesignerState.catalog.value = handler.set(current, handler.get(current) - id)
    return CallToolResult.success("Deleted '$id'.")
}

private fun getPoolsJson(type: String): CallToolResult? {
    val catalog = DesignerState.catalog.value
    return when (type) {
        "encounterPools" -> CallToolResult.success(JSON.encodeToString(ListSerializer(EncounterPool.serializer()), catalog.encounterPools))
        "eventPools" -> CallToolResult.success(JSON.encodeToString(ListSerializer(EventPool.serializer()), catalog.eventPools))
        "shopPools" -> CallToolResult.success(JSON.encodeToString(ListSerializer(ShopPool.serializer()), catalog.shopPools))
        else -> null
    }
}

private fun setPools(type: String, jsonArg: JsonElement): CallToolResult {
    val current = DesignerState.catalog.value
    val updated = try {
        when (type) {
            "encounterPools" -> current.copy(encounterPools = JSON.decodeFromJsonElement(ListSerializer(EncounterPool.serializer()), jsonArg))
            "eventPools" -> current.copy(eventPools = JSON.decodeFromJsonElement(ListSerializer(EventPool.serializer()), jsonArg))
            "shopPools" -> current.copy(shopPools = JSON.decodeFromJsonElement(ListSerializer(ShopPool.serializer()), jsonArg))
            else -> return CallToolResult.error("Unknown pool type '$type'. $POOL_TYPE_DESCRIPTION")
        }
    } catch (e: Exception) {
        return CallToolResult.error("Failed to parse 'json' for this pool type: ${e.message}")
    }
    val problems = validationProblems(updated)
    if (problems.isNotEmpty()) {
        return CallToolResult.error("Rejected — this change would leave the catalog invalid:\n" + problems.joinToString("\n") { "- $it" })
    }
    DesignerState.catalog.value = updated
    return CallToolResult.success("Saved $type (${(jsonArg as? JsonArray)?.size ?: 0} entries).")
}

private fun validationProblems(catalog: Catalog): List<String> = try {
    CatalogValidator.validate(catalog)
    emptyList()
} catch (e: CatalogValidationException) {
    e.problems
}
