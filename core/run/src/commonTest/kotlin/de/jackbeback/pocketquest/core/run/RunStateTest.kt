package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.EncounterId
import de.jackbeback.pocketquest.core.model.EncounterSpec
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.MapId
import de.jackbeback.pocketquest.core.model.OverworldMapDef
import de.jackbeback.pocketquest.core.model.OverworldMapId
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.TriggerZoneId
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// `Catalog.overworldMaps`/`RunState.markers` key by `GridPos` (a data class, not a primitive/enum)
// — same reason `:data`'s repositories all set this (SaveRepository.kt's own doc comment).
private val json = Json { allowStructuredMapKeys = true }

private fun dummyArchetype() = Archetype(
    id = ArchetypeId("dummy"), name = "Dummy",
    abilities = AbilityScores(10, 10, 10, 10, 10, 10),
    baseMaxHp = 20, baseAc = 12, speedTiles = 6, baseMaxAp = 2, baseMaxMana = 5,
)

private val overworldMapId = OverworldMapId("m1")

private fun catalog() = Catalog(
    archetypes = mapOf(ArchetypeId("dummy") to dummyArchetype()),
    overworldMaps = mapOf(overworldMapId to OverworldMapDef(id = overworldMapId, width = 3, height = 3, partyStart = GridPos(0, 0))),
)

private fun member(id: String, hp: Int = 20, mana: Int = 5, condition: MemberCondition = MemberCondition.Healthy) = PartyMember(
    memberId = MemberId(id), name = id, archetype = ArchetypeId("dummy"), hp = hp, mana = mana,
    controller = Controller.Human, condition = condition,
)

private fun encounterSpec() = EncounterSpec(id = EncounterId("e1"), name = "Test Encounter", mapId = MapId("m1"))

private fun runState(
    party: List<PartyMember> = listOf(member("m1")),
    partyPos: GridPos = GridPos(0, 0),
    markers: Map<GridPos, OverworldMarker> = mapOf(GridPos(1, 0) to OverworldMarker(TriggerZoneId("tz1"))),
    clearedMarkers: Set<GridPos> = emptySet(),
    encounter: EncounterHandle? = null,
    outcome: RunOutcome? = null,
) = RunState(
    runId = RunId("run1"), seed = 1L, rng = RngState(seed = 1L), act = 1,
    overworldMap = overworldMapId, partyPos = partyPos, markers = markers, clearedMarkers = clearedMarkers,
    party = party, encounter = encounter, outcome = outcome,
)

class RunStateTest {

    @Test
    fun runStateRoundTripsThroughJson() {
        val state = runState()
        val encoded = json.encodeToString(RunState.serializer(), state)
        val decoded = json.decodeFromString(RunState.serializer(), encoded)
        assertEquals(state, decoded)
    }

    @Test
    fun aWellFormedRunHasNoViolations() {
        assertEquals(emptyList(), checkRunInvariants(runState(), catalog()))
    }

    @Test
    fun emptyPartyIsAViolation() {
        val violations = checkRunInvariants(runState(party = emptyList()), catalog())
        assertTrue(violations.any { it.contains("party is empty") })
    }

    @Test
    fun aPartyOfFourExceedsTheCap() {
        val party = listOf(member("m1"), member("m2"), member("m3"), member("m4"))
        val violations = checkRunInvariants(runState(party = party), catalog())
        assertTrue(violations.any { it.contains("more than the max of 3") })
    }

    @Test
    fun duplicateMemberIdsAreAViolation() {
        val party = listOf(member("m1"), member("m1"))
        val violations = checkRunInvariants(runState(party = party), catalog())
        assertTrue(violations.any { it.contains("m1") && it.contains("more than once") })
    }

    @Test
    fun hpAboveDerivedMaxIsAViolation() {
        val violations = checkRunInvariants(runState(party = listOf(member("m1", hp = 999))), catalog())
        assertTrue(violations.any { it.contains("hp 999 outside 0..20") })
    }

    @Test
    fun zeroHpNotMarkedDownedIsAViolation() {
        val violations = checkRunInvariants(runState(party = listOf(member("m1", hp = 0, condition = MemberCondition.Healthy))), catalog())
        assertTrue(violations.any { it.contains("condition Healthy disagrees with hp 0") })
    }

    @Test
    fun downedAtNonzeroHpIsAViolation() {
        val violations = checkRunInvariants(runState(party = listOf(member("m1", hp = 5, condition = MemberCondition.Downed))), catalog())
        assertTrue(violations.any { it.contains("condition Downed disagrees with hp 5") })
    }

    @Test
    fun partyPosOutsideTheOverworldMapIsAViolation() {
        val violations = checkRunInvariants(runState(partyPos = GridPos(9, 9)), catalog())
        assertTrue(violations.any { it.contains("partyPos") && it.contains("outside overworld map") })
    }

    @Test
    fun aMarkerTileOutsideTheOverworldMapIsAViolation() {
        val violations = checkRunInvariants(runState(markers = mapOf(GridPos(9, 9) to OverworldMarker(TriggerZoneId("tz1")))), catalog())
        assertTrue(violations.any { it.contains("marker tile") && it.contains("outside overworld map") })
    }

    @Test
    fun aClearedMarkerThatIsntAKnownMarkerTileIsAViolation() {
        val violations = checkRunInvariants(runState(clearedMarkers = setOf(GridPos(2, 2))), catalog())
        assertTrue(violations.any { it.contains("clearedMarkers has") && it.contains("isn't a marker tile") })
    }

    @Test
    fun activeEncounterMissingAMappedMemberIsAViolation() {
        val handle = EncounterHandle(
            resolver = de.jackbeback.pocketquest.core.rules.resolver.Resolver(
                state = de.jackbeback.pocketquest.core.model.GameState(
                    entities = emptyList(),
                    map = de.jackbeback.pocketquest.core.model.BattleMap(5, 5),
                    turn = de.jackbeback.pocketquest.core.model.TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = de.jackbeback.pocketquest.core.model.TurnPhase.Main),
                    rng = RngState(seed = 1L),
                ),
            ),
            memberToEntity = emptyMap(),
            spec = encounterSpec(),
        )
        val violations = checkRunInvariants(runState(encounter = handle), catalog())
        assertTrue(violations.any { it.contains("m1") && it.contains("no mapped EntityId") })
    }

    @Test
    fun activeEncounterWithEveryMemberMappedHasNoViolation() {
        val handle = EncounterHandle(
            resolver = de.jackbeback.pocketquest.core.rules.resolver.Resolver(
                state = de.jackbeback.pocketquest.core.model.GameState(
                    entities = emptyList(),
                    map = de.jackbeback.pocketquest.core.model.BattleMap(5, 5),
                    turn = de.jackbeback.pocketquest.core.model.TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = de.jackbeback.pocketquest.core.model.TurnPhase.Main),
                    rng = RngState(seed = 1L),
                ),
            ),
            memberToEntity = mapOf(MemberId("m1") to EntityId(0)),
            spec = encounterSpec(),
        )
        assertEquals(emptyList(), checkRunInvariants(runState(encounter = handle), catalog()))
    }

    @Test
    fun outcomeSetWhileEncounterStillActiveIsAViolation() {
        val handle = EncounterHandle(
            resolver = de.jackbeback.pocketquest.core.rules.resolver.Resolver(
                state = de.jackbeback.pocketquest.core.model.GameState(
                    entities = emptyList(),
                    map = de.jackbeback.pocketquest.core.model.BattleMap(5, 5),
                    turn = de.jackbeback.pocketquest.core.model.TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = de.jackbeback.pocketquest.core.model.TurnPhase.Main),
                    rng = RngState(seed = 1L),
                ),
            ),
            memberToEntity = mapOf(MemberId("m1") to EntityId(0)),
            spec = encounterSpec(),
        )
        val violations = checkRunInvariants(runState(encounter = handle, outcome = RunOutcome.Success), catalog())
        assertTrue(violations.any { it.contains("outcome Success is set but encounter is still active") })
    }
}
