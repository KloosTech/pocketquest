package de.jackbeback.pocketquest.designer

import tech.kloos.kompound.tab.KTab
import tech.kloos.kompound.tab.KTabRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import de.jackbeback.pocketquest.designer.graph.DamagePipelineView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.content.CatalogValidationException
import de.jackbeback.pocketquest.core.content.CatalogValidator
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.TileType
import de.jackbeback.pocketquest.core.model.WallStyle
import de.jackbeback.pocketquest.core.rules.content.expandTerrainRuns
import de.jackbeback.pocketquest.designer.mcp.DesignerState
import de.jackbeback.pocketquest.ui.generateWallHatchOsr
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.OK
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET
import kotlinx.coroutines.delay

/**
 * doc16: "live validation against CatalogValidator, showing referential errors as you type" —
 * this is that. Recomputed on every catalog edit (cheap: the catalog stays small for a single
 * encounter-authoring session), never blocks editing — a dangling reference is visible, not fatal.
 */
private fun validate(catalog: Catalog): List<String> =
    try {
        CatalogValidator.validate(catalog)
        emptyList()
    } catch (e: CatalogValidationException) {
        e.problems
    }

private enum class DesignerTab { Archetypes, Actions, Items, Statuses, Features, AiProfiles, Encounters, Loot, Props, Sprites, Hazards, Pipeline, Events, Shops, Pools, Maps, OverworldMaps, TriggerZones, Campaigns, Guide, ActionUpgrades, ItemUpgrades, Dice, Playtest }

/**
 * docs/33-wall-hatch-osr-packing.md: ensures Save never ships a map switched to [WallStyle.Osr]
 * with no baked geometry at all — but does NOT reroll a map that already has some (that would
 * make every unrelated Save silently reshuffle every Osr map's look). Deterministic: uses each
 * map's own stored `wallHatchOsrSeed` (0 by default), not a fresh random one, so re-running this
 * on an already-baked-by-this-exact-call map is a no-op — safe to call on every Save unconditionally.
 */
internal fun bakeMissingOsrHatch(catalog: Catalog): Catalog {
    val bakedMaps = catalog.maps.mapValues { (_, map) ->
        if (map.wallStyle != WallStyle.Osr || map.wallHatchOsr.isNotEmpty()) return@mapValues map
        val tiles = expandTerrainRuns(map.terrain)
        val lines = generateWallHatchOsr(
            isWall = { (tiles[it] ?: TileType.Floor) == TileType.Wall },
            cols = 0 until map.width,
            rows = 0 until map.height,
            seed = map.wallHatchOsrSeed,
            params = map.wallHatchOsrParams,
        )
        map.copy(wallHatchOsr = lines)
    }
    return catalog.copy(maps = bakedMaps)
}

/**
 * Auto-loads `content/catalog.json` on startup if it exists — same canonical file
 * [DesignerFileIo]'s "Save" writes to, so a plain restart round-trips without the user ever
 * touching a file picker. [Catalog.ensureMoveAction] runs here too, not just in [freshCatalog] —
 * an existing saved catalog authored before "move" was guaranteed to exist needs the same healing,
 * not just brand-new ones.
 */
internal fun startingCatalog(): Pair<Catalog, String?> {
    val file = DesignerFileIo.defaultCatalogFile()
    val (catalog, path) = if (file.exists()) DesignerFileIo.load(file).ensureMoveAction() to file.absolutePath else freshCatalog() to null
    return catalog.ensurePropDefs() to path
}

@Composable
fun DesignerApp(onPlaytest: (GameState, Catalog) -> Unit) {
    // docs/56-mcp-editor-server.md: the catalog lives in DesignerState (a plain MutableStateFlow),
    // not a local `remember { mutableStateOf(...) }` — an MCP tool handler running on a Ktor worker
    // thread needs to read/write the exact same state this UI shows, which it can't do by reaching
    // into a composition-local `remember`. `catalog` here is a read-only snapshot of that flow;
    // every mutation below writes through `DesignerState.catalog.value =`, never a plain `catalog =`.
    val catalog by DesignerState.catalog.collectAsState()
    val loadedFilePath by DesignerState.loadedFilePath.collectAsState()
    var tab by remember { mutableStateOf(DesignerTab.Encounters) }
    val problems = validate(catalog)
    var justSaved by remember { mutableStateOf(false) }
    LaunchedEffect(justSaved) {
        if (justSaved) {
            delay(500)
            justSaved = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(PAPER)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(PAPER_SHEET).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KText("PocketQuest Designer", textStyle = TextStyle(color = INK, fontSize = 16.sp), modifier = Modifier.padding(end = 16.dp))
            // Many tabs no longer fit a fixed-width window next to the title and Save/Load: a plain Row let later
            // buttons draw past the window edge. KTabRow(scrollable) scrolls just this cluster and keeps the
            // selected tab in view (arrow keys, Home and End move), so Save/Save As/Load stay visible (docs/64 phase 4).
            KTabRow(
                tabs = DesignerTab.entries.map { KTab(it.name) },
                selectedIndex = tab.ordinal,
                onSelectedIndexChange = { tab = DesignerTab.entries[it] },
                modifier = Modifier.weight(1f, fill = false),
                scrollable = true,
            )
            Spacer(Modifier.width(8.dp))
            InkButton(
                "Save",
                modifier = Modifier.padding(end = 8.dp),
                flashColor = if (justSaved) OK else null,
                onClick = {
                    val baked = bakeMissingOsrHatch(catalog)
                    DesignerState.catalog.value = baked
                    val file = DesignerFileIo.defaultCatalogFile()
                    DesignerFileIo.save(file, baked)
                    DesignerState.loadedFilePath.value = file.absolutePath
                    justSaved = true
                },
            )
            InkButton("Save As…", modifier = Modifier.padding(end = 8.dp), onClick = {
                val baked = bakeMissingOsrHatch(catalog)
                DesignerState.catalog.value = baked
                val file = DesignerFileIo.chooseSaveFile() ?: return@InkButton
                DesignerFileIo.save(file, baked)
                DesignerState.loadedFilePath.value = file.absolutePath
            })
            InkButton("Load…", modifier = Modifier.padding(end = 8.dp), onClick = {
                val file = DesignerFileIo.chooseLoadFile() ?: return@InkButton
                DesignerState.catalog.value = DesignerFileIo.load(file).ensureMoveAction()
                DesignerState.loadedFilePath.value = file.absolutePath
            })
        }
        loadedFilePath?.let {
            KText(it, textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
        }

        Box(
            modifier = Modifier.fillMaxWidth().background(if (problems.isEmpty()) OK.copy(alpha = 0.15f) else DANGER.copy(alpha = 0.15f)).padding(8.dp),
        ) {
            if (problems.isEmpty()) {
                KText("Valid — no referential problems.", textStyle = TextStyle(color = OK, fontSize = 12.sp))
            } else {
                Column {
                    KText("${problems.size} problem(s):", textStyle = TextStyle(color = DANGER, fontSize = 12.sp))
                    LazyColumn(modifier = Modifier.heightIn(max = 100.dp).padding(top = 4.dp)) {
                        items(problems) { problem -> KText("• $problem", textStyle = TextStyle(color = DANGER, fontSize = 11.sp)) }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize().border(1.dp, INK_FAINT)) {
            when (tab) {
                DesignerTab.Archetypes -> ArchetypePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Actions -> ActionPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it }, onPlaytest = onPlaytest)
                DesignerTab.Items -> ItemPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Statuses -> StatusPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Features -> FeaturePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.AiProfiles -> AiProfilePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Encounters -> EncounterPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Loot -> LootPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Props -> PropPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Sprites -> SpritePanel()
                DesignerTab.Hazards -> HazardPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Pipeline -> DamagePipelineView(catalog, Modifier.padding(12.dp), onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Events -> EventPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Shops -> ShopPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Pools -> PoolsPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Maps -> MapEditorPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.OverworldMaps -> OverworldMapPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.TriggerZones -> TriggerZonePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Campaigns -> CampaignPanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Guide -> GuidePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.ActionUpgrades -> ActionUpgradePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it }, onPlaytest = onPlaytest)
                DesignerTab.ItemUpgrades -> ItemUpgradePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })
                DesignerTab.Dice -> DicePanel()
                DesignerTab.Playtest -> PlaytestPanel(catalog, onPlaytest = onPlaytest)
            }
        }
    }
}
