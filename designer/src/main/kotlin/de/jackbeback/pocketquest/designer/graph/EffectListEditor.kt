package de.jackbeback.pocketquest.designer.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.GateId
import de.jackbeback.pocketquest.designer.EffectTemplateListEditor
import de.jackbeback.pocketquest.designer.help.LocalRefContext
import de.jackbeback.pocketquest.designer.help.RefContext

/**
 * Drop-in replacement for [EffectTemplateListEditor] at every authoring surface that owns a
 * `List<EffectTemplate>` (action effects, status hooks, hazard hooks, map triggers): the same form, plus a
 * Form/Graph switch (docs/64). [owner] must be stable and unique per list (`"status:burning/onMoved"`) —
 * it keys the remembered Form/Graph choice and the graph's state.
 */
@Composable
fun EffectListEditor(
    effects: List<EffectTemplate>,
    catalog: Catalog,
    owner: String,
    onChange: (List<EffectTemplate>) -> Unit,
    modifier: Modifier = Modifier,
    gateIds: List<GateId> = emptyList(),
    refContext: RefContext = RefContext.Action,
) {
    // [refContext] says where this list runs, so the Caster/Each target/stack pickers can explain themselves for it (E-03).
    CompositionLocalProvider(LocalRefContext provides refContext) {
        EffectsEditorWithGraph(effects, catalog, owner, modifier, onChange = onChange, gateIds = gateIds) {
            EffectTemplateListEditor(effects, catalog, onChange = onChange, gateIds = gateIds)
        }
    }
}
