package de.jackbeback.pocketquest.core.rules.action

import de.jackbeback.pocketquest.core.model.ActionCost
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActionPatch
import de.jackbeback.pocketquest.core.model.Cost
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.DiceSpec
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.Targeting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/59-action-upgrades.md's ActionPatch — the generic "verb" pool a between-run Upgrade event draws from. */
class ActionPatchingTest {

    private fun action(cost: Cost = Cost(ActionCost.Main, apCost = 1), targeting: Targeting, effects: List<EffectTemplate>) =
        ActionDef(ActionId("test"), "Test", cost, targeting, effects)

    private val meleeSingle = Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single)
    private val rangedTiles = Targeting(TargetMode.SingleEntity, Range.Tiles(4), Shape.Single)

    // --- IncreaseDamage ---

    @Test
    fun increaseDamageAppliesToADealDamageEffect() {
        val def = action(targeting = meleeSingle, effects = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 3, DamageType.Fire)))
        assertTrue(ActionPatch.IncreaseDamage(2).appliesTo(def))
        val patched = ActionPatch.IncreaseDamage(2).applyTo(def)
        assertEquals(5, (patched.effects.single() as EffectTemplate.DealDamage).amount)
    }

    @Test
    fun increaseDamageAppliesToARollAttacksDiceModifier() {
        val def = action(targeting = meleeSingle, effects = listOf(EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = DiceSpec(1, 8, 2), damageType = DamageType.Slashing)))
        val patched = ActionPatch.IncreaseDamage(3).applyTo(def)
        assertEquals(5, (patched.effects.single() as EffectTemplate.RollAttack).damage.modifier)
    }

    @Test
    fun increaseDamageReachesIntoBothBranchesOfARollSave() {
        // Bloody Slice's own real shape: damage nested on both sides of a save.
        val def = action(
            targeting = meleeSingle,
            effects = listOf(
                EffectTemplate.RollSave(
                    Ref.EachTarget, ability = de.jackbeback.pocketquest.core.model.Ability.Con, dc = 12,
                    onSuccess = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 1, DamageType.Slashing)),
                    onFail = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 3, DamageType.Slashing)),
                ),
            ),
        )
        assertTrue(ActionPatch.IncreaseDamage(2).appliesTo(def))
        val patched = ActionPatch.IncreaseDamage(2).applyTo(def)
        val save = patched.effects.single() as EffectTemplate.RollSave
        assertEquals(3, (save.onSuccess.single() as EffectTemplate.DealDamage).amount)
        assertEquals(5, (save.onFail.single() as EffectTemplate.DealDamage).amount)
    }

    @Test
    fun increaseDamageBumpsEveryMatchingEffectNotJustTheFirst() {
        // Big Swing's own real shape: a top-level RollAttack AND a push-onWallHit DealDamage.
        val def = action(
            targeting = meleeSingle,
            effects = listOf(
                EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = DiceSpec(1, 12, 6), damageType = DamageType.Bludgeoning),
                EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 1, onWallHit = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 4, DamageType.Bludgeoning))),
            ),
        )
        val patched = ActionPatch.IncreaseDamage(2).applyTo(def)
        assertEquals(8, (patched.effects[0] as EffectTemplate.RollAttack).damage.modifier)
        // onWallHit itself isn't recursed into (it's not a RollSave branch) — confirms the patch
        // only reaches DealDamage/RollAttack it can actually see through RollSave, not every nested list.
        assertEquals(4, ((patched.effects[1] as EffectTemplate.Push).onWallHit.single() as EffectTemplate.DealDamage).amount)
    }

    @Test
    fun increaseDamageDoesNotApplyWithNoDamageEffectAtAll() {
        val def = action(targeting = meleeSingle, effects = listOf(EffectTemplate.Heal(Ref.EachTarget, 5)))
        assertFalse(ActionPatch.IncreaseDamage(2).appliesTo(def))
    }

    // --- ReduceCost — user's explicit "never reaches 0" call ---

    @Test
    fun reduceCostAppliesWhenTheResultWouldStillBeAtLeastOne() {
        val def = action(cost = Cost(ActionCost.Main, apCost = 2), targeting = meleeSingle, effects = emptyList())
        assertTrue(ActionPatch.ReduceCost(1).appliesTo(def))
        assertEquals(1, ActionPatch.ReduceCost(1).applyTo(def).cost.apCost)
    }

    @Test
    fun reduceCostNeverAppliesWhenItWouldFloorToZero() {
        val def = action(cost = Cost(ActionCost.Main, apCost = 1), targeting = meleeSingle, effects = emptyList())
        assertFalse(ActionPatch.ReduceCost(1).appliesTo(def), "a 0-AP action would be infinitely repeatable in the same turn — must never be offered")
    }

    // --- IncreaseRange ---

    @Test
    fun increaseRangeAppliesOnlyToATilesRange() {
        val ranged = action(targeting = rangedTiles, effects = emptyList())
        assertTrue(ActionPatch.IncreaseRange(1).appliesTo(ranged))
        assertEquals(Range.Tiles(5), ActionPatch.IncreaseRange(1).applyTo(ranged).targeting.range)

        val melee = action(targeting = meleeSingle, effects = emptyList())
        assertFalse(ActionPatch.IncreaseRange(1).appliesTo(melee), "Melee isn't a Range.Tiles — promoting it to ranged is a bigger change than 'a little more range'")
    }

    // --- IncreaseTargets ---

    @Test
    fun increaseTargetsAppliesOnlyWhenTheShapeIsNotSingle() {
        val aoe = action(targeting = Targeting(TargetMode.Point, Range.Tiles(4), Shape.Sphere(1), maxTargets = 3), effects = emptyList())
        assertTrue(ActionPatch.IncreaseTargets(1).appliesTo(aoe))
        assertEquals(4, ActionPatch.IncreaseTargets(1).applyTo(aoe).targeting.maxTargets)

        val single = action(targeting = meleeSingle, effects = emptyList())
        assertFalse(ActionPatch.IncreaseTargets(1).appliesTo(single), "a Single-shape action's maxTargets is geometrically capped at 1 — bumping it would be a silent no-op")
    }

    // --- WidenArea ---

    @Test
    fun widenAreaGrowsASphereRadius() {
        val def = action(targeting = Targeting(TargetMode.Point, Range.Tiles(4), Shape.Sphere(1)), effects = emptyList())
        assertTrue(ActionPatch.WidenArea(1).appliesTo(def))
        assertEquals(Shape.Sphere(2), ActionPatch.WidenArea(1).applyTo(def).targeting.shape)
    }

    @Test
    fun widenAreaDoesNotApplyToASingleShape() {
        val def = action(targeting = meleeSingle, effects = emptyList())
        assertFalse(ActionPatch.WidenArea(1).appliesTo(def))
    }

    // --- IncreasePushDistance — real bug found live: an authored "push further" upgrade was built
    // with WidenArea and silently widened the wrong number (the line's own reach, not the knockback). ---

    @Test
    fun increasePushDistanceAppliesToATopLevelPush() {
        // Shield Bash's own real shape: a top-level Push, unrelated to its Line targeting.shape.
        val def = action(
            targeting = Targeting(TargetMode.Direction, Range.Melee, Shape.Line(3), maxTargets = 3),
            effects = listOf(EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 1)),
        )
        assertTrue(ActionPatch.IncreasePushDistance(1).appliesTo(def))
        val patched = ActionPatch.IncreasePushDistance(1).applyTo(def)
        assertEquals(2, (patched.effects.single() as EffectTemplate.Push).distance)
        // Confirms the fix: widening area/line length is a completely separate patch and must not
        // touch the push distance, in either direction.
        assertEquals(Shape.Line(3), patched.targeting.shape)
    }

    @Test
    fun increasePushDistanceReachesIntoARollSavesOnFail() {
        // Big Swing's own real shape: Push lives inside RollSave.onFail, not top-level.
        val def = action(
            targeting = meleeSingle,
            effects = listOf(
                EffectTemplate.RollSave(
                    Ref.EachTarget, ability = de.jackbeback.pocketquest.core.model.Ability.Dex, dc = 10,
                    onFail = listOf(EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 1)),
                ),
            ),
        )
        assertTrue(ActionPatch.IncreasePushDistance(1).appliesTo(def))
        val patched = ActionPatch.IncreasePushDistance(2).applyTo(def)
        val save = patched.effects.single() as EffectTemplate.RollSave
        assertEquals(3, (save.onFail.single() as EffectTemplate.Push).distance)
    }

    @Test
    fun increasePushDistanceDoesNotApplyWithNoPushAtAll() {
        val def = action(targeting = meleeSingle, effects = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 3, DamageType.Fire)))
        assertFalse(ActionPatch.IncreasePushDistance(1).appliesTo(def))
    }

    @Test
    fun widenAreaDoesNotApplyToADirectionLineActionsPushDistance() {
        // The inverse confusion, pinned the other way: WidenArea must never touch Push at all.
        val def = action(
            targeting = Targeting(TargetMode.Direction, Range.Melee, Shape.Line(3)),
            effects = listOf(EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 1)),
        )
        val patched = ActionPatch.WidenArea(1).applyTo(def)
        assertEquals(1, (patched.effects.single() as EffectTemplate.Push).distance, "WidenArea must never change Push.distance")
        assertEquals(Shape.Line(4), patched.targeting.shape)
    }

    // --- AppendStatusOnHit ---

    @Test
    fun appendStatusOnHitGoesIntoEveryRollSavesOnFailWhenThereIsASave() {
        val def = action(
            targeting = meleeSingle,
            effects = listOf(
                EffectTemplate.RollSave(Ref.EachTarget, ability = de.jackbeback.pocketquest.core.model.Ability.Str, dc = 10),
            ),
        )
        assertTrue(ActionPatch.AppendStatusOnHit(StatusId("bleed"), 1, Expiry.Permanent).appliesTo(def))
        val patched = ActionPatch.AppendStatusOnHit(StatusId("bleed"), 2, Expiry.Permanent).applyTo(def)
        val save = patched.effects.single() as EffectTemplate.RollSave
        assertEquals(listOf(EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("bleed"), 2, Expiry.Permanent)), save.onFail)
        assertTrue(save.onSuccess.isEmpty())
    }

    @Test
    fun appendStatusOnHitGoesOnTopLevelEffectsWhenThereIsNoSaveAtAll() {
        val def = action(
            targeting = meleeSingle,
            effects = listOf(EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = DiceSpec(1, 4), damageType = DamageType.Bludgeoning)),
        )
        val patched = ActionPatch.AppendStatusOnHit(StatusId("bleed"), 1, Expiry.Permanent).applyTo(def)
        assertEquals(2, patched.effects.size)
        assertEquals(EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("bleed"), 1, Expiry.Permanent), patched.effects[1])
    }

    @Test
    fun appendStatusOnHitDoesNotApplyToAnActionWithNeitherAttackNorSave() {
        val def = action(targeting = meleeSingle, effects = listOf(EffectTemplate.Heal(Ref.EachTarget, 5)))
        assertFalse(ActionPatch.AppendStatusOnHit(StatusId("bleed"), 1, Expiry.Permanent).appliesTo(def))
    }

    // --- IncreaseHits — docs/Knight-rework's multi-hit weapons, now upgradeable ---

    @Test
    fun increaseHitsAppliesToATopLevelRollAttack() {
        val def = action(
            targeting = meleeSingle,
            effects = listOf(EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = DiceSpec(1, 4), damageType = DamageType.Piercing, hits = 3)),
        )
        assertTrue(ActionPatch.IncreaseHits(1).appliesTo(def))
        val patched = ActionPatch.IncreaseHits(1).applyTo(def)
        assertEquals(4, (patched.effects.single() as EffectTemplate.RollAttack).hits)
    }

    @Test
    fun increaseHitsDefaultsTheBaseActionsImplicitSingleHitToTwo() {
        // No `hits` authored at all (defaults to 1, an ordinary single-hit attack) — the patch still
        // applies and turns it into a real multi-hit weapon, not a no-op.
        val def = action(
            targeting = meleeSingle,
            effects = listOf(EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = DiceSpec(1, 8), damageType = DamageType.Slashing)),
        )
        val patched = ActionPatch.IncreaseHits(1).applyTo(def)
        assertEquals(2, (patched.effects.single() as EffectTemplate.RollAttack).hits)
    }

    @Test
    fun increaseHitsReachesIntoARollSavesOnFail() {
        // Big Swing's own real shape: a top-level RollAttack AND a separate RollSave — confirms the
        // recursion also finds a RollAttack nested inside a save's own branch, not just top-level.
        val def = action(
            targeting = meleeSingle,
            effects = listOf(
                EffectTemplate.RollSave(
                    Ref.EachTarget, ability = de.jackbeback.pocketquest.core.model.Ability.Dex, dc = 10,
                    onFail = listOf(EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = DiceSpec(1, 6), damageType = DamageType.Fire, hits = 2)),
                ),
            ),
        )
        assertTrue(ActionPatch.IncreaseHits(1).appliesTo(def))
        val patched = ActionPatch.IncreaseHits(1).applyTo(def)
        val save = patched.effects.single() as EffectTemplate.RollSave
        assertEquals(3, (save.onFail.single() as EffectTemplate.RollAttack).hits)
    }

    @Test
    fun increaseHitsDoesNotApplyWithNoRollAttackAtAll() {
        val def = action(targeting = meleeSingle, effects = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 3, DamageType.Fire)))
        assertFalse(ActionPatch.IncreaseHits(1).appliesTo(def), "a plain DealDamage/RollSave action has no attack roll to hit multiple times")
    }
}
