package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.model.EffectTemplate
import tech.kloos.kompound.graph.KGraphState
import tech.kloos.kompound.graph.model.Edge
import tech.kloos.kompound.graph.model.EdgeId
import tech.kloos.kompound.graph.model.Graph
import tech.kloos.kompound.graph.model.GraphCommand
import tech.kloos.kompound.graph.model.NodeId
import tech.kloos.kompound.graph.model.PortId
import tech.kloos.kompound.graph.model.PortRef

/*
 * docs/64 phase 3b: editing operations on the live Kompound graph. Kept free of @Composable so they are
 * unit-testable on a bare KGraphState. Every operation is ONE undo step (a Batch).
 */

/** The pure codec's view of the live graph. Node ids and wires carry over; templates come from each node's data. */
internal fun Graph.toFx(owner: String): EffectGraph {
    val fxNodes = nodes.values.map { n ->
        val d = n.data as? FxNode ?: error("graph node ${n.id} carries no effect data")
        FxNode(n.id.value, d.template)
    }
    val fxEdges = edges.values.map { FxEdge(it.id.value, FxPort(it.from.node.value, it.from.port.value), it.to.node.value) }
    return EffectGraph(owner, fxNodes, fxEdges)
}

/** Every node reachable from [head] along any wire: a nested chain (and what hangs off it) all belongs to the node that owns it. */
private fun Graph.reachableFrom(head: NodeId): Set<NodeId> {
    val seen = LinkedHashSet<NodeId>()
    val todo = ArrayDeque(listOf(head))
    while (todo.isNotEmpty()) {
        val n = todo.removeFirst()
        if (!seen.add(n)) continue
        edges.values.filter { it.from.node == n }.forEach { todo += it.to.node }
    }
    return seen
}

private fun Graph.headOf(node: NodeId, port: String): NodeId? = edgesAt(PortRef(node, PortId(port))).firstOrNull()?.to?.node

/**
 * Deletes an effect like the form editor's Remove does: the effect's nested chains go with it, and the effect
 * before it is wired to the effect after it so the rest of the list is not orphaned. The start node cannot be deleted.
 */
internal fun KGraphState.deleteEffectNode(id: NodeId) {
    val g = graph
    val node = g.node(id) ?: return
    if ((node.data as? FxNode)?.isStart != false) return
    val template = (node.data as FxNode).template!!
    val before = g.edgesAt(PortRef(id, PortId(PORT_IN))).firstOrNull()
    val after = g.headOf(id, PORT_NEXT)
    val doomed = LinkedHashSet<NodeId>().apply {
        add(id)
        outputPorts(template).filter { it != PORT_NEXT }.forEach { port -> g.headOf(id, port)?.let { addAll(g.reachableFrom(it)) } }
    }
    val commands = buildList<GraphCommand> {
        add(GraphCommand.RemoveNodes(doomed))
        if (before != null && after != null) add(GraphCommand.Connect(Edge(EdgeId("${before.from}->${PortRef(after, PortId(PORT_IN))}"), before.from, PortRef(after, PortId(PORT_IN)))))
    }
    execute(GraphCommand.Batch(commands, "Delete effect"))
}

/**
 * Swaps the template of a node (a field edit, or a change of kind). If the new kind has fewer output ports
 * (RollSave -> DealDamage) the chains that hung off the vanished ports are deleted with it, like the form
 * editor dropping a row's nested lists.
 */
internal fun KGraphState.replaceTemplate(id: NodeId, new: EffectTemplate) {
    val g = graph
    val node = g.node(id) ?: return
    val old = (node.data as? FxNode)?.template ?: return
    val gone = outputPorts(old) - outputPorts(new).toSet()
    val doomed = LinkedHashSet<NodeId>().apply { gone.forEach { port -> g.headOf(id, port)?.let { addAll(g.reachableFrom(it)) } } }
    val commands = buildList<GraphCommand> {
        if (doomed.isNotEmpty()) add(GraphCommand.RemoveNodes(doomed))
        add(GraphCommand.UpdateNodeData(id, FxNode(id.value, new)))
        if (gone.isNotEmpty() || outputPorts(old) != outputPorts(new)) add(GraphCommand.UpdateNodePorts(id, portsOf(new)))
    }
    execute(GraphCommand.Batch(commands, "Edit effect"))
}

/** The nodes a problem should be marked on. */
internal fun GraphProblem.nodeIds(): List<String> = when (this) {
    is GraphProblem.MissingStart -> emptyList()
    is GraphProblem.MultipleStarts -> nodes
    is GraphProblem.DuplicateNodeId -> listOf(node)
    is GraphProblem.UnknownNode -> listOf(node)
    is GraphProblem.UnknownPort -> listOf(port.node)
    is GraphProblem.WireIntoStart -> emptyList()
    is GraphProblem.FanOut -> listOf(port.node)
    is GraphProblem.FanIn -> listOf(node)
    is GraphProblem.Cycle -> listOf(node)
    is GraphProblem.Orphan -> listOf(node)
}
