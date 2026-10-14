package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.graph.KNodeGraph
import tech.kloos.kompound.graph.model.Graph
import tech.kloos.kompound.graph.model.GraphNode
import tech.kloos.kompound.graph.rememberKGraphState
import tech.kloos.kompound.text.KText
import kotlin.math.min

/*
 * docs/64: view mode vs edit mode for embedded graphs.
 *
 * A KNodeGraph inside a scrolling panel fights the panel for the mouse wheel and for drags (it pans/zooms the canvas, so
 * the page cannot be scrolled with the pointer over it). So an embedded graph is only ever a PICTURE: fixed size, fitted to
 * the whole graph, and covered by a shield that takes no scroll or drag, so the wheel scrolls the page. Editing happens in a
 * full-window dialog where the canvas owns the pointer (drag to pan, wheel to zoom, click to select).
 */

/** The world-space box the nodes occupy, using [sizeOf] because nodes are only measured after layout. */
internal fun Graph.worldBounds(sizeOf: (GraphNode) -> Size): Rect {
    val nodes = nodes.values
    if (nodes.isEmpty()) return Rect(0f, 0f, 1f, 1f)
    val left = nodes.minOf { it.position.x }
    val top = nodes.minOf { it.position.y }
    val right = nodes.maxOf { it.position.x + sizeOf(it).width }
    val bottom = nodes.maxOf { it.position.y + sizeOf(it).height }
    return Rect(left, top, right, bottom)
}

/**
 * A read-only picture of [graph]: as wide as its parent, as tall as the graph needs (clamped), fitted to fill that box.
 * [onOpen] (a click anywhere on it) typically opens the full editor; without it the picture is inert.
 */
@Composable
internal fun StaticGraph(
    graph: Graph,
    sizeOf: (GraphNode) -> Size,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    nodeContent: @Composable (GraphNode) -> Unit,
) {
    val bounds = remember(graph) { graph.worldBounds(sizeOf) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val pad = 16f
        val scale = min(1f, (maxWidth.value - 2 * pad) / bounds.width.coerceAtLeast(1f))
        val height = (bounds.height * scale + 2 * pad).coerceIn(120f, 460f).dp
        // KGraphState takes its initial graph once, so a new projection needs a new state.
        key(graph) {
            val state = rememberKGraphState(graph)
            FitWhenSettled(state, padding = pad)
            Box(Modifier.fillMaxWidth().height(height)) {
                KNodeGraph(state, modifier = Modifier.matchParentSize(), fitOnFirstLayout = true, readOnly = true, showGrid = false) { nodeContent(it) }
                // The shield: sits above the canvas and is what the pointer hits, so the canvas never sees the wheel or a drag.
                // Unconsumed scroll events pass up to the surrounding page scroll.
                val shield = Modifier.matchParentSize()
                if (onOpen != null) {
                    Box(shield.pointerHoverIcon(PointerIcon.Hand).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onOpen))
                } else {
                    Box(shield.pointerInput(Unit) {})
                }
            }
        }
    }
}

/** Test hook: everything inside the full-window editor is under this tag. */
internal const val FULLSCREEN_EDITOR_TAG = "fullscreen-editor"

/** A window-filling editor surface. Not `KDialog`: that wraps its body in its own vertical scroll, which is the conflict this avoids. */
@Composable
internal fun FullscreenEditor(title: String, onClose: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(Modifier.fillMaxSize().background(PAPER).padding(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                KText(title, Modifier.weight(1f))
                InkButton("Done", emphasized = true, onClick = onClose)
            }
            Box(Modifier.weight(1f).fillMaxWidth().testTag(FULLSCREEN_EDITOR_TAG)) { content(Modifier.fillMaxSize()) }
        }
    }
}

