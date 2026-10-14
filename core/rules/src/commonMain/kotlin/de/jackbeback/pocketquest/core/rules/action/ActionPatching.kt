package de.jackbeback.pocketquest.core.rules.action

import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionPatch
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.Shape

/**
 * docs/59-action-upgrades.md: whether [this] patch is even legal to draw for [def] — every generic
 * verb owns its own applicability rule so "which upgrades make sense for this action" never needs a
 * separate lookup table. `core/run/ActionUpgrades.kt`'s `candidateUpgrades` filters the generic pool
 * through this before offering anything.
 */
fun ActionPatch.appliesTo(def: ActionDef): Boolean = when (this) {
    is ActionPatch.IncreaseDamage -> containsDamage(def.effects)
    // Floors at 1, never 0 — user's explicit call: a 0-AP action is infinitely repeatable in the
    // same turn, nothing meters "how many casts" the way AP does.
    is ActionPatch.ReduceCost -> def.cost.apCost - by >= 1
    is ActionPatch.IncreaseRange -> def.targeting.range is Range.Tiles
    // A Single-shape action's maxTargets is geometrically capped at 1 regardless of the field's
    // value — bumping it would be a silent no-op, so it's simply not offered.
    is ActionPatch.IncreaseTargets -> def.targeting.shape != Shape.Single
    is ActionPatch.WidenArea -> def.targeting.shape.let { it is Shape.Sphere || it is Shape.Cone || it is Shape.Line || it is Shape.Rect }
    is ActionPatch.IncreasePushDistance -> containsPush(def.effects)
    is ActionPatch.AppendStatusOnHit -> def.effects.any { it is EffectTemplate.RollAttack || it is EffectTemplate.RollSave }
    is ActionPatch.IncreaseHits -> containsRollAttack(def.effects)
}

/** docs/59-action-upgrades.md: the actual transform — always call after confirming [appliesTo], applyTo does not re-check legality (a patch applied where it doesn't apply would silently no-op at best, e.g. IncreaseRange on a Melee action). */
fun ActionPatch.applyTo(def: ActionDef): ActionDef = when (this) {
    is ActionPatch.IncreaseDamage -> def.copy(
        effects = mapLeafEffects(def.effects) { effect ->
            when (effect) {
                is EffectTemplate.DealDamage -> effect.copy(amount = effect.amount + flat)
                is EffectTemplate.RollAttack -> effect.copy(damage = effect.damage.copy(modifier = effect.damage.modifier + flat))
                else -> effect
            }
        },
    )
    is ActionPatch.ReduceCost -> def.copy(cost = def.cost.copy(apCost = def.cost.apCost - by))
    is ActionPatch.IncreaseRange -> {
        val range = def.targeting.range as Range.Tiles
        def.copy(targeting = def.targeting.copy(range = range.copy(n = range.n + tiles)))
    }
    is ActionPatch.IncreaseTargets -> def.copy(targeting = def.targeting.copy(maxTargets = def.targeting.maxTargets + n))
    is ActionPatch.WidenArea -> {
        val widened = when (val shape = def.targeting.shape) {
            is Shape.Sphere -> shape.copy(radius = shape.radius + n)
            is Shape.Cone -> shape.copy(length = shape.length + n)
            is Shape.Line -> shape.copy(length = shape.length + n)
            is Shape.Rect -> if (shape.width >= shape.height) shape.copy(width = shape.width + n) else shape.copy(height = shape.height + n)
            Shape.Single, is Shape.Pattern -> shape
        }
        def.copy(targeting = def.targeting.copy(shape = widened))
    }
    is ActionPatch.IncreasePushDistance -> def.copy(
        effects = mapLeafEffects(def.effects) { effect ->
            if (effect is EffectTemplate.Push) effect.copy(distance = effect.distance + tiles) else effect
        },
    )
    is ActionPatch.AppendStatusOnHit -> {
        val rider = EffectTemplate.ApplyStatus(Ref.EachTarget, status, stacks, expiry)
        // Onto every RollSave's onFail when there's a save to fail (the same "gets worse on fail"
        // shape every existing status-inflicting action already uses) — unconditional (straight
        // onto the top-level list) only for a pure attack-roll action with no save at all.
        if (def.effects.any { it is EffectTemplate.RollSave }) {
            def.copy(effects = def.effects.map { effect -> if (effect is EffectTemplate.RollSave) effect.copy(onFail = effect.onFail + rider) else effect })
        } else {
            def.copy(effects = def.effects + rider)
        }
    }
    is ActionPatch.IncreaseHits -> def.copy(
        effects = mapLeafEffects(def.effects) { effect ->
            if (effect is EffectTemplate.RollAttack) effect.copy(hits = effect.hits + n) else effect
        },
    )
}

/** Same "recurse into RollSave's own branches" shape `:core:ai`'s `categoryOf`/`:ui`'s `describeEffects` already use independently — this module's own copy, kept small and local rather than shared across module boundaries for a handful of lines. */
private fun containsDamage(effects: List<EffectTemplate>): Boolean = effects.any { effect ->
    when (effect) {
        is EffectTemplate.DealDamage, is EffectTemplate.RollAttack -> true
        is EffectTemplate.RollSave -> containsDamage(effect.onSuccess) || containsDamage(effect.onFail)
        else -> false
    }
}

/** Same recursion shape as [containsDamage] — Push can equally live inside a RollSave's onFail (Big Swing's own real shape), not just at the top level (Shield Bash's). */
private fun containsPush(effects: List<EffectTemplate>): Boolean = effects.any { effect ->
    when (effect) {
        is EffectTemplate.Push -> true
        is EffectTemplate.RollSave -> containsPush(effect.onSuccess) || containsPush(effect.onFail)
        else -> false
    }
}

/** Same recursion shape as [containsDamage]/[containsPush] — [ActionPatch.IncreaseHits] only makes sense on an actual attack roll, not a save-only or pure-damage action. */
private fun containsRollAttack(effects: List<EffectTemplate>): Boolean = effects.any { effect ->
    when (effect) {
        is EffectTemplate.RollAttack -> true
        is EffectTemplate.RollSave -> containsRollAttack(effect.onSuccess) || containsRollAttack(effect.onFail)
        else -> false
    }
}

/** Applies [transform] to every leaf effect, recursing into RollSave's own onSuccess/onFail (never transformed itself — only its branches are) so a save-gated action's real damage/status effects are reachable the same way a plain top-level one already is. */
private fun mapLeafEffects(effects: List<EffectTemplate>, transform: (EffectTemplate) -> EffectTemplate): List<EffectTemplate> =
    effects.map { effect ->
        if (effect is EffectTemplate.RollSave) {
            effect.copy(onSuccess = mapLeafEffects(effect.onSuccess, transform), onFail = mapLeafEffects(effect.onFail, transform))
        } else {
            transform(effect)
        }
    }
