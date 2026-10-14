package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GuidePageDef
import de.jackbeback.pocketquest.core.model.GuidePageId
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * docs/58-guide-system.md: authoring for [GuidePageDef] — the Guide's hand-written, non-entity-bound
 * "how the game works" pages (Line of Sight, AP vs. movement, damage types, etc). Same list+editor
 * shape every other `XxxPanel.kt` uses (`StatusPanel.kt` is the closest match).
 */
@Composable
fun GuidePanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updatePage(id: GuidePageId, transform: (GuidePageDef) -> GuidePageDef) {
        val current = catalog.guidePages[id] ?: return
        onCatalogChange(catalog.copy(guidePages = catalog.guidePages + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.guidePages.values.toList(),
        idOf = { it.id },
        labelOf = { it.title },
        title = "GUIDE PAGES",
        newButtonLabel = "+ New Page",
        onNew = {
            val id = freshId(catalog.guidePages.size, "guidePage", ::GuidePageId) { it in catalog.guidePages }
            onCatalogChange(catalog.copy(guidePages = catalog.guidePages + (id to GuidePageDef(id, "New Page"))))
            id
        },
        modifier = modifier,
        noSelectionText = "No guide page selected.",
    ) { page, selectId ->
        GuidePageEditor(
            page = page,
            onChange = { updated -> updatePage(page.id) { updated } },
            onRemove = {
                onCatalogChange(catalog.copy(guidePages = catalog.guidePages - page.id))
                selectId(catalog.guidePages.keys.firstOrNull { it != page.id })
            },
        )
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
