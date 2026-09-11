# Cleanup tracker

Separation-of-concerns pass: split huge files along their natural seams,
consolidate duplicated widgets/helpers found across `ui`/`designer`. Ranked
by impact vs. risk from a repo-wide line-count + duplicate-symbol survey.
Each item updates its own Status line as it lands; check off the box too.

Status legend: **Not started** / **In progress** / **Done**.

---

## Tier 1 — biggest, lowest-risk wins

- [ ] **1. Split `ui/App.kt` (2387 lines → ~3 files)**
  Status: Not started.
  - `~685–1541`: `MapAssets`/`TexSheet`/`PropSprite` + ~25 `DrawScope.drawXxx`
    functions + the `Board` composable → `ui/BoardRendering.kt`
  - `~169–684`: `TurnOrderStrip`/`PartyBar`/`ActionGrid`/`InspectPanel`/
    `CombatLogPanel`/etc (HUD widgets) → `ui/CombatHud.kt`
  - Remainder (~1000 loc, the `App` composable itself — Selection state
    machine, tile-tap dispatch, dice-roll flow) stays in `App.kt`
  - Pure move, no logic change. Gotcha: moved `private fun`s need `internal`
    once they're in a sibling file (same package, so that's sufficient).

- [ ] **2. Split `designer/MapEditorPanel.kt` (1758 lines → ~4 files)**
  Status: Not started.
  - `PropPicker`/`PropThumbnail`/tool swatches (Terrain/Wall/Gate/Spawn/
    Trigger) → `designer/PropWidgets.kt` — these are already imported by
    `StatusPanel.kt`/`ItemPanel.kt`/`OverworldMapPanel.kt`, wrong to live
    inside a map-editor-specific file
  - `MapCanvas` + its own `drawXxx` helpers + `wallSegment`/
    `wallOutlineSegments` → `designer/MapCanvas.kt`
  - `TriggerEditorPanel`/`GateEditorPanel`/`PropInstanceEditorPanel` →
    `designer/MapOverlayPanels.kt`
  - Leaves `MapEditorPanel.kt` as just top-level layout+state (~350 loc)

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

- [ ] **5. Consolidate `IntField`/`FloatField` duplicates**
  Status: Not started.
  `IntField` has 5 private near-identical copies (`ActionUpgradePanel.kt`,
  `ModifierEditor.kt`, `RunEffectEditor.kt`, `EffectTemplateEditor.kt`,
  `AiProfilePanel.kt`); `FloatField` has 2 (`ModifierEditor.kt`,
  `MapEditorPanel.kt`). The `ui.ink` design-system package (`InkTextField`/
  `InkStepper`/`InkSelect`) already exists — these numeric fields never got
  promoted into it. Move one canonical copy of each there.

- [ ] **6. Consolidate `SpritePicker` duplicates**
  Status: Not started.
  Defined separately in `MapEditorPanel.kt` and `LootPanel.kt` — same
  "closed/open picker" shape their own doc comments already say is shared
  with `StatusIconPicker`/`ItemIconPicker`. Never actually consolidated to
  one implementation.

- [ ] **7. Consolidate `wallSegment`/`wallOutlineSegments` duplicates**
  Status: Not started.
  Near-identical `WallEdge` → line-segment geometry in `ui/App.kt` and
  `designer/MapEditorPanel.kt`. Small (~40 loc), low urgency — bundle with
  #1/#2 since both files are already being split anyway.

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
