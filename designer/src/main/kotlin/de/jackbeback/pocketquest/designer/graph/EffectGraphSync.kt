package de.jackbeback.pocketquest.designer.graph

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.jackbeback.pocketquest.core.model.EffectTemplate
import tech.kloos.kompound.graph.KGraphState
import tech.kloos.kompound.graph.model.Graph

/**
 * docs/64 phase 3b: keeps the live graph and the authored list in step, without any UI so it is unit-testable.
 *
 * Graph -> list: every graph change is compiled; a valid result that differs from what we last wrote is
 * emitted, an invalid one is only reported in [problems] (never written, never "repaired").
 * List -> graph: [externalChange] reloads the graph, but not for an echo of our own write-back, which would
 * throw away the user's layout, selection and undo history on every keystroke.
 */
internal class EffectGraphSync(
    private val owner: String,
    private val state: KGraphState,
    initial: List<EffectTemplate>,
    private val layouts: GraphLayoutStore? = null,
    private val emit: (List<EffectTemplate>) -> Unit,
) {
    var problems: List<GraphProblem> by mutableStateOf(emptyList())
        private set

    /** Why the last layout write failed, shown by the editor; `null` when fine. */
    var layoutError: String? by mutableStateOf(null)
        private set

    private var loading = false

    private var lastEmitted: List<EffectTemplate> = initial

    fun install() {
        state.onGraphChange = { _, new -> graphChanged(new) }
    }

    fun uninstall() {
        state.onGraphChange = null
    }

    fun graphChanged(graph: Graph) {
        val result = EffectGraphCodec.compile(graph.toFx(owner))
        problems = result.problems
        val compiled = result.effects ?: return
        if (!loading) saveLayout(graph, result.canonicalIds)
        if (compiled != lastEmitted) {
            lastEmitted = compiled
            emit(compiled)
        }
    }

    fun externalChange(effects: List<EffectTemplate>) {
        if (effects == lastEmitted) return
        lastEmitted = effects
        loading = true // reloading is not the user moving anything: do not write the auto layout out as if they had
        try {
            state.load(EffectGraphCodec.project(owner, effects).toKompound(layouts?.positions(owner).orEmpty()))
        } finally {
            loading = false
        }
    }

    /** Every valid change records where all nodes are, under their canonical ids; an invalid graph records nothing. */
    private fun saveLayout(graph: Graph, canonical: Map<String, String>) {
        val store = layouts ?: return
        val positions = graph.nodes.values.mapNotNull { n ->
            val id = canonical[n.id.value] ?: return@mapNotNull null
            val kind = (n.data as FxNode).template?.let { it::class.simpleName.orEmpty() } ?: "start"
            id to SavedPos(n.position.x, n.position.y, kind)
        }.toMap()
        layoutError = store.save(owner, positions)?.let { "Layout not saved: ${it.message}" }
    }
}
