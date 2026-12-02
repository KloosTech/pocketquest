package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import tech.kloos.kompound.text.KText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.meta.ChampionId
import de.jackbeback.pocketquest.core.meta.ChampionStatus
import de.jackbeback.pocketquest.core.meta.MetaState
import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterPool
import de.jackbeback.pocketquest.core.model.EncounterTier
import de.jackbeback.pocketquest.core.model.EventPool
import de.jackbeback.pocketquest.core.model.ShopPool
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.progression.createChampion
import de.jackbeback.pocketquest.core.progression.formParty
import de.jackbeback.pocketquest.core.progression.maxPartySize
import de.jackbeback.pocketquest.core.progression.PartyFormationResult
import de.jackbeback.pocketquest.core.progression.resolveRunOutcome
import de.jackbeback.pocketquest.core.progression.toFreshPartyMember
import de.jackbeback.pocketquest.core.run.RunId
import de.jackbeback.pocketquest.core.run.RunOutcome
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.advanceAct
import de.jackbeback.pocketquest.core.run.applyRest
import de.jackbeback.pocketquest.core.run.createRun
import de.jackbeback.pocketquest.core.run.effectiveCatalog
import de.jackbeback.pocketquest.core.run.leaveTrigger
import de.jackbeback.pocketquest.core.run.markCleared
import de.jackbeback.pocketquest.core.run.moveTo
import de.jackbeback.pocketquest.data.MetaRepository
import de.jackbeback.pocketquest.data.RunRepository
import de.jackbeback.pocketquest.ui.App
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.nav.PlatformBackHandler
import de.jackbeback.pocketquest.ui.nav.Screen
import de.jackbeback.pocketquest.ui.nav.rememberNavController
import kotlinx.coroutines.launch

/**
 * Every content pool a generated [de.jackbeback.pocketquest.core.model.NodeGraph] can draw from —
 * docs/13-encounters-and-events.md's "content pools" bundled together for convenience. `:designer`
 * authoring tools for these (Pass 9) don't exist yet; until then a caller (`:app`'s composition
 * root) builds placeholder pools from whatever a catalog happens to have.
 */
data class ContentPools(
    val encounters: List<EncounterPool> = emptyList(),
    val events: List<EventPool> = emptyList(),
    val shops: List<ShopPool> = emptyList(),
)

// docs/60-overworld-exploration.md: every act's overworld map now has its own Boss marker zone
// (not just the final act's sole graph node), so Boss needs backfilling here exactly like
// Normal/Elite — resolveEncounterNode has no fallback of its own (Pools.kt's
// `pools.firstOrNull { act && tier } ?: error(...)`, one crash per missing combination — this is
// the fix for "no EncounterPool for act 3/Boss"). docs/61: tiers replace the old NodeType.Combat/
// Elite/Boss split.
private val ENCOUNTER_TIERS = EncounterTier.entries

/**
 * Prefers whatever's hand-authored in `:designer`'s Pools tab, backfilling only the specific
 * (act, kind) combinations left uncovered — not a whole-category swap like the old all-or-nothing
 * fallback, which let a catalog with *some* encounter pools authored (but no act-3 Boss pool) slip
 * through validation-free and crash the instant a run's forced final Boss node tried to resolve.
 *
 * An authored pool with an EMPTY entries list counts as uncovered too, same as a missing pool —
 * `filter { it.entries.isNotEmpty() }` drops it before backfilling, rather than just appending
 * filler alongside it: `pickUniform`'s `pools.firstOrNull { act && kind }` would otherwise match
 * the empty authored pool first (it's still first in the list) and crash on its own
 * `require(entries.isNotEmpty())` before ever reaching the filler entry right after it. A pool
 * with zero entries can happen as easily as one authored for a whole act never getting authored at
 * all — e.g. a Pools-tab entry created via "+ Add Event Pool" and never populated.
 *
 * Shared by every app entry point (`:app`'s desktop `Main.kt`, `:androidApp`'s bootstrap) rather
 * than each re-deriving pools from a raw [Catalog] independently.
 */
fun resolvePools(catalog: Catalog): ContentPools {
    val encounterIds = catalog.encounters.keys.toList()
    val encounters = if (encounterIds.isEmpty()) {
        catalog.encounterPools
    } else {
        val authored = catalog.encounterPools.filter { it.entries.isNotEmpty() }
        val filler = (1..RUN_ACTS).flatMap { act ->
            ENCOUNTER_TIERS.filterNot { tier -> authored.any { it.act == act && it.tier == tier } }
                .map { tier -> EncounterPool(act = act, tier = tier, entries = encounterIds) }
        }
        authored + filler
    }
    val eventIds = catalog.events.keys.toList()
    val events = if (eventIds.isEmpty()) {
        catalog.eventPools
    } else {
        val authored = catalog.eventPools.filter { it.entries.isNotEmpty() }
        val filler = (1..RUN_ACTS).filterNot { act -> authored.any { it.act == act } }.map { act -> EventPool(act, eventIds) }
        authored + filler
    }
    val shopIds = catalog.shops.keys.toList()
    val shops = if (shopIds.isEmpty()) {
        catalog.shopPools
    } else {
        val authored = catalog.shopPools.filter { it.entries.isNotEmpty() }
        val filler = (1..RUN_ACTS).filterNot { act -> authored.any { it.act == act } }.map { act -> ShopPool(act, shopIds) }
        authored + filler
    }
    return ContentPools(encounters = encounters, events = events, shops = shops)
}

private const val ACTIVE_RUN_ID = "active"
private const val RUN_ACTS = 3

/**
 * The Pass 8 composition root: loads [MetaState]/[RunState] once, then routes between character
 * creation, the roster hub, and whatever the run's current node needs — the plain, functional (not
 * pretty, per the implementation plan) shell around the already-built pieces from Pass 0-7.
 * [now] is an injected wall-clock reader (`:core:meta`'s own rule: only ever read at a boundary like
 * this, never touched from inside a deterministic layer) — `:app`'s desktop entry point supplies
 * `System::currentTimeMillis`; this module stays platform-agnostic.
 */
@Composable
fun RunApp(catalog: Catalog, metaRepository: MetaRepository, runRepository: RunRepository, pools: ContentPools, now: () -> Long) {
    val nav = rememberNavController(Screen.Splash)
    var meta by remember { mutableStateOf<MetaState?>(null) }
    var run by remember { mutableStateOf<RunState?>(null) }
    // In-memory only, per-launch — see GameplaySettings' own doc comment.
    var gameplaySettings by remember { mutableStateOf(GameplaySettings()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        meta = metaRepository.load() ?: MetaState()
        run = runRepository.load(ACTIVE_RUN_ID)
    }

    // Drives the ROOT screen off domain state exactly like the old `when` here used to render
    // directly — Settings (if pushed on top) is untouched by this, since `setRoot` only ever
    // replaces index 0 (see `NavController`'s own doc comment).
    val loadedMeta = meta
    val loadedRun = run
    LaunchedEffect(loadedMeta, loadedRun) {
        if (loadedMeta == null) return@LaunchedEffect
        nav.setRoot(
            when {
                loadedRun != null -> Screen.InRun
                loadedMeta.roster.isEmpty() -> Screen.CharacterCreation
                else -> Screen.Hub
            },
        )
    }

    PlatformBackHandler(enabled = nav.canPop) { nav.pop() }

    if (nav.current == Screen.Splash) {
        SplashScreen()
        return
    }
    // Guaranteed non-null past Splash — nav only ever leaves Splash once `loadedMeta` above was
    // non-null (that's the only thing that calls `setRoot`), so every other Screen renders after it.
    val currentMeta = meta ?: return

    // docs/59-action-upgrades.md: shadows the raw catalog param for the rest of this composable —
    // every downstream screen (RunScreen/App/InventoryScreen/...) keeps just taking whatever
    // Catalog it's handed, unaware upgrades exist as a concept. Identical to `catalog` whenever no
    // party member has any actionPatches (the overwhelmingly common case), so this is a no-op cost
    // for every run that never touches an Upgrade node.
    val catalog = run?.effectiveCatalog(catalog) ?: catalog

    fun saveMeta(next: MetaState) {
        meta = next
        scope.launch { metaRepository.save(now(), next) }
    }

    fun saveRun(next: RunState?) {
        run = next
        scope.launch {
            if (next != null) {
                val partySummary = next.party.joinToString(", ") { it.name }
                runRepository.save(ACTIVE_RUN_ID, now(), partySummary, next)
            } else {
                runRepository.delete(ACTIVE_RUN_ID)
            }
        }
    }

    fun beginRun(party: List<de.jackbeback.pocketquest.core.run.PartyMember>) {
        saveRun(createRun(RunId(now().toString()), seed = now(), party = party, cat = catalog))
    }

    // docs: Scaffold's default contentWindowInsets (status/nav bars on Android, zero on
    // desktop/iOS) applied via innerPadding — without it every screen's top-of-content buttons
    // (e.g. TurnOrderStrip, Hub's Settings row) render flush against the very top of the window
    // and sit under Android's edge-to-edge status bar, unreachable by touch. containerColor is
    // PAPER (not transparent): targeting API 35 means the OS always draws edge-to-edge and
    // ignores window.statusBarColor, so this Scaffold container — which paints the full window
    // including behind the status/nav bar cutouts — is the only place left to give those bars a
    // solid app-matching color instead of showing the platform's default white through them.
    Scaffold(containerColor = PAPER) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (nav.current) {
                // docs: End Campaign only shown when there's an active run to end — reached from
                // Hub (no run yet) it'd be a no-op button, so onEndCampaign is null there.
                Screen.Settings -> SettingsScreen(
                    settings = gameplaySettings,
                    onSettingsChanged = { gameplaySettings = it },
                    onBack = { nav.pop() },
                    onEndCampaign = run?.let { abandoned ->
                        {
                            // Abandoning is neither a win nor a wipe: the run's gold and items are dropped, but its
                            // champions go back to Available. Without this they stayed OnRun forever — no run to
                            // finish and invisible to the Hub's party picker.
                            val home = abandoned.party.map { ChampionId(it.memberId.raw) }.toSet()
                            saveMeta(currentMeta.copy(roster = currentMeta.roster.mapValues { (id, record) -> if (id in home) record.copy(status = ChampionStatus.Available) else record }))
                            saveRun(null)
                            nav.pop()
                        }
                    },
                )
                // docs/47-inventory-screen.md: reachable from both the battle menu (run != null,
                // reads/writes RunState.inventory + PartyMember.equipment) and the Hub (run ==
                // null, reads/writes MetaState.stash + ChampionRecord.equipment) — the screen
                // itself branches on which one is present, no second Screen case needed.
                Screen.Inventory -> InventoryScreen(
                    run = run,
                    meta = currentMeta,
                    catalog = catalog,
                    onRunUpdated = ::saveRun,
                    onMetaUpdated = ::saveMeta,
                    onBack = { nav.pop() },
                )
                Screen.InRun -> run?.let { currentRun ->
                    RunScreen(
                        currentRun, catalog, pools, onRunUpdated = ::saveRun, onRunEnded = { finished ->
                            saveMeta(resolveRunOutcome(currentMeta, finished))
                            saveRun(null)
                        },
                        onOpenSettings = { nav.push(Screen.Settings) },
                        onOpenInventory = { nav.push(Screen.Inventory) },
                        onOpenGuide = { nav.push(Screen.Guide()) },
                        settings = gameplaySettings,
                    )
                }
                is Screen.Guide -> {
                    val guide = nav.current as Screen.Guide
                    GuideScreen(catalog, guide.category, guide.entryId, onBack = { nav.pop() })
                }
                // docs: two ways to land here, told apart by nav.canPop rather than a second Screen
                // case or extra state. setRoot (roster empty, nothing to pop back to) is the
                // original bootstrap: create the first champion and jump straight into a run with
                // just them. push from the Hub (canPop true, there's a Hub to return to) instead
                // adds an Available champion to the roster and pops back — no auto-start.
                Screen.CharacterCreation -> CharacterCreationScreen(catalog) { name, archetype, abilityBonuses ->
                    val id = ChampionId(now().toString())
                    if (nav.canPop) {
                        saveMeta(createChampion(currentMeta, id, name, archetype, abilityBonuses, status = ChampionStatus.Available, cat = catalog))
                        nav.pop()
                    } else {
                        val withChampion = createChampion(currentMeta, id, name, archetype, abilityBonuses, cat = catalog)
                        saveMeta(withChampion)
                        beginRun(listOf(withChampion.roster.getValue(id).toFreshPartyMember(catalog)))
                    }
                }
                Screen.Hub -> HubScreen(
                    currentMeta, catalog,
                    onOpenSettings = { nav.push(Screen.Settings) },
                    onOpenInventory = { nav.push(Screen.Inventory) },
                    onOpenGuide = { nav.push(Screen.Guide()) },
                    onCreateChampion = { nav.push(Screen.CharacterCreation) },
                ) { championIds ->
                    when (val result = formParty(currentMeta, championIds, catalog)) {
                        is PartyFormationResult.Formed -> {
                            saveMeta(result.meta)
                            beginRun(result.party)
                        }
                        is PartyFormationResult.Rejected -> Unit // buttons already only offer valid selections
                    }
                }
                Screen.Splash -> Unit // handled by the early return above
            }
        }
    }
}

// docs/61-flexible-encounters-and-trigger-zones.md: not private — :designer's OverworldMapPanel
// reuses this verbatim for its Tryout button (real movement + real marker-trigger dispatch, same
// pattern PlaytestPanel already established for combat via the real App composable).
@Composable
fun RunScreen(run: RunState, catalog: Catalog, pools: ContentPools, onRunUpdated: (RunState) -> Unit, onRunEnded: (RunState) -> Unit, onOpenSettings: () -> Unit, onOpenInventory: () -> Unit, onOpenGuide: () -> Unit, settings: GameplaySettings) {
    // Survives the overworld being swapped out for a marker's screen, so a walk interrupted by a
    // marker on its route resumes afterwards (see OverworldScreen.walkTarget).
    var walkTarget by remember { mutableStateOf<GridPos?>(null) }

    // docs/38-loot-reveal-screen.md: ahead of even the outcome check — the boss fight that ends the
    // run can still drop loot, and the player should see what they found before "Victory!", not have
    // it silently skipped because run.outcome was set the same finishEncounter call that rolled it.
    if (run.pendingLootReveal.isNotEmpty()) {
        LootRevealScreen(run, catalog) { updated -> onRunUpdated(updated) }
        return
    }

    val outcome = run.outcome
    if (outcome != null) {
        RunEndScreen(run, outcome) { onRunEnded(run) }
        return
    }

    // docs/60-overworld-exploration.md: `finishEncounter` already folds the just-won Boss tile into
    // `clearedMarkers` and sets `outcome` when it was the LAST act's boss — this branch only handles
    // the "boss won, but more acts remain" case, advancing to the next act's freshly-generated map.
    // docs/61-flexible-encounters-and-trigger-zones.md: the marker's kind is now derived through its
    // resolved TriggerZoneDef instead of a bare `NodeType` field.
    val marker = run.markers[run.partyPos]
    val content = marker?.let { catalog.triggerZoneDef(it.triggerZone).content }
    val bossJustCleared = content is TriggerContent.Encounter && content.tier == EncounterTier.Boss && run.partyPos in run.clearedMarkers
    if (bossJustCleared) {
        LaunchedEffect(run.act, run.partyPos) { onRunUpdated(advanceAct(run, catalog)) }
        CenteredMessage("Victory!")
        return
    }

    // Encounter/Event/Upgrade/Rest tiles go inert once cleared (no rematch/re-roll, one campfire use
    // per tile); only Shop is deliberately always re-triggerable (`markCleared`'s own doc comment) —
    // so a cleared Shop tile still counts as "triggerable" here, everything else cleared falls
    // through to the map. `leftTriggerAt` is the shop's "I walked out" dismissal.
    val triggerable = content != null && (content is TriggerContent.Shop || (content is TriggerContent.Forge && content.repeatable) || (content is TriggerContent.Upgrade && content.repeatable) || run.partyPos !in run.clearedMarkers) && run.partyPos != run.leftTriggerAt
    if (!triggerable) {
        val map = catalog.overworldMapDef(run.overworldMap)
        OverworldScreen(run, map, catalog, onMove = { pos -> onRunUpdated(run.moveTo(pos)) }, walkTarget = walkTarget, onWalkTargetChanged = { walkTarget = it }, onOpenEquipment = onOpenInventory)
        return
    }

    when (content!!) {
        is TriggerContent.Encounter -> EncounterNodeScreen(
            run, catalog, content, pools.encounters,
            onOpenSettings = onOpenSettings, onOpenInventory = onOpenInventory, onOpenGuide = onOpenGuide,
            settings = settings, onRunUpdated = onRunUpdated,
        )
        is TriggerContent.Event -> EventNodeScreen(run, catalog, content, pools.events) { onRunUpdated(it.markCleared()) }
        is TriggerContent.Shop -> ShopNodeScreen(run, catalog, content, pools.shops) { onRunUpdated(it.leaveTrigger()) }
        TriggerContent.Rest -> RestNodeScreen(run, catalog) { onRunUpdated(applyRest(run, catalog).markCleared()) }
        is TriggerContent.Upgrade -> TeacherNodeScreen(run, catalog, content) { updated, used -> onRunUpdated(if (used && !content.repeatable) updated.markCleared() else updated.leaveTrigger()) }
        is TriggerContent.Forge -> ForgeNodeScreen(run, catalog, content) { updated, used -> onRunUpdated(if (used && !content.repeatable) updated.markCleared() else updated.leaveTrigger()) }
    }
}

/** A full-screen interstitial line ("Entering battle…", "Victory!") — same type and ornament rule as the title card so the loading gaps between screens read as part of the game. */
@Composable
internal fun CenteredMessage(text: String) {
    Box(modifier = Modifier.fillMaxSize().background(PAPER), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 56.dp)) {
            KText(text, textStyle = TextStyle(color = INK, fontSize = 22.sp))
            Spacer(Modifier.size(12.dp))
            de.jackbeback.pocketquest.ui.ink.OrnamentRule()
        }
    }
}
