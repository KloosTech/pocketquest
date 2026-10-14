package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Stable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.style.Style
import androidx.compose.runtime.Composable
import de.jackbeback.pocketquest.ui.ink.InkButton
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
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

/** What is picked in the pipeline tab. Shared by the tab and the full-window editor so both show the same thing. */
@Stable
private class PipelineUi {
    var archetype by mutableStateOf<ArchetypeId?>(null)
    var features by mutableStateOf(emptySet<FeatureId>())
    var items by mutableStateOf(emptySet<ItemId>())
    var statuses by mutableStateOf(emptySet<StatusId>())
    var addTo by mutableStateOf<StepOwner?>(null)
    var selected by mutableStateOf<Pair<StepOwner, Int>?>(null)
    val sources get() = PipelineSources(archetype, features, items, statuses)

    /** A step added to a source the filter hides would vanish; widen the filter to include it. */
    fun reveal(owner: StepOwner) {
        if (sources.isEmpty) return
        when (owner.kind) {
            OwnerKind.Archetype -> archetype = ArchetypeId(owner.id)
            OwnerKind.Feature -> features = features + FeatureId(owner.id)
            OwnerKind.Item -> items = items + ItemId(owner.id)
            OwnerKind.Status -> statuses = statuses + StatusId(owner.id)
        }
    }
}

private fun PipeNode.estimatedSize(): Size = when (this) {
    is PipeNode.Lane -> Size(LANE_W, 170f)
    is PipeNode.Card -> Size(LANE_W, 110f)
}

@Composable
private fun PipelineSelectors(ui: PipelineUi, catalog: Catalog, target: StepOwner?, editable: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KDropdown(
            options = listOf<ArchetypeId?>(null) + catalog.archetypes.keys, selected = ui.archetype, onSelect = { ui.archetype = it },
            optionLabel = { it?.let { id -> catalog.archetypes[id]?.name } ?: "(no archetype)" }, label = "Archetype (innate steps)", placeholder = "(no archetype)", modifier = Modifier.width(220.dp),
        )
        KMultiDropdown(catalog.features.keys.toList(), ui.features, { ui.features = it }, optionLabel = { catalog.features[it]?.name ?: it.raw }, label = "Features", placeholder = "none", modifier = Modifier.width(200.dp))
        KMultiDropdown(catalog.items.keys.toList(), ui.items, { ui.items = it }, optionLabel = { catalog.items[it]?.name ?: it.raw }, label = "Equipment", placeholder = "none", modifier = Modifier.width(200.dp))
        KMultiDropdown(catalog.statuses.keys.toList(), ui.statuses, { ui.statuses = it }, optionLabel = { catalog.statuses[it]?.name ?: it.raw }, label = "Statuses", placeholder = "none", modifier = Modifier.width(200.dp))
    }
    if (editable) {
        KDropdown(
            options = catalog.stepOwners(), selected = target, onSelect = { ui.addTo = it },
            optionLabel = { "${it.kind.label}: ${catalog.nameOf(it)}" }, label = "New steps go to", modifier = Modifier.width(320.dp),
        )
    }
}

/** One lane or card. [onAdd] (lanes only) is `null` in the picture, where there is nothing to click. */
@Composable
private fun PipelineNode(node: GraphNode, onAdd: ((PipelineLane) -> Unit)?) {
    when (val d = node.data as PipeNode) {
        is PipeNode.Lane -> KNode(node, title = d.lane.title, width = LANE_W.dp, headerStyle = Style { background(d.lane.accent()); contentColor(PAPER) }) {
            if (node.port("in") != null) Input("in")
            Content {
                KText(d.lane.blurb)
                if (onAdd != null && defaultStepFor(d.lane) != null) InkButton("+ Add step", onClick = { onAdd(d.lane) })
            }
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

/** The interactive pipeline: canvas that owns the pointer, add buttons on lanes, selection, and the step inspector. [fill] gives the canvas all the room. */
@Composable
private fun PipelineEditor(ui: PipelineUi, catalog: Catalog, cards: List<StepCard>, target: StepOwner?, onCatalogChange: (Catalog) -> Unit, modifier: Modifier, fill: Boolean) {
    val graph = remember(cards) { pipelineGraph(cards) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        key(graph) {
            val state = rememberKGraphState(graph)
            FitWhenSettled(state)
            // The graph is rebuilt on every edit: remember the selected card by (owner, index) and re-select it.
            LaunchedEffect(state) {
                ui.selected?.let { sel -> cards.firstOrNull { it.owner == sel.first && it.index == sel.second }?.let { state.select(cardNodeId(it)) } }
                snapshotFlow { state.selection.singleOrNull() }.collect { id ->
                    val card = id?.let { n -> cards.firstOrNull { cardNodeId(it) == n } } ?: return@collect
                    ui.selected = card.owner to card.index
                }
            }
            KNodeGraph(state, modifier = if (fill) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(460.dp), fitOnFirstLayout = true, readOnly = true) { node ->
                PipelineNode(node, onAdd = target?.let { t ->
                    { lane ->
                        defaultStepFor(lane)?.let { fresh ->
                            onCatalogChange(catalog.addDamageStep(t, fresh)); ui.reveal(t); ui.selected = t to catalog.damageStepsOf(t).size
                        }
                    }
                })
            }
        }
        val sel = ui.selected
        val step = sel?.let { catalog.damageStepsOf(it.first).getOrNull(it.second) }
        // The canvas takes the space, so a tall step editor scrolls inside a bounded strip.
        val inspector = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())
        if (sel != null && step != null) {
            val (owner, index) = sel
            Column(inspector, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InkLabel("SELECTED STEP — ${owner.kind.label}: ${catalog.nameOf(owner)}, step ${index + 1} of ${catalog.damageStepsOf(owner).size}")
                DamageStepEditor(
                    step = step,
                    resetKey = owner to index,
                    onChange = { onCatalogChange(catalog.replaceDamageStep(owner, index, it)) },
                    onRemove = { onCatalogChange(catalog.removeDamageStep(owner, index)); ui.selected = null },
                    onMove = { d -> onCatalogChange(catalog.moveDamageStep(owner, index, d)); ui.selected = owner to (index + d).coerceIn(0, catalog.damageStepsOf(owner).lastIndex) },
                )
            }
        } else {
            InkLabel("Click a step to edit it, or use + Add step on a lane. Drag the canvas to pan, scroll to zoom.")
        }
    }
}

/**
 * Pick what an entity carries (or pick nothing for every source in the catalog) and see which steps it collects, in the
 * order the engine runs them. The tab shows a fixed-size picture (so the wheel scrolls the page); with [onCatalogChange]
 * an Edit button, or a click on the picture, opens the same view full-window with an interactive canvas.
 */
@Composable
fun DamagePipelineView(catalog: Catalog, modifier: Modifier = Modifier, onCatalogChange: ((Catalog) -> Unit)? = null) {
    val ui = remember { PipelineUi() }
    val cards = remember(catalog, ui.sources) { pipelineCards(catalog, ui.sources) }
    val editable = onCatalogChange != null
    val target = ui.addTo?.takeIf { it in catalog.stepOwners() } ?: cards.firstOrNull()?.owner ?: catalog.stepOwners().firstOrNull()
    var editing by remember { mutableStateOf(false) }
    val intro = "DAMAGE PIPELINE — the engine's fixed order. Pick sources to see what one entity would collect; pick none for everything in the catalog."

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InkLabel(intro)
        PipelineSelectors(ui, catalog, target, editable)
        if (cards.isEmpty()) KText("No damage steps contributed by these sources. (Resistance from modifiers still applies in lane 4.)")
        val graph = remember(cards) { pipelineGraph(cards) }
        StaticGraph(graph, sizeOf = { (it.data as PipeNode).estimatedSize() }, onOpen = if (editable) ({ editing = true }) else null) { node ->
            PipelineNode(node, onAdd = null)
        }
        if (editable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                InkButton("Edit pipeline…", emphasized = true, onClick = { editing = true })
                KText("Opens a full-window editor.")
            }
        }
    }
    if (editable && editing) {
        FullscreenEditor(title = "Edit damage pipeline", onClose = { editing = false }) { fill ->
            Column(fill, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InkLabel(intro)
                PipelineSelectors(ui, catalog, target, editable = true)
                PipelineEditor(ui, catalog, cards, target, onCatalogChange!!, Modifier.fillMaxWidth().weight(1f), fill = true)
            }
        }
    }
}
