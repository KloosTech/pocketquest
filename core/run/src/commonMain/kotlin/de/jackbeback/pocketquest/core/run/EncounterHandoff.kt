package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterSpec
import de.jackbeback.pocketquest.core.model.EncounterTier
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.rules.content.startEncounterWithParty
import de.jackbeback.pocketquest.core.rules.pickWeighted
import de.jackbeback.pocketquest.core.rules.rollRange
import de.jackbeback.pocketquest.core.rules.resolver.Resolver
import de.jackbeback.pocketquest.core.rules.stat.stats

/**
 * docs/11-run-state.md's "The encounter handoff" — the only place `PartyMember`/`Entity` HP and
 * mana are copied in either direction (see `RunState.kt`'s "HP and mana live here, not in Entity").
 */
fun startEncounter(run: RunState, spec: EncounterSpec, cat: Catalog): RunState {
    val active = run.party.filter { it.condition != MemberCondition.Downed }
    val partyEntities = active.map { it.toEntity(cat) }
    val (state, spawnIds) = startEncounterWithParty(cat, spec, partyEntities, run.rng)

    val memberToEntity = active.indices.mapNotNull { i -> spawnIds[i]?.let { active[i].memberId to it } }.toMap()
    val handle = EncounterHandle(resolver = Resolver(state = state), memberToEntity = memberToEntity, spec = spec)
    return run.copy(encounter = handle, rng = state.rng)
}

/**
 * Wipe short-circuit: if every mapped member ends downed, doc11 says there's nothing to write HP/
 * loot back *to* — `run.outcome` becomes [RunOutcome.Failure] directly, skipping steps 1-3 entirely
 * (permadeath itself is `:core:meta`'s concern, Pass 7, not this function's).
 */
fun finishEncounter(run: RunState, final: GameState, cat: Catalog): RunState {
    val handle = requireNotNull(run.encounter) { "finishEncounter called with no active encounter" }
    val entitiesById = final.entities.associateBy { it.id }

    val outcomes = handle.memberToEntity.mapValues { (_, entityId) -> entitiesById.getValue(entityId).health!!.current }
    val wiped = outcomes.isNotEmpty() && outcomes.values.all { it <= 0 }

    if (wiped) {
        return run.copy(outcome = RunOutcome.Failure, encounter = null, rng = final.rng)
    }

    val updatedParty = run.party.map { member ->
        val entityId = handle.memberToEntity[member.memberId] ?: return@map member
        val entity = entitiesById.getValue(entityId)
        val maxMana = entity.stats(cat).maxMana
        if (entity.health!!.current <= 0) {
            member.copy(hp = 1, mana = maxMana, condition = MemberCondition.Healthy)
        } else {
            member.copy(hp = entity.health!!.current, mana = maxMana, condition = MemberCondition.Healthy)
        }
    }

    var rng = final.rng
    // docs/38-loot-reveal-screen.md: rolled here (fixed, deterministic) but NOT granted — granting
    // is deferred to revealLoot, one chest at a time, so capacity can be checked against whatever
    // order the player actually reveals them in. docs/37: gated on openedLoot — a container the
    // party never walked onto never contributes here at all, "unopened loot is lost" by construction.
    val pendingLootReveal = final.lootPlacements.filter { it.at in final.openedLoot }.map { placement ->
        val (advanced, item) = rng.pickWeighted(cat.lootDef(placement.loot).table)
        rng = advanced
        PendingLoot(at = placement.at, loot = placement.loot, item = item)
    }
    val (advancedRng, goldReward) = rng.rollRange(handle.spec.goldMin, handle.spec.goldMax)
    rng = advancedRng

    // docs/60-overworld-exploration.md: Encounter tiles go inert once cleared — done here, not left
    // to the `:ui` call site, so `finishEncounter` is the one place "did this fight end the run" and
    // "is this tile spent" get decided together (they're the same event: this fight just ended).
    val clearedMarkers = run.clearedMarkers + run.partyPos

    // docs/61-flexible-encounters-and-trigger-zones.md: the resolved marker's TriggerZoneDef, looked
    // up once and reused for both the win-texture mutation and the boss/final-act check below —
    // replaces the old bare `marker.kind == NodeType.Boss` read.
    val resolvedContent = run.markers[run.partyPos]?.let { cat.triggerZoneDef(it.triggerZone).content } as? TriggerContent.Encounter

    // docs/61: a won Encounter whose TriggerContent carries a winTexture switches this tile's
    // appearance for the rest of the run (a burned-down village, a cleared-out ruin) — per-run only,
    // never written back to the authored OverworldMapDef.
    val tileTextureOverrides = resolvedContent?.winTexture?.let { run.tileTextureOverrides + (run.partyPos to it) } ?: run.tileTextureOverrides

    // docs/10-game-loop.md: "Run ends on: Act 3 boss defeated (success...)" — generalized from "the
    // graph's one Boss node" to "this act's Boss tile, and this was the LAST act" now that every
    // act has its own Boss tile (docs/60) rather than only the final one.
    val wonTheBoss = resolvedContent?.tier == EncounterTier.Boss
    val isFinalAct = wonTheBoss && cat.actOverworldMaps.keys.maxOrNull() == run.act

    return run.copy(
        party = updatedParty,
        gold = run.gold + goldReward,
        encounter = null,
        clearedMarkers = clearedMarkers,
        tileTextureOverrides = tileTextureOverrides,
        outcome = if (isFinalAct) RunOutcome.Success else null,
        rng = rng,
        pendingLootReveal = pendingLootReveal,
    )
}
