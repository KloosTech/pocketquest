package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterTier
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.NodeType
import de.jackbeback.pocketquest.core.model.OverworldMapDef
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.rules.rollRange

/**
 * docs/60-overworld-exploration.md: rolls exactly one tile per [OverworldMapDef.markerZones] entry
 * — a smaller step than the old `generateGraph`'s `pickNodeType`, since the author already decided
 * how much of each [NodeType] exists (one zone per marker they painted); only WHICH tile within a
 * zone is randomized here. `DEFAULT_NODE_TYPE_WEIGHTS`-style weighting has no role here anymore.
 */
fun placeMarkers(map: OverworldMapDef, rng: RngState): Pair<Map<GridPos, OverworldMarker>, RngState> {
    var current = rng
    val markers = mutableMapOf<GridPos, OverworldMarker>()
    for (zone in map.markerZones) {
        if (zone.tiles.isEmpty()) continue
        val (advanced, index) = current.rollRange(0, zone.tiles.size - 1)
        current = advanced
        markers[zone.tiles[index]] = OverworldMarker(zone.triggerZone)
    }
    return markers to current
}

/** Rolls [map]'s markers and drops the party on its `partyStart` — the one place a fresh [RunState] actually gets built, shared by [createRun] (act 1's authored map) and [createTryoutRun] (:designer's Tryout button, an arbitrary map regardless of act assignment). */
private fun freshRunState(runId: RunId, seed: Long, rng: RngState, party: List<PartyMember>, map: OverworldMapDef): RunState {
    val (markers, advancedRng) = placeMarkers(map, rng)
    return RunState(
        runId = runId, seed = seed, rng = advancedRng, act = 1, overworldMap = map.id, partyPos = map.partyStart,
        markers = markers, party = party,
    )
}

/**
 * Picks act 1's [OverworldMapDef] off [Catalog.actOverworldMaps]. Consumes [seed]'s [RngState] for
 * marker placement up front, same "the returned RunState.rng is already advanced past generation
 * rolls" contract the old `createRun` had for graph generation.
 */
fun createRun(runId: RunId, seed: Long, party: List<PartyMember>, cat: Catalog): RunState {
    val mapId = cat.actOverworldMaps[1] ?: error("no act-1 overworld map configured (Catalog.actOverworldMaps)")
    return freshRunState(runId, seed, RngState(seed = seed), party, cat.overworldMapDef(mapId))
}

/**
 * docs/61-flexible-encounters-and-trigger-zones.md: `:designer`'s OverworldMapPanel Tryout button —
 * spawns a run anchored on an arbitrary [OverworldMapDef], regardless of which (or whether any) act
 * it's currently assigned to in `Catalog.actOverworldMaps`. Purely ephemeral: `:designer` never
 * persists the result anywhere.
 */
fun createTryoutRun(runId: RunId, seed: Long, party: List<PartyMember>, map: OverworldMapDef): RunState =
    freshRunState(runId, seed, RngState(seed = seed), party, map)

/**
 * docs/60-overworld-exploration.md: clearing an act's Boss tile IS the transition — no separate
 * "stairs" tile. Picks the next act's map, rolls fresh markers, and resets everything scoped to
 * "this act's map" (`clearedMarkers`/`revealedTiles`) — `party`/`gold`/`inventory` carry over
 * untouched, same run.
 */
fun advanceAct(run: RunState, cat: Catalog): RunState {
    val nextAct = run.act + 1
    val mapId = cat.actOverworldMaps[nextAct] ?: error("no overworld map configured for act $nextAct")
    val map = cat.overworldMapDef(mapId)
    val (markers, rng) = placeMarkers(map, run.rng)
    return run.copy(
        act = nextAct, overworldMap = mapId, partyPos = map.partyStart,
        markers = markers, clearedMarkers = emptySet(), revealedTiles = emptySet(), rng = rng,
    )
}

/**
 * docs/60-overworld-exploration.md: this doc's own proposed default, not a direct answer to a
 * question asked — the Boss tile stays locked until every non-Boss Encounter tile on the SAME map
 * is cleared. Event/Rest/Shop/Upgrade never gate anything. True vacuously if the map has no
 * non-Boss Encounter markers at all (nothing to block on). docs/61: tier now comes from each
 * marker's resolved `TriggerZoneDef` instead of a bare `NodeType.Combat`/`Elite` check.
 */
fun bossUnlocked(run: RunState, cat: Catalog): Boolean =
    run.markers.none { (pos, marker) ->
        val content = cat.triggerZoneDef(marker.triggerZone).content
        content is TriggerContent.Encounter && content.tier != EncounterTier.Boss && pos !in run.clearedMarkers
    }
