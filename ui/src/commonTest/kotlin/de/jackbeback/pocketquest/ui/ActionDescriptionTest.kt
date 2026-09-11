package de.jackbeback.pocketquest.ui

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.HealStep
import de.jackbeback.pocketquest.core.model.Modifier
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.RunEffect
import de.jackbeback.pocketquest.core.model.RunEffectTarget
import de.jackbeback.pocketquest.core.model.StackPolicy
import de.jackbeback.pocketquest.core.model.StackRef
import de.jackbeback.pocketquest.core.model.Stat
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.StepCondition
import de.jackbeback.pocketquest.core.model.StepRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/58-guide-system.md: the Guide's whole Actions/Statuses/Bestiary/Items categories are built directly on these generator functions — a wrong sentence here is a wrong Guide entry. */
class ActionDescriptionTest {

    private val catalog = Catalog(statuses = mapOf(StatusId("bleed") to StatusDef(StatusId("bleed"), "Bleeding", StackPolicy.AddStacks)))

    @Test
    fun describeStatusCoversOnMovedAndOnDeathAlongsideOnTurnStartAndDecay() {
        // Real bug found live: this session added StatusDef.onMoved/onDeath but never wired them
        // into describeStatus — the Inspect card silently omitted them.
        val def = StatusDef(
            StatusId("thorns"), "Thorns", StackPolicy.Refresh,
            description = "A ring of brambles.",
            onTurnStart = listOf(EffectTemplate.DealDamage(Ref.EachTarget, amount = 1, damageType = DamageType.Piercing)),
            onMoved = listOf(EffectTemplate.DealDamage(Ref.EachTarget, amount = 2, damageType = DamageType.Piercing)),
            onDeath = listOf(EffectTemplate.DealDamage(Ref.EachTarget, amount = 3, damageType = DamageType.Piercing)),
            decayStacksPerTurn = 1,
        )
        val text = describeStatus(def, catalog)
        assertTrue(text.startsWith("A ring of brambles."), "flavor description must lead")
        assertTrue(text.contains("Deals 1 Piercing damage."), "onTurnStart must still be covered")
        assertTrue(text.contains("Each tile moved:"), "onMoved must be covered")
        assertTrue(text.contains("On death:"), "onDeath must be covered")
        assertTrue(text.contains("Loses 1 stack"), "decay must still be covered")
    }

    @Test
    fun dealDamageWithStatusOnStackRefNamesTheScalingStatus() {
        // Real bug found live: StackRef.StatusOn (Shield Bash's Guard-charge bonus) described as a
        // flat "Deals 0 ... damage" with the perStack scaling silently unexplained.
        val template = EffectTemplate.DealDamage(
            Ref.EachTarget, amount = 3, damageType = DamageType.Bludgeoning, perStack = 3,
            stacksOf = StackRef.StatusOn(Ref.Caster, StatusId("bleed")),
        )
        assertEquals("Deals 3 Bludgeoning damage (+3 per stack of Bleeding).", describeEffects(listOf(template), catalog))
    }

    @Test
    fun dealDamageWithTickingStackRefKeepsThePerStackPhrasing() {
        val perStackOnly = EffectTemplate.DealDamage(Ref.EachTarget, amount = 0, damageType = DamageType.Piercing, perStack = 2)
        assertEquals("Deals 2 Piercing damage per stack.", describeEffects(listOf(perStackOnly), catalog))
    }

    @Test
    fun applyStatusToAdjacentEnemiesSaysNearbyEnemiesNotTheTarget() {
        // Real bug found live: "the target" is actively misleading for Ref.AdjacentEnemies (Bleed's
        // on-death spread) — it never hits "the target," it hits whoever's standing nearby.
        val template = EffectTemplate.ApplyStatus(Ref.AdjacentEnemies, StatusId("bleed"), stacks = 2, expiry = Expiry.Permanent)
        assertEquals("Applies Bleeding (2x) to nearby enemies.", describeEffects(listOf(template), catalog))
    }

    @Test
    fun applyStatusToEachTargetStillSaysTheTarget() {
        val template = EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("bleed"), stacks = 1, expiry = Expiry.Permanent)
        assertEquals("Applies Bleeding (1x) to the target.", describeEffects(listOf(template), catalog))
    }

    @Test
    fun describeModifiersCoversEveryVariant() {
        val text = describeModifiers(listOf(Modifier.Add(Stat.ArmorClass, 2)))
        assertEquals("+2 ArmorClass.", text)
    }

    @Test
    fun describeDamageStepsExplainsARetargetWithARangeCondition() {
        val step = DamageStep.Retarget(StepRef.StatusSource, StepCondition(refWithinTiles = 1))
        assertEquals("Redirects damage to whoever applied this if they're within 1 tile(s).", describeDamageSteps(listOf(step)))
    }

    @Test
    fun describeHealStepsExplainsAScale() {
        assertEquals("×1.5 healing.", describeHealSteps(listOf(HealStep.Scale(1.5f))))
    }

    @Test
    fun describeRunEffectsExplainsAGoldGrant() {
        assertEquals("Grants 50 gold.", describeRunEffects(listOf(RunEffect.GrantCurrency(50))))
        assertEquals("Deals 5 damage to WholeParty.", describeRunEffects(listOf(RunEffect.DamageParty(5, RunEffectTarget.WholeParty))))
    }
}
