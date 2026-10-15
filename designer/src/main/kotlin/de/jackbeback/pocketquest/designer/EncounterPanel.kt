package de.jackbeback.pocketquest.designer

import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.designer.help.HelpTip
import de.jackbeback.pocketquest.designer.help.OptionHelp
import de.jackbeback.pocketquest.designer.help.OptionRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterId
import de.jackbeback.pocketquest.core.model.EncounterSpec
import de.jackbeback.pocketquest.core.model.EnemySpawn
import de.jackbeback.pocketquest.core.model.LootDef
import de.jackbeback.pocketquest.core.model.LootSpawn
import de.jackbeback.pocketquest.core.model.MapId
import de.jackbeback.pocketquest.core.model.SpawnRole
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * doc16's Encounter editor: "enemy composition, map reference, scaling." A list on the left,
 * the selected EncounterSpec's fields on the right — every edit replaces the working [catalog]
 * wholesale via [onCatalogChange], matching this project's immutable-state convention throughout
 * (never mutate, always produce a new value).
 */
@Composable
fun EncounterPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updateEncounter(id: EncounterId, transform: (EncounterSpec) -> EncounterSpec) {
        val current = catalog.encounters[id] ?: return
        onCatalogChange(catalog.copy(encounters = catalog.encounters + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.encounters.values.toList(),
        idOf = { it.id },
        labelOf = { it.name },
        title = "ENCOUNTERS",
        newButtonLabel = "+ New Encounter",
        onNew = {
            val id = freshId(catalog.encounters.size, "encounter", ::EncounterId) { it in catalog.encounters }
            val defaultMap = catalog.maps.keys.firstOrNull() ?: MapId("")
            val spec = EncounterSpec(id = id, name = "New Encounter", mapId = defaultMap)
            onCatalogChange(catalog.copy(encounters = catalog.encounters + (id to spec)))
            id
        },
        modifier = modifier,
        noSelectionText = "No encounter selected.",
    ) { encounter, _ ->
        // No onRemove wired here — pre-existing gap, EncounterEditor has never had a delete button.
        EncounterEditor(
            encounter = encounter,
            catalog = catalog,
            onChange = { updated -> updateEncounter(encounter.id) { updated } },
        )
    }
}

@Composable
private fun EncounterEditor(encounter: EncounterSpec, catalog: Catalog, onChange: (EncounterSpec) -> Unit) {
    val maps = catalog.maps.values.toList()
    val archetypes = catalog.archetypes.values.toList()

    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        HelpLabel("NAME", HelpKey.EnName)
        InkTextField(encounter.name, onValueChange = { onChange(encounter.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 12.dp)) {
            HelpLabel("MAP", HelpKey.EnMap)
        }
        if (maps.isEmpty()) {
            KText("No maps in the working catalog.", textStyle = TextStyle(color = DANGER, fontSize = 12.sp))
        } else {
            val selectedMap = maps.find { it.id == encounter.mapId } ?: maps.first()
            InkSelect(
                selected = selectedMap,
                options = maps,
                label = { "${it.name.ifBlank { it.id.raw }} (${it.width}x${it.height})" },
                onSelect = { onChange(encounter.copy(mapId = it.id)) },
            )
        }

        Box(modifier = Modifier.padding(top = 16.dp)) {
            HelpLabel("ENEMIES", HelpKey.EnEnemies)
        }
        encounter.enemies.forEachIndexed { index, spawn ->
            EnemySpawnRow(
                spawn = spawn,
                archetypes = archetypes,
                onChange = { updated -> onChange(encounter.copy(enemies = encounter.enemies.toMutableList().also { it[index] = updated })) },
                onRemove = { onChange(encounter.copy(enemies = encounter.enemies.filterIndexed { i, _ -> i != index })) },
            )
        }
        InkButton(
            "+ Add Enemy",
            modifier = Modifier.padding(top = 4.dp),
            onClick = {
                val defaultArchetype = archetypes.firstOrNull()?.id ?: ArchetypeId("")
                onChange(encounter.copy(enemies = encounter.enemies + EnemySpawn(defaultArchetype)))
            },
        )

        Box(modifier = Modifier.padding(top = 16.dp)) {
            HelpLabel("SCALING", HelpKey.EnScaling)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            HelpTip(HelpKey.EnScalePartySize, Modifier.padding(end = 8.dp)) { KText("Extra enemies per party size:", textStyle = TextStyle(color = INK, fontSize = 12.sp)) }
            InkStepper(encounter.scaling.extraEnemiesPerPartySize, onValueChange = { onChange(encounter.copy(scaling = encounter.scaling.copy(extraEnemiesPerPartySize = it))) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            HelpTip(HelpKey.EnScaleAct, Modifier.padding(end = 8.dp)) { KText("Extra enemies per act:", textStyle = TextStyle(color = INK, fontSize = 12.sp)) }
            InkStepper(encounter.scaling.extraEnemiesPerAct, onValueChange = { onChange(encounter.copy(scaling = encounter.scaling.copy(extraEnemiesPerAct = it))) })
        }

        Box(modifier = Modifier.padding(top = 16.dp)) {
            HelpLabel("GOLD REWARD", HelpKey.EnGold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            KText("Min:", textStyle = TextStyle(color = INK, fontSize = 12.sp), modifier = Modifier.padding(end = 8.dp))
            InkStepper(encounter.goldMin, min = 0, onValueChange = { onChange(encounter.copy(goldMin = it, goldMax = maxOf(it, encounter.goldMax))) })
            KText("Max:", textStyle = TextStyle(color = INK, fontSize = 12.sp), modifier = Modifier.padding(start = 16.dp, end = 8.dp))
            InkStepper(encounter.goldMax, min = encounter.goldMin, onValueChange = { onChange(encounter.copy(goldMax = it)) })
        }

        // docs/37-lootable-containers.md: replaces the old auto-granted item+chance list — which
        // LootDef containers fill which rarity-tier spawn tiles, mirroring ENEMIES above exactly.
        Box(modifier = Modifier.padding(top = 16.dp)) {
            HelpLabel("LOOT SPAWNS", HelpKey.EnLootSpawns)
        }
        val lootDefs = catalog.loot.values.toList()
        encounter.lootSpawns.forEachIndexed { index, spawn ->
            LootSpawnRow(
                spawn = spawn,
                lootDefs = lootDefs,
                onChange = { updated -> onChange(encounter.copy(lootSpawns = encounter.lootSpawns.toMutableList().also { it[index] = updated })) },
                onRemove = { onChange(encounter.copy(lootSpawns = encounter.lootSpawns.filterIndexed { i, _ -> i != index })) },
            )
        }
        if (lootDefs.isEmpty()) {
            KText("No loot containers in the working catalog — add one in the Loot tab.", textStyle = TextStyle(color = DANGER, fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp))
        } else {
            InkButton(
                "+ Add Loot Spawn",
                modifier = Modifier.padding(top = 4.dp),
                onClick = { onChange(encounter.copy(lootSpawns = encounter.lootSpawns + LootSpawn(lootDefs.first().id, SpawnRole.LootCommon))) },
            )
        }
    }
}

private val LOOT_ROLES = listOf(SpawnRole.LootCommon, SpawnRole.LootRare, SpawnRole.LootEpic, SpawnRole.LootLegendary)

@Composable
private fun LootSpawnRow(spawn: LootSpawn, lootDefs: List<LootDef>, onChange: (LootSpawn) -> Unit, onRemove: () -> Unit) {
    Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lootDefs.isEmpty()) {
            KText(spawn.loot.raw, textStyle = TextStyle(color = DANGER, fontSize = 12.sp), modifier = Modifier.padding(end = 8.dp))
        } else {
            InkSelect(
                selected = lootDefs.find { it.id == spawn.loot } ?: lootDefs.first(),
                options = lootDefs,
                label = { it.name.ifBlank { it.id.raw } },
                onSelect = { onChange(spawn.copy(loot = it.id)) },
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        InkSelect(
            selected = spawn.role,
            options = LOOT_ROLES,
            label = { it.name },
            onSelect = { onChange(spawn.copy(role = it)) },
            modifier = Modifier.padding(end = 8.dp),
        )
        InkStepper(spawn.count, min = 1, onValueChange = { onChange(spawn.copy(count = it)) })
        InkButton("Remove", modifier = Modifier.padding(start = 8.dp), onClick = onRemove)
    }
}

@Composable
private fun EnemySpawnRow(spawn: EnemySpawn, archetypes: List<Archetype>, onChange: (EnemySpawn) -> Unit, onRemove: () -> Unit) {
    Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (archetypes.isEmpty()) {
            KText(spawn.archetype.raw.ifEmpty { "(no archetypes loaded)" }, textStyle = TextStyle(color = DANGER, fontSize = 12.sp), modifier = Modifier.padding(end = 8.dp))
        } else {
            InkSelect(
                selected = archetypes.find { it.id == spawn.archetype } ?: archetypes.first(),
                options = archetypes,
                label = { it.name },
                onSelect = { onChange(spawn.copy(archetype = it.id)) },
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        HelpTip(HelpKey.EnRole) {
            InkSelect(
                selected = spawn.role,
                options = SpawnRole.entries,
                label = { it.name },
                onSelect = { onChange(spawn.copy(role = it)) },
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        InkStepper(spawn.count, min = 1, onValueChange = { onChange(spawn.copy(count = it)) })
        InkButton("Remove", modifier = Modifier.padding(start = 8.dp), onClick = onRemove)
    }
}
