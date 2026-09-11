package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

/**
 * docs/60-overworld-exploration.md: a per-act walkable run map — same terrain/wall/prop/decoration
 * authoring vocabulary a combat [BattleMapDef] uses (same Designer painting tools), but a deliberate
 * sibling type, not a reuse of it: [BattleMapDef]'s `spawns: List<SpawnZone>` carries real
 * combat-only baggage (`SpawnRole.Enemy`/`Elite`/`Boss`/`LootCommon`/...) that has no overworld
 * meaning, and forcing this through the same type would mean bolting overworld-only concepts onto
 * `SpawnRole`, muddying what it means everywhere else it's already used. Overworld props are
 * deliberately decorative-only (no blocks-movement resolution against a `Catalog`, unlike a combat
 * map's) — a real, intentional v1 scope cut, not an oversight; see that doc's Non-goals.
 */
@Serializable
data class OverworldMapDef(
    val id: OverworldMapId,
    val name: String = "",
    val width: Int,
    val height: Int,
    val terrain: List<TerrainRun> = emptyList(),
    val wallEdges: List<WallEdge> = emptyList(),
    val props: List<PropPlacement> = emptyList(),
    val decorations: List<DecorationPlacement> = emptyList(),
    val paper: PaperStyle = PaperStyle.Default,
    val floorTexture: String? = null,
    val wallStyle: WallStyle = WallStyle.Hatch,
    val fogOfWar: Boolean = true,
    /** Where the party token appears when this map is entered — exactly one, a single party token has nowhere to disagree about a start tile. */
    val partyStart: GridPos,
    /**
     * Per-cell terrain skin — an assets.json `kind == "floor"` asset id (see `:designer`'s
     * `OverworldMapPanel`'s TEXTURE tool), independent of [TileType.walkable]/[terrain]: a cell's
     * walkability and its visual skin are separate axes, same split combat maps already have
     * between terrain and `floorTexture` — except here the skin is picked per CELL, not once for
     * the whole map, since a terrain tileset's whole point (grass/desert/mountain, blended
     * transitions, directional road pieces, terrain+building "location" hexes) is placing the
     * right piece on each tile by hand. Purely rendering data — `toBattleMap()` never reads it,
     * same as `decorations`/`props`.
     */
    val tileTextures: Map<GridPos, String> = emptyMap(),
    /** [SpawnZone]'s overworld counterpart — same `role -> tiles` shape, a [TriggerZoneId] instead of [SpawnRole] as the tag. One marker tile gets rolled per zone at run-generation time (`core/run/OverworldGeneration.kt`'s `placeMarkers`), never more than one marker per tile. */
    val markerZones: List<OverworldMarkerZone> = emptyList(),
)

/** docs/61-flexible-encounters-and-trigger-zones.md: [triggerZone] replaces the old bare `kind: NodeType` tag — the zone's `NodeType` is always derived via `catalog.triggerZoneDef(triggerZone).content.nodeType`, never stored redundantly here. */
@Serializable
data class OverworldMarkerZone(val triggerZone: TriggerZoneId, val tiles: List<GridPos>)
