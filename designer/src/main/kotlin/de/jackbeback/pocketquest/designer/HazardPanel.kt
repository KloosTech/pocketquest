package de.jackbeback.pocketquest.designer

import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.designer.graph.EffectListEditor
import de.jackbeback.pocketquest.designer.help.RefContext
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
import de.jackbeback.pocketquest.core.model.HazardDef
import de.jackbeback.pocketquest.core.model.HazardId
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * docs/63-hazard-tiles.md: authoring for [HazardDef] — the reusable, tile-scoped counterpart to
 * `StatusPanel.kt`'s status editor. "Lava" authored once here, placed on any number of tiles across
 * any number of maps (`designer.MapEditorPanel`'s Hazard paint tool) or applied dynamically at
 * runtime (`EffectTemplate.SetHazard`, authored on any action). Same list+detail-editor shell every
 * other `XxxPanel.kt` uses.
 */
@Composable
fun HazardPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updateHazard(id: HazardId, transform: (HazardDef) -> HazardDef) {
        val current = catalog.hazards[id] ?: return
        onCatalogChange(catalog.copy(hazards = catalog.hazards + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.hazards.values.toList(),
        idOf = { it.id },
        labelOf = { it.name },
        title = "HAZARDS",
        newButtonLabel = "+ New Hazard",
        onNew = {
            val id = freshId(catalog.hazards.size, "hazard", ::HazardId) { it in catalog.hazards }
            onCatalogChange(catalog.copy(hazards = catalog.hazards + (id to HazardDef(id, "New Hazard"))))
            id
        },
        modifier = modifier,
        noSelectionText = "No hazard selected.",
    ) { hazard, selectId ->
        HazardEditor(
            hazard = hazard,
            catalog = catalog,
            onChange = { updated -> updateHazard(hazard.id) { updated } },
            onRemove = {
                onCatalogChange(catalog.copy(hazards = catalog.hazards - hazard.id))
                selectId(catalog.hazards.keys.firstOrNull { it != hazard.id })
            },
        )
    }
}

private val HAZARD_TINT_SWATCHES: List<Pair<String, Int?>> = listOf(
    "Default (fire)" to null,
    "Fire" to 0xFFFF6F3C.toInt(),
    "Poison" to 0xFF8BC34A.toInt(),
    "Ice" to 0xFF4FC3F7.toInt(),
    "Electric" to 0xFFFFEB3B.toInt(),
    "Void" to 0xFF9C27B0.toInt(),
)

@Composable
private fun HazardEditor(hazard: HazardDef, catalog: Catalog, onChange: (HazardDef) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HelpLabel("NAME", HelpKey.HzName)
            InkButton("Remove Hazard", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(hazard.name, onValueChange = { onChange(hazard.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("DESCRIPTION", HelpKey.HzDescription) }
        InkTextField(
            hazard.description,
            onValueChange = { onChange(hazard.copy(description = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )

        Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("TINT", HelpKey.HzTint) }
        Row {
            HAZARD_TINT_SWATCHES.forEach { (label, value) ->
                InkButton(label, modifier = Modifier.padding(end = 4.dp), emphasized = hazard.tintColor == value, onClick = { onChange(hazard.copy(tintColor = value)) })
            }
        }

        // docs/63-hazard-tiles.md: once per move-step that lands on/off this tile — see
        // HazardDef's own doc comment for the exact "everyone, no Controller.Human gate" scope.
        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON ENTER", HelpKey.HzOnEnter) }
        EffectListEditor(hazard.onEnter, catalog, owner = "hazard:${hazard.id.raw}/onEnter", onChange = { onChange(hazard.copy(onEnter = it)) }, refContext = RefContext.Hazard)

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON LEAVE", HelpKey.HzOnLeave) }
        EffectListEditor(hazard.onLeave, catalog, owner = "hazard:${hazard.id.raw}/onLeave", onChange = { onChange(hazard.copy(onLeave = it)) }, refContext = RefContext.Hazard)

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON TURN START", HelpKey.HzOnTurnStart) }
        EffectListEditor(hazard.onTurnStart, catalog, owner = "hazard:${hazard.id.raw}/onTurnStart", onChange = { onChange(hazard.copy(onTurnStart = it)) }, refContext = RefContext.Hazard)

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON TURN END", HelpKey.HzOnTurnEnd) }
        EffectListEditor(hazard.onTurnEnd, catalog, owner = "hazard:${hazard.id.raw}/onTurnEnd", onChange = { onChange(hazard.copy(onTurnEnd = it)) }, refContext = RefContext.Hazard)
    }
}
