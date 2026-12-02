package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.horizontalScroll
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
import de.jackbeback.pocketquest.core.model.FeatureId
import de.jackbeback.pocketquest.core.model.ItemUpgradeDef
import de.jackbeback.pocketquest.core.model.ItemUpgradeId
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * docs/65-item-and-action-upgrades.md: authoring for the Forge's affix pool ([ItemUpgradeDef]). Same
 * list+editor shape as every other panel; an affix is a bundle of what an item itself can carry.
 */
@Composable
fun ItemUpgradePanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun update(id: ItemUpgradeId, transform: (ItemUpgradeDef) -> ItemUpgradeDef) {
        val current = catalog.itemUpgrades[id] ?: return
        onCatalogChange(catalog.copy(itemUpgrades = catalog.itemUpgrades + (id to transform(current))))
    }
    CatalogListDetailPanel(
        entries = catalog.itemUpgrades.values.toList(),
        idOf = { it.id },
        labelOf = { it.name },
        title = "FORGE AFFIXES",
        newButtonLabel = "+ New Affix",
        onNew = {
            val id = freshId(catalog.itemUpgrades.size, "itemUpgrade", ::ItemUpgradeId) { it in catalog.itemUpgrades }
            onCatalogChange(catalog.copy(itemUpgrades = catalog.itemUpgrades + (id to ItemUpgradeDef(id, "New Affix"))))
            id
        },
        modifier = modifier,
        noSelectionText = "No affix selected.",
    ) { affix, selectId ->
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HelpLabel("NAME", HelpKey.IuName)
                InkButton("Remove Affix", modifier = Modifier.padding(start = 16.dp), onClick = {
                    onCatalogChange(catalog.copy(itemUpgrades = catalog.itemUpgrades - affix.id))
                    selectId(catalog.itemUpgrades.keys.firstOrNull { it != affix.id })
                })
            }
            InkTextField(affix.name, onValueChange = { v -> update(affix.id) { it.copy(name = v) } }, modifier = Modifier.fillMaxWidth())

            Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("DESCRIPTION", HelpKey.IuDescription) }
            InkTextField(affix.description, onValueChange = { v -> update(affix.id) { it.copy(description = v) } }, modifier = Modifier.fillMaxWidth(), singleLine = false)

            Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("VALID SLOTS (none = any)", HelpKey.IuValidSlots) }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                de.jackbeback.pocketquest.core.model.Slot.entries.forEach { slot ->
                    SlotToggle(slot, has = slot in affix.validSlots) {
                        update(affix.id) { it.copy(validSlots = if (slot in it.validSlots) it.validSlots - slot else it.validSlots + slot) }
                    }
                }
            }

            Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("GRANTS FEATURE", HelpKey.IuGrantsFeature) }
            InkSelect(
                selected = affix.grantsFeature,
                options = listOf<FeatureId?>(null) + catalog.features.keys,
                label = { id -> id?.let { catalog.features[it]?.name ?: it.raw } ?: "(none)" },
                onSelect = { v -> update(affix.id) { it.copy(grantsFeature = v) } },
            )

            Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("MODIFIERS", HelpKey.IuModifiers) }
            ModifierListEditor(affix.modifiers, onChange = { v -> update(affix.id) { it.copy(modifiers = v) } })
        }
    }
}
