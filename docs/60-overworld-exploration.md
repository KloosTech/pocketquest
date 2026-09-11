# 60 — Overworld exploration (replaces the node-graph run structure)

Replaces `NodeGraph`/`GraphNode`-based run progression (doc13's Slay-the-Spire-style branching
lanes) with a walkable, tile-based overworld map per act — the player moves their party token
around a map authored with the same terrain/wall/prop/decoration vocabulary a combat map already
uses, and landing on a marked tile triggers that tile's encounter/event/shop/rest/upgrade.

This replaces the *navigation* layer only. `EncounterPool`/`EventPool`/`ShopPool`, `RestNodeScreen`/
`ShopNodeScreen`/`UpgradeNodeScreen`/`EventNodeScreen`, combat itself — none of that cares how the
player arrived; they get a lighter-weight call signature (below) but are otherwise untouched.

## Decided with the user before implementation

- **One map per act**, not one continuous overworld — keeps `EncounterPool(act, kind, ...)`'s
  existing per-act scaling model untouched. Clearing an act's Boss tile auto-generates the next
  act's map and drops the party on its start tile — no separate "stairs" tile, the boss kill *is*
  the transition.
- **Replaces every `NodeType`** — Combat, Elite, Event, Rest, Shop, Boss, Upgrade all become tile
  triggers. No node type stays graph-only; no two parallel progression systems.
- **Procedural placement onto author-built terrain.** The Designer author paints the map's geography
  by hand (terrain, walls, props, decorations — identical tools to `MapEditorPanel.kt`) and marks
  *zones* per `NodeType` (rooms/regions a marker of that kind is allowed to land in) — actual tile
  assignment within each zone is rolled from `RunState.rng` at map-generation time, mirroring how
  `generateGraph`'s `pickNodeType` already rolls node types onto lanes today. Preserves run-to-run
  replayability; the author designs the *shape* of the world, not its exact content layout.
- **Fog of war on** by default, reusing `BattleMap.fogOfWar`/`revealedTiles` verbatim — a marker
  doesn't reveal until the party's near it.
- **Combat/Elite/Boss tiles go inert once cleared** (rendered as a spent/gravestone-style marker,
  matching combat's own dead-entity visual language) — refighting a beaten encounter isn't offered.
  **Event tiles are one-shot** (a choice, once made, stays made). **Rest/Shop tiles are
  revisitable** — neither screen has ever had a "already visited" gate of its own; only the graph
  node wrapping them enforced one-time use, and a shop/campfire you can return to is a reasonable
  pattern the old model never allowed.
- **One party token**, not per-member positioning — matches how the party already moves as a unit
  node-to-node today; individual-member overworld pathing is a much bigger scope jump for no clear
  payoff at this layer.
- **Movement is free** — no new resource spent per tile walked. Matches how movement inside one
  encounter's own pre-combat exploration mode already works (walk anywhere your legs can reach, no
  cost beyond the walk itself).
- **The act Boss tile is gated**: locked (rendered but not enterable, or simply not revealed) until
  every Combat/Elite tile on that map is cleared. Event/Rest/Shop/Upgrade never gate anything —
  purely optional detours. This is the one rule this doc is proposing rather than a direct answer to
  a question asked — flag if you want a different threshold (e.g. a percentage, not "every one").

## New model

`core/model/src/commonMain/kotlin/de/jackbeback/pocketquest/core/model/OverworldMapDef.kt` — a new
sibling to `BattleMapDef`, not a reuse of it: `BattleMapDef` carries real combat-only baggage
(`SpawnZone`/`SpawnRole.Enemy/Elite/Boss/LootCommon/...`, `wallHatchOsr` baked for combat rendering)
that has no overworld meaning; forcing the overworld through the same type would mean bolting
overworld-only concepts onto `SpawnRole`, muddying what it means everywhere else it's already used.
Duplicates the authoring-vocabulary fields verbatim (same doc16 tools, same editor), adds two new
ones:

```kotlin
@Serializable
data class OverworldMapDef(
    val id: OverworldMapId,
    val name: String = "",
    val width: Int,
    val height: Int,
    val terrain: List<TerrainRun> = emptyList(),
    val wallEdges: List<WallEdge> = emptyList(),
    val props: List<PropPlacement> = emptyList(),
    val paper: PaperStyle = PaperStyle.Default,
    val floorTexture: String? = null,
    val wallStyle: WallStyle = WallStyle.Hatch,
    val fogOfWar: Boolean = true,
    /** Where the party token appears when this map is entered. Exactly one — a single party token has nowhere to disagree about a start tile. */
    val partyStart: GridPos,
    /** [SpawnZone]'s overworld counterpart — same `role -> tiles` shape, [NodeType] instead of [SpawnRole] as the tag. One marker per act gets placed per zone entry at map-generation time (below), never more than one marker per tile. */
    val markerZones: List<OverworldMarkerZone> = emptyList(),
)

@Serializable
data class OverworldMarkerZone(val kind: NodeType, val tiles: List<GridPos>)

@JvmInline @Serializable value class OverworldMapId(val raw: String)
```

`Catalog.overworldMaps: Map<OverworldMapId, OverworldMapDef>` — one more catalog map, same shape as
every other. `CatalogValidator` gains: every `markerZones` tile must be `inBounds`/walkable and not
also `partyStart`; `NodeType.Boss` must have exactly one zone tile (there is only ever one boss);
every other `NodeType` needs at least one zone tile or that kind can never be placed on this map.

## `RunState`: what replaces `graph`/`position`/`visited`

```kotlin
data class RunState(
    // ... unchanged fields (runId, seed, rng, act, party, inventory, gold, encounter, outcome, ...)
    val overworldMap: OverworldMapId,
    /** Which tile got which kind + (once triggered) its resolved content id, so a re-render doesn't re-roll it — same "resolve once, remember" shape a GraphNode's own resolution already had, just keyed by GridPos instead of NodeId. */
    val markers: Map<GridPos, OverworldMarker>,
    val partyPos: GridPos,
    val clearedMarkers: Set<GridPos> = emptySet(),
    val revealedTiles: Set<GridPos> = emptySet(),
)

data class OverworldMarker(val kind: NodeType, val resolvedEncounter: EncounterId? = null, val resolvedEvent: EventId? = null, val resolvedShop: ShopId? = null)
```

`graph: NodeGraph`/`position: NodeId`/`visited: Set<NodeId>` are removed. `NodeGraph`/`GraphNode`/
`PinnedContent` stay defined (nothing else deletes them outright) but `RunState` stops referencing
them — see Migration below for what happens to `CampaignDef`, their one remaining consumer.

## Generation: `generateOverworldRun` replaces `generateGraph`

Same shape as today's `pickNodeType`/`generateGraph` pair, spatial instead of lane-based:

```kotlin
fun placeMarkers(map: OverworldMapDef, rng: RngState, weights: List<Pair<NodeType, Int>> = DEFAULT_NODE_TYPE_WEIGHTS): Pair<Map<GridPos, OverworldMarker>, RngState> {
    // For every OverworldMarkerZone, pick ONE tile at random from its own `tiles` list (Boss zones
    // always have exactly one tile, nothing to pick between) — same rollRange-based sampling
    // offerShopVisit/offerUpgradeOptions already use, not a full pickNodeType re-roll: the ZONE
    // already committed to a NodeType at authoring time, only WHICH tile within it is randomized.
}
```

This is a smaller, simpler generation step than today's — the author already decided how much of
each kind exists (one zone per marker they place), so there's no weight-roll deciding node *type*
per slot anymore. `DEFAULT_NODE_TYPE_WEIGHTS` stops being used for this; it (or something like it)
could still inform a future "auto-suggest zones" Designer tool, out of scope here.

`createRun`'s replacement picks the Act 1 `OverworldMapDef` (one per act, author-designated — a new
`Catalog.actWorldMaps: Map<Int, OverworldMapId>` or similar small lookup), calls `placeMarkers`, and
seeds `RunState.partyPos = map.partyStart`.

## Triggering: walking onto a marker tile

New `core/run/OverworldMovement.kt`. Movement itself reuses `:core:rules:targeting`'s `findPath`/
`reachableTiles` directly — both are already pure functions of a `BattleMap` + occupancy, never
tied to `GameState`/combat, so they work unmodified against an `OverworldMapDef` converted to the
same tile/wall representation `BattleMap` already uses (a `toBattleMap()`-style function,
`BattleMapDef` already has the equivalent). Tapping a tile paths the party token there, tile by
tile — no AP/movement-resource cost, per the "free movement" decision.

Arriving on a marker tile (or the tile the path ends adjacent to something already-cleared, a no-op)
resolves and hands off exactly like today's `NodeType` dispatch, just without a `GraphNode`:

```kotlin
fun resolveMarker(run: RunState, at: GridPos, pools: ContentPools, cat: Catalog): RunState
```

`resolveEncounterNode`/`resolveEventNode`/`resolveShopNode` (`Pools.kt`/`Shop.kt`) lose their
`node: GraphNode` parameter, replaced with `act: Int` (still needed for act-scaled pools) — they
never actually used anything else off `GraphNode` except `.act` and `.pinned`, and pinning has no
v1 overworld equivalent (see Non-goals), so the parameter shrinks to exactly what's still used.
`RunApp.kt`'s `when (node.type)` dispatch becomes `when (marker.kind)` inside the new
`OverworldScreen`, calling the same `EventNodeScreen`/`ShopNodeScreen`/`RestNodeScreen`/
`UpgradeNodeScreen`/`App(...)` composables completely unchanged — only what decides *which one to
show* moved.

## `:ui`: `OverworldScreen`

New file, replaces `RunScreen`'s `NodeChoiceScreen` branch (the old "pick a next node" screen) and
the outer node-dispatch entirely. Owns its own camera/pan/zoom (same primitives `Board.kt` already
has — `worldToScreen`, `drawProps`/`drawDecorations`/`drawWallHatch`, promoted from `Board.kt`-local
to shared rather than duplicated) but is **not** `Board` itself: no `VisualWorld`/`GameState`/entity
rendering at all, just terrain + props/decorations + marker icons (one per `NodeType`, reusing
whatever icon convention the Guide screen's category tabs settle into) + the single party token +
a cleared/spent overlay on `clearedMarkers`. Tap-to-path reuses `findPath`, one step animated at a
time (matches exploration mode's own walk animation, `Director.kt`'s existing `MoveStepped` beat —
no new animation primitive).

## Boss gating

`fun bossUnlocked(run: RunState, map: OverworldMapDef): Boolean` — true once every `markers` entry
whose `kind` is `Combat` or `Elite` is in `clearedMarkers`. `OverworldScreen` refuses to resolve a
tap that lands on the Boss marker (or doesn't render it as enterable at all — a design-polish
choice, not a mechanical one) until this is true.

## Migration: `CampaignDef`/`NodeGraph`/`PinnedContent`

Not deleted — `CampaignDef` (docs/49) is a fully hand-authored run, and hand-placed content is
exactly what a campaign author still wants (this doc's "procedural" decision is about the default
*generated* run, not a blanket ban on authored layouts). Two real options, deliberately left open
for a follow-up pass rather than decided here:

- Keep `CampaignDef` exactly as it is (a `NodeGraph`) and simply don't route it through
  `OverworldScreen` — a campaign run stays graph-driven, a generated run becomes map-driven, two
  genuinely different experiences under one `RunState` shape (`overworldMap`/`markers` unused for a
  campaign run, `graph`-equivalent fields would need to stay around for it specifically).
- Give `CampaignDef` its own hand-placed `OverworldMapDef` variant instead (an author paints the
  map AND places exact markers directly on exact tiles, no `placeMarkers` roll at all — the
  `pinned`-content idea doc49 already established, just spatial). This is more work but more
  consistent — one navigation model everywhere, campaign or not.

Flagged here specifically so this doesn't get silently decided while implementing the rest.

## `:designer`: authoring `OverworldMapDef`

New `OverworldMapPanel.kt`, built on `MapEditorPanel.kt`'s existing terrain/wall/prop/decoration
painting tools (same widgets, same `PropPicker` search+tag filter from doc51/this session) plus one
new tool: paint a `markerZones` region (click-drag a set of tiles, tag them with a `NodeType`) and
place the single `partyStart` tile. Mirrors `MapEditorPanel`'s `SpawnZone` painting UI (`SpawnRole`
tag picker + tile paint) almost exactly — same interaction, different backing type.

## Non-goals (v1)

- **No continuous cross-act overworld** — per-act maps, explicitly decided above.
- **No movement cost/rations/time resource** — free movement, explicitly decided above.
- **No per-party-member overworld positioning** — one token, explicitly decided above.
- **No roaming/random ambush encounters** — every encounter is tile-triggered, nothing spawns from
  walking through open terrain. Not asked for; a real, separate feature if wanted later.
- **No hand-placed markers in the generated (non-campaign) run path** — `OverworldMarkerZone` always
  goes through `placeMarkers`' roll; a zone with only one tile in it is a de facto pin, but that's an
  authoring trick, not a first-class "pin this exact tile" feature for generated runs.
- **No mid-run overworld regeneration/reroll** — a map's marker placement is rolled once, at act
  start, same as today's graph is generated once per run (not re-rolled per act; this doc's
  per-act-map decision means it effectively now happens three times per run instead of once, but
  each individual roll is still one-shot).
