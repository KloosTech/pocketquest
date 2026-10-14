package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Quick is NOT a cheaper Main — see docs/05-actions-and-effects.md. Each is a categorical per-turn gate, not an amount. */
@Serializable
sealed interface ActionCost {
    @Serializable @SerialName("main") data object Main : ActionCost
    @Serializable @SerialName("quick") data object Quick : ActionCost
    @Serializable @SerialName("reaction") data object Reaction : ActionCost
    @Serializable @SerialName("movement") data class Movement(val tiles: Int) : ActionCost
    @Serializable @SerialName("free") data object Free : ActionCost
}

/**
 * [apCost] is the AP the entity's shared [Resources.ap] pool is actually charged — orthogonal to
 * [action]'s slot (Main/Quick/Reaction/Free still gate *whether* this can be used this turn,
 * [apCost] is just its price). Ignored for [ActionCost.Movement], which already prices itself off
 * tiles/path cost (`canPerform`/`Perform.kt`) — authoring both would double-charge the same pool.
 * Defaults to 0, matching every action authored before this field existed.
 */
@Serializable
data class Cost(val action: ActionCost, val mana: Int = 0, val charges: ItemId? = null, val hpCost: Int = 0, val apCost: Int = 0)

/**
 * The authored, Ref-templated counterpart to [Effect] — resolved to concrete
 * effects by `EffectTemplate.instantiate()` in :core:rules. Only the
 * primitives with a handler exist as templates; `requirements`/`behavior`
 * from docs/05 are omitted — no concrete need for them yet, and nothing
 * checks them.
 */
@Serializable
sealed interface EffectTemplate {
    /**
     * docs/42-status-stack-scaling.md: [perStack] is a per-stack multiplier applied on top of the
     * flat [amount], resolved at instantiate time against [stacksOf] (default [StackRef.TickingStatus]
     * — the ticking status's own current stack count, threaded in only by a status's own
     * `onTurnStart`/`onMoved`/`onDeath` tick, see `STATUS_STACKS_SLOT`; zero, so a no-op, on any
     * regular action). [StackRef.StatusOn] generalizes this to any action reading any entity's live
     * stack count of any status — e.g. Shield Bash scaling off the caster's own Guard stacks.
     */
    @Serializable @SerialName("dealDamage")
    data class DealDamage(val target: Ref, val amount: Int, val damageType: DamageType, val tags: Set<DamageTag> = emptySet(), val perStack: Int = 0, val stacksOf: StackRef = StackRef.TickingStatus) : EffectTemplate

    /**
     * [caster] threads through to [Effect.ApplyStatus.sourceId] — found missing while authoring
     * real Taunt content (doc17-engine-gaps.md 2.3): without it, every content-authored status
     * applies with `sourceId = null`, and anything reading who granted a status (Taunt's
     * `tauntedBy()`, a doc18 ward's `StepRef.StatusSource`) silently can't find them. Optional and
     * defaulted to null — most statuses (a self-buff, `burning`'s own DoT) never needed a source at
     * all, so this doesn't force every existing/future template to specify one.
     */
    @Serializable @SerialName("applyStatus")
    data class ApplyStatus(val target: Ref, val status: StatusId, val stacks: Int = 1, val expiry: Expiry, val caster: Ref? = null) : EffectTemplate

    /**
     * docs/22-dice-roll-ui-and-ability-checks.md: [attackBonus] is no longer the whole attack
     * modifier — the resolver derives `abilityModifier(attacker's [ability] score)` and adds
     * [attackBonus] on top as an extra/magic-weapon bonus (default 0, an ordinary weapon). [ability]
     * defaults to Str (melee-typical); a Dex finesse weapon or a spell attack authors it explicitly,
     * same pattern [RollSave] already uses for its own [Ability].
     */
    @Serializable @SerialName("rollAttack")
    data class RollAttack(
        val attacker: Ref,
        val target: Ref,
        val attackBonus: Int,
        val advantage: Set<AdvSide> = emptySet(),
        val damage: DiceSpec,
        val damageType: DamageType,
        val tags: Set<DamageTag> = emptySet(),
        val ability: Ability = Ability.Str,
        /** [Effect.RollAttack.hits]'s authoring counterpart — multi-hit weapons/actions ("3 quick jabs, 1d4 each"), each an independent roll. 1 (default) is an ordinary single-hit attack. */
        val hits: Int = 1,
    ) : EffectTemplate

    @Serializable @SerialName("rollSave")
    data class RollSave(
        val target: Ref,
        val ability: Ability,
        val dc: Int,
        val advantage: Set<AdvSide> = emptySet(),
        val onSuccess: List<EffectTemplate> = emptyList(),
        val onFail: List<EffectTemplate> = emptyList(),
    ) : EffectTemplate

    /**
     * doc17-engine-gaps.md 3.1: [direction] is computed at instantiate() time as [target] minus
     * [awayFrom]'s position, not authored directly — "push away from me" is the actual
     * content-authoring shape (doc05's Thunderwave example), a raw vector isn't.
     * [onWallHit] (docs/29-push-on-wall-hit.md): fires when the push is stopped early by a wall or
     * another entity — instantiated against a ctx scoped to just the one pushed target (same
     * per-target scoping [RollSave.onSuccess]/[onFail] already use), so `Ref.EachTarget` inside it
     * means "the thing that hit the wall," not every target of the whole action.
     */
    @Serializable @SerialName("push")
    data class Push(val target: Ref, val awayFrom: Ref, val distance: Int, val onWallHit: List<EffectTemplate> = emptyList()) : EffectTemplate

    /**
     * doc17-engine-gaps.md 3.1: [destination] defaults to [TeleportDestination.ActionPoint] — the
     * action's own targeted point (`ActionCtx.point`) verbatim, a Point-targeted teleport action's
     * whole reason for existing, not a separate ref/slot. [TeleportDestination.LastValidTileInLine]
     * (a "dash through the line" charge, e.g. Shield Bash) is the one case that needs something
     * other than the raw aim point: teleporting straight to `ctx.point` fizzles outright the instant
     * that exact tile is occupied — which, for a line that's meant to bash THROUGH the entities
     * standing in it, is the common case, not an edge case.
     */
    @Serializable @SerialName("teleport")
    data class Teleport(val who: Ref, val destination: TeleportDestination = TeleportDestination.ActionPoint) : EffectTemplate

    /** doc17-engine-gaps.md 3.1: position comes from `ActionCtx.point`, same reasoning as [Teleport] — a "summon" action is Point-targeted by nature. */
    @Serializable @SerialName("spawnEntity")
    data class SpawnEntity(val archetype: ArchetypeId, val faction: Faction, val controller: Controller) : EffectTemplate

    @Serializable @SerialName("destroyEntity")
    data class DestroyEntity(val target: Ref) : EffectTemplate

    /**
     * [Effect.Heal] (pass 8) never got a content-authoring template — found missing while
     * authoring a real healer archetype, the same way [ApplyStatus.caster] was. [source] is
     * optional for the same reason: a self-heal has no separate source worth naming.
     */
    @Serializable @SerialName("heal")
    data class Heal(val target: Ref, val amount: Int, val source: Ref? = null) : EffectTemplate

    /** docs/36-map-triggers.md: [Effect.ShowMessage]'s template — no [Ref], static authored text has nothing to resolve per-target. */
    @Serializable @SerialName("showMessage")
    data class ShowMessage(val text: String) : EffectTemplate

    /** docs/41-status-duration-and-ability-mods.md: [Effect.RemoveStatus]'s template — [Effect.RemoveStatus] itself existed since the resolver's earliest pass, but had no content-authoring template until now, the same "primitive without the authoring layer" gap [Heal] had above. Lets a healer/cleanse action actually be authored. */
    @Serializable @SerialName("removeStatus")
    data class RemoveStatus(val target: Ref, val status: StatusId) : EffectTemplate

    /** docs/48-gates-and-wander-ai.md: [Effect.OpenGate]'s template — no [Ref], [gate] is static authored content like [ShowMessage.text]. One-way (no `CloseGate` exists — see the doc's "decided with the user" section). */
    @Serializable @SerialName("openGate")
    data class OpenGate(val gate: GateId) : EffectTemplate

    /** docs/50-terrain-mutation.md: [Effect.SetTerrain]'s template — [at] is a literal authored position, NOT resolved from `ActionCtx.point` (unlike [SpawnEntity]/[Teleport]), so one trigger's effect list can reshape several different cells in one placement. */
    @Serializable @SerialName("setTerrain")
    data class SetTerrain(val at: GridPos, val tile: TileType) : EffectTemplate

    /**
     * docs/63-hazard-tiles.md: [Effect.SetHazard]'s template — unlike [SetTerrain], resolved from
     * `ActionCtx.point` (same as [SpawnEntity]/[Teleport.ActionPoint]) rather than a literal authored
     * position, since the whole point is "ignite wherever this actually landed" (a Fireball's impact
     * tile), not a fixed map cell. A map trigger wanting a fixed tile can still get one — triggers
     * already carry `point = at` (`Triggers.kt`). [hazard] null clears whatever's there instead of
     * placing anything — the same nullable-doubles-as-erase idiom the Overworld texture/marker tools
     * already use. [source] resolves into [Effect.SetHazard.sourceId] the same way [ApplyStatus.caster]
     * resolves into [Effect.ApplyStatus.sourceId].
     */
    @Serializable @SerialName("setHazard")
    data class SetHazard(val hazard: HazardId?, val expiry: Expiry = Expiry.Permanent, val source: Ref? = null) : EffectTemplate
}

/** See [EffectTemplate.Teleport.destination]'s doc comment for why [ActionPoint] alone isn't enough for every teleport. */
@Serializable
sealed interface TeleportDestination {
    @Serializable @SerialName("actionPoint") data object ActionPoint : TeleportDestination

    /**
     * Walks the caster's own line geometry (`instantiate()`'s own [Shape.Line]-only resolution —
     * see its doc comment) toward `ActionCtx.point`, up to the shape's authored `length`, and lands
     * on the FARTHEST tile along that walk that's actually unoccupied — stepping straight through
     * whichever entities the line just hit (they're what got bashed, not permanent obstacles) but
     * never landing on top of one still standing there. Falls back to [ActionPoint]'s plain
     * behavior if the action's shape isn't [Shape.Line] at all (nothing to walk).
     */
    @Serializable @SerialName("lastValidInLine") data object LastValidTileInLine : TeleportDestination
}

/** A pure declaration — no logic. Performing it pushes SpendCost then its instantiated effects onto the resolver stack. */
@Serializable
data class ActionDef(
    val id: ActionId,
    val name: String,
    val cost: Cost,
    val targeting: Targeting,
    val effects: List<EffectTemplate>,
    /** Only meaningful when cost.action is Reaction — which GameEvent kind offers this reaction. */
    val reactionTrigger: ReactionTrigger? = null,
    /**
     * docs/24-projectile-travel-animation.md: a `kind = "projectile"` manifest id (docs/23) — the
     * sprite that flies from caster to target when this action resolves. `null` keeps today's plain
     * attacker-pulse with no travel, a real permanent fallback for actions with no art drawn yet,
     * not a migration shim.
     */
    val projectileSprite: String? = null,
    /** docs/25-action-selection-ui.md: authored flavor/tactical text, shown once this action is picked in the battle UI. Independent of the auto-generated mechanical effect text the Details view builds from [effects]. */
    val description: String = "",
)

data class PreviewResult(val state: GameState, val events: List<GameEvent>)
