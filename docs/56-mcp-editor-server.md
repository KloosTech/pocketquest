# 56 — An MCP server embedded in `:designer`

Today, authoring content means a human clicking through the Designer's 15
tabs by hand — placing decorations, writing encounters, tuning archetypes —
with no way for an AI assistant to participate directly. This doc covers
embedding a Model Context Protocol server *inside* the `:designer` process
itself, auto-started the moment the editor launches, so an MCP client
(Claude Code, in practice) can read and mutate the same `Catalog` the human
is looking at, render the current map layout as an image to actually
inspect it, and launch a real playtest window for the human to watch.

## Decided with the user before writing this spec

- **Generic JSON CRUD per content type**, not a bespoke tool per field. The
  catalog has 13 id-keyed content types (archetypes, actions, items,
  statuses, features, aiProfiles, encounters, loot, props, events, shops,
  maps, campaigns) plus 3 unkeyed pool lists — a `list_entities`/
  `get_entity`/`upsert_entity`/`delete_entity` quartet that takes a `type`
  string covers all of them uniformly, validated through the existing
  `CatalogValidator` before anything commits. A handful of bespoke,
  ergonomic tools sit on top for the things explicitly asked for: placing
  decorations/props, painting terrain, rendering a map image.
- **Playtesting means launching the real playtest window**, the same one
  "Start Playtest" already opens (`Main.kt`'s second `Window`) — not a
  headless AI-vs-AI simulation. The tool's job is to get the human a
  watchable/playable battle with a chosen encounter+party queued up; it
  returns a plain confirmation, not a readable outcome.
- **Catalog edits stay in-memory until Save**, exactly like a manual edit
  today — an MCP tool call mutates the same `Catalog` the UI already shows
  (so a `render_map_image`/`get_entity` call sees it immediately), but
  nothing touches `content/catalog.json` on disk unless the human clicks
  Save *or* the assistant is explicitly asked to persist, via a
  `save_catalog` tool that just calls the existing `DesignerFileIo.save`
  path. No auto-save-per-mutation — that would turn every edit into git
  diff churn on a file nobody asked to touch yet.

## Non-goals (v1)

- No auth, no non-localhost binding, no multi-client fan-out. This is a
  single developer's local tool talking to their own local editor process
  — not a service exposed to a network. Binding to `127.0.0.1` only is the
  entire security model; the MCP SDK sample's `--auth` bearer-token path
  exists but isn't needed here (see "Security" below).
- No headless battle simulation tool — explicitly decided against above.
  `:core:ai`'s `chooseAction`/`:core:rules`' `startEncounter` already make
  one easy to add later if this is revisited; nothing here forecloses it.
- No live-sync between an open playtest window and further MCP edits — a
  playtest window snapshots `GameState`+`Catalog` once at launch
  (`onPlaytest(state, catalog)`), same as a human clicking the button. A
  catalog edit made after that has no effect on an already-open playtest.
- No undo/audit trail distinguishing "changed by Claude" from "changed by
  the human" beyond what git already gives once saved. Both write the same
  `catalog` state through the same validation path.
- No file-system access beyond the one canonical catalog file — no tool
  reads/writes arbitrary paths.

## Architecture

### Library: the official Kotlin MCP SDK, not a hand-rolled JSON-RPC layer

`io.modelcontextprotocol:kotlin-sdk-server` (Anthropic + JetBrains,
Ktor-based) provides `Server`/`ServerOptions`/`ServerCapabilities`,
`server.addTool(name, description, inputSchema = ToolSchema(...))  { request
-> CallToolResult(...) }`, and a `mcpStreamableHttp { }` Ktor plugin that
wires the recommended Streamable HTTP transport (the SSE transport is
legacy/back-compat only) onto a route with zero manual session-management
code — the plugin's own session bookkeeping is enough for this single-user
case; the sample's hand-rolled `ConcurrentMap<sessionId, transport>` path is
only needed for the auth-gated variant, which this doesn't use.

```kotlin
// designer/build.gradle.kts — new dependencies
implementation(platform(libs.ktor.bom))
implementation(libs.mcp.kotlin.sdk.server)
implementation(libs.ktor.server.netty)
implementation(libs.ktor.server.content.negotiation)
implementation(libs.ktor.serialization.kotlinx.json)
```

### Transport: Streamable HTTP on localhost, fixed port

```kotlin
// designer/src/main/kotlin/.../mcp/DesignerMcpServer.kt
embeddedServer(Netty, host = "127.0.0.1", port = DESIGNER_MCP_PORT) {
    install(ContentNegotiation) { json(McpJson) }
    mcpStreamableHttp { buildMcpServer() }
}.start(wait = false)
```

`DESIGNER_MCP_PORT` is a fixed default (e.g. `7887`) overridable via an
environment variable (`POCKETQUEST_MCP_PORT`) for the rare case of two
Designer instances running at once — the second one logs a clear "port in
use, MCP server not started" message to stdout rather than crashing the
whole app over a tool integration. `start(wait = false)` — this runs
alongside the Compose `application { }` block already in `Main.kt`, not
instead of it; the JVM process hosts both the Ktor server and the Compose
window.

One-time client setup, done by the human once:

```
claude mcp add --transport http pocketquest-designer http://localhost:7887/mcp
```

Claude Code speaks Streamable HTTP natively — no proxy needed (that's only
a Claude *Desktop* limitation, since it only supports stdio-transport
servers).

### The state bridge: one `Catalog`, two writers

`DesignerApp` today owns the single source of truth as a Compose-local
`var catalog by remember { mutableStateOf(initialCatalog) }`
(`App.kt:99`) — every panel gets it via `(catalog, onCatalogChange)` and
there is exactly one call site holding it. An MCP tool handler runs on a
Ktor/Netty worker thread, not the Compose UI thread, and has no way to
reach into a `remember` block from outside composition — this is the one
piece of real new architecture this doc introduces.

Fix: pull the catalog out of `DesignerApp` into a plain singleton the MCP
server and the Compose UI both read/write through:

```kotlin
// designer/src/main/kotlin/.../mcp/DesignerState.kt
object DesignerState {
    val catalog = MutableStateFlow(startingCatalog().first)
    var loadedFilePath: String? = null
}
```

`DesignerApp` swaps its local `remember { mutableStateOf(...) }` for
`val catalog by DesignerState.catalog.collectAsState()`; every panel's
`onCatalogChange = { catalog = it }` becomes `onCatalogChange = {
DesignerState.catalog.value = it }`. A tool handler mutates the exact same
flow: `DesignerState.catalog.update { it.copy(...) }`. Compose picks up the
change on its next frame through the normal `collectAsState` recomposition
path — no `Snapshot.withMutableSnapshot`, no manual thread-hopping, because
nothing here touches Compose's snapshot state system directly; `StateFlow`
is the only shared mutable cell.

Concurrent-edit handling is intentionally simple: `MutableStateFlow.update`
is atomic (compare-and-set retry loop) so two rapid tool calls can't lose
one's write, but there is no merge logic — the human editing a panel open
in the UI while a tool call lands will see their own edit clobbered if both
touch the same field in the same instant. Accepted risk for a local,
single-operator tool; worth a status line in the editor's title bar or
header ("MCP: connected", maybe with a "last tool call: upsert_entity
archetypes/goblin" note) so the human isn't surprised by a field changing
under them — a concrete UI nicety, not required for correctness.

### Rendering: a headless PNG, not a window screenshot

`get_map_image` needs to work whether or not the Designer window has focus,
is visible, or is even the frontmost app — so it renders directly to an
off-screen Skia surface, not by capturing the live `MapEditorPanel` canvas.

```kotlin
// designer/src/main/kotlin/.../mcp/MapRenderer.kt
fun renderMapToPng(mapDef: BattleMapDef, catalog: Catalog, tilePx: Float = 32f): ByteArray {
    val width = (mapDef.width * tilePx).toInt()
    val height = (mapDef.height * tilePx).toInt()
    val surface = Surface.makeRasterN32Premul(width, height)
    val canvas = surface.canvas.asComposeCanvas()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(width.toFloat(), height.toFloat())) {
        drawMapContent(mapDef, catalog, tilePx) // see below
    }
    val image = surface.makeImageSnapshot()
    return image.encodeToData(EncodingFormat.PNG)!!.bytes
}
```

`drawMapContent` is a **new, extracted, pure `DrawScope.() -> Unit`
function** factored out of whatever `MapEditorPanel.kt`'s own `MapCanvas`
composable currently draws inline (grid, terrain fill, wall
hatch/shadows, props, decorations, spawn zones — the *authoring* view, not
`:ui`'s player-facing `Board`, which draws entities/fog-of-war/threat tiles
that have no meaning outside a live encounter). `MapCanvas` calls the same
extracted function for its live Canvas; the headless renderer calls it into
a `Surface`-backed one. One drawing implementation, two call sites — not a
duplicate maintained forever in parallel, matching this codebase's existing
aversion to two code paths answering the same question (doc01's own
principle 5).

`get_map_image` returns the PNG as base64 through `ImageContent(data =
Base64.encode(bytes), mimeType = "image/png")` — the Kotlin SDK's
`ContentBlock` hierarchy has this exact type built in, no custom encoding
needed. An options object lets the caller ask for spawn-zone tiles / grid
coordinates overlaid (useful when placing something at a specific `(col,
row)`), defaulting to the plain authored look.

### Playtest launch: reusing `Main.kt`'s own mechanism

The live playtest window is opened today via a plain callback
(`onPlaytest: (GameState, Catalog) -> Unit` in `Main.kt`) invoked from
`PlaytestPanel`'s "Start Playtest" button, which calls `startEncounter(catalog,
encounter, party)` and hands the result up. The MCP tool does the exact
same thing from outside Compose:

```kotlin
// DesignerState gains a launch request queue Main.kt observes
object DesignerState {
    val catalog = MutableStateFlow(startingCatalog().first)
    val playtestRequests = MutableSharedFlow<Pair<GameState, Catalog>>(extraBufferCapacity = 1)
}
```

`open_playtest_window(encounterId, party: List<ArchetypeId>)` validates the
encounter/party exist and are non-empty (same guards `PlaytestPanel`
already has), computes `startEncounter(...)`, and emits onto
`playtestRequests`. `Main.kt`'s `application { }` block gets a
`LaunchedEffect(Unit) { DesignerState.playtestRequests.collect { (state, cat) -> playtestSession++; playtest = state to cat } }`
sitting next to the existing button-driven path — both routes converge on
the same `key(playtestSession) { Window(...) { BattleApp(state, catalog) } }`
that already exists, so the "stale internal `remember`" bug `Main.kt`'s own
comment documents is guarded against for free; nothing about that
mechanism changes. The tool call returns once the request is enqueued, not
once the window is visible — "launched" is all it can honestly promise
from a coroutine with no view into Compose's render loop.

## Tool catalog

### Generic content CRUD (13 keyed types)

| Tool | Params | Behavior |
|---|---|---|
| `list_entity_types` | — | Returns the 13 keyed type names + 3 pool type names, so the client doesn't have to guess strings. |
| `list_entities` | `type` | Returns `{id, name}` for every entry — a summary, not full JSON, so listing archetypes doesn't dump 30 stat blocks. |
| `get_entity` | `type`, `id` | Full JSON for one entity (`kotlinx.serialization` encode of the matching data class). |
| `upsert_entity` | `type`, `id`, `json` | Decodes `json` as that type's data class, writes it into `Catalog` at `id` (insert or replace), runs `CatalogValidator.validate` on the RESULT, and rejects (leaving the catalog untouched) if validation fails — returns the problem list as the tool error, same list the editor's own header already surfaces. |
| `delete_entity` | `type`, `id` | Removes the entry. Does **not** cascade-check references first — `CatalogValidator` catches a now-dangling reference on the next `upsert_entity`/`get_validation_problems` call, same as deleting something in the UI does today. |
| `get_validation_problems` | — | Wraps `CatalogValidator.validate(catalog)`, returning the same problem strings `App.kt`'s header shows. Useful as a pre-flight check before telling the human "this is ready." |

`type` is one of: `archetypes`, `actions`, `items`, `statuses`, `features`,
`aiProfiles`, `encounters`, `loot`, `props`, `events`, `shops`, `maps`,
`campaigns`. Id strings match each type's existing `XxxId.raw` — an author
picks `"goblin"`, `"fireball"`, etc., same convention the JSON catalog
already uses.

### Pool lists (3 unkeyed types — a different shape, not forced into CRUD)

`encounterPools`/`eventPools`/`shopPools` are plain lists keyed by `act`
(an `Int`), not an id map — pretending they have stable ids they don't have
would be a worse fit than just exposing the list directly:

| Tool | Params | Behavior |
|---|---|---|
| `get_pools` | `type` (`encounterPools`\|`eventPools`\|`shopPools`) | Returns the whole list as JSON. |
| `set_pools` | `type`, `json` (the whole list) | Replaces the whole list, validated same as `upsert_entity`. |

### Map authoring (the explicitly-requested "place decorations etc.")

| Tool | Params | Behavior |
|---|---|---|
| `place_decoration` | `mapId`, `prop`, `x`, `y`, `rotationDegrees?`, `flipX?`, `tint?`, `scale?`, `layer?` | Appends a `DecorationPlacement` (UUID-generated id, same as `MapEditorPanel.kt:880`'s own "+ Add" path) to the map's `decorations`. Returns the new `DecorationId`. |
| `remove_decoration` | `mapId`, `decorationId` | Removes one by id. |
| `place_prop` | `mapId`, `prop`, `col`, `row`, `layer`, `rotationQuarters?`, `flipX?`, `tint?` | Appends a grid-snapped `PropPlacement`. |
| `remove_prop` | `mapId`, `col`, `row`, `layer` | Removes whichever `PropPlacement` occupies that cell+layer. |
| `set_terrain_tiles` | `mapId`, `tiles: [{col,row,tile}]` | `expandTerrainRuns` the map's current terrain, apply each `(col,row) -> tile` write, `compressTerrainToRuns` back — both functions already exist (`core/rules/content/MapExpansion.kt`), this tool is pure glue. Batched (a list, not one tile per call) since painting a room is naturally many tiles at once. |
| `get_map_image` | `mapId`, `showGrid?`, `showSpawns?`, `highlightTiles?: [{col,row}]` | The headless PNG renderer above, returned as `ImageContent`. |

### Playtest

| Tool | Params | Behavior |
|---|---|---|
| `open_playtest_window` | `encounterId`, `party: [ArchetypeId]` | Launches the real battle window per the mechanism above. Errors if the encounter id or any archetype id doesn't exist, or `party` is empty — same guards `PlaytestPanel` already enforces. |

### Persistence

| Tool | Params | Behavior |
|---|---|---|
| `save_catalog` | — | Calls `DesignerFileIo.save(DesignerFileIo.defaultCatalogFile(), catalog)` — the exact path the UI's own "Save" button uses, including `bakeMissingOsrHatch` first. Returns the absolute file path written. |

No `load_catalog`/reload tool — swapping the in-memory catalog out from
under an editor session the human might have unsaved panel state in (text
field focus, an open dropdown) is a much sharper footgun than anything
above, and there's no expressed need for it; the human already has "Load…"
in the UI for that.

## Validation & error conventions

Every mutating tool (`upsert_entity`, `set_pools`, `place_decoration`,
`place_prop`, `set_terrain_tiles`, `remove_decoration`, `remove_prop`)
computes the WOULD-BE catalog first, runs `CatalogValidator.validate` (or,
for the map-shape ones, only the referential checks that could plausibly
break — a placed prop referencing a real `PropId` is enough validation for
`place_prop`/`place_decoration`; they don't re-run the full catalog
validator for a change that structurally can't affect anything else), and
only commits to `DesignerState.catalog` on success. On failure, the tool
returns an MCP tool error (`CallToolResult(isError = true, content =
listOf(TextContent(problems.joinToString("\n"))))`) — the same problem
strings a human sees in the editor header, not a stack trace. Nothing ever
lands in `DesignerState.catalog` in a state `CatalogValidator` would flag,
matching "the catalog is always at least referentially valid" as an
invariant an MCP-driven edit shouldn't get to break even transiently.

## Security

Binding `127.0.0.1` (never `0.0.0.0`) is the entire security boundary —
anything on the same machine that can reach localhost can call these
tools, which is an accepted risk for a local dev tool that already trusts
"whoever is running this JVM process." No bearer token, no TLS — both
exist in the SDK sample for a reason this project doesn't have (a server
meant to be reachable from other machines). If this ever needs to run on a
shared machine or be reachable remotely, the sample's `--auth` bearer-token
path is a drop-in extension, not a redesign.

## Suggested implementation order

1. **SDK plumbing + generic CRUD + `save_catalog`.** Add the Gradle deps,
   `DesignerMcpServer`/`DesignerState`, wire `DesignerApp`/`Main.kt` off the
   new `StateFlow`, ship `list_entity_types`/`list_entities`/`get_entity`/
   `upsert_entity`/`delete_entity`/`get_pools`/`set_pools`/
   `get_validation_problems`/`save_catalog`. This alone makes every content
   type Claude-editable and is independently useful/testable before any
   map-specific work starts.
2. **Map tools.** `place_decoration`/`remove_decoration`/`place_prop`/
   `remove_prop`/`set_terrain_tiles` — pure `Catalog`/`BattleMapDef` edits,
   no rendering dependency.
3. **Headless rendering + `get_map_image`.** The one piece requiring the
   `MapCanvas` extraction described above — appropriately last since it's
   the only step touching existing UI code rather than purely adding new
   code beside it.
4. **`open_playtest_window`.** Smallest piece, saved for last only because
   it's the least useful without 1-3 already in place (nothing to playtest
   iterating on yet).

Each phase should compile + run the existing test suite clean before the
next starts, matching this project's established layer-by-layer discipline
— and phase 1 in particular is worth manually exercising against a real
MCP client (Claude Code itself, via `claude mcp add`) rather than trusting
compilation alone, since the SDK/Ktor wiring has no unit-test coverage of
its own in this repo yet.
