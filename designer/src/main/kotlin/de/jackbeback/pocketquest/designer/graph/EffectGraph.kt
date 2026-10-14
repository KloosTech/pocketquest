package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.model.EffectTemplate

/*
 * docs/64: the Compose-free codec between an authored `List<EffectTemplate>` and a flow graph. Deliberately
 * no androidx/Kompound imports in this package — it must stay testable without a UI and extractable if a
 * player-facing graph ever happens (docs/64 "Player-facing graphs"). A thin adapter turns [EffectGraph] into
 * Kompound's `Graph` for display (phase 3).
 *
 * Wires mean "then", never data. Ports: every effect node has input `in` and output `next`; branch nodes add
 * `success`/`fail` (RollSave) or `wallHit` (Push). The start node has only `out`.
 */

/** One end of a wire. */
data class FxPort(val node: String, val port: String)

/** [from] is an output port; the wire always ends at the `in` port of node [to]. */
data class FxEdge(val id: String, val from: FxPort, val to: String)

/**
 * [template] is the authored effect with its nested lists emptied (see [shell]) — the nested effects live in
 * their own nodes. `null` only for the [START] node.
 */
data class FxNode(val id: String, val template: EffectTemplate?) {
    val isStart: Boolean get() = template == null
}

/** [owner] is a free label (e.g. "action:fireball", "status:burning/onTurnStart") for UI titles and layout keys. */
data class EffectGraph(val owner: String, val nodes: List<FxNode>, val edges: List<FxEdge>)

const val START = "start"
const val PORT_OUT = "out"
const val PORT_IN = "in"
const val PORT_NEXT = "next"
const val PORT_SUCCESS = "success"
const val PORT_FAIL = "fail"
const val PORT_WALL_HIT = "wallHit"

/** Output ports of a template node, in display order; `next` is always last. */
fun outputPorts(template: EffectTemplate): List<String> = when (template) {
    is EffectTemplate.RollSave -> listOf(PORT_SUCCESS, PORT_FAIL, PORT_NEXT)
    is EffectTemplate.Push -> listOf(PORT_WALL_HIT, PORT_NEXT)
    else -> listOf(PORT_NEXT)
}

/** [template] with its nested effect lists emptied. Everything else (fields edited in the node body) is kept. */
fun shell(template: EffectTemplate): EffectTemplate = when (template) {
    is EffectTemplate.RollSave -> template.copy(onSuccess = emptyList(), onFail = emptyList())
    is EffectTemplate.Push -> template.copy(onWallHit = emptyList())
    else -> template
}

/** The nested list that hangs off [port] of [template], or `null` if that port is not a nested one. */
private fun nestedOf(template: EffectTemplate, port: String): List<EffectTemplate>? = when {
    template is EffectTemplate.RollSave && port == PORT_SUCCESS -> template.onSuccess
    template is EffectTemplate.RollSave && port == PORT_FAIL -> template.onFail
    template is EffectTemplate.Push && port == PORT_WALL_HIT -> template.onWallHit
    else -> null
}

private fun withNested(template: EffectTemplate, nested: Map<String, List<EffectTemplate>>): EffectTemplate = when (template) {
    is EffectTemplate.RollSave -> template.copy(onSuccess = nested[PORT_SUCCESS].orEmpty(), onFail = nested[PORT_FAIL].orEmpty())
    is EffectTemplate.Push -> template.copy(onWallHit = nested[PORT_WALL_HIT].orEmpty())
    else -> template
}

/** Why a graph cannot be compiled. Always names the node: the editor shows it on that node (docs/64: never fail silently). */
sealed interface GraphProblem {
    val message: String

    data class MissingStart(override val message: String = "No start node") : GraphProblem
    data class MultipleStarts(val nodes: List<String>) : GraphProblem { override val message get() = "More than one start node: $nodes" }
    data class DuplicateNodeId(val node: String) : GraphProblem { override val message get() = "Node id used twice: $node" }
    data class UnknownNode(val edge: String, val node: String) : GraphProblem { override val message get() = "Wire $edge refers to missing node $node" }
    data class UnknownPort(val edge: String, val port: FxPort) : GraphProblem { override val message get() = "Wire $edge starts at ${port.node}.${port.port}, which is not an output of that node" }
    data class WireIntoStart(val edge: String) : GraphProblem { override val message get() = "Wire $edge ends at the start node" }
    data class FanOut(val port: FxPort) : GraphProblem { override val message get() = "${port.node}.${port.port} has more than one outgoing wire" }
    data class FanIn(val node: String) : GraphProblem { override val message get() = "$node has more than one incoming wire (merges are not supported)" }
    data class Cycle(val node: String) : GraphProblem { override val message get() = "$node is part of a cycle" }
    data class Orphan(val node: String) : GraphProblem { override val message get() = "$node is not reachable from the start node" }
}

/**
 * [effects] is `null` exactly when [problems] is non-empty. [canonicalIds] maps every node id of the compiled graph to the
 * deterministic path id [EffectGraphCodec.project] would give it (`0`, `1.fail.0`, [START]); a node added in the editor is
 * called `DealDamage_3` live but `2` once projected again, and saved layouts are keyed by the canonical one.
 */
data class CompileResult(val effects: List<EffectTemplate>?, val problems: List<GraphProblem>, val canonicalIds: Map<String, String> = emptyMap())

object EffectGraphCodec {

    /**
     * Deterministic: node ids derive from the template path (`0`, `1`, `1.fail.0`), so saved layouts (keyed by
     * node id) survive unrelated edits, and `project` of equal input is equal.
     */
    fun project(owner: String, effects: List<EffectTemplate>): EffectGraph {
        val nodes = mutableListOf(FxNode(START, null))
        val edges = mutableListOf<FxEdge>()

        /** Adds [list] as a chain; returns the id of its first node (or null if empty). */
        fun chain(prefix: String, list: List<EffectTemplate>): String? {
            var prev: FxPort? = null
            var head: String? = null
            list.forEachIndexed { i, fx ->
                val id = if (prefix.isEmpty()) "$i" else "$prefix.$i"
                nodes += FxNode(id, shell(fx))
                if (prev == null) head = id else edges += FxEdge("${prev!!.node}:${prev!!.port}->$id", prev!!, id)
                for (port in outputPorts(fx)) {
                    val nested = nestedOf(fx, port) ?: continue
                    val first = chain("$id.$port", nested)
                    if (first != null) edges += FxEdge("$id:$port->$first", FxPort(id, port), first)
                }
                prev = FxPort(id, PORT_NEXT)
            }
            return head
        }

        val first = chain("", effects)
        if (first != null) edges += FxEdge("$START:$PORT_OUT->$first", FxPort(START, PORT_OUT), first)
        return EffectGraph(owner, nodes, edges)
    }

    /**
     * Order is wire order, never canvas position. Reports every structural problem it finds rather than the
     * first; only returns effects when there are none. Field-level validity (blank status id, unknown
     * archetype) is `CatalogValidator`'s job — run it on the result.
     */
    fun compile(graph: EffectGraph): CompileResult {
        val problems = mutableListOf<GraphProblem>()
        val byId = LinkedHashMap<String, FxNode>()
        for (n in graph.nodes) if (byId.put(n.id, n) != null) problems += GraphProblem.DuplicateNodeId(n.id)

        val starts = graph.nodes.filter { it.isStart }
        when {
            starts.isEmpty() -> problems += GraphProblem.MissingStart()
            starts.size > 1 -> problems += GraphProblem.MultipleStarts(starts.map { it.id })
        }

        val outgoing = HashMap<FxPort, String>()
        val incomingCount = HashMap<String, Int>()
        for (e in graph.edges) {
            val from = byId[e.from.node]
            val to = byId[e.to]
            if (from == null) { problems += GraphProblem.UnknownNode(e.id, e.from.node); continue }
            if (to == null) { problems += GraphProblem.UnknownNode(e.id, e.to); continue }
            val validPorts = if (from.isStart) listOf(PORT_OUT) else outputPorts(from.template!!)
            if (e.from.port !in validPorts) { problems += GraphProblem.UnknownPort(e.id, e.from); continue }
            if (to.isStart) { problems += GraphProblem.WireIntoStart(e.id); continue }
            if (outgoing.put(e.from, e.to) != null) problems += GraphProblem.FanOut(e.from)
            val n = (incomingCount[e.to] ?: 0) + 1
            incomingCount[e.to] = n
            if (n == 2) problems += GraphProblem.FanIn(e.to)
        }

        val visited = HashSet<String>()
        val canonical = LinkedHashMap<String, String>()
        fun chain(head: String?, prefix: String): List<EffectTemplate> {
            val out = mutableListOf<EffectTemplate>()
            var cur = head
            while (cur != null) {
                if (!visited.add(cur)) { problems += GraphProblem.Cycle(cur); break }
                val template = byId.getValue(cur).template ?: break // a wire into start was already reported
                val id = if (prefix.isEmpty()) "${out.size}" else "$prefix.${out.size}"
                canonical[cur] = id
                val nested = outputPorts(template).filter { it != PORT_NEXT }.associateWith { chain(outgoing[FxPort(cur!!, it)], "$id.$it") }
                out += withNested(template, nested)
                cur = outgoing[FxPort(cur, PORT_NEXT)]
            }
            return out
        }

        val effects = if (starts.size == 1) chain(outgoing[FxPort(starts.single().id, PORT_OUT)], "") else emptyList()
        if (starts.size == 1) {
            visited += starts.single().id
            canonical[starts.single().id] = START
            for (n in graph.nodes) if (n.id !in visited && n.id in byId) problems += GraphProblem.Orphan(n.id)
        }
        return CompileResult(if (problems.isEmpty()) effects else null, problems, if (problems.isEmpty()) canonical else emptyMap())
    }
}
