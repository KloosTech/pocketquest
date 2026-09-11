package de.jackbeback.pocketquest.ui

import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnimationPlayerTest {

    private val world = VisualWorld(
        GameState(entities = emptyList(), map = BattleMap(1, 1), turn = TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = TurnPhase.Main), rng = RngState(seed = 0)),
        tilePx = 1f,
    )

    /**
     * Real bug found tracing an intermittent "enemy AI stops taking its turn, game loop
     * completely broken" report: [AnimationPlayer.run] used to let an uncaught exception from any
     * beat's `play()` propagate straight out of its `for` loop, permanently killing the once-per-
     * encounter player coroutine — every later `enqueue()`/`awaitDrained()` call would then hang
     * forever with no way to recover. Pins the actual fix: a throwing beat must not stop later
     * beats from draining, and `isPlaying` must not get stuck `true` (which is exactly what would
     * make `awaitDrained()` hang).
     */
    @Test
    fun aBeatThatThrowsDoesNotStopLaterBeatsOrPermanentlyStickIsPlaying() = runTest {
        val errors = mutableListOf<Throwable>()
        val player = AnimationPlayer(world, onBeatError = { errors += it })
        var laterBeatRan = false

        player.enqueue(
            listOf(
                Beat(Timing.Blocking) { throw IllegalStateException("boom") },
                Beat(Timing.Blocking) { laterBeatRan = true },
            ),
        )
        player.close()
        player.run() // bounded — returns once the closed queue is fully drained, see close()'s own doc comment

        assertTrue(laterBeatRan, "a beat after a throwing one must still run")
        assertEquals(1, errors.size, "the thrown exception must reach onBeatError, not be silently lost")
        assertFalse(player.isPlaying.value, "isPlaying must not get stuck true — that's exactly what would make a future awaitDrained() hang forever")
    }
}
