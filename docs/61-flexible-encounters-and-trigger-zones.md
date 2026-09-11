# 61 — Flexible encounters, centralized trigger zones, and editor tryout

Four bundled changes to doc60's overworld layer, requested together because they touch the same
`OverworldMarkerZone`/`NodeType` surface:

1. Overworld zone markers render as short **text labels** instead of colored circles (readability).
2. The Designer's overworld map editor gets a **Tryout** button — play the map for real, including
   the party token and marker triggers, without leaving the editor.
3. **Trigger zones become a first-class, reusable `Catalog` entity** (`TriggerZoneDef`) instead of a
   bare `NodeType` tag inline on `OverworldMarkerZone` — a zone can now pin a specific encounter/
   event/shop instead of always rolling from the act's pool, and an `Encounter` zone can carry an
   optional **skip check** and an optional **win texture** (the tile's appearance changes on
   victory — a burned-down village, a cleared-out ruin).
4. `NodeType.Combat`/`Elite`/`Boss` collapse into one `NodeType.Encounter`, with difficulty now a
   separate `EncounterTier` field instead of three parallel enum cases.

## Decided with the user before implementation

- **`TriggerZoneDef` is a new `Catalog` entity** (`Catalog.triggerZones: Map<TriggerZoneId,
  TriggerZoneDef>`), not an inline field on `OverworldMarkerZone` — one definition (e.g. "Bandit
  Ambush, Elite tier, no skip check") is authored once and referenced by marker zones across many
  maps, same relationship `EncounterPool` already has to `EncounterSpec`.
- **The skip check reuses `EventCheck` verbatim** (`Ability` + `dc`, optional `Skill`) — same
  "player picks who rolls, sees each candidate's odds first" flow `EventChoice`'s check already
  has (`previewEventCheck`). Success skips the encounter outright: the tile goes inert, no combat
  starts, no gold/loot rolls (you avoided the fight, you didn't win it).
- **Win-texture mutation is per-run, not written back to the catalog.** `RunState` gets a new
  `tileTextureOverrides: Map<GridPos, String>` overlay, checked before `OverworldMapDef.tileTextures`
  when rendering a cell. The authored map is unchanged; the next run on the same map starts fresh.
- **`NodeType` shrinks to `{ Encounter, Event, Rest, Shop, Upgrade }`.** A new `EncounterTier`
  enum (`Normal`, `Elite`, `Boss`) replaces the old `Combat`/`Elite`/`Boss` split — it lives on
  `TriggerContent.Encounter` and on `EncounterPool`, not on `NodeType`. Exactly one `Boss`-tier
  marker per map is still enforced (same rule, moved).

## Model (`core/model`)

```kotlin
enum class NodeType { Encounter, Event, Rest, Shop, Upgrade }
enum class EncounterTier { Normal, Elite, Boss }

@Serializable
sealed interface TriggerContent {
    val nodeType: NodeType

    /** [pinned] null = roll from this act's [EncounterPool] at [tier]; non-null = always this encounter, no roll. */
    @Serializable
    data class Encounter(
        val tier: EncounterTier = EncounterTier.Normal,
        val pinned: EncounterId? = null,
        /** null = not skippable — same as today. */
        val skipCheck: EventCheck? = null,
        /** Asset id (assets.json `kind == "floor"`) this tile switches to in `RunState.tileTextureOverrides` on victory. null = no change. */
        val winTexture: String? = null,
    ) : TriggerContent { override val nodeType get() = NodeType.Encounter }

    @Serializable
    data class Event(val pinned: EventId? = null) : TriggerContent { override val nodeType get() = NodeType.Event }
    @Serializable
    data class Shop(val pinned: ShopId? = null) : TriggerContent { override val nodeType get() = NodeType.Shop }
    @Serializable
    object Rest : TriggerContent { override val nodeType get() = NodeType.Rest }
    @Serializable
    object Upgrade : TriggerContent { override val nodeType get() = NodeType.Upgrade }
}

@Serializable
data class TriggerZoneDef(val id: TriggerZoneId, val name: String = "", val content: TriggerContent)
```

- `EncounterPool(act: Int, tier: EncounterTier, entries: List<EncounterId>)` — replaces its own
  `kind: NodeType` field. `resolveEncounterNode` filters on `(act, tier)` instead of `(act, kind)`.
- `OverworldMarkerZone(tiles: List<GridPos>, triggerZone: TriggerZoneId)` — replaces `kind: NodeType`.
  The zone's `NodeType` (for marker-tool grouping, rendering, `bossUnlocked` etc.) is always derived
  via `catalog.triggerZoneDef(triggerZone).content.nodeType`, never stored redundantly.
- `RunState.markers: Map<GridPos, OverworldMarker>` — `OverworldMarker(triggerZone: TriggerZoneId)`
  replaces `OverworldMarker(kind: NodeType)`, same derivation rule.
- `RunState.tileTextureOverrides: Map<GridPos, String> = emptyMap()` — new field, per-run only.

## Resolution (`core/run`)

- `resolveEncounterNode`/`resolveEventNode`/`resolveShopNode` take the zone's `TriggerContent`
  (looked up from `catalog.triggerZones` via the marker's `triggerZone`) instead of a bare
  `NodeType`. `pinned != null` skips the pool roll entirely and consumes no `RngState` — the same
  "pinned content" behavior doc60 deferred, now expressed through `TriggerZoneDef` instead of a
  per-node field.
- New `resolveEncounterSkipCheck(run: RunState, check: EventCheck, roller: MemberId, cat: Catalog):
  Pair<Boolean, RngState>` — one roll, pass/fail, no `RunEffect`s applied (this isn't an
  `EventChoice`). `:ui`'s encounter-arrival flow shows a check-preview screen (reusing
  `previewEventCheck`) before combat starts whenever `skipCheck != null`; success calls
  `markCleared()` directly and `startEncounter` is never called; failure proceeds exactly like
  today.
- `finishEncounter` additionally looks up the resolved zone's `winTexture` and, if set, writes
  `run.tileTextureOverrides + (run.partyPos to winTexture)` into the returned `RunState`.
- `bossUnlocked()` checks `EncounterTier.Boss` (via each marker's derived `TriggerContent`) instead
  of `NodeType.Boss`; the "must clear every non-Boss Encounter marker first" rule is unchanged in
  spirit, just re-expressed.

## Validator (`core/content`)

- `TriggerZoneDef.content`'s `pinned` id (`EncounterId`/`EventId`/`ShopId`) must exist in the
  catalog, when set.
- `OverworldMarkerZone.triggerZone` must reference a real `TriggerZoneDef`.
- Exactly one `EncounterTier.Boss` marker tile per overworld map (same rule as today's "Boss zone
  ≤ 1 tile," now resolved through each zone's `TriggerZoneDef` instead of a bare `kind` field).

## Designer (`:designer`)

- **Marker rendering**: `OverworldMapPanel`'s canvas and `:ui`'s `OverworldScreen` both draw a
  short text label (derived from the resolved `NodeType`/tier, e.g. "ENC" / "ELITE" / "BOSS" /
  "EVT" / "REST" / "SHOP" / "UPG") centered on the tile instead of a colored circle. Color-coding
  stays (text tint = today's marker color), only the shape changes.
- **New "Trigger Zones" tab**: CRUD panel for `TriggerZoneDef` (mirrors `ActionUpgradePanel.kt`'s
  shape) — pick `NodeType` → the matching `TriggerContent` variant's fields (tier/pinned id/skip
  check/win texture for Encounter, pinned id for Event/Shop, nothing for Rest/Upgrade). Registered
  as a new MCP entity type, same pattern as `guidePages`/`actionUpgrades`/`overworldMaps`.
- **`OverworldMapPanel`'s MARKER ZONES row** changes from a `NodeType` button row to a
  `TriggerZoneDef` picker (search by name) plus a "+ New" quick-create shortcut that opens the
  Trigger Zones tab pre-filled.
- **Tryout button**: a new party-archetype picker (mirrors `PlaytestPanel`'s shape) spawns a
  throwaway `RunState` anchored on the map currently open in the editor (`overworldMap = this
  map's id`, `partyPos = map.partyStart`, markers freshly rolled via `placeMarkers`) and renders
  the real `OverworldScreen` plus the real encounter/event/shop/rest/upgrade screens in an overlay
  — full real gameplay, movement, and trigger resolution, purely ephemeral (no `MetaState`/
  `RunRepository` writes). A "Stop Tryout" button discards it and returns to editing.

## Non-goals

- A marker zone still references exactly **one** `TriggerZoneDef` — no "roll a random trigger zone
  from a list" layer. Variety comes from painting multiple zones with different definitions.
- Skip checks exist only for `Encounter` — Event/Shop/Rest/Upgrade are never skippable (Events
  already have their own in-content choice/check mechanic; skipping a Shop/Rest/Upgrade has no
  clear meaning).
- `winTexture` is a single fixed target, not a sequence, and only ever affects the one tile the
  resolved marker sits on — no area-of-effect terrain mutation.
- `CampaignPanel.kt`/`CampaignDef` (already non-functional dead code since doc60's
  `createCampaignRun` removal) gets only the minimum mechanical `NodeType` reference updates needed
  to keep compiling — no functional revival.

## Migration

The 3 already-authored overworld maps (Outskirts/Old Road/Deep Ruins) have `OverworldMarkerZone`s
keyed by the old bare `NodeType`. Once the model lands, one generic `TriggerZoneDef` per NodeType
gets authored (`Generic Combat` → tier `Normal`, `Generic Elite` → tier `Elite`, `The Boss` → tier
`Boss`, plus `Generic Event`/`Generic Rest`/`Generic Shop`/`Generic Upgrade`, all with `pinned =
null`), and every existing marker zone is repointed at the matching generic definition — a
one-time content edit via MCP, not a schema migration (the old maps' `terrain`/`decorations`/
`partyStart`/tile shape are untouched).
