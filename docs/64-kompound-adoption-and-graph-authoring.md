# 64 — Kompound adoption and graph authoring

Status: **phases 0-2 done** (toolchain, theme + `Ink*` facades, codec); **3a-3c done, phase 4 largely done** (read-only view, editable graph behind a Form/Graph switch on actions, status hooks, hazard hooks and map triggers, saved layout, damage-pipeline lane view); phase 4 (screen-by-screen migration) next. Supersedes the earlier designer-only
version of this doc (file renamed from `64-graph-authoring.md`).

[Kompound](https://github.com/KloosTech/Kompound) (the owner's own KMP UI
library) becomes the UI component library for **both** `:designer` and the
player-facing `:ui`, replacing the hand-rolled `Ink*` widgets. Its node graph
(`kompound-graph`) becomes the editor for effect trees (skills, statuses,
hazards, triggers).

## Decisions (made with the user)

1. **Kompound is the main UI library** in the editor and the game, used wherever
   a component fits.
2. **Keep the ink/parchment identity for now** (docs/16) by *theming* Kompound
   to it. Design is expected to be adjusted later; the theme is one file so
   that is cheap.
3. **Graph is for the designer first.** A player-facing graph (reconfiguring
   skills when upgrading, docs/59) is a possible later feature and is
   explicitly *not* designed here. Phase 3 keeps the codec UI-independent so
   it stays possible. See "Player-facing graphs (later)".
4. **Codec lives in the `:designer` source set**, plain Kotlin with no Compose
   imports. If a player-facing graph happens, extract it then.
5. **`RollAttack` stays a leaf node** (no hit/miss ports; no model change).
6. **Rollout order:** toolchain bump, theme + `Ink*` facades, graph codec and
   tab, then screen-by-screen migration.

## What does not change

- `:core:*` is untouched. AGENTS.md rules 1-7 and "no module depends on `:ui`"
  hold. Kompound is a UI library; it only enters `:ui`, `:designer`, `:app`,
  `:androidApp`.
- The board is one `Canvas` (`BoardRendering.kt`, `Director`,
  `AnimationPlayer`). Kompound replaces the *chrome* around it, never the board.
- **`GraphEngine` is not the runtime.** See "Why the graph is not the runtime".

## Current UI surface (measured)

| Ink widget | Calls | Kompound target |
| --- | --- | --- |
| `InkLabel` | 247 | `KText` |
| `InkButton` | 168 | `KButton` (variant, `emphasized` -> Filled) |
| `InkSelect` | 91 | `KDropdown` |
| `InkTextField` | 57 | `KTextField` |
| `InkStepper` | 50 | `KNumberField` / `KSlider`; no stepper in Kompound: **add `KStepper` upstream** |
| `InkTooltip` (desktop only) | 6 | `KTooltip` (common code, also gives mobile long-press) |

~613 call sites in 48 files; 4 files use raw Material. Total UI code ~18k
lines. Beyond widgets, Kompound also covers: `KBottomSheet` (action sheet,
docs/25), `KTabRow`/`KNavigationBar`, `KDialog`/`KAlertDialog`,
`KSnackbar`, `KDataTable`/`KTreeView` (inventory docs/47, catalog lists),
`KSplitPane`/`KScaffold` (designer layout), `KForm`+`KValidators`,
`KCommandPalette` (designer search), `KColorPicker`.

## Theming (phase 1)

Kompound reads colours, typography and shapes from `MaterialTheme` and its own
`KompoundTheme.tokens`. One new file, `ui/.../theme/InkKompoundTheme.kt`:

- `InkKompoundTheme { }` wraps `KompoundTheme(colorScheme = inkColorScheme,
  typography = inkTypography, shapes = inkShapes, tokens = inkTokens)`. Values
  come from the existing `InkTheme.kt` constants; nothing duplicated.
- Component-level deviations (e.g. parchment buttons with a hand-drawn
  outline) go through Kompound's `style = Style { }` defaults
  (`KButtonDefaults.style(...)` as base), centralised in the same file, never
  inline at call sites.
- Gaps found while theming are **fixed upstream in Kompound** (the owner
  controls it) rather than worked around here: record each as a Kompound issue
  and bump the pinned version.
- Dark/light: ink theme is single-mode today; provide the one scheme, do not
  add a toggle.

## `Ink*` facades (phase 1)

Keep every `Ink*` function and signature; reimplement the body on Kompound.
Zero call-site churn, one visual switch, easy to compare before/after.

```kotlin
@Composable fun InkButton(label: String, modifier: Modifier = Modifier,
    emphasized: Boolean = false, flashColor: Color? = null, onClick: () -> Unit) =
    KButton(onClick, modifier, variant = if (emphasized) Filled else Tonal) { KText(label) }
```

Features the facades must preserve (they exist for gameplay reasons):
`flashColor` (hit/heal flash), the 64 px touch-target minimum, portrait-phone
layout (docs/15). If Kompound cannot do one, fix upstream or keep that facade
custom and document it here.

Then migrate call sites to `K*` directly screen by screen (phase 4) and delete
the facade only when no call site remains. Deviation from "use Kompound
components everywhere" is allowed and must be documented at the deviation.

## Why the graph is not the runtime

| AGENTS.md rule | `GraphEngine` conflict |
| --- | --- |
| 1. No Compose/coroutines in `:core:model`, `:core:rules` | Engine needs both. |
| 2. All rolls via `RngState` | Concurrent runners cannot thread an `RngState` deterministically. |
| 4. State immutable, engine is a reducer | Signal-driven observable engine is not `(GameState) -> (GameState, events)`. |
| One code path per question | `preview()` runs the real resolver in `RngMode.Expected`; a graph executor would be a second implementation. |
| Event order is a contract | Concurrent node completion has no stable order; golden event lists would flake. |

`EffectTemplate` / `DamageStep` stay the serialized source of truth in
`content/catalog.json`. The graph is a **view and editing surface** with a
codec to and from them.

## Graph authoring design

### Node vocabulary

One node kind per `EffectTemplate` subtype; ports derived from fields.

| `EffectTemplate` | Node | In | Out | Notes |
| --- | --- | --- | --- | --- |
| `DealDamage`, `ApplyStatus`, `Heal`, `RemoveStatus`, `Teleport`, `SpawnEntity`, `DestroyEntity`, `ShowMessage`, `OpenGate`, `SetTerrain`, `SetHazard` | leaf | `in` | `next` | Fields in node body. |
| `RollAttack` | leaf | `in` | `next` | Hit/miss internal to handler; **not split (decided)**. |
| `RollSave` | branch | `in` | `success`, `fail`, `next` | Nested lists start at `success`/`fail`; `next` continues the outer list. |
| `Push` | branch | `in` | `wallHit`, `next` | Same shape. |

A **start node** per hook (`Cast`, `OnTurnStart`, `OnMoved`, `OnDeath`,
`OnHitByAttack`, `OnEnter`, ...) owns the list head. One graph document per
owner (`ActionDef`, `StatusDef` hook, `HazardDef` hook, `TriggerPlacement`).

### Wires

A wire means "then", not data. Single port type `flow`. A `ConnectionPolicy`
enforces one outgoing wire per output and one incoming per input: chains and
forks only, no merges (a merge has no `EffectTemplate` representation, so
`compile` stays total). `Ref.Slot` / `StackRef` / other fields are edited in
the node body (dropdowns), not as wires.

### Compile (`Graph -> List<EffectTemplate>`)

1. From the start node's `out`, follow `next`, one template per node.
2. A branch node compiles its `success`/`fail`/`wallHit` chain into the nested
   list, then continues along `next`.
3. **Order is wire order, never canvas position.**
4. Never fail silently (rule 7). Report errors with node ids: orphan node,
   fan-in/fan-out, cycle, required field blank, anything `CatalogValidator`
   rejects (reuse it; do not re-implement).
5. Run `CatalogValidator` on the result. The editor is not the only defence.

`project` (the inverse) is deterministic: node ids derive from the template
path (`0.fail.1`), so saved layouts stay stable. Invariant, enforced by test:
`compile(project(x)) == x` for every catalog entry.

### Slick design (what "configurable with a slick design" means here)

- Node chrome via `KNode` with per-kind accent colour from the ink palette:
  damage = red, status = purple, movement = blue, flow/branch = neutral.
- Inline editors in node bodies (`KNumberField`, `KDropdown`, dice-spec field),
  type-ahead status/archetype pickers (`KCombobox`), `KCommandPalette`-style
  "add node" (Ctrl+K / right-click via `KContextMenuArea`).
- Branch nodes label ports "Success"/"Fail"; leaf nodes show a one-line
  summary when collapsed (`collapsible = true`).
- Live preview: node status chips and edge labels from `preview()` output
  (expected damage per node), via `KNodeGraph(nodeStatus, edgeLabel)`.
- Auto layout (`GraphLayout`) as default; user positions saved to a sidecar.

### Layout storage

Positions/collapsed flags go in a designer-only sidecar,
`content/graph-layout.json` (`ownerKey -> templatePath -> x,y`), never in
`catalog.json` (churn, ships in the player build). Missing entry means
auto layout; stale entries are ignored.

### Damage pipeline view (docs/18)

A read-mostly second graph: eight fixed lane nodes (Retarget, Prevent, Convert,
Scale, Reduce, Absorb, Apply, After). Each contributed `DamageStep` is a card
on its lane labelled with source and `StepCondition` summary. Selecting an
entity shows only the steps it would collect (same source order as `stats()`).
Editing happens in the owning definition's panel; the view links back.

### Preview and trace

`preview()` is unchanged and the only evaluator. Mapping events to nodes needs
the template path on `EffectCause` (docs/62), the one possible model change,
deferred to phase 3b. Pins/test inputs use the scenario DSL, not Kompound
pins.

## Player-facing graphs (later, not designed)

The user may want players to reconfigure skill graphs when upgrading (relates
to docs/59 action upgrades). Open and deliberately not decided now:

- What is configurable: swap/insert whitelisted nodes, reorder, retarget, or
  only choose among authored variants?
- Constraint model: the player must never produce an invalid or unbalanced
  chain, so the editor needs a constrained mode (slots with allowed node
  kinds) rather than the free designer canvas.
- Persistence: a player's configured graph is run state (`:core:run`,
  docs/11), compiled to `EffectTemplate` on save; needs a snapshot migration
  (docs/06).
- Mobile UX: touch graph editing on a phone; `KNodeGraph` has pinch/zoom, but
  portrait-phone ergonomics need prototyping.

Phase 3 keeps the codec Compose-free so this stays open. Explore in a separate
doc once the designer graph exists.

## Toolchain (phase 0)

| | before | needed |
| --- | --- | --- |
| Kotlin | 2.3.0 | 2.4.20 |
| Compose Multiplatform | 1.10.0 | 1.12.1 |
| KSP | 2.3.0 | 2.3.6 (2.3.12 needs AGP 9) |
| **AGP** | 8.7.3 | **9.1.0 or newer** (CMP 1.12.1's Android artifacts declare it; Kompound itself uses 9.4.1) |
| **compileSdk** | 35 | **37** (same artifacts) |
| Gradle | 8.9 | 9.x (AGP 9 requirement; 9.1.0, 9.5.1 and 9.8.0 are already in the local Gradle cache) |

Phase 0 verification result (2026-10-14, branch `spike/kompound-graph`):

- JVM/desktop (`:designer`, `:core:*` tests): **passes** on Kotlin 2.4.20 + CMP 1.12.1 + AGP 8.7.3.
- iOS simulator (`:ui:compileKotlinIosSimulatorArm64`): **passes**.
- Android (`:androidApp:assembleDebug`): **fails**. `checkDebugAarMetadata` reports 16
  issues: Compose 1.12.1 AARs need AGP >= 9.1.0 and compileSdk >= 37. So the
  bump is not "Kotlin + Compose": **it includes the AGP 9 migration**, which
  means Gradle 9, replacing `com.android.library` in KMP modules with
  `com.android.kotlin.multiplatform.library`, dropping `org.jetbrains.kotlin.android`
  from app modules (AGP 9 has built-in Kotlin), and rechecking Room/KSP wiring.
- `:ui` also fails the Android compile on `OverworldScreen.kt`: `onPointerEvent`
  is a desktop-only Compose API used in `commonMain`, which only resolved on
  Android by accident under CMP 1.10. Fix independent of the bump: replace with
  `pointerInput` handling `PointerEventType.Scroll`, or an `expect/actual`.
- Not run yet: `:app:run`, `:designer:hotRun` (Hot Reload 1.2.0), `:data` tests (stale
  `RunRepositoryTest` from in-flight `RunState` work).

Gate before phase 1: all of the above green, plus `:androidApp` on a real
device or emulator.

Kompound resolution: Maven Central only has `0.1.0-alpha01..03`;
`kompound-graph` needs the newer local builds (`0.1.0-alpha07` in Maven Local).
Until a release containing the graph is on Central, `mavenLocal()` (scoped to
group `tech.kloos`) is required and makes builds machine-dependent. Treat
"publish Kompound with graph to Central" as a prerequisite to merging
Kompound-dependent code to `main`, or keep this work on a long-lived branch.
Pin exact versions; wrap Kompound's graph types behind a thin `GraphCanvas`
adapter in `:designer` so an alpha API break touches one file.

The Compose Styles API is experimental. The `tech.kloos.kompound` Gradle
plugin supplies the opt-in; apply it in every module that calls Kompound
(`:ui`, `:designer`).

## Phases

0. **Toolchain.** Bump Kotlin/Compose/KSP **and migrate to AGP 9 / Gradle 9 / compileSdk 37** (split into commits: AGP+Gradle first on the old Kotlin, then Kotlin+Compose). Verify the gate
   above. No Kompound dependency yet.
1. **Theme + facades.** Add Kompound to `:ui` and `:designer`, write
   `InkKompoundTheme`, reimplement `Ink*` as Kompound facades, add `KStepper`
   upstream. Screenshot-compare designer and each game screen against the
   current look (live render, not reasoning from code).
2. **Codec, no UI. (done)** `designer/.../graph/EffectGraph.kt`, 22 tests in `EffectGraphCodecTest` incl. a round trip of every effect list in `content/catalog.json` (actions, status hooks, hazard hooks, map triggers) and a reflection guard that fails if a new `EffectTemplate` subtype or a new nested-effects field appears without codec support. `project`/`compile` in the `:designer` source set, plus
   catalog-wide round-trip test, deterministic ids, validation errors.
3. **Graph tab. (a-c done)** (a) read-only tab beside the form editor in `ActionPanel`,
   `StatusPanel`, `HazardPanel`; (b) editing with `GraphCommand` undo, compile
   on every change, validation on nodes, preview decoration (needs `EffectCause`
   path); (c) pipeline lane view.
4. **Screen-by-screen migration** to direct `K*` use: designer panels first
   (`KSplitPane`, `KDataTable`, `KCommandPalette`, `KForm`), then `:ui`
   (`KBottomSheet` for docs/25, inventory docs/47, dialogs, run screens). One
   screen per commit; delete facades when unused.
5. **Retire** `EffectTemplateEditor` after a full authoring pass in the graph
   with no fallback needed.

## Risks

- **Alpha library, experimental Styles API.** Mitigation: owner controls
  Kompound; pin versions; adapter for graph types.
- **Look regression on every screen.** Mitigation: facades first, screenshot
  diff per screen (see user's visual-verification preference).
- **Mobile ergonomics.** Kompound has 24 dp minimum targets; the game's
  portrait layout (docs/15) has its own constraints. Verify on a real
  Android device/emulator in phase 1, not only desktop.
- **Build coupling.** Maven Local dependency until Kompound is published.
- **Scope.** Phase 4 touches ~48 files; keep each screen independently
  shippable.

## Open questions

1. Where do the ink theme constants end and Kompound tokens begin (e.g. the
   parchment textures are images, not colours)? Resolve in phase 1; texture
   backgrounds probably stay a `Modifier` applied by the theme wrapper.
2. `KStepper` upstream: new component, or `KNumberField(stepButtons = true)`?
   Owner's call in the Kompound repo.
3. Publish plan for Kompound: which version contains graph + templates and
   goes to Central?
4. iOS: is the iOS target in scope for phase 1 verification, or compile-only?


## Phase 3b notes (editing, as built)

- **Write-back rule:** every graph change is compiled; only a valid result is written to the owner
  (`EffectGraphSync`). An invalid graph (an unconnected node, a removed wire) is shown under the canvas with the
  offending nodes flagged `Failed`, never written, never repaired. Undo/redo are written back too.
- **Echo guard:** the parent passes our own output back down as `effects`; `externalChange` ignores it so the
  user's layout, selection and undo history survive. A real outside change (Form tab, other action) reloads.
- **Fields are edited in an inspector** under the canvas (the form editor's own row, via the public
  `EffectTemplateRowEditor`), not inside nodes: a RollAttack row has eight fields and does not fit a 230 dp node.
- **Delete:** the inspector's Remove deletes the effect with its nested chains and bridges the neighbours
  (`deleteEffectNode`), like the form's Remove. The Delete *key* on the canvas is Kompound's plain
  `removeSelection` and does NOT bridge: the tail becomes an orphan and is reported. Known footgun; fix by
  intercepting delete in the canvas if it bites.
- **Change kind** (RollSave -> DealDamage) drops the chains hanging off ports that no longer exist.
- Port capacity One + `ConnectionPolicy(allowCycles = false)` means fan-in, fan-out and cycles cannot be drawn;
  a new wire into an occupied port replaces the old one, and the displaced node shows up as unconnected.
- **Not done:** status/hazard/trigger panels still use the form only; node positions are not persisted
  (`graph-layout.json` sidecar); copy/paste and multi-select edits are Kompound's defaults, untested here.
- **Verification:** unit tests on a bare `KGraphState` (ops, sync) plus Compose UI tests that click a node,
  see the inspector, press Remove and observe the written-back list. Not hand-driven in the real designer
  window (synthetic clicks are blocked by macOS accessibility permissions in this environment).

## Phase 3c and follow-ups (as built)

- **`EffectListEditor`** is the drop-in for `EffectTemplateListEditor`; actions, the four status hooks, the four hazard hooks
  and map triggers use it (owner keys `action:<id>`, `status:<id>/<hook>`, `hazard:<id>/<hook>`, `trigger:<id>`).
- **Layout sidecar** `content/graph-layout.json` (owner -> canonical path id -> x, y, kind). Written on every *valid* user
  change under canonical ids (an editor-made node `DealDamage_3` is stored as `2`, what `project()` will call it); an entry
  whose kind no longer matches is ignored (ids shift when the Form inserts an effect); a reload never writes the auto layout;
  a failed write is shown under the canvas. The file lives next to the *default* catalog, whichever file is loaded.
- **Pipeline tab** (`DamagePipelineView`): eight fixed lanes in the engine's order (pinned to `Handlers.dealDamage` by test;
  Retarget and Split share lane 1, Reflect is lane 8), cards hanging under their lane in collection order with source and a
  one-line summary. Pick an archetype, features, equipment, statuses to see what one entity collects, or nothing for the whole
  catalog. Cards are positioned, not wired (wires from a lane's right edge to a card's left edge loop backwards).
- **Gap found:** the designer has no editor for `damageSteps` / `healSteps` on statuses, items, features or archetypes
  ("deferred" in each panel's header comment). The catalog has one damage step today. The pipeline view is the natural place
  to author them (the lane decides the step type): next candidate.
- **Tab row:** the 22 tabs scroll horizontally by design (`weight(1f, fill = false)` + `horizontalScroll`, so Save/Load stay
  visible). The clipped "Ove…" is the scroll edge, not an overlap. Proper fix is `KTabRow(scrollable = true)` in phase 4.

## Phase 4 progress

- **Done:** the designer tab row is `KTabRow(scrollable = true)` (keyboard navigation, selected tab kept in view, Save/Save As/Load
  stay visible). Damage-step authoring, the pipeline editor and every graph surface are written directly on `K*` components.
- **Fit fix:** `KNodeGraph(fitOnFirstLayout)` fits once at first layout; the designer then maximizes, so graphs opened that
  way were fit to a stale canvas size (clipped headers, graph in a corner). `FitWhenSettled` re-fits once after the canvas
  size is stable for 300 ms, only once, and there is a Fit button. Not verified in the maximized window by hand.
- **Measured remaining surface** (raw `BasicText(` calls bypassing even the `Ink*` facades): `:ui` 136 across ~20 screens
  (CombatHud, InventoryScreen, ShopScreen, EventScreen, EncounterNodeScreen, LootRevealScreen, SettingsScreen, GuideScreen,
  RunApp, SplashScreen, UpgradeNodeScreen, OverworldScreen, ...), `:designer` 100 across the panels. `Dialog(` x3 and `Popup(` x2
  in the designer, no `:ui` dialogs. These are the targets: `BasicText` -> `KText`, hand-built dialogs -> `KDialog`/`KAlertDialog`,
  hand-built lists -> `KListItem`/`KDataTable`, the battle action sheet -> `KBottomSheet`.
- **Rule for each screen:** one screen per commit, screenshot before and after (live render), keep gameplay behaviour
  identical (hit flash colours, 64 px targets), delete a facade only when its last caller is gone. The battle screen and the
  action sheet (docs/15, docs/25) need a device pass, not only desktop.

## Phase 4 outcome (2026-10-14)

Done, all on Kompound components and verified by a live render where it is visual:

- **Text:** every `BasicText(text, style = TextStyle(..))` in `:ui` and `:designer` (236 calls, 40 files) is now
  `KText(text, textStyle = TextStyle(..))`; colours and sizes are unchanged because the ink type scale is set in
  `InkKompoundTheme` without line heights.
- **Tabs:** `KTabRow(scrollable = true)` for the 22 designer tabs.
- **Toggles:** five identical hand-built chip boxes -> `InkToggleChip` (`KChip`), the ☐/☑ glyph row -> `InkCheckbox`
  (`KCheckbox`), the Settings On/Off button -> `InkSwitch` (`KSwitch`).
- **List + editor shell:** `CatalogListDetailPanel` (used by 15 designer panels) is now `KSplitPane` + `KListItem`: draggable
  divider (starts at 220 dp and tracks the window until the user drags it), dense rows, selected row highlighted.
- **Graph surfaces, step editor, pipeline:** written on `K*` from the start.

Deliberately NOT migrated, with the reason:

- **Cursor-following hover popups** on the map canvases (`MapCanvas`, `OverworldMapPanel`): `KTooltip` anchors to a component,
  not a pointer position. Kept as `Popup`.
- **The board** (`BoardRendering`, `Director`, `AnimationPlayer`): one `Canvas` by design (AGENTS.md).
- **Battle HUD (`CombatHud`, `App.kt`) and the action sheet** (`KBottomSheet` candidate, docs/25): gameplay-critical, tuned for
  portrait phones; they need a device pass, not a desktop screenshot. Their `BasicText` -> `KText` rewrite is applied in the
  working tree.
- **`InkSelect` rows with thumbnails, `InkStepper`:** Kompound gaps (see top of `InkComponents.kt`): a per-row slot on
  `KDropdown`, and a stepper component.
- **Run screens' lists (Inventory, Shop) -> `KListItem`/`KDataTable`:** not done; they are laid out around artwork icons and
  prices and would be reflowed. Worth doing together with a device pass.
- **No hand-built dialogs existed** (the three `Dialog(` hits were Swing file choosers).

Commit hygiene: roughly 30 files carry both this migration and unrelated uncommitted work in the same working tree; the
migration was committed only for files where it was the sole difference from HEAD (see `git log`). The rest is applied but
uncommitted: commit them together with their other changes.

## View mode and edit mode (2026-10-14)

A `KNodeGraph` inside a scrolling panel takes the mouse wheel (zoom/pan) and drags for itself, so the page could not be
scrolled with the pointer over it. Embedded graphs are therefore **pictures**, and editing is a separate full-window mode:

- **View mode (in the panel):** `StaticGraph` — as wide as the panel, as tall as the graph needs (120-460 dp, from estimated
  node sizes), fitted to fill that box, no grid, and covered by a shield that takes no scroll or drag, so the wheel scrolls
  the page. A click on it, or the **Edit graph… / Edit pipeline…** button, opens edit mode.
- **Edit mode:** `FullscreenEditor`, a window-filling `Dialog` (not `KDialog`, which wraps its body in its own vertical
  scroll) with a Done button. The canvas owns the pointer: drag to pan, wheel to zoom, click to select, double-click to add.
  Toolbar, status line and inspector are in the dialog; a tall inspector scrolls inside a bounded strip.
- Both the effect graph (`EffectsEditorWithGraph`) and the pipeline tab (`DamagePipelineView`) work this way. Writes go
  through the same `onChange` / `onCatalogChange` as before, so the picture behind the dialog updates live.
- **Tests:** `GraphViewModeTest` scrolls the page with the wheel over a picture (and a control test pins that an unshielded
  canvas does swallow the wheel: if Kompound ever stops doing that, the shield can go).
