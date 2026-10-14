package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActionPatch
import de.jackbeback.pocketquest.core.model.ActionUpgradeDef
import de.jackbeback.pocketquest.core.model.ActionUpgradeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.run.UpgradeOption
import de.jackbeback.pocketquest.core.run.candidateUpgrades
import de.jackbeback.pocketquest.core.run.offerUpgradeOptions
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.rules.action.applyTo
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET
import kotlin.random.Random

/**
 * docs/59-action-upgrades.md: authoring for [ActionUpgradeDef] — the hand-authored bonus pool
 * alongside the generic verb pool `core/run/ActionUpgrades.kt` draws from. Same list+editor shape
 * every other `XxxPanel.kt` uses.
 */
@Composable
fun ActionUpgradePanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, onPlaytest: (GameState, Catalog) -> Unit, modifier: Modifier = Modifier) {
    var selectedId by remember { mutableStateOf<ActionUpgradeId?>(catalog.actionUpgrades.keys.firstOrNull()) }

    fun updateUpgrade(id: ActionUpgradeId, transform: (ActionUpgradeDef) -> ActionUpgradeDef) {
        val current = catalog.actionUpgrades[id] ?: return
        onCatalogChange(catalog.copy(actionUpgrades = catalog.actionUpgrades + (id to transform(current))))
    }

    Column(modifier = modifier.fillMaxSize()) {
        UpgradeEventTester(catalog, onPlaytest)
        Row(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.width(220.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
                InkLabel("ACTION UPGRADES")
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(catalog.actionUpgrades.values.toList()) { upgrade ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = upgrade.id }
                                .background(if (upgrade.id == selectedId) PAPER else PAPER_SHEET)
                                .padding(8.dp),
                        ) {
                            BasicText(upgrade.name, style = TextStyle(color = INK, fontSize = 13.sp))
                        }
                    }
                }
                InkButton(
                    "+ New Upgrade",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    onClick = {
                        if (catalog.actions.isEmpty()) return@InkButton
                        var n = catalog.actionUpgrades.size + 1
                        while (ActionUpgradeId("actionUpgrade$n") in catalog.actionUpgrades) n++
                        val id = ActionUpgradeId("actionUpgrade$n")
                        val def = ActionUpgradeDef(id, catalog.actions.keys.first(), "New Upgrade $n", patches = emptyList())
                        onCatalogChange(catalog.copy(actionUpgrades = catalog.actionUpgrades + (id to def)))
                        selectedId = id
                    },
                )
            }

            val upgrade = selectedId?.let { catalog.actionUpgrades[it] }
            if (upgrade != null) {
                ActionUpgradeEditor(
                    upgrade = upgrade,
                    catalog = catalog,
                    onChange = { updated -> updateUpgrade(upgrade.id) { updated } },
                    onRemove = {
                        onCatalogChange(catalog.copy(actionUpgrades = catalog.actionUpgrades - upgrade.id))
                        selectedId = catalog.actionUpgrades.keys.firstOrNull { it != upgrade.id }
                    },
                )
            } else {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    BasicText("No action upgrade selected.", style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                }
            }
        }
    }
}

/**
 * docs/59-action-upgrades.md: the "Test Upgrade Event" tool — picks any action in the catalog
 * (not scoped to one archetype, unlike the real in-run `UpgradeNodeScreen`, since an author wants
 * to test any action regardless of who currently knows it), rolls 3 upgrade options via the exact
 * same [offerUpgradeOptions] the real event uses, and "▶ Try Out"s whichever one is picked — same
 * dummy-fight launcher [ActionPanel]'s own Try Out button already uses, just handed a locally
 * patched [de.jackbeback.pocketquest.core.model.ActionDef] instead of the plain catalog one.
 */
@Composable
private fun UpgradeEventTester(catalog: Catalog, onPlaytest: (GameState, Catalog) -> Unit) {
    val actions = catalog.actions.values.toList()
    val archetypes = catalog.archetypes.values.toList()
    if (actions.isEmpty() || archetypes.isEmpty()) {
        InkLabel("Add an action and an archetype first to test the upgrade event.")
        return
    }
    var casterId by remember(archetypes) { mutableStateOf(archetypes.first().id) }
    var selectedActionId by remember(actions) { mutableStateOf(actions.first().id) }
    var options by remember { mutableStateOf<List<UpgradeOption>>(emptyList()) }

    Column(modifier = Modifier.fillMaxWidth().background(PAPER_SHEET).padding(12.dp)) {
        InkLabel("TEST UPGRADE EVENT")
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            InkLabel("caster", modifier = Modifier.padding(end = 4.dp))
            InkSelect(
                archetypes.find { it.id == casterId } ?: archetypes.first(),
                archetypes, { it.name }, { casterId = it.id },
                modifier = Modifier.padding(end = 12.dp),
            )
            InkLabel("action", modifier = Modifier.padding(end = 4.dp))
            InkSelect(
                actions.find { it.id == selectedActionId } ?: actions.first(),
                actions, { it.name },
                { picked -> selectedActionId = picked.id; options = emptyList() },
                modifier = Modifier.padding(end = 12.dp),
            )
            InkButton(
                "Roll 3 Upgrades",
                onClick = { options = offerUpgradeOptions(selectedActionId, catalog, RngState(seed = Random.nextLong())).second },
            )
        }
        if (options.isEmpty()) {
            if (candidateUpgrades(selectedActionId, catalog).isEmpty()) {
                BasicText(
                    "No upgrades apply to this action right now.",
                    style = TextStyle(color = INK_FAINT, fontSize = 12.sp),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                options.forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            BasicText(option.name, style = TextStyle(color = INK, fontSize = 13.sp))
                            if (option.description.isNotBlank()) {
                                BasicText(option.description, style = TextStyle(color = INK_FAINT, fontSize = 11.sp))
                            }
                        }
                        InkButton(
                            "▶ Try Out",
                            onClick = {
                                val patched = option.patches.fold(catalog.actionDef(selectedActionId)) { def, patch -> patch.applyTo(def) }
                                val (state, cat) = buildTryOutState(catalog, patched, casterId)
                                onPlaytest(state, cat)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionUpgradeEditor(upgrade: ActionUpgradeDef, catalog: Catalog, onChange: (ActionUpgradeDef) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("NAME")
            InkButton("Remove Upgrade", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(upgrade.name, onValueChange = { onChange(upgrade.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("ACTION") }
        val actions = catalog.actions.values.toList()
        if (actions.isEmpty()) {
            BasicText("No actions in this catalog yet.", style = TextStyle(color = DANGER, fontSize = 12.sp))
        } else {
            InkSelect(
                selected = actions.find { it.id == upgrade.actionId } ?: actions.first(),
                options = actions,
                label = { it.name },
                onSelect = { onChange(upgrade.copy(actionId = it.id)) },
            )
        }

        Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("DESCRIPTION") }
        InkTextField(
            upgrade.description,
            onValueChange = { onChange(upgrade.copy(description = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("PATCHES") }
        ActionPatchListEditor(upgrade.patches, catalog, onChange = { onChange(upgrade.copy(patches = it)) })
    }
}

private enum class PatchKind { IncreaseDamage, ReduceCost, IncreaseRange, IncreaseTargets, WidenArea, IncreasePushDistance, AppendStatusOnHit, IncreaseHits }

private fun ActionPatch.kind(): PatchKind = when (this) {
    is ActionPatch.IncreaseDamage -> PatchKind.IncreaseDamage
    is ActionPatch.ReduceCost -> PatchKind.ReduceCost
    is ActionPatch.IncreaseRange -> PatchKind.IncreaseRange
    is ActionPatch.IncreaseTargets -> PatchKind.IncreaseTargets
    is ActionPatch.IncreaseHits -> PatchKind.IncreaseHits
    is ActionPatch.WidenArea -> PatchKind.WidenArea
    is ActionPatch.IncreasePushDistance -> PatchKind.IncreasePushDistance
    is ActionPatch.AppendStatusOnHit -> PatchKind.AppendStatusOnHit
}

private fun defaultPatch(kind: PatchKind, catalog: Catalog): ActionPatch = when (kind) {
    PatchKind.IncreaseDamage -> ActionPatch.IncreaseDamage(2)
    PatchKind.ReduceCost -> ActionPatch.ReduceCost(1)
    PatchKind.IncreaseRange -> ActionPatch.IncreaseRange(1)
    PatchKind.IncreaseTargets -> ActionPatch.IncreaseTargets(1)
    PatchKind.WidenArea -> ActionPatch.WidenArea(1)
    PatchKind.IncreasePushDistance -> ActionPatch.IncreasePushDistance(1)
    PatchKind.AppendStatusOnHit -> ActionPatch.AppendStatusOnHit(catalog.statuses.keys.firstOrNull() ?: StatusId(""), 1, Expiry.Permanent)
    PatchKind.IncreaseHits -> ActionPatch.IncreaseHits(1)
}

@Composable
private fun ActionPatchListEditor(patches: List<ActionPatch>, catalog: Catalog, onChange: (List<ActionPatch>) -> Unit) {
    Column {
        patches.forEachIndexed { index, patch ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                ActionPatchRow(patch, catalog, onChange = { updated -> onChange(patches.toMutableList().also { it[index] = updated }) })
                InkButton("Remove", modifier = Modifier.padding(start = 8.dp), onClick = { onChange(patches.toMutableList().also { it.removeAt(index) }) })
            }
        }
        InkButton(
            "+ Add Patch",
            modifier = Modifier.padding(top = 4.dp),
            onClick = { onChange(patches + defaultPatch(PatchKind.IncreaseDamage, catalog)) },
        )
    }
}

@Composable
private fun ActionPatchRow(patch: ActionPatch, catalog: Catalog, onChange: (ActionPatch) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkSelect(
            selected = patch.kind(),
            options = PatchKind.entries,
            label = { it.name },
            onSelect = { kind -> onChange(defaultPatch(kind, catalog)) },
            modifier = Modifier.padding(end = 8.dp),
        )
        when (patch) {
            is ActionPatch.IncreaseDamage -> IntField(patch.flat, label = "flat") { onChange(patch.copy(flat = it)) }
            is ActionPatch.ReduceCost -> IntField(patch.by, label = "by") { onChange(patch.copy(by = it)) }
            is ActionPatch.IncreaseRange -> IntField(patch.tiles, label = "tiles") { onChange(patch.copy(tiles = it)) }
            is ActionPatch.IncreaseTargets -> IntField(patch.n, label = "n") { onChange(patch.copy(n = it)) }
            is ActionPatch.IncreaseHits -> IntField(patch.n, label = "n") { onChange(patch.copy(n = it)) }
            is ActionPatch.WidenArea -> IntField(patch.n, label = "n") { onChange(patch.copy(n = it)) }
            is ActionPatch.IncreasePushDistance -> IntField(patch.tiles, label = "tiles") { onChange(patch.copy(tiles = it)) }
            is ActionPatch.AppendStatusOnHit -> {
                val statuses = catalog.statuses.values.toList()
                if (statuses.isNotEmpty()) {
                    InkSelect(
                        selected = statuses.find { it.id == patch.status } ?: statuses.first(),
                        options = statuses,
                        label = { it.name },
                        onSelect = { onChange(patch.copy(status = it.id)) },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                IntField(patch.stacks, label = "stacks") { onChange(patch.copy(stacks = it)) }
                PatchExpirySelect(patch.expiry) { onChange(patch.copy(expiry = it)) }
            }
        }
    }
}

private enum class PatchExpiryKind { Permanent, Turns, OnConcentrationLost }

@Composable
private fun PatchExpirySelect(selected: Expiry, onSelect: (Expiry) -> Unit) {
    val kind = when (selected) {
        Expiry.Permanent -> PatchExpiryKind.Permanent
        is Expiry.Turns -> PatchExpiryKind.Turns
        Expiry.OnConcentrationLost -> PatchExpiryKind.OnConcentrationLost
        else -> PatchExpiryKind.Permanent // EndOfTurnOf/StartOfTurnOf/EndOfRound need a live EntityId/round — not authorable here, same restriction ExpirySelect (EffectTemplateEditor.kt) already has.
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
        InkSelect(
            selected = kind,
            options = PatchExpiryKind.entries,
            label = { it.name },
            onSelect = { newKind ->
                onSelect(
                    when (newKind) {
                        PatchExpiryKind.Permanent -> Expiry.Permanent
                        PatchExpiryKind.Turns -> Expiry.Turns((selected as? Expiry.Turns)?.n ?: 1)
                        PatchExpiryKind.OnConcentrationLost -> Expiry.OnConcentrationLost
                    },
                )
            },
        )
        if (selected is Expiry.Turns) {
            IntField(selected.n, label = "turns") { onSelect(Expiry.Turns(it)) }
        }
    }
}

// Same file-local duplicate every other XxxPanel.kt editor already has (EffectTemplateEditor.kt,
// AiProfilePanel.kt, ...) — Kotlin's top-level `private` is file-scoped, not package-scoped.
@Composable
private fun IntField(value: Int, label: String? = null, onChange: (Int) -> Unit) {
    label?.let { InkLabel(it, modifier = Modifier.padding(end = 4.dp)) }
    var text by remember(value) { mutableStateOf(value.toString()) }
    InkTextField(text, onValueChange = { text = it; it.toIntOrNull()?.let(onChange) }, modifier = Modifier.width(50.dp).padding(end = 4.dp))
}
