# PocketQuest — Core Architecture v2

This directory is the design reference for the rewrite of the combat core.
It is written **before** the implementation on purpose: the v1 proof of concept
(`ecs/`, `game/systems/`, `game/loop/`) works, but it hit a set of structural
walls that cannot be fixed incrementally. See
[08-migration-from-poc.md](08-migration-from-poc.md) for the concrete list.

Read in order:

| Doc | Topic |
| --- | --- |
| [01-modules.md](01-modules.md) | Gradle modules, dependency rules, what may import what |
| [02-state-model.md](02-state-model.md) | `GameState`, `Entity`, derived stats |
| [03-modifiers-and-status.md](03-modifiers-and-status.md) | Equipment and status effects as one mechanism |
| [04-resolver.md](04-resolver.md) | The effect stack, reactions, decision handling |
| [05-actions-and-effects.md](05-actions-and-effects.md) | Actions as data, targeting, preview |
| [06-persistence.md](06-persistence.md) | Snapshots, Room's actual role, versioning |
| [07-animation.md](07-animation.md) | Director, beats, reconciliation |
| [08-migration-from-poc.md](08-migration-from-poc.md) | v1 problems → v2 answers, migration order |
| [09-test-plan.md](09-test-plan.md) | What we test and how, before writing engine code |

Game design and product layer:

| Doc | Topic |
| --- | --- |
| [10-game-loop.md](10-game-loop.md) | Run structure, the three layers, resource economy, party rules |
| [11-run-state.md](11-run-state.md) | `RunState` above `GameState`, encounter handoff, resume |
| [12-progression.md](12-progression.md) | The Meta layer: roster, permadeath, currency, unlocks |
| [13-encounters-and-events.md](13-encounters-and-events.md) | Node graph content: encounter pools, events, shops |
| [15-battle-ui.md](15-battle-ui.md) | Screen anatomy, targeting state machine, prompts, camera |
| [16-art-direction.md](16-art-direction.md) | Visual language, scaling rules, map resources, the designer |
| [17-engine-gaps.md](17-engine-gaps.md) | Everything the loop needs that the engine lacks, by dependency |
| [18-damage-pipeline.md](18-damage-pipeline.md) | Interception chain: redirect, absorb, reflect, resistance |

| [19-placeholders.md](19-placeholders.md) | Generated placeholder art and the missing-asset registry |
| [20-desktop-designer-spec.md](20-desktop-designer-spec.md) | Desktop designer: per-editor status and sequencing |
| [21-ai-behavior-spec.md](21-ai-behavior-spec.md) | AI behavior: tiered profiles |
| [22-dice-roll-ui-and-ability-checks.md](22-dice-roll-ui-and-ability-checks.md) | Dice roll UI (DC + modifier breakdown) and out-of-combat ability checks |
| [23-sprite-rendering.md](23-sprite-rendering.md) | Real sprite art for archetypes/projectiles/chests, replacing colored circles |
| [24-projectile-travel-animation.md](24-projectile-travel-animation.md) | Attacks send a sprite flying from caster to target, rotated to face travel direction |
| [25-action-selection-ui.md](25-action-selection-ui.md) | Icon+name action cards, authored description, swipe-to-Details view with auto-generated effect text |
| [26-character-detail-card.md](26-character-detail-card.md) | Full Inspect stat card: sprite, AC badge, HP/MP bars, ability scores |
| [27-targeting-aoe-highlight-and-details-sheet.md](27-targeting-aoe-highlight-and-details-sheet.md) | Red AoE tile highlight on the board, Details sheet replaces "expects N events" |
| [28-sprite-import.md](28-sprite-import.md) | "Import…" button on the Archetype/Action sprite pickers — copies the file, updates assets.json, no restart needed |
| [29-push-on-wall-hit.md](29-push-on-wall-hit.md) | Push effects can trigger an on-wall-hit sub-effect instead of just fizzling |
| [30-hit-telegraph-text.md](30-hit-telegraph-text.md) | Animated HIT/MISS/SAVED/FAILED text over a character on attack/save resolution |
| [31-wall-shadow-casting.md](31-wall-shadow-casting.md) | Directional (top-left) gradient shadows on floor cells bordering a wall |
| [32-wall-hatch-osr-style.md](32-wall-hatch-osr-style.md) | A second, denser clustered/angled wall-hatch style, selectable per map alongside the original |
| [33-wall-hatch-osr-packing.md](33-wall-hatch-osr-packing.md) | Replaces the OSR hatch's scatter algorithm with a packed line-growth generator, baked into the map |
| [34-wall-hatch-osr-configurable-params.md](34-wall-hatch-osr-configurable-params.md) | Every OSR hatch generator knob (group size, density, angle, etc.) exposed as an editable per-map parameter |
| [35-wall-background-punch-through.md](35-wall-background-punch-through.md) | A fourth wall style: a shared tiled background image, with Wall cells left unpainted to reveal it |
| [36-map-triggers.md](36-map-triggers.md) | Author-placed, one-shot per-cell triggers: generic effect list (message, damage, heal, spawn), fires for player-controlled movement in both exploration and combat |
| [37-lootable-containers.md](37-lootable-containers.md) | Reusable LootDef containers placed at rarity-tier spawn tiles, opened by walking onto them, replacing the old auto-granted per-encounter loot list |
| [38-loot-reveal-screen.md](38-loot-reveal-screen.md) | Post-battle screen: stacked opened chests, tap to spin a slot-machine reel down to the item rolled; single-weighted-pick loot tables, capacity checked per-reveal |
| [39-corpse-movement.md](39-corpse-movement.md) | Fixes a dead entity permanently blocking its own tile — new `GameState.blockingOccupancy` respects `Entity.blocksMovement`, flipped off/on by `dealDamage`/`heal` |
| [40-status-icons.md](40-status-icons.md) | `StatusDef.icon`, authored in the Status tab, drawn as a deduplicated row above any entity carrying that status |
| [41-status-duration-and-ability-mods.md](41-status-duration-and-ability-mods.md) | `Expiry.Turns(n)` authoring shape, a new `RemoveStatus` effect template, and confirmation that attack/save ability modifiers already derive from the caster |
| [42-status-stack-scaling.md](42-status-stack-scaling.md) | `DealDamage.perStack` (scales off the ticking status's own stack count via a new `STATUS_STACKS_SLOT`) and `StatusDef.decayStacksPerTurn` (loses stacks at end of turn, independent of StackPolicy) — Bleed |
| [43-status-inspect-and-corner-badge.md](43-status-inspect-and-corner-badge.md) | Inspect panel shows the status icon, stack count, and auto-generated mechanical text (`describeStatus`); Board's status badge moves from centered-above to the token's top-right corner |
| [44-end-turn-guard.md](44-end-turn-guard.md) | Fixes a stale/spammed "End Turn" click skipping an enemy's entire turn — `Effect.EndTurn`'s handler now no-ops if the ending entity isn't actually the active one |
| [45-ai-move-budget-range-cap.md](45-ai-move-budget-range-cap.md) | Fixes the AI's `Approach`/`Retreat` move budget to respect the move action's own authored range (matching `legalTargets`), not just `speedTiles`/AP — root cause of enemies never acting |
| [46-android-app-shell.md](46-android-app-shell.md) | First installable Android build: new `:androidApp` module, a minimal top-level nav stack (`Screen`/`NavController`/`PlatformBackHandler`), Splash + Settings screens, bundled-catalog loading for Android |
| [58-guide-system.md](58-guide-system.md) | In-game Guide: auto-generated action/status/bestiary/item entries plus a new hand-authored `GuidePageDef` for non-entity rules pages (LoS, AP vs. movement, damage types) — always fully available, no unlock gating, no new persisted state |
| [59-action-upgrades.md](59-action-upgrades.md) | Between-run event upgrades one of the player's own actions: `ActionPatch` storage + a generic/authored hybrid pool for "3 random relevant upgrades," resolved by materializing a synthetic `ActionDef` into an augmented per-run `Catalog` rather than touching every action-lookup call site |
| [60-overworld-exploration.md](60-overworld-exploration.md) | Replaces the Slay-the-Spire-style `NodeGraph` run structure with a walkable, tile-based overworld per act — `OverworldMapDef` (author-painted terrain + `NodeType`-tagged marker zones), content procedurally placed onto it at run-generation time, same trigger-on-entry shape doc36's map triggers pioneered one layer down |
| [61-flexible-encounters-and-trigger-zones.md](61-flexible-encounters-and-trigger-zones.md) | Text-label markers, a Designer "Tryout" button for the overworld editor, `TriggerZoneDef` as a reusable `Catalog` entity (pinned content, an optional `EventCheck`-based skip check, a per-run win-texture tile mutation), and `NodeType.Combat`/`Elite`/`Boss` collapsing into `Encounter` + a separate `EncounterTier` |
| [62-effect-cause-trace.md](62-effect-cause-trace.md) | `EffectCause` (FromAction/FromStatus/FromMapTrigger/Unknown) threaded through `EffectTemplate.instantiate()` and onto DealDamage/Heal/ApplyStatus, so the battle log can say *why* something happened, not just what |
| [63-hazard-tiles.md](63-hazard-tiles.md) | `HazardDef` (onEnter/onLeave/onTurnStart/onTurnEnd), placed statically (`BattleMapDef.hazardZones`) or dynamically (`Effect.SetHazard` → `GameState.tileHazards`, with expiry) — tile-triggered effects for whoever's standing on them, player and enemy alike |
| [64-kompound-adoption-and-graph-authoring.md](64-kompound-adoption-and-graph-authoring.md) | Plan: Kompound as the UI library (editor + game, ink-themed, `Ink*` facades), plus node-graph effect authoring that compiles to `EffectTemplate`/`DamageStep` (never the runtime); phases, toolchain bump |
| [65-item-and-action-upgrades.md](65-item-and-action-upgrades.md) | **Spec (not implemented):** Forge (item enchant/affixes) and Teacher (action enhance/replace) tiles; upgrade state lives on the `ItemInstance`; equipped-items-only selection on the Equipment panel; editor-configurable costs and pools. Supersedes the storage/scope parts of 59 |

Not yet written: 14 (UI shell). Docs 47-57 exist but aren't indexed here yet.

---

## The five principles

Everything in these documents follows from these. When a design question comes
up that is not covered here, resolve it by asking which principle applies.

### 1. The rules engine knows nothing about time, Compose, or IO

`:core:rules` is a pure function library. No coroutines, no `Flow`, no
`androidx.*`, no clock, no file access. It takes a state and a command and
returns a new state plus a list of events. This is enforced by the module
graph, not by discipline — see [01-modules.md](01-modules.md).

### 2. State is immutable; the engine is a reducer

`GameState` is an immutable `data class`. Every transition produces a new
instance. This buys undo, replay, save/load, AI lookahead and trivial tests in
one move. A mutable `World` cannot do any of these, which is the single
biggest limitation of v1.

### 3. Animation is driven by events, not by diffing states

The engine emits an ordered list of `GameEvent`s describing *what happened, in
what order*. Diffing "before" and "after" loses causality: you can see that HP
dropped, but not why, by whom, or in which order relative to a move. The event
list is the animation script.

### 4. Nothing derivable is stored

`maxHp`, `armorClass`, `speed`, and the grid occupancy map are all functions of
other state. Storing them creates a second source of truth that will drift.
Position lives on the entity; the grid is an index built on read.

### 5. One code path per question

The UI asks "which tiles can I target?", the AI asks "what would this action
do?", and the engine asks "is this legal?". All three go through the *same*
functions (`legalTargets`, `canPerform`, the resolver in preview mode). Two
implementations of the same rule will diverge — v1 already has this bug, where
`snapshotBattle` reimplements targeting separately from `SkillResolverSystem`.

---

## The pipeline, end to end

```
  User taps a tile
        │
        ▼
  Command (data)                       :ui
        │
        ▼
  canPerform() ──► List<Rejection>     :core:rules   (no state change)
        │ ok
        ▼
  Resolver loop over an effect stack   :core:rules   (pure, deterministic)
        │
        ├──► StepResult.AwaitingInput ──► decision dialog ──► resume()
        │
        ▼
  StepResult.Completed(state, events)
        │
        ├──► GameState  ──► SaveRepository ──► Room     :data
        │
        └──► List<GameEvent>
                  │
                  ▼
             choreograph()  ──► List<Beat>              :ui  (Director)
                  │
                  ▼
             AnimationPlayer ──► VisualWorld ──► Compose :ui
                  │
                  ▼
             settle(logicalState)     ← self-healing reconciliation
```

Note what is *not* in this diagram: the database is a sink, never a source
during play. Compose never reads `GameState` directly for entity positions —
it reads `VisualWorld`, which lags behind on purpose.

---

## Vocabulary

These words have exactly one meaning in this codebase. Using them loosely is
how the v1 `AnimationEvent` / `GameEvent` confusion happened.

| Term | Meaning |
| --- | --- |
| **Command** | A player or AI *intent*. May be rejected. `MoveTo`, `UseAction`. |
| **Effect** | One atomic rules operation on the stack. `DealDamage`, `MoveAlong`. |
| **GameEvent** | A record that something *did* happen. Past tense. Never rejected. |
| **Beat** | A unit of animation with a timing mode. Produced from a `GameEvent`. |
| **Decision** | An answer to a `DecisionRequest` the engine paused for. |
| **Archetype** | Static per-kind data (a goblin's base stats). Never mutated. |
| **Entity** | A runtime instance with position, current HP, statuses. |
| **Stats** | A derived, flattened snapshot of an entity's effective numbers. |

Tense is the quick test: commands and effects are imperative
(`DealDamage`), events are past tense (`DamageTaken`).
