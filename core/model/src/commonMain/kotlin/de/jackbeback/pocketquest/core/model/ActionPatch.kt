package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * docs/59-action-upgrades.md: the generic "verb" vocabulary a between-run Upgrade event draws
 * from — small, structural transforms applicable to (almost) any [ActionDef], each responsible for
 * its own `appliesTo` check (`core/rules/action/ActionPatching.kt`) so "which upgrades make sense
 * for this action" never needs a separate lookup table. Stored per-character
 * (`PartyMember`/`ChampionRecord.actionPatches`), resolved into a real synthetic `ActionDef` once
 * at run-setup time (`core/run/ActionUpgrades.kt`'s `effectiveCatalog`) — never applied live at
 * cast time, so nothing downstream of that needs to know patches exist at all.
 */
@Serializable
sealed interface ActionPatch {
    @Serializable @SerialName("increaseDamage") data class IncreaseDamage(val flat: Int) : ActionPatch
    /** User's explicit call: floors at 1, never 0 — a free action would be infinitely repeatable in the same turn, nothing meters "how many casts" the way AP does. Enforced by this patch's own `appliesTo`, not by `applyTo` clamping. */
    @Serializable @SerialName("reduceCost") data class ReduceCost(val by: Int = 1) : ActionPatch
    @Serializable @SerialName("increaseRange") data class IncreaseRange(val tiles: Int) : ActionPatch
    @Serializable @SerialName("increaseTargets") data class IncreaseTargets(val n: Int) : ActionPatch
    @Serializable @SerialName("widenArea") data class WidenArea(val n: Int) : ActionPatch
    /** Bumps `EffectTemplate.Push.distance` — deliberately separate from [WidenArea]: a Line-shaped action's `targeting.shape.length` (how many tiles the hit itself reaches) and its `Push.distance` (how far a hit target gets shoved) are two unrelated numbers, real content confusion found live when an authored "push further" upgrade was built with WidenArea and silently widened the wrong one. */
    @Serializable @SerialName("increasePushDistance") data class IncreasePushDistance(val tiles: Int) : ActionPatch
    /** Authored-pool only (see `ActionUpgradeDef`) — picking a thematically fitting status needs a human, so this never appears in the generic pool `core/run/ActionUpgrades.kt` draws from. */
    @Serializable @SerialName("appendStatusOnHit") data class AppendStatusOnHit(val status: StatusId, val stacks: Int = 1, val expiry: Expiry) : ActionPatch
    /** docs/Knight-rework: bumps `EffectTemplate.RollAttack.hits` — "3 quick jabs" becomes "4 quick jabs," each an independent roll (same self-continuation the field's own doc comment describes). */
    @Serializable @SerialName("increaseHits") data class IncreaseHits(val n: Int = 1) : ActionPatch
}

/**
 * docs/59-action-upgrades.md: the hand-authored bonus pool — a bespoke, non-generic upgrade for one
 * specific [actionId], authored in the Designer like every other content type. `patches` is usually
 * one entry but allows a "combo" upgrade bundling more than one verb.
 */
@Serializable
data class ActionUpgradeDef(
    val id: ActionUpgradeId,
    val actionId: ActionId,
    val name: String,
    val description: String = "",
    /** Empty when [replaceWith] is set. */
    val patches: List<ActionPatch> = emptyList(),
    /** docs/65: non-null makes this a *replacement* lesson — the action becomes this authored variant instead of being patched. */
    val replaceWith: ActionId? = null,
)
