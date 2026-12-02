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
import androidx.compose.ui.platform.LocalDensity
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

// docs/CLEANUP.md #1: split out of App.kt — the combat HUD widgets (turn strip, party bar,
// stat displays, action grid, inspect panel, battle log panel). App.kt's Selection state
// machine stays put (it's App's own control flow, not a widget) — everything here is display.

internal fun colorFor(faction: Faction?): Color = when (faction) {
    Faction.Player -> Color(0xFF2196F3)
    Faction.Enemy -> Color(0xFFE53935)
    Faction.Neutral -> Color(0xFF9E9E9E)
    null -> Color(0xFF757575)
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
internal fun TurnOrderStrip(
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
            KText("Threat", textStyle = TextStyle(color = if (threatOverlayOn) Color.White else INK, fontSize = 13.sp))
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
        val stripScroll = rememberScrollState()
        val tokenPx = with(LocalDensity.current) { 42.dp.toPx() }
        // Keep the active token in view: a big encounter's order is wider than the screen, and the
        // heroes' own tokens used to sit off-screen with only a row of identical goblins showing.
        LaunchedEffect(activeId) {
            val index = state.turn.order.indexOf(activeId)
            if (index >= 0) stripScroll.animateScrollTo((index * tokenPx - tokenPx * 2).toInt().coerceAtLeast(0))
        }
        Row(modifier = Modifier.weight(1f).horizontalScroll(stripScroll)) {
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
                    // Faction ring on every token (hero green-ish, enemy red-ish via colorFor), so
                    // "which of these are mine" reads without opening Inspect on each one.
                    if (id != activeId) Box(Modifier.size(28.dp).border(1.5.dp, colorFor(entity.actor?.faction).copy(alpha = if (alive) 0.9f else 0.3f), CircleShape))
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
                DropdownMenuItem(text = { KText("Battle Log", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenLog() })
                DropdownMenuItem(text = { KText("Inventory", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenInventory() })
                DropdownMenuItem(text = { KText("Guide", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenGuide() })
                DropdownMenuItem(text = { KText("Settings", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenSettings() })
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
internal fun PartyBar(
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
                KText(catalog.archetype(entity.archetype).name, textStyle = TextStyle(color = INK, fontSize = 12.sp))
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
internal enum class ResourceBounce { Ap, Mana, Movement }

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
            KText("$ac", textStyle = TextStyle(color = INK, fontSize = 14.sp))
            KText("AC", textStyle = TextStyle(color = INK_FAINT, fontSize = 9.sp))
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
        KText(label, textStyle = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.width(28.dp))
        Box(modifier = Modifier.weight(1f).height(barHeight).border(1.dp, INK_FAINT).background(PAPER_SHEET)) {
            val fraction = if (max > 0) (current.toFloat() / max).coerceIn(0f, 1f) else 0f
            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(fraction).background(fillColor))
            KText("$current/$max", textStyle = TextStyle(color = INK, fontSize = valueTextSize), modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** "Actions" label + one dot per AP point — green for available, gray for already-spent — replacing the old plain "AP x/y" text (HP/mana already got the StatBar treatment, AP was the one holdout). */
@Composable
private fun ActionPointsRow(current: Int, max: Int, dotSize: Dp, modifier: Modifier = Modifier, label: String = "Actions", filledColor: Color = Color(0xFF4CAF50)) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        KText(label, textStyle = TextStyle(color = INK_FAINT, fontSize = 10.sp), modifier = Modifier.padding(end = 4.dp))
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
        KText("$labelA: $valueA", textStyle = TextStyle(color = INK, fontSize = 13.sp), modifier = Modifier.width(ABILITY_LABEL_WIDTH_DP.dp))
        KText("$labelB: $valueB", textStyle = TextStyle(color = INK, fontSize = 13.sp))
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
internal fun InspectPanel(entityId: EntityId, state: GameState, catalog: Catalog, sprite: ImageBitmap?, statusIcons: Map<StatusId, ImageBitmap>, onBack: () -> Unit) {
    val entity = state.byId[entityId]
    if (entity == null) {
        KText("(no longer on the board)", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
        Spacer(modifier = Modifier.size(8.dp))
        InkButton("Back", onClick = onBack)
        return
    }
    val s = entity.stats(catalog)
    val description = catalog.archetype(entity.archetype).description
    if (description.isNotBlank()) {
        KText(description, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
        Spacer(modifier = Modifier.size(8.dp))
    }
    Row {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(INSPECT_SPRITE_SIZE_DP.dp + 8.dp)) {
            Box {
                Box(modifier = Modifier.size(INSPECT_SPRITE_SIZE_DP.dp).border(1.dp, INK_FAINT).background(PAPER)) {
                    if (sprite != null) {
                        Image(bitmap = sprite, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        KText("✦", textStyle = TextStyle(color = INK_FAINT, fontSize = 32.sp), modifier = Modifier.align(Alignment.Center))
                    }
                }
                AcBadge(s.armorClass, modifier = Modifier.align(Alignment.TopStart).offset(x = (-12).dp, y = (-12).dp))
            }
            Spacer(modifier = Modifier.size(4.dp))
            KText(catalog.archetype(entity.archetype).name, textStyle = TextStyle(color = INK, fontSize = 14.sp))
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
                    KText("${def.name} ×${status.stacks}", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                    val description = describeStatus(def, catalog)
                    if (description.isNotBlank()) {
                        KText(description, textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp))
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
        KText(name, textStyle = TextStyle(color = INK, fontSize = 13.sp))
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
internal fun ActionGrid(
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
internal fun CombatLogPanel(log: List<LogEntry>, onClose: () -> Unit) {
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
                KText("Battle Log", textStyle = TextStyle(color = INK, fontSize = 18.sp))
                Spacer(modifier = Modifier.weight(1f))
                InkButton("Close", onClick = onClose)
            }
            // The list is stored newest-first (each event is prepended) — spelled out explicitly
            // rather than left implicit, since "top vs bottom = newest" isn't a universal log
            // convention. Clickable to flip the displayed order without re-fetching anything.
            KText(
                if (newestFirst) "▾ newest first" else "▴ oldest first",
                modifier = Modifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { newestFirst = !newestFirst },
                textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp),
            )
            Spacer(modifier = Modifier.size(12.dp))
            val displayed = if (newestFirst) log else log.asReversed()
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(displayed) { entry -> KText(entry.text, textStyle = TextStyle(color = entry.category.color(), fontSize = 13.sp)) }
            }
        }
    }
}
