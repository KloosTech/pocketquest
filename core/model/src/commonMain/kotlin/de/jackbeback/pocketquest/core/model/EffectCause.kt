package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * docs/62-effect-cause-trace.md: "why did this happen," threaded through [EffectTemplate.instantiate]
 * (`:core:rules`) onto [Effect.DealDamage]/[Effect.Heal]/[Effect.ApplyStatus]/[Effect.RollAttack] and
 * their matching [GameEvent]s, purely so the battle log can say more than just "what" — never read by
 * resolution logic itself, same "purely presentational" status [GameEvent.SaveRolled.source] already
 * has. Additive and defaulted to [Unknown] everywhere, so no existing call site or serialized state
 * breaks.
 */
@Serializable
sealed interface EffectCause {
    /** An action a specific entity cast — attacks, spells, reactions. [entityId] is the caster; null only for a synthetic/no-caster action, which shouldn't really occur. */
    @Serializable @SerialName("action")
    data class FromAction(val actionId: ActionId, val entityId: EntityId? = null) : EffectCause

    /** A status's own hook ([StatusDef.onTurnStart]/[onMoved]/[onDeath]/[onHitByAttack]) ticking on its bearer. [bearerId] is who's carrying the status (== the tick's own target, but explicit rather than re-derived); [sourceId] is whoever originally applied it, if known. */
    @Serializable @SerialName("status")
    data class FromStatus(val statusId: StatusId, val bearerId: EntityId, val sourceId: EntityId? = null) : EffectCause

    /** docs/36-map-triggers.md's one-shot map triggers — rarely deals damage/heals/statuses today, included for completeness since the mechanism is already generic. */
    @Serializable @SerialName("mapTrigger")
    data class FromMapTrigger(val triggerId: TriggerId) : EffectCause

    /** docs/63-hazard-tiles.md: a hazard tile's own hook firing on whoever's standing on it. [bearerId] is who's standing there (== the tick's own target); [sourceId] is the igniting caster for a dynamic hazard (`Effect.SetHazard`), null for a static map-authored one — nobody "cast" the lava. */
    @Serializable @SerialName("hazard")
    data class FromHazard(val hazardId: HazardId, val bearerId: EntityId, val sourceId: EntityId? = null) : EffectCause

    /** No cause was threaded through this particular instantiate() call yet, or the effect was hand-constructed by a handler outside the template pipeline entirely. Log falls back to today's plain phrasing — never a crash, never "null" printed. */
    @Serializable @SerialName("unknown")
    data object Unknown : EffectCause
}
