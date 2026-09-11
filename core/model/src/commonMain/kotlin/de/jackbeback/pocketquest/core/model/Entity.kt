package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Health(val current: Int, val temp: Int = 0)

/** docs/55-movement-resource-refactor.md: [movement] is tiles remaining this turn, derived from [de.jackbeback.pocketquest.core.model.Stat.SpeedTiles] — a separate per-turn budget from [ap], reset alongside it at the turn boundary (never shared with ability costs). Defaults to 0 so every pre-existing test fixture that never mentions movement keeps compiling; real production seeding always passes `stats.speedTiles` explicitly. */
@Serializable
data class Resources(val ap: Int, val mana: Int, val movement: Int = 0, val quickUsed: Boolean = false, val reactionUsed: Boolean = false)

/**
 * Player and enemy differ ONLY in actor.faction/actor.controller, never in
 * type. Nullable fields mean "this entity doesn't have this facet" (a wall
 * has no health field... it has health=null; a reserve unit has pos=null).
 */
@Serializable
data class Entity(
    val id: EntityId,
    val archetype: ArchetypeId,
    val pos: GridPos?,
    val health: Health?,
    val resources: Resources?,
    val actor: Actor?,
    val equipment: Equipment = Equipment.EMPTY,
    val statuses: List<ActiveStatus> = emptyList(),
    /**
     * doc17-engine-gaps.md 1.6/1.7: which level-up features this entity has — Archetype.actions is
     * no longer the only action source once leveling exists, and stats() must derive feature
     * modifiers too. Just def ids, like statuses/equipment — resolved through Catalog, nothing
     * stored twice. grantedActions() (in :core:rules) derives the action side; stats() derives the
     * modifier side. :core:run's future Progression.features is what would actually populate this
     * during a real leveling flow; the primitive itself doesn't need that layer to exist.
     */
    val features: List<FeatureId> = emptyList(),
    /**
     * docs/59-action-upgrades.md: base `ActionId` -> the synthetic upgraded `ActionId` materialized
     * for this specific entity (`core/run/ActionUpgrades.kt`'s `effectiveCatalog`) — an upgraded
     * action REPLACES the base one in this entity's own action bar (`allActions()` below), while
     * every other entity of the same archetype with no override still sees the plain base action.
     * Empty for every non-player entity; only `PartyMember.toEntity` ever populates it.
     */
    val actionOverrides: Map<ActionId, ActionId> = emptyMap(),
    val blocksMovement: Boolean = true,
    /** One LinkId per entity at a time — starting a new one ends the previous, see docs/03-modifiers-and-status.md. */
    val concentrating: LinkId? = null,
    /** A champion's 2-point ability-score point-buy, spent once at creation (see `ChampionRecord.abilityBonuses`). Zero for every non-champion entity. */
    val abilityBonuses: AbilityScores = AbilityScores.ZERO,
)
