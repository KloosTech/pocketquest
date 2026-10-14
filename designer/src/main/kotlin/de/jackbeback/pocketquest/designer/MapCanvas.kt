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


// docs/CLEANUP.md #2: split out of MapEditorPanel.kt — the canvas itself (camera/zoom/pan,
// terrain/wall/spawn/prop/decoration rendering, hover tooltip) plus every draw helper and
// screen<->world geometry function it alone needs. worldToScreen/screenToWorld/MIN_ZOOM/
// MAX_ZOOM/decorationCenterScreen/rotateHandleScreen/the DECORATION_HIT_RADIUS_PX family stay
// internal (not private) — OverworldMapPanel.kt reuses them verbatim rather than redefining
// them, same reasoning its own doc comment already gives.

/** Which of a cell's 4 edges a click lands nearest to — the square split into 4 triangles by its diagonals, standard directional-pad technique. [relX]/[relY] are the click position within the cell, each in [0,1). */
private fun nearestSide(relX: Float, relY: Float): Side = when {
    relY < relX && relY < 1f - relX -> Side.North
    relY > relX && relY > 1f - relX -> Side.South
    relX < relY && relX < 1f - relY -> Side.West
    else -> Side.East
}

/**
 * doc16's "Highlight styling": shape/pattern carries the meaning, colour is secondary (parchment +
 * ink + roughly 1-in-12 players with a colour vision deficiency). Wall = solid ink fill, Difficult
 * = sparse 135° hatch, Hazard = 45° hatch in the danger colour — three different angles/fills, not
 * three different flat colours.
 */
/** A sub-region of a floor-texture sheet to stamp into one cell — picked once per cell so neighbouring tiles get visually varied swatches from the same sheet. */
internal data class FloorPatch(val sheet: ImageBitmap, val srcOffset: IntOffset, val srcSize: IntSize)

/** The Wall branch here is only ever reached for the small toolbar swatch icon and for a map with `wallStyle == WallStyle.Flat` — the main canvas draws Wall cells via the shared procedural [drawWallHatch]/[drawWallHatchOsr] instead, called separately before this loop runs (see [MapCanvas]). */
internal fun DrawScope.drawTerrainCell(tile: TileType, rect: Rect, floorPatch: FloorPatch?) {
    when {
        tile == TileType.Wall -> drawRect(INK, rect.topLeft, rect.size)
        tile == TileType.Difficult -> {
            drawFloor(rect, floorPatch)
            drawHatch(rect, angleDegrees = 135f, spacing = rect.width / 4f, color = INK_FAINT)
        }
        // docs/54: an author-only marker — a faint cross-hatch (both diagonals, distinct from
        // Difficult's single 135° and Hazard/Chasm's single 45° danger-coloured one) — :ui never
        // renders this at all, it draws plain floor for every non-Wall tile regardless of type.
        tile == TileType.InvisibleWall -> {
            drawFloor(rect, floorPatch)
            drawHatch(rect, angleDegrees = 45f, spacing = rect.width / 3f, color = INK_FAINT)
            drawHatch(rect, angleDegrees = 135f, spacing = rect.width / 3f, color = INK_FAINT)
        }
        tile.hazard -> {
            drawFloor(rect, floorPatch)
            drawHatch(rect, angleDegrees = 45f, spacing = rect.width / 4f, color = DANGER)
        }
        else -> drawFloor(rect, floorPatch)
    }
}

private fun DrawScope.drawFloor(rect: Rect, floorPatch: FloorPatch?) {
    if (floorPatch != null) drawPatch(rect, floorPatch) else drawRect(PAPER, rect.topLeft, rect.size)
}

private fun DrawScope.drawPatch(rect: Rect, patch: FloorPatch) {
    drawImage(
        patch.sheet,
        srcOffset = patch.srcOffset,
        srcSize = patch.srcSize,
        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
        dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
    )
}

private fun DrawScope.drawHatch(rect: Rect, angleDegrees: Float, spacing: Float, color: Color) {
    clipRect(rect.left, rect.top, rect.right, rect.bottom) {
        rotate(angleDegrees, pivot = rect.center) {
            val reach = rect.width + rect.height
            var x = rect.center.x - reach
            while (x < rect.center.x + reach) {
                drawLine(color, Offset(x, rect.center.y - reach), Offset(x, rect.center.y + reach), strokeWidth = 1.5f)
                x += spacing
            }
        }
    }
}

/** The screen-space segment a [WallEdge] occupies, given cell (col,row) spans [col*TILE_PX .. (col+1)*TILE_PX] x [row*TILE_PX .. (row+1)*TILE_PX]. */
private fun wallSegment(edge: WallEdge): Pair<Offset, Offset> {
    val x0 = edge.pos.col * TILE_PX
    val y0 = edge.pos.row * TILE_PX
    return when (edge.side) {
        Side.North -> Offset(x0, y0) to Offset(x0 + TILE_PX, y0)
        Side.South -> Offset(x0, y0 + TILE_PX) to Offset(x0 + TILE_PX, y0 + TILE_PX)
        Side.East -> Offset(x0 + TILE_PX, y0) to Offset(x0 + TILE_PX, y0 + TILE_PX)
        Side.West -> Offset(x0, y0) to Offset(x0, y0 + TILE_PX)
    }
}

/** Same band-on-the-edge technique `:ui`'s `drawGateSprite` uses — a screen-space line segment stretched into an image band, oriented by the edge's own [side]. */
private fun DrawScope.drawGateEdgeSprite(bitmap: ImageBitmap, screenA: Offset, screenB: Offset, side: Side, zoom: Float) {
    val length = (screenB - screenA).getDistance()
    val thickness = TILE_PX * zoom * 0.3f
    val center = (screenA + screenB) / 2f
    val horizontal = side == Side.North || side == Side.South
    val dstSize = if (horizontal) IntSize(length.roundToInt(), thickness.roundToInt()) else IntSize(thickness.roundToInt(), length.roundToInt())
    val dstOffset = IntOffset((center.x - dstSize.width / 2f).roundToInt(), (center.y - dstSize.height / 2f).roundToInt())
    drawImage(bitmap, dstOffset = dstOffset, dstSize = dstSize)
}

/** A fresh map starts fully enclosed — a `WallEdge` running the whole way around the outside, so the
 * hatch/background rendering has a boundary line to meet from the very first tile painted, instead of
 * floor bleeding straight into the margin until the author remembers to wall it off by hand. */
internal fun borderWallEdges(width: Int, height: Int): List<WallEdge> {
    val edges = mutableListOf<WallEdge>()
    for (col in 0 until width) {
        edges += WallEdge(GridPos(col, 0), Side.North)
        edges += WallEdge(GridPos(col, height - 1), Side.South)
    }
    for (row in 0 until height) {
        edges += WallEdge(GridPos(0, row), Side.West)
        edges += WallEdge(GridPos(width - 1, row), Side.East)
    }
    return edges
}

private fun GridPos.neighbor(side: Side): GridPos = when (side) {
    Side.North -> copy(row = row - 1)
    Side.South -> copy(row = row + 1)
    Side.East -> copy(col = col + 1)
    Side.West -> copy(col = col - 1)
}

/**
 * Derived, not authored: every side of a whole-tile [TileType.Wall] cell that borders a non-Wall
 * cell *within the map* gets a solid outline — this is what makes a painted Wall mass in the
 * reference screenshot read as one solid building with a clean border, without the author separately
 * placing a `WallEdge` (the "Wall (edge)" tool's thin room-divider) around every hatch region by
 * hand. Manually placed `WallEdge`s (interior thin dividers between two Floor cells) are unrelated
 * and still drawn separately from `map.wallEdges` — this never reads or writes that list, except
 * indirectly: a side facing off the map is never outlined here, since every new map is already
 * seeded with a `WallEdge` border (see "+ Create" below) that draws that boundary line on its own —
 * outlining it a second time here doubled the line and broke the seamless hatch-to-margin transition
 * at the map's edge.
 */
private fun wallOutlineSegments(tiles: Map<GridPos, TileType>, width: Int, height: Int): List<Pair<Offset, Offset>> {
    val segments = mutableListOf<Pair<Offset, Offset>>()
    for (col in 0 until width) {
        for (row in 0 until height) {
            val pos = GridPos(col, row)
            if ((tiles[pos] ?: TileType.Floor) != TileType.Wall) continue
            for (side in Side.entries) {
                val neighbor = pos.neighbor(side)
                if (neighbor.col !in 0 until width || neighbor.row !in 0 until height) continue
                if ((tiles[neighbor] ?: TileType.Floor) != TileType.Wall) {
                    segments += wallSegment(WallEdge(pos, side))
                }
            }
        }
    }
    return segments
}

/**
 * doc16: enemies are ink tokens in the map's own style — "circular, black on parchment", an inner
 * ring for elite and two for boss — not sprites (there are no monster sprites in the pack). Party
 * is the one exception (doc19): it gets the real character sprite, since the party is the only
 * thing that's "really there".
 */
internal fun DrawScope.drawSpawnToken(role: SpawnRole, center: Offset, radius: Float, partySprite: ImageBitmap?) {
    when (role) {
        SpawnRole.Party -> if (partySprite != null) {
            // doc16: character sheets are 4-frame walk cycles stacked vertically (64x256 = four 64x64
            // frames) — the whole sheet squashed into one square was the "weird pattern" bug. Crop the
            // first (idle) frame only: a square of side = sheet width.
            val frame = partySprite.width
            val d = (radius * 2.2f).roundToInt()
            drawImage(
                partySprite,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(frame, frame),
                dstOffset = IntOffset((center.x - d / 2f).roundToInt(), (center.y - d / 2f).roundToInt()),
                dstSize = IntSize(d, d),
            )
        } else {
            drawCircle(Color(0xFF2196F3), radius, center, style = Stroke(2f))
        }
        SpawnRole.Enemy -> drawCircle(INK, radius, center, style = Stroke(2f))
        SpawnRole.Elite -> {
            drawCircle(INK, radius, center, style = Stroke(2f))
            drawCircle(INK, radius * 0.55f, center, style = Stroke(1.5f))
        }
        SpawnRole.Boss -> {
            drawCircle(INK, radius, center, style = Stroke(2.5f))
            drawCircle(INK, radius * 0.68f, center, style = Stroke(1.5f))
            drawCircle(INK, radius * 0.36f, center, style = Stroke(1.5f))
        }
        SpawnRole.Objective -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius)
                lineTo(center.x + radius, center.y)
                lineTo(center.x, center.y + radius)
                lineTo(center.x - radius, center.y)
                close()
            }
            drawPath(path, color = Color(0xFFF9A825), style = Stroke(2f))
        }
        // docs/37-lootable-containers.md: a filled square, not a circle/diamond — a distinct shape
        // per doc16's own "shape/pattern carries the meaning, colour is secondary" rule — color-coded
        // by rarity only as a secondary cue.
        SpawnRole.LootCommon -> drawLootSquare(center, radius, Color(0xFF9E9E9E))
        SpawnRole.LootRare -> drawLootSquare(center, radius, Color(0xFF1976D2))
        SpawnRole.LootEpic -> drawLootSquare(center, radius, Color(0xFF7B1FA2))
        SpawnRole.LootLegendary -> drawLootSquare(center, radius, Color(0xFFFF8F00))
    }
}

private fun DrawScope.drawLootSquare(center: Offset, radius: Float, color: Color) {
    val side = radius * 1.3f
    val topLeft = Offset(center.x - side / 2f, center.y - side / 2f)
    drawRect(color.copy(alpha = 0.25f), topLeft, Size(side, side))
    drawRect(color, topLeft, Size(side, side), style = Stroke(2f))
}

/** docs/36-map-triggers.md: a small ink star glyph, distinct from a Spawn zone's colored token and a Prop's sprite. */
internal fun DrawScope.drawTriggerGlyph(center: Offset, radius: Float, color: Color = INK) {
    val outer = 5
    val path = Path()
    for (i in 0 until outer * 2) {
        val r = if (i % 2 == 0) radius else radius * 0.4f
        val angle = (PI / outer * i - PI / 2).toFloat()
        val point = Offset(center.x + r * cos(angle), center.y + r * sin(angle))
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    path.close()
    drawPath(path, color, style = Stroke(2f))
}

/** docs/52-organic-decoration-placement.md: screen-pixel hit radius for tapping/dragging an already-placed decoration — independent of zoom, so it stays easy to grab whether zoomed in or out. */
/** Bumped from 20 to 40 alongside removing click-to-place — the whole point of a click now is "find and edit the decoration I meant," so being generous here matters more than it did when a near-miss just fell back to placing a new one harmlessly. */
internal const val DECORATION_HIT_RADIUS_PX = 40f
internal const val ROTATE_HANDLE_DISTANCE_PX = 48f
internal const val ROTATE_HANDLE_HIT_RADIUS_PX = 22f
internal const val ROTATE_HANDLE_DRAWN_RADIUS_PX = 11f

internal fun decorationCenterScreen(d: DecorationPlacement, camera: Offset, zoom: Float): Offset =
    worldToScreen(Offset(d.x * TILE_PX, d.y * TILE_PX), camera, zoom)

internal fun rotateHandleScreen(d: DecorationPlacement, center: Offset): Offset {
    val rad = d.rotationDegrees * PI.toFloat() / 180f
    return Offset(center.x + ROTATE_HANDLE_DISTANCE_PX * cos(rad), center.y + ROTATE_HANDLE_DISTANCE_PX * sin(rad))
}

internal const val MIN_ZOOM = 0.4f
internal const val MAX_ZOOM = 4f

/** docs/63-hazard-tiles.md: [HazardDef.tintColor]'s fallback — a hazard authored with no explicit tint still reads as visibly dangerous. `:ui`'s Board (a separate module/gradle target) defines an identical value independently, same "small constant, not worth cross-module plumbing" call as `:designer`'s own `ManifestAsset` vs. `:ui`'s `GameAssetManifest.ManifestAsset`. */
internal const val DEFAULT_HAZARD_TINT = 0xFFFF6F3C.toInt()

/** Same camera/zoom transform as :ui's Board (docs/15-battle-ui.md "pan + zoom") — world-space tile coordinates converted to on-screen pixels, so every draw call and every hit-test goes through the same two functions. */
internal fun worldToScreen(world: Offset, camera: Offset, zoom: Float): Offset = (world - camera) * zoom

internal fun screenToWorld(screen: Offset, camera: Offset, zoom: Float): Offset = screen / zoom + camera

/**
 * The map used to render at a fixed size exactly matching its tile dimensions — fine for an 8x8
 * room, useless once maps grow ("the map is too small"). This now fills whatever space the caller
 * gives it and pans/zooms like the real battle board: scroll wheel to zoom, drag to pan. A click
 * still resolves to a grid cell/edge the same way, just through [screenToWorld] first.
 */
@Composable
internal fun MapCanvas(
    map: BattleMapDef,
    catalog: Catalog,
    tool: PaintTool,
    onPaintCell: (GridPos) -> Unit,
    onToggleWall: (GridPos, Side) -> Unit,
    editingTriggerId: TriggerId? = null,
    editingGateId: GateId? = null,
    selectedDecorationId: DecorationId? = null,
    onSelectDecoration: (DecorationId?) -> Unit = {},
    onDecorationsChange: (List<DecorationPlacement>) -> Unit = {},
) {
    // docs/52-organic-decoration-placement.md: the decoration drag/rotate pointerInput block below
    // is keyed on (map.id, tool) only (see its own comment for why) — it can stay running across
    // many separate gestures without ever restarting. A plain closure over `map`/the callback
    // params would freeze them at whatever recomposition the block last (re)launched from, so an
    // edit made through DecorationEditorPanel's side panel BETWEEN two drags (e.g. a scale change)
    // would get silently reverted the next time this block reads its stale `map` and calls its
    // stale `onDecorationsChange` — found live ("don't reset scale when positioning again").
    // rememberUpdatedState is the standard fix: always read/call the LATEST value without
    // restarting (and so aborting) an in-flight gesture.
    val currentMap = rememberUpdatedState(map)
    val currentSelectedDecorationId = rememberUpdatedState(selectedDecorationId)
    val currentOnDecorationsChange = rememberUpdatedState(onDecorationsChange)
    val currentOnSelectDecoration = rememberUpdatedState(onSelectDecoration)
    val tiles = remember(map.terrain) { expandTerrainRuns(map.terrain) }
    val spawns = remember(map.spawns) { map.spawns.flatMap { zone -> zone.tiles.map { it to zone.role } }.toMap() }
    val partySprite = remember { SpriteLoader.load(PARTY_SPRITE_PATH) }
    val floorSwatch = remember(map.floorTexture) {
        val meta = map.floorTexture?.let { AssetManifest.floorTexture(it) } ?: return@remember null
        val sheet = SpriteLoader.load(PROPS_DIR + meta.file) ?: return@remember null
        sheet to (meta.tilesW ?: 1)
    }
    // docs/35-wall-background-punch-through.md: only loaded when the map actually uses it, same
    // "only decode what this map needs" discipline floorSwatch above already follows.
    val backgroundImage = remember(map.wallStyle) {
        if (map.wallStyle != WallStyle.Background) return@remember null
        val meta = AssetManifest.prop(BACKGROUND_ASSET_ID) ?: return@remember null
        SpriteLoader.load(PROPS_DIR + meta.file)
    }
    var camera by remember(map.id) { mutableStateOf(Offset(-CANVAS_PADDING, -CANVAS_PADDING)) }
    var zoom by remember(map.id) { mutableStateOf(1f) }
    var lastPressPos by remember { mutableStateOf(Offset.Zero) }
    var hoverPos by remember { mutableStateOf<Offset?>(null) }

    fun hoveredCell(screen: Offset): Pair<GridPos, Offset>? {
        val world = screenToWorld(screen, camera, zoom)
        val col = (world.x / TILE_PX).toInt()
        val row = (world.y / TILE_PX).toInt()
        if (col !in 0 until map.width || row !in 0 until map.height) return null
        val relX = (world.x - col * TILE_PX) / TILE_PX
        val relY = (world.y - row * TILE_PX) / TILE_PX
        return GridPos(col, row) to Offset(relX, relY)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Same proven pattern as :ui's Board Canvas: detectTapGestures never fired reliably in
                // this dev environment, a plain clickable + a raw down-position tracker does.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        lastPressPos = down.position
                    }
                }
                // Same gesture detector :ui's Board panning uses (detectTransformGestures, not
                // detectDragGestures — the latter stopped recognizing drags here). Zoom stays solely
                // the scroll-wheel handler below; this only ever applies pan.
                //
                // Keyed on map.id, not Unit: a pointerInput block only restarts when its key changes,
                // so a Unit key keeps running the FIRST map's coroutine forever — its closure captured
                // that map's `camera`/`zoom` MutableState instances (remember(map.id) makes a new pair
                // per map), so dragging after switching maps kept mutating the original map's
                // (now-invisible) camera instead of the one on screen. This is exactly the bug: "drag
                // works on the first map, not after switching."
                .pointerInput(map.id) {
                    detectTransformGestures { _, pan, _, _ ->
                        camera -= pan / zoom
                    }
                }
                .onPointerEvent(PointerEventType.Move) { event -> hoverPos = event.changes.first().position }
                .onPointerEvent(PointerEventType.Exit) { hoverPos = null }
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: return@onPointerEvent
                    val factor = if (scrollY < 0f) 1.1f else 1f / 1.1f
                    zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                }
                // docs/52-organic-decoration-placement.md: entirely gated on the Decoration tool
                // being active — every other tool's gesture behavior above is completely
                // unaffected. Keyed on (map.id, tool) only, deliberately NOT on `map.decorations` —
                // keying on the list this block itself mutates every drag-frame would restart (and
                // so abort) the gesture on its own first move.
                .pointerInput(map.id, tool) {
                    if (tool !is PaintTool.Decoration) return@pointerInput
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

                        // docs/52-organic-decoration-placement.md amendment: a plain click never
                        // places a new decoration anymore — found live ("hard to edit again"), a
                        // near-miss click on an existing one silently stacked a fresh one on top
                        // instead of opening its editor. Placement moved to an explicit "+ Add"
                        // button (MapEditorPanel's DECORATIONS row) instead. Empty space is left
                        // completely unconsumed here, so panning is unaffected.
                        if (!hitHandle && hitDecoration == null) return@awaitEachGesture

                        down.consume()
                        val targetId = if (hitHandle) selected!!.id else hitDecoration!!.id
                        // Read fresh at the START of every gesture (not cached across gestures) so a
                        // panel edit (scale, tint, flip) made since the last drag is never clobbered
                        // by this one — only x/y (or rotationDegrees) ever get overwritten below,
                        // every other field rides along from this fresh snapshot untouched.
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
                    val (pos, rel) = hoveredCell(lastPressPos) ?: return@clickable
                    if (tool == PaintTool.Wall || tool == PaintTool.Gate) {
                        onToggleWall(pos, nearestSide(rel.x, rel.y))
                    } else {
                        onPaintCell(pos)
                    }
                },
        ) {
            fun toScreen(world: Offset) = worldToScreen(world, camera, zoom)
            val screenTile = TILE_PX * zoom

            // docs/35-wall-background-punch-through.md: drawn first, under everything — floor
            // cells paint opaquely over it in the very next pass, same as :ui's own Board.
            backgroundImage?.let { bg ->
                drawBackgroundImage(
                    bg, map.width, map.height, map.backgroundMarginTiles, TILE_PX, zoom,
                    screenToWorld = { screenToWorld(it, camera, zoom) },
                    toScreen = ::toScreen,
                )
            }

            // Pick a stable-but-varied swatch cell from the floor sheet using the tile's own
            // position, so neighbouring floor tiles don't all show the identical sub-image.
            fun patchAt(swatch: Pair<ImageBitmap, Int>?, col: Int, row: Int): FloorPatch? = swatch?.let { (sheet, cols) ->
                val cell = sheet.width / cols
                val sc = (col + row) % cols
                val sr = (col * 3 + row * 5) % cols
                FloorPatch(sheet, IntOffset(sc * cell, sr * cell), IntSize(cell, cell))
            }
            // Floor cells only here — Wall cells (hatch or flat fill) are drawn LAST among the
            // background layers, after grid lines, so they always paint over any grid line segment
            // that would otherwise show through them. Previously walls were drawn before the grid
            // lines, which is why the grid was visible through both hatched and solid walls.
            for (col in 0 until map.width) {
                for (row in 0 until map.height) {
                    val tile = tiles[GridPos(col, row)] ?: TileType.Floor
                    if (tile == TileType.Wall) continue
                    val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                    drawTerrainCell(tile, rect, patchAt(floorSwatch, col, row))
                }
            }
            // docs/63-hazard-tiles.md: a translucent tint over every hazard-zone tile, same ordering
            // (after floor, before shadows/grid) `:ui`'s real Board uses — an author sees the same
            // look while placing a hazard that a player will see in Playtest.
            for (zone in map.hazardZones) {
                val color = Color(catalog.hazards[zone.hazard]?.tintColor ?: DEFAULT_HAZARD_TINT)
                for (pos in zone.tiles) {
                    val rect = Rect(toScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX)), Size(screenTile, screenTile))
                    drawRect(color.copy(alpha = 0.35f), rect.topLeft, rect.size)
                }
            }
            // docs/31-wall-shadow-casting.md: same ordering as the floor fill above — before grid
            // lines, so they stay legible on top. Shared with :ui's real Board (drawWallShadows)
            // so an author sees the same shadow while placing walls that they'll see in Playtest.
            drawWallShadows(
                isWall = { (tiles[it] ?: TileType.Floor) == TileType.Wall },
                hasWallEdge = { pos, side ->
                    val d = sideDelta(side)
                    WallEdge(pos, side) in map.wallEdges ||
                        WallEdge(GridPos(pos.col + d.col, pos.row + d.row), side.opposite()) in map.wallEdges
                },
                cols = 0 until map.width,
                rows = 0 until map.height,
                tilePx = TILE_PX,
                zoom = zoom,
                ink = INK,
                toScreen = ::toScreen,
            )
            // Grid lines drawn after floor fill (not before) so a filled Floor/hazard cell never
            // paints over the line under it — was the original "grid lines missing" bug.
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
            // Walls last, so they always paint over whatever grid line just crossed that cell. A flat
            // wall (drawTerrainCell) is already an opaque INK rect, but drawWallHatch itself is ONLY
            // the sparse hand-drawn strokes — no solid backing — so grid lines were still visible in
            // the gaps between strokes even with hatch drawn last. An opaque PAPER base fill under the
            // hatch (same background tone as everywhere else) closes those gaps.
            when (map.wallStyle) {
                WallStyle.Hatch, WallStyle.Osr -> {
                    for (col in 0 until map.width) {
                        for (row in 0 until map.height) {
                            if (tiles[GridPos(col, row)] != TileType.Wall) continue
                            val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                            drawRect(PAPER, rect.topLeft, rect.size)
                        }
                    }
                    if (map.wallStyle == WallStyle.Hatch) {
                        val isWall = { pos: GridPos -> (tiles[pos] ?: TileType.Floor) == TileType.Wall }
                        drawWallHatch(isWall = isWall, cols = 0 until map.width, rows = 0 until map.height, tilePx = TILE_PX, zoom = zoom, ink = INK, toScreen = ::toScreen)
                    } else {
                        // docs/33-wall-hatch-osr-packing.md: renders the last-baked geometry only —
                        // painting doesn't regenerate it live, see the "Regenerate Hatch" button.
                        drawWallHatchOsr(lines = map.wallHatchOsr, cols = 0 until map.width, rows = 0 until map.height, tilePx = TILE_PX, zoom = zoom, ink = INK, toScreen = ::toScreen)
                    }
                }
                WallStyle.Flat -> {
                    for (col in 0 until map.width) {
                        for (row in 0 until map.height) {
                            if (tiles[GridPos(col, row)] != TileType.Wall) continue
                            val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                            drawTerrainCell(TileType.Wall, rect, null)
                        }
                    }
                }
                // docs/35-wall-background-punch-through.md: paints nothing — the background image
                // drawn at the very top of this canvas is still sitting there untouched under a
                // Wall cell, same reasoning as :ui's own Board.
                WallStyle.Background -> Unit
            }
            // Automatic outline around every Wall mass (see wallOutlineSegments' doc comment) — drawn
            // for both hatch and flat rendering; a no-op visually on a flat wall (same INK color as
            // its own fill) but is what gives a hatched wall the clean solid border in the reference
            // look, without the author placing a WallEdge by hand around every hatch region.
            for ((a, b) in wallOutlineSegments(tiles, map.width, map.height)) {
                drawLine(INK, toScreen(a), toScreen(b), strokeWidth = 4f * zoom)
            }
            for (edge in map.wallEdges) {
                val (a, b) = wallSegment(edge)
                drawLine(INK, toScreen(a), toScreen(b), strokeWidth = 4f * zoom)
            }
            // docs/48-gates-and-wander-ai.md: dashed, distinct from a solid WallEdge — fainter still
            // (INK_FAINT) for a secret door (no closedSprite), the one authoring-only affordance that
            // deliberately does NOT match what a player sees (that's the whole point of "secret").
            // docs/48-gates-and-wander-ai.md: the actual closedSprite bitmap, same as :ui's Board
            // draws it — this used to only ever draw a dashed line regardless of which sprite (or
            // none) was picked, so choosing between two real sprites looked identical (found live:
            // "I can see no difference" between Chair1x1 and arrow1x1). Falls back to the dashed
            // glyph only when no closedSprite is chosen at all (the secret-door look).
            for (gate in map.gates) {
                val meta = gate.closedSprite?.let { AssetManifest.prop(it) }
                val sprite = meta?.let { SpriteLoader.load(PROPS_DIR + it.file) }
                for (edge in gate.edges) {
                    val (a, b) = wallSegment(edge)
                    val screenA = toScreen(a)
                    val screenB = toScreen(b)
                    if (sprite != null) {
                        drawGateEdgeSprite(sprite, screenA, screenB, edge.side, zoom)
                    } else {
                        drawLine(INK_FAINT, screenA, screenB, strokeWidth = 4f * zoom, pathEffect = GATE_DASH)
                    }
                    if (gate.id == editingGateId) {
                        drawLine(DANGER, screenA, screenB, strokeWidth = 2f * zoom, pathEffect = GATE_DASH)
                    }
                }
            }
            // docs/51-props-catalog-and-placement.md: rotation/flip/tint applied here too — "author
            // sees what the player sees" (docs/36/docs/48's own precedent), same flip-then-rotate
            // composition order :ui's Board uses.
            for (placement in map.props) {
                val meta = AssetManifest.prop(placement.prop.raw) ?: continue
                val bmp = SpriteLoader.load(PROPS_DIR + meta.file) ?: continue
                val w = (meta.tilesW ?: 1) * screenTile
                val h = (meta.tilesH ?: 1) * screenTile
                val topLeft = toScreen(Offset(placement.at.col * TILE_PX, placement.at.row * TILE_PX))
                val dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
                val dstSize = IntSize(w.roundToInt(), h.roundToInt())
                val center = Offset(dstOffset.x + dstSize.width / 2f, dstOffset.y + dstSize.height / 2f)
                val colorFilter = placement.tint?.let { ColorFilter.tint(Color(it)) }
                rotate(degrees = 90f * placement.rotationQuarters, pivot = center) {
                    scale(scaleX = if (placement.flipX) -1f else 1f, scaleY = 1f, pivot = center) {
                        drawImage(bmp, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
                    }
                }
            }
            // docs/52-organic-decoration-placement.md: free position/rotation, centered (not
            // top-left) anchor — see DecorationPlacement's own doc comment for why. The selected
            // one gets a dashed selection ring plus its rotate handle (a line to a small circle at
            // the angle it currently points), drawn last so both sit on top of the sprite.
            for (placement in map.decorations) {
                val meta = AssetManifest.prop(placement.prop.raw) ?: continue
                val bmp = SpriteLoader.load(PROPS_DIR + meta.file) ?: continue
                val center = toScreen(Offset(placement.x * TILE_PX, placement.y * TILE_PX))
                // Height derives from the BITMAP's own aspect ratio, not meta.tilesH rounded
                // independently — two separately-rounded-to-nearest-tile axes can distort a
                // near-square sprite into a visibly stretched rectangle (found live: barn00.png is
                // 98x92px, real aspect ~1.07, but tilesW/tilesH round to 2/1 — a stored aspect of
                // 2.0, drawn twice as wide as it should be). tilesW still sets the overall SIZE
                // (an authored "how big in tile units" knob); tilesH is unused for drawing here.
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
                    drawCircle(DANGER, radius = maxOf(dstSize.width, dstSize.height) / 2f + 4f, center = center, style = Stroke(width = 2f, pathEffect = GATE_DASH))
                    val handle = rotateHandleScreen(placement, center)
                    drawLine(DANGER, center, handle, strokeWidth = 2f)
                    drawCircle(DANGER, radius = ROTATE_HANDLE_DRAWN_RADIUS_PX, center = handle)
                }
            }
            for (col in 0 until map.width) {
                for (row in 0 until map.height) {
                    spawns[GridPos(col, row)]?.let { role ->
                        val center = toScreen(Offset(col * TILE_PX + TILE_PX / 2f, row * TILE_PX + TILE_PX / 2f))
                        drawSpawnToken(role, center, TILE_PX * 0.32f * zoom, partySprite)
                    }
                }
            }
            // docs/36-map-triggers.md: an author sees exactly what a player would walk into — same
            // "author sees what the player sees" precedent every other wall/shadow style follows.
            for (trigger in map.triggers) {
                val center = toScreen(Offset(trigger.at.col * TILE_PX + TILE_PX / 2f, trigger.at.row * TILE_PX + TILE_PX / 2f))
                drawTriggerGlyph(center, TILE_PX * 0.3f * zoom, if (trigger.id == editingTriggerId) DANGER else INK)
            }
            if (tool == PaintTool.Wall || tool == PaintTool.Gate) {
                hoverPos?.let { hp ->
                    val (pos, rel) = hoveredCell(hp) ?: return@let
                    val (a, b) = wallSegment(WallEdge(pos, nearestSide(rel.x, rel.y)))
                    drawLine(DANGER, toScreen(a), toScreen(b), strokeWidth = 4f * zoom, pathEffect = if (tool == PaintTool.Gate) GATE_DASH else null)
                }
            }
        }

        hoverPos?.let { hp ->
            val (pos, _) = hoveredCell(hp) ?: return@let
            val tile = tiles[pos] ?: TileType.Floor
            val role = spawns[pos]
            val prop = map.props.find { it.at == pos }
            Popup(
                offset = IntOffset(hp.x.roundToInt() + 14, hp.y.roundToInt() + 14),
                properties = PopupProperties(focusable = false),
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .background(INK)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Column {
                        if (tool == PaintTool.Wall) {
                            KText(WALL_DESCRIPTION, textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                        } else if (tool == PaintTool.Gate) {
                            KText(GATE_DESCRIPTION, textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                        } else {
                            KText(descriptionFor(tile), textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                            if (role != null) KText(descriptionFor(role), textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                            if (prop != null) KText("Prop: ${prop.prop.raw}", textStyle = TextStyle(color = PAPER, fontSize = 11.sp))
                        }
                    }
                }
            }
        }
    }
}
