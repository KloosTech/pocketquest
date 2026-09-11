package de.jackbeback.pocketquest.core.rules.resolver

import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.Effect
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.rules.fixture.Scenario
import de.jackbeback.pocketquest.core.rules.fixture.scenario
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/Knight-rework: [de.jackbeback.pocketquest.core.model.StatusDef.onMoved]/[onDeath]/[onHitByAttack] — the tick hooks alongside the existing onTurnStart one. */
class StatusHooksTest {

    private fun withStatus(s: Scenario, onWhom: String, status: String, expiry: Expiry, source: String? = null, stacks: Int = 1) =
        s.state.copy(
            entities = s.state.entities.map {
                if (it.id == s.id(onWhom)) {
                    it.copy(statuses = it.statuses + de.jackbeback.pocketquest.core.model.ActiveStatus(
                        def = StatusId(status), sourceId = source?.let { n -> s.id(n) }, linkId = null,
                        stacks = stacks, expiry = expiry, appliedAtVersion = 0,
                    ))
                } else it
            },
        )

    @Test
    fun onMovedTicksOncePerStepScalingWithTheStatusesOwnCurrentStackCount() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
            statusDef("bleed") {
                onMoved(EffectTemplate.DealDamage(Ref.EachTarget, amount = 0, damageType = DamageType.Piercing, perStack = 2))
            }
        }
        val state = withStatus(s, "hero", "bleed", Expiry.Permanent, stacks = 3)
        val move = Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0), GridPos(2, 0)))

        val out = applyEffect(state, move, emptyMap(), s.catalog)
        assertEquals(
            listOf(
                Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0), GridPos(2, 0)), index = 1),
                Effect.DealDamage(s.id("hero"), 6, DamageType.Piercing, cause = de.jackbeback.pocketquest.core.model.EffectCause.FromStatus(StatusId("bleed"), bearerId = s.id("hero"))),
            ),
            out.spawn,
        )
    }

    @Test
    fun onDeathFiresOnceWhenTheKillingBlowLandsUsingTheDyingEntityItselfAsCaster() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 10; ap = 2 }
            entity("bleeder") { archetype("dummy"); at(0, 0); hp(10); ap(2) }
            entity("striker") { archetype("dummy"); at(9, 9); hp(10); ap(2) }
            initiative("bleeder", "striker")
            statusDef("bleed") {
                // Ref.Caster must resolve to bleeder (the dying entity), not the status's own
                // sourceId (striker) — see StatusDef.onDeath's own doc comment.
                onDeath(EffectTemplate.DealDamage(Ref.Caster, amount = 1, damageType = DamageType.Poison))
            }
        }
        val state = withStatus(s, "bleeder", "bleed", Expiry.Permanent, source = "striker")

        val out = applyEffect(state, Effect.DealDamage(s.id("bleeder"), 10, DamageType.Slashing), emptyMap(), s.catalog)
        assertTrue(out.events.any { it == de.jackbeback.pocketquest.core.model.GameEvent.Died(s.id("bleeder")) })
        assertEquals(
            listOf(Effect.DealDamage(s.id("bleeder"), 1, DamageType.Poison, cause = de.jackbeback.pocketquest.core.model.EffectCause.FromStatus(StatusId("bleed"), bearerId = s.id("bleeder"), sourceId = s.id("striker")))),
            out.spawn,
        )
    }

    @Test
    fun onDeathDoesNotFireWhenDamageDoesNotKill() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 10; ap = 2 }
            entity("bleeder") { archetype("dummy"); at(0, 0); hp(10); ap(2) }
            initiative("bleeder")
            statusDef("bleed") {
                onDeath(EffectTemplate.DealDamage(Ref.Caster, amount = 1, damageType = DamageType.Poison))
            }
        }
        val state = withStatus(s, "bleeder", "bleed", Expiry.Permanent)

        val out = applyEffect(state, Effect.DealDamage(s.id("bleeder"), 3, DamageType.Slashing), emptyMap(), s.catalog)
        assertEquals(emptyList(), out.spawn)
    }

    // --- docs/Knight-rework: onHitByAttack — "low-damage multi-hit weapon pops a stacking bleed" ---

    @Test
    fun onHitByAttackFiresOncePerLandedHitScalingWithTheStatusesOwnCurrentStackCount() {
        val s = scenario {
            map(10, 10)
            archetype("attacker") { hp = 10 }
            archetype("lowAc") { hp = 10; ac = 12 } // 10.5 + 4 = 14.5 >= 12 -> Expected mode hits
            entity("hero") { archetype("attacker"); at(0, 0); hp(10) }
            entity("bleeder") { archetype("lowAc"); at(1, 0); hp(10) }
            statusDef("bleed") {
                onHitByAttack(de.jackbeback.pocketquest.core.model.EffectTemplate.DealDamage(Ref.EachTarget, amount = 0, damageType = DamageType.Piercing, perStack = 2))
            }
        }
        val state = withStatus(s, "bleeder", "bleed", Expiry.Permanent, stacks = 3)
        val effect = Effect.RollAttack(s.id("hero"), s.id("bleeder"), attackBonus = 4, damage = de.jackbeback.pocketquest.core.model.DiceSpec(1, 6, 3), damageType = DamageType.Slashing)

        val out = applyEffect(state, effect, emptyMap(), s.catalog, mode = RngMode.Expected)

        assertEquals(
            listOf(
                Effect.DealDamage(s.id("bleeder"), 7, DamageType.Slashing, source = s.id("hero")),
                Effect.DealDamage(s.id("bleeder"), 6, DamageType.Piercing, cause = de.jackbeback.pocketquest.core.model.EffectCause.FromStatus(StatusId("bleed"), bearerId = s.id("bleeder"))),
            ),
            out.spawn,
            "the landed hit's own DealDamage, then the bleed's onHitByAttack tick (2 per stack x 3 stacks)",
        )
    }

    @Test
    fun onHitByAttackDoesNotFireOnAMiss() {
        val s = scenario {
            map(10, 10)
            archetype("attacker") { hp = 10 }
            archetype("highAc") { hp = 10; ac = 25 } // 10.5 + 4 = 14.5 < 25 -> Expected mode misses
            entity("hero") { archetype("attacker"); at(0, 0); hp(10) }
            entity("bleeder") { archetype("highAc"); at(1, 0); hp(10) }
            statusDef("bleed") {
                onHitByAttack(de.jackbeback.pocketquest.core.model.EffectTemplate.DealDamage(Ref.EachTarget, amount = 5, damageType = DamageType.Piercing))
            }
        }
        val state = withStatus(s, "bleeder", "bleed", Expiry.Permanent)
        val effect = Effect.RollAttack(s.id("hero"), s.id("bleeder"), attackBonus = 4, damage = de.jackbeback.pocketquest.core.model.DiceSpec(1, 6, 3), damageType = DamageType.Slashing)

        val out = applyEffect(state, effect, emptyMap(), s.catalog, mode = RngMode.Expected)

        assertEquals(emptyList(), out.spawn, "a miss deals no damage and must not pop the bearer's on-hit statuses either")
    }

    @Test
    fun onHitByAttackDoesNotFireForDamageWithNoAttackRollBehindIt() {
        // A status's own onTurnStart/onDeath DealDamage (no RollAttack involved at all) must never
        // itself re-trigger onHitByAttack — "on attack" means an attack ROLL landed, not "any
        // damage from any source," see StatusDef.onHitByAttack's own doc comment.
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 10; ap = 2 }
            entity("bleeder") { archetype("dummy"); at(0, 0); hp(10); ap(2) }
            initiative("bleeder")
            statusDef("bleed") {
                onHitByAttack(de.jackbeback.pocketquest.core.model.EffectTemplate.DealDamage(Ref.EachTarget, amount = 5, damageType = DamageType.Piercing))
            }
        }
        val state = withStatus(s, "bleeder", "bleed", Expiry.Permanent)

        val out = applyEffect(state, Effect.DealDamage(s.id("bleeder"), 3, DamageType.Fire), emptyMap(), s.catalog)
        assertEquals(emptyList(), out.spawn)
    }
}
