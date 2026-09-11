package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.Catalog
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
 * Upgrade tiles go inert once resolved (refighting/repicking makes no sense); Rest/Shop are
 * deliberately revisitable (their own screens never call this) — a shop/campfire you can return to
 * is a pattern the old one-visit-per-node graph model never allowed.
 */
fun RunState.markCleared(): RunState = copy(clearedMarkers = clearedMarkers + partyPos)
