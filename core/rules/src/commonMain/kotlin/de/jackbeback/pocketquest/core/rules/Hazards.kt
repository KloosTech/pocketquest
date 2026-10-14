package de.jackbeback.pocketquest.core.rules

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.HazardDef

/**
 * docs/63-hazard-tiles.md: "what hazard, if any, is actually in effect at [pos] right now" —
 * the one place this gets decided, shared by `Handlers.kt`'s `hazardTickEffects` (turn-boundary
 * ticks, move-step onEnter/onLeave) and `:ui`'s Board (rendering the tint) so neither re-derives it
 * independently. A dynamic `GameState.tileHazards` entry wins over a static `BattleMap.hazardZones`
 * one on the same tile while present — see `GameState.tileHazards`'s own doc comment for why.
 */
fun hazardAt(state: GameState, cat: Catalog, pos: GridPos): HazardDef? {
    val dynamic = state.tileHazards[pos]
    if (dynamic != null) return cat.hazardDef(dynamic.def)
    val static = state.map.hazardZones.firstOrNull { pos in it.tiles } ?: return null
    return cat.hazardDef(static.hazard)
}
