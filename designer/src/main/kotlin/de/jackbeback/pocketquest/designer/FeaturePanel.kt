package de.jackbeback.pocketquest.designer

import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.designer.help.HelpTip
import de.jackbeback.pocketquest.designer.help.OptionHelp
import de.jackbeback.pocketquest.designer.help.OptionRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.FeatureDef
import de.jackbeback.pocketquest.core.model.FeatureId
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * doc20's Feature editor — simplest of the four, mostly reuses [ModifierListEditor] and the
 * action-multi-select pattern [ArchetypePanel.kt]'s `ActionToggle` proved first. damageSteps/
 * healSteps deferred, same reasoning as every other editor this pass.
 */
@Composable
fun FeaturePanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updateFeature(id: FeatureId, transform: (FeatureDef) -> FeatureDef) {
        val current = catalog.features[id] ?: return
        onCatalogChange(catalog.copy(features = catalog.features + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.features.values.toList(),
        idOf = { it.id },
        labelOf = { it.name },
        title = "FEATURES",
        newButtonLabel = "+ New Feature",
        onNew = {
            val id = freshId(catalog.features.size, "feature", ::FeatureId) { it in catalog.features }
            onCatalogChange(catalog.copy(features = catalog.features + (id to FeatureDef(id, "New Feature"))))
            id
        },
        modifier = modifier,
        noSelectionText = "No feature selected.",
    ) { feature, selectId ->
        FeatureEditor(
            feature = feature,
            catalog = catalog,
            onChange = { updated -> updateFeature(feature.id) { updated } },
            onRemove = {
                onCatalogChange(catalog.copy(features = catalog.features - feature.id))
                selectId(catalog.features.keys.firstOrNull { it != feature.id })
            },
        )
    }
}

@Composable
private fun FeatureEditor(feature: FeatureDef, catalog: Catalog, onChange: (FeatureDef) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HelpLabel("NAME", HelpKey.FtName)
            InkButton("Remove Feature", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(feature.name, onValueChange = { onChange(feature.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("GRANTS ACTIONS", HelpKey.FtGrantsActions) }
        if (catalog.actions.isEmpty()) {
            KText("No actions defined in this catalog.", textStyle = TextStyle(color = INK_FAINT, fontSize = 12.sp))
        } else {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                catalog.actions.values.forEach { action ->
                    ActionToggle(
                        label = action.name,
                        has = action.id in feature.grantsActions,
                        onToggle = {
                            val updated = if (action.id in feature.grantsActions) feature.grantsActions - action.id else feature.grantsActions + action.id
                            onChange(feature.copy(grantsActions = updated))
                        },
                    )
                }
            }
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("MODIFIERS", HelpKey.FtModifiers) }
        ModifierListEditor(feature.modifiers, onChange = { onChange(feature.copy(modifiers = it)) })
    }
}
