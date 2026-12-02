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
import tech.kloos.kompound.text.KText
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

internal const val TILE_PX = 48f

/** doc16: "integer scale factors" keep pixel art crisp — pan/zoom snaps to these steps, never a free/fractional value. */
const val MIN_ZOOM = 1
/** Mobile touchscreens get 2 extra zoom-in steps over desktop's mouse/trackpad precision — see actuals per platform. */
expect val MAX_ZOOM: Int

/** doc15's "comfortable inner rectangle" — the active entity may roam this middle fraction of the viewport before the camera nudges to keep it in view. */
internal const val CAMERA_DEAD_ZONE_MARGIN = 0.2f

/** How much of the viewport an AI actor+target pair must fit within (screen px, at current zoom) before the camera frames both instead of prioritising the target — doc15's "if they do not both fit, prioritise the target." */
internal const val AI_FRAME_FIT_FRACTION = 0.7f


/**
 * doc15's Idle -> ActionSelected -> TargetPicked -> Confirm state machine, the actual player-
 * facing loop that was missing entirely before this: :app used to precompute a whole scripted
 * battle and hand [App] a fixed events/finalState pair to replay. Nothing called
 * legalTargets/canPerform/preview/perform in response to input. This is that loop, for real.
 */
private sealed interface Selection {
    data object None : Selection
    data class ActionPicked(val actionId: ActionId, val legal: Set<GridPos>) : Selection
    data class TargetPicked(val actionId: ActionId, val ctx: ActionCtx, val preview: PreviewResult) : Selection

    // docs/Knight-rework: a SingleEntity action authored with Targeting.maxTargets > 1 (e.g. a cleave
    // that hits several individually-chosen enemies, not one AoE shape resolved from a single tapped
    // point) routes here instead of straight to TargetPicked — each legal tap toggles that entity in
    // or out of [picked] (bounded by maxTargets) rather than confirming immediately, since there's no
    // single "the tile" to re-tap for the usual tap-again-to-confirm gesture. Confirms/cancels via its
    // own HUD buttons instead — see the Selection.MultiTargetPicking branches in onTileTap/the HUD.
    data class MultiTargetPicking(val actionId: ActionId, val legal: Set<GridPos>, val picked: List<EntityId>) : Selection
}


@Composable
fun App(initialState: GameState, catalog: Catalog, onEncounterEnd: (GameState) -> Unit = {}, onOpenSettings: () -> Unit = {}, onOpenInventory: () -> Unit = {}, onOpenGuide: () -> Unit = {}, settings: GameplaySettings = GameplaySettings()) {
    var state by remember { mutableStateOf(initialState) }
    var ended by remember { mutableStateOf(false) }
    // docs: a win no longer tears the encounter down immediately — the player can keep exploring
    // the (now-safe) map to collect chests first, same free-roam movement pre-combat exploration
    // already uses (nothing about exploreMoveTo/openLootIfAny is combat-specific). A defeat still
    // ends immediately below; there's nothing left to explore for after a wipe.
    var victoryPending by remember { mutableStateOf(false) }
    // Guards runAiTurns() against running twice concurrently — belt-and-suspenders for the
    // explicit mount-time kickoff added below, which can otherwise race the existing
    // LaunchedEffect(state.inCombat, isHumanTurn) on the very first composition.
    var aiTurnBusy by remember { mutableStateOf(false) }
    val world = remember { VisualWorld(initialState, TILE_PX) }
    // GameplaySettings.animationSpeed's own doc comment: the one global dial for every beat's
    // duration, synced into the plain (non-Compose-State) VisualWorld.speed field a beat reads at
    // play time — LaunchedEffect (not a bare assignment in the composable body) since this is a
    // side effect, and re-keying on the value itself means it's a no-op every recomposition that
    // didn't actually change it.
    LaunchedEffect(settings.animationSpeed) { world.speed = settings.animationSpeed }
    // Real bug found live: a summoned entity (Effect.SpawnEntity, mid-encounter) rendered as a
    // plain gray circle forever — colors/sprites were both keyed off `initialState.entities`, on
    // the (turned out false) assumption that "archetype roster is fixed for the encounter's
    // duration." Keyed on the LIVE entity roster instead (`state.entities`, not `initialState`),
    // via each entity's own id/archetype so the memoized value only actually recomputes when the
    // roster changes (a spawn/destroy), not on every HP/position tick.
    val colors = remember(state.entities.map { it.id }) { state.entities.associate { it.id to colorFor(it.actor?.faction) } }
    // docs/23-sprite-rendering.md: re-keyed from archetype to EntityId so Board/TurnOrderStrip can
    // look up by id exactly like `colors` already does, without needing a `state`/`catalog`
    // reference of their own.
    val spritesByArchetype by produceState<Map<ArchetypeId, ImageBitmap>>(initialValue = emptyMap(), state.entities.map { it.archetype }.distinct(), catalog) {
        value = loadEntitySprites(state.entities, catalog)
    }
    val sprites = remember(spritesByArchetype, state.entities.map { it.id }) {
        state.entities.mapNotNull { e -> spritesByArchetype[e.archetype]?.let { e.id to it } }.toMap()
    }
    // Shared across every archetype (not per-entity like spritesByArchetype above) — one asset,
    // loaded once per encounter, same as the other one-off manifest lookups here (actionIcons/statusIcons).
    val gravestoneSprite by produceState<ImageBitmap?>(initialValue = null) {
        value = GameAssetManifest.load().prop(GRAVESTONE_ASSET_ID)?.let { GameSpriteLoader.load(it.file) }
    }
    // docs/25-action-selection-ui.md: every action's icon, loaded once per catalog (the whole
    // catalog is fixed for the encounter, same reasoning as spritesByArchetype above) — not just
    // the active entity's own action set, since Details can be swiped open for any of them.
    val actionIcons by produceState<Map<ActionId, ImageBitmap>>(initialValue = emptyMap(), catalog) {
        value = loadActionIcons(catalog.actions.keys.toList(), catalog)
    }
    // docs/40-status-icons.md
    val statusIcons by produceState<Map<StatusId, ImageBitmap>>(initialValue = emptyMap(), catalog) {
        value = loadStatusIcons(catalog)
    }
    val log = remember { mutableStateListOf<LogEntry>() }
    // Isolates one bad beat from killing the whole (once-per-encounter, see LaunchedEffect below)
    // player coroutine — see AnimationPlayer.playSafely's own doc comment for the real hang this
    // fixes. Logged rather than silently swallowed so a genuinely broken beat is still visible.
    val player = remember { AnimationPlayer(world, onBeatError = { e -> log.add(0, LogEntry("Animation error: ${e.message ?: e::class.simpleName}", LogCategory.Info)) }) }
    var logOpen by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Selection>(Selection.None) }
    var inspected by remember { mutableStateOf<EntityId?>(null) }
    // docs/25: which action's Details view is open, if any — independent of [selection] entirely,
    // swiping a card never starts targeting.
    var detailsActionId by remember { mutableStateOf<ActionId?>(null) }
    // Which of the player's own units exploration mode is currently walking around — irrelevant
    // (and unused) once state.inCombat, where the normal turn-order Selection flow takes over.
    // Defaults to the first party member (same "first party member in turn order" rule
    // VisualWorld's own initialCameraFocus already uses for where the camera starts) rather than
    // null, so a tile tap works immediately on entering exploration — previously the player always
    // had to tap their own character first before a tile tap did anything.
    var exploringSelectedId by remember { mutableStateOf(initialState.turn.order.firstOrNull { initialState.byId[it]?.actor?.faction == Faction.Player }) }
    var viewportSize by remember { mutableStateOf(Size.Zero) }
    var threatOverlayOn by remember { mutableStateOf(false) }
    // Set by a disabled ActionCard's tap (ActionGrid below); PartyBar bounces the matching AP/mana/
    // movement display on the active entity's own column, then clears this back to null.
    var resourceBounce by remember { mutableStateOf<ResourceBounce?>(null) }
    // docs/55-movement-resource-refactor.md: a real second control surface, not a repurposed
    // action-bar tap — completely independent of [selection]/the ActionPicked-TargetPicked confirm
    // flow, which stays exactly as-is for every ordinary ability. On while it's on, every legal
    // move tile is highlighted and a single tap performs the move immediately, no confirm step.
    var moveMode by remember { mutableStateOf(false) }
    // Session-local undo, deliberately NOT part of GameState (docs/55: a save/reload losing an
    // in-progress undo window is an acceptable simplification, not something the engine or a
    // replay ever needs to reproduce). Non-null only while the CURRENT uninterrupted move sequence
    // could still be undone — cleared the moment anything beyond pure repositioning happens.
    var moveUndoSnapshot by remember { mutableStateOf<GameState?>(null) }
    val scope = rememberCoroutineScope()
    // Start with the whole map in view: the largest integer zoom (doc16 keeps zoom on integer steps
    // so pixel art stays crisp) at which the map still fits the board viewport, camera on its centre.
    // Once per battle — after this the player's pan/zoom and the follow-camera own the view.
    LaunchedEffect(viewportSize != Size.Zero) {
        if (viewportSize == Size.Zero) return@LaunchedEffect
        val fit = minOf(viewportSize.width / (state.map.width * TILE_PX), viewportSize.height / (state.map.height * TILE_PX))
        world.zoom.snapTo(fit.toInt().coerceIn(MIN_ZOOM, MAX_ZOOM).toFloat())
        world.camera.snapTo(Offset(state.map.width * TILE_PX / 2f, state.map.height * TILE_PX / 2f))
    }
    // Reloads only when the map itself changes (a new encounter), not on every state update within
    // one — floorTexture/wallHatch/props are static for the battle, same as BattleMap's terrain.
    val mapAssets by produceState<MapAssets?>(initialValue = null, state.map) {
        value = loadMapAssets(state.map, state.lootPlacements.map { it.loot }.toSet(), catalog)
    }

    // doc15: "a toggle that hatches every tile an enemy could reach and attack next turn" —
    // recomputed only when the toggle flips or the game state actually changes, not on every
    // camera/zoom-driven recomposition.
    val threatTiles = remember(state, threatOverlayOn) {
        if (threatOverlayOn) allThreatenedTiles(state, Faction.Enemy, catalog) else emptySet()
    }

    // doc15 Camera: "never moves while the player is in ActionSelected or TargetPicked."
    val canPan = selection is Selection.None

    LaunchedEffect(Unit) { player.run() }

    /** doc15 Camera: "follows the active entity, but only when it leaves a comfortable inner rectangle." */
    suspend fun followIfNeeded(entityWorldPos: Offset) {
        if (viewportSize == Size.Zero) return
        val zoom = world.zoom.targetValue
        val camera = world.camera.targetValue
        val screenPos = worldToScreen(entityWorldPos, camera, zoom, viewportSize)
        val left = viewportSize.width * CAMERA_DEAD_ZONE_MARGIN
        val right = viewportSize.width * (1f - CAMERA_DEAD_ZONE_MARGIN)
        val top = viewportSize.height * CAMERA_DEAD_ZONE_MARGIN
        val bottom = viewportSize.height * (1f - CAMERA_DEAD_ZONE_MARGIN)
        val dx = when {
            screenPos.x < left -> screenPos.x - left
            screenPos.x > right -> screenPos.x - right
            else -> 0f
        }
        val dy = when {
            screenPos.y < top -> screenPos.y - top
            screenPos.y > bottom -> screenPos.y - bottom
            else -> 0f
        }
        if (dx != 0f || dy != 0f) world.camera.animateTo(camera + Offset(dx, dy) / zoom)
    }

    // snapshotFlow, not a plain LaunchedEffect(activeId) — the active entity's own VisualEntity.pos
    // keeps changing smoothly for the whole duration of a move animation, and the camera has to
    // track every frame of that, not just jump once when the active entity itself changes.
    LaunchedEffect(Unit) {
        snapshotFlow {
            val id = state.turn.order.getOrNull(state.turn.activeIndex)
            id?.let { world.entities[it]?.pos?.value }
        }.collect { pos ->
            if (pos != null && canPan) followIfNeeded(pos)
        }
    }

    /** doc15 Camera: "during AI turns, pans to keep both the actor and its target on screen; if they do not both fit, prioritise the target." */
    suspend fun frameActorAndTarget(actorPos: GridPos, targetPos: GridPos) {
        if (viewportSize == Size.Zero) return
        val zoom = world.zoom.targetValue
        val actorWorld = actorPos.toOffset(TILE_PX)
        val targetWorld = targetPos.toOffset(TILE_PX)
        val screenDelta = (targetWorld - actorWorld) * zoom
        val fits = abs(screenDelta.x) < viewportSize.width * AI_FRAME_FIT_FRACTION &&
            abs(screenDelta.y) < viewportSize.height * AI_FRAME_FIT_FRACTION
        val focus = if (fits) (actorWorld + targetWorld) / 2f else targetWorld
        world.camera.animateTo(focus)
    }

    suspend fun applyStep(result: StepResult): Boolean = when (result) {
        is StepResult.Completed -> {
            // Formatted against the PRE-update `state` — fine for entity-name resolution (archetype
            // never changes mid-encounter), and the only state that's actually in scope here; the
            // resolver's own final state isn't assigned to `state` until after this loop.
            result.resolver.emitted.forEach { event -> formatEvent(event, state, catalog)?.let { log.add(0, it) } }
            player.enqueue(result.resolver.emitted.flatMap { choreograph(it, state, catalog, settings) })
            player.awaitDrained()
            // Recompute fog every completed step, not just on movement — any state change could
            // shift who's alive/where. No-op-safe: returns the same instance when nothing's newly
            // visible. updateEngagedEnemies alongside it means a kill that leaves no engaged enemy
            // alive (and nothing new spotted) naturally drops state.inCombat back to false here —
            // `:ui` picks that up on the next recomposition and returns to exploration mode.
            val updated = updateEngagedEnemies(updateRevealedTiles(result.resolver.state))
            world.settle(updated)
            state = updated
            // docs/11-run-state.md's encounter handoff needs a real "combat is over" signal to call
            // finishEncounter from — nothing previously stopped the turn loop once one side was
            // wiped, so a boss kill (or a party wipe) just kept dealing out empty enemy turns forever.
            // Victory defers the actual handoff to the player tapping "End Stage" (bottom sheet,
            // below) instead of firing it here — a defeat has nothing left to explore for, so it
            // still ends immediately.
            if (!ended && !victoryPending) {
                when (state.combatOutcome()) {
                    CombatOutcome.PlayerDefeat -> { ended = true; onEncounterEnd(state) }
                    CombatOutcome.PlayerVictory -> victoryPending = true
                    null -> Unit
                }
            }
            true
        }
        is StepResult.Rejected -> {
            log.add(0, LogEntry("rejected: ${result.reasons}", LogCategory.Blocked))
            false
        }
        is StepResult.AwaitingInput -> {
            // A human-facing reaction prompt isn't built yet — no Reaction-cost action exists in
            // the demo catalog, so this never actually fires; logged rather than silently dropped
            // in case content changes that.
            log.add(0, LogEntry("awaiting a decision (not supported yet): ${result.request}", LogCategory.Info))
            false
        }
    }

    // docs/55-movement-resource-refactor.md: the Move-toggle's one-tap-no-confirm dispatch — a
    // separate path from perform()-via-Selection.TargetPicked, but the exact same engine call
    // underneath (canPerform/perform/MoveAlong), just skipped straight to instead of gated behind
    // a second confirm tap. `activeId`/`moveActionId` are captured as params rather than read from
    // the enclosing closure so this reads correctly however they're in scope at the call site.
    suspend fun performMove(mover: EntityId, moveId: ActionId, pos: GridPos) {
        val preMoveState = state
        val ctx = ActionCtx(mover, emptyList(), point = pos)
        val result = perform(state, mover, moveId, ctx, catalog)
        val completed = applyStep(result)
        if (completed && result is StepResult.Completed) {
            // First move of a fresh sequence: only capture the "before" snapshot once — a chain of
            // several consecutive moves (nothing else happened in between) all revert together to
            // wherever the FIRST one of them started, not the last.
            if (moveUndoSnapshot == null) moveUndoSnapshot = preMoveState
            // Anything beyond pure repositioning — a fired trigger's own effects, a provoked
            // reaction, a granted follow-up — forfeits Back for this sequence (docs/55: "as long as
            // no action has been taken," and a fired trigger/reaction counts as one even though the
            // MOVER didn't spend anything). ActionStarted/MoveStepped/ResourcesSpent are the only
            // events a pure move ever emits on its own.
            val pureMoveEventTypes = setOf(GameEvent.ActionStarted::class, GameEvent.MoveStepped::class, GameEvent.ResourcesSpent::class)
            if (result.resolver.emitted.any { it::class !in pureMoveEventTypes }) moveUndoSnapshot = null
        }
    }

    /**
     * Exploration-mode movement (before [GameState.inCombat]) — no AP, no turn order, no
     * resolver/perform() pipeline: [entityId] just walks the full path to [destination] one hop at
     * a time, checking after every single hop whether an enemy just became revealed. The walk stops
     * dead the instant that happens — the player reacts to a mid-walk ambush, not to something that
     * already fully happened by the time they see it. `world.entities[entityId]?.pos?.animateTo`
     * mirrors Director.kt's own `walk()` beat (private to that file, so reimplemented inline here
     * rather than reused) — each hop's animation finishing is what paces the loop, no extra delay().
     *
     * docs/36-map-triggers.md: after each hop also checks [fireTriggerIfAny] — unlike the enemy-
     * spotted check, a fired trigger doesn't stop the walk by itself; its own effects (spawning an
     * enemy, etc.) are what can put the party into combat, checked right after via the same
     * `moved.inCombat` early-return the enemy-spotted case already uses.
     *
     * docs/37-lootable-containers.md: also checks [openLootIfAny] — a pure state flip (no effects to
     * run), so it's applied directly rather than through [applyStep]/the resolver.
     */
    suspend fun exploreMoveTo(entityId: EntityId, destination: GridPos) {
        val origin = state.byId[entityId]?.pos ?: return
        val path = findPath(origin, destination, state.map, state.blockingOccupancy, openGates = state.openGates) ?: return
        for (hop in path) {
            world.entities[entityId]?.pos?.animateTo(hop.toOffset(TILE_PX), tween(world.scaled(180)))
            var moved = updateEngagedEnemies(updateRevealedTiles(moveEntityTo(state, entityId, hop)))
            state = moved
            if (canPan) followIfNeeded(hop.toOffset(TILE_PX))

            val triggerFire = fireTriggerIfAny(moved, entityId, hop, catalog)
            if (triggerFire != null) {
                applyStep(runResolver(Resolver(triggerFire.first, stack = triggerFire.second), catalog))
                moved = state
            }

            val lootOpen = openLootIfAny(moved, entityId, hop)
            if (lootOpen != null) {
                moved = lootOpen.first
                state = moved
                val name = catalog.lootDef(lootOpen.second.loot).name.ifBlank { lootOpen.second.loot.raw }
                log.add(0, LogEntry("Found $name.", LogCategory.Info))
            }

            if (moved.inCombat) {
                state = beginCombat(moved, catalog)
                log.add(0, LogEntry("An enemy spots you!", LogCategory.Info))
                exploringSelectedId = null
                return
            }
        }
    }

    suspend fun endTurn(who: EntityId) {
        if (state.combatOutcome() != null) return
        applyStep(runResolver(Resolver(state, stack = listOf(Effect.EndTurn(who))), catalog))
    }

    // docs/55-movement-resource-refactor.md follow-up: a hard backstop against a runaway loop
    // (e.g. misconfigured content granting a zero-cost, always-legal action) — not a real design
    // knob, just insurance. `AiProfileDef.multiActionTurn` is the actual designer-facing control.
    val MAX_AI_ACTIONS_PER_TURN = 8

    /** Runs every consecutive AI-controlled turn to completion, handing control back once the active entity is human (or nothing is left to do). */
    suspend fun runAiTurns() {
        if (aiTurnBusy) return
        aiTurnBusy = true
        try {
            while (true) {
                if (state.combatOutcome() != null) return
                val activeId = state.turn.order.getOrNull(state.turn.activeIndex) ?: return
                val active0 = state.byId[activeId] ?: return
                if (active0.actor?.controller is Controller.Human) return
                if ((active0.health?.current ?: 1) > 0) {
                    val profile = catalog.aiProfileOrDefault(catalog.archetype(active0.archetype).aiProfile)
                    var actionsTaken = 0
                    var loggedHidden = false
                    while (true) {
                        val active = state.byId[activeId] ?: break
                        // Failsafe against a stuck decision-and-animate cycle (a hung/never-resolving
                        // beat, or any future one-off bug) leaving the whole game permanently
                        // unplayable — see AnimationPlayer.playSafely for the specific hang this was
                        // written to catch (one exception permanently killing the player coroutine,
                        // now fixed there too; this timeout is deliberate defense in depth on top of
                        // that fix, not a substitute for it). `acted` is null only on timeout.
                        val acted = withTimeoutOrNull(settings.aiTurnTimeoutSeconds * 1000L) {
                            val decision = chooseAction(state, activeId, catalog)
                            if (decision == null) {
                                if (!loggedHidden && actionsTaken == 0 && active.pos != null && active.pos !in state.revealedTiles && state.map.fogOfWar) {
                                    // Mirrors ChooseAction.kt's own fog gate exactly, so this only fires when
                                    // that's actually why nothing happened, not for a generic "no legal move" pass.
                                    log.add(0, LogEntry("${catalog.archetype(active.archetype).name} remains hidden.", LogCategory.Info))
                                    loggedHidden = true
                                }
                                return@withTimeoutOrNull false
                            }
                            val actorPos = active.pos
                            val targetPos = decision.ctx.targets.firstOrNull()?.let { state.byId[it]?.pos } ?: decision.ctx.point
                            if (actorPos != null && targetPos != null) frameActorAndTarget(actorPos, targetPos)
                            applyStep(perform(state, activeId, decision.actionId, decision.ctx, catalog))
                            actionsTaken++
                            true
                        }
                        if (acted == null) {
                            log.add(0, LogEntry("${catalog.archetype(active.archetype).name} took too long to act — ending its turn.", LogCategory.Info))
                            break
                        }
                        if (!acted) break
                        if (!profile.multiActionTurn || actionsTaken >= MAX_AI_ACTIONS_PER_TURN) break
                        if (state.combatOutcome() != null) break
                    }
                }
                endTurn(activeId)
            }
        } finally {
            aiTurnBusy = false
        }
    }

    val activeId = state.turn.order.getOrNull(state.turn.activeIndex)
    val active = activeId?.let { state.byId[it] }
    val isHumanTurn = active?.actor?.controller is Controller.Human
    // `Path` targeting is the engine's own marker for "this is a movement action" — the resolver's
    // MoveAlong handling is triggered by the targeting mode itself, not an authored effect (same
    // reasoning :designer's DefaultContent.kt uses for its "move" action). Tapping the active
    // entity's own tile is a shortcut for whichever of its actions is Path-targeted, instead of a
    // separate action-bar button — see onTileTap/the action bar below.
    val moveActionId = active?.allActions(catalog)?.firstOrNull { catalog.actionDef(it).targeting.mode == TargetMode.Path }
    // docs/55-movement-resource-refactor.md: a new active entity never inherits the previous one's
    // move-mode-on state or undo window — moving in someone else's shoes makes no sense, and the
    // snapshot itself would point at a GameState from before this entity even started its turn.
    LaunchedEffect(activeId) {
        moveMode = false
        moveUndoSnapshot = null
    }

    // Every prior demo/test fixture happened to start on a human's turn, so runAiTurns() only ever
    // needed a reactive trigger from the human's own "End Turn" button. A real startEncounter's
    // initiative roll has no such bias — when it rolls an AI-controlled entity first, nothing had
    // ever kicked off its turn, and the board just sat on "Enemy turn..." forever.
    //
    // Player-reported regression: the LaunchedEffect below is supposed to cover this turn-1 case
    // "for free" (any LaunchedEffect fires once on first composition, regardless of its keys) —
    // but it was observed NOT firing reliably when the very first turn is an enemy's, while the
    // player-goes-first case always worked. Rather than chase that race blind, this Unit-keyed
    // effect is a second, independent guarantee: LaunchedEffect(Unit) is unconditionally launched
    // exactly once, the first time this composable enters composition, with no key-recomposition
    // subtlety for anything to race. runAiTurns()'s own aiTurnBusy guard (above) makes it safe if
    // this and the effect below both decide to call it around the same time.
    LaunchedEffect(Unit) {
        if (state.inCombat && !isHumanTurn) runAiTurns()
    }
    //
    // Keyed on isHumanTurn (a derived boolean), NOT activeId/round directly — found live: keying on
    // activeId/round meant EVERY enemy-to-enemy turn handoff inside runAiTurns()'s own while loop
    // (which calls endTurn(), advancing activeIndex/round) changed this effect's own restart keys,
    // so Compose cancelled and relaunched the coroutine mid-loop on every single AI turn transition.
    // If that cancellation landed inside applyStep's player.awaitDrained() before `state` had been
    // reassigned, the in-flight enemy action was silently dropped entirely — "the enemy does
    // nothing," non-deterministically, depending on exactly where the race landed (worse on a cold
    // JIT/dispatcher, which is why it read as "sometimes fixes itself once warmed up"). isHumanTurn
    // only actually flips at a genuine human<->AI control handoff — never between two consecutive
    // AI turns — so runAiTurns()'s own while loop now runs to completion uninterrupted.
    LaunchedEffect(state.inCombat, isHumanTurn) {
        // Before combat starts, turn order/AP don't apply at all (exploration mode instead) —
        // enemies stay put rather than getting a cold-start runAiTurns() pass through initiative
        // order the moment the encounter loads.
        if (!state.inCombat) return@LaunchedEffect
        if (activeId == null) return@LaunchedEffect
        if (isHumanTurn) {
            // AI turns already get a hard camera move every action via frameActorAndTarget() below;
            // a human turn had nothing equivalent — only the passive dead-zone nudge in the
            // snapshotFlow above, which does nothing if the human's (stationary, since they haven't
            // acted yet) token already happens to sit inside the dead zone, e.g. after the camera was
            // last left framing a distant enemy fight. Center on the new active human explicitly,
            // same animateTo the "centre on active" button already uses, so a player's turn is
            // always brought on screen the same way an AI's already is.
            if (canPan) active.pos?.let { pos -> world.camera.animateTo(pos.toOffset(TILE_PX)) }
        } else {
            runAiTurns()
        }
    }

    // docs/55-movement-resource-refactor.md: recomputed from the CURRENT position every
    // recomposition (same "no memoization needed, legalTargets is cheap" precedent every other
    // Selection-driven highlight here already follows) — moving updates this for free on the very
    // next recomposition, no separate "recompute after a move" step anywhere. Per-tile cost (not
    // just the legal set) drives the move-highlight's green->red gradient below.
    val moveTileCosts: Map<GridPos, Int>
    val moveBudget: Int
    if (moveMode && isHumanTurn && moveActionId != null) {
        val moveDef = catalog.actionDef(moveActionId)
        moveTileCosts = pathMoveCosts(state, activeId!!, moveDef)
        moveBudget = pathMoveBudget(state, activeId, moveDef)
    } else {
        moveTileCosts = emptyMap()
        moveBudget = 0
    }
    val moveLegalTiles = moveTileCosts.keys

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(PAPER)) {
        // doc15: the board is a flex viewport (pan+zoom, culled), not sized to the map. BoxWithConstraints
        // gives Board's Canvas an explicit dp size matching the available space, rather than
        // `Modifier.weight(1f)` directly on the Canvas: a Row-weighted Canvas used to draw fine but its
        // pointer-input hit-test bounds silently didn't match its rendered bounds, so every tap was
        // dropped (a Compose Desktop/Skiko quirk in this dev environment, found by empirical isolation —
        // a plain fixed-size Canvas elsewhere in the same window received clicks correctly, the same
        // Canvas under `weight(1f)` never did). An ancestor claiming leftover space via weight(), like
        // this Box, is fine — only the Canvas itself may never carry weight() directly.
        //
        // The turn strip is drawn INSIDE this same Box, on top of the Board, rather than as its own
        // row above it (per the user's explicit ask) — it no longer shrinks the board's own viewport
        // height, it just floats over the top of it.
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Board(
                map = state.map,
                mapAssets = mapAssets,
                world = world,
                colors = colors,
                sprites = sprites,
                deadEntities = state.entities.filter { (it.health?.current ?: 1) <= 0 }.map { it.id }.toSet(),
                gravestoneSprite = gravestoneSprite,
                legalTiles = if (moveMode) emptySet() else when (val sel = selection) {
                    is Selection.ActionPicked -> sel.legal
                    is Selection.MultiTargetPicking -> sel.legal
                    else -> emptySet()
                },
                moveTileCosts = moveTileCosts,
                moveBudget = moveBudget,
                threatTiles = threatTiles,
                // docs/27: every tile a multi-target action's shape would hit, given the confirmed
                // point — Shape.Single is excluded (its "affected" tile is just the point itself,
                // already shown green by selectedTile below, a red ring around it would say nothing new).
                affectedTiles = run {
                    val targetPicked = selection as? Selection.TargetPicked ?: return@run emptySet()
                    val point = targetPicked.ctx.point ?: return@run emptySet()
                    val shape = catalog.actionDef(targetPicked.actionId).targeting.shape
                    if (shape is Shape.Single) return@run emptySet()
                    val casterPos = state.byId[targetPicked.ctx.caster]?.pos ?: return@run emptySet()
                    tilesInShape(casterPos, point, shape, state.map)
                },
                // Any active entity, player or enemy — "hard to notice whose turn it is" applies
                // just as much to an enemy's turn. TurnOrderStrip's own green ring stays
                // player-only (a different, already-fine, always-visible indicator).
                activeTurnTile = if (state.inCombat) active?.pos else null,
                selectedTile = (selection as? Selection.TargetPicked)?.ctx?.point,
                // docs/Knight-rework: every already-picked entity's own tile, shown the same green as
                // TargetPicked's single selectedTile — a separate param rather than folding into it so
                // the ordinary single-target flow above stays untouched.
                selectedTiles = (selection as? Selection.MultiTargetPicking)?.picked
                    ?.mapNotNull { state.byId[it]?.pos }?.toSet() ?: emptySet(),
                // docs/63-hazard-tiles.md: dynamic (state.tileHazards) wins over static
                // (state.map.hazardZones) on the same tile — same precedence hazardAt (:core:rules)
                // resolves gameplay-side, computed here since Board takes flattened data, never a Catalog.
                hazardTint = remember(state.map.hazardZones, state.tileHazards, catalog.hazards) {
                    val static = state.map.hazardZones.flatMap { zone -> zone.tiles.map { it to zone.hazard } }.toMap()
                    val merged = static + state.tileHazards.mapValues { it.value.def }
                    merged.mapValues { (_, hazardId) -> catalog.hazards[hazardId]?.tintColor ?: DEFAULT_HAZARD_TINT }
                },
                canPan = canPan,
                revealedTiles = state.revealedTiles,
                entityPositions = state.entities.mapNotNull { e -> e.pos?.let { e.id to it } }.toMap(),
                lootPlacements = state.lootPlacements,
                openedLoot = state.openedLoot,
                openGates = state.openGates,
                entityStatuses = state.entities.associate { it.id to it.statuses.map { s -> s.def } },
                statusIcons = statusIcons,
                modifier = Modifier.size(maxWidth, maxHeight),
                onViewportSizeChanged = { viewportSize = it },
                // doc15's targeting state machine: ActionPicked -> tap a legal tile -> TargetPicked;
                // TargetPicked -> tap the same (highlighted) tile again -> confirms, perform()s it;
                // TargetPicked -> tap anywhere else -> cancels back to Idle (not a re-inspect — the
                // player already has a pending action, tapping the board again means "never mind");
                // Idle -> tap own char/enemy/cell -> Inspect (whatever's on that tile, or nothing).
                onTileTap = tap@{ pos ->
                    if (!state.inCombat) {
                        // Free-roam: tap any of your own units to select them, then tap a
                        // destination to walk there — no turn order, no AP, see exploreMoveTo.
                        val occupant = state.occupancy[pos]?.let { state.byId[it] }
                        if (occupant != null && occupant.actor?.faction == Faction.Player) {
                            exploringSelectedId = occupant.id
                            inspected = null
                        } else {
                            val mover = exploringSelectedId
                            if (mover != null) {
                                scope.launch { exploreMoveTo(mover, pos) }
                            } else if (!state.map.fogOfWar || pos in state.revealedTiles) {
                                inspected = state.occupancy[pos]
                            }
                        }
                        return@tap
                    }
                    // docs/55-movement-resource-refactor.md: move-mode is checked before the
                    // ordinary Selection state machine at all — the two are mutually exclusive
                    // (entering one clears the other, see the Move toggle button below), so this
                    // ordering is a formality more than a real race, but it keeps move-mode's own
                    // one-tap-no-confirm dispatch entirely out of Selection's way.
                    if (moveMode) {
                        when {
                            pos == active?.pos -> moveMode = false // tap own tile again = cancel
                            pos in moveLegalTiles -> scope.launch { performMove(activeId!!, moveActionId!!, pos) }
                            // else: not a legal destination — no-op, stay in move-mode. Deliberately
                            // not falling through to Inspect; an errant tap while aiming a move
                            // shouldn't open an unrelated panel.
                        }
                        return@tap
                    }
                    when (val sel = selection) {
                        is Selection.ActionPicked -> {
                            if (pos !in sel.legal) return@tap
                            val def = catalog.actionDef(sel.actionId)
                            val targets = affectedBy(state, def, activeId!!, pos)
                            val ctx = ActionCtx(activeId, targets, point = pos)
                            selection = Selection.TargetPicked(sel.actionId, ctx, preview(state, activeId, sel.actionId, ctx, catalog))
                        }
                        is Selection.TargetPicked -> {
                            if (pos == sel.ctx.point) {
                                scope.launch {
                                    applyStep(perform(state, activeId!!, sel.actionId, sel.ctx, catalog))
                                    selection = Selection.None
                                }
                            } else {
                                selection = Selection.None
                            }
                        }
                        // docs/Knight-rework: no single tile to re-tap for the usual confirm gesture
                        // here — a legal tap toggles that entity in/out of the pick list (ignored past
                        // maxTargets, no bump/feedback needed since the HUD's own counter already
                        // shows the cap being hit), an illegal tap is a no-op (mirrors ActionPicked
                        // above, not TargetPicked's cancel-on-miss — losing an in-progress multi-pick
                        // to one stray tap would be far more costly here). Confirm/Cancel live in the
                        // HUD panel below instead.
                        is Selection.MultiTargetPicking -> {
                            if (pos !in sel.legal) return@tap
                            val entityId = state.occupancy[pos] ?: return@tap
                            val maxTargets = catalog.actionDef(sel.actionId).targeting.maxTargets
                            selection = when {
                                entityId in sel.picked -> sel.copy(picked = sel.picked - entityId)
                                sel.picked.size < maxTargets -> sel.copy(picked = sel.picked + entityId)
                                else -> sel
                            }
                        }
                        Selection.None -> {
                            // Tapping the active human's own tile is a shortcut for entering
                            // move-mode — same as pressing the Move toggle, without needing to reach
                            // for it. Kept alongside the toggle button deliberately (docs/55), not
                            // replaced by it.
                            if (isHumanTurn && moveActionId != null && pos == active.pos) {
                                val movementLeft = active.resources?.movement ?: 0
                                if (movementLeft <= 0) {
                                    // No movement left — same feedback a disabled ActionCard tap
                                    // already gives, just for the movement pip instead of AP's.
                                    resourceBounce = ResourceBounce.Movement
                                } else {
                                    moveMode = true
                                }
                            } else if (!state.map.fogOfWar || pos in state.revealedTiles) {
                                inspected = state.occupancy[pos]
                            } else {
                                inspected = null
                            }
                        }
                    }
                },
            )
            TurnOrderStrip(
                state,
                colors,
                sprites,
                onSelectEntity = { id ->
                    val pos = state.byId[id]?.pos ?: return@TurnOrderStrip
                    scope.launch { world.camera.animateTo(pos.toOffset(TILE_PX)) }
                },
                onOpenLog = { logOpen = true },
                onOpenSettings = onOpenSettings,
                onOpenInventory = onOpenInventory,
                onOpenGuide = onOpenGuide,
                threatOverlayOn = threatOverlayOn,
                onToggleThreat = { threatOverlayOn = !threatOverlayOn },
                modifier = Modifier.align(Alignment.TopStart),
            )
            // Fixed HUD-centered, not world-space — the faceted 3D shape needs room to actually
            // read, unlike an entity token's small on-board footprint. At most one at a time in
            // practice (AttackRolled/SaveRolled beats are Timing.Blocking, so they never overlap).
            world.diceRolls.lastOrNull()?.let { roll ->
                RollCard(overlay = roll, world = world, modifier = Modifier.align(Alignment.Center), sprites = sprites, colors = colors)
            }
            // docs/36-map-triggers.md: a trigger's ShowMessage beat, held here until dismissed.
            world.pendingMessage?.let { message ->
                TextBoxOverlay(message, onDismiss = { world.dismissMessage() }, modifier = Modifier.align(Alignment.Center))
            }
        }
        PartyBar(
            state,
            catalog,
            onEntityClick = { id ->
                // Mirrors onTileTap's own invariant: Inspect only opens from Idle, never mid-
                // targeting (a pending ActionPicked/TargetPicked stays on the board untouched).
                if (selection is Selection.None) {
                    inspected = if (inspected == id) null else id
                }
            },
            activeEntityId = activeId,
            resourceBounce = resourceBounce,
            onBounceConsumed = { resourceBounce = null },
        )

        // Bottom sheet — Peek/Inspect states (doc15). Flush against the party bar directly above
        // it (same PAPER_SHEET tone, no gap between them), so rounded top corners here just
        // exposed the outer PAPER background peeking through the corner cutouts — a real visual
        // glitch found by the user, not a stylistic choice. A hairline ink border reads as a
        // bordered card instead (same technique InkButton already uses), no rounding needed.
        // doc15's collapse-to-half-height chevron handle removed — it ate a whole row for a
        // low-value affordance, and the sheet has no drag-to-resize gesture, only a tap toggle,
        // so it wasn't earning its space (per the user's explicit ask). Always fully expanded now.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 1.dp, color = INK_FAINT)
                .background(PAPER_SHEET)
                .padding(16.dp),
        ) {
            // Name/HP/mana/AP all moved out of this sheet — HP/mana into PartyBar as bars, AP
            // alongside them there too (see PartyBar) — nothing repeats them here anymore, text or
            // bar. This sheet starts directly at "Select an action"/Peek's own action state below.

            val inspectedId = inspected
            val detailsId = detailsActionId
            if (inspectedId != null) {
                // Inspect deliberately looks different from Peek (doc15: "they must not look
                // alike") — no action bar, just read-only details plus Back.
                InspectPanel(inspectedId, state, catalog, sprites[inspectedId], statusIcons, onBack = { inspected = null })
            } else if (detailsId != null) {
                // docs/25: independent of Selection/targeting entirely — swiped open from the
                // action grid below, backs out to that same grid, never touches the board.
                ActionDetailsPanel(detailsId, actionIcons[detailsId], catalog, onBack = { detailsActionId = null })
            } else if (victoryPending) {
                // The fight's won — free-roam (exploreMoveTo, unchanged, no combatOutcome guard of
                // its own) is already active via inCombat having dropped false on the same state
                // update that set this, so chests are collectible right now. This button is the
                // only thing standing between here and finishEncounter (RunScreen wires
                // onEncounterEnd to it) — nothing else calls onEncounterEnd for a victory anymore.
                Column {
                    KText("Victory! Explore the map, then end the stage.", textStyle = TextStyle(color = INK, fontSize = 14.sp))
                    Spacer(modifier = Modifier.size(8.dp))
                    InkButton("End Stage", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = { ended = true; onEncounterEnd(state) })
                }
            } else if (!state.inCombat) {
                // No AP/turn order to show an action bar for — just enough feedback for the tap
                // flow in onTileTap above (select a unit, then a destination).
                KText(
                    if (exploringSelectedId == null) "Exploring — tap a party member to move them." else "Exploring — tap a tile to walk there.",
                    textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp),
                )
            } else if (!isHumanTurn) {
                KText("Enemy turn…", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
            } else {
                when (val sel = selection) {
                    is Selection.None -> {
                        Column {
                            // docs/55-movement-resource-refactor.md: a real second control surface,
                            // separate from the action grid below — pressing it (or tapping the
                            // active entity's own tile, per onTileTap above) enters move-mode
                            // instead of anything in Selection. Back only ever appears while an
                            // undo snapshot exists (an uninterrupted move sequence, nothing else
                            // done since) and never touches the resolver — a plain state
                            // replacement onto a state the engine already validated once.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                InkButton(
                                    if (moveMode) "Move: ON" else "Move",
                                    emphasized = moveMode,
                                    onClick = {
                                        if (moveMode) {
                                            moveMode = false
                                        } else if ((active.resources?.movement ?: 0) <= 0) {
                                            resourceBounce = ResourceBounce.Movement
                                        } else {
                                            moveMode = true
                                        }
                                    },
                                )
                                if (moveUndoSnapshot != null) {
                                    InkButton(
                                        "Back",
                                        modifier = Modifier.padding(start = 8.dp),
                                        onClick = {
                                            val reverted = moveUndoSnapshot!!
                                            moveUndoSnapshot = null
                                            moveMode = false
                                            scope.launch { world.settle(reverted) } // instant snap, no reverse-walk animation (docs/55)
                                            state = reverted
                                        },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.size(8.dp))
                            // docs/25: "Select an action" until one's picked — the header text
                            // itself carries the picked action's description in the other
                            // Selection branches below (ActionPicked/TargetPicked), not here.
                            KText("Select an action", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                            Spacer(modifier = Modifier.size(8.dp))
                            // Move no longer gets its own card here — the toggle above (or tapping
                            // the active entity's own tile on the board) does the same thing.
                            val visibleActionIds = active.allActions(catalog).filter { it != moveActionId }
                            ActionGrid(
                                actionIds = visibleActionIds,
                                icons = actionIcons,
                                catalog = catalog,
                                disabledActionIds = visibleActionIds.filterTo(mutableSetOf()) {
                                    canAffordAction(state, activeId, catalog.actionDef(it), catalog).isNotEmpty()
                                },
                                onSwipeLeft = { actionId -> detailsActionId = actionId },
                                onDisabledTap = { actionId ->
                                    val rejections = canAffordAction(state, activeId, catalog.actionDef(actionId), catalog)
                                    resourceBounce = when {
                                        rejections.any { it is Rejection.NotEnoughAp } -> ResourceBounce.Ap
                                        rejections.any { it is Rejection.NotEnoughMana } -> ResourceBounce.Mana
                                        rejections.any { it is Rejection.NotEnoughMovement } -> ResourceBounce.Movement
                                        else -> null
                                    }
                                },
                                onTap = { actionId ->
                                    inspected = null
                                    // Selecting an ordinary ability always exits move-mode — the two
                                    // are mutually exclusive control surfaces (docs/55).
                                    moveMode = false
                                    val def = catalog.actionDef(actionId)
                                    selection = when {
                                        def.targeting.mode == TargetMode.SelfOnly -> {
                                            val ctx = ActionCtx(activeId, listOf(activeId), point = active.pos)
                                            Selection.TargetPicked(actionId, ctx, preview(state, activeId, actionId, ctx, catalog))
                                        }
                                        // docs/Knight-rework: a SingleEntity action authored with
                                        // maxTargets > 1 always goes through the pick-several flow,
                                        // even when only one legal target exists right now — the
                                        // "exactly one legal target" auto-skip below is specifically
                                        // about not making the player tap the only option, which
                                        // doesn't apply once picking more than one is on the table.
                                        def.targeting.mode == TargetMode.SingleEntity && def.targeting.maxTargets > 1 -> {
                                            Selection.MultiTargetPicking(actionId, legalTargets(state, activeId, def, catalog), picked = emptyList())
                                        }
                                        // Exactly one legal target: skip straight to TargetPicked instead of
                                        // making the player tap the only option on the board. Still requires
                                        // an explicit Confirm — this only removes a redundant tap, not the
                                        // safety net doc15's "nothing mutates before Confirm" is built on.
                                        else -> {
                                            val legal = legalTargets(state, activeId, def, catalog)
                                            val onlyTarget = legal.singleOrNull()
                                            if (onlyTarget != null) {
                                                val targets = affectedBy(state, def, activeId, onlyTarget)
                                                val ctx = ActionCtx(activeId, targets, point = onlyTarget)
                                                Selection.TargetPicked(actionId, ctx, preview(state, activeId, actionId, ctx, catalog))
                                            } else {
                                                Selection.ActionPicked(actionId, legal)
                                            }
                                        }
                                    }
                                },
                            )
                            InkButton(
                                "End Turn",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    // runAiTurns() no longer needs an explicit call here — the
                                    // LaunchedEffect(activeId) above reacts the moment endTurn()
                                    // advances the active entity, whether it's this button or the
                                    // encounter's very first turn that turns out to need it.
                                    scope.launch { endTurn(activeId) }
                                },
                            )
                        }
                    }
                    is Selection.ActionPicked -> {
                        // docs/25: header swaps to the picked action's authored description — an
                        // empty description (nothing authored yet) just skips the line rather than
                        // showing an empty header.
                        catalog.actionDef(sel.actionId).description.takeIf { it.isNotBlank() }?.let {
                            KText(it, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                            Spacer(modifier = Modifier.size(4.dp))
                        }
                        KText("${catalog.actionDef(sel.actionId).name}: pick a highlighted tile", textStyle = TextStyle(color = INK, fontSize = 14.sp))
                        Spacer(modifier = Modifier.size(8.dp))
                        InkButton("Cancel", onClick = { selection = Selection.None })
                    }
                    // docs/Knight-rework: its own Confirm/Cancel (unlike TargetPicked, there's no
                    // single highlighted tile left to re-tap once several targets are picked).
                    is Selection.MultiTargetPicking -> {
                        catalog.actionDef(sel.actionId).description.takeIf { it.isNotBlank() }?.let {
                            KText(it, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                            Spacer(modifier = Modifier.size(4.dp))
                        }
                        val maxTargets = catalog.actionDef(sel.actionId).targeting.maxTargets
                        KText(
                            "${catalog.actionDef(sel.actionId).name}: pick up to $maxTargets targets (${sel.picked.size}/$maxTargets picked)",
                            textStyle = TextStyle(color = INK, fontSize = 14.sp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Row {
                            InkButton(
                                "Confirm (${sel.picked.size})",
                                emphasized = sel.picked.isNotEmpty(),
                                onClick = {
                                    if (sel.picked.isEmpty()) return@InkButton
                                    val ctx = ActionCtx(activeId, sel.picked, point = null)
                                    scope.launch {
                                        applyStep(perform(state, activeId!!, sel.actionId, ctx, catalog))
                                        selection = Selection.None
                                    }
                                },
                            )
                            InkButton("Cancel", modifier = Modifier.padding(start = 8.dp), onClick = { selection = Selection.None })
                        }
                    }
                    is Selection.TargetPicked -> {
                        // docs/27: "expects N events" was a placeholder that never told the player
                        // anything useful about what they were about to do — the same Details view
                        // docs/25 built for browsing actions goes here instead. No Confirm/Cancel
                        // buttons of its own for any action — tapping the highlighted (green) tile
                        // again on the board confirms it, tapping anywhere else resets it (same
                        // gesture for every action, not just Move — see onTileTap above); its own
                        // "Back" cancels the pending target the same way tapping elsewhere does.
                        ActionDetailsPanel(sel.actionId, actionIcons[sel.actionId], catalog, onBack = { selection = Selection.None })
                        Spacer(modifier = Modifier.size(8.dp))
                        KText("Tap the highlighted tile again to confirm — tap elsewhere to cancel.", textStyle = TextStyle(color = INK_FAINT, fontSize = 12.sp))
                    }
                }
            }
        }
    }

        // doc15: "reachable from the turn strip" — a dedicated full-screen panel (☰ button above),
        // not squeezed inline into the Peek sheet alongside the action bar anymore.
        if (logOpen) {
            CombatLogPanel(log, onClose = { logOpen = false })
        }
    }
}
