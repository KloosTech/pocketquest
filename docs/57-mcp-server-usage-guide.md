# 57 — Using the Designer MCP server (guide for an agent)

You're reading this because you're about to author content (maps, encounters,
archetypes, actions...) through the MCP server docs/56 specs and phase 1 of it
implements. This doc is the practical "how do I actually use it" companion —
docs/56 is the design rationale, this is the field manual. Read this before
calling any tool; it'll save you several rounds of guessing JSON shapes.

## Before you do anything: is the server actually reachable?

The server lives INSIDE the Designer app process — it is not started on its
own. If your tool calls fail outright (not a tool-level error, a connection
failure), the Designer isn't running. Start it:

```
cd <repo root> && ./gradlew :designer:run
```

Give it ~20-30s (first-run Gradle/compile overhead); it prints
`PocketQuest Designer MCP server listening on http://127.0.0.1:7887/mcp` once
ready. If you (the agent) don't see your `mcp__pocketquest-designer__*` tools
in your own tool list even though the server is confirmed running, the MCP
connection was registered or reconnected *after* your session started —
`/mcp reconnect` only fixes transport-level connection status, it does NOT
load newly-available tools into an already-running session. The fix is a full
session restart, not a reconnect. If that's you right now, stop and tell the
user rather than trying workarounds.

## The golden workflow

1. **`list_entity_types`** once, to get the exact type-name vocabulary (you
   don't need to re-derive it — it's right here too, see below).
2. **`list_entities`** on whatever type you're about to touch, to see what
   already exists (ids + display names, not full JSON — cheap).
3. **`get_entity`** on something similar that already exists, to see a REAL
   worked example of that type's exact JSON shape, before you try to write
   one from scratch. This catalog already has good examples of everything —
   use them. (This doc also embeds several below so you often won't need to.)
4. **`upsert_entity`** to create/replace. It validates before committing — if
   you get a rejection listing referential problems, fix the JSON and retry;
   nothing bad happened to the catalog, the bad version was never written in.
5. **`get_validation_problems`** any time you want a general health check
   without touching anything.
6. **`save_catalog`** only when you actually want to persist to
   `content/catalog.json`. Nothing you do in steps 1-5 touches disk — you can
   experiment freely. Don't call this reflexively after every edit; call it
   when the human asks you to save, or when you're confident a batch of
   changes is done and worth keeping.

## Tool reference

| Tool | Args | Notes |
|---|---|---|
| `list_entity_types` | — | Returns keyed types + pool types. |
| `list_entities` | `type` | `{id, summary}` pairs. |
| `get_entity` | `type`, `id` | Full JSON. |
| `upsert_entity` | `type`, `id`, `json` | `json`'s own `id` field MUST equal the `id` parameter — a mismatch is rejected outright, before validation even runs. Validated via the real `CatalogValidator`; a bad reference (e.g. an encounter naming a `mapId` that doesn't exist) is rejected with the exact problem list, not silently accepted. |
| `delete_entity` | `type`, `id` | No reference check first — you can leave a dangling reference; `get_validation_problems` will catch it. |
| `get_pools` / `set_pools` | `type` (`encounterPools`\|`eventPools`\|`shopPools`) | These 3 are plain `act -> [ids]` lists, not id-keyed — `set_pools` replaces the WHOLE list. |
| `get_validation_problems` | — | Same problem list the editor's own header shows. |
| `save_catalog` | — | Writes to `content/catalog.json` — the real file, same as clicking Save in the UI. |

**Keyed types** (use with `list_entities`/`get_entity`/`upsert_entity`/`delete_entity`):
`archetypes`, `statuses`, `items`, `actions`, `features`, `aiProfiles`,
`encounters`, `loot`, `props`, `events`, `shops`, `maps`, `campaigns`.

## Important gotchas

- **Default-valued fields are omitted from JSON, and that's fine going in
  too.** This catalog's `Json` config has `encodeDefaults = false` — a field
  left at its declared default never appears in `get_entity`'s output, and
  you can likewise OMIT any field you want left at its default in an
  `upsert_entity` call. You don't need to fill in every field you see in a
  schema dump — only what actually differs from default, plus whatever has
  no default (like `id`, `name`, `width`/`height`).
- **There is no map-authoring tool yet** (`place_decoration`/`place_prop`/
  `set_terrain_tiles`/`get_map_image` are docs/56 phases 2-3, not built).
  Building or editing a map means calling `upsert_entity` with `type: "maps"`
  and the FULL `BattleMapDef` JSON — terrain, props, decorations, spawns, all
  of it in one call. This is the fiddliest part of using this server today;
  the worked example below shows the whole shape.
- **Terrain is run-length encoded, not per-tile.** A `BattleMapDef.terrain`
  entry is `{start: {col,row}, length, horizontal, tile}` — ONE run of
  `length` identical tiles in a straight line, not a single cell. To make a
  10-wide wall along the top edge you write ONE run of length 10, not ten
  entries.
- **`tile` is a value object, not a named enum** — `TileType(walkable,
  moveCost, blocksLoS, hazard)`, all defaulted (so `{}` means plain walkable
  floor). The presets you'll actually reuse:
  - Floor: `{}`
  - Wall: `{"walkable": false, "blocksLoS": true}`
  - Difficult terrain: `{"moveCost": 2}`
  - Hazard: `{"hazard": true}`
  - Chasm (unwalkable, doesn't block sight): `{"walkable": false, "hazard": true}`
  - Invisible collision helper: `{"walkable": false}`
- **`PropPlacement` (grid-snapped) vs. `DecorationPlacement` (free-floating)
  are different things, both referencing the same `props` catalog by id.**
  `PropPlacement` sits at an integer `{col,row}` + `layer` (`Floor`/`Object`/
  `Overhead`) and can obstruct movement/LoS if that `PropDef` says so.
  `DecorationPlacement` is purely visual — continuous `x`/`y` in tile units
  (anchored at its own CENTER, not top-left), a free `rotationDegrees`, a
  `scale`, and needs its own unique `id` string (any unique string works —
  the real catalog uses random UUIDs, but a readable string like
  `"my-map-barrel-1"` works identically, nothing parses it).
- **`SpawnZone`s say WHERE something CAN spawn, by role** — an
  `EncounterSpec` names archetypes/loot and a role
  (`Party`/`Enemy`/`Elite`/`Boss`/`Objective`/`LootCommon`/`LootRare`/
  `LootEpic`/`LootLegendary`); the MAP separately lists which tiles each role
  is allowed to land on (`BattleMapDef.spawns: [{role, tiles: [...]}]`). A
  map with no `Enemy`-role spawn zone means an encounter referencing that map
  literally has nowhere to place its enemies — `get_validation_problems`
  should catch this, but it's worth checking for by eye too.
- **`wallStyle`** is one of `Flat`/`Hatch`/`Osr`/`Background` — `Hatch` is
  the safe default (no extra baking step). `Osr` needs baked hatch geometry,
  which `save_catalog` generates automatically for any `Osr` map that has
  none yet, so it's fine to author but you won't see the actual hatch lines
  until after a save.
- **Check what assets actually exist before referencing them.** `props`,
  `archetypes`, `actions`, `loot` are all finite catalogs — call
  `list_entities` on the relevant type first rather than guessing an id;
  referencing one that doesn't exist is a validation rejection, not a
  helpful auto-create.

## Real worked examples (pulled live from this catalog — shapes you can copy)

**Archetype** (`get_entity archetypes archetype1`):
```json
{
    "id": "archetype1",
    "name": "Warrior",
    "abilities": { "str": 12, "dex": 10, "con": 12, "int": 10, "wis": 10, "cha": 10 },
    "baseMaxHp": 28,
    "baseAc": 10,
    "speedTiles": 6,
    "baseMaxAp": 2,
    "baseMaxMana": 10,
    "actions": ["move", "action5", "action7", "action8"],
    "aiProfile": "profile1",
    "spriteId": "knight",
    "isPlayerCharacter": true
}
```

**Action** (`get_entity actions action5` — a melee attack with a follow-up save):
```json
{
    "id": "action5",
    "name": "Slice",
    "cost": { "action": { "type": "main" }, "apCost": 1 },
    "targeting": {
        "mode": "SingleEntity",
        "range": { "type": "melee" },
        "shape": { "type": "single" },
        "filter": { "excludeSelf": true }
    },
    "effects": [
        {
            "type": "rollAttack",
            "attacker": { "type": "caster" },
            "target": { "type": "eachTarget" },
            "attackBonus": 0,
            "damage": { "count": 1, "sides": 8 },
            "damageType": "Slashing"
        },
        {
            "type": "rollSave",
            "target": { "type": "eachTarget" },
            "ability": "Con",
            "dc": 12,
            "onFail": [
                { "type": "applyStatus", "target": { "type": "eachTarget" }, "status": "status1", "stacks": 2, "expiry": { "type": "turns", "n": 1 } }
            ]
        }
    ],
    "projectileSprite": "slice_256"
}
```

**Encounter** (`get_entity encounters encounter1`):
```json
{
    "id": "encounter1",
    "name": "The Wakeup",
    "mapId": "map1",
    "enemies": [ { "archetype": "archetype2", "count": 2 } ],
    "scaling": { "extraEnemiesPerPartySize": 2 },
    "goldMin": 12,
    "goldMax": 24,
    "lootSpawns": [ { "loot": "loot1", "role": "LootCommon", "count": 3 } ]
}
```

**Loot container** (`get_entity loot loot1`):
```json
{
    "id": "loot1",
    "name": "Common Chest",
    "closedSprite": "chest_close_256",
    "openSprite": "chest_open_256",
    "table": [ { "item": "item1" }, { "item": "item2" }, { "item": "item3" } ]
}
```

**Prop** (`get_entity props barrel1x1` — most props are this minimal; the
manifest sprite/footprint sizing lives outside the catalog):
```json
{ "id": "barrel1x1", "name": "barrel1x1" }
```

**Map** — real fragments from `map1` ("Bed Room", 10x10), showing each list's
actual shape (the full file is ~700 lines with 25 terrain runs; this is the
pattern, not the whole thing):
```json
{
    "id": "map1",
    "name": "Bed Room",
    "width": 10,
    "height": 10,
    "terrain": [
        { "start": { "col": 0, "row": 0 }, "length": 10, "horizontal": true, "tile": { "walkable": false, "blocksLoS": true } },
        { "start": { "col": 0, "row": 1 }, "length": 1, "horizontal": true, "tile": { "walkable": false, "blocksLoS": true } }
    ],
    "wallEdges": [ { "pos": { "col": 1, "row": 1 }, "side": "North" } ],
    "props": [ { "prop": "rug4-2x2", "at": { "col": 6, "row": 2 }, "layer": "Object" } ],
    "decorations": [
        { "id": "my-map-bed-1", "prop": "beddouble2x2", "x": 1.9375, "y": 2.15, "rotationDegrees": -11.4 },
        { "id": "my-map-barrel-1", "prop": "barrel1x1", "x": 1.6, "y": 8.4 }
    ],
    "spawns": [
        { "role": "Party", "tiles": [ { "col": 3, "row": 2 } ] },
        { "role": "Enemy", "tiles": [ { "col": 7, "row": 2 }, { "col": 7, "row": 3 } ] },
        { "role": "LootCommon", "tiles": [ { "col": 7, "row": 1 }, { "col": 8, "row": 1 }, { "col": 6, "row": 1 } ] }
    ],
    "wallStyle": "Background",
    "triggers": [
        { "id": "my-trigger-1", "at": { "col": 6, "row": 2 }, "effects": [ { "type": "showMessage", "text": "Such a nice Rug" } ] }
    ]
}
```

## Recipe: design a new map + encounter from scratch

1. `list_entities` on `props` and `archetypes` to see what's available to
   build with — don't invent ids.
2. Pick dimensions, sketch the room mentally (or on paper) as a grid of
   floor/wall, decide where the party spawns and where enemies should be
   able to land.
3. `upsert_entity` on `maps` with a fresh id: outer walls as a handful of
   long `terrain` runs (one run per straight wall segment — a rectangular
   room's four walls are 4 runs, not one run per tile), a `Party` spawn zone
   near an entrance, at least one `Enemy` spawn zone with room to actually
   fight, and a few `props`/`decorations` picked from step 1 for texture.
4. `get_validation_problems` — should be empty (a map with no encounter
   referencing it yet has nothing to validate against).
5. `upsert_entity` on `encounters` with a fresh id, `mapId` pointing at the
   map from step 3, an `enemies` list of `{archetype, count}` picked from
   step 1's archetype list, and reasonable `goldMin`/`goldMax`.
6. `get_validation_problems` again — this is where a typo'd `mapId` or
   archetype id gets caught.
7. Tell the human it's ready. They can open the Playtest tab themselves and
   pick your new encounter (no MCP tool does this yet — docs/56 phase 4).
8. `save_catalog` once they're happy with it — nothing is on disk until then.
