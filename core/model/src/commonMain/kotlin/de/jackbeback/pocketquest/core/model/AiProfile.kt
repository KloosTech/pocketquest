package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * docs/21-ai-behavior-spec.md: an ordered list of hard-priority rules, checked top-down. The first
 * [AiTier] whose [AiCondition] holds AND whose [AiGoal] resolves to a legal action wins; a
 * condition that holds but produces nothing legal falls through to the NEXT tier, not to doing
 * nothing. Falling off the end of [tiers] entirely (including the zero-config empty list) means
 * `:core:ai`'s `chooseAction` uses its own pre-existing global scorer — this system layers on top
 * of that, it doesn't replace it.
 */
@Serializable
data class AiProfileDef(
    val id: AiProfileId,
    val name: String,
    val tiers: List<AiTier> = emptyList(),
    // docs/55-movement-resource-refactor.md follow-up: movement and actions are now separate
    // resources, so an entity CAN afford to move and act the same turn — but not every profile
    // should. Off by default so existing content's tuned pacing (doc10) is unaffected; the caller
    // (`:ui`'s `runAiTurns`) keeps calling `chooseAction` after a decision only while this is true,
    // stopping the instant nothing legal remains or the resource that changed didn't move progress.
    val multiActionTurn: Boolean = false,
)

@Serializable
data class AiTier(val condition: AiCondition, val goal: AiGoal)

/**
 * A small fixed vocabulary, not a general boolean-expression tree — doc16 already flagged nested
 * polymorphic structures as painful in a property inspector; this is that risk again, so it stays
 * closed. Every check here queries a primitive [de.jackbeback.pocketquest.core.rules] already
 * exposes (HP%, `tauntedBy`, Chebyshev distance) — no new engine capability, just a new vocabulary
 * for referencing them from authored content.
 */
@Serializable
sealed interface AiCondition {
    @Serializable @SerialName("selfHpBelow") data class SelfHpBelow(val percent: Int) : AiCondition
    @Serializable @SerialName("anyAllyHpBelow") data class AnyAllyHpBelow(val percent: Int) : AiCondition
    @Serializable @SerialName("anyEnemyHpBelow") data class AnyEnemyHpBelow(val percent: Int) : AiCondition
    @Serializable @SerialName("isTaunted") data object IsTaunted : AiCondition
    @Serializable @SerialName("hasStatus") data class HasStatus(val status: StatusId) : AiCondition
    @Serializable @SerialName("enemyCountInRange") data class EnemyCountInRange(val range: Int, val atLeast: Int) : AiCondition

    /** An explicit catch-all — e.g. the last authored tier before falling off the end into the default scorer, made visible in content rather than implicit. */
    @Serializable @SerialName("always") data object Always : AiCondition

    /**
     * The one deliberate exception to this file's own "stays closed, not a boolean-expression
     * tree" rule above — a single negation wrapper, not a general and/or tree. Lets an author
     * express "if NOT taunted" or "if NOT anyEnemyHpBelow" without doubling [AiCondition]'s
     * vocabulary with a named opposite for every existing (and future) variant. [Not] wrapping
     * [Not] is legal (just redundant) rather than specially rejected — not worth a validator rule
     * for something this cheap to author around. There's deliberately no `IsFirstTurnOfCombat` —
     * rounds start at 1 (see [de.jackbeback.pocketquest.core.model.TurnState]), so `Not(RoundAtLeast(2))`
     * already says exactly that without a redundant named variant.
     */
    @Serializable @SerialName("not") data class Not(val condition: AiCondition) : AiCondition

    @Serializable @SerialName("selfManaBelow") data class SelfManaBelow(val percent: Int) : AiCondition

    /** A raw pool amount, not a percent — gates an entity holding a specific spell's mana cost in reserve, not a fraction of its (usually irrelevant) max. */
    @Serializable @SerialName("selfManaAtLeast") data class SelfManaAtLeast(val amount: Int) : AiCondition

    /** `resources.reactionUsed == false` — e.g. only reposition riskily while still holding a reaction in the bank for a punish-back opportunity attack. */
    @Serializable @SerialName("reactionAvailable") data object ReactionAvailable : AiCondition

    /** Wraps [de.jackbeback.pocketquest.core.rules.targeting.hasLineOfSight] against whichever enemy is nearest by Chebyshev distance — the same "nearest enemy" [AiGoal.Approach]/[AiGoal.Retreat] already use. */
    @Serializable @SerialName("hasLineOfSightToNearestEnemy") data object HasLineOfSightToNearestEnemy : AiCondition

    @Serializable @SerialName("isAdjacentToAlly") data object IsAdjacentToAlly : AiCondition

    /** Symmetric to [EnemyCountInRange] — "am I isolated" ([Not] + `atLeast = 1`) or "do I have backup nearby." */
    @Serializable @SerialName("allyCountInRange") data class AllyCountInRange(val range: Int, val atLeast: Int) : AiCondition

    @Serializable @SerialName("selfConcentrating") data object SelfConcentrating : AiCondition
    @Serializable @SerialName("anyAllyHasStatus") data class AnyAllyHasStatus(val status: StatusId) : AiCondition
    @Serializable @SerialName("anyEnemyHasStatus") data class AnyEnemyHasStatus(val status: StatusId) : AiCondition
    @Serializable @SerialName("anyEnemyConcentrating") data object AnyEnemyConcentrating : AiCondition
    @Serializable @SerialName("roundAtLeast") data class RoundAtLeast(val round: Int) : AiCondition

    /**
     * "Do I have a legal target for this RIGHT NOW" — delegates straight to the same
     * `candidateContexts`/`canPerform` enumeration [AiGoal.UseAction] itself uses, rather than a
     * hand-typed range number like [EnemyCountInRange]. That means it's automatically correct for
     * melee AND ranged actions and automatically respects each action's own `requiresLoS` — a tier
     * pairing this with a same-`actionId` [AiGoal.UseAction] can never drift out of sync the way a
     * separately-authored range number could. [actionId]/[category] narrow which action(s) count,
     * same meaning as [AiGoal.UseAction]'s own fields — both null means "any known action at all."
     */
    @Serializable @SerialName("canUseAction") data class CanUseAction(val actionId: ActionId? = null, val category: AiActionCategory? = null) : AiCondition
}

/**
 * What a matching tier does. [UseAction] is a filter+preference layered on `:core:ai`'s existing
 * `legalTargets`/`canPerform`/`preview` enumeration — it narrows candidate actions to [category]
 * (when set) and ranks legal targets by [targetPreference] instead of by `preview()` score; it does
 * not reimplement legality or targeting. [Retreat]/[Approach] are the genuinely new decision kinds —
 * pure movement choices toward/away from the nearest enemy, not `preview()`-scored ones. Without
 * [Approach], an entity that starts out of range of every action had no way to close the distance —
 * a real gap found the first time someone actually authored a melee-only profile.
 */
@Serializable
sealed interface AiGoal {
    /**
     * [targetRelation], when set, additionally requires EVERY entity the candidate would actually
     * hit (`ctx.targets` — an AoE shape can hit more than one, even for a single-point pick) to
     * match — not just the one entity the point was aimed at. Relative to the CASTER's own faction
     * at evaluation time, deliberately not an absolute [Faction] value: `TargetFilter.faction` on
     * the action itself already burned this project once (the Firebolt bug — see
     * project memory / doc05) by checking a target's faction absolutely rather than relative to
     * who's casting, which breaks the instant the same action content is reused by both sides.
     * This is a purely AI-side narrowing layered on top of whatever the action's own (possibly
     * more permissive, possibly faction-agnostic) [TargetFilter] already allows — it doesn't touch
     * or replace that filter, same relationship [category] already has to the action's own effects.
     *
     * [actionId], when set, pins the goal to that ONE action instead of considering every action the
     * entity knows that matches [category] — e.g. an archetype with two damage actions where the
     * profile should always reach for a specific one. Both can be set together ([category] then
     * becomes redundant but harmless, same as leaving it null and letting [actionId] alone decide);
     * [actionId] alone (no [category]) is the common case pairing with [AiCondition.CanUseAction]
     * for the same id.
     */
    @Serializable @SerialName("useAction") data class UseAction(val category: AiActionCategory? = null, val targetPreference: AiTargetPreference, val targetRelation: AiTargetRelation? = null, val actionId: ActionId? = null) : AiGoal
    @Serializable @SerialName("retreat") data object Retreat : AiGoal
    @Serializable @SerialName("approach") data object Approach : AiGoal

    /**
     * docs/48-gates-and-wander-ai.md: "no legal way to reach my target, so just move somewhere" —
     * a trailing fallback tier, not a replacement for [Approach]. An author places `{ Always,
     * Approach }` then `{ Always, Wander }`: `Approach` returning null (no path — e.g. a closed
     * gate) falls through to this tier, which picks a random reachable tile every turn it's needed.
     */
    @Serializable @SerialName("wander") data object Wander : AiGoal
}

/** Derived from an action's effects at evaluation time — not authored on the action itself. Buff/Debuff need [StatusDef.beneficial] to disambiguate; Damage/Heal are derivable straight from the effect template kinds already present. */
@Serializable
enum class AiActionCategory { Damage, Heal, BuffAlly, DebuffEnemy }

@Serializable
enum class AiTargetPreference { LowestHpPercent, HighestHpPercent, Nearest, Farthest, Concentrating }

/** Relative to the caster's own faction at evaluation time — see [AiGoal.UseAction.targetRelation]'s doc comment for why this isn't an absolute [Faction]. */
@Serializable
enum class AiTargetRelation { EnemyOnly, AllyOnly }
