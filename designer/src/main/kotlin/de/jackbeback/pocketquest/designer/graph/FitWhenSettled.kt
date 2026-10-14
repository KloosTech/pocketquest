package de.jackbeback.pocketquest.designer.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import tech.kloos.kompound.graph.KGraphState

/**
 * `KNodeGraph(fitOnFirstLayout = true)` fits once, at the first layout. The designer opens at one size and maximizes a
 * moment later, so that fit was for a canvas that no longer exists (nodes clipped at the top, graph in a corner). This fits
 * again once the canvas size has been stable for [settleMillis], and only once: it never fights a user who has started
 * panning or zooming.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Composable
internal fun FitWhenSettled(state: KGraphState, settleMillis: Long = 300, padding: Float = 48f) {
    LaunchedEffect(state) {
        snapshotFlow { state.canvasSize }.filter { it.width > 0f && it.height > 0f }.debounce(settleMillis).first()
        state.fitView(padding)
    }
}
