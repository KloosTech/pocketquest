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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import de.jackbeback.pocketquest.core.model.BattleMapDef
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GateId
import de.jackbeback.pocketquest.core.model.GatePlacement
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.HazardId
import de.jackbeback.pocketquest.core.model.HazardZone
import de.jackbeback.pocketquest.core.model.MapId
import de.jackbeback.pocketquest.core.model.PropDef
import de.jackbeback.pocketquest.core.model.PropId
import de.jackbeback.pocketquest.core.model.PropLayer
import de.jackbeback.pocketquest.core.model.PropPlacement
import de.jackbeback.pocketquest.core.model.Side
import de.jackbeback.pocketquest.core.model.SpawnRole
import de.jackbeback.pocketquest.core.model.SpawnZone
import de.jackbeback.pocketquest.core.model.TileType
import de.jackbeback.pocketquest.core.model.TriggerId
import de.jackbeback.pocketquest.core.model.DecorationId
import de.jackbeback.pocketquest.core.model.DecorationPlacement
import de.jackbeback.pocketquest.core.model.TriggerPlacement
import de.jackbeback.pocketquest.core.model.WallEdge
import de.jackbeback.pocketquest.core.model.WallHatchOsrParams
import de.jackbeback.pocketquest.core.model.WallStyle
import de.jackbeback.pocketquest.core.model.opposite
import de.jackbeback.pocketquest.core.rules.content.compressTerrainToRuns
import de.jackbeback.pocketquest.core.rules.content.expandTerrainRuns
import de.jackbeback.pocketquest.ui.BACKGROUND_ASSET_ID
import de.jackbeback.pocketquest.ui.drawBackgroundImage
import de.jackbeback.pocketquest.ui.drawWallHatch
import de.jackbeback.pocketquest.ui.drawWallHatchOsr
import de.jackbeback.pocketquest.ui.generateWallHatchOsr
import kotlin.random.Random
import de.jackbeback.pocketquest.ui.drawWallShadows
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.InkTooltip
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val TILE_PX = 32f
internal val GATE_DASH = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
// docs/23-sprite-rendering.md: :ui's composeResources tree is the one location actually bundled
// cross-platform, not a repo-root duplicate — :designer reads that same tree directly.
internal const val PARTY_SPRITE_PATH = "ui/src/commonMain/composeResources/files/normalized/characters/hero_a_idle.png"
// Not private — ArchetypePanel.kt's sprite picker reuses this same base path (docs/23).
const val PROPS_DIR = "ui/src/commonMain/composeResources/files/normalized/"
internal const val CANVAS_PADDING = 48f

/**
 * What a click currently paints. [Wall] toggles the nearest tile edge rather than a cell; [Prop]
 * places/erases a footprint-sized piece of furniture anchored at the clicked cell. [Trigger]
 * (docs/36-map-triggers.md) is handled specially in `MapEditorPanel`'s own click lambda, not
 * [paintCell] — placing/selecting one needs to open its inline effect editor, which is UI state
 * [paintCell]'s pure `BattleMapDef -> BattleMapDef` shape has no way to touch.
 */
internal sealed interface PaintTool {
    data class Terrain(val tile: TileType) : PaintTool
    data class Spawn(val role: SpawnRole?) : PaintTool
    object Wall : PaintTool
    /** docs/51-props-catalog-and-placement.md: picks from `Catalog.props` (real content) rather than a raw manifest asset — `propDef == null` means Erase. Placing/editing is handled specially in `MapEditorPanel`'s own click lambda, not [paintCell] — see [Gate]'s own doc comment for why (click-existing-to-edit needs UI state [paintCell]'s pure shape can't touch). */
    data class Prop(val propDef: PropDef?) : PaintTool
    object Trigger : PaintTool
    /** docs/48-gates-and-wander-ai.md: an edge tool like [Wall], handled specially in `MapEditorPanel`'s own `onToggleWall` lambda — same "needs UI state [paintCell] can't touch" reasoning as [Trigger]. */
    object Gate : PaintTool
    /** docs/52-organic-decoration-placement.md: entirely self-contained inside `MapCanvas`'s own dedicated pointer-gesture block (tap-to-place, tap-existing-to-select, drag-to-move, drag-the-rotate-handle) — never touches [paintCell] at all, unlike every other tool. */
    data class Decoration(val propDef: PropDef?) : PaintTool
    /** docs/63-hazard-tiles.md: `null` means Erase — same "one per tile" shape [Spawn] already has, unlike [Trigger]/[Gate] no inline editor is needed at paint time, so this goes straight through [paintCell] like [Terrain]/[Spawn] do. */
    data class Hazard(val hazardId: HazardId?) : PaintTool
}

private fun paintCell(map: BattleMapDef, pos: GridPos, tool: PaintTool): BattleMapDef = when (tool) {
    is PaintTool.Terrain -> {
        val tiles = expandTerrainRuns(map.terrain).toMutableMap()
        if (tool.tile == TileType.Floor) tiles.remove(pos) else tiles[pos] = tool.tile
        // A cell on the map's outer boundary keeps that boundary sealed either way — a Wall tile is
        // itself already solid there, so the border WallEdge on that side would only double the line
        // (see `wallOutlineSegments`' matching fix); a non-Wall tile needs the WallEdge back so the
        // border stays continuous once the Wall tile that used to seal that side is painted over.
        val boundaryEdges = boundarySidesOf(pos, map.width, map.height).map { WallEdge(pos, it) }
        val edges = if (tool.tile == TileType.Wall) map.wallEdges - boundaryEdges.toSet() else (map.wallEdges + boundaryEdges).distinct()
        map.copy(terrain = compressTerrainToRuns(tiles, map.width, map.height), wallEdges = edges)
    }
    is PaintTool.Spawn -> {
        val bySpawn = map.spawns.flatMap { zone -> zone.tiles.map { it to zone.role } }.toMap().toMutableMap()
        if (tool.role == null) bySpawn.remove(pos) else bySpawn[pos] = tool.role
        val zones = bySpawn.entries.groupBy({ it.value }, { it.key }).map { (role, tiles) -> SpawnZone(role, tiles) }
        map.copy(spawns = zones)
    }
    // docs/63-hazard-tiles.md: one hazard per tile — assigning a new one moves it off any other
    // hazard zone it was on, same "flatten, mutate, group back" shape PaintTool.Spawn uses above.
    is PaintTool.Hazard -> {
        val byTile = map.hazardZones.flatMap { zone -> zone.tiles.map { it to zone.hazard } }.toMap().toMutableMap()
        if (tool.hazardId == null) byTile.remove(pos) else byTile[pos] = tool.hazardId
        val zones = byTile.entries.groupBy({ it.value }, { it.key }).map { (hazardId, tiles) -> HazardZone(hazardId, tiles) }
        map.copy(hazardZones = zones)
    }
    // Handled in MapEditorPanel's own onPaintCell lambda instead — see PaintTool.Prop's doc comment.
    is PaintTool.Prop -> map
    PaintTool.Wall -> map
    // Handled in MapEditorPanel's own onPaintCell lambda instead — see PaintTool.Trigger's doc comment.
    PaintTool.Trigger -> map
    // Handled in MapEditorPanel's own onToggleWall lambda instead — see PaintTool.Gate's doc comment.
    PaintTool.Gate -> map
    // Handled entirely inside MapCanvas's own pointer-gesture block instead — see PaintTool.Decoration's doc comment.
    is PaintTool.Decoration -> map
}

/** Which sides of [pos] face off the [width]x[height] map — empty for any interior cell. */
private fun boundarySidesOf(pos: GridPos, width: Int, height: Int): List<Side> = buildList {
    if (pos.row == 0) add(Side.North)
    if (pos.row == height - 1) add(Side.South)
    if (pos.col == 0) add(Side.West)
    if (pos.col == width - 1) add(Side.East)
}

internal fun sideDelta(side: Side): GridPos = when (side) {
    Side.North -> GridPos(0, -1)
    Side.South -> GridPos(0, 1)
    Side.East -> GridPos(1, 0)
    Side.West -> GridPos(-1, 0)
}

/** Mirrors [de.jackbeback.pocketquest.core.model.BattleMap.hasWallEdge]'s canonicalization: a physical wall needs only one entry, checked from either side. */
private fun toggleWallEdge(edges: List<WallEdge>, pos: GridPos, side: Side): List<WallEdge> {
    val direct = WallEdge(pos, side)
    if (direct in edges) return edges - direct
    val d = sideDelta(side)
    val mirrored = WallEdge(GridPos(pos.col + d.col, pos.row + d.row), side.opposite())
    if (mirrored in edges) return edges - mirrored
    return edges + direct
}

/**
 * docs/51-props-catalog-and-placement.md: the [PropPlacement] (if any) whose footprint covers
 * [pos] — [PropDef.footprintTilesW]/[PropDef.footprintTilesH] swapped on a 90°/270°
 * `rotationQuarters`, same rule `toBattleMap()`'s obstruction fold uses. A placement whose id has
 * no matching [PropDef] yet falls back to a 1x1 footprint (its anchor cell only).
 */
private fun propAt(props: List<PropPlacement>, catalog: Catalog, pos: GridPos): PropPlacement? =
    props.firstOrNull { placement ->
        val def = catalog.props[placement.prop]
        val rotated = placement.rotationQuarters % 2 != 0
        val w = if (rotated) (def?.footprintTilesH ?: 1) else (def?.footprintTilesW ?: 1)
        val h = if (rotated) (def?.footprintTilesW ?: 1) else (def?.footprintTilesH ?: 1)
        pos.col in placement.at.col until placement.at.col + w && pos.row in placement.at.row until placement.at.row + h
    }

/** Mirrors [toggleWallEdge]'s own both-directions check — the edge on [side] of [pos], or its mirror from the neighbouring cell's perspective. */
private fun mirroredGateEdge(pos: GridPos, side: Side): WallEdge {
    val d = sideDelta(side)
    return WallEdge(GridPos(pos.col + d.col, pos.row + d.row), side.opposite())
}

/** The [GatePlacement] (if any) already covering the edge on [side] of [pos] — checked from either canonical direction. */
private fun gateAt(gates: List<GatePlacement>, pos: GridPos, side: Side): GatePlacement? {
    val direct = WallEdge(pos, side)
    val mirrored = mirroredGateEdge(pos, side)
    return gates.firstOrNull { direct in it.edges || mirrored in it.edges }
}

/** Two edges on the same [side] are "adjacent" (join into one gate) when they sit on neighbouring cells along the wall's own run direction — a North/South edge runs east-west, an East/West edge runs north-south. */
private fun isAdjacentAlongSide(a: GridPos, b: GridPos, side: Side): Boolean = when (side) {
    Side.North, Side.South -> a.row == b.row && kotlin.math.abs(a.col - b.col) == 1
    Side.East, Side.West -> a.col == b.col && kotlin.math.abs(a.row - b.row) == 1
}

/**
 * docs/48-gates-and-wander-ai.md: clicking an edge with no gate yet either extends an existing
 * adjacent gate (same [Side], neighbouring cell — [isAdjacentAlongSide]) or starts a fresh
 * single-edge [GatePlacement] with a new id. Clicking an edge that already belongs to a gate opens
 * that gate's inline editor instead (`MapEditorPanel`'s own `onToggleWall` lambda) — this function
 * is only ever called for an edge [gateAt] already confirmed has no owner yet.
 */
private fun addGateEdge(gates: List<GatePlacement>, pos: GridPos, side: Side): List<GatePlacement> {
    val edge = WallEdge(pos, side)
    val adjacent = gates.firstOrNull { g -> g.edges.any { e -> e.side == side && isAdjacentAlongSide(e.pos, pos, side) } }
    return if (adjacent != null) {
        gates.map { if (it.id == adjacent.id) it.copy(edges = it.edges + edge) else it }
    } else {
        gates + GatePlacement(id = GateId(java.util.UUID.randomUUID().toString()), edges = listOf(edge))
    }
}

/**
 * docs/34-wall-hatch-osr-configurable-params.md: every [WallHatchOsrParams] knob, editable — none
 * of this applies live (see the Regenerate button just above it in the layout); changing a value
 * here only takes effect the next time that button (or Save) actually re-runs the generator.
 */
@Composable
private fun OsrHatchParamsEditor(params: WallHatchOsrParams, onChange: (WallHatchOsrParams) -> Unit) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        InkLabel("OSR HATCH PARAMETERS")
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("sub-cells/tile", modifier = Modifier.padding(end = 4.dp))
            InkStepper(params.subcellsPerTile, min = 2, onValueChange = { onChange(params.copy(subcellsPerTile = it)) })
            InkLabel("fade distance", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(params.fadeDistanceCells, min = 1, onValueChange = { onChange(params.copy(fadeDistanceCells = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("line length", modifier = Modifier.padding(end = 4.dp))
            InkStepper(params.minLineLengthSubcells, min = 1, onValueChange = { onChange(params.copy(minLineLengthSubcells = it)) })
            InkLabel("to", modifier = Modifier.padding(horizontal = 4.dp))
            InkStepper(params.maxLineLengthSubcells, min = params.minLineLengthSubcells, onValueChange = { onChange(params.copy(maxLineLengthSubcells = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("group size", modifier = Modifier.padding(end = 4.dp))
            InkStepper(params.minGroupSize, min = 1, onValueChange = { onChange(params.copy(minGroupSize = it)) })
            InkLabel("to", modifier = Modifier.padding(horizontal = 4.dp))
            InkStepper(params.maxGroupSize, min = params.minGroupSize, onValueChange = { onChange(params.copy(maxGroupSize = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("angle region", modifier = Modifier.padding(end = 4.dp))
            InkStepper(params.angleRegionSubcells, min = 1, onValueChange = { onChange(params.copy(angleRegionSubcells = it)) })
            InkLabel("angle wobble °", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            FloatField(params.angleJitterDegrees, onChange = { onChange(params.copy(angleJitterDegrees = it.coerceAtLeast(0f))) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("coverage (0-1)", modifier = Modifier.padding(end = 4.dp))
            FloatField(params.targetCoverage, onChange = { onChange(params.copy(targetCoverage = it.coerceIn(0f, 1f))) })
            InkLabel("line width", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            FloatField(params.lineWidthFraction, onChange = { onChange(params.copy(lineWidthFraction = it.coerceAtLeast(0.005f))) })
        }
    }
}

/**
 * A [Float]-backed sibling of [EffectTemplateEditor.kt]'s `IntField` — same "local text buffer, only
 * propagate a value that actually parses" technique. docs/CLEANUP.md #2: shared across the whole
 * module (ModifierEditor.kt used to carry its own identical private copy, only the width/padding
 * differed — [modifier] now covers that instead of forking the logic).
 */
@Composable
internal fun FloatField(value: Float, modifier: Modifier = Modifier.width(56.dp), onChange: (Float) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    InkTextField(text, onValueChange = { text = it; it.toFloatOrNull()?.let(onChange) }, modifier = modifier)
}

/** doc16's Map editor: terrain, edge walls, spawn zones, floor texture, and prop placement. */
@Composable
fun MapEditorPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    var selectedId by remember { mutableStateOf(catalog.maps.keys.firstOrNull()) }
    var tool by remember { mutableStateOf<PaintTool>(PaintTool.Terrain(TileType.Wall)) }
    var newWidth by remember { mutableStateOf("10") }
    var newHeight by remember { mutableStateOf("10") }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(modifier = Modifier.width(220.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
            InkLabel("MAPS")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(catalog.maps.values.toList()) { map ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = map.id }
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
                    val w = newWidth.toIntOrNull()?.coerceIn(1, 60) ?: return@InkButton
                    val h = newHeight.toIntOrNull()?.coerceIn(1, 60) ?: return@InkButton
                    var n = catalog.maps.size + 1
                    while (MapId("map$n") in catalog.maps) n++
                    val id = MapId("map$n")
                    onCatalogChange(catalog.copy(maps = catalog.maps + (id to BattleMapDef(id = id, name = "New Map $n", width = w, height = h, wallEdges = borderWallEdges(w, h)))))
                    selectedId = id
                },
            )
        }

        val map = selectedId?.let { catalog.maps[it] }
        if (map == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                KText("No map selected.", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
            return
        }
        fun updateMap(update: (BattleMapDef) -> BattleMapDef) {
            onCatalogChange(catalog.copy(maps = catalog.maps + (map.id to update(map))))
        }
        // docs/36-map-triggers.md: which trigger's inline effect editor is open, if any — keyed on
        // map.id so switching maps doesn't leave a stale popup pointing at another map's trigger.
        var editingTriggerId by remember(map.id) { mutableStateOf<TriggerId?>(null) }
        // docs/48-gates-and-wander-ai.md: same shape, for the Gate tool's inline editor.
        var editingGateId by remember(map.id) { mutableStateOf<GateId?>(null) }
        // docs/51-props-catalog-and-placement.md: same shape, keyed on a placement's anchor `at`
        // (stable for the life of one placement, unlike an index into `map.props`).
        var editingPropAt by remember(map.id) { mutableStateOf<GridPos?>(null) }
        // docs/52-organic-decoration-placement.md: which decoration is selected, if any — set by
        // MapCanvas's own gesture block (tap-to-select, or right after placing a fresh one).
        var selectedDecorationId by remember(map.id) { mutableStateOf<DecorationId?>(null) }

        // docs: on an ultrawide monitor, a tall stack of full-width palette rows above a small
        // centered canvas wastes exactly the dimension (width) there's plenty of and eats exactly
        // the one (height) the canvas actually needs — a narrow scrollable column beside the canvas
        // instead, same restructuring as OverworldMapPanel's own. MapCanvas below still gets a real,
        // fully-sized Box of its own (via weight(1f)) rather than a reduced one squeezed below
        // rows — that symmetric Row split is what the original "palette overlays on top instead of
        // pushing the canvas down" fix (see below) was actually protecting against, not the general
        // shape of splitting space with a sibling.
        Row(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Column(
                modifier = Modifier
                    .width(300.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(end = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkLabel("NAME", modifier = Modifier.padding(end = 8.dp))
                    InkTextField(map.name, onValueChange = { updateMap { m -> m.copy(name = it) } }, modifier = Modifier.width(220.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    InkLabel("FLOOR TEXTURE")
                    InkSelect(
                        selected = map.floorTexture,
                        options = listOf(null) + AssetManifest.floorTextures.map { it.id },
                        label = { it ?: "Plain parchment" },
                        onSelect = { id -> updateMap { it.copy(floorTexture = id) } },
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                InkButton(
                    "Remove Map",
                    modifier = Modifier.padding(top = 4.dp),
                    onClick = {
                        onCatalogChange(catalog.copy(maps = catalog.maps - map.id))
                        selectedId = catalog.maps.keys.firstOrNull { it != map.id }
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    InkLabel("WALL TEXTURE")
                    // docs/32-wall-hatch-osr-style.md: Hatch draws live (drawWallHatch, shared with
                    // :ui) — no sprite/manifest id to pick. BattleMapDef.wallStyle defaults to Hatch,
                    // matching floorTexture's "auto-applied, overridable" precedent. Osr is different
                    // (docs/33): it renders pre-baked geometry, not a live computation — see the
                    // Regenerate button below.
                    InkSelect(
                        selected = map.wallStyle,
                        options = WallStyle.entries,
                        label = {
                            when (it) {
                                WallStyle.Flat -> "Plain (flat fill)"
                                WallStyle.Hatch -> "Hatched"
                                WallStyle.Osr -> "Hatched (OSR)"
                                WallStyle.Background -> "Background image"
                            }
                        },
                        onSelect = { style -> updateMap { it.copy(wallStyle = style) } },
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                if (map.wallStyle == WallStyle.Osr) {
                    // docs/33-wall-hatch-osr-packing.md: painting walls never auto-regenerates —
                    // this button (or Save, for a map that has no bake yet at all) is the only
                    // trigger. A fresh random seed each click is the whole point: "don't like this
                    // roll, try another."
                    InkButton(
                        "Regenerate Hatch",
                        modifier = Modifier.padding(top = 4.dp),
                        onClick = {
                            val tiles = expandTerrainRuns(map.terrain)
                            val seed = Random.nextLong()
                            val lines = generateWallHatchOsr(
                                isWall = { (tiles[it] ?: TileType.Floor) == TileType.Wall },
                                cols = 0 until map.width,
                                rows = 0 until map.height,
                                seed = seed,
                                params = map.wallHatchOsrParams,
                            )
                            updateMap { it.copy(wallHatchOsr = lines, wallHatchOsrSeed = seed) }
                        },
                    )
                }
                if (map.wallStyle == WallStyle.Background) {
                    // docs/35-wall-background-punch-through.md: how far past the map's own edge
                    // the tiled background still extends before stopping — resolved: bounded to
                    // the map + a margin, not the whole pannable viewport.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        InkLabel("margin (tiles)", modifier = Modifier.padding(end = 4.dp))
                        InkStepper(map.backgroundMarginTiles, min = 0, onValueChange = { updateMap { m -> m.copy(backgroundMarginTiles = it) } })
                    }
                }
                if (map.wallStyle == WallStyle.Osr) {
                    OsrHatchParamsEditor(
                        params = map.wallHatchOsrParams,
                        onChange = { params -> updateMap { it.copy(wallHatchOsrParams = params) } },
                    )
                }
                InkLabel("TERRAIN", modifier = Modifier.padding(top = 8.dp))
                Row {
                    listOf(TileType.Floor, TileType.Wall, TileType.Difficult, TileType.Hazard, TileType.Chasm, TileType.InvisibleWall).forEach { t ->
                        TerrainToolSwatch(t, selected = (tool as? PaintTool.Terrain)?.tile == t, onClick = { tool = PaintTool.Terrain(t) })
                    }
                    WallToolSwatch(selected = tool == PaintTool.Wall, onClick = { tool = PaintTool.Wall })
                    GateToolSwatch(selected = tool == PaintTool.Gate, onClick = { tool = PaintTool.Gate })
                }
                InkLabel("SPAWN ZONE", modifier = Modifier.padding(top = 8.dp))
                Row {
                    SpawnToolSwatch(null, selected = tool.let { it is PaintTool.Spawn && it.role == null }, onClick = { tool = PaintTool.Spawn(null) })
                    SpawnRole.entries.forEach { role ->
                        SpawnToolSwatch(role, selected = (tool as? PaintTool.Spawn)?.role == role, onClick = { tool = PaintTool.Spawn(role) })
                    }
                }
                InkLabel("TRIGGERS", modifier = Modifier.padding(top = 8.dp))
                Row {
                    TriggerToolSwatch(selected = tool == PaintTool.Trigger, onClick = { tool = PaintTool.Trigger })
                }
                // docs/63-hazard-tiles.md: picking a hazard here immediately activates the paint
                // tool with it — same "the picker itself doubles as the tool selector" shape
                // OverworldMapPanel's TEXTURE/MARKER ZONES pickers already established.
                InkLabel("HAZARDS (one per tile — painting replaces whatever hazard was already there)", modifier = Modifier.padding(top = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HazardSelect((tool as? PaintTool.Hazard)?.hazardId, catalog) { tool = PaintTool.Hazard(it) }
                }
                // docs/51-props-catalog-and-placement.md: picks from Catalog.props (real content,
                // editable in the Props tab) instead of the raw manifest list directly — the sprite
                // thumbnail still resolves through AssetManifest.prop(propDef.id.raw), unchanged.
                InkLabel("PROPS", modifier = Modifier.padding(top = 8.dp))
                val currentDef = (tool as? PaintTool.Prop)?.propDef
                val propOptions = remember(catalog.props) { catalog.props.values.sortedBy { it.id.raw } }
                fun spriteOf(def: PropDef): ManifestAsset? = AssetManifest.prop(def.id.raw)
                PropPicker(
                    props = propOptions,
                    selected = currentDef,
                    onSelect = { def -> tool = PaintTool.Prop(def) },
                    modifier = Modifier.fillMaxWidth(),
                    eraseLabel = "Erase",
                )
                if (currentDef != null) {
                    val asset = spriteOf(currentDef)
                    val bmp = asset?.let { remember(it.file) { SpriteLoader.load(PROPS_DIR + it.file) } }
                    if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(top = 4.dp))
                }
                // docs/52-organic-decoration-placement.md: same PropDef pool as PROPS above, but
                // placed free-floating (no grid snap) via MapCanvas's own dedicated gesture block —
                // tap empty space to place, tap/drag an existing one to select/move/rotate.
                InkLabel("DECORATIONS (free placement, no grid snap)", modifier = Modifier.padding(top = 8.dp))
                val decoOptions = remember(catalog.props) { catalog.props.values.sortedBy { it.id.raw } }
                val currentDecoDef = (tool as? PaintTool.Decoration)?.propDef ?: decoOptions.firstOrNull()
                PropPicker(
                    props = decoOptions,
                    selected = currentDecoDef,
                    onSelect = { def -> if (def != null) tool = PaintTool.Decoration(def) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.padding(top = 4.dp)) {
                    InkButton(
                        "Decoration tool",
                        emphasized = tool is PaintTool.Decoration,
                        onClick = { tool = PaintTool.Decoration((tool as? PaintTool.Decoration)?.propDef ?: decoOptions.firstOrNull()) },
                    )
                    // A click on the canvas only ever selects/edits an existing decoration now
                    // (see MapCanvas's own gesture block) — this is the one place a NEW one gets
                    // created, dropped at the map's center already selected, ready to drag wherever
                    // it actually belongs.
                    InkButton(
                        "+ Add",
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = {
                            val def = currentDecoDef ?: return@InkButton
                            val fresh = DecorationPlacement(id = DecorationId(java.util.UUID.randomUUID().toString()), prop = def.id, x = map.width / 2f, y = map.height / 2f)
                            updateMap { it.copy(decorations = it.decorations + fresh) }
                            selectedDecorationId = fresh.id
                            tool = PaintTool.Decoration(def)
                        },
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // docs: MapCanvas fills this whole pane (the entire Box passed to it above) so its
                // click hit-box matches where it's actually drawn — Compose doesn't clip a Canvas's
                // draw to its layout bounds, so a panned/zoomed map drawn past a too-small box used to
                // bleed into space that looked clickable but wasn't. This Box is real, fully-sized
                // space (via the Row's weight(1f) above), not a reduced one squeezed below palette rows.
                MapCanvas(
                    map = map,
                    catalog = catalog,
                    tool = tool,
                    onPaintCell = { pos ->
                        if (tool == PaintTool.Trigger) {
                            // docs/36-map-triggers.md: click an existing trigger cell to open its
                            // editor; click an empty cell to place a fresh one (id generated once,
                            // here — never author-typed) and open it immediately.
                            val existing = map.triggers.firstOrNull { it.at == pos }
                            if (existing != null) {
                                editingTriggerId = existing.id
                            } else {
                                val fresh = TriggerPlacement(id = TriggerId(java.util.UUID.randomUUID().toString()), at = pos)
                                updateMap { it.copy(triggers = it.triggers + fresh) }
                                editingTriggerId = fresh.id
                            }
                        } else if (tool.let { it is PaintTool.Prop }) {
                            // docs/51-props-catalog-and-placement.md: Erase mode always removes whatever
                            // covers this cell; otherwise an already-placed footprint opens its editor,
                            // an empty cell places a fresh instance of the tool's selected PropDef.
                            val propTool = tool as PaintTool.Prop
                            val existing = propAt(map.props, catalog, pos)
                            val def = propTool.propDef
                            if (def == null) {
                                if (existing != null) updateMap { it.copy(props = it.props.filterNot { p -> p.at == existing.at }) }
                            } else if (existing != null) {
                                editingPropAt = existing.at
                            } else {
                                updateMap { it.copy(props = it.props + PropPlacement(def.id, pos, PropLayer.Object)) }
                            }
                        } else {
                            updateMap { paintCell(it, pos, tool) }
                        }
                    },
                    onToggleWall = { pos, side ->
                        if (tool == PaintTool.Gate) {
                            // docs/48-gates-and-wander-ai.md: an edge already owned by a gate opens
                            // that gate's editor; an unclaimed edge extends an adjacent gate or starts
                            // a fresh one — mirrors PaintTool.Trigger's "click existing = edit" pattern.
                            val existing = gateAt(map.gates, pos, side)
                            if (existing != null) {
                                editingGateId = existing.id
                            } else {
                                updateMap { it.copy(gates = addGateEdge(it.gates, pos, side)) }
                            }
                        } else {
                            updateMap { it.copy(wallEdges = toggleWallEdge(it.wallEdges, pos, side)) }
                        }
                    },
                    editingTriggerId = editingTriggerId,
                    editingGateId = editingGateId,
                    selectedDecorationId = selectedDecorationId,
                    onSelectDecoration = { selectedDecorationId = it },
                    onDecorationsChange = { updated -> updateMap { it.copy(decorations = updated) } },
                )
                val editing = map.triggers.firstOrNull { it.id == editingTriggerId }
                if (editing != null) {
                    TriggerEditorPanel(
                        trigger = editing,
                        catalog = catalog,
                        gateIds = map.gates.map { it.id },
                        onChange = { updated -> updateMap { m -> m.copy(triggers = m.triggers.map { if (it.id == updated.id) updated else it }) } },
                        onDelete = {
                            updateMap { m -> m.copy(triggers = m.triggers.filterNot { it.id == editing.id }) }
                            editingTriggerId = null
                        },
                        onClose = { editingTriggerId = null },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
                val editingGate = map.gates.firstOrNull { it.id == editingGateId }
                if (editingGate != null) {
                    GateEditorPanel(
                        gate = editingGate,
                        triggerIds = map.triggers.map { it.id },
                        onChange = { updated -> updateMap { m -> m.copy(gates = m.gates.map { if (it.id == updated.id) updated else it }) } },
                        onDelete = {
                            updateMap { m -> m.copy(gates = m.gates.filterNot { it.id == editingGate.id }) }
                            editingGateId = null
                        },
                        onClose = { editingGateId = null },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
                val editingProp = editingPropAt?.let { at -> map.props.firstOrNull { it.at == at } }
                if (editingProp != null) {
                    PropInstanceEditorPanel(
                        placement = editingProp,
                        propDef = catalog.props[editingProp.prop],
                        onChange = { updated -> updateMap { m -> m.copy(props = m.props.map { if (it.at == editingProp.at) updated else it }) } },
                        onDelete = {
                            updateMap { m -> m.copy(props = m.props.filterNot { it.at == editingProp.at }) }
                            editingPropAt = null
                        },
                        onClose = { editingPropAt = null },
                        modifier = Modifier.align(Alignment.CenterEnd),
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
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
    }
}
