package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.designer.help.HelpTip
import de.jackbeback.pocketquest.ui.ink.InkCheckbox
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import tech.kloos.kompound.text.KText
import androidx.compose.foundation.verticalScroll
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
import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterId
import de.jackbeback.pocketquest.core.model.EncounterTier
import de.jackbeback.pocketquest.core.model.EventCheck
import de.jackbeback.pocketquest.core.model.EventId
import de.jackbeback.pocketquest.core.model.NodeType
import de.jackbeback.pocketquest.core.model.ShopId
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.model.TriggerZoneDef
import de.jackbeback.pocketquest.core.model.TriggerZoneId
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET

/**
 * docs/61-flexible-encounters-and-trigger-zones.md: CRUD for [TriggerZoneDef] — the reusable,
 * centralized content a marker zone references instead of a bare `NodeType` tag. Same list+editor
 * shape every other `XxxPanel.kt` uses (`ActionUpgradePanel.kt`, `GuidePanel.kt`, ...).
 */
@Composable
fun TriggerZonePanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    var selectedId by remember { mutableStateOf<TriggerZoneId?>(catalog.triggerZones.keys.firstOrNull()) }

    fun updateZone(id: TriggerZoneId, transform: (TriggerZoneDef) -> TriggerZoneDef) {
        val current = catalog.triggerZones[id] ?: return
        onCatalogChange(catalog.copy(triggerZones = catalog.triggerZones + (id to transform(current))))
    }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(modifier = Modifier.width(240.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
            InkLabel("TRIGGER ZONES")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(catalog.triggerZones.values.toList()) { def ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = def.id }
                            .background(if (def.id == selectedId) PAPER else PAPER_SHEET)
                            .padding(8.dp),
                    ) {
                        KText("${def.name.ifBlank { def.id.raw }} [${def.content.nodeType.name}]", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                    }
                }
            }
            InkButton(
                "+ New Trigger Zone",
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                onClick = {
                    var n = catalog.triggerZones.size + 1
                    while (TriggerZoneId("zone$n") in catalog.triggerZones) n++
                    val id = TriggerZoneId("zone$n")
                    val fresh = TriggerZoneDef(id, "New Zone $n", TriggerContent.Encounter())
                    onCatalogChange(catalog.copy(triggerZones = catalog.triggerZones + (id to fresh)))
                    selectedId = id
                },
            )
        }

        val zone = selectedId?.let { catalog.triggerZones[it] }
        if (zone == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                KText("No trigger zone selected.", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
            return
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InkLabel("NAME", modifier = Modifier.padding(end = 8.dp))
                InkTextField(zone.name, onValueChange = { newName -> updateZone(zone.id) { it.copy(name = newName) } }, modifier = Modifier.width(220.dp))
                InkButton(
                    "Delete",
                    modifier = Modifier.padding(start = 16.dp),
                    onClick = {
                        onCatalogChange(catalog.copy(triggerZones = catalog.triggerZones - zone.id))
                        selectedId = catalog.triggerZones.keys.firstOrNull { it != zone.id }
                    },
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                InkLabel("KIND", modifier = Modifier.padding(end = 8.dp))
                InkSelect(
                    zone.content.nodeType, NodeType.entries, { it.name },
                    { kind ->
                        val fresh = when (kind) {
                            NodeType.Encounter -> TriggerContent.Encounter()
                            NodeType.Event -> TriggerContent.Event()
                            NodeType.Shop -> TriggerContent.Shop()
                            NodeType.Rest -> TriggerContent.Rest
                            NodeType.Upgrade -> TriggerContent.Upgrade()
                            NodeType.Forge -> TriggerContent.Forge()
                        }
                        updateZone(zone.id) { it.copy(content = fresh) }
                    },
                )
            }

            Box(modifier = Modifier.padding(top = 12.dp)) {
                TriggerContentEditor(catalog, zone) { updated -> updateZone(zone.id) { updated } }
            }
        }
    }
}

@Composable
private fun TriggerContentEditor(catalog: Catalog, zone: TriggerZoneDef, onChange: (TriggerZoneDef) -> Unit) {
    when (val content = zone.content) {
        is TriggerContent.Encounter -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InkLabel("TIER", modifier = Modifier.padding(end = 8.dp))
                InkSelect(content.tier, EncounterTier.entries, { it.name }, { onChange(zone.copy(content = content.copy(tier = it))) })
            }

            val encounters = catalog.encounters.values.toList()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                InkLabel("PINNED (null = roll from this act/tier's EncounterPool)", modifier = Modifier.padding(end = 8.dp))
            }
            InkSelect(
                content.pinned, listOf<EncounterId?>(null) + encounters.map { it.id },
                { id -> id?.let { i -> encounters.find { it.id == i }?.name ?: i.raw } ?: "Roll from pool" },
                { onChange(zone.copy(content = content.copy(pinned = it))) },
                modifier = Modifier.padding(top = 2.dp),
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                KText(if (content.skipCheck != null) "☑" else "☐", textStyle = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.padding(end = 4.dp))
                KText(
                    "Skip check (party can avoid this fight entirely on success — no reward)",
                    textStyle = TextStyle(color = INK, fontSize = 12.sp),
                    modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onChange(zone.copy(content = content.copy(skipCheck = if (content.skipCheck != null) null else EventCheck(Ability.Str, 10))))
                    },
                )
            }
            val check = content.skipCheck
            if (check != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    InkLabel("ABILITY", modifier = Modifier.padding(end = 8.dp))
                    InkSelect(check.ability, Ability.entries, { it.name }, { onChange(zone.copy(content = content.copy(skipCheck = check.copy(ability = it)))) }, modifier = Modifier.padding(end = 16.dp))
                    InkLabel("DC", modifier = Modifier.padding(end = 8.dp))
                    InkStepper(check.dc, min = 0, onValueChange = { onChange(zone.copy(content = content.copy(skipCheck = check.copy(dc = it)))) })
                }
            }

            InkLabel("WIN TEXTURE (this tile's look changes to this once the encounter is won — this run only)", modifier = Modifier.padding(top = 12.dp))
            FloorTexturePicker(
                selected = content.winTexture,
                onSelect = { onChange(zone.copy(content = content.copy(winTexture = it))) },
                modifier = Modifier.padding(top = 4.dp).width(280.dp),
            )
        }
        is TriggerContent.Event -> {
            val events = catalog.events.values.toList()
            InkLabel("PINNED (null = roll from this act's EventPool)")
            InkSelect(
                content.pinned, listOf<EventId?>(null) + events.map { it.id },
                { id -> id?.let { i -> events.find { it.id == i }?.title ?: i.raw } ?: "Roll from pool" },
                { onChange(zone.copy(content = content.copy(pinned = it))) },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        is TriggerContent.Shop -> {
            val shops = catalog.shops.values.toList()
            InkLabel("PINNED (null = roll from this act's ShopPool)")
            InkSelect(
                content.pinned, listOf<ShopId?>(null) + shops.map { it.id },
                { id -> id?.raw ?: "Roll from pool" },
                { onChange(zone.copy(content = content.copy(pinned = it))) },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        TriggerContent.Rest -> InkLabel("Rest needs no content.")
        is TriggerContent.Upgrade -> {
            HelpLabel("TITLE", HelpKey.TcTitle)
            InkTextField(content.title, onValueChange = { onChange(zone.copy(content = content.copy(title = it))) }, modifier = Modifier.fillMaxWidth())
            HelpLabel("FLAVOR", HelpKey.TcFlavor, modifier = Modifier.padding(top = 8.dp))
            InkTextField(content.flavor, onValueChange = { onChange(zone.copy(content = content.copy(flavor = it))) }, modifier = Modifier.fillMaxWidth())
            HelpLabel("SCENE", HelpKey.TcScene, modifier = Modifier.padding(top = 8.dp))
            InkSelect(content.scene, listOf("swordmaster", "library", "smithy"), { it }, { onChange(zone.copy(content = content.copy(scene = it))) }, modifier = Modifier.padding(top = 2.dp))
            TileNumber("OPTIONS OFFERED", HelpKey.TcOptionCount, content.optionCount, 1) { onChange(zone.copy(content = content.copy(optionCount = it))) }
            TileNumber("LESSON COST (GOLD)", HelpKey.TcLessonCost, content.lessonCost, 0) { onChange(zone.copy(content = content.copy(lessonCost = it))) }
            TileNumber("LESSONS PER ACTION", HelpKey.TcMaxLessons, content.maxLessonsPerAction, 1) { onChange(zone.copy(content = content.copy(maxLessonsPerAction = it))) }
            Box(modifier = Modifier.padding(top = 8.dp)) { HelpTip(HelpKey.TcAllowReplace) { InkCheckbox("Allow replacement lessons", content.allowReplace, { onChange(zone.copy(content = content.copy(allowReplace = it))) }) } }
            Box(modifier = Modifier.padding(top = 8.dp)) { HelpTip(HelpKey.TcRepeatable) { InkCheckbox("Repeatable", content.repeatable, { onChange(zone.copy(content = content.copy(repeatable = it))) }) } }
        }
        is TriggerContent.Forge -> {
            HelpLabel("TITLE", HelpKey.TcTitle)
            InkTextField(content.title, onValueChange = { onChange(zone.copy(content = content.copy(title = it))) }, modifier = Modifier.fillMaxWidth())
            HelpLabel("FLAVOR", HelpKey.TcFlavor, modifier = Modifier.padding(top = 8.dp))
            InkTextField(content.flavor, onValueChange = { onChange(zone.copy(content = content.copy(flavor = it))) }, modifier = Modifier.fillMaxWidth())
            HelpLabel("SCENE", HelpKey.TcScene, modifier = Modifier.padding(top = 8.dp))
            InkSelect(content.scene, listOf("swordmaster", "library", "smithy"), { it }, { onChange(zone.copy(content = content.copy(scene = it))) }, modifier = Modifier.padding(top = 2.dp))
            TileNumber("OPTIONS OFFERED", HelpKey.TcOptionCount, content.optionCount, 0) { onChange(zone.copy(content = content.copy(optionCount = it))) }
            TileNumber("MAX ENCHANT LEVEL", HelpKey.FgMaxEnchant, content.maxEnchant, 0) { onChange(zone.copy(content = content.copy(maxEnchant = it))) }
            TileNumber("MAX AFFIXES", HelpKey.FgMaxAffixes, content.maxAffixes, 0) { onChange(zone.copy(content = content.copy(maxAffixes = it))) }
            TileNumber("ENCHANT BASE COST", HelpKey.FgEnchantBaseCost, content.enchantBaseCost, 0) { onChange(zone.copy(content = content.copy(enchantBaseCost = it))) }
            TileNumber("COST PER LEVEL", HelpKey.FgEnchantCostPerLevel, content.enchantCostPerLevel, 0) { onChange(zone.copy(content = content.copy(enchantCostPerLevel = it))) }
            TileNumber("AFFIX COST", HelpKey.FgAffixCost, content.affixCost, 0) { onChange(zone.copy(content = content.copy(affixCost = it))) }
            Box(modifier = Modifier.padding(top = 8.dp)) { HelpTip(HelpKey.TcRepeatable) { InkCheckbox("Repeatable", content.repeatable, { onChange(zone.copy(content = content.copy(repeatable = it))) }) } }
        }
    }
}

/** One labelled stepper row for a Forge/Teacher tile setting. */
@Composable
private fun TileNumber(label: String, key: HelpKey, value: Int, min: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        HelpLabel(label, key, modifier = Modifier.padding(end = 8.dp))
        InkStepper(value, min = min, onValueChange = onChange)
    }
}
