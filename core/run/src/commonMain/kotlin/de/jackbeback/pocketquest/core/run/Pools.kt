package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterId
import de.jackbeback.pocketquest.core.model.EncounterPool
import de.jackbeback.pocketquest.core.model.EncounterSpec
import de.jackbeback.pocketquest.core.model.EventDef
import de.jackbeback.pocketquest.core.model.EventId
import de.jackbeback.pocketquest.core.model.EventPool
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.ShopId
import de.jackbeback.pocketquest.core.model.ShopPool
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.rules.rollRange

/**
 * [EncounterPool]/[EventPool]/[ShopPool] themselves live in `:core:model` (a `Catalog` entry, same
 * as `EncounterSpec`/`EventDef`/`ShopDef`) — picking FROM one needs [RngState] rolling and a live
 * `RunState.rng` to advance, which is `:core:run`'s job, not `:core:model`'s.
 */
private fun <T> pickUniform(entries: List<T>, rng: RngState, ownerDescription: String): Pair<RngState, T> {
    require(entries.isNotEmpty()) { "$ownerDescription has no entries to pick from" }
    val (advanced, index) = rng.rollRange(0, entries.size - 1)
    return advanced to entries[index]
}

fun pickContent(pool: EncounterPool, rng: RngState): Pair<RngState, EncounterId> =
    pickUniform(pool.entries, rng, "pool for act ${pool.act}/${pool.tier}")

fun pickEvent(pool: EventPool, rng: RngState): Pair<RngState, EventId> =
    pickUniform(pool.entries, rng, "event pool for act ${pool.act}")

/**
 * docs/60-overworld-exploration.md: the "arrive on an Event tile" step — pool pick happens here,
 * right before the event's choices are shown, not at map-generation time. docs/61: [content.pinned]
 * (set on the resolved `TriggerZoneDef`) short-circuits the pool roll entirely — the "pinned
 * content" doc60 deferred, now expressed through `TriggerZoneDef` instead of a per-node field.
 */
fun resolveEventNode(run: RunState, content: TriggerContent.Event, pools: List<EventPool>, cat: Catalog): Pair<EventDef, RngState> {
    val pinned = content.pinned
    if (pinned != null) return cat.eventDef(pinned) to run.rng
    val pool = pools.firstOrNull { it.act == run.act } ?: error("no EventPool for act ${run.act}")
    val (advanced, id) = pickEvent(pool, run.rng)
    return cat.eventDef(id) to advanced
}

fun pickShop(pool: ShopPool, rng: RngState): Pair<RngState, ShopId> =
    pickUniform(pool.entries, rng, "shop pool for act ${pool.act}")

/**
 * docs/11-run-state.md: enemies "scaled by act and party size" — flat additive counts
 * (`EncounterScaling`'s own doc comment, not a curve/multiplier system), distributed round-robin
 * across the spec's existing `enemies` entries rather than inventing a new enemy type to hold them.
 */
fun applyScaling(spec: EncounterSpec, act: Int, partySize: Int): EncounterSpec {
    if (spec.enemies.isEmpty()) return spec
    val extra = spec.scaling.extraEnemiesPerAct * (act - 1) + spec.scaling.extraEnemiesPerPartySize * partySize
    if (extra <= 0) return spec
    val enemies = spec.enemies.toMutableList()
    repeat(extra) { i ->
        val idx = i % enemies.size
        enemies[idx] = enemies[idx].copy(count = enemies[idx].count + 1)
    }
    return spec.copy(enemies = enemies)
}

/**
 * docs/60-overworld-exploration.md: the "arrive on an Encounter tile" step — pool pick + scaling
 * happen here, right before `startEncounter`, not at map-generation time (docs/13's content-vs-shape
 * split, still true spatially). docs/61: [content.pinned] short-circuits the pool roll (scaling
 * still applies to pinned content — pinning content and scaling it are independent); [content.tier]
 * replaces the old bare `NodeType` filter on [EncounterPool].
 */
fun resolveEncounterNode(run: RunState, content: TriggerContent.Encounter, pools: List<EncounterPool>, cat: Catalog): Pair<EncounterSpec, RngState> {
    val pinned = content.pinned
    if (pinned != null) {
        return applyScaling(cat.encounterSpec(pinned), run.act, run.party.size) to run.rng
    }
    val pool = pools.firstOrNull { it.act == run.act && it.tier == content.tier }
        ?: error("no EncounterPool for act ${run.act}/${content.tier}")
    val (advanced, id) = pickContent(pool, run.rng)
    val scaled = applyScaling(cat.encounterSpec(id), run.act, run.party.size)
    return scaled to advanced
}
