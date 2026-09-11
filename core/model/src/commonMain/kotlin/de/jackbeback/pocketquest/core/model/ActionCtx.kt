package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed interface SlotValue {
    @Serializable @SerialName("intSlot") data class IntSlot(val value: Int) : SlotValue
    @Serializable @SerialName("boolSlot") data class BoolSlot(val value: Boolean) : SlotValue
    @Serializable @SerialName("entitySlot") data class EntitySlot(val value: EntityId) : SlotValue
}

/** How an [EffectTemplate] resolves an entity placeholder — see docs/05-actions-and-effects.md. */
@Serializable
sealed interface Ref {
    @Serializable @SerialName("caster") data object Caster : Ref

    /** Expands to one effect per target at instantiation time, sorted by EntityId for determinism. */
    @Serializable @SerialName("eachTarget") data object EachTarget : Ref
    @Serializable @SerialName("slot") data class Slot(val key: SlotKey) : Ref

    /**
     * Every living entity within chebyshev distance 1 of the caster's current position, opposing
     * the caster's faction, excluding the caster itself — "bleed spreads to nearby enemies on
     * death" (docs/Knight-rework). Sorted by EntityId for the same determinism reason [EachTarget]
     * is. Needs board geometry ([GameState]) to resolve, unlike every other [Ref] variant.
     */
    @Serializable @SerialName("adjacentEnemies") data object AdjacentEnemies : Ref
}

/**
 * Where [EffectTemplate.DealDamage.perStack] reads its multiplier's stack count from.
 * [TickingStatus] is the original (and, until now, only) source: the ticking status's own count,
 * threaded in via `ActionCtx.slots[STATUS_STACKS_SLOT]`, populated only by a status's own
 * `onTurnStart`/`onMoved`/`onDeath` tick — see that slot's own doc comment. [StatusOn] generalizes
 * this to an arbitrary action reading an arbitrary entity's live stack count of an arbitrary
 * status at cast time (no slot involved, reads `GameState` directly) — e.g. Shield Bash scaling
 * off the caster's own Guard stacks.
 */
@Serializable
sealed interface StackRef {
    @Serializable @SerialName("tickingStatus") data object TickingStatus : StackRef
    @Serializable @SerialName("statusOn") data class StatusOn(val entity: Ref, val status: StatusId) : StackRef
}

data class ActionCtx(
    val caster: EntityId,
    val targets: List<EntityId>,
    val point: GridPos? = null,
    val slots: Map<SlotKey, SlotValue> = emptyMap(),
)
