package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.GateId
import de.jackbeback.pocketquest.designer.EffectTemplateRowEditor
import de.jackbeback.pocketquest.designer.defaultEffectTemplates
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import tech.kloos.kompound.graph.KGraphState
import tech.kloos.kompound.graph.KNodeGraph
import tech.kloos.kompound.graph.KNodeStatus
import tech.kloos.kompound.graph.KNodeType
import tech.kloos.kompound.graph.model.ConnectionPolicy
import tech.kloos.kompound.graph.model.NodeId
import tech.kloos.kompound.graph.rememberKGraphState
import tech.kloos.kompound.text.KText

/**
 * docs/64 phase 3b: the editable graph. The authored `List<EffectTemplate>` stays the source of truth:
 * every graph change is compiled, and only a structurally valid graph is written back through [onChange]
 * (an invalid one — an unconnected node, say — is shown, never written, never silently "fixed").
 * Changes from outside (the Form tab, another action selected) reload the graph.
 *
 * Fields are edited in the inspector under the canvas with the same row the form editor uses, because
 * the rows are wide (a RollAttack has eight fields) and would not fit inside a node.
 */
@Composable
fun EffectGraphEditor(
    effects: List<EffectTemplate>,
    catalog: Catalog,
    owner: String,
    onChange: (List<EffectTemplate>) -> Unit,
    modifier: Modifier = Modifier,
    gateIds: List<GateId> = emptyList(),
    /** True in the full-window editor: the canvas takes all the room the surface gives it instead of a fixed 420 dp. */
    fillSpace: Boolean = false,
) {
    key(owner) {
        val layouts = LocalGraphLayoutStore.current
        val state = rememberKGraphState(EffectGraphCodec.project(owner, effects).toKompound(layouts?.positions(owner).orEmpty()), ConnectionPolicy(allowCycles = false, replaceExisting = true))
        val emit by rememberUpdatedState(onChange)
        val sync = remember(state) { EffectGraphSync(owner, state, effects, layouts) { emit(it) } }
        DisposableEffect(sync) {
            sync.install()
            onDispose { sync.uninstall() }
        }
        // Not our own write-back: the Form tab (or a different action) changed the list, so show that.
        LaunchedEffect(effects) { sync.externalChange(effects) }
        val problems = sync.problems

        val nodeTypes = remember(catalog, gateIds) {
            defaultEffectTemplates(catalog, gateIds).map { t ->
                KNodeType(kind = t::class.simpleName.orEmpty(), title = t.title(), ports = portsOf(t), category = t.category(), data = { FxNode("", t) })
            }
        }
        var legend by remember(owner) { mutableStateOf(false) }
        val flagged = problems.flatMap { it.nodeIds() }.toSet()

        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FitWhenSettled(state)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                InkButton("Undo", onClick = { state.undo() })
                InkButton("Redo", onClick = { state.redo() })
                InkButton("Auto layout", onClick = { state.autoLayout(fit = true) })
                InkButton("Fit", onClick = { state.fitView() })
                GraphLegendButton(legend) { legend = !legend }
            }
            if (legend) GraphLegend()
            KNodeGraph(
                state,
                modifier = if (fillSpace) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(420.dp),
                fitOnFirstLayout = true,
                nodeTypes = nodeTypes,
                nodeStatus = { n -> if (n.id.value in flagged) KNodeStatus.Failed else null },
            ) { node -> EffectGraphNode(node, catalog, owner) }
            InkLabel("Double-click the canvas to add an effect. Drag from a port to connect. Select a node to edit its fields.")
            StatusLine(state, problems)
            sync.layoutError?.let { KText(it) }
            Inspector(state, catalog, gateIds, scrollable = fillSpace)
        }
    }
}

@Composable
private fun StatusLine(state: KGraphState, problems: List<GraphProblem>) {
    if (problems.isEmpty()) {
        KText("In sync — every change is saved to the action.")
    } else {
        Column {
            KText("Not saved yet — fix to save:")
            problems.forEach { KText("• ${describeProblem(it, state)}", Modifier.padding(start = 8.dp)) }
        }
    }
}

private fun label(state: KGraphState, id: String): String =
    (state.graph.node(NodeId(id))?.data as? FxNode)?.template?.title() ?: id

private fun describeProblem(p: GraphProblem, state: KGraphState): String = when (p) {
    is GraphProblem.Orphan -> "“${label(state, p.node)}” is not connected to the start"
    is GraphProblem.Cycle -> "“${label(state, p.node)}” loops back"
    is GraphProblem.FanIn -> "“${label(state, p.node)}” has more than one incoming wire"
    is GraphProblem.FanOut -> "“${label(state, p.port.node)}” has more than one wire out of ${p.port.port}"
    else -> p.message
}

@Composable
private fun Inspector(state: KGraphState, catalog: Catalog, gateIds: List<GateId>, scrollable: Boolean) {
    val id = state.selection.singleOrNull() ?: return
    val template = (state.graph.node(id)?.data as? FxNode)?.template ?: return
    // In the full-window editor the canvas takes the space, so a tall field row scrolls inside a bounded strip.
    Column(modifier = Modifier.padding(top = 4.dp).then(if (scrollable) Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()) else Modifier)) {
        InkLabel("SELECTED EFFECT")
        EffectTemplateRowEditor(
            value = template,
            catalog = catalog,
            onChange = { state.replaceTemplate(id, it) },
            onRemove = { state.deleteEffectNode(id) },
            gateIds = gateIds,
        )
    }
}

/** Menu grouping for the add-node menu. */
private fun EffectTemplate.category(): String = when (this) {
    is EffectTemplate.DealDamage, is EffectTemplate.RollAttack, is EffectTemplate.Heal -> "Damage & healing"
    is EffectTemplate.ApplyStatus, is EffectTemplate.RemoveStatus -> "Status"
    is EffectTemplate.RollSave -> "Flow"
    is EffectTemplate.Push, is EffectTemplate.Teleport -> "Movement"
    is EffectTemplate.SpawnEntity, is EffectTemplate.DestroyEntity -> "Entities"
    is EffectTemplate.ShowMessage, is EffectTemplate.OpenGate, is EffectTemplate.SetTerrain, is EffectTemplate.SetHazard -> "World"
}
