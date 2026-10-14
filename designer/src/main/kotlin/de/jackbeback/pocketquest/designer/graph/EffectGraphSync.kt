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
    private val emit: (List<EffectTemplate>) -> Unit,
) {
    var problems: List<GraphProblem> by mutableStateOf(emptyList())
        private set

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
        if (compiled != lastEmitted) {
            lastEmitted = compiled
            emit(compiled)
        }
    }

    fun externalChange(effects: List<EffectTemplate>) {
        if (effects == lastEmitted) return
        lastEmitted = effects
        state.load(EffectGraphCodec.project(owner, effects).toKompound())
    }
}
