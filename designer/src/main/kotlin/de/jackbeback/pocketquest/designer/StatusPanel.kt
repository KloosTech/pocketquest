package de.jackbeback.pocketquest.designer

import de.jackbeback.pocketquest.designer.graph.EffectListEditor
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.designer.help.HelpTip
import de.jackbeback.pocketquest.ui.ink.InkCheckbox
import de.jackbeback.pocketquest.designer.help.OptionHelp
import de.jackbeback.pocketquest.designer.help.OptionRow
import de.jackbeback.pocketquest.designer.help.RefContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.StackPolicy
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * doc20's Status editor. damageSteps/healSteps deferred, same reasoning as every other editor this
 * pass (doc18's pipeline mechanic is niche/rarely-authored).
 */
@Composable
fun StatusPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updateStatus(id: StatusId, transform: (StatusDef) -> StatusDef) {
        val current = catalog.statuses[id] ?: return
        onCatalogChange(catalog.copy(statuses = catalog.statuses + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.statuses.values.toList(),
        idOf = { it.id },
        labelOf = { it.name },
        title = "STATUSES",
        newButtonLabel = "+ New Status",
        onNew = {
            val id = freshId(catalog.statuses.size, "status", ::StatusId) { it in catalog.statuses }
            onCatalogChange(catalog.copy(statuses = catalog.statuses + (id to StatusDef(id, "New Status", StackPolicy.Refresh))))
            id
        },
        modifier = modifier,
        noSelectionText = "No status selected.",
    ) { status, selectId ->
        StatusEditor(
            status = status,
            catalog = catalog,
            onChange = { updated -> updateStatus(status.id) { updated } },
            onRemove = {
                onCatalogChange(catalog.copy(statuses = catalog.statuses - status.id))
                selectId(catalog.statuses.keys.firstOrNull { it != status.id })
            },
        )
    }
}

@Composable
private fun StatusEditor(status: StatusDef, catalog: Catalog, onChange: (StatusDef) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HelpLabel("NAME", HelpKey.StName)
            InkButton("Remove Status", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(status.name, onValueChange = { onChange(status.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        // docs/21: the AI can only tell a buff from a debuff by this flag; it defaulted to true for every status authored before it had a field here.
        Box(modifier = Modifier.padding(top = 12.dp)) {
            HelpTip(HelpKey.StBeneficial) { InkCheckbox("Beneficial", status.beneficial, { onChange(status.copy(beneficial = it)) }) }
        }

        // docs/40-status-icons.md: drawn in a row above any entity carrying this status.
        Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("ICON", HelpKey.StIcon) }
        StatusIconPicker(status.icon, onSelect = { onChange(status.copy(icon = it)) })

        // docs/58-guide-system.md: hand-authored flavor/lore text, shown on the Guide's status entry.
        Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("DESCRIPTION", HelpKey.StDescription) }
        InkTextField(
            status.description,
            onValueChange = { onChange(status.copy(description = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )

        Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("STACK POLICY", HelpKey.StStackPolicy) }
        InkSelect(status.stackPolicy, StackPolicy.entries, { it.name }, { onChange(status.copy(stackPolicy = it)) }, itemContent = { OptionRow(OptionHelp(it.helpKey())) })

        // docs/42-status-stack-scaling.md: a different axis from STACK POLICY above — this fires
        // every turn regardless of reapplication, not just when the status is applied again.
        Box(modifier = Modifier.padding(top = 12.dp)) { HelpLabel("STACK DECAY", HelpKey.StDecay) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkStepper(status.decayStacksPerTurn, min = 0, onValueChange = { onChange(status.copy(decayStacksPerTurn = it)) })
            InkLabel(" per turn", modifier = Modifier.padding(start = 4.dp))
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("MODIFIERS", HelpKey.StModifiers) }
        ModifierListEditor(status.modifiers, onChange = { onChange(status.copy(modifiers = it)) })

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON TURN START", HelpKey.StOnTurnStart) }
        EffectListEditor(status.onTurnStart, catalog, owner = "status:${status.id.raw}/onTurnStart", onChange = { onChange(status.copy(onTurnStart = it)) }, refContext = RefContext.StatusHook)

        // docs/Knight-rework: fires once per tile the bearer moves — Bleed-style "reopens on movement".
        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON MOVED", HelpKey.StOnMoved) }
        EffectListEditor(status.onMoved, catalog, owner = "status:${status.id.raw}/onMoved", onChange = { onChange(status.copy(onMoved = it)) }, refContext = RefContext.StatusHook)

        // docs/Knight-rework: fires once when the bearer dies — Ref.Caster is the dying entity itself.
        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON DEATH", HelpKey.StOnDeath) }
        EffectListEditor(status.onDeath, catalog, owner = "status:${status.id.raw}/onDeath", onChange = { onChange(status.copy(onDeath = it)) }, refContext = RefContext.StatusHook)

        // docs/Knight-rework: fires once per landed attack roll (a miss/fumble never fires this) —
        // "low-damage multi-hit weapon pops a stacking bleed" content, pairs with a RollAttack
        // effect's own "hits" field on the attacking action.
        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("ON HIT BY ATTACK", HelpKey.StOnHit) }
        EffectListEditor(status.onHitByAttack, catalog, owner = "status:${status.id.raw}/onHitByAttack", onChange = { onChange(status.copy(onHitByAttack = it)) }, refContext = RefContext.StatusHook)
    }
}

private fun StackPolicy.helpKey(): HelpKey = when (this) {
    StackPolicy.Refresh -> HelpKey.StPolicyRefresh
    StackPolicy.AddStacks -> HelpKey.StPolicyAddStacks
    StackPolicy.KeepStrongest -> HelpKey.StPolicyKeepStrongest
    StackPolicy.Independent -> HelpKey.StPolicyIndependent
}

/** docs/40-status-icons.md: same shape as `LootPanel.kt`'s closed/open `SpritePicker`/`ItemPanel.kt`'s `ItemIconPicker`, pointed at `AssetManifest.statusSprites` (`kind = "status"`). */
@Composable
private fun StatusIconPicker(selectedId: String?, onSelect: (String?) -> Unit) {
    val options = listOf<ManifestAsset?>(null) + AssetManifest.statusSprites
    val current = options.find { it?.id == selectedId }
    var justImported by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkSelect(
            selected = current,
            options = options,
            label = { it?.id ?: "(none)" },
            onSelect = { onSelect(it?.id) },
            modifier = Modifier.width(200.dp),
            itemContent = { asset ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val bmp = asset?.let { remember(it.file) { SpriteLoader.load(PROPS_DIR + it.file) } }
                    if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
                    KText(asset?.id ?: "(none)", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                }
            },
        )
        if (current != null) {
            val bmp = remember(current.file) { SpriteLoader.load(PROPS_DIR + current.file) }
            if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(start = 8.dp))
        }
        InkButton(
            "Import…",
            modifier = Modifier.padding(start = 8.dp),
            onClick = {
                val source = chooseImageFile() ?: return@InkButton
                val imported = AssetManifest.importSprite(source, kind = "status") ?: return@InkButton
                onSelect(imported.id)
                justImported = true
            },
        )
    }
    if (justImported) {
        InkLabel("Imported — restart :designer:run to see it in Playtest.", modifier = Modifier.padding(top = 4.dp))
    }
}
