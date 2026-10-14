# 63 — Hazard tiles

## Problem

"Burning tiles" (or spikes, poison gas, lava) that trigger effects on whoever
is standing on them don't exist today. Investigated first (see the
conversation, not repeated here): `TileType.hazard` is an inert boolean read
by zero gameplay code; map triggers (doc36) are on-enter-only, one-shot-
forever, `Controller.Human`-gated; `Effect.SetTerrain` explicitly disclaims
any consequence for whoever's standing on the tile it rewrites; `endTurn()`
only ever ticks an entity's own `statuses`, never `state.map`. Nothing in the
engine or docs designs "an effect that fires from the tile itself, repeatedly,
for as long as something stands on it."

## Decided with the user before implementation

- **Lifecycle**: both static (map-authored, permanent — lava fields, spike
  pits) and dynamic (an action ignites/clears a tile at runtime, with an
  expiry — "Fireball sets the ground on fire for 3 turns"). Two placement
  mechanisms, one shared definition.
- **Authoring**: a reusable `HazardDef` Catalog entity (author "Lava" once,
  place it on any number of tiles/maps), same shape `StatusDef`/`TriggerZoneDef`
  already established this session — not inline-per-placement effects.
- **Scope**: hazard effects apply to every entity that enters/leaves/stands on
  the tile, player and enemy alike — a burning tile burns enemies too. Map
  triggers keep their own `Controller.Human` gate unchanged; that's a
  different, story-progression concern.
- **Stacking**: one hazard per tile. Placing a new one replaces whatever was
  already there — same "assigning moves it off any other zone" rule
  `OverworldMarkerZone`/`TriggerZone` already use, for the same reason (no
  need to define how two hazards' damage/ordering would combine).

## Model (`core/model`)

**New `HazardId` value class** (`Ids.kt`), same shape as every other id.

**New `HazardDef`** (new file `HazardDef.kt`, mirrors `StatusDef`'s hook shape
exactly):

```kotlin
@Serializable
data class HazardDef(
    val id: HazardId,
    val name: String,
    val description: String = "",
    /** Once, the instant an entity's move step lands it on this tile. */
    val onEnter: List<EffectTemplate> = emptyList(),
    /** Once, the instant an entity's move step leaves this tile (before the next tile's onEnter). */
    val onLeave: List<EffectTemplate> = emptyList(),
    /** Once, for whoever's standing here when THEIR turn starts — same STATUS_STACKS_SLOT-adjacent shape StatusDef.onTurnStart uses, minus the stacks (a hazard has no stack count). */
    val onTurnStart: List<EffectTemplate> = emptyList(),
    /** Once, for whoever's standing here when THEIR turn ends. */
    val onTurnEnd: List<EffectTemplate> = emptyList(),
    /** Rendering only — a tint color (`ui.Board`) distinguishing this hazard from plain floor; `TileType.hazard` itself stays exactly as inert as it is today, this is a wholly separate axis. */
    val tintColor: Int? = null,
)
```

`Catalog` gains `val hazards: Map<HazardId, HazardDef> = emptyMap()`.

**Static placement** — `BattleMapDef`/`BattleMap` each gain:

```kotlin
data class HazardZone(val hazard: HazardId, val tiles: List<GridPos>)
val hazardZones: List<HazardZone> = emptyList()
```

Same sibling shape as `spawns: List<SpawnZone>`/`triggers: List<TriggerPlacement>`
— carried through `toBattleMap()` unchanged, like `triggers`/`gates` already are
(`MapExpansion.kt:74`).

**Dynamic placement** — `GameState` gains:

```kotlin
/** Runtime-only hazard overlay (docs/63) — a Fireball igniting the ground, not map content. Wins over a BattleMap.hazardZones entry on the same tile while active (see hazardAt below); once it expires, the tile's static hazard (if any) is what's left. */
val tileHazards: Map<GridPos, ActiveHazard> = emptyMap(),
```

```kotlin
@Serializable
data class ActiveHazard(val def: HazardId, val sourceId: EntityId?, val expiry: Expiry, val appliedAtVersion: Long)
```

Same shape as `ActiveStatus` minus `stacks`/`linkId`/`saveEnds` (a hazard has
no stack count and nothing here concentrates on it).

**New `Effect`/`EffectTemplate.SetHazard`** — the "ignite/clear a tile" primitive,
same shape as `SetTerrain` but targeting a *hazard* instead of a raw `TileType`,
and resolved from `ctx.point` (like `SpawnEntity`/`Teleport.ActionPoint`) rather
than a literal authored position — this is the one that makes "Fireball ignites
where it lands" possible; a trigger wanting a literal fixed tile can still use
`ctx.point` since map triggers already carry `point = at` (`Triggers.kt:32`).

```kotlin
// EffectTemplate
data class SetHazard(val hazard: HazardId?, val expiry: Expiry = Expiry.Permanent) : EffectTemplate
// Effect
data class SetHazard(val at: GridPos, val hazard: HazardId?, val sourceId: EntityId?, val expiry: Expiry, val appliedAtVersion: Long) : Effect
```

`hazard = null` clears whatever's in `tileHazards` at that position — same
"nullable field doubles as erase" idiom the Overworld texture/marker tools
already use. `sourceId` is resolved from `ctx.caster` at instantiate time
(like `ApplyStatus.caster`'s optional `Ref`) — who gets credited (`EffectCause`,
below) for whatever the hazard goes on to do.

**`EffectCause` gains `FromHazard`** (`EffectCause.kt`):

```kotlin
/** A hazard tile's own hook firing on whoever's standing on it. [sourceId] is the igniting caster for a dynamic hazard (Effect.SetHazard), null for a static map-authored one — nobody "cast" the lava. */
@Serializable @SerialName("hazard")
data class FromHazard(val hazardId: HazardId, val bearerId: EntityId, val sourceId: EntityId? = null) : EffectCause
```

## Resolution (`core/rules`)

**`hazardAt(state, cat, pos): HazardDef?`** (new small file, or alongside
`Triggers.kt`) — `state.tileHazards[pos]` (if present and unexpired) else the
matching `state.map.hazardZones` entry, else `null`. The one place "what
hazard, if any, is actually in effect here right now" gets decided — both the
turn-boundary tick and the move-step hook call through this, never re-deriving
it themselves.

**`hazardTickEffects(state, entityId, pos, cat) { hook: (HazardDef) -> List<EffectTemplate> }`**
(`Handlers.kt`, next to `statusTickEffects`, same shape) — resolves
`hazardAt(state, cat, pos)`, builds an `ActionCtx(caster = activeHazard?.sourceId ?: entityId, targets = listOf(entityId))`, instantiates `hook(hazard)` with
`cause = EffectCause.FromHazard(hazard.id, bearerId = entityId, sourceId = ...)`.
Returns `emptyList()` when there's no hazard at `pos` at all — the common case,
same short-circuit `statusTickEffects` already does for an empty hook list.

**`moveAlong()`** (`Handlers.kt:425`) — right alongside the existing
`onMovedTick` line, two more ticks per step:

```kotlin
val onLeaveTick = hazardTickEffects(state, who.id, from, cat) { it.onLeave }   // BEFORE the position write, at the OLD state/pos
val onEnterTick = hazardTickEffects(newState, who.id, to, cat) { it.onEnter }  // AFTER, at the new pos
```

folded into the same `spawn` list `onMovedTick`/`triggerFire`/`continuation`
already build. No `Controller.Human` gate — every mover ticks onEnter/onLeave,
matching the "everyone" decision above. Fires once per tile stepped, exactly
like `onMoved` already does for a forced multi-tile push.

**`endTurn()`** (`Handlers.kt:882`) — two more ticks, at the two spots that
already tick statuses:

- Step 6 (ending entity, alongside the `EndOfTurn` `expireStatuses` call):
  `hazardTickEffects(working, endingId, endingEntity.pos, cat) { it.onTurnEnd }`
  spawned into the same outcome statuses' decay already builds into.
- Step 4 (newly active entity, alongside the existing `onTurnStart` status-tick
  block): `hazardTickEffects(working, nextActiveId, nextActive.pos, cat) { it.onTurnStart }`,
  appended onto `tickEffects`.

**Hazard expiry** — a new `expireHazards(state, moment, events)` mirroring
`expireStatuses` exactly (filters `state.tileHazards` by `.expiry.matches(moment)`,
removes them, emits... a new `GameEvent.HazardExpired(at: GridPos, hazard: HazardId)`
for the log), called at the same three `TurnMoment` points `expireStatuses`
already is (`EndOfTurn`, `EndOfRound`, `StartOfTurn`).

**`Effect.SetHazard` handler** — writes/clears `state.tileHazards[at]`, emits
a new `GameEvent.HazardSet(at, hazard)` (or reuses `TerrainChanged`'s category
— a separate event reads better for the log: *"The ground at (4, 2) catches
fire."* vs. a terrain-swap sentence).

## Battle log (`:ui`)

`CombatLog.kt`'s existing `causeSuffix` (doc62) gets one more `EffectCause`
branch: `is EffectCause.FromHazard -> " (${cat.hazardDef(cause.hazardId).name}${by})"` —
same shape `FromStatus` already has, `by` only when `sourceId != bearerId`.
`GameEvent.HazardSet`/`HazardExpired` get their own plain log lines.

## Rendering (`:ui`)

`BoardRendering.kt`'s `drawGrid` gets a new pass, after the terrain fill and
before the grid lines: for every tile with an active hazard (via a `hazardAt`-
equivalent computed once per frame from `state.map.hazardZones` + a new
`tileHazards` param threaded down from `App`), a translucent tint using
`HazardDef.tintColor` (falling back to a default red-orange if unset) — this
is a real gap closing, not styling parity: investigated that `:ui`'s Board
currently renders `Hazard`/`Chasm`/`Difficult` `TileType`s with zero visual
distinction at all (that hatch styling is `:designer`-only), so without this
a burning tile would be invisible to the player standing on it.

## Validator (`core/content`)

`CatalogValidator` gets two new checks, same shape every other referential
check already has: every `BattleMapDef.hazardZones` entry's `hazard` resolves
to a real `Catalog.hazards` key; every `EffectTemplate.SetHazard.hazard` (when
non-null) does too.

## Designer (`:designer`)

- **New `HazardPanel.kt` tab** ("Hazards", next to Statuses/TriggerZones in
  the tab bar) — name/description, a tint-color swatch picker, and four
  `EffectTemplateListEditor` sections (ON ENTER / ON LEAVE / ON TURN START /
  ON TURN END), same list-editor+detail-editor shell every other `XxxPanel.kt`
  uses.
- **`MapEditorPanel.kt`/`MapCanvas.kt`**: a new `PaintTool.Hazard(hazardId:
  HazardId?)` (null = erase), rendered with the same tint pass doc's Rendering
  section adds to `:ui`, so an author sees the same look while placing it that
  a player will see in Playtest. A `HazardToolSwatch` alongside the existing
  Terrain/Wall/Gate/Spawn/Trigger swatches (`PropWidgets.kt`).
- **`EffectTemplateEditor.kt`**: a new `EffectKind.SetHazard` case — a
  `HazardDef` picker (`InkSelect` over `catalog.hazards.values`, nullable "—
  erase —" option) plus an `Expiry` picker reusing whatever `ExpirySelect`
  already exists for `ApplyStatus`.

## Non-goals

- **No AoE ignition in v1** — `EffectTemplate.SetHazard` resolves exactly one
  tile (`ctx.point`), matching `SpawnEntity`/`Teleport.ActionPoint`'s own
  single-point scope. A Fireball that ignites its whole burst radius needs
  either several authored `SetHazard` effects or a future `radius`/`Shape`
  param — revisit once real content actually needs it.
- **No AI hazard-avoidance** — `findPath`/`moveCost`/AI move-scoring stay
  exactly as they are; nothing here changes pathing to weigh or avoid a
  hazardous tile. A real gap, worth its own pass once hazards exist to avoid.
- **`TileType.hazard` stays inert, untouched** — this feature is a wholly
  separate, orthogonal overlay (same relationship `OverworldMarkerZone` has to
  `OverworldMapDef.terrain`). A hazard zone can sit on plain `Floor`; the
  `hazard` boolean on `TileType` isn't read, checked, or required by anything
  here.
- **No multi-hazard stacking** — per the decision above, placing a second
  hazard on an already-hazarded tile replaces the first, full stop.

## Test plan

- `core/rules/.../resolver/HazardHooksTest.kt` (new, mirrors
  `StatusHooksTest.kt`'s shape exactly): onEnter/onLeave fire once per tile
  stepped including a forced multi-tile push; onTurnStart/onTurnEnd fire for
  the right entity at the right moment; a dynamic `ActiveHazard` wins over a
  static `HazardZone` on the same tile while active, and the static one
  resumes once the dynamic one expires; `EffectCause.FromHazard` carries the
  right `sourceId` for a dynamic hazard and `null` for a static one.
- `core/rules/.../action/EffectTemplateInstantiateTest.kt`: `SetHazard`
  resolves `ctx.point`, produces no effect with no point set (same as
  `SpawnEntity`'s own "no ctx.point, no effect" test).
- `core/content/.../CatalogValidatorTest.kt`: a `HazardZone`/`SetHazard`
  pointing at an unknown `HazardId` is flagged.
- `ui/.../CombatLogTest.kt`: `EffectCause.FromHazard`'s log suffix, both with
  and without a `sourceId`.
