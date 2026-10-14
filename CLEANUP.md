# Cleanup tracker

Separation-of-concerns pass: split huge files along their natural seams,
consolidate duplicated widgets/helpers found across `ui`/`designer`. Ranked
by impact vs. risk from a repo-wide line-count + duplicate-symbol survey.
Each item updates its own Status line as it lands; check off the box too.

Status legend: **Not started** / **In progress** / **Done**.

---

## Tier 1 — biggest, lowest-risk wins

- [x] **1. Split `ui/App.kt` (2387 lines → ~3 files)**
  Status: **Done.** `App.kt` (1035 loc, the `App` composable + `Selection`
  state machine) + `BoardRendering.kt` (1017 loc: `MapAssets`/`TexSheet`/
  `PropSprite`/`LootSprites`, `loadMapAssets`/`loadEntitySprites`/
  `loadActionIcons`/`loadStatusIcons`, ~25 `DrawScope.drawXxx` functions,
  `Board` itself) + `CombatHud.kt` (652 loc: `TurnOrderStrip`/`PartyBar`/
  `AcBadge`/`StatBar`/`ActionPointsRow`/`AbilityGrid`/`InspectPanel`/
  `ActionCard`/`ActionGrid`/`CombatLogPanel`/`colorFor`/`ResourceBounce`).
  `TILE_PX`/`CAMERA_DEAD_ZONE_MARGIN`/`AI_FRAME_FIT_FRACTION` promoted
  `internal` (stayed in `App.kt`, needed by `BoardRendering.kt`). Pure
  move — `:ui`/`:app`/`:designer` all compile clean, full `:ui` test suite
  passes unchanged.

- [x] **2. Split `designer/MapEditorPanel.kt` (1758 lines → ~4 files)**
  Status: **Done.** `MapEditorPanel.kt` (top-level layout+state, plus
  `PaintTool`, `paintCell`/`boundarySidesOf`/`toggleWallEdge`/`propAt`/
  `mirroredGateEdge`/`gateAt`/`isAdjacentAlongSide`/`addGateEdge`, and the
  `TILE_PX`/`GATE_DASH`/`PARTY_SPRITE_PATH`/`CANVAS_PADDING`/`PROPS_DIR`
  constants) + `MapCanvas.kt` (the canvas composable, every `drawXxx`
  helper, `wallSegment`/`wallOutlineSegments`/`GridPos.neighbor`,
  `worldToScreen`/`screenToWorld`/`decorationCenterScreen`/
  `rotateHandleScreen`, `borderWallEdges`) + `PropWidgets.kt` (`PropPicker`/
  `PropThumbnail`/`SpritePicker`/`PropInstanceEditorPanel`/
  `DecorationEditorPanel`/`TINT_SWATCHES`/every tool swatch/`descriptionFor`)
  + `MapOverlayPanels.kt` (`TriggerEditorPanel`/`GateEditorPanel`).
  `PropInstanceEditorPanel` ended up in `PropWidgets.kt` rather than
  `MapOverlayPanels.kt` as originally sketched — it shares `TINT_SWATCHES`
  with `DecorationEditorPanel`, so keeping them apart would've meant
  promoting `TINT_SWATCHES` `internal` for no reason.
  **Found while promoting visibility** (a `private` symbol colliding once
  it became `internal` same-package is a real duplicate, not a false
  alarm from grep): `OverworldMapPanel.kt` had its own identical
  `private const val TILE_PX = 32f` — deleted, now shares `MapCanvas.kt`'s.
  `ModifierEditor.kt` had its own identical `FloatField` (only the
  modifier's width/padding differed) — deleted, `FloatField` gained a
  `modifier` param, `ModifierEditor.kt`'s one call site now passes it
  explicitly. That's item #5's `FloatField` half, done. **Correction to
  item #6 below**: `LootPanel.kt`'s `SpritePicker` looked like the same
  duplicate by name, but reads from a completely different asset pool
  (`characterSprites` for chests vs. `placeableProps` for gate sprites) —
  not a duplicate at all, just an unlucky name collision once both were
  `internal`. Renamed to `ChestSpritePicker` rather than merged.

- [ ] **3. Consolidate canvas pan/zoom/gesture boilerplate (4 copies → 1)**
  Status: Not started.
  `App.kt`'s `Board`, `OverworldScreen.kt`'s board, designer's `MapCanvas`,
  designer's `OverworldCanvas` each hand-roll the same `awaitEachGesture`+
  `lastPressPos` click-tracking and `detectTransformGestures` pan block
  (~40–60 lines apiece). `ui/PlatformGestures.kt`'s `scrollWheelZoom` is
  already the shared abstraction for zoom and is reused correctly by 2 of
  the 4 — pan+click-tracking never got the same treatment. Extract one
  shared helper into `:ui` (designer already depends on it, no
  expect/actual needed there — it's desktop-only). Riskiest of the top 3
  since it touches 4 live interactive canvases; do after #1/#2 so the
  canvases already live in their own files.

## Tier 2 — medium wins

- [ ] **4. Split `designer/OverworldMapPanel.kt` (1011 lines)**
  Status: Not started.
  Same shape as #2: `OverworldCanvas` + its draw helpers, `TriggerZonePicker`/
  `MarkerZoneEditorPanel`/`OverworldDecorationPicker` each to their own file.

- [ ] **5. Consolidate `IntField` duplicates (5 copies → 1)**
  Status: In progress — `FloatField`'s only 2 copies (`ModifierEditor.kt`,
  `MapEditorPanel.kt`) got consolidated as a side effect of #2 (see its
  entry above). `IntField` itself is still 5 separate private
  near-identical copies (`ActionUpgradePanel.kt`, `ModifierEditor.kt`,
  `RunEffectEditor.kt`, `EffectTemplateEditor.kt`, `AiProfilePanel.kt`) —
  untouched, none of them collided with each other since none went
  through a private→internal promotion this pass. The `ui.ink`
  design-system package (`InkTextField`/`InkStepper`/`InkSelect`) already
  exists — these numeric fields never got promoted into it. Move one
  canonical copy there (matching `FloatField`'s new `modifier` param so
  every differing width/padding call site still works).

- [x] **6. `SpritePicker` — not actually a duplicate**
  Status: **Done (turned out to be a non-issue).** Investigated while
  doing #2: `MapEditorPanel.kt`'s `SpritePicker` (gate sprites, reads
  `AssetManifest.placeableProps`) and `LootPanel.kt`'s `SpritePicker`
  (chest sprites, reads `AssetManifest.characterSprites`) share a name and
  a rough shape but pick from different asset pools entirely — not the
  same logic duplicated, just two unrelated pickers that happened to be
  named the same while both stayed file-`private`. Once `MapEditorPanel.kt`'s
  copy (now living in `PropWidgets.kt`) went `internal`, the name collided
  for real — fixed by renaming `LootPanel.kt`'s to `ChestSpritePicker`,
  not by merging.

- [ ] **7. Consolidate `wallSegment`/`wallOutlineSegments` duplicates**
  Status: Not started (location changed by #1/#2: now `ui/BoardRendering.kt`
  and `designer/MapCanvas.kt`, still two separate implementations). Cross-
  module (`:ui` vs `:designer`), so consolidating means making `:ui`'s copy
  public and having `:designer` import it — a real code change, not just a
  file move like #1/#2 were. Small (~40 loc), low urgency.

## Tier 2.5 — cohesive as-is, lower priority

- [ ] **8. Consider splitting `core/rules/resolver/Handlers.kt` (994 lines)**
  Status: Not started.
  Large but it's genuinely one concern (the `applyEffect` dispatch table
  over ~28 private per-`Effect` handlers). If split at all: by domain
  (Damage/Status, Movement, Turn/Reaction, Misc), with shared private utils
  (`rollD20`/`fizzle`/`withEntity`/`statusTickEffects`) staying in a small
  `HandlerSupport.kt`. Not urgent — revisit only if it keeps growing.

- [ ] **9. Revisit designer panel sizes** (`ActionPanel.kt` 581,
  `AiProfilePanel.kt` 365, `ActionUpgradePanel.kt` 342 lines)
  Status: Not started.
  Worth a look after the Tier 1/2 items land; not "huge" by this repo's
  own bar on their own.

## Tier 3 — designer editor-shell duplication (found doing a dedicated
## duplicate-component survey of `designer/`, separate pass from Tier 1/2)

- [x] **10. `CatalogListDetailPanel<T, ID>` — list+detail-editor shell
  (~20 near-identical copies → 1)**
  Status: **Done.** Every `XxxPanel.kt` hand-rolled the same "220dp
  `PAPER_SHEET` sidebar of clickable/highlightable rows + `+ New X`
  button, selected item's editor (or a placeholder) on the right" shell.
  Pulled into `DesignerWidgets.kt`'s `CatalogListDetailPanel` and migrated:
  `StatusPanel`, `HazardPanel`, `ItemPanel`, `FeaturePanel`,
  `ArchetypePanel`, `EventPanel`, `ShopPanel`, `LootPanel`,
  `ActionUpgradePanel`, `CampaignPanel`, `GuidePanel`, `AiProfilePanel`,
  `ActionPanel`, `EncounterPanel` (14 panels). Selection state lives
  inside the component; `detail`'s `onRemove` gets a `selectId` callback
  so it can still hand back a fallback selection exactly like every
  panel's old `onRemove` did. `onNew` returns a nullable id so a guarded
  create (`ActionUpgradePanel`'s "no actions yet" case) can no-op instead
  of always creating+selecting something.
  **Deliberately NOT migrated** (each a real structural variant, not
  laziness):
  - `TriggerZonePanel.kt` — 240dp sidebar, inlines its editor directly in
    the main composable instead of a separate `XxxEditor` function, uses
    early `return` instead of if/else, and puts "Delete" inside the NAME
    row instead of below it.
  - `PropPanel.kt` — 240dp sidebar, `+ Add Prop` button lives ABOVE the
    list not below it (and does double duty as an asset-import flow, not
    a bare id-generator), rows show a sprite thumbnail, list is sorted by
    id, and there's no remove/delete at all (`PropDef`s are never
    deleted, only edited) — self-healing via `LaunchedEffect` on top,
    which the generic shell has no slot for either.
  - `PoolsPanel.kt` — pools aren't id-keyed (`Catalog.encounterPools` etc.
    are plain lists), so it's index-based CRUD with three side-by-side
    sections, not a single list+detail split at all.
  - `PlaytestPanel.kt` — a launcher (pick encounter + party, spawn a
    throwaway `GameState`), not catalog CRUD; never had a list+detail
    shape to begin with.
  - `MapEditorPanel.kt` / `OverworldMapPanel.kt` — real spatial map
    editors with canvas + toolbar beyond a plain sidebar list; tracked
    separately by item #4 above, not folded into this pass.

- [x] **11. `OverlayEditorPanel` — floating "Title / Delete / Close"
  overlay shell (5 copies → 1)**
  Status: **Done.** `TriggerEditorPanel`/`GateEditorPanel`
  (`MapOverlayPanels.kt`) and `PropInstanceEditorPanel`/
  `DecorationEditorPanel` (`PropWidgets.kt`) all hand-rolled the same
  `Column(widthIn(280–340dp).background(PAPER_SHEET).padding(12dp)) {
  Row { title; Delete; Close }; ...content }` — pulled into
  `DesignerWidgets.kt`'s `OverlayEditorPanel` and migrated all four.
  **Deliberately NOT migrated**: `OverworldMapPanel.kt`'s
  `MarkerZoneEditorPanel` — its header only has a Close button, no
  Delete (removal is a separate conditional "Remove Marker" button
  further down the body, only shown once something's actually assigned
  to the tile) — forcing it through a shell that always renders a
  Delete button would change its behavior, not just its plumbing.

- [x] **12. `freshId` — auto-increment id generator (~18 copies → 1)**
  Status: **Done.** The `var n = catalog.xs.size + 1; while (XId("x$n")
  in catalog.xs) n++; val id = XId("x$n")` pattern, repeated at every
  `+ New X` button, is now `freshId(catalog.xs.size, "x", ::XId) { it in
  catalog.xs }` in `DesignerWidgets.kt`. Used by all 14 panels item #10
  migrated (folded into their `onNew` lambdas, not a separate pass).

- [ ] **13. Icon/sprite-picker duplication** (`ItemIconPicker`
  `ItemPanel.kt`, `StatusIconPicker` `StatusPanel.kt`, `ChestSpritePicker`
  `LootPanel.kt`, plus `ArchetypePanel.kt`'s inline character-sprite
  picker)
  Status: Not started.
  All four are the same shape — `InkSelect` over `listOf(null) +
  AssetManifest.xSprites`, a thumbnail preview, an "Import…" button that
  calls `AssetManifest.importSprite(source, kind = "...")`, and a
  "restart to see it in Playtest" note after import — differing only in
  which `AssetManifest` pool they read and which `kind` they import as.
  A parameterized `SpriteFieldPicker(pool: List<ManifestAsset>, kind:
  String, selectedId: String?, onSelect: (String?) -> Unit)` would
  collapse all four; watch for the already-documented `SpritePicker` vs.
  `ChestSpritePicker` naming trap (item #6 above) when doing this — these
  read from different pools on purpose, don't merge pools while merging
  code.

- [ ] **14. Tag-editor duplication** (`PropPanel.kt`'s comma-separated
  tags `InkTextField` vs. `SpritePanel.kt`'s own tag search/filter UI)
  Status: Not started.
  Both parse/render a `Set<String>` of free-form tags against a catalog
  of items, but `PropPanel.kt`'s is a raw comma-separated text field
  (`text.split(",").map{it.trim()}.filter{it.isNotEmpty()}.toSet()`)
  while `SpritePanel.kt` built real chip-style add/remove tag UI for the
  same underlying `ManifestAsset.tags` concept. Worth deciding on one
  shared tag-editing widget rather than leaving two different UX
  patterns for "edit this thing's tags" side by side.

- [ ] **15. Tint-swatch picker duplication** (`TINT_SWATCHES`
  `PropWidgets.kt` vs. `HAZARD_TINT_SWATCHES` `HazardPanel.kt`)
  Status: Not started.
  Both are `List<Pair<String, Int?>>` of named ARGB presets rendered as a
  `Row` of `InkButton`s with `emphasized = current == value` — differ
  only in their swatch values (prop/decoration tint presets vs. hazard
  fire/poison/ice/electric/void presets). A `TintSwatchRow(swatches:
  List<Pair<String, Int?>>, selected: Int?, onSelect: (Int?) -> Unit)`
  would collapse both call sites; the two swatch *lists* stay separate
  (different domains), only the rendering loop is the duplicate.
