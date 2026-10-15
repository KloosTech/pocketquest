package de.jackbeback.pocketquest.designer.graph

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.style.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.ui.describeEffects
import de.jackbeback.pocketquest.ui.ink.ACCENT
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.designer.help.LocalHelpStrings
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkTooltip
import de.jackbeback.pocketquest.ui.ink.OK
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.graph.KNode
import tech.kloos.kompound.graph.KNodeGraph
import tech.kloos.kompound.graph.layout.GraphLayout
import tech.kloos.kompound.graph.layout.LayoutOptions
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
 * docs/64 phase 3a: READ-ONLY projection of an authored effect list onto Kompound's node graph. The pure
 * EffectGraph (EffectGraph.kt) stays Compose-free; this file is the only place that knows about Kompound.
 * Editing arrives in phase 3b; until then the form editor stays the way to change anything.
 */

private val FLOW = PortType.of("flow")

private fun portLabel(port: String) = when (port) {
    PORT_OUT -> "Cast"
    PORT_NEXT -> "Then"
    PORT_SUCCESS -> "Success"
    PORT_FAIL -> "Fail"
    PORT_WALL_HIT -> "Wall hit"
    else -> port
}

/** Ports of a node: start has only `out`; an effect has `in` plus its outputs. Every port takes one wire (chains and forks, no merges — docs/64). */
internal fun portsOf(template: EffectTemplate?): List<PortSpec> = buildList {
    if (template == null) add(PortSpec.output(PORT_OUT, portLabel(PORT_OUT), FLOW, PortCapacity.One))
    else {
        add(PortSpec.input(PORT_IN, "", FLOW))
        outputPorts(template).forEach { add(PortSpec.output(it, portLabel(it), FLOW, PortCapacity.One)) }
    }
}

/** Positions come from [GraphLayout]; node `data` carries the [FxNode] so the renderer needs no side table. */
internal fun EffectGraph.toKompound(saved: Map<String, SavedPos> = emptyMap()): Graph {
    val nodes = nodes.map { n ->
        GraphNode(NodeId(n.id), if (n.isStart) "start" else "effect", Offset.Zero, portsOf(n.template), data = n)
    }
    val edges = edges.map { Edge(EdgeId(it.id), PortRef(NodeId(it.from.node), PortId(it.from.port)), PortRef(NodeId(it.to), PortId(PORT_IN))) }
    val unplaced = Graph.of(nodes, edges)
    // Kompound lays out from sizes; nodes are measured only after layout, so give it an estimate that errs tall
    // (header + three summary lines + one row per output port) — too small overlaps nodes, too big only adds air.
    val sizes = this.nodes.associate { n -> NodeId(n.id) to estimatedSize(n) }
    val layout = GraphLayout.layered(unplaced, sizes, options = LayoutOptions(layerSpacing = 90f, nodeSpacing = 28f))
    fun kindOf(id: String) = (this.nodes.first { it.id == id }.template)?.let { it::class.simpleName.orEmpty() } ?: "start"
    return Graph.of(unplaced.nodes.values.map { n ->
        // A saved position wins, but only for a node that is still the same kind of thing (ids are paths and shift on insert).
        val keep = saved[n.id.value]?.takeIf { it.kind == kindOf(n.id.value) }?.let { Offset(it.x, it.y) }
        n.copy(position = keep ?: layout[n.id] ?: n.position)
    }, edges)
}

/** Nodes are measured only after layout, so layout and the preview's height both use this estimate, which errs tall (header + three summary lines + one row per port). */
internal fun estimatedSize(n: FxNode): Size {
    val rows = if (n.isStart) 1 else outputPorts(n.template!!).size + 1
    return Size(if (n.isStart) 160f else 230f, if (n.isStart) 80f else 84f + 24f * rows)
}

internal fun EffectTemplate.title(): String = this::class.simpleName.orEmpty().replace(Regex("([a-z])([A-Z])"), "$1 $2")

/** Header colour of a [FxGroup], from the ink palette. The legend draws these same swatches. */
internal fun FxGroup.color(): Color = when (this) {
    FxGroup.Damage -> DANGER
    FxGroup.Heal -> OK
    FxGroup.Status -> Color(0xFF6A1B9A)
    FxGroup.Movement -> Color(0xFF1565C0)
    FxGroup.Branch, FxGroup.Start -> INK
    FxGroup.World -> Color(0xFF8D6E63)
    FxGroup.Summon -> ACCENT
    FxGroup.Message -> INK_FAINT
}

internal fun EffectTemplate.accent(): Color = group().color()

/**
 * `describeEffects` throws on a dangling reference (e.g. an `ApplyStatus` whose status was deleted or is
 * mid-edit). A node must show that problem, not take the whole editor down with it.
 */
internal fun describe(template: EffectTemplate, catalog: Catalog): String =
    try {
        describeEffects(listOf(template), catalog).ifBlank { "(no description)" }
    } catch (e: IllegalStateException) {
        "Invalid reference: ${e.message}"
    }

/** A read-only, fixed-size picture of the list (see [StaticGraph]); [onOpen] makes a click on it open the editor. */
@Composable
fun EffectGraphView(effects: List<EffectTemplate>, catalog: Catalog, owner: String, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null) {
    val fx = remember(effects, owner) { EffectGraphCodec.project(owner, effects) }
    val graph = remember(fx) { fx.toKompound() }
    StaticGraph(graph, sizeOf = { estimatedSize(it.data as FxNode) }, modifier = modifier, onOpen = onOpen) { node ->
        EffectGraphNode(node, catalog, owner)
    }
}

/** One node: the start marker or an effect with its header colour, summary and ports. Shared by the read-only view and the editor. */
@Composable
internal fun EffectGraphNode(node: GraphNode, catalog: Catalog, owner: String) {
    val template = (node.data as FxNode).template
    if (template == null) {
        KNode(node, title = owner.substringAfter(':'), width = 160.dp, headerStyle = Style { background(INK); contentColor(PAPER) }) {
            Output(PORT_OUT)
        }
    } else {
        KNode(node, title = template.title(), width = 230.dp, headerStyle = Style { background(template.accent()); contentColor(PAPER) }) {
            Input(PORT_IN)
            Content {
                val summary = describe(template, catalog)
                val strings = LocalHelpStrings.current
                // The tooltip carries what the body clips: the whole summary and what each port means (Kompound's port rows have no tooltip slot).
                InkTooltip(nodeTooltipText(strings, template, summary)) { KText(summary, maxLines = 3) }
            }
            outputPorts(template).forEach { Output(it) }
        }
    }
}

/**
 * The effects editor with a Form/Graph switch: Form is the existing editor, Graph the flow view (editable when [onChange] is given). The choice is remembered per [owner].
 */
@Composable
fun EffectsEditorWithGraph(
    effects: List<EffectTemplate>,
    catalog: Catalog,
    owner: String,
    modifier: Modifier = Modifier,
    /** Writes an edited list back. `null` keeps the graph read-only (the Form stays the only way to edit). */
    onChange: ((List<EffectTemplate>) -> Unit)? = null,
    gateIds: List<de.jackbeback.pocketquest.core.model.GateId> = emptyList(),
    form: @Composable () -> Unit,
) {
    var showGraph by rememberSaveable(owner) { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            InkButton("Form", emphasized = !showGraph, onClick = { showGraph = false })
            InkButton("Graph", emphasized = showGraph, onClick = { showGraph = true })
        }
        if (showGraph) {
            var editing by remember(owner) { mutableStateOf(false) }
            var legend by remember(owner) { mutableStateOf(false) }
            if (onChange != null) {
                EffectGraphView(effects, catalog, owner, Modifier.padding(top = 4.dp), onOpen = { editing = true })
                if (legend) GraphLegend()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    InkButton("Edit graph…", emphasized = true, onClick = { editing = true })
                    GraphLegendButton(legend) { legend = !legend }
                    KText("Opens a full-window editor. Drag the canvas to pan, scroll to zoom.")
                }
                if (editing) {
                    FullscreenEditor(title = "Edit effects — $owner", onClose = { editing = false }) { fill ->
                        EffectGraphEditor(effects, catalog, owner, onChange, fill, gateIds, fillSpace = true)
                    }
                }
            } else {
                EffectGraphView(effects, catalog, owner, Modifier.padding(top = 4.dp))
                if (legend) GraphLegend()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GraphLegendButton(legend) { legend = !legend }
                    KText("Read-only — edit in Form.")
                }
            }
        } else form()
    }
}
