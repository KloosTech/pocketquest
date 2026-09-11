# 54 — `TileType.InvisibleWall`

User ask: a terrain option in the Map editor for hand-placing collision under a big/oddly-shaped
`DecorationPlacement` (docs/52) that a `PropDef`'s own rectangular footprint can't cover well —
blocks movement, never blocks line of sight.

## Mechanically identical to `Chasm`, distinct by intent

`TileType.InvisibleWall = TileType(walkable = false)` — `blocksLoS` stays at its default `false`.
This is the exact same combination `Chasm` (docs/50) already expresses; `InvisibleWall` exists as
its own named preset purely for authoring intent ("an invisible collision helper for a decoration")
vs. `Chasm`'s ("a real environmental pit you can see across but not stand in") — not a new
`TileType` axis.

## Already invisible to the player, for free

Confirmed while building this: `:ui`'s real `Board` (`drawGrid`'s floor-fill loop) never renders
hazard/difficult/chasm terrain with any special hatch or color at all — every non-`Wall` tile
draws identically regardless of type. That styling only ever existed in `:designer`'s own
`drawTerrainCell`, as an authoring aid nothing player-facing reads. So `InvisibleWall` is already
exactly as invisible in actual gameplay as `Chasm` always was — no rendering change was needed in
`:ui` at all.

The only new rendering work is `:designer`'s own marker, so an author can find one again after
placing it: a faint cross-hatch (both diagonals at once, `INK_FAINT`) — distinct from `Difficult`'s
single 135° hatch and `Hazard`/`Chasm`'s single 45° danger-colored one.

## Authoring surfaces

Added to the Map editor's terrain palette (`TileType.Floor/Wall/Difficult/Hazard/Chasm/
InvisibleWall`) and to the `SetTerrain` effect editor's mirrored `TerrainKind` picker (docs/50) —
both list every named preset, kept in sync.

## Non-goals

- No new `TileType` field/axis — purely a named preset over the existing `walkable`/`blocksLoS`
  combination `Chasm` already established.
