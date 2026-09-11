# 53 — Props tab: create-by-import, and the aspect-ratio bug it exposed

User ask: add a way to create a brand-new `PropDef` directly from the Props tab, picking its
sprite via a file picker, instead of only ever auto-migrating from whatever's already in
`assets.json`. Also reused for the Decoration tool (docs/52) — same `PropDef` pool, no separate
import path needed there.

## Create-by-import

A prop can't exist without a real image file behind it — `AssetManifest.importSprite` (docs/28)
always needs a source file to copy in. So "add a new prop" and "pick its sprite" are the same
action, not two separate steps: `PropPanel.kt`'s `+ Add Prop` button calls
`chooseImageFile()` → `AssetManifest.importSprite(file, kind = "prop", tilesW, tilesH)` →
constructs the matching `PropDef` → adds it to `Catalog.props` → selects it, all in one click.

`AssetManifest.importSprite` gained optional `tilesW`/`tilesH` params (previously always null —
fine for "character"/"projectile" imports, which don't use a footprint at all, but a `kind =
"prop"` entry needs them or `AssetManifest.placeableProps`'s own filter — `kind == "prop" &&
tilesW != null && tilesH != null` — silently excludes it from every picker forever).

## Real bug found immediately after shipping the above

First cut hardcoded `tilesW = 1, tilesH = 1` for every import. Since rendering scales width and
height by the *same* per-tile scalar (`sprite.tilesW * screenTile`, `sprite.tilesH * screenTile`),
any non-square source image got silently squished into a square. Found live: "I created a new
decoration but the aspect ratio got changed, squished into a square."

Fixed at the source: `inferAspectRatioFootprint(file)` (`PropPanel.kt`) reads the real pixel
dimensions via `ImageIO.read` and picks the closest small integer ratio instead of guessing —
a 10-unit base on the shorter side (a 16:9 image lands on 18x10, ~1% off), GCD-reduced for
tidiness (an exact square still comes back as a clean 1x1).

### A second, more important finding while fixing the first

The initial fix touched `PropDef.footprintTilesW/H` — which turned out to be the WRONG field.
Render size and obstruction footprint are two independent fields that happen to usually agree:

- `ManifestAsset.tilesW/H` — what `:ui`'s `PropSprite`/`:designer`'s sprite-size lookups actually
  read to decide how big a sprite draws, for a grid prop, a decoration, or a gate sprite alike.
- `PropDef.footprintTilesW/H` — only ever consulted by `toBattleMap()`'s obstruction fold, for a
  GRID-snapped `PropPlacement` that blocks movement/LoS. A `DecorationPlacement` referencing the
  same `PropDef` ignores this field completely and scales via its own `scale` float instead.

Editing only `PropDef.footprintTilesW/H` therefore does nothing to fix a squished sprite. Added
`AssetManifest.updateFootprint(id, w, h)` (same raw JSON-surgery pattern `importSprite` already
uses, applied to an existing manifest entry instead of appending a new one) plus a "Recompute from
image" button in `PropEditor`, so a prop created before this fix existed can be corrected in the
UI — it fixes the real render size AND syncs `PropDef`'s footprint to match, in one click.

`PropDef.footprintTilesW/H` also became freely editable after creation (was "fixed at creation" in
docs/51's original design, back when it was always copied from a pre-existing manifest asset's own
already-correct declared size — a freshly imported sprite has no such pre-existing convention to
copy from, so the author has to be able to set it directly now).

## Non-goals

- No UI to re-point an existing `PropDef.id` at a different sprite file — the id-to-sprite pairing
  stays permanent once created (docs/51's original decision, unchanged).
- No batch "recompute all" — one prop at a time, via its own editor.
