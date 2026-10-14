package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Only the events pass 2's handlers actually emit — see [Effect]. */
@Serializable
sealed interface GameEvent {
    /** [cause] (docs/62-effect-cause-trace.md) is purely presentational (battle log attribution), never read by resolution logic — see [EffectCause]'s own doc comment. */
    @Serializable @SerialName("damageTaken") data class DamageTaken(val target: EntityId, val amount: Int, val damageType: DamageType, val cause: EffectCause = EffectCause.Unknown) : GameEvent
    @Serializable @SerialName("died") data class Died(val target: EntityId) : GameEvent
    @Serializable @SerialName("moveStepped") data class MoveStepped(val who: EntityId, val from: GridPos, val to: GridPos) : GameEvent
    @Serializable @SerialName("resourcesSpent") data class ResourcesSpent(val who: EntityId, val ap: Int, val mana: Int, val movement: Int = 0) : GameEvent
    /** [cause] (docs/62-effect-cause-trace.md) is this status application's first attribution mechanism at all — purely presentational, never read by resolution logic. */
    @Serializable @SerialName("statusApplied") data class StatusApplied(val target: EntityId, val status: StatusId, val stacks: Int, val expiry: Expiry, val cause: EffectCause = EffectCause.Unknown) : GameEvent
    @Serializable @SerialName("statusExpired") data class StatusExpired(val target: EntityId, val status: StatusId) : GameEvent
    /**
     * docs/17-engine-gaps.md 3.6: [critical] is a natural 20 — always a hit, doubled damage dice. A
     * natural 1 is always a miss (no separate flag needed — it just folds into [hit] being false).
     * [breakdown] (docs/22) is the same total as [mod], decomposed into labeled terms for the roll
     * card's chip row — [mod] stays as the flat total so every pre-existing reader is unaffected.
     * [otherD20] is the discarded Advantage/Disadvantage die (docs/22) — null under Normal mode or
     * Expected mode, purely for the roll card's dual-die display.
     */
    @Serializable @SerialName("attackRolled") data class AttackRolled(val attacker: EntityId, val target: EntityId, val d20: Int, val mod: Int, val ac: Int, val hit: Boolean, val critical: Boolean = false, val breakdown: RollBreakdown = RollBreakdown(emptyList()), val otherD20: Int? = null) : GameEvent
    /** The individual damage-dice results behind a [DamageTaken]'s final `amount` — found live: two hits with the same weapon landed for different totals and there was no way to tell dice variance from a resistance/modifier swing without this. Emitted only for a real (`RngMode.Live`) roll; `RngMode.Expected`'s averaged preview/AI-scoring rolls have no discrete dice to show. */
    @Serializable @SerialName("damageRolled") data class DamageRolled(val attacker: EntityId, val target: EntityId, val rolls: List<Int>, val modifier: Int, val damageType: DamageType) : GameEvent
    /** [breakdown]/[otherD20] (docs/22) mirror [AttackRolled.breakdown]/[AttackRolled.otherD20]. */
    /** [resistedStatuses]: the `ApplyStatus`(es) from whichever of `onSuccess`/`onFail` did NOT fire — e.g. Bleed authored on `onFail`, a successful save means it's in here. Purely presentational (`Director.kt`'s icon-fizzle beat, "you resisted this"), never read by resolution logic — the actual apply/skip already happened correctly via `Effect.RollSave.onSuccess`/`onFail` before this event is even built. */
    @Serializable @SerialName("saveRolled") data class SaveRolled(val target: EntityId, val ability: Ability, val d20: Int, val mod: Int, val dc: Int, val success: Boolean, val breakdown: RollBreakdown = RollBreakdown(emptyList()), val otherD20: Int? = null, val source: EntityId? = null, val resistedStatuses: List<StatusId> = emptyList()) : GameEvent
    @Serializable @SerialName("turnStarted") data class TurnStarted(val who: EntityId, val round: Int) : GameEvent
    @Serializable @SerialName("turnEnded") data class TurnEnded(val who: EntityId) : GameEvent
    @Serializable @SerialName("resourcesReset") data class ResourcesReset(val who: EntityId, val ap: Int, val mana: Int, val movement: Int = 0) : GameEvent
    @Serializable @SerialName("reactionTriggered") data class ReactionTriggered(val who: EntityId, val actionId: ActionId) : GameEvent
    /**
     * [point]/[targets] (docs/24-projectile-travel-animation.md) mirror the [ActionCtx] `perform()`
     * already resolved this action against — where a projectile-travel beat's destination comes
     * from ([point] if the action set one, else the first of [targets]), independent of however many
     * per-target `AttackRolled`/`SaveRolled`/`DamageTaken` events this same cast goes on to emit.
     */
    @Serializable @SerialName("actionStarted") data class ActionStarted(val who: EntityId, val actionId: ActionId, val point: GridPos? = null, val targets: List<EntityId> = emptyList()) : GameEvent
    @Serializable @SerialName("concentrationStarted") data class ConcentrationStarted(val who: EntityId, val linkId: LinkId) : GameEvent
    @Serializable @SerialName("concentrationBroken") data class ConcentrationBroken(val who: EntityId, val linkId: LinkId) : GameEvent
    @Serializable @SerialName("concentrationCheckRolled") data class ConcentrationCheckRolled(val who: EntityId, val dc: Int, val roll: Int, val mod: Int, val success: Boolean) : GameEvent
    /** [cause] (docs/62-effect-cause-trace.md) is additive alongside [source] — both purely presentational, never read by resolution logic. */
    @Serializable @SerialName("healed") data class Healed(val target: EntityId, val amount: Int, val source: EntityId? = null, val cause: EffectCause = EffectCause.Unknown) : GameEvent
    @Serializable @SerialName("manaRefilled") data class ManaRefilled(val who: EntityId, val mana: Int) : GameEvent

    /**
     * Fires alongside (not instead of) [Died] on the >0 -> 0 HP transition — docs/17-engine-gaps.md
     * 1.5 / docs/10-game-loop.md's "Downed, not dead": a party member reaching 0 HP is revivable,
     * not removed from play, and needs its own hook distinct from Died for canPerform/animation/AI
     * to key off. Died is untouched (still what concentration-break-on-death and the turn-boundary
     * dead-skip react to) — no existing behavior depends on this event yet.
     */
    @Serializable @SerialName("downed") data class Downed(val target: EntityId) : GameEvent

    /** The 0 -> >0 HP transition via Heal — the counterpart to [Downed]. */
    @Serializable @SerialName("revived") data class Revived(val target: EntityId) : GameEvent

    /**
     * docs/18-damage-pipeline.md: emitted by the Retarget/Split damage-pipeline steps, positioned
     * before the resulting DamageTaken — without it the animation director sees damage land on a
     * character nobody attacked. [by] is the status that carried the redirecting step, if any.
     */
    @Serializable @SerialName("damageRedirected") data class DamageRedirected(val from: EntityId, val to: EntityId, val by: StatusId? = null) : GameEvent

    /** Emitted instead of throwing/silently no-opping when a handler's re-validation fails — see docs/04-resolver.md. */
    @Serializable @SerialName("fizzled") data class Fizzled(val effect: String, val reason: Rejection) : GameEvent

    /** doc17-engine-gaps.md 3.1: [Effect.Teleport]'s own event, distinct from [MoveStepped] — an instant blink, not a walked step. */
    @Serializable @SerialName("teleported") data class Teleported(val who: EntityId, val from: GridPos, val to: GridPos) : GameEvent

    /** doc17-engine-gaps.md 3.1: [Effect.SpawnEntity]'s event. */
    @Serializable @SerialName("entitySpawned") data class EntitySpawned(val entityId: EntityId, val archetype: ArchetypeId, val pos: GridPos) : GameEvent

    /** doc17-engine-gaps.md 3.1: [Effect.DestroyEntity]'s event. */
    @Serializable @SerialName("entityDestroyed") data class EntityDestroyed(val target: EntityId) : GameEvent

    /** docs/36-map-triggers.md: [Effect.ShowMessage]'s event — Director.kt turns this into a blocking text-box Beat. */
    @Serializable @SerialName("messageShown") data class MessageShown(val text: String) : GameEvent

    /** docs/37-lootable-containers.md: a lootable container opened — drives a log line and a sprite swap; the actual item grant is deferred to `finishEncounter`. */
    @Serializable @SerialName("lootOpened") data class LootOpened(val at: GridPos, val loot: LootId) : GameEvent

    /** docs/48-gates-and-wander-ai.md: [Effect.OpenGate]'s event — Director.kt swaps that gate's rendered sprite from closedSprite to openSprite, instant (no travel-time hold). */
    @Serializable @SerialName("gateOpened") data class GateOpened(val gate: GateId) : GameEvent

    /** docs/50-terrain-mutation.md: [Effect.SetTerrain]'s event — Director.kt re-renders the affected tile with its new appearance, instant. */
    @Serializable @SerialName("terrainChanged") data class TerrainChanged(val at: GridPos, val tile: TileType) : GameEvent

    /** docs/63-hazard-tiles.md: [Effect.SetHazard]'s event — [hazard] null means the tile was cleared, not ignited. */
    @Serializable @SerialName("hazardSet") data class HazardSet(val at: GridPos, val hazard: HazardId?) : GameEvent

    /** docs/63-hazard-tiles.md: a dynamic (`GameState.tileHazards`) hazard's expiry firing — never for a static `BattleMap.hazardZones` entry, which has no expiry to fire. */
    @Serializable @SerialName("hazardExpired") data class HazardExpired(val at: GridPos, val hazard: HazardId) : GameEvent
}
