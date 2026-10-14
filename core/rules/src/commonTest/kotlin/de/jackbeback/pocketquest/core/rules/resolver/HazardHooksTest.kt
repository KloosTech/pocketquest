package de.jackbeback.pocketquest.core.rules.resolver

import de.jackbeback.pocketquest.core.model.ActiveHazard
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.Effect
import de.jackbeback.pocketquest.core.model.EffectCause
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.HazardDef
import de.jackbeback.pocketquest.core.model.HazardId
import de.jackbeback.pocketquest.core.model.HazardZone
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.rules.TurnMoment
import de.jackbeback.pocketquest.core.rules.fixture.Scenario
import de.jackbeback.pocketquest.core.rules.fixture.scenario
import de.jackbeback.pocketquest.core.rules.matches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/63-hazard-tiles.md: HazardDef's four hooks (onEnter/onLeave/onTurnStart/onTurnEnd), the static/dynamic precedence, and EffectCause.FromHazard's attribution. */
class HazardHooksTest {

    private val lava = HazardDef(
        HazardId("lava"),
        "Lava",
        onEnter = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 3, DamageType.Fire)),
        onLeave = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 1, DamageType.Fire)),
        onTurnStart = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 2, DamageType.Fire)),
        onTurnEnd = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 4, DamageType.Fire)),
    )

    private fun withStaticHazard(s: Scenario, pos: GridPos, hazardId: String = "lava") =
        s.state.copy(map = s.state.map.copy(hazardZones = listOf(HazardZone(HazardId(hazardId), listOf(pos)))))

    // --- onEnter / onLeave (moveAlong) ---

    @Test
    fun onEnterFiresOnceWhenAMoveStepLandsOnTheHazardTile() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        val state = withStaticHazard(s, GridPos(1, 0))
        val move = Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0)))

        val out = applyEffect(state, move, emptyMap(), cat)
        assertEquals(
            listOf(Effect.DealDamage(s.id("hero"), 3, DamageType.Fire, cause = EffectCause.FromHazard(lava.id, bearerId = s.id("hero")))),
            out.spawn,
        )
    }

    @Test
    fun onLeaveFiresOnceWhenAMoveStepLeavesTheHazardTile() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        val state = withStaticHazard(s, GridPos(0, 0))
        val move = Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0)))

        val out = applyEffect(state, move, emptyMap(), cat)
        assertEquals(
            listOf(Effect.DealDamage(s.id("hero"), 1, DamageType.Fire, cause = EffectCause.FromHazard(lava.id, bearerId = s.id("hero")))),
            out.spawn,
        )
    }

    @Test
    fun bothOnLeaveAndOnEnterFireWhenSteppingDirectlyFromOneHazardTileToAnother() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        val state = s.state.copy(
            map = s.state.map.copy(hazardZones = listOf(HazardZone(lava.id, listOf(GridPos(0, 0), GridPos(1, 0))))),
        )
        val move = Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0)))

        val out = applyEffect(state, move, emptyMap(), cat)
        val cause = EffectCause.FromHazard(lava.id, bearerId = s.id("hero"))
        assertEquals(
            listOf(
                Effect.DealDamage(s.id("hero"), 1, DamageType.Fire, cause = cause), // onLeave (0,0)
                Effect.DealDamage(s.id("hero"), 3, DamageType.Fire, cause = cause), // onEnter (1,0)
            ),
            out.spawn,
        )
    }

    @Test
    fun neitherOnEnterNorOnLeaveFireWhenNoHazardIsInvolvedAtAll() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
        }
        val move = Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0)))
        val out = applyEffect(s.state, move, emptyMap(), s.catalog)
        assertEquals(emptyList(), out.spawn)
    }

    // --- dynamic (GameState.tileHazards) wins over static (BattleMap.hazardZones) ---

    @Test
    fun aDynamicHazardWinsOverAStaticOneOnTheSameTileAndCarriesItsSourceIdIntoTheCause() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            entity("wizard") { archetype("dummy"); at(5, 5); hp(20); ap(2) }
            initiative("hero")
        }
        val ice = HazardDef(HazardId("ice"), "Ice", onEnter = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 1, DamageType.Cold)))
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava, ice.id to ice))
        val state = withStaticHazard(s, GridPos(1, 0)).let {
            it.copy(tileHazards = mapOf(GridPos(1, 0) to ActiveHazard(ice.id, sourceId = s.id("wizard"), expiry = Expiry.Permanent, appliedAtVersion = 0)))
        }
        val move = Effect.MoveAlong(s.id("hero"), listOf(GridPos(1, 0)))

        val out = applyEffect(state, move, emptyMap(), cat)
        assertEquals(
            listOf(Effect.DealDamage(s.id("hero"), 1, DamageType.Cold, cause = EffectCause.FromHazard(ice.id, bearerId = s.id("hero"), sourceId = s.id("wizard")))),
            out.spawn,
            "the dynamic Ice hazard must win over the static Lava zone on the same tile",
        )
    }

    // --- onTurnStart / onTurnEnd (endTurn) ---

    @Test
    fun onTurnStartFiresForWhoeverIsStandingOnTheHazardWhenTheirTurnBegins() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            entity("goblin") { archetype("dummy"); at(1, 0); hp(20); ap(2) }
            initiative("hero", "goblin")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        val state = withStaticHazard(s, GridPos(1, 0)) // goblin's own tile

        val out = applyEffect(state, Effect.EndTurn(s.id("hero")), emptyMap(), cat)
        assertTrue(
            out.spawn.contains(Effect.DealDamage(s.id("goblin"), 2, DamageType.Fire, cause = EffectCause.FromHazard(lava.id, bearerId = s.id("goblin")))),
            "goblin's own onTurnStart tick must fire now that it's goblin's turn starting",
        )
    }

    @Test
    fun onTurnEndFiresForTheEndingEntitysOwnHazardTile() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            entity("goblin") { archetype("dummy"); at(5, 5); hp(20); ap(2) }
            initiative("hero", "goblin")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        val state = withStaticHazard(s, GridPos(0, 0)) // hero's own tile

        val out = applyEffect(state, Effect.EndTurn(s.id("hero")), emptyMap(), cat)
        assertTrue(
            out.spawn.contains(Effect.DealDamage(s.id("hero"), 4, DamageType.Fire, cause = EffectCause.FromHazard(lava.id, bearerId = s.id("hero")))),
            "hero's own onTurnEnd tick must fire on hero's own turn ending",
        )
    }

    @Test
    fun turnBoundaryTicksDoNotFireForAnEntityNotStandingOnAnyHazard() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            entity("goblin") { archetype("dummy"); at(5, 5); hp(20); ap(2) }
            initiative("hero", "goblin")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        // No hazard anywhere on the map at all.
        val out = applyEffect(s.state, Effect.EndTurn(s.id("hero")), emptyMap(), cat)
        assertTrue(out.spawn.none { it is Effect.DealDamage }, "no hazard on the map — neither onTurnEnd nor onTurnStart should fire")
    }

    // --- Expiry.matches sanity — mirrors Expiry's own existing semantics, not new logic ---

    @Test
    fun aDynamicHazardsExpiryUsesTheSameTurnMomentSemanticsActiveStatusAlreadyDoes() {
        val expiry = Expiry.EndOfRound(3)
        assertTrue(expiry.matches(TurnMoment.EndOfRound(3)))
        assertTrue(!expiry.matches(TurnMoment.EndOfRound(2)))
    }

    // --- setHazard's Expiry.Turns resolution (regression: a raw unresolved Turns(n) never matches
    // anything in Expiry.matches — that branch exists only for exhaustiveness — so a hazard authored
    // with "N turns" was silently equivalent to Permanent until setHazard resolved it, same as
    // applyStatus already does for ApplyStatus.expiry) ---

    @Test
    fun setHazardResolvesExpiryTurnsIntoAConcreteEndOfRound() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        val out = applyEffect(s.state, Effect.SetHazard(GridPos(1, 0), lava.id, sourceId = null, Expiry.Turns(2)), emptyMap(), cat)
        assertEquals(
            Expiry.EndOfRound(3),
            out.state.tileHazards.getValue(GridPos(1, 0)).expiry,
            "round 1 + Turns(2) must resolve to EndOfRound(3), same formula applyStatus already uses — never left as the raw Turns(2) ActiveHazard actually stores today",
        )
    }

    @Test
    fun aHazardSetWithATurnsDurationActuallyExpiresAfterThatManyRoundsEnd() {
        val s = scenario {
            map(10, 10)
            archetype("dummy") { hp = 20; ap = 2 }
            entity("hero") { archetype("dummy"); at(0, 0); hp(20); ap(2) }
            initiative("hero")
        }
        val cat = s.catalog.copy(hazards = mapOf(lava.id to lava))
        var state = applyEffect(s.state, Effect.SetHazard(GridPos(1, 0), lava.id, sourceId = null, Expiry.Turns(2)), emptyMap(), cat).state

        // A single-entity turn.order wraps every EndTurn straight into the next round (docs04's step
        // 7) — same "one call = one full round" shape :designer's Try Out dummy fight uses.
        state = applyEffect(state, Effect.EndTurn(s.id("hero")), emptyMap(), cat).state
        assertTrue(GridPos(1, 0) in state.tileHazards, "must still be present after only 1 of 2 rounds have ended")

        state = applyEffect(state, Effect.EndTurn(s.id("hero")), emptyMap(), cat).state
        assertTrue(GridPos(1, 0) in state.tileHazards, "must still be present right as the 2nd round ends — resolved expiry is EndOfRound(3), not (2)")

        state = applyEffect(state, Effect.EndTurn(s.id("hero")), emptyMap(), cat).state
        assertTrue(GridPos(1, 0) !in state.tileHazards, "must be gone once the 3rd round (round 1 + Turns(2)) actually ends")
    }
}
