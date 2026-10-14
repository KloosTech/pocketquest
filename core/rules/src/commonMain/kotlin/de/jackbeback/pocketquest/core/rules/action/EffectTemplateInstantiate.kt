package de.jackbeback.pocketquest.core.rules.action

import de.jackbeback.pocketquest.core.model.ActionCtx
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Effect
import de.jackbeback.pocketquest.core.model.EffectCause
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.SlotKey
import de.jackbeback.pocketquest.core.model.SlotValue
import de.jackbeback.pocketquest.core.model.StackRef
import de.jackbeback.pocketquest.core.model.TeleportDestination
import de.jackbeback.pocketquest.core.model.chebyshevDistanceTo

/**
 * docs/42-status-stack-scaling.md: the well-known [SlotKey] `endTurn`'s `onTurnStart` tick
 * (`Handlers.kt`) populates with the ticking status's own current stack count, as a
 * [SlotValue.IntSlot] — the only producer, and [EffectTemplate.DealDamage.perStack] the only
 * consumer. Absent (and so treated as 0 stacks) in every other `ActionCtx` a regular action ever
 * builds, which is exactly why `perStack` is a safe no-op outside a status's own onTurnStart list.
 */
val STATUS_STACKS_SLOT = SlotKey("statusStacks")

/** Whichever faction(s) [Ref.AdjacentEnemies] treats as "opposing" a given caster's own faction. */
private fun opposingFactions(faction: Faction): Set<Faction> = when (faction) {
    Faction.Player -> setOf(Faction.Enemy)
    Faction.Enemy -> setOf(Faction.Player)
    Faction.Neutral -> setOf(Faction.Player, Faction.Enemy)
}

private fun resolveRef(ref: Ref, ctx: ActionCtx, state: GameState): List<EntityId> = when (ref) {
    Ref.Caster -> listOf(ctx.caster)
    // Sorted by EntityId — map/collection iteration order must never leak into determinism.
    Ref.EachTarget -> ctx.targets.sortedBy { it.raw }
    is Ref.Slot -> listOfNotNull((ctx.slots[ref.key] as? SlotValue.EntitySlot)?.value)
    Ref.AdjacentEnemies -> {
        val caster = state.byId[ctx.caster]
        val casterFaction = caster?.actor?.faction
        val casterPos = caster?.pos
        if (casterFaction == null || casterPos == null) {
            emptyList()
        } else {
            val opposing = opposingFactions(casterFaction)
            state.entities
                .filter { it.id != ctx.caster && it.actor?.faction in opposing && (it.health?.current ?: 0) > 0 }
                .filter { entity -> entity.pos?.let { it.chebyshevDistanceTo(casterPos) <= 1 } == true }
                .map { it.id }
                .sortedBy { it.raw }
        }
    }
}

private fun stackCount(state: GameState, ctx: ActionCtx, ref: StackRef): Int = when (ref) {
    StackRef.TickingStatus -> (ctx.slots[STATUS_STACKS_SLOT] as? SlotValue.IntSlot)?.value ?: 0
    is StackRef.StatusOn -> resolveRef(ref.entity, ctx, state).firstOrNull()
        ?.let { state.byId[it] }
        ?.statuses
        ?.firstOrNull { it.def == ref.status }
        ?.stacks
        ?: 0
}

// Kotlin stdlib has no Int.sign — same one-liner Shapes.kt's own private lineTiles() already
// needed for the identical 8-way direction-snap, reimplemented here rather than shared across
// packages for a single expression.
private fun Int.sign(): Int = if (this > 0) 1 else if (this < 0) -1 else 0

/**
 * Backs [TeleportDestination.LastValidTileInLine] — walks [origin] toward [aimedAt] one 8-way-
 * snapped step at a time (same direction convention `Shapes.kt`'s [Shape.Line] uses for its own
 * damage-line geometry, so a dash always follows the exact line the attack itself just hit), up to
 * [length] steps, stopping the walk entirely the moment a wall/gate/map-edge blocks the next step.
 * Steps straight through any tile an entity currently occupies (that's what just got bashed, not a
 * permanent obstacle) but returns the FARTHEST tile visited that's unoccupied — never a landing
 * spot two entities would share. Null if the walk can't even take its first step, or [origin] ==
 * [aimedAt] (nothing to walk toward) — the caller falls back to [TeleportDestination.ActionPoint]'s
 * plain behavior in that case.
 */
private fun lastValidTileAlongLine(origin: GridPos, aimedAt: GridPos, length: Int, state: GameState): GridPos? {
    if (origin == aimedAt || length <= 0) return null
    val stepCol = (aimedAt.col - origin.col).sign()
    val stepRow = (aimedAt.row - origin.row).sign()

    var cur = origin
    var lastClear: GridPos? = null
    var steps = 0
    while (steps < length) {
        val next = GridPos(cur.col + stepCol, cur.row + stepRow)
        if (!state.map.isWalkable(next) || !state.map.canCross(cur, next, state.openGates)) break
        cur = next
        if (next !in state.blockingOccupancy) lastClear = next
        steps++
    }
    return lastClear
}

/**
 * Resolves every [Ref] placeholder into a concrete [Effect]. `EachTarget` expands to one effect per
 * target. Takes [state] — [EffectTemplate.Push] is the first template that needs board geometry
 * (positions) rather than just entity ids/slots, to compute "away from" as a direction.
 *
 * [cause] (docs/62-effect-cause-trace.md) is purely presentational (battle log attribution) — every
 * recursive call below (RollSave's onSuccess/onFail, Push's onWallHit) passes it straight through
 * unchanged, since a save's pass/fail branch and a push's wall-hit branch share the same root cause
 * as whatever spawned the save/push in the first place.
 */
fun EffectTemplate.instantiate(state: GameState, ctx: ActionCtx, cat: Catalog, shape: Shape? = null, cause: EffectCause = EffectCause.Unknown): List<Effect> = when (this) {
    is EffectTemplate.DealDamage ->
        resolveRef(target, ctx, state).map { Effect.DealDamage(it, amount + perStack * stackCount(state, ctx, stacksOf), damageType, tags = tags, cause = cause) }

    is EffectTemplate.ApplyStatus -> {
        val sourceId = caster?.let { resolveRef(it, ctx, state).firstOrNull() }
        resolveRef(target, ctx, state).map { Effect.ApplyStatus(it, status, stacks, expiry, sourceId = sourceId, cause = cause) }
    }

    is EffectTemplate.RollAttack -> {
        val attackerId = resolveRef(attacker, ctx, state).firstOrNull() ?: return emptyList()
        resolveRef(target, ctx, state).map { Effect.RollAttack(attackerId, it, attackBonus, advantage, damage, damageType, tags, ability, hits, cause = cause) }
    }

    is EffectTemplate.RollSave ->
        resolveRef(target, ctx, state).map { t ->
            // Each target gets its own save, so onSuccess/onFail must be instantiated against a
            // ctx scoped to just THIS target — reusing the full multi-target ctx would make a
            // nested Ref.EachTarget inside onFail apply to every target, not just the one that failed.
            val scopedCtx = ctx.copy(targets = listOf(t))
            Effect.RollSave(
                target = t,
                ability = ability,
                dc = dc,
                source = ctx.caster,
                advantage = advantage,
                onSuccess = onSuccess.flatMap { it.instantiate(state, scopedCtx, cat, shape, cause) },
                onFail = onFail.flatMap { it.instantiate(state, scopedCtx, cat, shape, cause) },
            )
        }

    is EffectTemplate.Push -> {
        val awayFromPos = resolveRef(awayFrom, ctx, state).firstOrNull()?.let { state.byId[it]?.pos }
        if (awayFromPos == null) {
            emptyList()
        } else {
            // One shared direction for every target, derived the same way Shapes.kt's own
            // Cone/Line/Pattern facing is (awayFrom -> ctx.point, i.e. however the player actually
            // aimed) — not a separate awayFrom -> targetPos vector per target. A wide Cone/Pattern
            // hitting several targets at different bearings from the caster must push all of them
            // the same way the action was aimed, not each one radially away from the caster (which
            // used to scatter a multi-target hit in every direction). Falls back to the old
            // per-target radial vector only when there's no aim point at all (e.g. a SelfOnly action
            // with no ctx.point), so untargeted Push effects keep their previous behavior.
            val sharedDirection = ctx.point?.let { GridPos(it.col - awayFromPos.col, it.row - awayFromPos.row) }
            // The raw (unnormalized) delta is fine to pass straight through — Effect.Push's own
            // handler clamps each component to -1..1 before using it, so there's no need to
            // duplicate that normalization here.
            resolveRef(target, ctx, state).mapNotNull { targetId ->
                val targetPos = state.byId[targetId]?.pos ?: return@mapNotNull null
                val direction = sharedDirection ?: GridPos(targetPos.col - awayFromPos.col, targetPos.row - awayFromPos.row)
                // Same per-target ctx scoping RollSave's onSuccess/onFail already use — see
                // Push.onWallHit's own doc comment.
                val scopedCtx = ctx.copy(targets = listOf(targetId))
                Effect.Push(
                    targetId,
                    direction,
                    distance,
                    onWallHit = onWallHit.flatMap { it.instantiate(state, scopedCtx, cat, shape, cause) },
                )
            }
        }
    }

    is EffectTemplate.Teleport -> {
        val resolvedDestination = when (destination) {
            TeleportDestination.ActionPoint -> ctx.point
            TeleportDestination.LastValidTileInLine -> {
                val casterPos = state.byId[ctx.caster]?.pos
                val lineLength = (shape as? Shape.Line)?.length
                val aimedAt = ctx.point
                if (casterPos != null && aimedAt != null && lineLength != null) {
                    lastValidTileAlongLine(casterPos, aimedAt, lineLength, state) ?: ctx.point
                } else {
                    ctx.point
                }
            }
        }
        resolvedDestination?.let { finalPos -> resolveRef(who, ctx, state).map { Effect.Teleport(it, finalPos) } } ?: emptyList()
    }

    is EffectTemplate.SpawnEntity ->
        ctx.point?.let { pos -> listOf(Effect.SpawnEntity(archetype, pos, faction, controller)) } ?: emptyList()

    is EffectTemplate.DestroyEntity ->
        resolveRef(target, ctx, state).map { Effect.DestroyEntity(it) }

    is EffectTemplate.Heal -> {
        val sourceId = source?.let { resolveRef(it, ctx, state).firstOrNull() }
        resolveRef(target, ctx, state).map { Effect.Heal(it, amount, source = sourceId, cause = cause) }
    }

    is EffectTemplate.ShowMessage -> listOf(Effect.ShowMessage(text))

    is EffectTemplate.RemoveStatus ->
        resolveRef(target, ctx, state).map { Effect.RemoveStatus(it, status) }

    is EffectTemplate.OpenGate -> listOf(Effect.OpenGate(gate))

    is EffectTemplate.SetTerrain -> listOf(Effect.SetTerrain(at, tile))

    is EffectTemplate.SetHazard -> {
        val sourceId = source?.let { resolveRef(it, ctx, state).firstOrNull() }
        ctx.point?.let { pos -> listOf(Effect.SetHazard(pos, hazard, sourceId, expiry)) } ?: emptyList()
    }
}
