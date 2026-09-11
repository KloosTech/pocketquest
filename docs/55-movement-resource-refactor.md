# 55 — Movement gets its own resource, separate from AP

Today, moving costs the *same* AP pool every ordinary action spends from
(`ActionCost.Movement`/Path-mode targeting prices a move off the resolved
route's `pathCost`, charged via the same `Effect.SpendCost`/
`Rejection.NotEnoughAp` machinery any ability uses). Practically, this slows
the whole turn loop down: movement is forced through the same two-tap
confirm flow as an ability, and "how far can I go" is entangled with "how
many spells can I cast," which they have no real reason to share.

This doc covers pulling movement into its own per-turn integer resource,
mapped 1:1 to tiles, plus a new UI flow: a dedicated Move toggle (separate
from the action bar), full-range highlighting the moment it's on, no
second confirm tap, and a Back button that un-does an uninterrupted move
sequence as long as nothing else has happened since.

## Decided with the user before implementation

- **Move, act, move again — in either order, repeatedly, budget permitting.**
  Movement and actions are independent budgets; nothing should force
  movement into a single up-front phase. Each time a new move sequence
  starts (turn start, or right after an action/trigger/reaction clears the
  previous one), that's a fresh Back-undo window.
- **Back reverts to the start of the CURRENT move sequence**, not literally
  turn start and not a per-click LIFO stack. One snapshot, taken the instant
  the mover starts moving again after being action-free-since-snapshot; any
  number of consecutive move-clicks with nothing else in between all revert
  to that one snapshot together.
- **A fired trigger or a provoked reaction forfeits Back for that move**,
  even though the *mover* didn't take an action. Reverting position can't
  un-fire a trigger's `DealDamage`/`SpawnEntity` or un-spend a reactor's
  reaction — treated as equivalent to "an action was taken."
- **Keep the existing "tap your own tile" shortcut AND add the new toggle**
  — both enter the same move-mode, not a replacement.

## Model: `Resources` gains `movement`, `Stat.SpeedTiles` finally gets used

`Stat.SpeedTiles`/`Archetype.speedTiles`/`Stats.speedTiles` already exist —
today they're used by exactly one thing, `Threat.kt`'s "where could this
enemy reach next turn" overlay preview. They were never wired to the real
per-turn movement budget at all; AP was. This refactor finishes that,
rather than inventing a parallel concept.

```kotlin
// core/model/Entity.kt
data class Resources(
    val ap: Int,
    val mana: Int,
    val movement: Int, // NEW — tiles remaining this turn, independent of ap
    val quickUsed: Boolean = false,
    val reactionUsed: Boolean = false,
)
```

- `Invariants.kt`'s existing `r.ap !in 0..s.maxAp` check gets a sibling:
  `r.movement !in 0..s.speedTiles`.
- Every `Resources(...)` construction site in production code
  (`StartEncounter.kt` lines 43/98/114, `Exploration.kt:34`) seeds/resets
  `movement = stats.speedTiles` alongside `ap = stats.maxAp` — same call
  sites already computing `stats`, one more field.

### Turn boundary: resets exactly like `ap`, not like `mana`

`Handlers.kt`'s `endTurn` (line 814, the `.copy(ap = stats.maxAp, quickUsed
= false, reactionUsed = false)` block at lines 887-896) gains `movement =
stats.speedTiles` in that same `.copy()` call — a per-turn budget, not a
per-encounter pool like mana (which this doc doesn't touch at all).

### `ActionCost.Movement`/`CanPerform`/`Perform`: same shape, different pool

`ActionCost.Movement(tiles: Int)` itself is unchanged. Every place
`CanPerform.kt`/`Perform.kt` currently reads/checks `ap` for a movement
context switches to `movement`:

- `canAffordAction` (`CanPerform.kt:50-60`): the `movement != null` branch's
  `if (ap < movement.tiles)` becomes `if (resources.movement <
  movement.tiles)`.
- `canPerform` (`CanPerform.kt:77-91`): `path.pathCost(state.map)` still
  computed the same way; the check becomes `if (resources.movement < cost)`.
- `Perform.kt`'s `initialStack` (lines 21-49): `Effect.SpendCost` gains a
  `movement` field (see below) instead of folding the path cost into `ap`.

**New `Rejection.NotEnoughMovement(need: Int, have: Int)`** — distinct from
`NotEnoughAp`, so a UI message/bounce can tell "out of movement" from "out
of AP" apart (the AP-pip bounce and a new movement-pip bounce are visibly
different feedback, not the same animation reporting the wrong resource).

**`Effect.SpendCost` gains `movement: Int = 0`**, spent alongside (not
instead of) `ap`/`mana` in the shared `spendCost` handler
(`Handlers.kt:516-534`) — an ordinary action's `SpendCost` keeps `movement =
0` (no-op), a move's `SpendCost` sets `ap = 0, movement = pathCost`. Both
ride the same effect/handler, matching this codebase's existing "one
handler, every resource" shape rather than inventing a second spend effect.

### AI: three call sites, one-line swap each

`core/ai/ChooseAction.kt`'s `resolveMoveRelativeToNearestEnemy` (line
266-267) and `resolveWander` (line 325) both compute `budget =
minOf(rangeInTiles(moveDef.targeting.range), entity.resources?.ap ?: 0)` —
swaps to `entity.resources?.movement ?: 0`. No other change; `rangeInTiles`
still caps it the same way a small-range dash action would.

## `:ui`: a real second control surface, not a repurposed action-bar tap

### The toggle

A new Move toggle button, positioned with (not inside) the action bar —
visually and structurally its own thing, matching "completely separate to
the actions." Toggling it on:

- Computes `legalTargets` for the move action from the active entity's
  **current** position immediately (no need to tap the entity's own tile
  first) and highlights every legal tile via the existing
  `drawMoveHighlight`/`legalTilesAreMove` machinery (already built, already
  distinct from the ordinary attack-range highlight).
- Stays on after a move completes — the highlight recomputes from the new
  position with whatever `resources.movement` remains — until: toggled off
  manually, `resources.movement` reaches 0, or the turn ends. It does
  **not** turn off just because an action was taken in between (per "move,
  act, move again").

### One tap, no confirm

Tapping a highlighted tile while the toggle is on performs the move
immediately — no `Selection.TargetPicked` intermediate step. This is a new,
narrower dispatch path alongside the existing `Selection` state machine
(`None`/`ActionPicked`/`TargetPicked`), not a change to how ordinary
actions confirm — an ability still previews-then-confirms exactly as today.
The existing "tap own tile" shortcut still works too (per the decision
above) and now behaves identically to pressing the toggle: it turns
move-mode on rather than going through `Selection.ActionPicked` for a
manual second tap.

### The Back button

Rendered next to the Move toggle, enabled only when an undo snapshot
exists. The snapshot is **session-local UI state, not part of `GameState`**
— `var moveUndoSnapshot: GameState? by remember { mutableStateOf(null) }`,
deliberately not persisted (a save/reload losing an in-progress undo window
is an acceptable simplification, not a real loss — matches how this
snapshot is a pure convenience, never something the engine or a replay
needs to reproduce).

- **Captured** right before the first move of a new sequence: whenever a
  move is about to be performed and `moveUndoSnapshot == null` (i.e., no
  move-without-an-intervening-action is currently in flight), snapshot the
  pre-move `GameState`.
- **Reused, not re-captured**, for every subsequent move-click as long as
  nothing has cleared it — a chain of three consecutive moves all revert to
  the state before the *first* of the three.
- **Cleared** (`moveUndoSnapshot = null`) the moment any of the following
  happens: `perform()` is called for any non-move `actionId`;
  `fireTriggerIfAny` returns non-null (a trigger fired, regardless of its
  effects); the move's own resolution emits a `GameEvent.ReactionTriggered`
  (a reaction — e.g. an opportunity attack — fired mid-path). All three are
  "an action was taken" for Back's purposes, per the decision above.
- **Pressing Back** is a plain `state = moveUndoSnapshot!!; moveUndoSnapshot
  = null` — no resolver call. This is safe specifically *because* the
  snapshot is a state the engine already validated and reached; reverting
  to it isn't introducing a new state, just re-selecting an old one.
  `revealedTiles`/`engagedEnemies` are NOT rolled back even though the
  snapshot predates them — both are documented-monotonic elsewhere in this
  engine ("once revealed/engaged, never un-revealed/un-engaged"), and Back
  reverting them would fight that invariant for no real benefit (the fog
  system doesn't grow more precise by hiding something already seen).
- No reverse-walk animation for v1 — an instant snap back, matching
  `OpenGate`/`SetTerrain`'s own "static, not animated" precedent elsewhere
  in this docs series. A polish pass can add one later without touching
  the underlying snapshot mechanism.

### Everything else about the action bar is unchanged

Move already doesn't appear in the action bar today (`visibleActionIds =
active.allActions(catalog).filter { it != moveActionId }`) — stays that
way; the toggle is its sole button-driven entry point now, alongside the
tap-own-tile shortcut.

## `:designer`

`ActionPanel.kt`'s Movement-cost editor (the "tiles" stepper at lines
262-270) needs no structural change — `ActionCost.Movement(tiles)` is
unchanged. Its adjacent doc comment/description text should be corrected
to say "prices itself off the resolved route, charged against the movement
resource" rather than implying AP, since an author reading that panel
would otherwise assume AP is still involved. `ArchetypePanel.kt` already
edits `speedTiles` as its own stat (line 215, already separate from
`baseMaxAp` at line 216) — no change needed there at all; it was already
correctly modeling "these are two different numbers," the engine just
wasn't listening to one of them for real movement until now.

## Content/migration consequences (stated, not asked — small blast radius)

No production/demo content grants a MaxAp bonus today — only test fixtures
do (`FlagshipScenarioTest.kt`/`TurnBoundaryTest.kt`'s `"hasted"` status,
`Modifier.Add(Stat.MaxAp, 1)`). After this refactor, a MaxAp bonus no
longer has any side effect on movement (since movement no longer reads AP
at all) — a status wanting to *also* speed someone up now needs an explicit
`Modifier.Add(Stat.SpeedTiles, n)`, which the modifier pipeline already
supports with zero new code (`StatsDerivation.kt`'s existing `Stat.SpeedTiles`
get/set wiring). Nothing production-facing needs re-authoring; this is
purely a note for whoever writes real "Haste"-style content later.

## Test/fixture impact

`ScenarioDsl.kt` (the shared fixture DSL nearly every `core/rules` test
routes through) gains a `movement`/`speed` builder analogous to its
existing `ap(v: Int)` (`EntityBuilder`) and `ArchetypeBuilder.ap` default —
a single-point change. The ~17 test files the research pass found
constructing `Resources(ap = ...)` directly or asserting on
AP-specific rejections need a mechanical pass: anything asserting
*movement* legality/rejection swaps to the new `Rejection.NotEnoughMovement`
and `resources.movement`; anything asserting *ability* AP spend is
untouched (this refactor doesn't change how abilities cost AP at all).

## Non-goals (v1)

- No change to how ordinary abilities cost AP — this is movement-only.
- No reverse-walk undo animation — instant snap, per the Back section above.
- No cross-save persistence of the undo snapshot.
- No "immobilized"/root status modeling — out of scope, no such status
  exists in this engine today.
- No change to free-roam exploration movement (`exploreMoveTo`) — that path
  already has no AP/turn-structure at all and is unaffected by this doc;
  everything here is combat-turn movement specifically.
