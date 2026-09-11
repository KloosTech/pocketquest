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

private const val TILE_PX = 48f

/** doc16: "integer scale factors" keep pixel art crisp — pan/zoom snaps to these steps, never a free/fractional value. */
const val MIN_ZOOM = 1
/** Mobile touchscreens get 2 extra zoom-in steps over desktop's mouse/trackpad precision — see actuals per platform. */
expect val MAX_ZOOM: Int

/** doc15's "comfortable inner rectangle" — the active entity may roam this middle fraction of the viewport before the camera nudges to keep it in view. */
private const val CAMERA_DEAD_ZONE_MARGIN = 0.2f

/** How much of the viewport an AI actor+target pair must fit within (screen px, at current zoom) before the camera frames both instead of prioritising the target — doc15's "if they do not both fit, prioritise the target." */
private const val AI_FRAME_FIT_FRACTION = 0.7f


private fun colorFor(faction: Faction?): Color = when (faction) {
    Faction.Player -> Color(0xFF2196F3)
    Faction.Enemy -> Color(0xFFE53935)
    Faction.Neutral -> Color(0xFF9E9E9E)
    null -> Color(0xFF757575)
}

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

/**
 * doc15: "who acts next, always visible" — now an overlay pinned to the top of the board itself
 * (not a separate row above it, per the user's explicit ask), so it stays on screen without shrinking
 * the map's own viewport. One token per `state.turn.order` entry (true interleaved initiative, not
 * side-based phases — every actor, not just the party, belongs here), the active one ringed.
 * [onSelectEntity] replaces doc15's original "a 'centre on active' button" — every token is now
 * clickable and centers the camera on THAT entity, not only the currently-active one, a strictly more
 * useful version of the same ask (per the user's explicit request to remove the separate button).
 * [onOpenLog] is doc15's battle log ask: "reachable from the turn strip" — placed at the strip's own
 * trailing end, past every turn token, per the user's explicit request. [threatOverlayOn]/
 * [onToggleThreat] is doc15's threat overlay toggle — "the highest-value quality-of-life feature
 * there is, and it is cheap."
 */
@Composable
private fun TurnOrderStrip(
    state: GameState,
    colors: Map<EntityId, Color>,
    sprites: Map<EntityId, ImageBitmap>,
    onSelectEntity: (EntityId) -> Unit,
    onOpenLog: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenGuide: () -> Unit,
    threatOverlayOn: Boolean,
    onToggleThreat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(56.dp).background(PAPER_SHEET).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .padding(end = 10.dp)
                .border(1.dp, INK)
                .background(if (threatOverlayOn) Color(0xFFB71C1C) else PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggleThreat)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            BasicText("⚠", style = TextStyle(color = if (threatOverlayOn) Color.White else INK, fontSize = 14.sp))
        }
        // Before combat starts, turn.activeIndex is just wherever initiative happened to land at
        // spawn — could easily be an enemy, which reads as "it's the enemy's turn" during a mode
        // that has no turns at all. Ring the first party member in order instead.
        val activeId = if (state.inCombat) {
            state.turn.order.getOrNull(state.turn.activeIndex)
        } else {
            state.turn.order.firstOrNull { state.byId[it]?.actor?.faction == Faction.Player }
        }
        // A big encounter's turn order can run wider than the screen — scrolls on its own,
        // pinned threat-toggle/log buttons stay put either side. This Row is the ONLY weighted
        // child left in the outer Row (no trailing Spacer(weight(1f)) anymore) — that pairing
        // used to split the leftover width 50/50 between them (equal weights), leaving this box
        // only half the room it needed and the other half as dead space in front of the log
        // button, which is what actually caused both bugs at once: no real scroll room, and a gap
        // to the log button's left. `weight(1f)` alone claims the full remainder as this box's
        // bound, so overflowing tokens have real room to scroll in, and the log button — placed
        // right after this box, which already extends to the row's end — lands at the true right
        // edge for free, with no separate push needed.
        Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            state.turn.order.forEach { id ->
                val entity = state.byId[id] ?: return@forEach
                // Nothing removes a dead entity from turn.order in THIS demo (DestroyEntity exists as
                // an engine primitive since doc17 3.1, but nothing in the demo catalog calls it) —
                // endTurn already skips a dead entity's turn, so this strip just needs to render that
                // visually instead of showing it as a normal live token.
                val alive = (entity.health?.current ?: 1) > 0
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(32.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelectEntity(id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (id == activeId) {
                        // Player's own turn reads as green — easy to spot at a glance without
                        // reading names; an active enemy keeps the plain ink ring (still your turn
                        // to react to, but not "go", so it doesn't get the same color).
                        val ringColor = if (entity.actor?.faction == Faction.Player) Color(0xFF2E7D32) else INK
                        Box(Modifier.size(32.dp).border(2.dp, ringColor, CircleShape))
                    }
                    val sprite = sprites[id]
                    if (sprite != null) {
                        Image(
                            bitmap = sprite,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(22.dp).clip(CircleShape).alpha(if (alive) 1f else 0.3f),
                        )
                    } else {
                        Box(Modifier.size(22.dp).background((colors[id] ?: Color.Gray).copy(alpha = if (alive) 1f else 0.3f), CircleShape))
                    }
                }
            }
        }
        // The log button now opens a small context menu (Battle Log / Settings) instead of
        // jumping straight to the log — Settings is the only way to reach an in-run "End
        // Campaign" action (restarting a campaign for testing otherwise means force-quitting).
        var menuOpen by remember { mutableStateOf(false) }
        Box {
            InkButton("☰", onClick = { menuOpen = true })
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { BasicText("Battle Log", style = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenLog() })
                DropdownMenuItem(text = { BasicText("Inventory", style = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenInventory() })
                DropdownMenuItem(text = { BasicText("Guide", style = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenGuide() })
                DropdownMenuItem(text = { BasicText("Settings", style = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenSettings() })
            }
        }
    }
}

private const val PARTY_BAR_COMPACT_BAR_HEIGHT_DP = 14

/**
 * doc15: "3 portraits, HP/mana, controller" — reads live `GameState`, not `RunState` (invariant 8
 * in doc11: `PartyMember.hp` is stale by design mid-encounter). Controller toggle (doc15's
 * AI/manual flip) is deferred — nothing in the demo catalog needs a party member ever AI-driven.
 *
 * HP/mana render as the same [StatBar] bars the docs/26 Inspect card uses (a compact variant,
 * [PARTY_BAR_COMPACT_BAR_HEIGHT_DP] tall), each member column `weight(1f)`'d to split the full
 * row width evenly — this, plus AP text below the bars, is now the ONLY place any of HP/mana/AP
 * show at all; the Peek sheet directly below repeats none of it, text or bar.
 *
 * [onEntityClick] wires the Inspect toggle asked for directly on the portraits — a tap opens
 * the docs/26 detail card for that member, a second tap on the SAME one closes it. The tap-own-
 * tile-triggers-Move shortcut on the board is unrelated and unchanged; this is a second, separate
 * way to reach Inspect, not a replacement for it.
 */
@Composable
private fun PartyBar(
    state: GameState,
    catalog: Catalog,
    onEntityClick: (EntityId) -> Unit,
    activeEntityId: EntityId?,
    resourceBounce: ResourceBounce?,
    onBounceConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val party = state.entities.filter { it.actor?.faction == Faction.Player }
    Row(
        modifier = modifier.fillMaxWidth().background(PAPER_SHEET).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        party.forEach { entity ->
            val s = entity.stats(catalog)
            // Only the active entity's own column ever bounces — it's the only one with a tappable
            // action grid right now, so it's the only one a "can't afford this" tap could be about.
            val bounceHere = if (entity.id == activeEntityId) resourceBounce else null
            val apScale = remember(entity.id) { Animatable(1f) }
            val manaScale = remember(entity.id) { Animatable(1f) }
            val movementScale = remember(entity.id) { Animatable(1f) }
            LaunchedEffect(bounceHere) {
                val target = when (bounceHere) {
                    ResourceBounce.Ap -> apScale
                    ResourceBounce.Mana -> manaScale
                    ResourceBounce.Movement -> movementScale
                    null -> return@LaunchedEffect
                }
                target.animateTo(1.3f, tween(120))
                target.animateTo(1f, tween(120))
                onBounceConsumed()
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onEntityClick(entity.id) },
            ) {
                BasicText(catalog.archetype(entity.archetype).name, style = TextStyle(color = INK, fontSize = 12.sp))
                Spacer(modifier = Modifier.size(2.dp))
                StatBar(
                    "Hp", entity.health?.current ?: 0, s.maxHp, HP_BAR_COLOR, modifier = Modifier.fillMaxWidth(),
                    barHeight = PARTY_BAR_COMPACT_BAR_HEIGHT_DP.dp, valueTextSize = 9.sp,
                )
                entity.resources?.let { resources ->
                    Spacer(modifier = Modifier.size(2.dp))
                    StatBar(
                        "Mp", resources.mana, s.maxMana, MP_BAR_COLOR, modifier = Modifier.fillMaxWidth().scale(manaScale.value),
                        barHeight = PARTY_BAR_COMPACT_BAR_HEIGHT_DP.dp, valueTextSize = 9.sp,
                    )
                    Spacer(modifier = Modifier.size(2.dp))
                    ActionPointsRow(resources.ap, s.maxAp, dotSize = 6.dp, modifier = Modifier.scale(apScale.value))
                    // docs/55-movement-resource-refactor.md: a distinct blue, separate row — movement
                    // is its own pool now, not folded into the AP dots above.
                    Spacer(modifier = Modifier.size(2.dp))
                    ActionPointsRow(resources.movement, s.speedTiles, dotSize = 6.dp, modifier = Modifier.scale(movementScale.value), label = "Move", filledColor = Color(0xFF2196F3))
                }
            }
        }
    }
}

/** Which resource an unaffordable-action tap couldn't cover — see [ActionGrid]'s disabled-tap path. [Movement] (docs/55) covers both the Move toggle button and the tap-own-tile shortcut finding no legal destination. */
private enum class ResourceBounce { Ap, Mana, Movement }

private const val AC_BADGE_SIZE_DP = 44
private const val INSPECT_SPRITE_SIZE_DP = 110
private const val STAT_BAR_HEIGHT_DP = 22
private const val ABILITY_LABEL_WIDTH_DP = 100

/** docs/26-character-detail-card.md: the diamond AC badge, drawn rather than a rotated square+text (Modifier.rotate would spin the number too, and the DrawScope `rotate` this file already imports for projectiles is a different function of the same name — a plain `Path` sidesteps both). */
@Composable
private fun AcBadge(ac: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(AC_BADGE_SIZE_DP.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = Path().apply {
                moveTo(size.width / 2f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(size.width / 2f, size.height)
                lineTo(0f, size.height / 2f)
                close()
            }
            drawPath(path, color = PAPER)
            drawPath(path, color = INK, style = Stroke(width = 2f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("$ac", style = TextStyle(color = INK, fontSize = 14.sp))
            BasicText("AC", style = TextStyle(color = INK_FAINT, fontSize = 9.sp))
        }
    }
}

// Shared HP/MP fill colors — docs/26's Inspect card and the Peek header's action-select sheet both use them.
private val HP_BAR_COLOR = Color(0xFFD98080)
private val MP_BAR_COLOR = Color(0xFF7FB8D9)

/**
 * docs/26: a labeled fill bar — proportional fill plus the numeric current/max (the mockup's bar
 * has no number, but Inspect is the one place a player can check exact HP/MP, dropping it would
 * be a real functional loss). [barHeight]/[valueTextSize] are overridable so PartyBar can render a
 * compact variant that fits two bars per party member alongside every other portrait.
 */
@Composable
private fun StatBar(
    label: String,
    current: Int,
    max: Int,
    fillColor: Color,
    modifier: Modifier = Modifier,
    barHeight: Dp = STAT_BAR_HEIGHT_DP.dp,
    valueTextSize: TextUnit = 11.sp,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        BasicText(label, style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.width(28.dp))
        Box(modifier = Modifier.weight(1f).height(barHeight).border(1.dp, INK_FAINT).background(PAPER_SHEET)) {
            val fraction = if (max > 0) (current.toFloat() / max).coerceIn(0f, 1f) else 0f
            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(fraction).background(fillColor))
            BasicText("$current/$max", style = TextStyle(color = INK, fontSize = valueTextSize), modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** "Actions" label + one dot per AP point — green for available, gray for already-spent — replacing the old plain "AP x/y" text (HP/mana already got the StatBar treatment, AP was the one holdout). */
@Composable
private fun ActionPointsRow(current: Int, max: Int, dotSize: Dp, modifier: Modifier = Modifier, label: String = "Actions", filledColor: Color = Color(0xFF4CAF50)) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, style = TextStyle(color = INK_FAINT, fontSize = 10.sp), modifier = Modifier.padding(end = 4.dp))
        repeat(max) { i ->
            Box(
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(dotSize)
                    .background(if (i < current) filledColor else Color(0xFF9E9E9E), CircleShape),
            )
        }
    }
}

@Composable
private fun AbilityGrid(abilities: AbilityScores, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        AbilityRow("Str", abilities.str, "Int", abilities.int)
        AbilityRow("Dex", abilities.dex, "Wis", abilities.wis)
        AbilityRow("Con", abilities.con, "Cha", abilities.cha)
    }
}

@Composable
private fun AbilityRow(labelA: String, valueA: Int, labelB: String, valueB: Int) {
    Row {
        BasicText("$labelA: $valueA", style = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.width(ABILITY_LABEL_WIDTH_DP.dp))
        BasicText("$labelB: $valueB", style = TextStyle(color = INK, fontSize = 13.sp))
    }
}

/**
 * doc15's Inspect bottom-sheet state: read-only stats/statuses for whatever the player tapped
 * outside of an active targeting flow. Deliberately doesn't try to fake "threat range" or "last
 * action" — doc15 asks for both on an enemy, but nothing tracks either yet (no committed-AI-intent
 * concept exists — see doc15's own "Threat overlay, and the intent question"), so showing them
 * would be invented data, not a read of something real.
 *
 * docs/26-character-detail-card.md: rebuilt into a full stat card — sprite+AC badge left, HP/MP
 * bars and the six ability scores right, an authored flavor banner on top. [abilities] is read
 * from `entity.stats(catalog).abilities` at the call site — post-modifier, not the archetype's
 * unbuffed base — so a cursed/buffed entity's card matches its already-effective HP/AC, not a
 * stale printed-on-the-sheet number.
 */
@Composable
private fun InspectPanel(entityId: EntityId, state: GameState, catalog: Catalog, sprite: ImageBitmap?, statusIcons: Map<StatusId, ImageBitmap>, onBack: () -> Unit) {
    val entity = state.byId[entityId]
    if (entity == null) {
        BasicText("(no longer on the board)", style = TextStyle(color = INK_FAINT, fontSize = 14.sp))
        Spacer(modifier = Modifier.size(8.dp))
        InkButton("Back", onClick = onBack)
        return
    }
    val s = entity.stats(catalog)
    val description = catalog.archetype(entity.archetype).description
    if (description.isNotBlank()) {
        BasicText(description, style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
        Spacer(modifier = Modifier.size(8.dp))
    }
    Row {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(INSPECT_SPRITE_SIZE_DP.dp + 8.dp)) {
            Box {
                Box(modifier = Modifier.size(INSPECT_SPRITE_SIZE_DP.dp).border(1.dp, INK_FAINT).background(PAPER)) {
                    if (sprite != null) {
                        Image(bitmap = sprite, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        BasicText("✦", style = TextStyle(color = INK_FAINT, fontSize = 32.sp), modifier = Modifier.align(Alignment.Center))
                    }
                }
                AcBadge(s.armorClass, modifier = Modifier.align(Alignment.TopStart).offset(x = (-12).dp, y = (-12).dp))
            }
            Spacer(modifier = Modifier.size(4.dp))
            BasicText(catalog.archetype(entity.archetype).name, style = TextStyle(color = INK, fontSize = 14.sp))
        }
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            StatBar("Hp", entity.health?.current ?: 0, s.maxHp, HP_BAR_COLOR)
            Spacer(modifier = Modifier.size(6.dp))
            StatBar("Mp", entity.resources?.mana ?: 0, s.maxMana, MP_BAR_COLOR)
            val resources = entity.resources
            if (resources != null) {
                Spacer(modifier = Modifier.size(4.dp))
                ActionPointsRow(resources.ap, s.maxAp, dotSize = 10.dp)
                Spacer(modifier = Modifier.size(4.dp))
                ActionPointsRow(resources.movement, s.speedTiles, dotSize = 10.dp, label = "Move", filledColor = Color(0xFF2196F3))
            }
            Spacer(modifier = Modifier.size(12.dp))
            AbilityGrid(s.abilities)
        }
    }
    if (entity.statuses.isNotEmpty()) {
        Spacer(modifier = Modifier.size(8.dp))
        entity.statuses.forEach { status ->
            val def = catalog.statusDef(status.def)
            Row(modifier = Modifier.padding(top = 4.dp)) {
                val icon = statusIcons[status.def]
                if (icon != null) {
                    Canvas(modifier = Modifier.size(22.dp).padding(end = 6.dp)) {
                        drawImage(icon, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                    }
                }
                Column {
                    BasicText("${def.name} ×${status.stacks}", style = TextStyle(color = INK, fontSize = 13.sp))
                    val description = describeStatus(def, catalog)
                    if (description.isNotBlank()) {
                        BasicText(description, style = TextStyle(color = INK_FAINT, fontSize = 11.sp))
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.size(12.dp))
    InkButton("Back", onClick = onBack)
}

private const val SWIPE_LEFT_THRESHOLD_PX = 80f

// ActionIcon moved to ActionDescription.kt (same package) — docs/58-guide-system.md's Guide screen
// reuses it for its Status/Bestiary/Item entries too, not just actions.

/**
 * docs/25: one action-grid card — icon left, name right, rounded rect. Tap starts targeting
 * (handled by [onTap], same [Selection] flow as before this pass). Swipe left opens the Details
 * view for this action via [onSwipeLeft] — resolved gesture direction — entirely independent of
 * [Selection]; the drag is only ever interpreted at [onDragEnd], no partial-drag visual.
 */
@Composable
private fun ActionCard(name: String, icon: ImageBitmap?, modifier: Modifier = Modifier, enabled: Boolean = true, onTap: () -> Unit, onSwipeLeft: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, INK_FAINT, RoundedCornerShape(8.dp))
            .background(PAPER)
            // Still clickable when disabled — onTap is ActionGrid's disabled-tap bounce trigger in
            // that case, not real target-picking (see ActionGrid below).
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap)
            .pointerInput(Unit) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged < -SWIPE_LEFT_THRESHOLD_PX) onSwipeLeft() },
                    onHorizontalDrag = { change, dragAmount -> dragged += dragAmount; change.consume() },
                )
            }
            .padding(8.dp),
    ) {
        ActionIcon(icon, modifier = Modifier.padding(end = 8.dp))
        BasicText(name, style = TextStyle(color = INK, fontSize = 13.sp))
    }
}

/**
 * docs/25: the action bar as a max-2-per-row card grid, replacing the old single scrolling [Row] of
 * text buttons. [disabledActionIds] (computed by the caller via `canAffordAction` — no target
 * needed for a resource-only check) grays out an action the caster can't currently afford instead
 * of only rejecting it after a full Confirm; tapping a disabled card fires [onDisabledTap] instead
 * of [onTap], so it never enters target-picking.
 */
@Composable
private fun ActionGrid(
    actionIds: List<ActionId>,
    icons: Map<ActionId, ImageBitmap>,
    catalog: Catalog,
    disabledActionIds: Set<ActionId>,
    onTap: (ActionId) -> Unit,
    onDisabledTap: (ActionId) -> Unit,
    onSwipeLeft: (ActionId) -> Unit,
) {
    Column {
        actionIds.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                row.forEach { actionId ->
                    val enabled = actionId !in disabledActionIds
                    ActionCard(
                        name = catalog.actionDef(actionId).name,
                        icon = icons[actionId],
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        enabled = enabled,
                        onTap = { if (enabled) onTap(actionId) else onDisabledTap(actionId) },
                        onSwipeLeft = { onSwipeLeft(actionId) },
                    )
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

// ShapePreviewGrid/ActionDetailsPanel moved to ActionDescription.kt (same package) — made
// public so :designer's ActionPanel.kt (targeting preview) and docs/58-guide-system.md's
// GuideScreen (Actions category) can both reuse them, not just this in-game swipe-left flow.

/**
 * doc15's battle log: "reachable from the turn strip," full-screen so it reads as its own place
 * rather than squeezed into the Peek sheet. The background `clickable` with no action is there
 * purely to consume taps — without it, a tap on this panel would fall through to the board/sheet
 * underneath, since a plain `background()` doesn't claim pointer input on its own.
 */
@Composable
private fun CombatLogPanel(log: List<LogEntry>, onClose: () -> Unit) {
    // Resets to newest-first each time the panel reopens — a per-session display preference, not
    // state worth persisting across opens.
    var newestFirst by remember { mutableStateOf(true) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PAPER)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Battle Log", style = TextStyle(color = INK, fontSize = 18.sp))
                Spacer(modifier = Modifier.weight(1f))
                InkButton("Close", onClick = onClose)
            }
            // The list is stored newest-first (each event is prepended) — spelled out explicitly
            // rather than left implicit, since "top vs bottom = newest" isn't a universal log
            // convention. Clickable to flip the displayed order without re-fetching anything.
            BasicText(
                if (newestFirst) "▾ newest first" else "▴ oldest first",
                modifier = Modifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { newestFirst = !newestFirst },
                style = TextStyle(color = INK_FAINT, fontSize = 11.sp),
            )
            Spacer(modifier = Modifier.size(12.dp))
            val displayed = if (newestFirst) log else log.asReversed()
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(displayed) { entry -> BasicText(entry.text, style = TextStyle(color = entry.category.color(), fontSize = 13.sp)) }
            }
        }
    }
}

/** A resolved sheet + its column count — matches a manifest floor-texture entry's shape. */
private data class TexSheet(val bitmap: ImageBitmap, val cols: Int)

private data class PropSprite(val bitmap: ImageBitmap, val tilesW: Int, val tilesH: Int)

/** docs/37-lootable-containers.md: either bitmap may be null if that sprite id is unconfigured/fails to load — [Board] just skips drawing that container in that case, same missing-asset-is-never-a-crash contract every other sprite lookup here uses. */
private data class LootSprites(val closed: ImageBitmap?, val open: ImageBitmap?)

/**
 * Every image [Board] needs for one [BattleMap] — a floor-texture sheet plus a sprite per distinct
 * prop id actually placed on this map (not the whole catalog of placeable props, no point decoding
 * ones this map never uses). Wall rendering has no image at all — [drawWallHatch] draws it live.
 * Null fields mean "not configured" or "failed to load," and [Board] falls back to today's
 * flat-color rendering for those — same "missing asset just means no image" contract
 * `GameSpriteLoader` already establishes, never a crash.
 */
private data class MapAssets(val floor: TexSheet?, val props: Map<String, PropSprite>, val background: ImageBitmap?, val loot: Map<LootId, LootSprites>)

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
private suspend fun loadMapAssets(map: BattleMap, lootIds: Set<LootId>, catalog: Catalog): MapAssets {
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
private suspend fun loadEntitySprites(entities: List<Entity>, catalog: Catalog): Map<ArchetypeId, ImageBitmap> {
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
private suspend fun loadActionIcons(actionIds: List<ActionId>, catalog: Catalog): Map<ActionId, ImageBitmap> {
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
private suspend fun loadStatusIcons(catalog: Catalog): Map<StatusId, ImageBitmap> {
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
private fun Board(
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
        drawGrid(map, mapAssets, camera, zoom)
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

private fun DrawScope.drawGrid(map: BattleMap, mapAssets: MapAssets?, camera: Offset, zoom: Float) {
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
                    BasicText("Victory! Explore the map, then end the stage.", style = TextStyle(color = INK, fontSize = 14.sp))
                    Spacer(modifier = Modifier.size(8.dp))
                    InkButton("End Stage", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = { ended = true; onEncounterEnd(state) })
                }
            } else if (!state.inCombat) {
                // No AP/turn order to show an action bar for — just enough feedback for the tap
                // flow in onTileTap above (select a unit, then a destination).
                BasicText(
                    if (exploringSelectedId == null) "Exploring — tap a party member to move them." else "Exploring — tap a tile to walk there.",
                    style = TextStyle(color = INK_FAINT, fontSize = 14.sp),
                )
            } else if (!isHumanTurn) {
                BasicText("Enemy turn…", style = TextStyle(color = INK_FAINT, fontSize = 14.sp))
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
                            BasicText("Select an action", style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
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
                            BasicText(it, style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                            Spacer(modifier = Modifier.size(4.dp))
                        }
                        BasicText("${catalog.actionDef(sel.actionId).name}: pick a highlighted tile", style = TextStyle(color = INK, fontSize = 14.sp))
                        Spacer(modifier = Modifier.size(8.dp))
                        InkButton("Cancel", onClick = { selection = Selection.None })
                    }
                    // docs/Knight-rework: its own Confirm/Cancel (unlike TargetPicked, there's no
                    // single highlighted tile left to re-tap once several targets are picked).
                    is Selection.MultiTargetPicking -> {
                        catalog.actionDef(sel.actionId).description.takeIf { it.isNotBlank() }?.let {
                            BasicText(it, style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                            Spacer(modifier = Modifier.size(4.dp))
                        }
                        val maxTargets = catalog.actionDef(sel.actionId).targeting.maxTargets
                        BasicText(
                            "${catalog.actionDef(sel.actionId).name}: pick up to $maxTargets targets (${sel.picked.size}/$maxTargets picked)",
                            style = TextStyle(color = INK, fontSize = 14.sp),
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
                        BasicText("Tap the highlighted tile again to confirm — tap elsewhere to cancel.", style = TextStyle(color = INK_FAINT, fontSize = 12.sp))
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
