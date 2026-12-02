package de.jackbeback.pocketquest.designer.mcp

import de.jackbeback.pocketquest.core.model.AiProfileDef
import de.jackbeback.pocketquest.core.model.AiProfileId
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActionUpgradeDef
import de.jackbeback.pocketquest.core.model.ActionUpgradeId
import de.jackbeback.pocketquest.core.model.ItemUpgradeDef
import de.jackbeback.pocketquest.core.model.ItemUpgradeId
import de.jackbeback.pocketquest.core.model.BattleMapDef
import de.jackbeback.pocketquest.core.model.CampaignDef
import de.jackbeback.pocketquest.core.model.CampaignId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterId
import de.jackbeback.pocketquest.core.model.EncounterSpec
import de.jackbeback.pocketquest.core.model.EventDef
import de.jackbeback.pocketquest.core.model.EventId
import de.jackbeback.pocketquest.core.model.FeatureDef
import de.jackbeback.pocketquest.core.model.FeatureId
import de.jackbeback.pocketquest.core.model.GuidePageDef
import de.jackbeback.pocketquest.core.model.GuidePageId
import de.jackbeback.pocketquest.core.model.ItemDef
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.LootDef
import de.jackbeback.pocketquest.core.model.LootId
import de.jackbeback.pocketquest.core.model.MapId
import de.jackbeback.pocketquest.core.model.OverworldMapDef
import de.jackbeback.pocketquest.core.model.OverworldMapId
import de.jackbeback.pocketquest.core.model.TriggerZoneDef
import de.jackbeback.pocketquest.core.model.TriggerZoneId
import de.jackbeback.pocketquest.core.model.PropDef
import de.jackbeback.pocketquest.core.model.PropId
import de.jackbeback.pocketquest.core.model.ShopDef
import de.jackbeback.pocketquest.core.model.ShopId
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.StatusId
import kotlinx.serialization.KSerializer

/**
 * docs/56-mcp-editor-server.md: uniform get/set/summarize access to one of [Catalog]'s 13 id-keyed
 * content maps — the "generic JSON CRUD per content type" decision needs one shape covering
 * [Archetype]/[ActionDef]/.../[CampaignDef] without 13 hand-written near-duplicate tool bodies.
 * [idOf]/[summaryOf] both read straight off the entity's own fields (every one of these already
 * carries a redundant `id: XxxId` matching its map key) rather than trusting the map key alone, so
 * `upsertEntity` can catch a caller passing a JSON body whose embedded id disagrees with the `id`
 * parameter instead of silently keying it wrong.
 */
class EntityTypeHandler<T : Any>(
    val serializer: KSerializer<T>,
    val idOf: (T) -> String,
    val summaryOf: (T) -> String,
    val get: (Catalog) -> Map<String, T>,
    val set: (Catalog, Map<String, T>) -> Catalog,
)

val ENTITY_TYPES: Map<String, EntityTypeHandler<*>> = mapOf(
    "archetypes" to EntityTypeHandler(
        Archetype.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.archetypes.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(archetypes = m.mapKeys { (k, _) -> ArchetypeId(k) }) },
    ),
    "statuses" to EntityTypeHandler(
        StatusDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.statuses.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(statuses = m.mapKeys { (k, _) -> StatusId(k) }) },
    ),
    "items" to EntityTypeHandler(
        ItemDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.items.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(items = m.mapKeys { (k, _) -> ItemId(k) }) },
    ),
    "actions" to EntityTypeHandler(
        ActionDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.actions.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(actions = m.mapKeys { (k, _) -> ActionId(k) }) },
    ),
    "features" to EntityTypeHandler(
        FeatureDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.features.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(features = m.mapKeys { (k, _) -> FeatureId(k) }) },
    ),
    "aiProfiles" to EntityTypeHandler(
        AiProfileDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.aiProfiles.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(aiProfiles = m.mapKeys { (k, _) -> AiProfileId(k) }) },
    ),
    "encounters" to EntityTypeHandler(
        EncounterSpec.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.encounters.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(encounters = m.mapKeys { (k, _) -> EncounterId(k) }) },
    ),
    "loot" to EntityTypeHandler(
        LootDef.serializer(), { it.id.raw }, { it.name.ifBlank { it.id.raw } },
        { cat -> cat.loot.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(loot = m.mapKeys { (k, _) -> LootId(k) }) },
    ),
    "props" to EntityTypeHandler(
        PropDef.serializer(), { it.id.raw }, { it.name.ifBlank { it.id.raw } },
        { cat -> cat.props.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(props = m.mapKeys { (k, _) -> PropId(k) }) },
    ),
    "events" to EntityTypeHandler(
        EventDef.serializer(), { it.id.raw }, { it.title },
        { cat -> cat.events.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(events = m.mapKeys { (k, _) -> EventId(k) }) },
    ),
    "shops" to EntityTypeHandler(
        ShopDef.serializer(), { it.id.raw }, { "act ${it.act} shop (${it.stock.size} item(s))" },
        { cat -> cat.shops.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(shops = m.mapKeys { (k, _) -> ShopId(k) }) },
    ),
    "maps" to EntityTypeHandler(
        BattleMapDef.serializer(), { it.id.raw }, { it.name.ifBlank { it.id.raw } },
        { cat -> cat.maps.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(maps = m.mapKeys { (k, _) -> MapId(k) }) },
    ),
    "campaigns" to EntityTypeHandler(
        CampaignDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.campaigns.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(campaigns = m.mapKeys { (k, _) -> CampaignId(k) }) },
    ),
    /** docs/58-guide-system.md's Guide screen — hand-authored, non-entity-bound rules pages. */
    "guidePages" to EntityTypeHandler(
        GuidePageDef.serializer(), { it.id.raw }, { it.title },
        { cat -> cat.guidePages.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(guidePages = m.mapKeys { (k, _) -> GuidePageId(k) }) },
    ),
    /** docs/59-action-upgrades.md's hand-authored bonus pool. */
    "actionUpgrades" to EntityTypeHandler(
        ActionUpgradeDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.actionUpgrades.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(actionUpgrades = m.mapKeys { (k, _) -> ActionUpgradeId(k) }) },
    ),
    /** docs/65-item-and-action-upgrades.md's Forge affix pool. */
    "itemUpgrades" to EntityTypeHandler(
        ItemUpgradeDef.serializer(), { it.id.raw }, { it.name },
        { cat -> cat.itemUpgrades.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(itemUpgrades = m.mapKeys { (k, _) -> ItemUpgradeId(k) }) },
    ),
    /** docs/60-overworld-exploration.md's per-act walkable run map. `Catalog.actOverworldMaps` (a plain `Map<Int, OverworldMapId>`, not an id-keyed entity map) isn't exposed through this generic CRUD shape — it's edited directly in `:designer`'s `OverworldMapPanel`. */
    "overworldMaps" to EntityTypeHandler(
        OverworldMapDef.serializer(), { it.id.raw }, { it.name.ifBlank { it.id.raw } },
        { cat -> cat.overworldMaps.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(overworldMaps = m.mapKeys { (k, _) -> OverworldMapId(k) }) },
    ),
    /** docs/61-flexible-encounters-and-trigger-zones.md's reusable, centralized marker-zone content. */
    "triggerZones" to EntityTypeHandler(
        TriggerZoneDef.serializer(), { it.id.raw }, { it.name.ifBlank { it.id.raw } },
        { cat -> cat.triggerZones.mapKeys { (k, _) -> k.raw } },
        { cat, m -> cat.copy(triggerZones = m.mapKeys { (k, _) -> TriggerZoneId(k) }) },
    ),
)

/** docs/56: the 3 unkeyed pool lists (`act -> List<Id>`, no stable per-entry id) — a different shape from [ENTITY_TYPES], exposed via `get_pools`/`set_pools` instead of forced into the id-keyed CRUD tools. */
val POOL_TYPES: Set<String> = setOf("encounterPools", "eventPools", "shopPools")
