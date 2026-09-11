package de.jackbeback.pocketquest.designer.mcp

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.designer.startingCatalog
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * docs/56-mcp-editor-server.md: the single source of truth for the catalog being authored, pulled
 * out of `DesignerApp`'s own `remember { mutableStateOf(...) }` so an MCP tool handler — running on
 * a Ktor/Netty worker thread, with no way to reach into a Compose `remember` from outside
 * composition — can read/write the exact same state the UI shows. `DesignerApp` reads this via
 * `collectAsState()` instead of owning a local `catalog` var; every panel's `onCatalogChange`
 * writes straight into [catalog] instead. `MutableStateFlow.update`/`.value =` is an atomic
 * compare-and-set, so two rapid writers (a tool call landing mid-recomposition) can't lose one
 * write — there is deliberately no merge logic beyond that, see docs/56's "accepted risk" note.
 */
object DesignerState {
    private val initial = startingCatalog()

    val catalog: MutableStateFlow<Catalog> = MutableStateFlow(initial.first)
    val loadedFilePath: MutableStateFlow<String?> = MutableStateFlow(initial.second)
}
