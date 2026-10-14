package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.style.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.FeatureId
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.ui.ink.ACCENT
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.OK
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.dropdown.KDropdown
import tech.kloos.kompound.dropdown.KMultiDropdown
import tech.kloos.kompound.graph.KNode
import tech.kloos.kompound.graph.KNodeGraph
import tech.kloos.kompound.graph.model.Edge
import tech.kloos.kompound.graph.model.EdgeId
import tech.kloos.kompound.graph.model.Graph
import tech.kloos.kompound.graph.model.GraphNode
import tech.kloos.kompound.graph.model.NodeId
import tech.kloos.kompound.graph.model.PortCapacity
import tech.kloos.kompound.graph.model.PortId
import tech.kloos.kompound.graph.model.PortRef
import tech.kloos.kompound.graph.model.PortSpec
import tech.kloos.kompound.graph.model.PortType
import tech.kloos.kompound.graph.rememberKGraphState
import tech.kloos.kompound.text.KText

/*
 * docs/64 phase 3c: the damage pipeline as a graph. READ-ONLY: the eight lanes are the engine's fixed order and are not
 * authored here; a step is edited where it is defined (and the designer has no editor for damageSteps yet — see docs/64).
 */

private val FLOW = PortType.of("flow")
private const val LANE_W = 250f
private const val LANE_GAP = 70f
private const val CARD_TOP = 200f
private const val CARD_STEP = 130f

private sealed interface PipeNode {
    data class Lane(val lane: PipelineLane) : PipeNode
    data class Card(val card: StepCard, val order: Int) : PipeNode
}

private fun laneNodeId(l: PipelineLane) = NodeId("lane-${l.name}")
private fun cardNodeId(c: StepCard) = NodeId("card-${c.id}")

/** Eight lanes left to right, each with its cards stacked below in application order. Positions are fixed, not auto-laid-out. */
internal fun pipelineGraph(cards: List<StepCard>): Graph {
    val nodes = mutableListOf<GraphNode>()
    val edges = mutableListOf<Edge>()
    fun wire(from: NodeId, fromPort: String, to: NodeId) {
        val f = PortRef(from, PortId(fromPort)); val t = PortRef(to, PortId("in"))
        edges += Edge(EdgeId("$f->$t"), f, t)
    }
    PipelineLane.entries.forEachIndexed { i, lane ->
        val x = i * (LANE_W + LANE_GAP)
        val ports = buildList {
            if (i > 0) add(PortSpec.input("in", "", FLOW))
            if (i < PipelineLane.entries.lastIndex) add(PortSpec.output("next", "Next", FLOW, PortCapacity.One))
        }
        nodes += GraphNode(laneNodeId(lane), "lane", Offset(x, 0f), ports, data = PipeNode.Lane(lane))
        if (i > 0) wire(laneNodeId(PipelineLane.entries[i - 1]), "next", laneNodeId(lane))
        // Cards hang below their lane with no wires: wires from a lane's right edge to a card's left edge loop backwards and add
        // nothing, the stacking already says "these run in this order, top first" (a step number is on each card).
        cards.filter { it.lane == lane }.forEachIndexed { k, card ->
            nodes += GraphNode(cardNodeId(card), "card", Offset(x, CARD_TOP + k * CARD_STEP), emptyList(), data = PipeNode.Card(card, k + 1))
        }
    }
    return Graph.of(nodes, edges)
}

private fun StepSource.accent(): Color = when (kind) {
    "Status" -> Color(0xFF6A1B9A)
    "Item" -> Color(0xFF8D6E63)
    "Feature" -> OK
    "Archetype" -> Color(0xFF1565C0)
    else -> INK_FAINT
}

private fun PipelineLane.accent(): Color = when (this) {
    PipelineLane.Apply -> DANGER
    PipelineLane.Retarget, PipelineLane.Prevent -> ACCENT
    else -> INK
}

/**
 * Pick what an entity carries (or pick nothing for every source in the catalog) and see which steps it collects, in the
 * order the engine runs them.
 */
@Composable
fun DamagePipelineView(catalog: Catalog, modifier: Modifier = Modifier) {
    var archetype by remember { mutableStateOf<ArchetypeId?>(null) }
    var features by remember { mutableStateOf(emptySet<FeatureId>()) }
    var items by remember { mutableStateOf(emptySet<ItemId>()) }
    var statuses by remember { mutableStateOf(emptySet<StatusId>()) }
    val sources = PipelineSources(archetype, features, items, statuses)
    val cards = remember(catalog, sources) { pipelineCards(catalog, sources) }
    val graph = remember(cards) { pipelineGraph(cards) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InkLabel("DAMAGE PIPELINE — the engine's fixed order. Pick sources to see what one entity would collect; pick none for everything in the catalog.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KDropdown(
                options = listOf<ArchetypeId?>(null) + catalog.archetypes.keys, selected = archetype, onSelect = { archetype = it },
                optionLabel = { it?.let { id -> catalog.archetypes[id]?.name } ?: "(no archetype)" }, label = "Archetype (innate steps)", placeholder = "(no archetype)", modifier = Modifier.width(220.dp),
            )
            KMultiDropdown(catalog.features.keys.toList(), features, { features = it }, optionLabel = { catalog.features[it]?.name ?: it.raw }, label = "Features", placeholder = "none", modifier = Modifier.width(200.dp))
            KMultiDropdown(catalog.items.keys.toList(), items, { items = it }, optionLabel = { catalog.items[it]?.name ?: it.raw }, label = "Equipment", placeholder = "none", modifier = Modifier.width(200.dp))
            KMultiDropdown(catalog.statuses.keys.toList(), statuses, { statuses = it }, optionLabel = { catalog.statuses[it]?.name ?: it.raw }, label = "Statuses", placeholder = "none", modifier = Modifier.width(200.dp))
        }
        if (cards.isEmpty()) KText("No damage steps contributed by these sources. (Resistance from modifiers still applies in lane 4.)")
        key(graph) {
            val state = rememberKGraphState(graph)
            KNodeGraph(state, modifier = Modifier.fillMaxWidth().height(460.dp), fitOnFirstLayout = true, readOnly = true) { node ->
                when (val d = node.data as PipeNode) {
                    is PipeNode.Lane -> KNode(node, title = d.lane.title, width = LANE_W.dp, headerStyle = Style { background(d.lane.accent()); contentColor(PAPER) }) {
                        if (node.port("in") != null) Input("in")
                        Content { KText(d.lane.blurb) }
                        if (node.port("next") != null) Output("next")
                    }
                    is PipeNode.Card -> KNode(node, title = d.card.step.title(), width = LANE_W.dp, headerStyle = Style { background(d.card.source.accent()); contentColor(PAPER) }) {
                        Content {
                            KText(d.card.step.summary())
                            KText("${d.card.source.kind}: ${d.card.source.name} · step ${d.order} in this lane", style = Style { contentColor(INK_FAINT) })
                        }
                    }
                }
            }
        }
    }
}
