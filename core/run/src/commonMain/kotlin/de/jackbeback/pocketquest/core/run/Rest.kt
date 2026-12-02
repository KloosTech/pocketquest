package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.rules.stat.stats

/** docs/11-run-state.md: "a run-layer operation, not an action: restore a fixed fraction of HP to every member." Exact fraction wasn't fixed by any doc — 50%, tunable. */
private const val REST_HEAL_FRACTION = 0.5

/** A `Rest` node: heals every party member (including a currently-Downed one) by a fraction of their derived max HP, capped at that max. */
fun applyRest(run: RunState, cat: Catalog, fraction: Double = REST_HEAL_FRACTION): RunState {
    val updated = run.party.map { member ->
        val maxHp = member.toEntity(cat).stats(cat).maxHp
        val healed = (member.hp + (maxHp * fraction).toInt()).coerceAtMost(maxHp)
        member.copy(hp = healed, condition = if (healed > 0) MemberCondition.Healthy else MemberCondition.Downed)
    }
    return run.copy(party = updated)
}

/**
 * docs/60-overworld-exploration.md: marks `run.partyPos`'s marker inert — Combat/Elite/Boss/Event/
 * Upgrade/Rest tiles go inert once resolved (refighting/repicking makes no sense; a campfire heals
 * once — a map can hold several Rest tiles, each usable once); Shop is deliberately revisitable
 * (its screen never calls this) — a shop you can return to is a pattern the old one-visit-per-node
 * graph model never allowed.
 */
fun RunState.markCleared(): RunState = copy(clearedMarkers = clearedMarkers + partyPos)

/**
 * Dismisses the screen of the revisitable marker (Shop) under `partyPos` without marking it
 * cleared, so the overworld shows again. Without this, standing on such a tile re-triggered its
 * screen on every state change — "Continue" appeared to do nothing (softlock).
 */
fun RunState.leaveTrigger(): RunState = copy(leftTriggerAt = partyPos)

/** Moves the party token; stepping off a tile forgets any [leaveTrigger] dismissal so re-entering it triggers again. */
fun RunState.moveTo(pos: GridPos): RunState = copy(partyPos = pos, leftTriggerAt = null)
