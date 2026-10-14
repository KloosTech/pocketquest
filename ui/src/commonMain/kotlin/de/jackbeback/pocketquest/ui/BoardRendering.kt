package de.jackbeback.pocketquest.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import de.jackbeback.pocketquest.core.ai.chooseAction
import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ActionCtx
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.Effect
import de.jackbeback.pocketquest.core.model.Entity
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameEvent
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GateId
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.LootId
import de.jackbeback.pocketquest.core.model.LootPlacement
import de.jackbeback.pocketquest.core.model.PreviewResult
import de.jackbeback.pocketquest.core.model.PropLayer
import de.jackbeback.pocketquest.core.model.Rejection
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.Side
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.TileType
import de.jackbeback.pocketquest.core.model.WallEdge
import de.jackbeback.pocketquest.core.model.WallStyle
import de.jackbeback.pocketquest.ui.assets.GameAssetManifest
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import de.jackbeback.pocketquest.ui.run.GameplaySettings
import de.jackbeback.pocketquest.core.rules.action.allActions
import de.jackbeback.pocketquest.core.rules.action.canAffordAction
import de.jackbeback.pocketquest.core.rules.action.perform
import de.jackbeback.pocketquest.core.rules.action.preview
import de.jackbeback.pocketquest.core.rules.beginCombat
import de.jackbeback.pocketquest.core.rules.CombatOutcome
import de.jackbeback.pocketquest.core.rules.combatOutcome
import de.jackbeback.pocketquest.core.rules.fireTriggerIfAny
import de.jackbeback.pocketquest.core.rules.moveEntityTo
import de.jackbeback.pocketquest.core.rules.openLootIfAny
import de.jackbeback.pocketquest.core.rules.resolver.Resolver
import de.jackbeback.pocketquest.core.rules.resolver.StepResult
import de.jackbeback.pocketquest.core.rules.resolver.run as runResolver
import de.jackbeback.pocketquest.core.rules.stat.stats
import de.jackbeback.pocketquest.core.rules.targeting.affectedBy
import de.jackbeback.pocketquest.core.rules.targeting.allThreatenedTiles
import de.jackbeback.pocketquest.core.rules.targeting.inCombat
import de.jackbeback.pocketquest.core.rules.targeting.updateEngagedEnemies
import de.jackbeback.pocketquest.core.rules.targeting.findPath
import de.jackbeback.pocketquest.core.rules.targeting.legalTargets
import de.jackbeback.pocketquest.core.rules.targeting.pathMoveBudget
import de.jackbeback.pocketquest.core.rules.targeting.pathMoveCosts
import de.jackbeback.pocketquest.core.rules.targeting.tilesInShape
import de.jackbeback.pocketquest.core.rules.targeting.updateRevealedTiles
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

// docs/CLEANUP.md #1: split out of App.kt — the board's own rendering (asset loading, drawing,
// the Board composable itself). Nothing here is public API outside :ui; App.kt calls Board() and
// loadMapAssets/loadEntitySprites/loadActionIcons/loadStatusIcons (hence those specific
// internal, not private) but nothing else in this file needs to reach outside it.

/** docs/63-hazard-tiles.md: [HazardDef.tintColor]'s fallback, resolved by App.kt when building [Board]'s `hazardTint` map — `:designer`'s MapCanvas.kt defines an identical value independently (separate module, not worth cross-module plumbing for one constant). */
internal const val DEFAULT_HAZARD_TINT = 0xFFFF6F3C.toInt()

/** A resolved sheet + its column count — matches a manifest floor-texture entry's shape. */
internal data class TexSheet(val bitmap: ImageBitmap, val cols: Int)

internal data class PropSprite(val bitmap: ImageBitmap, val tilesW: Int, val tilesH: Int)

/** docs/37-lootable-containers.md: either bitmap may be null if that sprite id is unconfigured/fails to load — [Board] just skips drawing that container in that case, same missing-asset-is-never-a-crash contract every other sprite lookup here uses. */
internal data class LootSprites(val closed: ImageBitmap?, val open: ImageBitmap?)

/**
 * Every image [Board] needs for one [BattleMap] — a floor-texture sheet plus a sprite per distinct
 * prop id actually placed on this map (not the whole catalog of placeable props, no point decoding
 * ones this map never uses). Wall rendering has no image at all — [drawWallHatch] draws it live.
 * Null fields mean "not configured" or "failed to load," and [Board] falls back to today's
 * flat-color rendering for those — same "missing asset just means no image" contract
 * `GameSpriteLoader` already establishes, never a crash.
 */
internal data class MapAssets(val floor: TexSheet?, val props: Map<String, PropSprite>, val background: ImageBitmap?, val loot: Map<LootId, LootSprites>)

/**
 * Loads once per distinct [map] (`produceState`'s key in [Board]'s caller) — `:designer`'s
 * `MapEditorPanel.kt` proved this exact shape already (`floorSwatch`/prop-thumbnail lookups), this
 * is the same idea via [GameSpriteLoader]'s suspend/Compose-Resources loading instead of raw files.
 *
 * docs/37-lootable-containers.md: [lootIds] (every distinct `LootId` this encounter's
 * `GameState.lootPlacements` actually references) and [catalog] are needed to resolve each
 * container's `closedSprite`/`openSprite` — [lootIds] is fixed for the life of one encounter (set
 * once in `startEncounter`, same as [map] itself), so it doesn't need its own `produceState` key.
 */
internal suspend fun loadMapAssets(map: BattleMap, lootIds: Set<LootId>, catalog: Catalog): MapAssets {
    val manifest = GameAssetManifest.load()
    val floor = map.floorTexture?.let { id ->
        val meta = manifest.floorTexture(id) ?: return@let null
        GameSpriteLoader.load(meta.file)?.let { TexSheet(it, meta.tilesW ?: 1) }
    }
    // docs/48-gates-and-wander-ai.md: a gate's closed/open sprites are ordinary manifest prop ids —
    // folded into the same id set/lookup map as PropPlacement's, no separate gate-sprite collection.
    val propIds = (map.props.map { it.prop.raw } + map.gates.flatMap { listOfNotNull(it.closedSprite, it.openSprite) } + map.decorations.map { it.prop.raw }).distinct()
    val props = propIds.mapNotNull { id ->
        val meta = manifest.prop(id) ?: return@mapNotNull null
        val bitmap = GameSpriteLoader.load(meta.file) ?: return@mapNotNull null
        id to PropSprite(bitmap, meta.tilesW ?: 1, meta.tilesH ?: 1)
    }.toMap()
    // docs/35-wall-background-punch-through.md: only loaded for a map actually using
    // WallStyle.Background — every other style never references it.
    val background = if (map.wallStyle == WallStyle.Background) {
        manifest.prop(BACKGROUND_ASSET_ID)?.let { GameSpriteLoader.load(it.file) }
    } else {
        null
    }
    val loot = lootIds.associateWith { id ->
        val def = catalog.lootDef(id)
        val closed = def.closedSprite?.let { manifest.prop(it) }?.let { GameSpriteLoader.load(it.file) }
        val open = def.openSprite?.let { manifest.prop(it) }?.let { GameSpriteLoader.load(it.file) }
        LootSprites(closed, open)
    }
    return MapAssets(floor, props, background, loot)
}

/**
 * docs/23-sprite-rendering.md: one bitmap per distinct archetype actually present in [entities]
 * that has an [de.jackbeback.pocketquest.core.model.Archetype.spriteId] — not the whole catalog, same
 * "only load what's actually used" discipline [loadMapAssets] already established. An archetype with
 * no `spriteId`, or whose id fails to resolve/load, is simply absent from the returned map — [Board]
 * and [TurnOrderStrip] both already treat "no sprite for this entity" as "draw the circle instead,"
 * the same missing-asset-is-never-a-crash contract every other sprite lookup here uses.
 */
internal suspend fun loadEntitySprites(entities: List<Entity>, catalog: Catalog): Map<ArchetypeId, ImageBitmap> {
    val manifest = GameAssetManifest.load()
    return entities.map { it.archetype }.distinct().mapNotNull { archetypeId ->
        val spriteId = catalog.archetype(archetypeId).spriteId ?: return@mapNotNull null
        val meta = manifest.prop(spriteId) ?: return@mapNotNull null
        val bitmap = GameSpriteLoader.load(meta.file) ?: return@mapNotNull null
        archetypeId to bitmap
    }.toMap()
}

/**
 * docs/25-action-selection-ui.md: one bitmap per distinct [ActionId] actually offered on the
 * action grid that has a [de.jackbeback.pocketquest.core.model.ActionDef.projectileSprite] —
 * same "only load what's used, missing is never a crash" discipline as [loadEntitySprites].
 */
internal suspend fun loadActionIcons(actionIds: List<ActionId>, catalog: Catalog): Map<ActionId, ImageBitmap> {
    val manifest = GameAssetManifest.load()
    return actionIds.distinct().mapNotNull { actionId ->
        val spriteId = catalog.actionDef(actionId).projectileSprite ?: return@mapNotNull null
        val meta = manifest.prop(spriteId) ?: return@mapNotNull null
        val bitmap = GameSpriteLoader.load(meta.file) ?: return@mapNotNull null
        actionId to bitmap
    }.toMap()
}

/**
 * docs/40-status-icons.md: every [StatusDef.icon] in the whole catalog, loaded once — mirrors
 * [loadActionIcons]'s "load every possible one up front" discipline rather than reloading as which
 * statuses are actually active changes turn to turn.
 */
internal suspend fun loadStatusIcons(catalog: Catalog): Map<StatusId, ImageBitmap> {
    val manifest = GameAssetManifest.load()
    return catalog.statuses.values.mapNotNull { status ->
        val spriteId = status.icon ?: return@mapNotNull null
        val meta = manifest.prop(spriteId) ?: return@mapNotNull null
        val bitmap = GameSpriteLoader.load(meta.file) ?: return@mapNotNull null
        status.id to bitmap
    }.toMap()
}

/**
 * Picks a stable-but-varied sub-cell from a multi-cell texture sheet using the tile's own grid
 * position, so neighbouring cells don't all show the identical sub-image — the exact technique
 * `MapEditorPanel.kt`'s `floorSwatch`/`FloorPatch` already proved for the editor's own preview,
 * ported rather than reinvented.
 */
private fun subPatch(sheet: TexSheet, col: Int, row: Int): Pair<IntOffset, IntSize> {
    val cell = sheet.bitmap.width / sheet.cols
    val sc = (col + row) % sheet.cols
    val sr = (col * 3 + row * 5) % sheet.cols
    return IntOffset(sc * cell, sr * cell) to IntSize(cell, cell)
}

private fun DrawScope.drawTexturedCell(sheet: TexSheet, col: Int, row: Int, rect: Rect) {
    val (srcOffset, srcSize) = subPatch(sheet, col, row)
    drawImage(
        sheet.bitmap,
        srcOffset = srcOffset,
        srcSize = srcSize,
        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
        dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
    )
}

/** docs/35-wall-background-punch-through.md: the manifest id `background.png` was imported under — must match the entry `AssetManifest`/`GameAssetManifest` actually resolve. */
const val BACKGROUND_ASSET_ID = "background"

/** Drawn in place of an entity's normal sprite once it's dead (health &lt;= 0) — see [drawEntity]. Not archetype-specific: one gravestone for every dead entity, same "one shared asset, not authored per-archetype" shape [BACKGROUND_ASSET_ID] already uses. */
const val GRAVESTONE_ASSET_ID = "gravestone"

/**
 * doc07: "the grid is one Canvas, not 400 composables." Grid lines and
 * blocked tiles come from [BattleMap] (static for the battle); token
 * positions/HP/scale/alpha come from [VisualWorld] (animated), as is
 * `world.camera`/`world.zoom` — doc15's "pan + zoom, culled to viewport."
 * [legalTiles] highlights doc15's "Reachable"/targeting mode; taps only
 * matter while something is selected — [onTileTap] is a no-op otherwise.
 *
 * [canPan] is doc15's Camera rule: "never moves while the player is in
 * ActionSelected or TargetPicked" — a drag gesture during target-picking is
 * ambiguous with trying to tap a highlighted tile precisely, so manual
 * pan/zoom is disabled entirely in those states, not just auto-follow.
 */
@Composable
internal fun Board(
    map: BattleMap,
    mapAssets: MapAssets?,
    world: VisualWorld,
    colors: Map<EntityId, Color>,
    sprites: Map<EntityId, ImageBitmap>,
    deadEntities: Set<EntityId>,
    gravestoneSprite: ImageBitmap?,
    legalTiles: Set<GridPos>,
    moveTileCosts: Map<GridPos, Int>,
    moveBudget: Int,
    threatTiles: Set<GridPos>,
    affectedTiles: Set<GridPos>,
    activeTurnTile: GridPos?,
    selectedTile: GridPos?,
    // docs/Knight-rework: the multi-target pick flow's own picked set, drawn the same as
    // [selectedTile] — kept separate so the ordinary single-target TargetPicked path is untouched.
    selectedTiles: Set<GridPos> = emptySet(),
    // docs/63-hazard-tiles.md: GridPos -> ARGB tint, pre-resolved by the caller (App.kt, from
    // state.map.hazardZones + state.tileHazards + catalog.hazards — dynamic wins over static on the
    // same tile) — Board never takes a Catalog itself, same "everything pre-flattened" discipline
    // colors/entityStatuses/statusIcons below already follow.
    hazardTint: Map<GridPos, Int> = emptyMap(),
    canPan: Boolean,
    revealedTiles: Set<GridPos>,
    entityPositions: Map<EntityId, GridPos>,
    lootPlacements: List<LootPlacement>,
    openedLoot: Set<GridPos>,
    openGates: Set<GateId>,
    entityStatuses: Map<EntityId, List<StatusId>>,
    statusIcons: Map<StatusId, ImageBitmap>,
    onTileTap: (GridPos) -> Unit,
    onViewportSizeChanged: (Size) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // docs/30-hit-telegraph-text.md: measured once per composition, not per draw frame — the same
    // discipline `rememberTextMeasurer()` itself exists for (measuring is real work).
    val textMeasurer = rememberTextMeasurer()
    // detectTapGestures's double-tap disambiguation wait never resolved a tap to onTap in this
    // environment (confirmed empirically — zero taps registered across many real clicks, while a
    // plain Modifier.clickable fired reliably every time). clickable's own tap recognition works,
    // so it drives the actual click; a separate lightweight down-position tracker (no gesture
    // disambiguation, just "where was the last press") supplies the screen coordinate, converted
    // through the current camera/zoom to a world position and then a tile.
    var lastPressPos by remember { mutableStateOf(Offset.Zero) }
    // clickable's onClick lambda has no DrawScope/PointerInputScope receiver, so it can't read a
    // Canvas-local `size` the way the draw calls below do — the viewport size has to be captured
    // into ordinary Compose state via onSizeChanged instead.
    var viewportSize by remember { mutableStateOf(Size.Zero) }
    // Breathing scale for drawActiveTurnGlow — Compose animation state (rememberInfiniteTransition)
    // has to live in composition, not inside the Canvas draw lambda below, so it's read here and
    // passed down as a plain Float; the draw lambda re-runs whenever this State's value changes,
    // same mechanism every other animated value in this Canvas already relies on.
    val glowPulse by rememberInfiniteTransition(label = "activeTurnGlow")
        .animateFloat(0.85f, 1.15f, infiniteRepeatable(tween(700), repeatMode = RepeatMode.Reverse), label = "glowPulse")
    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged {
                viewportSize = it.toSize()
                onViewportSizeChanged(viewportSize)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    lastPressPos = down.position
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                val worldPos = screenToWorld(lastPressPos, world.camera.targetValue, world.zoom.targetValue, viewportSize)
                onTileTap(worldPos.toGridPos(TILE_PX))
            }
            .scrollWheelZoom(canPan) { direction ->
                val next = (world.zoom.targetValue.roundToInt() + direction).coerceIn(MIN_ZOOM, MAX_ZOOM)
                scope.launch { world.zoom.animateTo(next.toFloat()) }
            }
            // Single-finger drag pans, two-finger pinch zooms. Declared LAST (innermost) so it
            // gets first crack at each pointer event during Compose's Main pass (bubbles
            // innermost -> outermost) — before this, `clickable` above sat innermost and its
            // single-pointer press tracking could steal a pinch's second finger.
            //
            // Hand-rolled instead of plain `detectTransformGestures`: that callback hands you
            // `zoomChange`, the PER-FRAME ratio (~1.00-1.02 on a smooth real pinch, not a
            // cumulative total) — has to be accumulated into a running float across the whole
            // gesture (reset from the true current zoom at each new gesture's first down), not
            // recomputed fresh from the already-updated value every frame.
            //
            // Pinch zoom is free-floating (no integer snap) per explicit request — doc16's
            // "integer scale factors keep pixel art crisp" tradeoff no longer applies to this
            // path; mouse-wheel zoom (scrollWheelZoom above) still steps by whole MIN_ZOOM..MAX_ZOOM
            // increments since a wheel notch is inherently discrete anyway.
            .pointerInput(canPan) {
                if (!canPan) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var rawZoom = world.zoom.targetValue
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            rawZoom = (rawZoom * zoomChange).coerceIn(MIN_ZOOM.toFloat(), MAX_ZOOM.toFloat())
                            scope.launch { world.zoom.snapTo(rawZoom) }
                            scope.launch { world.camera.snapTo(world.camera.value - panChange / world.zoom.targetValue) }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val camera = world.camera.value
        val zoom = world.zoom.value
        drawGrid(map, mapAssets, camera, zoom, hazardTint)
        drawProps(map, mapAssets, PropLayer.Floor, camera, zoom)
        drawDecorations(map, mapAssets, PropLayer.Floor, camera, zoom)
        // docs/37-lootable-containers.md: drawn with Floor-layer props — a container sits on the
        // ground, same z-order a rug/floor prop would.
        drawLoot(lootPlacements, openedLoot, mapAssets, camera, zoom)
        drawProps(map, mapAssets, PropLayer.Object, camera, zoom)
        drawDecorations(map, mapAssets, PropLayer.Object, camera, zoom)
        drawGates(map, mapAssets, openGates, camera, zoom)
        // Every tile-highlight overlay below (threat/legal/move/affected/active-turn/selected) is
        // the same visual family — ground-level UI, not part of the scene itself — so it belongs
        // above whatever's actually sitting on the ground (Floor/Object props, decorations, gates)
        // and below the characters standing on it. Found live: this whole block used to sit BEFORE
        // Object-layer props/decorations, so the movement-tile tint rendered behind furniture/other
        // decorations instead of on top of them.
        threatTiles.forEach { pos -> drawThreatHatch(pos, camera, zoom) }
        legalTiles.forEach { pos -> drawHighlight(pos, camera, zoom) }
        // docs/55-movement-resource-refactor.md: green (cheap) -> red (uses the whole remaining
        // budget) gradient, stepped dynamically across [moveBudget] many distinct costs — the TRUE
        // movement budget, not just the largest cost among reachable tiles, so "fully red" keeps
        // meaning the same thing even when terrain/walls mean nothing reachable actually costs that
        // much.
        if (moveBudget > 0) {
            moveTileCosts.forEach { (pos, cost) -> drawMoveHighlight(pos, cost, moveBudget, camera, zoom) }
        }
        affectedTiles.forEach { pos -> drawAffectedTile(pos, camera, zoom) }
        activeTurnTile?.let { pos -> drawActiveTurnGlow(pos, camera, zoom, glowPulse) }
        selectedTile?.let { pos -> drawSelectedTile(pos, camera, zoom) }
        selectedTiles.forEach { pos -> drawSelectedTile(pos, camera, zoom) }
        // A downed/dead entity stops blocking movement the instant it hits 0 HP (docs/39), so a live
        // character can walk onto and stop on the exact tile a corpse occupies — both then share the
        // same screen position. `world.entities`' own iteration order is arbitrary (map insertion
        // order, unrelated to who died when), so without sorting, whichever happened to be inserted
        // last would win the top spot — found live as a gravestone rendering in front of the
        // character standing on it. Sorting dead-first (stable, so relative order within each group
        // is otherwise untouched) guarantees a live character always draws on top of any corpse
        // sharing its tile, never the reverse.
        world.entities.entries.sortedBy { (id, _) -> if (id in deadEntities) 0 else 1 }.forEach { (id, entity) ->
            val pos = entityPositions[id]
            if (map.fogOfWar && pos != null && pos !in revealedTiles) return@forEach
            drawEntity(entity, colors[id] ?: Color.Gray, sprites[id], gravestoneSprite, id in deadEntities, camera, zoom)
            drawStatusRow(entity, entityStatuses[id] ?: emptyList(), statusIcons, camera, zoom)
        }
        world.projectiles.values.forEach { projectile ->
            drawProjectile(projectile, camera, zoom)
        }
        world.overlays.values.forEach { overlay ->
            drawOverlay(overlay, textMeasurer, camera, zoom)
        }
        world.telegraphs.values.forEach { telegraph ->
            drawTelegraph(telegraph, textMeasurer, camera, zoom)
        }
        world.iconFizzles.values.forEach { fizzle ->
            drawIconFizzle(fizzle, camera, zoom)
        }
        world.markers.forEach { marker ->
            drawMarker(marker.marker, camera, zoom)
        }
        drawProps(map, mapAssets, PropLayer.Overhead, camera, zoom)
        drawDecorations(map, mapAssets, PropLayer.Overhead, camera, zoom)
        drawFogOfWar(map, revealedTiles, camera, zoom)
    }
}

/** docs/37-lootable-containers.md: [closedSprite][LootDef.closedSprite] until [openedLoot] contains a placement's position, then [openSprite][LootDef.openSprite] — a pure function of state, no animation. Skips a placement entirely if its sprite failed to load/isn't configured, same missing-asset contract [drawProps] already follows. */
private fun DrawScope.drawLoot(placements: List<LootPlacement>, openedLoot: Set<GridPos>, mapAssets: MapAssets?, camera: Offset, zoom: Float) {
    val assets = mapAssets ?: return
    val screenTile = TILE_PX * zoom
    placements.forEach { placement ->
        val sprites = assets.loot[placement.loot] ?: return@forEach
        val bitmap = (if (placement.at in openedLoot) sprites.open else sprites.closed) ?: return@forEach
        val topLeft = worldToScreen(Offset(placement.at.col * TILE_PX, placement.at.row * TILE_PX), camera, zoom, size)
        drawImage(
            bitmap,
            dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
            dstSize = IntSize(screenTile.roundToInt(), screenTile.roundToInt()),
        )
    }
}

/**
 * [layer]-filtered pass over [BattleMap.props] — called three times from [Board] (Floor before
 * highlights, Object before entities, Overhead after everything) so a single prop list drives
 * every z-order slice without three separate stored lists.
 *
 * docs/51-props-catalog-and-placement.md: [PropPlacement.rotationQuarters]/`flipX`/`tint` existed
 * on the model since long before this pass but were never actually read here — every prop rendered
 * at rotation 0, unflipped, untinted. [flipX] is applied in the sprite's own unrotated orientation
 * (the inner `scale`, closer to the actual `drawImage` call) and THEN [rotationQuarters] rotates
 * that already-flipped result (the outer `rotate`) — flip-then-rotate, the same order any 2D scene
 * graph composes the two in, not rotate-then-flip (which would flip along a rotated axis instead of
 * the sprite's own left-right).
 */
private fun DrawScope.drawProps(map: BattleMap, mapAssets: MapAssets?, layer: PropLayer, camera: Offset, zoom: Float) {
    val assets = mapAssets ?: return
    val screenTile = TILE_PX * zoom
    map.props.forEach { placement ->
        if (placement.layer != layer) return@forEach
        val sprite = assets.props[placement.prop.raw] ?: return@forEach
        val topLeft = worldToScreen(Offset(placement.at.col * TILE_PX, placement.at.row * TILE_PX), camera, zoom, size)
        val dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
        val dstSize = IntSize((sprite.tilesW * screenTile).roundToInt(), (sprite.tilesH * screenTile).roundToInt())
        val center = Offset(dstOffset.x + dstSize.width / 2f, dstOffset.y + dstSize.height / 2f)
        val colorFilter = placement.tint?.let { ColorFilter.tint(Color(it)) }
        rotate(degrees = 90f * placement.rotationQuarters, pivot = center) {
            scale(scaleX = if (placement.flipX) -1f else 1f, scaleY = 1f, pivot = center) {
                drawImage(sprite.bitmap, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
            }
        }
    }
}

/**
 * docs/52-organic-decoration-placement.md: [DecorationPlacement.x]/[DecorationPlacement.y] are
 * continuous tile-unit coordinates, not a [GridPos] — no grid snapping, no footprint. Anchored at
 * its own center (unlike [drawProps]' top-left anchor — there's no "footprint of cells" to anchor
 * from for a single free-floating object). Free [DecorationPlacement.rotationDegrees] instead of
 * [PropPlacement]'s quarter-turns; [DecorationPlacement.scale] scales the sprite's own authored
 * tile size. Same flip-then-rotate composition order [drawProps] already established.
 */
private fun DrawScope.drawDecorations(map: BattleMap, mapAssets: MapAssets?, layer: PropLayer, camera: Offset, zoom: Float) {
    val assets = mapAssets ?: return
    val screenTile = TILE_PX * zoom
    map.decorations.forEach { placement ->
        if (placement.layer != layer) return@forEach
        val sprite = assets.props[placement.prop.raw] ?: return@forEach
        val center = worldToScreen(Offset(placement.x * TILE_PX, placement.y * TILE_PX), camera, zoom, size)
        val dstSize = IntSize((sprite.tilesW * screenTile * placement.scale).roundToInt(), (sprite.tilesH * screenTile * placement.scale).roundToInt())
        val dstOffset = IntOffset((center.x - dstSize.width / 2f).roundToInt(), (center.y - dstSize.height / 2f).roundToInt())
        val colorFilter = placement.tint?.let { ColorFilter.tint(Color(it)) }
        rotate(degrees = placement.rotationDegrees, pivot = center) {
            scale(scaleX = if (placement.flipX) -1f else 1f, scaleY = 1f, pivot = center) {
                drawImage(sprite.bitmap, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
            }
        }
    }
}

/**
 * docs/48-gates-and-wander-ai.md: one closed/open sprite band per edge, banded on the wall boundary
 * itself (like [wallSegment]'s line, but as an image, not a stroke) — never blocks LoS ([map.gates]
 * is never consulted by any LoS/fog code, only movement). A closed gate authored with no
 * [de.jackbeback.pocketquest.core.model.GatePlacement.closedSprite] (the secret-door amendment)
 * draws exactly like an ordinary [WallEdge] instead — indistinguishable from a plain wall, on
 * purpose. An open gate with no [de.jackbeback.pocketquest.core.model.GatePlacement.openSprite]
 * draws nothing at all — fully passable and invisible, same as the doorway it now is.
 */
private fun DrawScope.drawGates(map: BattleMap, mapAssets: MapAssets?, openGates: Set<GateId>, camera: Offset, zoom: Float) {
    for (gate in map.gates) {
        val isOpen = gate.id in openGates
        val spriteId = if (isOpen) gate.openSprite else gate.closedSprite
        val sprite = spriteId?.let { mapAssets?.props?.get(it) }
        for (edge in gate.edges) {
            if (sprite != null) {
                drawGateSprite(sprite.bitmap, edge, camera, zoom)
            } else if (!isOpen) {
                val (a, b) = wallSegment(edge)
                drawLine(INK, worldToScreen(a, camera, zoom, size), worldToScreen(b, camera, zoom, size), strokeWidth = 4f * zoom)
            }
        }
    }
}

private fun DrawScope.drawGateSprite(bitmap: ImageBitmap, edge: WallEdge, camera: Offset, zoom: Float) {
    val (a, b) = wallSegment(edge)
    val screenA = worldToScreen(a, camera, zoom, size)
    val screenB = worldToScreen(b, camera, zoom, size)
    val length = (screenB - screenA).getDistance()
    val thickness = TILE_PX * zoom * 0.3f
    val center = (screenA + screenB) / 2f
    val horizontal = edge.side == Side.North || edge.side == Side.South
    val dstSize = if (horizontal) IntSize(length.roundToInt(), thickness.roundToInt()) else IntSize(thickness.roundToInt(), length.roundToInt())
    val dstOffset = IntOffset((center.x - dstSize.width / 2f).roundToInt(), (center.y - dstSize.height / 2f).roundToInt())
    drawImage(bitmap, dstOffset = dstOffset, dstSize = dstSize)
}

/** doc15: "cull to the viewport — draw only visible tiles plus one row of margin." */
private fun visibleTileBounds(map: BattleMap, camera: Offset, zoom: Float, viewport: Size): Pair<IntRange, IntRange> {
    val topLeftWorld = screenToWorld(Offset.Zero, camera, zoom, viewport)
    val bottomRightWorld = screenToWorld(Offset(viewport.width, viewport.height), camera, zoom, viewport)
    val cols = ((topLeftWorld.x / TILE_PX).toInt() - 1).coerceAtLeast(0)..((bottomRightWorld.x / TILE_PX).toInt() + 1).coerceAtMost(map.width - 1)
    val rows = ((topLeftWorld.y / TILE_PX).toInt() - 1).coerceAtLeast(0)..((bottomRightWorld.y / TILE_PX).toInt() + 1).coerceAtMost(map.height - 1)
    return cols to rows
}

private fun DrawScope.drawGrid(map: BattleMap, mapAssets: MapAssets?, camera: Offset, zoom: Float, hazardTint: Map<GridPos, Int> = emptyMap()) {
    val viewport = size
    val (cols, rows) = visibleTileBounds(map, camera, zoom, viewport)
    if (cols.isEmpty() || rows.isEmpty()) return
    fun toScreen(world: Offset) = worldToScreen(world, camera, zoom, viewport)
    val screenTile = TILE_PX * zoom

    // docs/35-wall-background-punch-through.md: drawn first, under everything — floor cells paint
    // opaquely over it in the very next pass below, same as they always have; only WallStyle.Background's
    // wall cells (which paint nothing at all — see the `when` below) ever let it actually show through.
    mapAssets?.background?.let { bg ->
        drawBackgroundImage(
            bg, map.width, map.height, map.backgroundMarginTiles, TILE_PX, zoom,
            screenToWorld = { screenToWorld(it, camera, zoom, viewport) },
            toScreen = ::toScreen,
        )
    }

    // Floor fill drawn before grid lines so a textured cell never paints over the line under it —
    // MapEditorPanel.kt's own drawTerrainCell/grid-line split settled this ordering first, ported
    // here rather than rediscovering it via the same "grid lines missing" bug.
    val floorSheet = mapAssets?.floor
    for (col in cols.first..cols.last) {
        for (row in rows.first..rows.last) {
            val pos = GridPos(col, row)
            if (map.tileAt(pos) == TileType.Wall) continue
            val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
            if (floorSheet != null) {
                drawTexturedCell(floorSheet, col, row, rect)
            } else if (mapAssets?.background != null) {
                // docs/35: "no floor texture" used to mean "nothing drawn here at all" — safe only
                // because the Canvas's own blank backdrop happened to already be PAPER-toned. Once
                // a background image is drawn underneath, that assumption breaks: an untextured
                // floor cell would show the background straight through it. An explicit opaque
                // PAPER fill restores "floor always reads as solid ground" regardless of what's
                // drawn beneath this pass.
                drawRect(color = PAPER, topLeft = rect.topLeft, size = rect.size)
            }
        }
    }

    // docs/63-hazard-tiles.md: a translucent tint over every tile [hazardTint] names — same ordering
    // (after floor, before shadows/grid) `:designer`'s MapCanvas uses for its own preview.
    if (hazardTint.isNotEmpty()) {
        for (col in cols.first..cols.last) {
            for (row in rows.first..rows.last) {
                val pos = GridPos(col, row)
                val tint = hazardTint[pos] ?: continue
                val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                drawRect(Color(tint).copy(alpha = 0.35f), rect.topLeft, rect.size)
            }
        }
    }

    // docs/31-wall-shadow-casting.md: same "before grid lines" ordering as the floor fill above,
    // for the same reason — the faint grid lines stay legible on top instead of getting muddied.
    drawWallShadows(
        isWall = { map.tileAt(it) == TileType.Wall },
        hasWallEdge = map::hasWallEdge,
        cols = cols, rows = rows, tilePx = TILE_PX, zoom = zoom, ink = INK, toScreen = ::toScreen,
    )

    val yTop = toScreen(Offset(0f, rows.first * TILE_PX)).y
    val yBottom = toScreen(Offset(0f, (rows.last + 1) * TILE_PX)).y
    for (col in cols.first..cols.last + 1) {
        val x = toScreen(Offset(col * TILE_PX, 0f)).x
        drawLine(INK_FAINT, Offset(x, yTop), Offset(x, yBottom))
    }
    val xLeft = toScreen(Offset(cols.first * TILE_PX, 0f)).x
    val xRight = toScreen(Offset((cols.last + 1) * TILE_PX, 0f)).x
    for (row in rows.first..rows.last + 1) {
        val y = toScreen(Offset(0f, row * TILE_PX)).y
        drawLine(INK_FAINT, Offset(xLeft, y), Offset(xRight, y))
    }

    // Walls drawn LAST, after grid lines, so they always paint fully over whatever grid line just
    // crossed that cell — previously drawn first, so every grid line was visible on top of a wall
    // (worst inside a hatched wall: drawWallHatch is only sparse hand-drawn strokes with no solid
    // backing of its own, so the grid showed clean through the gaps between strokes even once this
    // was drawn last). An opaque PAPER base fill under the hatch (same background tone used
    // everywhere else) closes those gaps; a flat (non-hatch) wall is already an opaque INK rect.
    //
    // drawWallHatch clips each Wall cell's strokes to that cell's own rect (found live: an earlier
    // whole-viewport "continuous field + punch every floor cell on top" version scanned the entire
    // visible area every frame regardless of how little of it was actually walls, heavy enough to
    // stutter panning/clicking) — no bleed past a wall cell's edge, so floor cells need no special
    // handling here at all, same as before this feature existed.
    when (map.wallStyle) {
        WallStyle.Hatch, WallStyle.Osr -> {
            for (col in cols.first..cols.last) {
                for (row in rows.first..rows.last) {
                    if (map.tileAt(GridPos(col, row)) != TileType.Wall) continue
                    val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                    drawRect(color = PAPER, topLeft = rect.topLeft, size = rect.size)
                }
            }
            val isWall = { pos: GridPos -> map.tileAt(pos) == TileType.Wall }
            if (map.wallStyle == WallStyle.Hatch) {
                drawWallHatch(isWall = isWall, cols = cols, rows = rows, tilePx = TILE_PX, zoom = zoom, ink = INK, toScreen = ::toScreen)
            } else {
                drawWallHatchOsr(lines = map.wallHatchOsr, cols = cols, rows = rows, tilePx = TILE_PX, zoom = zoom, ink = INK, toScreen = ::toScreen)
            }
        }
        WallStyle.Flat -> {
            for (col in cols.first..cols.last) {
                for (row in rows.first..rows.last) {
                    val pos = GridPos(col, row)
                    if (map.tileAt(pos) != TileType.Wall) continue
                    val rect = Rect(toScreen(Offset(col * TILE_PX, row * TILE_PX)), Size(screenTile, screenTile))
                    drawRect(color = INK, topLeft = rect.topLeft, size = rect.size)
                }
            }
        }
        // docs/35-wall-background-punch-through.md: paints nothing at all — the background image
        // drawn at the very top of this function is still sitting there untouched, so a Wall cell
        // simply shows it through, "punched" relative to every floor cell around it (which DID get
        // painted opaque by the floor-fill pass above, same as any other style).
        WallStyle.Background -> Unit
    }
    // Automatic outline around every Wall mass — a no-op visually on a flat wall (same INK color as
    // its own fill) but is what gives a hatched wall the clean solid border authored in :designer,
    // without a WallEdge hand-placed around every hatch region.
    for ((a, b) in wallOutlineSegments(map, cols, rows)) {
        drawLine(INK, toScreen(a), toScreen(b), strokeWidth = 4f * zoom)
    }
    // doc16's thin room-divider walls (WallEdge, layered on top of the whole-cell TileType.Wall
    // above) blocked movement/LoS correctly from the moment the engine gained them, but nothing
    // ever drew them here — a playtest launched from :designer showed an invisible wall.
    map.wallEdges.forEach { edge ->
        if (edge.pos.col !in cols || edge.pos.row !in rows) return@forEach
        val (a, b) = wallSegment(edge)
        drawLine(INK, toScreen(a), toScreen(b), strokeWidth = 4f * zoom)
    }
}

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

private fun GridPos.neighbor(side: Side): GridPos = when (side) {
    Side.North -> copy(row = row - 1)
    Side.South -> copy(row = row + 1)
    Side.East -> copy(col = col + 1)
    Side.West -> copy(col = col - 1)
}

/**
 * Derived, not authored — same as `:designer`'s `MapEditorPanel.kt`'s `wallOutlineSegments`: every
 * side of a whole-tile [TileType.Wall] cell bordering a non-Wall cell *within the map* gets a solid
 * outline, so a painted Wall mass reads as one solid building with a clean border instead of needing
 * a `WallEdge` hand-placed around every hatch region. A side facing off the map is never outlined
 * here — every new map is seeded with a `WallEdge` border (see `MapEditorPanel`'s "+ Create") that
 * already draws that boundary line, and `map.tileAt` treating an out-of-bounds neighbor as Floor
 * used to double it with a second, redundant outline right on top, breaking the seamless hatch
 * transition into the margin background beyond the map's edge. Culled to the visible [cols]/[rows]
 * like `drawWallHatch`.
 */
private fun wallOutlineSegments(map: BattleMap, cols: IntRange, rows: IntRange): List<Pair<Offset, Offset>> {
    val segments = mutableListOf<Pair<Offset, Offset>>()
    for (col in cols) {
        for (row in rows) {
            val pos = GridPos(col, row)
            if (map.tileAt(pos) != TileType.Wall) continue
            for (side in Side.entries) {
                val neighbor = pos.neighbor(side)
                if (!map.inBounds(neighbor)) continue
                if (map.tileAt(neighbor) != TileType.Wall) segments += wallSegment(WallEdge(pos, side))
            }
        }
    }
    return segments
}

/** doc16: "Reachable — dotted ink outline, 8% warm tint" — a faint fill plus a dashed ink border, not a flat color fill. */
private fun DrawScope.drawHighlight(pos: GridPos, camera: Offset, zoom: Float) {
    val topLeft = worldToScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX), camera, zoom, size)
    val tileSize = Size(TILE_PX * zoom, TILE_PX * zoom)
    drawRect(color = INK.copy(alpha = 0.08f), topLeft = topLeft, size = tileSize)
    drawRect(
        color = INK,
        topLeft = topLeft,
        size = tileSize,
        style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))),
    )
}

private val MOVE_HIGHLIGHT_NEAR = Color(0xFF2E7D32) // cheapest reachable tile
private val MOVE_HIGHLIGHT_FAR = Color(0xFFB71C1C) // costs the whole remaining movement budget — same red drawAffectedTile uses

/**
 * A stronger version of [drawHighlight] used only for the Move action's own legal tiles — found
 * live: the shared 8%-tint/dashed-outline highlight reads clearly enough for a handful of attack
 * targets, but a whole movement range covering a dozen-plus tiles washed out to near-invisible on
 * the parchment background. Solid (not dashed) border and roughly 3x the fill alpha; every other
 * action's legal-target highlight is untouched, still drawing via [drawHighlight].
 *
 * docs/55-movement-resource-refactor.md: color itself is now a gradient, not flat ink — [cost]=1
 * reads green, [cost]==[maxCost] (a tile that would spend the whole remaining budget) reads red,
 * everything between linearly interpolated. `maxCost<=1` (a 1-tile budget, or a caster with no
 * movement left at all) has nothing to interpolate across and just reads as the near color.
 */
private fun DrawScope.drawMoveHighlight(pos: GridPos, cost: Int, maxCost: Int, camera: Offset, zoom: Float) {
    val topLeft = worldToScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX), camera, zoom, size)
    val tileSize = Size(TILE_PX * zoom, TILE_PX * zoom)
    val fraction = if (maxCost <= 1) 0f else ((cost - 1).toFloat() / (maxCost - 1).toFloat()).coerceIn(0f, 1f)
    val tint = lerp(MOVE_HIGHLIGHT_NEAR, MOVE_HIGHLIGHT_FAR, fraction)
    drawRect(color = tint.copy(alpha = 0.28f), topLeft = topLeft, size = tileSize)
    drawRect(color = tint, topLeft = topLeft, size = tileSize, style = Stroke(width = 3f))
}

/** docs/27: every tile a multi-target action's shape would actually hit, given the confirmed point — red fill+border, same red the ripple flash/threat hatch already use, drawn under [drawSelectedTile]'s green so the confirmed point itself still reads green on top. */
private fun DrawScope.drawAffectedTile(pos: GridPos, camera: Offset, zoom: Float) {
    val topLeft = worldToScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX), camera, zoom, size)
    val tileSize = Size(TILE_PX * zoom, TILE_PX * zoom)
    val red = Color(0xFFB71C1C)
    drawRect(color = red.copy(alpha = 0.3f), topLeft = topLeft, size = tileSize)
    drawRect(color = red, topLeft = topLeft, size = tileSize, style = Stroke(width = 2f))
}

/**
 * A pulsing gold glow centered behind whoever's turn it is — player or enemy (the old version was a
 * thin green tile outline, easy to miss, and player-only; "hard to notice whose turn it is" applies
 * just as much to an enemy's turn). Drawn BEFORE the entity sprite loop in [Board]'s `Canvas` so it
 * sits behind the sprite, not on top of it. [pulse] is a `[0.85, 1.15]`-ish breathing scale factor
 * driven by a `rememberInfiniteTransition` in [Board] — Compose animation state has to live in
 * composition, not inside this `DrawScope` lambda, so it's threaded in as a plain `Float`.
 */
private fun DrawScope.drawActiveTurnGlow(pos: GridPos, camera: Offset, zoom: Float, pulse: Float) {
    val center = worldToScreen(Offset((pos.col + 0.5f) * TILE_PX, (pos.row + 0.5f) * TILE_PX), camera, zoom, size)
    val radius = TILE_PX * zoom * 0.75f * pulse
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(Color(0xFFFFD54F).copy(alpha = 0.55f), Color.Transparent), center = center, radius = radius),
        radius = radius,
        center = center,
    )
}

/** The tile picked in Selection.TargetPicked, before Confirm — a solid green tint+border, deliberately not the dashed ink "Reachable" style so a confirmed-looking pick reads differently from "you could tap here." */
private fun DrawScope.drawSelectedTile(pos: GridPos, camera: Offset, zoom: Float) {
    val topLeft = worldToScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX), camera, zoom, size)
    val tileSize = Size(TILE_PX * zoom, TILE_PX * zoom)
    val green = Color(0xFF2E7D32)
    drawRect(color = green.copy(alpha = 0.25f), topLeft = topLeft, size = tileSize)
    drawRect(color = green, topLeft = topLeft, size = tileSize, style = Stroke(width = 3f))
}

/** doc16's visual spec for the threat overlay: "Enemy threat — Diagonal hatch, only while the threat overlay is on." */
private fun DrawScope.drawThreatHatch(pos: GridPos, camera: Offset, zoom: Float) {
    val topLeft = worldToScreen(Offset(pos.col * TILE_PX, pos.row * TILE_PX), camera, zoom, size)
    val tileSize = TILE_PX * zoom
    val color = Color(0xFFB71C1C).copy(alpha = 0.5f)
    clipRect(topLeft.x, topLeft.y, topLeft.x + tileSize, topLeft.y + tileSize) {
        val step = tileSize / 4f
        for (i in -3..3) {
            val offset = i * step
            drawLine(
                color = color,
                start = Offset(topLeft.x + offset, topLeft.y + tileSize),
                end = Offset(topLeft.x + offset + tileSize, topLeft.y),
                strokeWidth = 2f,
            )
        }
    }
}

/** Fog of war — drawn last so it covers terrain, props, highlights and entities alike on any tile never revealed. */
private fun DrawScope.drawFogOfWar(map: BattleMap, revealedTiles: Set<GridPos>, camera: Offset, zoom: Float) {
    if (!map.fogOfWar) return
    val viewport = size
    val (cols, rows) = visibleTileBounds(map, camera, zoom, viewport)
    if (cols.isEmpty() || rows.isEmpty()) return
    val tileSize = Size(TILE_PX * zoom, TILE_PX * zoom)
    for (col in cols) {
        for (row in rows) {
            val pos = GridPos(col, row)
            if (pos in revealedTiles) continue
            val topLeft = worldToScreen(Offset(col * TILE_PX, row * TILE_PX), camera, zoom, viewport)
            drawRect(color = INK, topLeft = topLeft, size = tileSize)
        }
    }
}

/**
 * docs/23-sprite-rendering.md: draws [sprite] when the entity's archetype has one, the original
 * flat-colored circle otherwise — a real, permanent fallback, not a loading placeholder. 256px
 * source art doesn't divide cleanly into either the pipeline's 64px logical tile or this board's own
 * `TILE_PX`, so this deliberately doesn't chase doc16's "integer physical scale only" rule for these
 * assets — drawn at a fixed fraction of the tile with normal bitmap filtering instead.
 */
/**
 * A dead entity swaps its normal sprite for [gravestoneSprite] and draws at full opacity — the
 * fade to [DOWNED_ALPHA] (`Director.kt`'s `GameEvent.Downed` beat) used to be the ONLY visual a
 * corpse got ("Died carries no visual of its own"), leaving it a dim copy of its living self; a
 * gravestone is a deliberate marker, not a fading one, so it ignores `entity.alpha` entirely.
 * Falls back to the normal fade-y sprite/circle path when [isDead] is true but no gravestone
 * asset loaded (e.g. still loading), same missing-asset-is-never-a-crash contract as elsewhere.
 */
private fun DrawScope.drawEntity(entity: VisualEntity, color: Color, sprite: ImageBitmap?, gravestoneSprite: ImageBitmap?, isDead: Boolean, camera: Offset, zoom: Float) {
    val center = worldToScreen(entity.pos.value, camera, zoom, size)
    val useGravestone = isDead && gravestoneSprite != null
    val drawSprite = if (useGravestone) gravestoneSprite else sprite
    val alpha = if (useGravestone) 1f else entity.alpha.value
    if (drawSprite != null) {
        val footprint = TILE_PX * zoom * 0.9f * entity.scale.value
        val topLeft = center - Offset(footprint / 2f, footprint / 2f)
        drawImage(
            image = drawSprite,
            dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
            dstSize = IntSize(footprint.roundToInt(), footprint.roundToInt()),
            alpha = alpha,
        )
    } else {
        drawCircle(
            color = color,
            radius = TILE_PX * zoom * 0.35f * entity.scale.value,
            center = center,
            alpha = alpha,
        )
    }
}

/**
 * docs/43-status-inspect-and-corner-badge.md: one icon per distinct [StatusId] currently on
 * [entity] (deduplicated — two stacks/sources of the same status still draw one icon, not two),
 * pinned to the top-right corner of its own cell — the first (and usually only) icon sits flush
 * with the corner, additional ones extend leftward so the cluster still reads as "pinned to that
 * corner" regardless of how many statuses are active. Positioned in world-space math off [entity]'s
 * own position, same "stays correct under pan/zoom with no separate tracking" convention every
 * other Board overlay already follows.
 */
private fun DrawScope.drawStatusRow(entity: VisualEntity, statuses: List<StatusId>, statusIcons: Map<StatusId, ImageBitmap>, camera: Offset, zoom: Float) {
    val icons = statuses.distinct().mapNotNull { statusIcons[it] }
    if (icons.isEmpty()) return
    val center = worldToScreen(entity.pos.value, camera, zoom, size)
    val halfTile = TILE_PX * zoom / 2f
    val iconSize = TILE_PX * zoom * 0.32f
    val spacing = iconSize * 0.1f
    var right = center.x + halfTile
    val y = center.y - halfTile
    icons.forEach { icon ->
        val left = right - iconSize
        drawImage(icon, dstOffset = IntOffset(left.roundToInt(), y.roundToInt()), dstSize = IntSize(iconSize.roundToInt(), iconSize.roundToInt()))
        right = left - spacing
    }
}

/** docs/24-projectile-travel-animation.md: a sprite in flight, rotated once for the whole trip — not re-derived per frame, [ProjectileVisual.rotationDegrees] is fixed at launch. */
private fun DrawScope.drawProjectile(projectile: ProjectileVisual, camera: Offset, zoom: Float) {
    val center = worldToScreen(projectile.pos.value, camera, zoom, size)
    val footprint = TILE_PX * zoom * 0.7f
    rotate(degrees = projectile.rotationDegrees, pivot = center) {
        drawImage(
            image = projectile.bitmap,
            dstOffset = IntOffset((center.x - footprint / 2f).roundToInt(), (center.y - footprint / 2f).roundToInt()),
            dstSize = IntSize(footprint.roundToInt(), footprint.roundToInt()),
            alpha = projectile.alpha.value,
        )
    }
}

/** "You resisted this" — [fizzle]'s icon, centered on its current (popping/shrinking) position and scale, faded by [IconFizzleVisual.alpha]. Same `drawImage` shape [drawProjectile] uses, plus the scale. */
private fun DrawScope.drawIconFizzle(fizzle: IconFizzleVisual, camera: Offset, zoom: Float) {
    val center = worldToScreen(fizzle.pos.value, camera, zoom, size)
    val footprint = TILE_PX * zoom * 0.6f * fizzle.scale.value
    drawImage(
        image = fizzle.bitmap,
        dstOffset = IntOffset((center.x - footprint / 2f).roundToInt(), (center.y - footprint / 2f).roundToInt()),
        dstSize = IntSize(footprint.roundToInt(), footprint.roundToInt()),
        alpha = fizzle.alpha.value,
    )
}

/** Real text (matches [drawTelegraph]'s approach) — bold, centered over [overlay]'s current (rising/fading) position. */
private fun DrawScope.drawOverlay(overlay: OverlayVisual, textMeasurer: TextMeasurer, camera: Offset, zoom: Float) {
    val center = worldToScreen(overlay.pos.value, camera, zoom, size)
    val style = TextStyle(color = overlay.color.copy(alpha = overlay.alpha.value), fontSize = (16 * zoom).sp, fontWeight = FontWeight.Bold)
    val layout = textMeasurer.measure(overlay.text, style)
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/** docs/30-hit-telegraph-text.md: real text — bold, centered over [telegraph]'s current (rising/fading) position. Same approach [drawOverlay] now uses for damage/heal numbers. */
private fun DrawScope.drawTelegraph(telegraph: TelegraphVisual, textMeasurer: TextMeasurer, camera: Offset, zoom: Float) {
    val center = worldToScreen(telegraph.pos.value, camera, zoom, size)
    val style = TextStyle(color = telegraph.color.copy(alpha = telegraph.alpha.value), fontSize = (16 * zoom).sp, fontWeight = FontWeight.Bold)
    val layout = textMeasurer.measure(telegraph.text, style)
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/** doc15: "an arc from the original target to the tank" (DamageRedirected) / "a blocked flash on the affected tile" (Fizzled, Rejection.Blocked). */
private fun DrawScope.drawMarker(marker: Marker, camera: Offset, zoom: Float) {
    when (marker) {
        is Marker.Arc -> drawLine(
            color = INK,
            start = worldToScreen(marker.from, camera, zoom, size),
            end = worldToScreen(marker.to, camera, zoom, size),
            strokeWidth = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
        )
        is Marker.TileFlash -> drawRect(
            color = Color(0xFFB71C1C).copy(alpha = 0.35f),
            topLeft = worldToScreen(Offset(marker.pos.col * TILE_PX, marker.pos.row * TILE_PX), camera, zoom, size),
            size = Size(TILE_PX * zoom, TILE_PX * zoom),
        )
    }
}

/**
 * Owns the whole live game: state, the persistent [AnimationPlayer] (never `close()`d — this is
 * the "keeps taking new enqueue() calls across a whole session" case the player's own doc comment
 * anticipated), and the player-input loop. A human's turn drives through [Selection]; an AI turn
 * runs to completion automatically via [runAiTurns] with the same perform()/EndTurn calls a human
 * action uses, so there is exactly one code path for "an entity acted," not two.
 *
 * Layout is doc15's portrait anatomy: turn-order strip pinned at top, board in the middle, party
 * bar, then the bottom sheet. Bottom sheet has Peek (name/HP/AP/mana + action bar) and Inspect
 * (tap something outside an active targeting flow — read-only stats/statuses) — Prompt
 * (StepResult.AwaitingInput) is still deferred, nothing in the demo catalog ever triggers it.
 */
