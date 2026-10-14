package de.jackbeback.pocketquest.designer

import androidx.compose.runtime.LaunchedEffect
import de.jackbeback.pocketquest.ui.ink.InkKStyles
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import tech.kloos.kompound.list.KListItem
import tech.kloos.kompound.split.KSplitPane
import tech.kloos.kompound.split.rememberKSplitPaneState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET

// docs/CLEANUP.md: three shapes nearly every `XxxPanel.kt` editor repeated verbatim — pulled out
// once every panel's exact shell was re-read and diffed against every other one (TriggerZonePanel's
// inline no-separate-editor-function shape and ShopPanel's no-name-field header are the two real
// deviations found, both left as-is rather than forced through this).

/**
 * The "auto-increment id" pattern every `+ New X` button used: try `"$prefix1"`, `"$prefix2"`, ...
 * until one isn't already a key of the catalog map. [existingCount] only seeds the starting guess
 * (`catalog.xs.size + 1`) — the `while` loop is what actually guarantees freshness after deletions
 * leave gaps a plain size-based guess could collide with.
 */
fun <K> freshId(existingCount: Int, prefix: String, makeId: (String) -> K, exists: (K) -> Boolean): K {
    var n = existingCount + 1
    var id = makeId("$prefix$n")
    while (exists(id)) {
        n++
        id = makeId("$prefix$n")
    }
    return id
}

/**
 * The "list on the left, selected item's editor on the right" shell ~20 `XxxPanel.kt` files each
 * hand-rolled: a [PAPER_SHEET] sidebar of clickable/highlightable rows plus a `+ New X` button, and
 * either [detail] for whatever's selected or [noSelectionText] when nothing is.
 *
 * [onNew] returns null to make the button a no-op (e.g. `ActionUpgradePanel`'s guard against
 * creating an upgrade before any action exists to attach it to) instead of creating and selecting
 * something.
 *
 * Selection lives inside this composable (nothing outside ever needs it) but [detail] gets a
 * [selectId] callback so its own "Remove X" button can hand back a fallback selection the exact way
 * every panel's old `onRemove` did (`catalog.xs.keys.firstOrNull { it != removed.id }`) — falling
 * through to this component's own `entries.firstOrNull()` fallback would have picked the same row in
 * every case that actually mattered, but would NOT special-case "the id that's about to disappear",
 * so it's still wired through explicitly rather than assumed.
 */
@Composable
fun <T, ID> CatalogListDetailPanel(
    entries: List<T>,
    idOf: (T) -> ID,
    labelOf: (T) -> String,
    title: String,
    newButtonLabel: String,
    onNew: () -> ID?,
    modifier: Modifier = Modifier,
    listWidth: Dp = 220.dp,
    noSelectionText: String = "Nothing selected.",
    rowContent: @Composable (T, isSelected: Boolean) -> Unit = { item, _ ->
        KText(labelOf(item), textStyle = TextStyle(color = INK, fontSize = 13.sp))
    },
    detail: @Composable (item: T, selectId: (ID?) -> Unit) -> Unit,
) {
    var selectedId by remember { mutableStateOf(entries.firstOrNull()?.let(idOf)) }

    // docs/64 phase 4: KSplitPane (draggable divider, keyboard-adjustable) + KListItem rows replace the hand-built
    // fixed-width Row and clickable Boxes. The starting width is still [listWidth]; the user can now drag it.
    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val wanted = (listWidth / maxWidth).coerceIn(0.08f, 0.5f)
        val split = rememberKSplitPaneState(wanted)
        // The window opens small and maximizes a moment later, so the width we started from is stale. Keep the divider at
        // [listWidth] as the window settles, until the user drags it (then fraction no longer matches what we last set).
        var auto by remember { mutableStateOf(wanted) }
        LaunchedEffect(wanted) {
            if (split.fraction == auto) { split.fraction = wanted; auto = wanted }
        }
        KSplitPane(
            state = split,
            minFirst = 140.dp,
            minSecond = 320.dp,
            modifier = Modifier.fillMaxSize(),
            first = {
                Column(modifier = Modifier.fillMaxSize().background(PAPER_SHEET).padding(8.dp)) {
                    InkLabel(title)
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(entries) { item ->
                            val id = idOf(item)
                            val isSelected = id == selectedId
                            KListItem(
                                headline = { rowContent(item, isSelected) },
                                modifier = Modifier.fillMaxWidth(),
                                selected = isSelected,
                                onClick = { selectedId = id },
                                style = InkKStyles.listRow,
                            )
                        }
                    }
                    InkButton(
                        newButtonLabel,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        onClick = { onNew()?.let { selectedId = it } },
                    )
                }
            },
            second = {
                val selected = entries.find { idOf(it) == selectedId }
                if (selected != null) {
                    detail(selected) { selectedId = it }
                } else {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        KText(noSelectionText, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                    }
                }
            },
        )
    }
}

/**
 * The floating "Title / Delete / Close" header plus body every canvas-anchored overlay editor
 * used (`TriggerEditorPanel`, `GateEditorPanel`, `PropInstanceEditorPanel`, `DecorationEditorPanel`,
 * `MarkerZoneEditorPanel`) — unlike [CatalogListDetailPanel] these have no list of their own, they're
 * opened by clicking an already-placed thing on a canvas.
 */
@Composable
fun OverlayEditorPanel(
    title: String,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.widthIn(min = 280.dp, max = 340.dp).background(PAPER_SHEET).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel(title, modifier = Modifier.weight(1f))
            InkButton("Delete", onClick = onDelete)
            InkButton("Close", modifier = Modifier.padding(start = 4.dp), onClick = onClose)
        }
        content()
    }
}
