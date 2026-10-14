package de.jackbeback.pocketquest.designer.graph

import androidx.compose.ui.geometry.Offset
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import tech.kloos.kompound.graph.KGraphState
import tech.kloos.kompound.graph.model.GraphCommand
import tech.kloos.kompound.graph.model.GraphNode
import tech.kloos.kompound.graph.model.NodeId
import tech.kloos.kompound.graph.model.PortId
import tech.kloos.kompound.graph.model.PortRef
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GraphLayoutPersistenceTest {
    private fun dmg(n: Int) = EffectTemplate.DealDamage(Ref.EachTarget, n, DamageType.Fire)
    private fun tmp(): File = Files.createTempDirectory("layout").toFile().also { it.deleteOnExit() }

    @Test fun canonicalIdsMatchWhatProjectGivesAfterInsertingAnEditorNode() {
        val s = KGraphState(EffectGraphCodec.project("t", listOf(dmg(1))).toKompound())
        s.execute(GraphCommand.AddNode(GraphNode(NodeId("DealDamage_3"), "effect", Offset.Zero, portsOf(dmg(9)), data = FxNode("", dmg(9)))))
        s.connect(PortRef(NodeId("0"), PortId(PORT_NEXT)), PortRef(NodeId("DealDamage_3"), PortId(PORT_IN)))
        val r = EffectGraphCodec.compile(s.graph.toFx("t"))
        assertEquals(mapOf(START to START, "0" to "0", "DealDamage_3" to "1"), r.canonicalIds)
        // and that really is the id a fresh projection of the result gives that node
        assertTrue(EffectGraphCodec.project("t", r.effects!!).nodes.any { it.id == "1" && it.template == dmg(9) })
    }

    @Test fun canonicalIdsOfNestedChains() {
        val save = EffectTemplate.RollSave(Ref.EachTarget, de.jackbeback.pocketquest.core.model.Ability.Dex, 12, onFail = listOf(dmg(1), dmg(2)))
        val g = EffectGraphCodec.project("t", listOf(save, dmg(3)))
        assertEquals(g.nodes.map { it.id }.toSet(), EffectGraphCodec.compile(g).canonicalIds.values.toSet())
    }

    @Test fun storeRoundTripsThroughTheFile() {
        val f = File(tmp(), "graph-layout.json")
        val saved = mapOf("0" to SavedPos(10f, 20f, "DealDamage"), START to SavedPos(0f, 0f, "start"))
        assertNull(GraphLayoutStore(f).save("action:a", saved))
        assertEquals(saved, GraphLayoutStore(f).positions("action:a"))
        assertEquals(emptyMap(), GraphLayoutStore(f).positions("action:other"))
    }

    @Test fun savingOneOwnerKeepsTheOthers() {
        val f = File(tmp(), "l.json")
        GraphLayoutStore(f).save("a", mapOf("0" to SavedPos(1f, 1f, "x")))
        GraphLayoutStore(f).save("b", mapOf("0" to SavedPos(2f, 2f, "y")))
        assertEquals(setOf("a", "b"), GraphLayoutStore(f).run { listOf("a", "b").filter { positions(it).isNotEmpty() }.toSet() })
    }

    @Test fun anUnreadableFileIsJustNoLayout() {
        val f = File(tmp(), "l.json").apply { writeText("{ not json") }
        assertEquals(emptyMap(), GraphLayoutStore(f).positions("a"))
    }

    @Test fun aFailedWriteIsReturnedNotSwallowed() {
        val dirAsFile = tmp() // a directory where a file is expected
        assertNotNull(GraphLayoutStore(dirAsFile).save("a", mapOf("0" to SavedPos(1f, 1f, "x"))))
    }

    @Test fun savedPositionsAreAppliedOnlyToTheSameKindOfNode() {
        val g = EffectGraphCodec.project("t", listOf(dmg(1), dmg(2)))
        val k = g.toKompound(mapOf("0" to SavedPos(500f, 600f, "DealDamage"), "1" to SavedPos(700f, 800f, "Heal")))
        assertEquals(Offset(500f, 600f), k.node(NodeId("0"))!!.position)
        assertTrue(k.node(NodeId("1"))!!.position != Offset(700f, 800f), "stale entry of a different kind was applied")
    }

    // ---- sync ----

    private class Harness(val file: File?, initial: List<EffectTemplate>) {
        val store = GraphLayoutStore(file)
        val state = KGraphState(EffectGraphCodec.project("t", initial).toKompound(store.positions("t")))
        val sync = EffectGraphSync("t", state, initial, store) {}.also { it.install() }
    }

    @Test fun movingANodeSavesItsPositionUnderTheCanonicalId() {
        val h = Harness(File(tmp(), "l.json"), listOf(dmg(1), dmg(2)))
        h.state.execute(GraphCommand.MoveNodes(mapOf(NodeId("1") to Offset(40f, 50f))))
        val saved = GraphLayoutStore(h.file).positions("t")
        assertEquals(setOf(START, "0", "1"), saved.keys)
        assertEquals(h.state.graph.node(NodeId("1"))!!.position.x, saved.getValue("1").x)
        assertNull(h.sync.layoutError)
    }

    @Test fun reloadingFromOutsideDoesNotWriteTheAutoLayout() {
        val f = File(tmp(), "l.json")
        val h = Harness(f, listOf(dmg(1)))
        h.sync.externalChange(listOf(dmg(1), dmg(2)))
        assertTrue(!f.exists(), "auto layout was written without the user moving anything")
    }

    @Test fun anInvalidGraphSavesNoLayout() {
        val f = File(tmp(), "l.json")
        val h = Harness(f, listOf(dmg(1)))
        h.state.execute(GraphCommand.AddNode(GraphNode(NodeId("lonely"), "effect", Offset.Zero, portsOf(dmg(9)), data = FxNode("", dmg(9)))))
        assertTrue(!f.exists())
    }

    @Test fun aLayoutWriteFailureIsSurfacedByTheSync() {
        val h = Harness(tmp(), listOf(dmg(1), dmg(2))) // directory as the layout file
        h.state.execute(GraphCommand.MoveNodes(mapOf(NodeId("1") to Offset(1f, 1f))))
        assertNotNull(h.sync.layoutError)
        assertTrue(h.sync.layoutError!!.startsWith("Layout not saved"))
    }

    @Test fun aSavedLayoutIsUsedWhenTheGraphIsOpenedAgain() {
        val f = File(tmp(), "l.json")
        val h = Harness(f, listOf(dmg(1), dmg(2)))
        h.state.execute(GraphCommand.MoveNodes(mapOf(NodeId("1") to Offset(333f, 444f))))
        val moved = h.state.graph.node(NodeId("1"))!!.position
        val reopened = EffectGraphCodec.project("t", listOf(dmg(1), dmg(2))).toKompound(GraphLayoutStore(f).positions("t"))
        assertEquals(moved, reopened.node(NodeId("1"))!!.position)
    }
}
