package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GuidePageDef
import de.jackbeback.pocketquest.core.model.GuidePageId
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET

/**
 * docs/58-guide-system.md: authoring for [GuidePageDef] — the Guide's hand-written, non-entity-bound
 * "how the game works" pages (Line of Sight, AP vs. movement, damage types, etc). Same list+editor
 * shape every other `XxxPanel.kt` uses (`StatusPanel.kt` is the closest match).
 */
@Composable
fun GuidePanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    var selectedId by remember { mutableStateOf<GuidePageId?>(catalog.guidePages.keys.firstOrNull()) }

    fun updatePage(id: GuidePageId, transform: (GuidePageDef) -> GuidePageDef) {
        val current = catalog.guidePages[id] ?: return
        onCatalogChange(catalog.copy(guidePages = catalog.guidePages + (id to transform(current))))
    }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(modifier = Modifier.width(220.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
            InkLabel("GUIDE PAGES")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(catalog.guidePages.values.toList()) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = page.id }
                            .background(if (page.id == selectedId) PAPER else PAPER_SHEET)
                            .padding(8.dp),
                    ) {
                        BasicText(page.title, style = TextStyle(color = INK, fontSize = 13.sp))
                    }
                }
            }
            InkButton(
                "+ New Page",
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                onClick = {
                    var n = catalog.guidePages.size + 1
                    while (GuidePageId("guidePage$n") in catalog.guidePages) n++
                    val id = GuidePageId("guidePage$n")
                    onCatalogChange(catalog.copy(guidePages = catalog.guidePages + (id to GuidePageDef(id, "New Page $n"))))
                    selectedId = id
                },
            )
        }

        val page = selectedId?.let { catalog.guidePages[it] }
        if (page != null) {
            GuidePageEditor(
                page = page,
                onChange = { updated -> updatePage(page.id) { updated } },
                onRemove = {
                    onCatalogChange(catalog.copy(guidePages = catalog.guidePages - page.id))
                    selectedId = catalog.guidePages.keys.firstOrNull { it != page.id }
                },
            )
        } else {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                BasicText("No guide page selected.", style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
        }
    }
}

@Composable
private fun GuidePageEditor(page: GuidePageDef, onChange: (GuidePageDef) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("TITLE")
            InkButton("Remove Page", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(page.title, onValueChange = { onChange(page.copy(title = it)) }, modifier = Modifier.fillMaxWidth())

        // docs/58-guide-system.md: free text, not a picker — groups pages in the Guide's Rules tab, a brand-new category needs no engine change.
        Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("CATEGORY") }
        InkTextField(page.category, onValueChange = { onChange(page.copy(category = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("ORDER (within category, ties broken by title)") }
        InkStepper(page.order, min = 0, onValueChange = { onChange(page.copy(order = it)) })

        // docs/58-guide-system.md: plain text, paragraphs separated by blank lines — no markup/rich text.
        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("BODY") }
        InkTextField(
            page.body,
            onValueChange = { onChange(page.copy(body = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )
    }
}
