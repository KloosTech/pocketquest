package de.jackbeback.pocketquest.ui

import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.GameEvent
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import de.jackbeback.pocketquest.ui.run.GameplaySettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DirectorTest {

    // choreograph() only needs a real GameState/Catalog for ActionStarted's projectile-travel beat
    // (docs/24-projectile-travel-animation.md) — every other event ignores both, this bare state is
    // enough for those.
    private val state = GameState(
        entities = emptyList(), map = BattleMap(1, 1),
        turn = TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = TurnPhase.Main),
        rng = RngState(seed = 0L),
    )
    private val catalog = Catalog()

    /** KNOWN_ISSUES.md #1 — choreograph() had no MoveStepped branch at all; movement never animated. */
    @Test
    fun moveSteppedProducesABlockingWalkBeat() {
        val event = GameEvent.MoveStepped(EntityId(0), GridPos(0, 0), GridPos(1, 0))
        val beats = choreograph(event, state, catalog)
        assertEquals(1, beats.size)
        assertIs<Timing.Blocking>(beats.single().timing)
    }

    // --- Real bug: the HIT/MISS telegraph and the next event's floating damage/heal number used
    // to appear on screen at basically the same time, because the telegraph beat was Timing.Parallel
    // — it let the player move straight on to the next event's beats without waiting for the
    // telegraph's own rise/fade to finish. Blocking (every beat here) makes them play strictly one
    // after another through the AnimationPlayer's own existing queue.

    @Test
    fun attackRolledBeatsAreAllBlockingSoTheTelegraphFinishesBeforeTheNextEventStarts() {
        val event = GameEvent.AttackRolled(EntityId(1), EntityId(2), d20 = 15, mod = 5, ac = 12, hit = true)
        val beats = choreograph(event, state, catalog)
        assertEquals(3, beats.size, "dice roll + pulse + telegraph")
        assertTrue(beats.all { it.timing is Timing.Blocking }, "no beat here may be Parallel — that's exactly what let the telegraph and the next event's floating number race")
    }

    @Test
    fun saveRolledBeatsAreAllBlocking() {
        val event = GameEvent.SaveRolled(EntityId(2), Ability.Dex, d20 = 12, mod = 2, dc = 14, success = false)
        val beats = choreograph(event, state, catalog)
        assertEquals(2, beats.size, "dice roll + telegraph")
        assertTrue(beats.all { it.timing is Timing.Blocking })
    }

    // --- GameplaySettings: attack/save roll animation toggles, so a player can skip the dice-tumble
    // display specifically without losing the rest of the feedback (pulse, telegraph).

    @Test
    fun attackRollAnimationDisabledSkipsOnlyTheDiceRollBeat() {
        val event = GameEvent.AttackRolled(EntityId(1), EntityId(2), d20 = 15, mod = 5, ac = 12, hit = true)
        val beats = choreograph(event, state, catalog, GameplaySettings(attackRollAnimationEnabled = false))
        assertEquals(2, beats.size, "pulse + telegraph, no dice roll")
    }

    @Test
    fun saveRollAnimationDisabledSkipsOnlyTheDiceRollBeat() {
        val event = GameEvent.SaveRolled(EntityId(2), Ability.Dex, d20 = 12, mod = 2, dc = 14, success = false)
        val beats = choreograph(event, state, catalog, GameplaySettings(saveRollAnimationEnabled = false))
        assertEquals(1, beats.size, "telegraph only, no dice roll")
    }
}
