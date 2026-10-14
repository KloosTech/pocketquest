package de.jackbeback.pocketquest.designer.graph

import androidx.compose.ui.geometry.Offset
import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import tech.kloos.kompound.graph.KGraphState
import tech.kloos.kompound.graph.model.ConnectionCheck
import tech.kloos.kompound.graph.model.GraphNode
import tech.kloos.kompound.graph.model.NodeId
import tech.kloos.kompound.graph.model.PortId
import tech.kloos.kompound.graph.model.PortRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EffectGraphOpsTest {
    private fun dmg(n: Int) = EffectTemplate.DealDamage(Ref.EachTarget, n, DamageType.Fire)
    private fun save(onSuccess: List<EffectTemplate> = emptyList(), onFail: List<EffectTemplate> = emptyList()) =
        EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onSuccess = onSuccess, onFail = onFail)

    private fun stateOf(effects: List<EffectTemplate>) = KGraphState(EffectGraphCodec.project("t", effects).toKompound())
    private fun KGraphState.compiled() = EffectGraphCodec.compile(graph.toFx("t"))
    private fun KGraphState.effects() = compiled().also { assertEquals(emptyList(), it.problems.map { p -> p.message }) }.effects

    @Test fun liveGraphCompilesToWhatItWasProjectedFrom() {
        val fx = listOf(save(onFail = listOf(dmg(1))), dmg(2))
        assertEquals(fx, stateOf(fx).effects())
    }

    @Test fun deletingAMiddleEffectBridgesItsNeighbours() {
        val s = stateOf(listOf(dmg(1), dmg(2), dmg(3)))
        s.deleteEffectNode(NodeId("1"))
        assertEquals(listOf(dmg(1), dmg(3)), s.effects())
    }

    @Test fun deletingTheFirstAndLastEffect() {
        val s = stateOf(listOf(dmg(1), dmg(2), dmg(3)))
        s.deleteEffectNode(NodeId("0"))
        assertEquals(listOf(dmg(2), dmg(3)), s.effects())
        s.deleteEffectNode(NodeId("2"))
        assertEquals(listOf(dmg(2)), s.effects())
    }

    @Test fun deletingABranchTakesItsNestedChainsAndKeepsWhatFollows() {
        val s = stateOf(listOf(dmg(0), save(onSuccess = listOf(dmg(1)), onFail = listOf(dmg(2), dmg(3))), dmg(4)))
        s.deleteEffectNode(NodeId("1"))
        assertEquals(listOf(dmg(0), dmg(4)), s.effects())
        assertEquals(3, s.graph.nodes.size, "start + the two survivors, nothing orphaned")
    }

    @Test fun startCannotBeDeleted() {
        val s = stateOf(listOf(dmg(1)))
        s.deleteEffectNode(NodeId(START))
        assertTrue(s.graph.nodes.containsKey(NodeId(START)))
    }

    @Test fun deleteIsOneUndoStep() {
        val fx = listOf(dmg(0), save(onFail = listOf(dmg(1), dmg(2))), dmg(3))
        val s = stateOf(fx)
        s.deleteEffectNode(NodeId("1"))
        s.undo()
        assertEquals(fx, s.effects())
    }

    @Test fun editingAFieldKeepsTheWires() {
        val s = stateOf(listOf(dmg(1), dmg(2), dmg(3)))
        s.replaceTemplate(NodeId("1"), dmg(99))
        assertEquals(listOf(dmg(1), dmg(99), dmg(3)), s.effects())
    }

    @Test fun changingBranchToLeafDropsItsNestedChains() {
        val s = stateOf(listOf(save(onSuccess = listOf(dmg(1)), onFail = listOf(dmg(2), dmg(3))), dmg(4)))
        s.replaceTemplate(NodeId("0"), dmg(7))
        assertEquals(listOf(dmg(7), dmg(4)), s.effects())
        assertEquals(listOf("in", "next"), s.graph.node(NodeId("0"))!!.ports.map { it.id.value })
    }

    @Test fun changingLeafToBranchGivesItTheNewPorts() {
        val s = stateOf(listOf(dmg(1), dmg(2)))
        s.replaceTemplate(NodeId("0"), save())
        assertEquals(listOf("in", "success", "fail", "next"), s.graph.node(NodeId("0"))!!.ports.map { it.id.value })
        assertEquals(listOf(save(), dmg(2)), s.effects())
    }

    @Test fun anUnconnectedNodeIsReportedNotWritten() {
        val s = stateOf(listOf(dmg(1)))
        s.execute(tech.kloos.kompound.graph.model.GraphCommand.AddNode(GraphNode(NodeId("new"), "effect", Offset(5f, 5f), portsOf(dmg(9)), data = FxNode("new", dmg(9)))))
        val r = s.compiled()
        assertNull(r.effects)
        assertEquals(listOf(GraphProblem.Orphan("new")), r.problems)
    }

    @Test fun connectingTheNewNodeMakesItPartOfTheList() {
        val s = stateOf(listOf(dmg(1)))
        s.execute(tech.kloos.kompound.graph.model.GraphCommand.AddNode(GraphNode(NodeId("new"), "effect", Offset(5f, 5f), portsOf(dmg(9)), data = FxNode("new", dmg(9)))))
        assertIs<ConnectionCheck.Allowed>(s.connect(PortRef(NodeId("0"), PortId(PORT_NEXT)), PortRef(NodeId("new"), PortId(PORT_IN))))
        assertEquals(listOf(dmg(1), dmg(9)), s.effects())
    }

    @Test fun aSecondWireFromTheSamePortReplacesTheFirstInsteadOfFanningOut() {
        val s = stateOf(listOf(dmg(1), dmg(2)))
        s.execute(tech.kloos.kompound.graph.model.GraphCommand.AddNode(GraphNode(NodeId("new"), "effect", Offset(5f, 5f), portsOf(dmg(9)), data = FxNode("new", dmg(9)))))
        s.connect(PortRef(NodeId("0"), PortId(PORT_NEXT)), PortRef(NodeId("new"), PortId(PORT_IN)))
        // node "1" lost its incoming wire: reported, not silently dropped
        assertEquals(listOf(GraphProblem.Orphan("1")), s.compiled().problems)
    }

    @Test fun aCycleIsRefusedByThePolicy() {
        val s = stateOf(listOf(dmg(1), dmg(2)))
        val check = s.connect(PortRef(NodeId("1"), PortId(PORT_NEXT)), PortRef(NodeId("0"), PortId(PORT_IN)))
        assertTrue(check !is ConnectionCheck.Allowed, "cycle accepted: $check")
    }
}
