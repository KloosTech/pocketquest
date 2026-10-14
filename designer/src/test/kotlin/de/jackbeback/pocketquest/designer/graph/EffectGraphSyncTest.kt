package de.jackbeback.pocketquest.designer.graph

import androidx.compose.ui.geometry.Offset
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import tech.kloos.kompound.graph.KGraphState
import tech.kloos.kompound.graph.model.GraphCommand
import tech.kloos.kompound.graph.model.GraphNode
import tech.kloos.kompound.graph.model.NodeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EffectGraphSyncTest {
    private fun dmg(n: Int) = EffectTemplate.DealDamage(Ref.EachTarget, n, DamageType.Fire)

    private class Harness(initial: List<EffectTemplate>) {
        val emitted = mutableListOf<List<EffectTemplate>>()
        val state = KGraphState(EffectGraphCodec.project("t", initial).toKompound())
        val sync = EffectGraphSync("t", state, initial) { emitted += it }.also { it.install() }
    }

    @Test fun aValidEditIsWrittenBack() {
        val h = Harness(listOf(dmg(1), dmg(2)))
        h.state.replaceTemplate(NodeId("0"), dmg(5))
        assertEquals(listOf(listOf(dmg(5), dmg(2))), h.emitted.toList())
        assertTrue(h.sync.problems.isEmpty())
    }

    @Test fun anInvalidGraphIsReportedAndNotWritten() {
        val h = Harness(listOf(dmg(1)))
        h.state.execute(GraphCommand.AddNode(GraphNode(NodeId("new"), "effect", Offset.Zero, portsOf(dmg(9)), data = FxNode("new", dmg(9)))))
        assertEquals(emptyList<List<EffectTemplate>>(), h.emitted)
        assertEquals(listOf(GraphProblem.Orphan("new")), h.sync.problems)
    }

    @Test fun fixingTheProblemWritesTheListAndClearsTheReport() {
        val h = Harness(listOf(dmg(1), dmg(2)))
        h.state.deleteEffectNode(NodeId("0")) // bridges start -> 1: valid
        assertEquals(listOf(listOf(dmg(2))), h.emitted.toList())
        assertTrue(h.sync.problems.isEmpty())
    }

    @Test fun undoIsWrittenBackToo() {
        val h = Harness(listOf(dmg(1), dmg(2)))
        h.state.deleteEffectNode(NodeId("0"))
        h.state.undo()
        assertEquals(listOf(listOf(dmg(2)), listOf(dmg(1), dmg(2))), h.emitted.toList())
    }

    @Test fun anExternalChangeReloadsTheGraphWithoutWritingBack() {
        val h = Harness(listOf(dmg(1)))
        h.sync.externalChange(listOf(dmg(1), dmg(7)))
        assertEquals(emptyList<List<EffectTemplate>>(), h.emitted)
        assertEquals(listOf(dmg(1), dmg(7)), EffectGraphCodec.compile(h.state.graph.toFx("t")).effects)
    }

    @Test fun theEchoOfOurOwnWriteDoesNotReloadTheGraph() {
        val h = Harness(listOf(dmg(1), dmg(2)))
        h.state.replaceTemplate(NodeId("0"), dmg(5))
        h.state.select(NodeId("1"))
        val graphBefore = h.state.graph
        h.sync.externalChange(h.emitted.single()) // the parent passes our own output back down
        assertTrue(h.state.graph === graphBefore, "graph was reloaded")
        assertEquals(setOf(NodeId("1")), h.state.selection, "selection lost")
    }

    @Test fun anExternalChangeEqualToTheInitialListIsIgnored() {
        val h = Harness(listOf(dmg(1)))
        val before = h.state.graph
        h.sync.externalChange(listOf(dmg(1)))
        assertTrue(h.state.graph === before)
    }
}
