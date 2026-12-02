# Improvements — the editing experience

A living backlog for the **designer** (the authoring tool) and everything a content author touches. Not a spec
(those are in `docs/`), not a bug list (`KNOWN_ISSUES.md`), not refactoring chores (`CLEANUP.md`).

## What we optimise for

1. **Intuitive, explained in place.** An author should never have to read source or a doc to learn what a field,
   port, lane or colour means. The explanation lives where the thing is: a tooltip, a one-line hint under the field,
   an empty-state sentence, a worked example. If something needs a doc to be understood, the UI is unfinished.
2. **Power to craft interesting gameplay loops.** Intuitive must not mean shallow. Every rule the engine supports
   (statuses, hazards, damage pipeline, triggers, upgrades, run structure) should be reachable from the editor, and the
   editor should help the author *see what their combination does* (preview, trace, simulate) so loops can be tuned,
   not guessed.

When the two conflict, keep the power and add the explanation.

## How we maintain this file

- **Add on discovery.** Anything that made you (or an agent) stop and wonder "what does this do?" or "how do I make X?"
  goes into **Inbox** the moment it is noticed, one line is enough.
- **Entry shape:** `- [ ] **ID Title** — what & why. _Notes/links._` Status: `[ ]` open, `[~]` in progress, `[x]` done.
  Priority tag `P1` (blocks a core loop or confuses most authors), `P2` (clear win), `P3` (nice to have).
  Effort tag `S` (an hour), `M` (a day), `L` (several days).
- **Triage** Inbox into a section when it has a priority and an effort. Keep each section roughly ordered by priority.
- **Finish properly:** when done, tick it, add the commit hash and move it to **Done log** (newest first). A done item
  stays in the log; it is how we remember *why* the editor looks the way it does.
- **Verify, don't assume:** an item marked done says how it was verified (test name, or "looked at it live"). Anything not
  hand-tested in the real designer window says so.
- IDs are stable (`E-` explain, `L-` loops, `U-` usability, `R-` rough edges). Never reuse one.

---

## Inbox

_(new, untriaged — newest first)_

- [ ] **U-NEW** — _start here._
- [ ] Equipment screen (`ui/.../run/EquipmentPanel.kt`, `InventoryScreen.kt`): slot set is my reading of the reference
  mock-up (Helm, Armor, Gloves, Legs, Boots | Amulet, Cloak, Ring x2 | MainHand, OffHand) — confirm or change it
  (`Slot` enum in `core/model/Equipment.kt`). Empty slots show a text label, not the reference's silhouettes; no art
  exists for those yet. Existing items have `validSlots` of old slots only, so nothing yet fits Cloak/Gloves/Legs/Boots.
  The Ring of Strength/Dexterity icons are club sprites (item content, not UI).
- [ ] The Rest screen's camp figures (`ui/.../run/RestScreen.kt`, art in `composeResources/files/rest/`) are matched to
  party members by the archetype's `spriteId` (`knight`/`priest`/`rogue`/`wizard`). Only Warrior (`knight`) exists today.
  Make it an explicit, designer-editable field on `Archetype` once Priest/Rogue/Wizard are authored, and decide what a
  second member of the same class (or a fifth member) should look like — currently extras take any empty seat.
- [ ] Encounters silently drop enemies and loot containers when the map has fewer free tiles of that spawn role than the
  count asks for (`StartEncounter.kt`: `removeFirstOrNull() ?: return@repeat`). AGENTS rule 7 says never fail silently.
  Validate in the editor (count vs the map's zone tiles) and ideally in `CatalogValidator`. (`P1` `M`)
- [ ] Features can only reach heroes (via an item's `grantsFeature`); an enemy archetype has no way to carry one. Decide
  if archetypes should list features, since it is the obvious way to share a bundle across enemies. (`P2` `M`)
- [ ] In-game Guide item page says "Sells for ~{basePrice} gold" but selling gives half (`sellValue` in core/run Shop.kt).
  Show the real sell value. (`P2` `S`, `ui/.../GuideScreen.kt:308`)
- [ ] Action panel: at ~1000 px wide the targeting row's dropdowns stretch to 280 px and squeeze "TARGETING PREVIEW" into a
  one-letter-wide column. Looks pre-existing, not from the help work. (`P2` `S`)

---

## E — Explain everything in place (priority theme 1)

The rule: **every label, port, colour, tab and button answers "what is this?" and "what happens if I change it?" without
leaving the screen.** Tooltips (`KTooltip`, which also works on touch via long press) are the default; hints under fields
and empty states cover what a tooltip is too small for.

- [~] **E-01 One glossary, many tooltips** `P1` `M` — _framework done (`designer/.../help/`: `HelpKey` -> `HelpStrings` ->
  `HelpLabel`/`HelpTip`, English in `EnglishHelp`, locale fallback via `withFallback`); seeded: action costs, Ref/StackRef, 14
  effect kinds. Still to seed: targeting, statuses/expiry/advantage, pipeline steps, triggers, hazards, map tools._ a single source of truth (`designer/.../help/Glossary.kt`, id ->
  short text + optional example) that tooltips, field hints and the Guide screen all read, so wording is written once.
  Seed it from docs/03 (statuses, advantage), docs/05 (costs: Main/Quick/Reaction/Free, AP, mana, charges), docs/18
  (pipeline steps), docs/36 (triggers), docs/63 (hazards).
- [~] **E-02 Tooltip on every form label** `P1` `L` — _done: Actions, Statuses, Archetypes, Items, Hazards, Encounters, Features, Action upgrades (`ExplainedLabelsTest` keeps them that way: add a panel to its list when finished). Next: AI profiles, Events, Shops, Loot, maps/triggers, overworld, then the rest._ start with the panels authors use most (Actions, Statuses,
  Archetypes), then the rest. Include units and consequences: _"Within tiles of the other: blank = any distance"_,
  _"Quick is not a cheaper Main"_, _"Expiry: Until concentration lost"_.
- [ ] **E-05 Say what is NOT enforced** `P1` `S` — fields that exist but do nothing must be labelled in the UI, not only
  in a doc comment (`StepCondition.maxPerRound` today shows a hint; audit for others).
- [ ] **E-06 Validation messages that explain and point** `P1` `M` — the green/red strip says _"Valid"_ or lists raw
  problems. Each problem should say what is wrong, why it matters ("this action would crash the resolver"), and be a
  click-to-jump to the offending field.
- [ ] **E-07 Empty states that teach** `P2` `S` — a panel with no entries, a lane with no steps, an action with no effects
  each says what it is for and offers the first step (_"Add an effect, or start from a template"_).
- [ ] **E-08 Worked examples next to the hard concepts** `P2` `M` — damage pipeline ("a ward: Retarget to whoever applied it,
  within 2 tiles"), reactions, concentration, taunt vs redirect. One real example from the catalog per lane/feature, one
  click to load it.
- [ ] **E-09 Hover-explain keywords inside summaries** `P2` `M` — in generated text ("Applies Bleeding (2x)") the status
  name is hoverable and shows that status's own description and numbers.
- [ ] **E-10 Plain-language "what does this do" sentence everywhere** `P2` `M` — the Action panel has the live summary;
  give statuses, hazards, items and features the same, from the same `describe*` functions the in-game Inspect uses.
- [ ] **E-11 First-run checklist** `P3` `M` — _"Make your first action → give it to an archetype → put the archetype in an
  encounter → Try Out"_, ticking itself off. Dismissable.
- [ ] **E-12 Keyboard shortcut overlay** `P3` `S` — `?` lists every shortcut (graph delete/undo, tab arrows, palette).

## L — Craft interesting gameplay loops (priority theme 2)

Features that let an author *build* and *tune* combinations, not just fill in forms.

- [ ] **L-01 Simulate and compare** `P1` `L` — pick a party, enemies and map, run N seeded battles with the real AI, report
  win rate, rounds, damage dealt/taken per action. Re-run after an edit and show the delta. Uses the resolver and
  `RngState`, so results are reproducible (docs/02, docs/09).
- [ ] **L-02 Numbers on the graph** `P1` `M` — each effect node shows expected damage / hit chance from `preview()`
  (`nodeStatus` + `edgeLabel`); needs the template path on `EffectCause` (docs/62, docs/64 phase 3b).
- [ ] **L-03 Event trace tied to the graph** `P1` `M` — after Try Out, the event list is a timeline; selecting an event
  highlights the node (or damage-pipeline step) that caused it.
- [ ] **L-04 Heal steps in the pipeline editor** `P1` `M` — `HealStep` has the same shape as `DamageStep` and no editor.
  Add a second, shorter lane view (Prevent, Scale) and the same add/edit flow.
- [ ] **L-05 "Where is this used?" and safe rename** `P1` `M` — every status, hazard, item, action and archetype shows the
  definitions that reference it, with click-through; deleting or renaming warns about (or fixes) the references.
- [ ] **L-06 Interaction sandbox** `P2` `M` — pick two or three statuses/hazards/items and apply them to a dummy entity to
  see how they stack (burning + ward + resistance), with the pipeline lanes lighting up per damage instance.
- [ ] **L-07 Balance table** `P2` `M` — sortable `KDataTable` of all actions (cost, range, expected damage, targets) and
  archetypes (HP, AC, speed) with outliers flagged. Drives "is this ability too good?" conversations.
- [ ] **L-08 Duplicate as variant + templates** `P2` `S` — duplicate any definition; ship a handful of starter templates
  (single-target hit, AoE save, DoT status, ward, aura hazard). Copy/paste nodes across actions.
- [ ] **L-09 Reusable chains (subgraphs)** `P2` `L` — "standard hit" defined once, used by many actions
  (Kompound has linked subgraphs). Needs a model decision (docs/64 open question).
- [ ] **L-10 Run-loop graph** `P2` `L` — encounters, events, shops and pools as a flow graph (campaign authoring, docs/49,
  docs/13): the macro loop (what comes after what, with branches) is currently spread over several tabs.
- [ ] **L-11 Upgrade diff** `P2` `S` — an action upgrade (docs/59) shows the base action next to the patched one, with the
  changed numbers highlighted. Essential for tuning meta-progression.
- [ ] **L-12 Hazard and trigger preview** `P2` `M` — step a unit across a hazard/trigger tile in the map editor and see the
  ticks, with the cause trace (docs/63, docs/36).
- [ ] **L-13 Player-facing skill graph (explore)** `P3` `L` — let players reconfigure an action's graph when upgrading
  (docs/64 "Player-facing graphs"). Needs a constrained editor, persistence in run state, and a phone UX prototype.
- [ ] **L-14 Authoring for AI behaviour** `P3` `L` — AI profiles are tiered lists (docs/21); a visual "why did the AI pick
  that" explanation would make tuning enemies far less guesswork.

## U — Usability of the editor itself

- [ ] **U-01 Search and jump anywhere** `P1` `M` — `KCommandPalette` (Ctrl+K): type a status/action/map name, land on it
  in the right tab. Also recent items.
- [ ] **U-02 Catalog-level undo/redo + dirty marker + autosave** `P1` `M` — only the graph has undo today. Show unsaved
  changes, offer revert, keep a rolling backup of the catalog before overwrite.
- [ ] **U-03 Cross-links between panels** `P1` `S` — from a status: "show in pipeline", "used by N actions"; from an action:
  "edit in graph", "Try Out"; from a map trigger: open its graph.
- [ ] **U-04 Group the 22 tabs** `P2` `S` — Content / World / Run / Tools sections, with a visible scroll affordance on the
  tab row (some tabs sit off-screen today with no hint).
- [ ] **U-05 Graph: keyboard and clipboard** `P2` `M` — copy/paste/duplicate nodes, Delete that bridges neighbours (see R-01),
  add-node via keyboard, align/snap, comments, a minimap for big graphs.
- [ ] **U-06 Pickers with names and icons** `P2` `M` — id fields become searchable `KCombobox` pickers showing name and icon,
  never raw ids.
- [ ] **U-07 Validation dock** `P2` `M` — all problems in one list with jump-to, filterable by tab (builds on E-06).
- [ ] **U-08 One-click Try Out from anywhere** `P2` `S` — and hot-reload the catalog into an open Playtest window.
- [ ] **U-09 Remember the workspace** `P3` `S` — last tab, selection per tab, Form/Graph choice, window size.
- [ ] **U-10 Numeric fields that fit the data** `P3` `S` — sliders for 0..1 fractions, a dice picker for `DiceSpec`,
  steppers that do not need two buttons (needs `KStepper` upstream in Kompound).
- [ ] **U-11 Designer MCP server in the loop** `P3` `M` — the embedded MCP server (docs/56, docs/57) should expose the graph
  and pipeline operations, so an agent can author through the same validated paths as a human.

## R — Rough edges found while building (factual, verify before fixing)

- [ ] **R-12 Kompound: tooltip on a port** `P3` `S` — `KNodeScope.Output/Input` take only a label, so port help is shown
  on the whole node. A `tooltip` parameter upstream would let the label itself explain. _User's repo; not done._
- [ ] **R-13 Roll Save's DC field is mostly ignored** `P1` `S` — the engine derives the DC as 10 + the caster's modifier
  in the save's ability whenever anyone caused the effect (every action); the authored DC only applies to a status ticking
  on its own. So the DC box in the form does nothing for actions, and the graph summary ("DC 10 + caster's Dex modifier")
  is the truthful text. The glossary says so; the form should hide or grey the field, or the engine should honour it.
  Authors who want a harder save have no lever except the caster's ability score. _Found while checking the summary text._

- [ ] **R-09 `Ref.Slot` can never resolve** `P2` `S` — no code puts an entity into `ActionCtx.slots` (only the int
  `STATUS_STACKS_SLOT`), so every `Slot` ref picks nobody. Either implement slots (a "remember this target" effect?) or
  remove the option from the picker. The picker already warns. _Found while writing E-03._
- [ ] **R-10 `Cost.hpCost` and `Cost.charges` are stored but never applied** `P1` `S` — `canAffordAction`/`Perform`
  only look at AP, mana, movement and the Quick/Reaction flags; `charges` is only checked to exist by the content
  validator. Decide: implement (blood magic and consumables are real gameplay loops) or label in the UI (E-05).
  Glossary already says "not enforced".
- [ ] **R-11 Reaction wording** `P3` `S` — an action used as a reaction gets its targets from the triggering event, not
  from targeting, so "Each target" means something slightly different there. The Action-context help does not say so.

- [ ] **R-01 Delete key does not bridge neighbours** `P1` `S` — deleting a middle node on the canvas orphans its tail (the
  inspector's Remove bridges). Intercept delete in the editor. _docs/64 phase 3b._
- [ ] **R-02 `StepRef.Fixed` takes a runtime entity id** `P1` `S` — meaningless at authoring time. Replace with a pick of
  archetype / spawn tag, or hide behind an explanation (E-03).
- [ ] **R-03 Wires cross on RollSave branches** `P3` `S` — Success and Fail targets are laid out in an order that crosses
  their wires. Layout hint or manual swap.
- [ ] **R-04 Cursor-following map popups are bespoke `Popup`s** `P3` `S` — `MapCanvas`, `OverworldMapPanel`; no Kompound
  equivalent (a `KTooltip` anchors to a component). Consider an upstream "pointer tooltip".
- [ ] **R-05 `graph-layout.json` lives next to the default catalog** `P3` `S` — loading another catalog file still uses
  the default sidecar.
- [ ] **R-06 Kompound gaps worked around in `Ink*`** `P3` `M` — `KDropdown` per-row content slot, `KStepper`
  (`InkComponents.kt` header lists them).
- [ ] **R-07 Not hand-verified** `P2` `S` — the Form/Graph toggle in real panels, fit after the window maximizes, Escape to
  close the full-window editor, the split-pane divider while dragging. Covered by tests/preview renders only.
- [ ] **R-08 Battle HUD, action sheet, Inventory and Shop still use bespoke widgets** `P2` `L` — need a device pass before
  moving to Kompound (docs/64 phase 4 outcome).

---

## Done log

_(newest first; commit hash and how it was verified)_

- [x] **Status "Beneficial" toggle** — `StatusDef.beneficial` had no field, so every authored status looked like a buff to the
  AI. Now a checkbox with an explanation. Verified: compiles, suite green, not exercised in the AI.

- [x] **E-04 Graph legend, node and port help** — a Legend button (panel and full-window editor) lists the header colours,
  the port meanings and what a wire means; hovering an effect node shows what the effect is, its whole summary (so an
  "Invalid reference" is readable) and what each output port does. Colours come from the same `FxGroup` the legend lists.
  Verified: pure tests (every port/kind/group has help, tooltip text), UI tests (legend shows/hides in the panel), a render.
  Hover not hand-checked. _Port labels themselves have no tooltip: Kompound's `Output` row has no slot for one (see R-12)._

- [x] **E-03 Ref and StackRef pickers explain themselves** — each option shows what it means for the list it sits in
  (action / status hook / hazard / map trigger via `LocalRefContext`) and is flagged red where it does nothing
  (`Slot` everywhere, `TickingStatus` outside a status hook). Verified: pure tests for the per-context mapping, UI tests
  that the open picker shows the wording and the warning, a render of the open picker. Hover tooltips not hand-checked.

- [x] **Graph view/edit split** — embedded graphs are pictures (the wheel scrolls the page), editing is a full-window
  editor. `c156eb6`. Verified: wheel-scroll test with a control, Edit/Done tests, preview renders of both modes.
- [x] **Damage steps editable from the pipeline lane view** — add/edit/reorder/remove per source. `a8738f4`. Verified: pure
  catalog edit tests, UI add/remove tests.
- [x] **Pipeline lane view** (docs/18 made visible; lanes pinned to the engine's steps by test). `b56c086`.
- [x] **Effect trees as an editable graph** — Form/Graph switch on actions, status hooks, hazard hooks, triggers; layout
  saved; undo/redo; validation shown, never written when invalid. `d47f1e7`..`37c3e2b`. Verified: 60+ tests incl. clicking UI tests.
- [x] **Kompound theme and components** (ink look, `KTabRow`, `KSplitPane` list+detail, chips/checkbox/switch). `08c9f9b`,
  `ecc6e68`. Verified: live renders of the designer.
