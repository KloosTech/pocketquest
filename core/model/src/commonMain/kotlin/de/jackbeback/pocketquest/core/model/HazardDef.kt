package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

/**
 * docs/63-hazard-tiles.md: a named, reusable `Catalog` entry — "Lava," authored once, placed on any
 * number of tiles across any number of maps, either statically ([BattleMapDef.hazardZones]) or
 * dynamically at runtime (`Effect.SetHazard`). Same hook shape [StatusDef] already established for
 * entities, applied to a TILE instead: [onEnter]/[onLeave] fire once per move-step that lands on/off
 * this tile (`core/rules` `moveAlong`), [onTurnStart]/[onTurnEnd] fire once per turn boundary for
 * whoever is currently standing on it (`endTurn`) — see `hazardTickEffects`'s own doc comment for the
 * shared resolution helper all four go through.
 */
@Serializable
data class HazardDef(
    val id: HazardId,
    val name: String,
    val description: String = "",
    val onEnter: List<EffectTemplate> = emptyList(),
    val onLeave: List<EffectTemplate> = emptyList(),
    val onTurnStart: List<EffectTemplate> = emptyList(),
    val onTurnEnd: List<EffectTemplate> = emptyList(),
    /** Rendering only (`:ui`'s Board) — an ARGB int tint distinguishing this hazard from plain floor. Null falls back to a default red-orange; `TileType.hazard` itself stays untouched, a wholly separate and still-inert axis. */
    val tintColor: Int? = null,
) {
    /** docs/63: 4-way dispatch every call site (`hazardTickEffects`, the Designer's `HazardPanel`) shares instead of repeating the same `when`. */
    enum class Hook { OnEnter, OnLeave, OnTurnStart, OnTurnEnd }

    fun effectsFor(hook: Hook): List<EffectTemplate> = when (hook) {
        Hook.OnEnter -> onEnter
        Hook.OnLeave -> onLeave
        Hook.OnTurnStart -> onTurnStart
        Hook.OnTurnEnd -> onTurnEnd
    }
}

/** docs/63: static, map-authored hazard placement — same sibling shape as [SpawnZone]/[TriggerPlacement]. */
@Serializable
data class HazardZone(val hazard: HazardId, val tiles: List<GridPos>)

/** docs/63: the runtime-only dynamic overlay (`GameState.tileHazards`) — same shape as [ActiveStatus] minus the stack/link/save fields a tile has no use for. [sourceId] is the igniting caster, null for anything applied with no clear instigator. */
@Serializable
data class ActiveHazard(val def: HazardId, val sourceId: EntityId?, val expiry: Expiry, val appliedAtVersion: Long)
