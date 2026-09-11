package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GuidePageId
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.StackPolicy
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.ui.ActionDetailsPanel
import de.jackbeback.pocketquest.ui.ActionIcon
import de.jackbeback.pocketquest.ui.assets.GameAssetManifest
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import de.jackbeback.pocketquest.ui.describeDamageSteps
import de.jackbeback.pocketquest.ui.describeEffects
import de.jackbeback.pocketquest.ui.describeHealSteps
import de.jackbeback.pocketquest.ui.describeModifiers
import de.jackbeback.pocketquest.ui.describeRunEffects
import de.jackbeback.pocketquest.ui.describeStatus
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET

/** docs/58-guide-system.md's Guide screen — always fully available, auto-generated straight from the current Catalog, plus a small hand-authored Rules category (GuidePageDef). */
enum class GuideCategory { Actions, Statuses, Bestiary, Items, Rules }

private data class GuideEntry(val id: String, val label: String)

/**
 * docs/58-guide-system.md: a stateless reference manual — no unlock/discovery gating, nothing
 * persisted, recomputed fresh from [catalog] every time this opens. [initialCategory]/[initialEntryId]
 * (from `Screen.Guide`) support deep-linking straight to one entry (a tapped status badge/action
 * card); both null starts on the plain category list, same as opening from a menu.
 */
@Composable
fun GuideScreen(catalog: Catalog, initialCategory: GuideCategory?, initialEntryId: String?, onBack: () -> Unit) {
    var category by remember { mutableStateOf(initialCategory ?: GuideCategory.Actions) }
    var selectedEntryId by remember { mutableStateOf(initialEntryId) }
    var search by remember(category) { mutableStateOf("") }
    var bestiaryFilter by remember { mutableStateOf<Boolean?>(null) } // null=all, true=Classes, false=Bestiary
    var rulesCategoryFilter by remember { mutableStateOf<String?>(null) }

    val icons = produceState<Map<String, ImageBitmap>>(emptyMap(), catalog) { value = loadGuideIcons(catalog) }.value

    Column(modifier = Modifier.fillMaxSize().background(PAPER).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            BasicText("Guide", style = TextStyle(color = INK, fontSize = 20.sp), modifier = Modifier.weight(1f))
            InkButton("Close", onClick = onBack)
        }
        Spacer(modifier = Modifier.size(12.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            GuideCategory.entries.forEach { c ->
                InkButton(
                    c.name,
                    modifier = Modifier.padding(end = 8.dp),
                    emphasized = c == category,
                    onClick = { category = c; selectedEntryId = null },
                )
            }
        }
        Spacer(modifier = Modifier.size(12.dp))

        val entryId = selectedEntryId
        if (entryId == null) {
            InkTextField(search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.size(8.dp))
            when (category) {
                GuideCategory.Bestiary -> Row(modifier = Modifier.padding(bottom = 8.dp)) {
                    GuideChip("Classes", selected = bestiaryFilter == true) { bestiaryFilter = if (bestiaryFilter == true) null else true }
                    GuideChip("Bestiary", selected = bestiaryFilter == false) { bestiaryFilter = if (bestiaryFilter == false) null else false }
                }
                GuideCategory.Rules -> {
                    val categories = catalog.guidePages.values.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
                    if (categories.isNotEmpty()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                            categories.forEach { cat ->
                                GuideChip(cat, selected = rulesCategoryFilter == cat) { rulesCategoryFilter = if (rulesCategoryFilter == cat) null else cat }
                            }
                        }
                    }
                }
                else -> Unit
            }

            val entries = guideEntries(catalog, category, search, bestiaryFilter, rulesCategoryFilter)
            if (entries.isEmpty()) {
                BasicText("Nothing here yet.", style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(entries) { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedEntryId = entry.id }
                                .background(PAPER_SHEET)
                                .padding(8.dp)
                                .padding(bottom = 4.dp),
                        ) {
                            ActionIcon(icons[entry.id], modifier = Modifier.padding(end = 8.dp))
                            BasicText(entry.label, style = TextStyle(color = INK, fontSize = 14.sp))
                        }
                        Spacer(modifier = Modifier.size(4.dp))
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (category) {
                    GuideCategory.Actions -> ActionDetailsPanel(ActionId(entryId), icons[entryId], catalog, onBack = { selectedEntryId = null })
                    GuideCategory.Statuses -> StatusDetailsPanel(StatusId(entryId), icons[entryId], catalog, onBack = { selectedEntryId = null })
                    GuideCategory.Bestiary -> ArchetypeDetailsPanel(
                        ArchetypeId(entryId), icons[entryId], catalog,
                        onSelectAction = { actionId -> category = GuideCategory.Actions; selectedEntryId = actionId.raw },
                        onBack = { selectedEntryId = null },
                    )
                    GuideCategory.Items -> ItemDetailsPanel(ItemId(entryId), icons[entryId], catalog, onBack = { selectedEntryId = null })
                    GuideCategory.Rules -> GuidePageDetailsPanel(GuidePageId(entryId), catalog, onBack = { selectedEntryId = null })
                }
            }
        }
    }
}

private fun guideEntries(catalog: Catalog, category: GuideCategory, search: String, bestiaryFilter: Boolean?, rulesCategoryFilter: String?): List<GuideEntry> {
    val query = search.trim().lowercase()
    fun matches(name: String) = query.isEmpty() || name.lowercase().contains(query)
    return when (category) {
        GuideCategory.Actions -> catalog.actions.values.filter { matches(it.name) }.sortedBy { it.name }.map { GuideEntry(it.id.raw, it.name) }
        GuideCategory.Statuses -> catalog.statuses.values.filter { matches(it.name) }.sortedBy { it.name }.map { GuideEntry(it.id.raw, it.name) }
        GuideCategory.Bestiary -> catalog.archetypes.values
            .filter { bestiaryFilter == null || it.isPlayerCharacter == bestiaryFilter }
            .filter { matches(it.name) }
            .sortedBy { it.name }
            .map { GuideEntry(it.id.raw, it.name) }
        GuideCategory.Items -> catalog.items.values.filter { matches(it.name) }.sortedBy { it.name }.map { GuideEntry(it.id.raw, it.name) }
        GuideCategory.Rules -> catalog.guidePages.values
            .filter { rulesCategoryFilter == null || it.category == rulesCategoryFilter }
            .filter { matches(it.title) }
            .sortedWith(compareBy({ it.category }, { it.order }, { it.title }))
            .map { GuideEntry(it.id.raw, it.title) }
    }
}

/** Every icon the Guide's list rows/detail panels could need, loaded once per [catalog] — actions/statuses/archetypes/items all resolve through the same `manifest.prop(spriteId)` lookup every other sprite-id field in this codebase already uses, so one flat `id.raw -> bitmap` map covers all four categories (ids across categories don't collide in practice — the same convention `loadStatusIcons`/`loadActionIcons` already rely on implicitly). */
private suspend fun loadGuideIcons(catalog: Catalog): Map<String, ImageBitmap> {
    val manifest = GameAssetManifest.load()
    suspend fun resolve(spriteId: String?): ImageBitmap? {
        val id = spriteId ?: return null
        val meta = manifest.prop(id) ?: return null
        return GameSpriteLoader.load(meta.file)
    }
    val result = mutableMapOf<String, ImageBitmap>()
    catalog.actions.values.forEach { a -> resolve(a.projectileSprite)?.let { result[a.id.raw] = it } }
    catalog.statuses.values.forEach { s -> resolve(s.icon)?.let { result[s.id.raw] = it } }
    catalog.archetypes.values.forEach { a -> resolve(a.spriteId)?.let { result[a.id.raw] = it } }
    catalog.items.values.forEach { i -> resolve(i.icon)?.let { result[i.id.raw] = it } }
    return result
}

@Composable
private fun GuideChip(label: String, selected: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(end = 8.dp)
            .border(1.dp, INK)
            .background(if (selected) PAPER_SHEET else PAPER)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        BasicText((if (selected) "✓ " else "") + label, style = TextStyle(color = INK, fontSize = 12.sp))
    }
}

@Composable
private fun StatusDetailsPanel(statusId: StatusId, icon: ImageBitmap?, catalog: Catalog, onBack: () -> Unit) {
    val def = catalog.statusDef(statusId)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionIcon(icon, modifier = Modifier.padding(end = 8.dp))
            BasicText(def.name, style = TextStyle(color = INK, fontSize = 16.sp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        val mechanics = describeStatus(def, catalog)
        if (mechanics.isNotBlank()) BasicText(mechanics, style = TextStyle(color = INK, fontSize = 13.sp))
        val modifiers = describeModifiers(def.modifiers)
        if (modifiers.isNotBlank()) BasicText(modifiers, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        val damageSteps = describeDamageSteps(def.damageSteps)
        if (damageSteps.isNotBlank()) BasicText(damageSteps, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        val healSteps = describeHealSteps(def.healSteps)
        if (healSteps.isNotBlank()) BasicText(healSteps, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        BasicText(describeStackPolicy(def.stackPolicy), style = TextStyle(color = INK_FAINT, fontSize = 12.sp), modifier = Modifier.padding(top = 8.dp))
        Spacer(modifier = Modifier.size(12.dp))
        InkButton("Back", onClick = onBack)
    }
}

private fun describeStackPolicy(policy: StackPolicy): String = when (policy) {
    StackPolicy.Refresh -> "Reapplying refreshes its duration, doesn't add stacks."
    StackPolicy.AddStacks -> "Reapplying adds another stack."
    StackPolicy.KeepStrongest -> "Reapplying keeps whichever application is stronger."
    StackPolicy.Independent -> "Each application is tracked independently."
}

@Composable
private fun ArchetypeDetailsPanel(archetypeId: ArchetypeId, icon: ImageBitmap?, catalog: Catalog, onSelectAction: (ActionId) -> Unit, onBack: () -> Unit) {
    val def = catalog.archetype(archetypeId)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionIcon(icon, modifier = Modifier.padding(end = 8.dp))
            BasicText(def.name, style = TextStyle(color = INK, fontSize = 16.sp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        if (def.description.isNotBlank()) {
            BasicText(def.description, style = TextStyle(color = INK_FAINT, fontSize = 12.sp))
            Spacer(modifier = Modifier.size(8.dp))
        }
        BasicText(
            "HP ${def.baseMaxHp} · AC ${def.baseAc} · Speed ${def.speedTiles} · AP ${def.baseMaxAp} · Mana ${def.baseMaxMana}",
            style = TextStyle(color = INK, fontSize = 13.sp),
        )
        val a = def.abilities
        BasicText(
            "STR ${a.str} · DEX ${a.dex} · CON ${a.con} · INT ${a.int} · WIS ${a.wis} · CHA ${a.cha}",
            style = TextStyle(color = INK, fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
        val modifiers = describeModifiers(def.innateModifiers)
        if (modifiers.isNotBlank()) BasicText(modifiers, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        val damageSteps = describeDamageSteps(def.innateDamageSteps)
        if (damageSteps.isNotBlank()) BasicText(damageSteps, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        val healSteps = describeHealSteps(def.innateHealSteps)
        if (healSteps.isNotBlank()) BasicText(healSteps, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))

        if (def.actions.isNotEmpty()) {
            Spacer(modifier = Modifier.size(12.dp))
            BasicText("ACTIONS", style = TextStyle(color = INK_FAINT, fontSize = 11.sp))
            def.actions.forEach { actionId ->
                val name = catalog.actions[actionId]?.name ?: actionId.raw
                BasicText(
                    "▸ $name",
                    style = TextStyle(color = INK, fontSize = 13.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelectAction(actionId) }
                        .padding(vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.size(12.dp))
        InkButton("Back", onClick = onBack)
    }
}

@Composable
private fun ItemDetailsPanel(itemId: ItemId, icon: ImageBitmap?, catalog: Catalog, onBack: () -> Unit) {
    val def = catalog.itemDef(itemId)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionIcon(icon, modifier = Modifier.padding(end = 8.dp))
            BasicText(def.name, style = TextStyle(color = INK, fontSize = 16.sp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        if (def.description.isNotBlank()) {
            BasicText(def.description, style = TextStyle(color = INK_FAINT, fontSize = 12.sp))
            Spacer(modifier = Modifier.size(8.dp))
        }
        val modifiers = describeModifiers(def.modifiers)
        if (modifiers.isNotBlank()) BasicText(modifiers, style = TextStyle(color = INK, fontSize = 13.sp))
        val damageSteps = describeDamageSteps(def.damageSteps)
        if (damageSteps.isNotBlank()) BasicText(damageSteps, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        val healSteps = describeHealSteps(def.healSteps)
        if (healSteps.isNotBlank()) BasicText(healSteps, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        BasicText(
            if (def.validSlots.isEmpty()) "Unrestricted." else "Equips to: ${def.validSlots.joinToString(", ") { it.name }}.",
            style = TextStyle(color = INK_FAINT, fontSize = 12.sp),
            modifier = Modifier.padding(top = 8.dp),
        )
        if (def.useEffects.isNotEmpty()) {
            BasicText("Use: ${describeRunEffects(def.useEffects)}", style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
        }
        if (def.basePrice > 0) {
            BasicText("Sells for ~${def.basePrice} gold.", style = TextStyle(color = INK_FAINT, fontSize = 12.sp), modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        InkButton("Back", onClick = onBack)
    }
}

@Composable
private fun GuidePageDetailsPanel(pageId: GuidePageId, catalog: Catalog, onBack: () -> Unit) {
    val def = catalog.guidePageDef(pageId)
    Column {
        BasicText(def.title, style = TextStyle(color = INK, fontSize = 16.sp))
        Spacer(modifier = Modifier.size(12.dp))
        def.body.split("\n\n").forEach { paragraph ->
            if (paragraph.isNotBlank()) {
                BasicText(paragraph.trim(), style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        InkButton("Back", onClick = onBack)
    }
}
