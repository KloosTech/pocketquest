@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.OverworldMapDef
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.rules.content.toBattleMap
import de.jackbeback.pocketquest.core.rules.targeting.findPath
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.ui.assets.GameAssetManifest
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.screenToWorld
import de.jackbeback.pocketquest.ui.worldToScreen
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val OVERWORLD_TILE_PX = 40f
private const val OVERWORLD_STEP_DELAY_MS = 110L
// Zoom is a multiplier on the "whole map fits the viewport" scale, so every map size starts fully
// visible; 1f is fit-to-screen, never smaller (nothing to see outside the map).
private const val OVERWORLD_MIN_ZOOM = 1f
private const val OVERWORLD_MAX_ZOOM = 4f

/** One loaded terrain-skin or decoration sprite — [tilesW]/[tilesH] is the authored footprint (assets.json), used for decoration sizing only; terrain-skin sizing instead reads the bitmap's own aspect ratio directly at draw time (see [OverworldScreen]'s own doc comment). */
private data class OverworldSprite(val bitmap: ImageBitmap, val tilesW: Int, val tilesH: Int)

/**
 * docs/60-overworld-exploration.md's map screen — pans/zooms with the exact same recipe
 * `:designer`'s map editors use (scroll wheel to zoom, drag via `detectTransformGestures` to pan,
 * `lastPressPos` + `clickable` for the tap-to-move click — `detectTapGestures` alone isn't reliable
 * here, same finding that recipe was built to work around), reusing `:ui`'s own
 * `worldToScreen`/`screenToWorld` (Geometry.kt) rather than a third redefinition. Still NOT full
 * parity with combat's `App.kt`'s `Board` (that composable is `private`, entity/threat-tile aware,
 * and not built for reuse — a real, disclosed scope cut, not an oversight). Terrain skins
 * (`OverworldMapDef.tileTextures`) and decoration sprites render for real, loaded the same
 * `GameAssetManifest`/`GameSpriteLoader` way `App.kt`'s own `loadMapAssets` loads combat's floor
 * texture/props. Terrain skins draw row-major (see the draw loop's own comment) with their natural
 * aspect ratio, bottom-anchored — the medieval-tileset import's "Location" hexes are 256x384 (built
 * to overlap the row above, per that pack's own usage notes), so a flat square stretch would squish
 * them; this mirrors `:designer`'s `OverworldMapPanel`'s identical treatment. Fog of war
 * (`OverworldMapDef.fogOfWar`/`RunState.revealedTiles`) is still not wired up — every tile always
 * renders lit; see this doc's Non-goals for the same "decorative-only" spirit overworld props/
 * decorations already follow.
 */
@Composable
fun OverworldScreen(
    run: RunState,
    map: OverworldMapDef,
    cat: Catalog,
    onMove: (GridPos) -> Unit,
    /** Where the player last asked to walk — owned by the caller so it outlives this composable: a marker on the route swaps this screen out, and on coming back the walk resumes to here instead of stopping dead at the marker. */
    walkTarget: GridPos? = null,
    onWalkTargetChanged: (GridPos?) -> Unit = {},
    /** Shows an Equipment button in the header when set — the map is the one place with no battle menu to reach it from. */
    onOpenEquipment: (() -> Unit)? = null,
) {
    val battleMap = remember(map) { map.toBattleMap() }
    val scope = rememberCoroutineScope()
    var animating by remember(run.overworldMap) { mutableStateOf(false) }

    // Same "loaded once per distinct map" `produceState` shape App.kt's own `loadMapAssets` uses —
    // only the ids this map actually references (terrain skins + decoration sprites), never the
    // whole manifest. Also keyed on run.tileTextureOverrides (not just map.id): a winTexture
    // written by finishEncounter mid-run is very likely an id nothing on this map has referenced
    // before, so a change there needs to re-trigger loading too, not just an act transition.
    val sprites by produceState<Map<String, OverworldSprite>>(initialValue = emptyMap(), map.id, run.tileTextureOverrides) {
        val manifest = GameAssetManifest.load()
        val ids = (map.tileTextures.values + run.tileTextureOverrides.values + map.decorations.map { it.prop.raw }).distinct()
        value = ids.mapNotNull { id ->
            val meta = manifest.floorTexture(id) ?: manifest.prop(id) ?: return@mapNotNull null
            val bitmap = GameSpriteLoader.load(meta.file) ?: return@mapNotNull null
            id to OverworldSprite(bitmap, meta.tilesW ?: 1, meta.tilesH ?: 1)
        }.toMap()
    }

    // docs: the party token draws the LEAD member's own archetype sprite instead of a plain black
    // dot — same id :designer's Tryout button already builds the party from, so a Tryout session
    // automatically shows whichever archetype the author picked, no separate plumbing needed.
    val partySprite by produceState<ImageBitmap?>(initialValue = null, run.party.firstOrNull()?.archetype) {
        val archetypeId = run.party.firstOrNull()?.archetype
        val spriteId = archetypeId?.let { cat.archetype(it).spriteId }
        val meta = spriteId?.let { GameAssetManifest.load().prop(it) }
        value = meta?.let { GameSpriteLoader.load(it.file) }
    }

    var camera by remember(map.id) { mutableStateOf(Offset((map.width * OVERWORLD_TILE_PX) / 2f, (map.height * OVERWORLD_TILE_PX) / 2f)) }
    var zoomMultiplier by remember(map.id) { mutableStateOf(1f) }
    var viewportSize by remember { mutableStateOf(Size.Zero) }
    val fitZoom = if (viewportSize.width <= 0f || viewportSize.height <= 0f) 1f else minOf(
        viewportSize.width / (map.width * OVERWORLD_TILE_PX),
        viewportSize.height / (map.height * OVERWORLD_TILE_PX),
    )
    val zoom = fitZoom * zoomMultiplier
    var lastPressPos by remember { mutableStateOf(Offset.Zero) }

    fun tileAt(screen: Offset): GridPos? {
        val world = screenToWorld(screen, camera, zoom, viewportSize)
        val col = (world.x / OVERWORLD_TILE_PX).toInt()
        val row = (world.y / OVERWORLD_TILE_PX).toInt()
        if (col !in 0 until map.width || row !in 0 until map.height) return null
        return GridPos(col, row)
    }

    // Walks the party along the shortest path, one tile per step. The coroutine lives in this
    // screen's scope, so stepping onto a marker (which swaps the screen) cancels it — the caller's
    // [walkTarget] survives that and the LaunchedEffect below picks the walk back up on return.
    fun walkTo(target: GridPos) {
        if (!battleMap.isWalkable(target)) return
        val path = findPath(run.partyPos, target, battleMap, occupancy = emptyMap()) ?: return
        if (path.isEmpty()) { onWalkTargetChanged(null); return }
        onWalkTargetChanged(target)
        animating = true
        scope.launch {
            for (step in path) {
                onMove(step)
                delay(OVERWORLD_STEP_DELAY_MS)
            }
            animating = false
            onWalkTargetChanged(null)
        }
    }
    LaunchedEffect(Unit) {
        val pending = walkTarget ?: return@LaunchedEffect
        if (pending != run.partyPos) walkTo(pending) else onWalkTargetChanged(null)
    }

    Column(modifier = Modifier.fillMaxSize().background(PAPER)) {
        Row(modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp)) {
            KText("Act ${run.act}", textStyle = TextStyle(color = INK_FAINT, fontSize = 12.sp), modifier = Modifier.weight(1f))
            if (onOpenEquipment != null) InkButton("Equipment", modifier = Modifier.padding(end = 8.dp), onClick = onOpenEquipment)
            InkButton("Recenter", onClick = { camera = Offset((map.width * OVERWORLD_TILE_PX) / 2f, (map.height * OVERWORLD_TILE_PX) / 2f); zoomMultiplier = 1f })
        }
        Box(modifier = Modifier.weight(1f).padding(12.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { viewportSize = Size(it.width.toFloat(), it.height.toFloat()) }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            lastPressPos = down.position
                        }
                    }
                    .pointerInput(map.id) {
                        detectTransformGestures { _, pan, pinch, _ ->
                            zoomMultiplier = (zoomMultiplier * pinch).coerceIn(OVERWORLD_MIN_ZOOM, OVERWORLD_MAX_ZOOM)
                            camera -= pan / zoom
                        }
                    }
                    // Scroll-wheel zoom via common pointerInput (not the desktop-only Modifier.onPointerEvent, which only
                    // resolved on Android by accident under CMP 1.10 — see docs/64).
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Scroll) continue
                                val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: continue
                                val factor = if (scrollY < 0f) 1.1f else 1f / 1.1f
                                zoomMultiplier = (zoomMultiplier * factor).coerceIn(OVERWORLD_MIN_ZOOM, OVERWORLD_MAX_ZOOM)
                            }
                        }
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (animating) return@clickable
                        val target = tileAt(lastPressPos) ?: return@clickable
                        walkTo(target)
                    },
            ) {
                fun toScreen(world: Offset) = worldToScreen(world, camera, zoom, viewportSize)
                val screenTile = OVERWORLD_TILE_PX * zoom

                for (col in 0 until map.width) {
                    for (row in 0 until map.height) {
                        val walkable = battleMap.isWalkable(GridPos(col, row))
                        val topLeft = toScreen(Offset(col * OVERWORLD_TILE_PX, row * OVERWORLD_TILE_PX))
                        drawRect(
                            color = if (walkable) Color(0xFFE8E0CC) else Color(0xFF7A7264),
                            topLeft = topLeft,
                            size = Size(screenTile, screenTile),
                        )
                    }
                }
                val gridTop = toScreen(Offset(0f, 0f)).y
                val gridBottom = toScreen(Offset(0f, map.height * OVERWORLD_TILE_PX)).y
                for (col in 0..map.width) {
                    val x = toScreen(Offset(col * OVERWORLD_TILE_PX, 0f)).x
                    drawLine(INK_FAINT, Offset(x, gridTop), Offset(x, gridBottom))
                }
                val gridLeft = toScreen(Offset(0f, 0f)).x
                val gridRight = toScreen(Offset(map.width * OVERWORLD_TILE_PX, 0f)).x
                for (row in 0..map.height) {
                    val y = toScreen(Offset(0f, row * OVERWORLD_TILE_PX)).y
                    drawLine(INK_FAINT, Offset(gridLeft, y), Offset(gridRight, y))
                }

                // docs: painted per-cell terrain skins draw row-major (row 0 first, last row last)
                // so a taller-than-one-tile image painted on a lower row visually overlaps the row
                // above it — same treatment, same reasoning, as :designer's OverworldMapPanel.
                // Anchored to the BOTTOM of its cell, natural aspect ratio preserved.
                // docs/61-flexible-encounters-and-trigger-zones.md: run.tileTextureOverrides (an
                // encounter's winTexture) wins over the authored map.tileTextures for this run —
                // checked first, falls back to the authored skin.
                for (row in 0 until map.height) {
                    for (col in 0 until map.width) {
                        val pos = GridPos(col, row)
                        val textureId = run.tileTextureOverrides[pos] ?: map.tileTextures[pos] ?: continue
                        val sprite = sprites[textureId] ?: continue
                        val cellTopLeft = toScreen(Offset(col * OVERWORLD_TILE_PX, row * OVERWORLD_TILE_PX))
                        val aspect = sprite.bitmap.height.toFloat() / sprite.bitmap.width.toFloat()
                        val dstW = screenTile
                        val dstH = screenTile * aspect
                        val dstTop = cellTopLeft.y + screenTile - dstH
                        drawImage(
                            sprite.bitmap,
                            dstOffset = IntOffset(cellTopLeft.x.roundToInt(), dstTop.roundToInt()),
                            dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                        )
                    }
                }

                // docs/60: overworld decorations are purely visual — same free-position/rotation/
                // scale/tint draw math :designer's OverworldMapPanel and combat's own Board use for
                // DecorationPlacement, just sourced from `sprites` (loaded above) instead of a raw
                // File path. A decoration whose sprite failed to load falls back to a tinted disc
                // rather than vanishing — same "missing asset is never a crash" contract every other
                // sprite lookup in this codebase follows.
                for (placement in map.decorations) {
                    val center = toScreen(Offset(placement.x * OVERWORLD_TILE_PX, placement.y * OVERWORLD_TILE_PX))
                    val sprite = sprites[placement.prop.raw]
                    if (sprite == null) {
                        drawCircle(color = placement.tint?.let { Color(it) } ?: INK_FAINT, radius = screenTile * 0.28f * placement.scale, center = center)
                        continue
                    }
                    // Height derives from the bitmap's own aspect ratio, not sprite.tilesH rounded
                    // independently — see :designer's MapEditorPanel.kt for why (barn00.png:
                    // 98x92px real aspect ~1.07 vs a stored tilesW/tilesH of 2/1, a 2.0 aspect —
                    // rendered twice as wide as it should be).
                    val dstW = sprite.tilesW * screenTile * placement.scale
                    val dstH = dstW * (sprite.bitmap.height.toFloat() / sprite.bitmap.width.toFloat())
                    val dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt())
                    val dstOffset = IntOffset((center.x - dstSize.width / 2f).roundToInt(), (center.y - dstSize.height / 2f).roundToInt())
                    val colorFilter = placement.tint?.let { ColorFilter.tint(Color(it)) }
                    rotate(degrees = placement.rotationDegrees, pivot = center) {
                        scale(scaleX = if (placement.flipX) -1f else 1f, scaleY = 1f, pivot = center) {
                            drawImage(sprite.bitmap, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
                        }
                    }
                }

                // docs: no marker overlay here anymore (found live: "in gameplay this is fully
                // handled by the sprites already" — the authored tile texture/decorations at a
                // marker's tile are what tells the player something's there; :designer's
                // OverworldMapPanel keeps its own text-label markers for the AUTHORING overview,
                // where there's no terrain art to lean on yet).

                val partySprite = partySprite
                val partyCenter = toScreen(Offset((run.partyPos.col + 0.5f) * OVERWORLD_TILE_PX, (run.partyPos.row + 0.5f) * OVERWORLD_TILE_PX))
                if (partySprite != null) {
                    val aspect = partySprite.height.toFloat() / partySprite.width.toFloat()
                    val dstW = screenTile * 0.9f
                    val dstH = dstW * aspect
                    // Feet on the cell's bottom edge (a little inside it), not its centre: the
                    // sprite grows upward, so anchoring at the centre left it floating half a
                    // tile above the tile it stands on — and over the row above.
                    val feetY = partyCenter.y + screenTile * 0.5f - screenTile * 0.08f
                    drawImage(
                        partySprite,
                        dstOffset = IntOffset((partyCenter.x - dstW / 2f).roundToInt(), (feetY - dstH).roundToInt()),
                        dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                    )
                } else {
                    drawCircle(color = INK, radius = screenTile * 0.2f, center = partyCenter)
                }
            }
            // UI-test hook: the board is one Canvas with no semantics, so Maestro/accessibility
            // can't address a tile. These transparent, non-interactive nodes sit exactly over each
            // tile (same worldToScreen math as the draw loop) and carry a stable description such
            // as "tile 3,4 Rest" / "tile 0,0 party". A tap on a node's centre lands on the Canvas'
            // own click handler underneath, so tests exercise the real movement path.
            if (viewportSize != Size.Zero) {
                val density = LocalDensity.current
                val tilePx = OVERWORLD_TILE_PX * zoom
                for (row in 0 until map.height) for (col in 0 until map.width) {
                    val pos = GridPos(col, row)
                    val topLeft = worldToScreen(Offset(col * OVERWORLD_TILE_PX, row * OVERWORLD_TILE_PX), camera, zoom, viewportSize)
                    Box(
                        Modifier
                            .offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
                            .size(with(density) { tilePx.toDp() })
                            .semantics { contentDescription = tileDescription(run, cat, pos) },
                    )
                }
            }
        }
    }
}

/** Stable, human-readable tile label for UI tests: `tile <col>,<row>` plus `party`, the marker kind and `done` once resolved. */
private fun tileDescription(run: RunState, cat: Catalog, pos: GridPos): String {
    val parts = mutableListOf("tile ${pos.col},${pos.row}")
    if (pos == run.partyPos) parts += "party"
    run.markers[pos]?.let { marker ->
        parts += when (val content = cat.triggerZoneDef(marker.triggerZone).content) {
            is TriggerContent.Encounter -> "Encounter ${content.tier}"
            is TriggerContent.Event -> "Event"
            is TriggerContent.Shop -> "Shop"
            TriggerContent.Rest -> "Rest"
            is TriggerContent.Upgrade -> "Upgrade"
            is TriggerContent.Forge -> "Forge"
        }
        if (pos in run.clearedMarkers) parts += "done"
    }
    return parts.joinToString(" ")
}
