package de.jackbeback.pocketquest.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.RollBreakdown
import kotlinx.coroutines.CompletableDeferred

/** doc15/doc10: "Downed, not dead" — a 0-HP entity is still on the board, revivable, so it stays
 * visible at reduced contrast rather than fading to fully invisible (which today's engine would
 * otherwise make indistinguishable from "actually removed," a state nothing produces yet). */
const val DOWNED_ALPHA = 0.35f

/**
 * doc07: contains no rules data — no HP maximum, no faction, only what is
 * needed to draw. `facing`/`clip` from doc07's sketch are omitted: there is
 * no sprite/animation-clip system yet, just colored circles, so nothing
 * would read them — add back when real art exists. `scale` stands in for
 * a lunge/hit pulse in place of real attack/hurt sprites.
 */
@Stable
class VisualEntity(pos: Offset, hp: Float) {
    val pos = Animatable(pos, Offset.VectorConverter)
    val hp = Animatable(hp)
    val scale = Animatable(1f)
    val alpha = Animatable(1f)
}

/**
 * A floating damage/heal number — doc07's "projectiles, numbers, areas" overlay category, numbers
 * only so far. Rises and fades exactly like [TelegraphVisual] (same `Animatable pos`/`alpha`
 * pattern, driven by `Director.kt`'s `floatNumber`) — [text] is the already-signed amount
 * ("-8"/"+5") and [color] is already resolved (red for damage, green for heal), both decided by
 * the caller, same division of responsibility [addTelegraph] already has.
 */
@Stable
class OverlayVisual(startPos: Offset, val text: String, val color: Color) {
    val pos = Animatable(startPos, Offset.VectorConverter)
    val alpha = Animatable(1f)
}

/**
 * doc15's "things the engine emits that need a visual": a redirect arc
 * (`DamageRedirected`) and a blocked-tile flash (`Fizzled` when the reason is
 * `Rejection.Blocked` — the only Rejection variant that carries a tile at
 * all; other reasons get the existing log line only, not a flash with
 * nowhere to draw it).
 */
sealed interface Marker {
    data class Arc(val from: Offset, val to: Offset) : Marker
    data class TileFlash(val pos: GridPos) : Marker
}

data class MarkerOverlay(val id: Long, val marker: Marker)

/**
 * docs/24-projectile-travel-animation.md: a sprite in flight from caster to target. [rotationDegrees]
 * is fixed for the whole flight — computed once from the launch angle, not animated like the dice
 * card's tumbling die. [alpha] fades it out on arrival instead of it just vanishing.
 */
@Stable
class ProjectileVisual(startPos: Offset, val bitmap: ImageBitmap, val rotationDegrees: Float) {
    val pos = Animatable(startPos, Offset.VectorConverter)
    val alpha = Animatable(1f)
}

/**
 * "You resisted this" — a successful save's icon-fizzle beat (`Director.kt`'s `showResistedStatus`,
 * driven by `GameEvent.SaveRolled.resistedStatuses`): the status's own icon ([bitmap], the same
 * sprite `loadStatusIcons` already resolves for the status badge row) pops in over the target, then
 * shrinks/fades/drifts up as it fizzles out — same 3-`Animatable` shape [ProjectileVisual] uses,
 * plus [scale] for the pop-then-shrink.
 */
@Stable
class IconFizzleVisual(startPos: Offset, val bitmap: ImageBitmap) {
    val pos = Animatable(startPos, Offset.VectorConverter)
    val alpha = Animatable(1f)
    val scale = Animatable(0.5f)
}

/**
 * docs/30-hit-telegraph-text.md: "HIT"/"MISS"/"SAVED"/"FAILED" floating over the entity a roll
 * resolved against. [pos] rises and [alpha] fades together, driven by `Director.kt`'s
 * `showTelegraph` — the same rise-and-fade pattern [OverlayVisual]'s damage/heal numbers now use.
 */
@Stable
class TelegraphVisual(startPos: Offset, val text: String, val color: Color) {
    val pos = Animatable(startPos, Offset.VectorConverter)
    val alpha = Animatable(1f)
}

/**
 * docs/22-dice-roll-ui-and-ability-checks.md's roll card — an important d20 roll (attack/save/
 * out-of-combat check) awaiting its [DiceRoll] tumble, plus everything [RollCard] needs to frame it:
 * [title] ("Attack Roll" / "Dex Save" / "Deception Check"), [target] (AC or DC), [breakdown] for the
 * modifier chip row, [succeeded] for hit/success color framing. [otherResult] is the discarded
 * Advantage/Disadvantage die (null under Normal mode) — when present, [RollCard] shows both dice
 * side by side with [result] highlighted as the one that counted.
 */
/**
 * docs/36-map-triggers.md: a trigger's [Effect.ShowMessage] beat, held here until the player taps
 * dismiss — [dismissed] is what `Beat.play`'s suspend function awaits, giving "blocking modal" for
 * free from the choreography player's existing sequential-beat-draining behavior, no resolver
 * pause/resume machinery involved.
 */
data class PendingMessage(val text: String, val dismissed: CompletableDeferred<Unit> = CompletableDeferred())

data class DiceRollOverlay(
    val id: Long,
    val title: String,
    val result: Int,
    val target: Int,
    val breakdown: RollBreakdown,
    val succeeded: Boolean,
    val otherResult: Int? = null,
    /** Who this roll is "against whom" — an attacker/defender pair for an attack roll, a caster/defender pair for a save (source null when nothing forced it, e.g. a status's own tick). Purely for RollCard's header portraits, never read by resolution logic. */
    val attackerId: EntityId? = null,
    val defenderId: EntityId? = null,
)

private fun initialCameraFocus(state: GameState, tilePx: Float): Offset {
    val firstPlayerId = state.turn.order.firstOrNull { state.byId[it]?.actor?.faction == Faction.Player }
    val pos = firstPlayerId?.let { state.byId[it]?.pos }
    return pos?.toOffset(tilePx) ?: Offset(state.map.width * tilePx / 2f, state.map.height * tilePx / 2f)
}

/**
 * doc07's VisualWorld, adapted. `speed` lives here (not on [AnimationPlayer]) so every [Beat]'s
 * `play` lambda — whose signature doc07 fixes to `suspend (VisualWorld) -> Unit` — can read the
 * single scale factor doc07 requires ("all durations must go through a single scale factor")
 * without needing an extra parameter threaded through every call site.
 */
class VisualWorld(initial: GameState, val tilePx: Float) {
    val entities = mutableStateMapOf<EntityId, VisualEntity>()
    val overlays = mutableStateMapOf<Long, OverlayVisual>()
    val markers = mutableStateListOf<MarkerOverlay>()
    val diceRolls = mutableStateListOf<DiceRollOverlay>()
    val projectiles = mutableStateMapOf<Long, ProjectileVisual>()
    val telegraphs = mutableStateMapOf<Long, TelegraphVisual>()
    val iconFizzles = mutableStateMapOf<Long, IconFizzleVisual>()

    /**
     * World-px point (same unscaled space [VisualEntity.pos] lives in) centered in the viewport.
     * Manual pan writes via `snapTo` (tracks the pointer 1:1, no lag); doc15's auto-follow and the
     * "center on active" button write via `animateTo`. Starts on the first playable character
     * (same "first party member in turn order" pick [TurnOrderStrip] uses for its own pre-combat
     * ring), not the map's own center — a fresh encounter should open already looking at your own
     * party, not wherever the map's bounding box happens to be. Falls back to the map center only
     * if no player-faction entity has a position (shouldn't happen in practice).
     */
    val camera = Animatable(initialCameraFocus(initial, tilePx), Offset.VectorConverter)

    /** doc16: "integer scale factors" keep pixel art crisp — snapped steps only, see [de.jackbeback.pocketquest.ui.MIN_ZOOM]/[MAX_ZOOM]. */
    val zoom = Animatable(1f)

    /** 1f = normal speed, 0f = every animateTo becomes a snapTo (doc07's "fast" setting and skip). */
    var speed: Float = 1f

    /** docs/36-map-triggers.md: non-null while a trigger's text box is up — see [PendingMessage]. */
    var pendingMessage by mutableStateOf<PendingMessage?>(null)
        private set

    private var nextOverlayId = 0L
    private var nextMarkerId = 0L
    private var nextDiceRollId = 0L
    private var nextProjectileId = 0L
    private var nextTelegraphId = 0L
    private var nextIconFizzleId = 0L

    init {
        // doc02: pos == null means "not on the map" (reserve, dead) — nothing to draw at any
        // position, so it gets no VisualEntity at all rather than a fake Offset.Zero one.
        initial.entities.forEach { e ->
            val pos = e.pos ?: return@forEach
            entities[e.id] = VisualEntity(pos.toOffset(tilePx), (e.health?.current ?: 0).toFloat())
        }
    }

    fun addOverlay(startPos: Offset, text: String, color: Color): Long {
        val id = nextOverlayId++
        overlays[id] = OverlayVisual(startPos, text, color)
        return id
    }

    fun removeOverlay(id: Long) {
        overlays.remove(id)
    }

    fun addMarker(marker: Marker): Long {
        val id = nextMarkerId++
        markers += MarkerOverlay(id, marker)
        return id
    }

    fun removeMarker(id: Long) {
        markers.removeAll { it.id == id }
    }

    fun addDiceRoll(
        title: String,
        result: Int,
        target: Int,
        breakdown: RollBreakdown,
        succeeded: Boolean,
        otherResult: Int? = null,
        attackerId: EntityId? = null,
        defenderId: EntityId? = null,
    ): Long {
        val id = nextDiceRollId++
        diceRolls += DiceRollOverlay(id, title, result, target, breakdown, succeeded, otherResult, attackerId, defenderId)
        return id
    }

    fun removeDiceRoll(id: Long) {
        diceRolls.removeAll { it.id == id }
    }

    fun addProjectile(startPos: Offset, bitmap: ImageBitmap, rotationDegrees: Float): Long {
        val id = nextProjectileId++
        projectiles[id] = ProjectileVisual(startPos, bitmap, rotationDegrees)
        return id
    }

    fun removeProjectile(id: Long) {
        projectiles.remove(id)
    }

    fun addTelegraph(startPos: Offset, text: String, color: Color): Long {
        val id = nextTelegraphId++
        telegraphs[id] = TelegraphVisual(startPos, text, color)
        return id
    }

    fun removeTelegraph(id: Long) {
        telegraphs.remove(id)
    }

    fun addIconFizzle(startPos: Offset, bitmap: ImageBitmap): Long {
        val id = nextIconFizzleId++
        iconFizzles[id] = IconFizzleVisual(startPos, bitmap)
        return id
    }

    fun removeIconFizzle(id: Long) {
        iconFizzles.remove(id)
    }

    /**
     * docs/36-map-triggers.md: sets [pendingMessage] (the `TextBoxOverlay` composable in App.kt
     * renders it) and suspends until [dismissMessage] completes its deferred. Skipped at
     * `speed <= 0f` (fast-forward) — same "every hold collapses to nothing" rule every other beat's
     * `scaled()` already follows; a modal nobody can see yet still shouldn't block the skip.
     */
    suspend fun showMessage(text: String) {
        if (speed <= 0f) return
        val message = PendingMessage(text)
        pendingMessage = message
        message.dismissed.await()
        pendingMessage = null
    }

    fun dismissMessage() {
        pendingMessage?.dismissed?.complete(Unit)
    }
}
