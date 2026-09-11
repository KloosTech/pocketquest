# 58 — In-game Guide system

"As we're going to have a lot of actions, conditions, and enemies" (user's own framing) — a player
can already open an action's Details view mid-combat (`App.kt`'s `ActionDetailsPanel`, doc25) and see
a status's mechanical effect on its Inspect card (`describeStatus`, doc43), but there is no single
place to browse everything, no way to read about a status/enemy/item without first encountering it in
play, and no way to explain a cross-cutting rule ("how does Line of Sight work," "AP vs. movement")
that isn't tied to one catalog entity at all. This adds that place: a `Screen.Guide`, reachable the
same way Settings/Inventory already are, built almost entirely on infrastructure that already exists.

Three things already do most of the work this system needs:

- `describeEffects`/`describeStatus` (`ui/ActionDescription.kt`, doc25/doc43) — auto-generated,
  always-accurate mechanical text, walking an action's or status's own `EffectTemplate` list. Already
  shared with `:designer`'s own preview panels.
- `ActionDetailsPanel` (`App.kt`) — already fully self-contained (`actionId`, `icon`, `catalog`,
  `onBack` — no live `GameState`/caster needed), so it's already reusable outside combat as-is.
- `Archetype.description` — hand-authored flavor text already exists and is already shown on the
  in-combat Inspect card (doc26). `ItemDef`/`StatusDef` don't have the equivalent field yet.

## Decided with the user before implementation

- **Always fully available, no unlock/discovery gating.** The whole catalog (every action, status,
  archetype, item) is browsable from the very first time the Guide is opened — a reference manual,
  not a spoiler-gated bestiary. This is a deliberate simplification with a real consequence: it means
  this system needs **zero new persisted state** anywhere (`RunState`, `MetaState`, `Entity`) — it's
  a pure, stateless function from the current `Catalog` to a browsable UI, recomputed fresh every time
  the screen opens. No "first seen" write path to wire into `dealDamage`/`ApplyStatus`/encounter-start,
  no migration, no save-schema bump. If a future pass wants a bestiary-style "??? until fought" reveal,
  that's a separate, additive feature layered on top of this one (a per-archetype/status "seen" set
  gating what the list *shows*, not touching how an entry, once visible, is rendered) — not something
  this pass needs to design around.
- **Full scope**: actions, statuses, the full bestiary (every `Archetype`, both monsters and player
  classes), and items all get entries, plus a small set of hand-authored "how the game works" pages
  for concepts that don't belong to one entity (damage types & resistance, AP vs. movement, reactions,
  line of sight, saves, stacks/expiry). Damage types specifically get ONE authored page rather than
  one entry per `DamageType` — enum values are a closed, rarely-growing set, unlike actions/statuses/
  enemies which is exactly the "going to have a lot of" content this system is for.
- **New `GuidePageDef` catalog type** for that hand-authored, not-tied-to-one-entity prose — authored
  in the Designer like every other content type (own tab, own MCP entity-type entry), rather than
  hardcoded Kotlin string constants in `:ui`. Keeps "explain the rules" editable without a rebuild,
  consistent with everything else in this catalog-driven codebase.

## New model: `GuidePageDef`, and two new `description` fields

`core/model/src/commonMain/kotlin/de/jackbeback/pocketquest/core/model/Ids.kt` — one new id, same
`@JvmInline value class` shape as every other one in the file:

```kotlin
@JvmInline @Serializable value class GuidePageId(val raw: String)
```

New file `core/model/src/commonMain/kotlin/de/jackbeback/pocketquest/core/model/GuidePageDef.kt`:

```kotlin
package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

/**
 * A hand-authored "how the game works" page — the Guide's non-entity-bound content (Line of Sight,
 * AP vs. movement, damage types & resistance, reactions, save DCs, stacks/expiry). Everything else
 * in the Guide (actions, statuses, archetypes, items) is auto-generated straight from its own entity;
 * this is the one place for prose that isn't about any single entity. See docs/58-guide-system.md.
 */
@Serializable
data class GuidePageDef(
    val id: GuidePageId,
    val title: String,
    /** Groups pages in the Guide's "Rules" tab — free text, not an enum, so a new topic never needs an engine change. Empty sorts first. */
    val category: String = "",
    /** Plain text, paragraphs separated by blank lines — same "no markup, no rich text" convention every other authored text field in this catalog already follows (`ActionDef.description`, `Archetype.description`). */
    val body: String = "",
    /** Manual sort order within [category] — ties broken by [title]. */
    val order: Int = 0,
)
```

`Catalog.kt` — one new map field, alongside `props`/`campaigns`:

```kotlin
/** docs/58-guide-system.md's Guide screen — hand-authored, non-entity-bound rules pages. */
val guidePages: Map<GuidePageId, GuidePageDef> = emptyMap(),
```

Plus `fun guidePageDef(id: GuidePageId): GuidePageDef = guidePages[id] ?: error(...)` alongside the
other `Catalog` lookup functions — unused by the Guide screen itself (which iterates the whole map),
but kept for the same reason every other type has one: a future cross-reference (e.g. an action
someday pointing at "see: Reactions") needs a validated single lookup, not another `[id] ?: error`
copy-pasted at the call site.

Two new fields, both `= ""`, both matching `Archetype.description`'s exact doc-comment shape:

```kotlin
// StatusDef, next to `icon`:
/** docs/58-guide-system.md: hand-authored flavor/lore text, shown on the Guide's status entry — the status equivalent of Archetype.description. Purely flavor; describeStatus() already covers what it mechanically does. */
val description: String = "",

// ItemDef, next to `icon`:
/** docs/58-guide-system.md: hand-authored flavor/lore text, shown on the Guide's item entry — the item equivalent of Archetype.description. */
val description: String = "",
```

`CatalogValidator`: no new checks. `GuidePageDef` has no cross-references to validate, and the two new
`description` fields are plain strings — same "nothing to check" bucket `ActionDef.description`/
`Archetype.description` are already in.

## Text generation: extending `ui/ActionDescription.kt`

This file is already the shared "turn catalog data into mechanical English" module (`:designer`
reuses it too) — it grows, nothing moves. Two real gaps found while scoping this that need fixing
regardless of the Guide (the existing Details/Inspect views are currently silently wrong about them):

- `describeStatus` only covers `onTurnStart` + `decayStacksPerTurn` — this session added
  `StatusDef.onMoved`/`onDeath` (docs/Knight-rework) and it was never wired in. Fix:

  ```kotlin
  fun describeStatus(def: StatusDef, catalog: Catalog): String = buildString {
      if (def.description.isNotBlank()) append(def.description).append(" ")
      if (def.onTurnStart.isNotEmpty()) append(describeEffects(def.onTurnStart, catalog)).append(" ")
      if (def.onMoved.isNotEmpty()) append("Each tile moved: ${describeEffects(def.onMoved, catalog)} ")
      if (def.onDeath.isNotEmpty()) append("On death: ${describeEffects(def.onDeath, catalog)} ")
      if (def.decayStacksPerTurn > 0) { /* unchanged */ }
  }.trim()
  ```
- `describeEffect`'s `DealDamage` branch doesn't mention `stacksOf` at all — a `StackRef.StatusOn`
  (e.g. Shield Bash's Guard-charge bonus) currently describes as flat "Deals 0 ... damage" with the
  `perStack` scaling silently unexplained. Fix:

  ```kotlin
  is EffectTemplate.DealDamage -> when {
      effect.stacksOf is StackRef.StatusOn -> {
          val of = effect.stacksOf as StackRef.StatusOn
          "Deals ${effect.amount} ${effect.damageType.name} damage (+${effect.perStack} per stack of ${catalog.statusDef(of.status).name})."
      }
      effect.perStack != 0 && effect.amount == 0 -> "Deals ${effect.perStack} ${effect.damageType.name} damage per stack."
      effect.perStack != 0 -> "Deals ${effect.amount} ${effect.damageType.name} damage (+${effect.perStack} per stack)."
      else -> "Deals ${effect.amount} ${effect.damageType.name} damage."
  }
  ```
- `ApplyStatus`'s description always says "the target" regardless of `Ref` — fine for `EachTarget`/
  `Caster`/`Slot`, actively misleading for the new `Ref.AdjacentEnemies` (Bleed's on-death spread).
  Small fix, same function:

  ```kotlin
  is EffectTemplate.ApplyStatus -> {
      val who = if (effect.target == Ref.AdjacentEnemies) "nearby enemies" else "the target"
      "Applies ${catalog.statusDef(effect.status).name} (${effect.stacks}x) to $who."
  }
  ```

Four new generator functions, same file, same plain-`String`-no-Compose shape as `describeEffects`:

```kotlin
/** One sentence per Modifier — Archetype.innateModifiers, StatusDef.modifiers, ItemDef.modifiers. */
fun describeModifiers(modifiers: List<Modifier>, catalog: Catalog): String =
    modifiers.joinToString(" ") { m -> when (m) {
        is Modifier.Add -> "+${m.value} ${m.stat.name}."
        is Modifier.Mul -> "×${m.factor} ${m.stat.name}."
        is Modifier.Override -> "${m.stat.name} set to ${m.value}."
        is Modifier.Grant -> "Grants ${m.flag.name}."
        is Modifier.Resist -> "${m.level.name} to ${m.damageType.name} damage."
        is Modifier.Roll -> "${m.side.name} on ${m.ctx.name} rolls."
    } }

/** DamageStep/HealStep — Archetype.innateDamageSteps/innateHealSteps, StatusDef.damageSteps/healSteps, ItemDef.damageSteps/healSteps. Mirrors describeEffect's one-sentence-per-step shape. */
fun describeDamageSteps(steps: List<DamageStep>, catalog: Catalog): String = ...
fun describeHealSteps(steps: List<HealStep>, catalog: Catalog): String = ...

/** ItemDef.useEffects — the RunEffect list a consumable applies. */
fun describeRunEffects(effects: List<RunEffect>): String =
    effects.joinToString(" ") { e -> when (e) {
        is RunEffect.GrantCurrency -> "Grants ${e.amount} gold."
        is RunEffect.GrantItem -> "Grants an item."
        is RunEffect.LoseItem -> "Removes an item."
        is RunEffect.DamageParty -> "Deals ${e.amount} damage to ${e.target.name}."
        is RunEffect.HealParty -> "Heals ${e.amount} HP to ${e.target.name}."
        is RunEffect.ForceCombat -> "Starts a fight."
    } }
```

`describeDamageSteps`' `Retarget`/`Split`/`Prevent`/`Convert`/`Scale`/`Reduce`/`Absorb`/`Reflect`
branches read the same way `DamageSteps.kt`'s own resolver logic does — e.g. `Retarget` → "Redirects
damage to [whoever applied this]${condition.refWithinTiles?.let { " if they're within $it tile(s)" } ?: ""}."
— worth writing carefully since this is the first time these steps get put into words anywhere; the
Designer's own `DamageStepEditor` currently shows only structured fields, no prose preview.

## `:ui`: the Guide screen

`ui/src/commonMain/kotlin/de/jackbeback/pocketquest/ui/nav/Nav.kt` — one new `Screen` case, a data
class (not `data object`, unlike its siblings) so a tap on an existing status badge or action card can
deep-link straight to that entry instead of always landing on the top-level category list:

```kotlin
data class Guide(val category: GuideCategory? = null, val entryId: String? = null) : Screen
```

New file `ui/src/commonMain/kotlin/de/jackbeback/pocketquest/ui/run/GuideScreen.kt`:

```kotlin
enum class GuideCategory { Actions, Statuses, Bestiary, Items, Rules }
```

Layout, same "plain list, no fancy chrome" convention every other screen here follows:

1. **Category row** at the top — 5 `InkButton`s (one per `GuideCategory`), selected one emphasized,
   matching `SettingsToggleRow`'s emphasized-when-selected pattern.
2. **Search + tag-style filter** above the list — literally `MapEditorPanel.kt`'s `PropPicker`
   (search box + filter chips) reused as-is where it fits: a plain substring search box for every
   category, no chips for Actions/Statuses/Items (nothing to chip on), `Faction`-independent chips
   for Bestiary filtered by `isPlayerCharacter` (two chips: "Classes" / "Bestiary"), `category` chips
   for Rules (one chip per distinct `GuidePageDef.category` present).
3. **List** — one row per entry: icon (from `AssetManifest`/`GameAssetManifest`, same lookup every
   other icon row in this codebase already does — `StatusIconPicker`'s icon-or-blank fallback, never
   a crash on a missing sprite id) + name. Tapping pushes into the detail panel below via local
   `selectedEntryId` state, not a nav-stack push (same "swap the sheet content, keep one screen"
   shape `ActionDetailsPanel`/`InspectPanel` already use, not `NavController.push` — this stays
   *inside* the one `Screen.Guide`).
4. **Detail panel**, per category:
   - **Actions** → `ActionDetailsPanel`, promoted from `private` in `App.kt` to a public composable
     in `ActionDescription.kt` (its own file, alongside the generators it's built from) — reused
     verbatim by both the in-combat swipe-left Details view and this screen. Zero behavior change,
     pure visibility/location move.
   - **Statuses** → new `StatusDetailsPanel(statusId, icon, catalog, onBack)`: name, icon,
     `def.description` (flavor), `describeStatus(def, catalog)` (mechanics, now covering onMoved/
     onDeath per the fix above), `describeModifiers(def.modifiers, catalog)`,
     `describeDamageSteps(def.damageSteps, catalog)`/`describeHealSteps(def.healSteps, catalog)`,
     stack policy in plain words (`"Stacks add up." / "Reapplying refreshes duration." / ...`).
   - **Bestiary** → new `ArchetypeDetailsPanel(archetypeId, catalog)`: name, portrait (`spriteId`,
     same missing-asset-safe loader as `Board`'s own token rendering), `description` (flavor,
     already exists), stat block (HP/AC/Speed/AP/Mana, ability scores — same numbers `InspectPanel`
     already shows in combat), `describeModifiers`/`describeDamageSteps`/`describeHealSteps` for
     `innateModifiers`/`innateDamageSteps`/`innateHealSteps`, and a list of its `actions` — each row
     tappable, jumping to that action's own Guide entry (`selectedEntryId` + category switch to
     `Actions`) — the one place in this screen that cross-navigates between categories.
   - **Items** → new `ItemDetailsPanel(itemId, catalog)`: name, icon, `description` (flavor, new
     field), `describeModifiers`, `describeDamageSteps`/`describeHealSteps`, `validSlots` in plain
     words ("Equips to: Main Hand, Off Hand." or "Unrestricted." if empty), `describeRunEffects` under
     a "Use:" label if `useEffects` is non-empty, `basePrice` as "Sells for ~N gold."
   - **Rules** → new `GuidePageDetailsPanel(pageId, catalog)`: just `title` + `body`, plain
     `BasicText`, paragraphs from `body`'s blank-line splits each as their own `BasicText` (so long
     pages don't render as one unbroken wall via a naive single `\n`-preserving text style).

`App.kt` (in-combat) — the existing "?" (a status badge / doc43's Inspect panel) gains a small
"Full Entry ▸" button wired to `onOpenGuide(GuideCategory.Statuses, statusId.raw)`; the existing
swipe-left `ActionDetailsPanel` gains the same for its action. Both are optional polish, not required
for the Guide to work standalone — flagged here so a later pass doesn't have to re-derive where they'd
go.

## Wiring: same shape doc47's Inventory used

`App.kt`'s `App(...)` composable — one more callback parameter, `onOpenGuide: () -> Unit = {}`,
threaded into the existing ☰ `DropdownMenu` (line ~287-291) as a fourth `DropdownMenuItem` alongside
Battle Log/Inventory/Settings.

`RunApp.kt` — `Screen.Guide()` (no deep-link, opened from a menu) becomes reachable from both:
- The in-run ☰ menu (`onOpenGuide = { nav.push(Screen.Guide()) }`, passed through to `App(...)`).
- The Hub's own ☰ menu (same `DropdownMenuItem` pattern as its existing Inventory/Settings rows,
  line ~452-454) — `HubScreen(..., onOpenGuide = { nav.push(Screen.Guide()) })`.

Both push the identical `GuideScreen`; a `Screen.Guide(category, entryId)` pushed from one of the new
in-combat deep-link buttons above just starts pre-selected instead of on the category list.

## `:designer`: authoring `GuidePageDef`

New file `designer/src/main/kotlin/de/jackbeback/pocketquest/designer/GuidePanel.kt`, same list+editor
shape every other `XxxPanel.kt` uses (`StatusPanel.kt` is the closest match: name/title field, one
multiline `InkTextField(singleLine = false)` for `body`, an `InkTextField` for `category` — free text,
not a picker, so a brand-new category needs no engine change — and an `InkStepper` for `order`).

`designer/App.kt`: `DesignerTab` gains a `Guide` case (the tab row is `DesignerTab.entries.forEach`
already, so no separate registration) and one more `when` branch,
`DesignerTab.Guide -> GuidePanel(catalog, onCatalogChange = { DesignerState.catalog.value = it })`.

`StatusPanel.kt`'s `StatusEditor` and `ItemPanel.kt`'s `ItemEditor` each gain one `InkLabel`+
`InkTextField(singleLine = false)` pair for the new `description` field, copying `ArchetypePanel.kt`'s
existing `description` row (line ~136) verbatim.

`designer/mcp/EntityTypes.kt` — one more `ENTITY_TYPES` map entry, identical shape to every other one:

```kotlin
"guidePages" to EntityTypeHandler(
    GuidePageDef.serializer(), { it.id.raw }, { it.title },
    { cat -> cat.guidePages.mapKeys { (k, _) -> k.raw } },
    { cat, m -> cat.copy(guidePages = m.mapKeys { (k, _) -> GuidePageId(k) }) },
),
```

Gives MCP-driven authoring of Rules pages for free — no separate tool, just
`upsert_entity(type="guidePages", ...)`, same as every other content type.

## Non-goals (v1)

- **No unlock/discovery gating** — see the "Decided" section; the whole catalog is browsable from
  the start. A future bestiary-style reveal is additive, not designed around here.
- **No in-body rich text/markup/hyperlinks.** `GuidePageDef.body` is plain paragraphs, same
  convention as every other authored text field in this catalog. The one cross-navigation link this
  spec does add (Bestiary → an archetype's own actions) is a real UI button, not an in-text link —
  no markdown-link parser gets built.
- **No AI-internals exposure.** `AiProfileDef`/`AiCondition`/`AiGoal` are never rendered anywhere in
  the Guide — that's meta/authoring information about how an enemy decides, not what it does, and
  showing exact thresholds would be a real spoiler the player shouldn't get for free.
- **No full-text/fuzzy search** — the search box is a plain substring filter over each list's name
  field, same as `PropPicker`'s. Bodies of `GuidePageDef` pages aren't searched.
- **No bookmarks/notes/reading-progress tracking** — no new per-player state at all, consistent with
  the stateless-reference-manual decision.
- **No localization** — plain hardcoded English strings in the generator functions, matching every
  other user-facing string in this codebase today.
