@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import tech.kloos.kompound.text.KText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.DecorationId
import de.jackbeback.pocketquest.core.model.DecorationPlacement
import de.jackbeback.pocketquest.core.model.EncounterTier
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.NodeType
import de.jackbeback.pocketquest.core.model.OverworldMapDef
import de.jackbeback.pocketquest.core.model.OverworldMapId
import de.jackbeback.pocketquest.core.model.OverworldMarkerZone
import de.jackbeback.pocketquest.core.model.PropDef
import de.jackbeback.pocketquest.core.model.TileType
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.model.TriggerZoneId
import de.jackbeback.pocketquest.core.rules.content.compressTerrainToRuns
import de.jackbeback.pocketquest.core.rules.content.expandTerrainRuns
import de.jackbeback.pocketquest.core.run.MemberId
import de.jackbeback.pocketquest.core.run.PartyMember
import de.jackbeback.pocketquest.core.run.RunId
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.atFullHealth
import de.jackbeback.pocketquest.core.run.createTryoutRun
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET
import de.jackbeback.pocketquest.ui.run.GameplaySettings
import de.jackbeback.pocketquest.ui.run.RunScreen
import de.jackbeback.pocketquest.ui.run.resolvePools
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.PI

// docs/CLEANUP.md #2: TILE_PX now lives in MapCanvas.kt (same package, shared verbatim with the
// combat map editor) — this file used to redefine an identical private copy.
private val WALL_COLOR = Color(0xFF7A7264)

/**
 * docs/60-overworld-exploration.md's Designer authoring panel. Pan/zoom and decoration
 * drag/rotate/select reuse the exact camera math and gesture recipe [MapEditorPanel]'s combat-map
 * editor already proved out (`worldToScreen`/`screenToWorld`/`MIN_ZOOM`/`MAX_ZOOM`,
 * `DecorationEditorPanel`, `decorationCenterScreen`/`rotateHandleScreen` — all promoted `internal`
 * in that file rather than duplicated here). Still deliberately simpler than the combat editor: no
 * footprint-snapped grid props, gates, or triggers — overworld props are decorative-only per that
 * doc's Non-goals, and free-floating decorations already cover "place scenery."
 */
private sealed interface OverworldTool {
    data class Terrain(val tile: TileType) : OverworldTool
    data class MarkerZone(val triggerZone: TriggerZoneId) : OverworldTool
    /** docs: click a placed marker tile to inspect/reassign/remove it — a dedicated mode, not overloaded onto [MarkerZone] (that tool always PAINTS the currently-selected zone; this one only ever SELECTS whatever's already there). */
    object SelectMarker : OverworldTool
    data class Decoration(val propDef: PropDef?) : OverworldTool
    /** `assetId == null` is the erase entry — clears [OverworldMapDef.tileTextures] for a clicked cell. */
    data class Texture(val assetId: String?) : OverworldTool
    object PartyStart : OverworldTool
}

@Composable
fun OverworldMapPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    var selectedId by remember { mutableStateOf(catalog.overworldMaps.keys.firstOrNull()) }
    var tool by remember { mutableStateOf<OverworldTool>(OverworldTool.Terrain(TileType.Wall)) }
    var selectedDecorationId by remember { mutableStateOf<DecorationId?>(null) }
    var selectedMarkerPos by remember { mutableStateOf<GridPos?>(null) }
    var newWidth by remember { mutableStateOf("8") }
    var newHeight by remember { mutableStateOf("8") }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(modifier = Modifier.width(220.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
            InkLabel("OVERWORLD MAPS")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(catalog.overworldMaps.values.toList()) { map ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = map.id; selectedDecorationId = null; selectedMarkerPos = null }
                            .background(if (map.id == selectedId) PAPER else PAPER_SHEET)
                            .padding(8.dp),
                    ) {
                        KText("${map.name.ifBlank { map.id.raw }} (${map.width}x${map.height})", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                    }
                }
            }
            InkLabel("NEW MAP", modifier = Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                InkTextField(newWidth, onValueChange = { newWidth = it }, modifier = Modifier.width(50.dp))
                KText(" x ", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                InkTextField(newHeight, onValueChange = { newHeight = it }, modifier = Modifier.width(50.dp))
            }
            InkButton(
                "+ Create",
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                onClick = {
                    val w = newWidth.toIntOrNull()?.coerceIn(2, 40) ?: return@InkButton
                    val h = newHeight.toIntOrNull()?.coerceIn(2, 40) ?: return@InkButton
                    var n = catalog.overworldMaps.size + 1
                    while (OverworldMapId("overworld$n") in catalog.overworldMaps) n++
                    val id = OverworldMapId("overworld$n")
                    val fresh = OverworldMapDef(id = id, name = "New Overworld $n", width = w, height = h, partyStart = GridPos(0, 0))
                    onCatalogChange(catalog.copy(overworldMaps = catalog.overworldMaps + (id to fresh)))
                    selectedId = id
                },
            )
            InkLabel("ACT ASSIGNMENT", modifier = Modifier.padding(top = 16.dp))
            (1..3).forEach { act ->
                val assigned = catalog.actOverworldMaps[act]
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    KText("Act $act:", textStyle = TextStyle(color = INK, fontSize = 12.sp), modifier = Modifier.width(48.dp))
                    KText(
                        assigned?.let { id -> catalog.overworldMaps[id]?.name?.ifBlank { id.raw } ?: id.raw } ?: "(none)",
                        textStyle = TextStyle(color = if (assigned == null) INK_FAINT else INK, fontSize = 12.sp),
                        modifier = Modifier.weight(1f),
                    )
                }
                val current = selectedId
                if (current != null) {
                    InkButton(
                        if (assigned == current) "Unassign from Act $act" else "Assign selected to Act $act",
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                        emphasized = assigned == current,
                        onClick = {
                            val updated = if (assigned == current) catalog.actOverworldMaps - act else catalog.actOverworldMaps + (act to current)
                            onCatalogChange(catalog.copy(actOverworldMaps = updated))
                        },
                    )
                }
            }
        }

        val map = selectedId?.let { catalog.overworldMaps[it] }
        if (map == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                KText("No overworld map selected.", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
            return
        }
        fun updateMap(update: (OverworldMapDef) -> OverworldMapDef) {
            onCatalogChange(catalog.copy(overworldMaps = catalog.overworldMaps + (map.id to update(map))))
        }

        // Shared by the MarkerZone paint tool AND the new Select/Edit Marker panel's reassign/
        // remove actions — [newZone] null removes [pos] from whichever zone currently has it.
        fun setMarkerAt(pos: GridPos, newZone: TriggerZoneId?) {
            val byTile = map.markerZones.flatMap { z -> z.tiles.map { it to z.triggerZone } }.toMap().toMutableMap()
            if (newZone == null) byTile.remove(pos) else byTile[pos] = newZone
            val zones = byTile.entries.groupBy({ it.value }, { it.key }).map { (zoneId, tiles) -> OverworldMarkerZone(zoneId, tiles) }
            updateMap { it.copy(markerZones = zones) }
        }

        var tryoutRun by remember(map.id) { mutableStateOf<RunState?>(null) }
        var tryoutPicking by remember(map.id) { mutableStateOf(false) }
        var tryoutArchetypes by remember(map.id) { mutableStateOf(setOf<ArchetypeId>()) }

        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkLabel("NAME", modifier = Modifier.padding(end = 8.dp))
                    InkTextField(map.name, onValueChange = { updateMap { m -> m.copy(name = it) } }, modifier = Modifier.width(220.dp))
                    InkButton(
                        "Remove Map",
                        modifier = Modifier.padding(start = 16.dp),
                        onClick = {
                            onCatalogChange(
                                catalog.copy(
                                    overworldMaps = catalog.overworldMaps - map.id,
                                    actOverworldMaps = catalog.actOverworldMaps.filterValues { it != map.id },
                                ),
                            )
                            selectedId = catalog.overworldMaps.keys.firstOrNull { it != map.id }
                        },
                    )
                    InkButton(
                        "Tryout",
                        modifier = Modifier.padding(start = 8.dp),
                        emphasized = tryoutPicking,
                        onClick = { tryoutPicking = !tryoutPicking },
                    )
                }

                // docs/61-flexible-encounters-and-trigger-zones.md's Tryout party picker — same
                // archetype-toggle shape PlaytestPanel already uses for combat, just building a real
                // per-run PartyMember list (createTryoutRun needs RunState's party shape, not a bare
                // ArchetypeId list) instead of handing straight to startEncounter.
                if (tryoutPicking) {
                    Row(modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        catalog.archetypes.values.filter { it.isPlayerCharacter }.forEach { archetype ->
                            InkButton(
                                archetype.name,
                                modifier = Modifier.padding(end = 4.dp),
                                emphasized = archetype.id in tryoutArchetypes,
                                onClick = {
                                    tryoutArchetypes = if (archetype.id in tryoutArchetypes) tryoutArchetypes - archetype.id else tryoutArchetypes + archetype.id
                                },
                            )
                        }
                        InkButton(
                            "Start Tryout",
                            modifier = Modifier.padding(start = 8.dp),
                            onClick = {
                                if (tryoutArchetypes.isEmpty()) return@InkButton
                                val party = tryoutArchetypes.mapIndexed { i, archetypeId ->
                                    PartyMember(
                                        memberId = MemberId("tryout$i"), name = catalog.archetype(archetypeId).name, archetype = archetypeId,
                                        hp = 0, mana = 0, controller = Controller.Human,
                                    ).atFullHealth(catalog)
                                }
                                tryoutRun = createTryoutRun(RunId("tryout"), seed = System.currentTimeMillis(), party = party, map = map)
                                tryoutPicking = false
                            },
                        )
                    }
                }

                // docs: on an ultrawide monitor, a tall stack of full-width tool rows above a small
                // centered canvas wastes exactly the dimension (width) there's plenty of and eats
                // exactly the one (height) the canvas actually needs — a narrow scrollable column
                // beside the canvas instead, same restructuring as MapEditorPanel's own.
                Row(modifier = Modifier.padding(top = 12.dp).weight(1f)) {
                    Column(
                        modifier = Modifier
                            .width(300.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(end = 12.dp),
                    ) {
                        InkLabel("TERRAIN (walkability — Wall blocks movement)")
                        Row {
                            listOf(TileType.Floor, TileType.Wall).forEach { t ->
                                InkButton(
                                    if (t == TileType.Floor) "Floor" else "Wall",
                                    modifier = Modifier.padding(end = 4.dp),
                                    emphasized = (tool as? OverworldTool.Terrain)?.tile == t,
                                    onClick = { tool = OverworldTool.Terrain(t) },
                                )
                            }
                        }

                        // docs: per-cell terrain skin (OverworldMapDef.tileTextures) — a real terrain
                        // PALETTE the author paints tile-by-tile, distinct from the single map-wide
                        // floorTexture combat maps use, since this tileset's whole point (grass/desert/
                        // mountain, blended transitions, directional road pieces, terrain+building
                        // "location" hexes) only makes sense placed cell by cell.
                        InkLabel("TEXTURE (paint per-tile terrain skin)", modifier = Modifier.padding(top = 8.dp))
                        val currentTextureId = (tool as? OverworldTool.Texture)?.assetId
                        FloorTexturePicker(
                            selected = currentTextureId,
                            onSelect = { id -> tool = OverworldTool.Texture(id) },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // docs/61-flexible-encounters-and-trigger-zones.md: a marker zone now references a
                        // reusable TriggerZoneDef (Catalog.triggerZones) instead of a bare NodeType tag —
                        // one definition ("Bandit Ambush," Elite tier) painted onto many zones across many
                        // maps. Author it here first (Trigger Zones tab) for a definition with real content;
                        // "+ Quick Zone" below is a fast path for a bare, contentless placeholder per kind.
                        InkLabel("MARKER ZONES (one trigger zone per tile — assigning moves it off any other zone)", modifier = Modifier.padding(top = 8.dp))
                        val currentZoneId = (tool as? OverworldTool.MarkerZone)?.triggerZone
                        TriggerZonePicker(
                            zones = catalog.triggerZones,
                            selected = currentZoneId,
                            onSelect = { id -> tool = OverworldTool.MarkerZone(id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        // docs: click an already-placed marker to inspect/reassign/remove it — found
                        // live ("fummelig, die Trigger auf Encounters zu mappen... ich sehe keinen Weg,
                        // erstellte Encounter zu löschen"): re-clicking with the SAME zone tool selected
                        // already toggled a tile off, but that wasn't discoverable. This is the explicit,
                        // obvious path — click a tile, get a small panel with a Remove button.
                        InkButton(
                            "Select/Edit Marker",
                            modifier = Modifier.padding(top = 4.dp),
                            emphasized = tool == OverworldTool.SelectMarker,
                            onClick = { tool = OverworldTool.SelectMarker },
                        )
                        Row(modifier = Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState())) {
                            NodeType.entries.forEach { kind ->
                                InkButton(
                                    "+ Quick ${kind.name}",
                                    modifier = Modifier.padding(end = 4.dp),
                                    onClick = {
                                        var n = catalog.triggerZones.size + 1
                                        while (TriggerZoneId("zone$n") in catalog.triggerZones) n++
                                        val id = TriggerZoneId("zone$n")
                                        val content = when (kind) {
                                            NodeType.Encounter -> TriggerContent.Encounter()
                                            NodeType.Event -> TriggerContent.Event()
                                            NodeType.Shop -> TriggerContent.Shop()
                                            NodeType.Rest -> TriggerContent.Rest
                                            NodeType.Upgrade -> TriggerContent.Upgrade()
                                            NodeType.Forge -> TriggerContent.Forge()
                                        }
                                        val fresh = de.jackbeback.pocketquest.core.model.TriggerZoneDef(id, "${kind.name} $n", content)
                                        onCatalogChange(catalog.copy(triggerZones = catalog.triggerZones + (id to fresh)))
                                        tool = OverworldTool.MarkerZone(id)
                                    },
                                )
                            }
                        }

                        InkLabel("PARTY START", modifier = Modifier.padding(top = 8.dp))
                        InkButton(
                            "Set party start (click a tile)",
                            emphasized = tool == OverworldTool.PartyStart,
                            onClick = { tool = OverworldTool.PartyStart },
                        )

                        // docs: free placement (no grid snap), tap-to-place via "+ Add", drag-to-move/
                        // rotate on canvas. The picker itself is OverworldDecorationPicker (below) — search
                        // + AND-across-tags filtering, distinct from MapEditorPanel's own PropPicker (OR
                        // semantics, fine for a small combat-furniture catalog, too broad once this
                        // catalog carries 300+ tagged overworld decorations too).
                        InkLabel("DECORATIONS (free placement, no grid snap)", modifier = Modifier.padding(top = 8.dp))
                        val decoOptions = remember(catalog.props) { catalog.props.values.sortedBy { it.id.raw } }
                        val currentDecoDef = (tool as? OverworldTool.Decoration)?.propDef ?: decoOptions.firstOrNull()
                        OverworldDecorationPicker(
                            props = decoOptions,
                            selected = currentDecoDef,
                            onSelect = { def -> tool = OverworldTool.Decoration(def) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(modifier = Modifier.padding(top = 4.dp)) {
                            InkButton(
                                "Decoration tool",
                                emphasized = tool is OverworldTool.Decoration,
                                onClick = { tool = OverworldTool.Decoration((tool as? OverworldTool.Decoration)?.propDef ?: decoOptions.firstOrNull()) },
                            )
                            InkButton(
                                "+ Add",
                                modifier = Modifier.padding(start = 8.dp),
                                onClick = {
                                    val def = currentDecoDef ?: return@InkButton
                                    val fresh = DecorationPlacement(id = DecorationId(java.util.UUID.randomUUID().toString()), prop = def.id, x = map.width / 2f, y = map.height / 2f)
                                    updateMap { it.copy(decorations = it.decorations + fresh) }
                                    selectedDecorationId = fresh.id
                                    tool = OverworldTool.Decoration(def)
                                },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(1.dp, INK_FAINT),
                    ) {
                        OverworldCanvas(
                            catalog = catalog,
                            map = map,
                            tool = tool,
                            selectedDecorationId = selectedDecorationId,
                            onSelectDecoration = { selectedDecorationId = it },
                            onDecorationsChange = { updated -> updateMap { it.copy(decorations = updated) } },
                            onTapCell = { pos ->
                                when (val t = tool) {
                                    is OverworldTool.Terrain -> {
                                        val tiles = expandTerrainRuns(map.terrain).toMutableMap()
                                        if (t.tile == TileType.Floor) tiles.remove(pos) else tiles[pos] = t.tile
                                        updateMap { it.copy(terrain = compressTerrainToRuns(tiles, it.width, it.height)) }
                                    }
                                    is OverworldTool.MarkerZone -> {
                                        val current = map.markerZones.firstOrNull { pos in it.tiles }?.triggerZone
                                        setMarkerAt(pos, if (current == t.triggerZone) null else t.triggerZone)
                                    }
                                    OverworldTool.SelectMarker -> selectedMarkerPos = pos
                                    OverworldTool.PartyStart -> updateMap { it.copy(partyStart = pos) }
                                    is OverworldTool.Decoration -> Unit // handled entirely by OverworldCanvas's own gesture block
                                    is OverworldTool.Texture -> {
                                        val updated = if (t.assetId == null) map.tileTextures - pos else map.tileTextures + (pos to t.assetId)
                                        updateMap { it.copy(tileTextures = updated) }
                                    }
                                }
                            },
                        )
                    }

                    val selectedDecoration = map.decorations.firstOrNull { it.id == selectedDecorationId }
                    if (selectedDecoration != null) {
                        DecorationEditorPanel(
                            placement = selectedDecoration,
                            propDef = catalog.props[selectedDecoration.prop],
                            onChange = { updated -> updateMap { m -> m.copy(decorations = m.decorations.map { if (it.id == updated.id) updated else it }) } },
                            onDelete = {
                                updateMap { m -> m.copy(decorations = m.decorations.filterNot { it.id == selectedDecoration.id }) }
                                selectedDecorationId = null
                            },
                            onClose = { selectedDecorationId = null },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }

                    val markerPos = selectedMarkerPos
                    if (markerPos != null) {
                        MarkerZoneEditorPanel(
                            pos = markerPos,
                            zones = catalog.triggerZones,
                            current = map.markerZones.firstOrNull { markerPos in it.tiles }?.triggerZone,
                            onReassign = { newZone -> setMarkerAt(markerPos, newZone) },
                            onRemove = { setMarkerAt(markerPos, null); selectedMarkerPos = null },
                            onClose = { selectedMarkerPos = null },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }

            // docs/61-flexible-encounters-and-trigger-zones.md's Tryout button — overlaid on top of
            // the editing Column (Box stacks children in declaration order, last drawn on top)
            // rather than wrapping it, so the ~180-line editing UI above needs no restructuring.
            // Real gameplay: movement, marker triggers, Event/Shop/Rest/Upgrade/Encounter screens,
            // combat via the real App composable — same reuse PlaytestPanel already established for
            // combat alone. Purely ephemeral: never touches MetaRepository/RunRepository.
            val activeTryoutRun = tryoutRun
            if (activeTryoutRun != null) {
                val pools = remember(catalog) { resolvePools(catalog) }
                Box(modifier = Modifier.fillMaxSize().background(PAPER)) {
                    RunScreen(
                        activeTryoutRun, catalog, pools,
                        onRunUpdated = { tryoutRun = it }, onRunEnded = { tryoutRun = null },
                        onOpenSettings = {}, onOpenInventory = {}, onOpenGuide = {}, settings = remember { GameplaySettings() },
                    )
                    InkButton("Stop Tryout", modifier = Modifier.padding(8.dp), onClick = { tryoutRun = null })
                }
            }
        }
    }
}

private fun markerLabel(content: TriggerContent): String = when (content) {
    is TriggerContent.Encounter -> when (content.tier) {
        EncounterTier.Normal -> "ENC"
        EncounterTier.Elite -> "ELITE"
        EncounterTier.Boss -> "BOSS"
    }
    is TriggerContent.Event -> "EVT"
    TriggerContent.Rest -> "REST"
    is TriggerContent.Shop -> "SHOP"
    is TriggerContent.Upgrade -> "TEACH"
    is TriggerContent.Forge -> "FORGE"
}

private fun markerColor(content: TriggerContent): Color = when (content) {
    is TriggerContent.Encounter -> when (content.tier) {
        EncounterTier.Normal -> Color(0xFFB2452C)
        EncounterTier.Elite -> Color(0xFF8A2C6B)
        EncounterTier.Boss -> Color(0xFF5C1A1A)
    }
    is TriggerContent.Event -> Color(0xFF3B6EA5)
    TriggerContent.Rest -> Color(0xFF3E8B4F)
    is TriggerContent.Shop -> Color(0xFFC79A2E)
    is TriggerContent.Upgrade -> Color(0xFF6B4EA0)
    is TriggerContent.Forge -> Color(0xFFB5651D)
}

/**
 * A searchable picker over `Catalog.triggerZones` — shows each definition's name plus a short
 * `[kind]` tag (derived from its `TriggerContent`) so an author can tell "Bandit Ambush [Elite]"
 * apart from "Bandit Ambush [Normal]" at a glance without opening the Trigger Zones tab.
 */
@Composable
private fun TriggerZonePicker(zones: Map<TriggerZoneId, de.jackbeback.pocketquest.core.model.TriggerZoneDef>, selected: TriggerZoneId?, onSelect: (TriggerZoneId) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val options = remember(zones) { zones.values.sortedBy { it.name.ifBlank { it.id.raw } } }
    val filtered = remember(options, query) {
        if (query.isBlank()) options else options.filter { it.name.contains(query, ignoreCase = true) || it.id.raw.contains(query, ignoreCase = true) }
    }
    fun labelOf(def: de.jackbeback.pocketquest.core.model.TriggerZoneDef) = "${def.name.ifBlank { def.id.raw }} [${markerLabel(def.content)}]"

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .border(1.dp, INK_FAINT)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            KText(selected?.let { id -> zones[id]?.let(::labelOf) ?: id.raw } ?: "Select a trigger zone…", textStyle = TextStyle(color = INK, fontSize = 13.sp))
        }
        if (open) {
            Column(modifier = Modifier.border(1.dp, INK).background(PAPER).width(300.dp)) {
                InkTextField(query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(6.dp))
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.padding(8.dp)) { InkLabel("No trigger zones match — author one on the Trigger Zones tab, or use + Quick above") }
                    }
                    filtered.forEach { def ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(def.id); open = false }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            KText(labelOf(def), textStyle = TextStyle(color = INK, fontSize = 13.sp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The click-an-existing-marker-to-edit-it panel — same "click-existing-to-edit needs UI state the
 * paint tool's pure shape can't touch" reasoning [MapEditorPanel]'s own `PropInstanceEditorPanel`/
 * `DecorationEditorPanel` already established. Shows what's currently there (if anything), lets the
 * author reassign to a different [TriggerZoneDef] via the same [TriggerZonePicker] the paint tool
 * uses, or remove the marker from this tile entirely — the explicit, discoverable path found
 * missing live ("ich sehe keinen Weg, erstellte Encounter zu löschen").
 */
@Composable
private fun MarkerZoneEditorPanel(
    pos: GridPos,
    zones: Map<TriggerZoneId, de.jackbeback.pocketquest.core.model.TriggerZoneDef>,
    current: TriggerZoneId?,
    onReassign: (TriggerZoneId) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.widthIn(min = 280.dp, max = 340.dp).background(PAPER_SHEET).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("MARKER at (${pos.col}, ${pos.row})", modifier = Modifier.weight(1f))
            InkButton("Close", onClick = onClose)
        }
        val currentDef = current?.let { zones[it] }
        KText(
            currentDef?.let { "Currently: ${it.name.ifBlank { it.id.raw }} [${markerLabel(it.content)}]" } ?: "No marker on this tile.",
            textStyle = TextStyle(color = INK, fontSize = 13.sp),
            modifier = Modifier.padding(top = 8.dp),
        )
        InkLabel("REASSIGN TO", modifier = Modifier.padding(top = 12.dp))
        TriggerZonePicker(zones = zones, selected = current, onSelect = onReassign, modifier = Modifier.padding(top = 4.dp).fillMaxWidth())
        if (current != null) {
            InkButton("Remove Marker", modifier = Modifier.padding(top = 12.dp), onClick = onRemove)
        }
    }
}

/** Which of the 3 imported floor-kind families an id belongs to — id prefix is the tell (`TerrainX`/`LocationX`/`RoadX`, see the medieval-tileset import script), a cheap stand-in for real tags (floor-kind [ManifestAsset] carries no `tags` field — only [PropDef]/decorations do). */
private enum class TerrainCategory(val label: String, val prefix: String) {
    All("All", ""),
    Terrain("Terrain", "Terrain"),
    Location("Location", "Location"),
    Road("Road", "Road"),
}

/**
 * A thumbnail-grid picker over `AssetManifest.floorTextures` (`kind == "floor"`) — picking the
 * right terrain piece by SIGHT matters here (which jungle variant, which road curve), so unlike
 * `MapEditorPanel`'s plain [InkSelect] floor-texture dropdown (one map-wide pick, name recognition
 * is enough there), this shows every swatch's actual artwork plus a category filter (Terrain/
 * Location/Road — see [TerrainCategory]) since a flat list of ~190 ids is unusable otherwise.
 */
@Composable
internal fun FloorTexturePicker(selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(TerrainCategory.All) }
    val options = remember { AssetManifest.floorTextures.sortedBy { it.id } }
    val filtered = remember(options, query, category) {
        options.filter { asset ->
            (category == TerrainCategory.All || asset.id.startsWith(category.prefix)) &&
                (query.isBlank() || asset.id.contains(query, ignoreCase = true))
        }
    }

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .border(1.dp, INK_FAINT)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            selected?.let { id -> AssetManifest.floorTexture(id) }?.let { meta ->
                val bmp = remember(meta.file) { SpriteLoader.load(PROPS_DIR + meta.file) }
                if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
            }
            KText(selected ?: "Plain (erase)", textStyle = TextStyle(color = INK, fontSize = 13.sp))
        }
        if (open) {
            Column(modifier = Modifier.border(1.dp, INK).background(PAPER).width(300.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(null); open = false }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    KText("Plain (erase)", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                }
                InkTextField(query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                    TerrainCategory.entries.forEach { cat ->
                        InkButton(
                            cat.label,
                            modifier = Modifier.padding(end = 4.dp, bottom = 4.dp),
                            emphasized = category == cat,
                            onClick = { category = cat },
                        )
                    }
                }
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.padding(8.dp)) { InkLabel("No textures match") }
                    }
                    filtered.forEach { meta ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(meta.id); open = false }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            val bmp = remember(meta.file) { SpriteLoader.load(PROPS_DIR + meta.file) }
                            if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
                            KText(meta.id, textStyle = TextStyle(color = INK, fontSize = 13.sp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The overworld's own decoration picker — search by name/id plus an AND-across-tags chip row
 * (every checked tag must be present, not [MapEditorPanel]'s `PropPicker`'s OR-across-tags): with
 * 300+ tagged decorations now in the catalog (the medieval-tileset import's 228 alongside existing
 * combat furniture), narrowing by BOTH "castle" AND "mountain" needs to mean "a castle specifically
 * on mountain terrain," not "anything castle-ish OR anything mountain-ish" — OR reads fine for
 * `PropPicker`'s small, single-attribute combat-furniture catalog, but gets noisy fast on a large
 * multi-attribute one like this. A dedicated component rather than an `PropPicker` mode flag so
 * that catalog's existing OR behavior (already used in ~15 other panels) never silently changes
 * underneath them.
 */
@Composable
private fun OverworldDecorationPicker(props: List<PropDef>, selected: PropDef?, onSelect: (PropDef) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var activeTags by remember { mutableStateOf(setOf<String>()) }
    val allTags = remember(props) { props.flatMap { it.tags }.toSortedSet().toList() }
    val filtered = remember(props, query, activeTags) {
        props.filter { def ->
            (query.isBlank() || def.name.contains(query, ignoreCase = true) || def.id.raw.contains(query, ignoreCase = true)) &&
                activeTags.all { it in def.tags }
        }.sortedBy { it.id.raw }
    }
    fun spriteOf(def: PropDef) = AssetManifest.prop(def.id.raw)

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .border(1.dp, INK_FAINT)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            selected?.let { spriteOf(it) }?.let { asset ->
                val bmp = remember(asset.file) { SpriteLoader.load(PROPS_DIR + asset.file) }
                if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
            }
            KText(selected?.name?.ifBlank { selected.id.raw } ?: "Select…", textStyle = TextStyle(color = INK, fontSize = 13.sp))
        }
        if (open) {
            Column(modifier = Modifier.border(1.dp, INK).background(PAPER).widthIn(min = 300.dp, max = 340.dp)) {
                InkTextField(query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(6.dp))
                if (allTags.isNotEmpty()) {
                    InkLabel("TAGS (all checked must match)", modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp)) {
                        allTags.forEach { tag ->
                            InkButton(
                                tag,
                                modifier = Modifier.padding(end = 4.dp),
                                emphasized = tag in activeTags,
                                onClick = { activeTags = if (tag in activeTags) activeTags - tag else activeTags + tag },
                            )
                        }
                    }
                    if (activeTags.isNotEmpty()) {
                        InkButton("Clear tags", modifier = Modifier.padding(start = 6.dp, bottom = 4.dp), onClick = { activeTags = emptySet() })
                    }
                }
                KText("${filtered.size} match${if (filtered.size == 1) "" else "es"}", textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp), modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.padding(8.dp)) { InkLabel("No decorations match") }
                    }
                    filtered.forEach { def ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(def); open = false }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            val bmp = spriteOf(def)?.let { asset -> remember(asset.file) { SpriteLoader.load(PROPS_DIR + asset.file) } }
                            if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
                            Column {
                                KText(def.name.ifBlank { def.id.raw }, textStyle = TextStyle(color = INK, fontSize = 13.sp))
                                if (def.tags.isNotEmpty()) {
                                    KText(def.tags.sorted().joinToString(", "), textStyle = TextStyle(color = INK_FAINT, fontSize = 10.sp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pans/zooms exactly like [MapCanvas] (combat's own map canvas — this file reuses that file's
 * `worldToScreen`/`screenToWorld`/`MIN_ZOOM`/`MAX_ZOOM` verbatim rather than redefining them):
 * scroll wheel to zoom, drag (`detectTransformGestures`) to pan. Decoration drag/rotate is its own
 * dedicated gesture block, gated on the Decoration tool, mirroring [MapCanvas]'s.
 */
@Composable
private fun OverworldCanvas(
    catalog: Catalog,
    map: OverworldMapDef,
    tool: OverworldTool,
    selectedDecorationId: DecorationId?,
    onSelectDecoration: (DecorationId?) -> Unit,
    onDecorationsChange: (List<DecorationPlacement>) -> Unit,
    onTapCell: (GridPos) -> Unit,
) {
    val currentMap = rememberUpdatedState(map)
    val currentSelectedDecorationId = rememberUpdatedState(selectedDecorationId)
    val currentOnDecorationsChange = rememberUpdatedState(onDecorationsChange)
    val currentOnSelectDecoration = rememberUpdatedState(onSelectDecoration)
    val tiles = remember(map.terrain) { expandTerrainRuns(map.terrain) }
    val textMeasurer = rememberTextMeasurer()

    var camera by remember(map.id) { mutableStateOf(Offset.Zero) }
    var zoom by remember(map.id) { mutableStateOf(1f) }
    var lastPressPos by remember { mutableStateOf(Offset.Zero) }
    var hoverPos by remember { mutableStateOf<Offset?>(null) }

    fun hoveredCell(screen: Offset): GridPos? {
        val world = screenToWorld(screen, camera, zoom)
        val col = (world.x / TILE_PX).toInt()
        val row = (world.y / TILE_PX).toInt()
        if (col !in 0 until map.width || row !in 0 until map.height) return null
        return GridPos(col, row)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        lastPressPos = down.position
                    }
                }
                .pointerInput(map.id) {
                    detectTransformGestures { _, pan, _, _ -> camera -= pan / zoom }
                }
                .onPointerEvent(PointerEventType.Move) { event -> hoverPos = event.changes.first().position }
                .onPointerEvent(PointerEventType.Exit) { hoverPos = null }
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: return@onPointerEvent
                    val factor = if (scrollY < 0f) 1.1f else 1f / 1.1f
                    zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                }
                // Same "gated on the Decoration tool, keyed on (map.id, tool) only" shape as
                // MapCanvas's own decoration block — see that block's doc comment for why not
                // keying on map.decorations (it would restart, and so abort, its own drag).
                .pointerInput(map.id, tool) {
                    if (tool !is OverworldTool.Decoration) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startScreen = down.position
                        val decorations = currentMap.value.decorations

                        val selected = decorations.firstOrNull { it.id == currentSelectedDecorationId.value }
                        val handleScreen = selected?.let { rotateHandleScreen(it, decorationCenterScreen(it, camera, zoom)) }
                        val hitHandle = handleScreen != null && (handleScreen - startScreen).getDistance() <= ROTATE_HANDLE_HIT_RADIUS_PX
                        val hitDecoration = if (hitHandle) {
                            null
                        } else {
                            decorations
                                .map { it to (decorationCenterScreen(it, camera, zoom) - startScreen).getDistance() }
                                .filter { (_, dist) -> dist <= DECORATION_HIT_RADIUS_PX }
                                .minByOrNull { (_, dist) -> dist }
                                ?.first
                        }

                        if (!hitHandle && hitDecoration == null) return@awaitEachGesture

                        down.consume()
                        val targetId = if (hitHandle) selected!!.id else hitDecoration!!.id
                        val startPlacement = currentMap.value.decorations.first { it.id == targetId }
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            moved = true
                            val updated = if (hitHandle) {
                                val center = decorationCenterScreen(startPlacement, camera, zoom)
                                val angle = atan2(change.position.y - center.y, change.position.x - center.x) * 180f / PI.toFloat()
                                startPlacement.copy(rotationDegrees = angle)
                            } else {
                                val world = screenToWorld(change.position, camera, zoom)
                                startPlacement.copy(x = world.x / TILE_PX, y = world.y / TILE_PX)
                            }
                            currentOnDecorationsChange.value(currentMap.value.decorations.map { if (it.id == targetId) updated else it })
                        }
                        if (!moved) currentOnSelectDecoration.value(targetId)
                    }
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    val pos = hoveredCell(lastPressPos) ?: return@clickable
                    onTapCell(pos)
                },
        ) {
            fun toScreen(world: Offset) = worldToScreen(world, camera, zoom)
            val screenTile = TILE_PX * zoom

            for (col in 0 until map.width) {
                for (row in 0 until map.height) {
                    val walkable = (tiles[GridPos(col, row)] ?: TileType.Floor).walkable
                    val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                    drawRect(color = if (walkable) PAPER else WALL_COLOR, topLeft = rect.topLeft, size = rect.size)
                }
            }
            val gridTop = toScreen(Offset(0f, 0f)).y
            val gridBottom = toScreen(Offset(0f, map.height * TILE_PX)).y
            for (col in 0..map.width) {
                val x = toScreen(Offset(col * TILE_PX, 0f)).x
                drawLine(INK_FAINT, Offset(x, gridTop), Offset(x, gridBottom))
            }
            val gridLeft = toScreen(Offset(0f, 0f)).x
            val gridRight = toScreen(Offset(map.width * TILE_PX, 0f)).x
            for (row in 0..map.height) {
                val y = toScreen(Offset(0f, row * TILE_PX)).y
                drawLine(INK_FAINT, Offset(gridLeft, y), Offset(gridRight, y))
            }
            drawRect(INK, toScreen(Offset.Zero), Size(map.width * screenTile, map.height * screenTile), style = Stroke(1.5f))

            // docs: painted per-cell terrain skins draw row-major (row 0 first, last row last) so a
            // taller-than-one-tile image (the imported "Location" hexes are 256x384 — towers,
            // mountains meant to overlap the row above, per that pack's own usage notes) painted on
            // a lower row visually overlaps the row above it, matching the source pack's documented
            // painter's-order convention. Anchored to the BOTTOM of its cell, natural aspect ratio
            // preserved (never squished into a flat square) — the extra height, if any, extends
            // upward over whatever's already been drawn in the row above.
            for (row in 0 until map.height) {
                for (col in 0 until map.width) {
                    val pos = GridPos(col, row)
                    val textureId = map.tileTextures[pos] ?: continue
                    val meta = AssetManifest.floorTexture(textureId) ?: continue
                    val bmp = SpriteLoader.load(PROPS_DIR + meta.file) ?: continue
                    val cellRect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                    val aspect = bmp.height.toFloat() / bmp.width.toFloat()
                    val dstW = screenTile
                    val dstH = screenTile * aspect
                    val dstTop = cellRect.bottom - dstH
                    drawImage(
                        bmp,
                        dstOffset = IntOffset(cellRect.left.roundToInt(), dstTop.roundToInt()),
                        dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                    )
                }
            }

            for (placement in map.decorations) {
                val meta = AssetManifest.prop(placement.prop.raw) ?: continue
                val bmp = SpriteLoader.load(PROPS_DIR + meta.file) ?: continue
                val center = toScreen(Offset(placement.x * TILE_PX, placement.y * TILE_PX))
                // Height derives from the BITMAP's own aspect ratio, not meta.tilesH rounded
                // independently — see MapEditorPanel.kt's identical fix for why (barn00.png:
                // 98x92px real aspect ~1.07 vs a stored tilesW/tilesH of 2/1, a 2.0 aspect —
                // rendered twice as wide as it should be).
                val dstW = (meta.tilesW ?: 1) * screenTile * placement.scale
                val dstH = dstW * (bmp.height.toFloat() / bmp.width.toFloat())
                val dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt())
                val dstOffset = IntOffset((center.x - dstSize.width / 2f).roundToInt(), (center.y - dstSize.height / 2f).roundToInt())
                val colorFilter = placement.tint?.let { ColorFilter.tint(Color(it)) }
                rotate(degrees = placement.rotationDegrees, pivot = center) {
                    scale(scaleX = if (placement.flipX) -1f else 1f, scaleY = 1f, pivot = center) {
                        drawImage(bmp, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
                    }
                }
                if (placement.id == selectedDecorationId) {
                    drawCircle(Color(0xFFCC3333), radius = maxOf(dstSize.width, dstSize.height) / 2f + 4f, center = center, style = Stroke(width = 2f))
                    val handle = rotateHandleScreen(placement, center)
                    drawLine(Color(0xFFCC3333), center, handle, strokeWidth = 2f)
                    drawCircle(Color(0xFFCC3333), radius = ROTATE_HANDLE_DRAWN_RADIUS_PX, center = handle)
                }
            }

            // docs/61-flexible-encounters-and-trigger-zones.md: text labels instead of colored
            // circles — same recipe (and rationale) as :ui's OverworldScreen.
            map.markerZones.forEach { zone ->
                val def = catalog.triggerZones[zone.triggerZone] ?: return@forEach
                zone.tiles.forEach { pos ->
                    val center = toScreen(Offset((pos.col + 0.5f) * TILE_PX, (pos.row + 0.5f) * TILE_PX))
                    val style = TextStyle(color = Color.White, fontSize = (10 * zoom).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    val layout = textMeasurer.measure(markerLabel(def.content), style)
                    val chipPadding = 3f * zoom
                    val chipSize = Size(layout.size.width + chipPadding * 2, layout.size.height + chipPadding * 2)
                    val chipTopLeft = Offset(center.x - chipSize.width / 2f, center.y - chipSize.height / 2f)
                    drawRoundRect(color = markerColor(def.content), topLeft = chipTopLeft, size = chipSize, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * zoom))
                    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
                }
            }
            val start = toScreen(Offset((map.partyStart.col + 0.5f) * TILE_PX, (map.partyStart.row + 0.5f) * TILE_PX))
            drawCircle(color = INK, radius = TILE_PX * 0.18f * zoom, center = start)

            if (tool == OverworldTool.PartyStart || tool == OverworldTool.SelectMarker || tool is OverworldTool.Terrain || tool is OverworldTool.MarkerZone || tool is OverworldTool.Texture) {
                hoverPos?.let { hp ->
                    val pos = hoveredCell(hp) ?: return@let
                    val rect = Rect(toScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX)), Size(screenTile, screenTile))
                    drawRect(Color(0xFFCC3333), rect.topLeft, rect.size, style = Stroke(2f))
                }
            }
        }

        hoverPos?.let { hp ->
            val pos = hoveredCell(hp) ?: return@let
            val zoneDef = map.markerZones.firstOrNull { pos in it.tiles }?.let { catalog.triggerZones[it.triggerZone] }
            Popup(
                offset = IntOffset(hp.x.roundToInt() + 14, hp.y.roundToInt() + 14),
                properties = PopupProperties(focusable = false),
            ) {
                Box(modifier = Modifier.background(INK).padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Column {
                        KText("(${pos.col}, ${pos.row})", textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                        if (zoneDef != null) KText("Marker: ${zoneDef.name.ifBlank { zoneDef.id.raw }} [${markerLabel(zoneDef.content)}]", textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                        if (pos == map.partyStart) KText("Party start", textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                        map.tileTextures[pos]?.let { KText("Texture: $it", textStyle = TextStyle(color = PAPER, fontSize = 11.sp)) }
                    }
                }
            }
        }

        // Convenience: scroll+drag get you lost fast on a big map — one click back to the origin.
        InkButton(
            "Reset View",
            modifier = Modifier.padding(6.dp),
            onClick = { camera = Offset.Zero; zoom = 1f },
        )
    }
}
