package de.jackbeback.pocketquest.core.progression

import de.jackbeback.pocketquest.core.meta.ChampionId
import de.jackbeback.pocketquest.core.meta.ChampionRecord
import de.jackbeback.pocketquest.core.meta.ChampionStatus
import de.jackbeback.pocketquest.core.meta.MetaState
import de.jackbeback.pocketquest.core.meta.Unlock
import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.Equipment
import de.jackbeback.pocketquest.core.model.ItemInstance
import de.jackbeback.pocketquest.core.run.MemberId
import de.jackbeback.pocketquest.core.run.PartyMember
import de.jackbeback.pocketquest.core.run.atFullHealth

/** docs/10-game-loop.md's solo-gate: a party stays capped at 1 until `Unlock.PartyMode` is earned. */
fun maxPartySize(meta: MetaState): Int = if (Unlock.PartyMode in meta.unlocks) 3 else 1

/**
 * docs/12-progression.md's "Bootstrapping the roster: the first character" — the one case a
 * `ChampionRecord` is created before any run rather than picked from an existing roster, entering
 * directly as `OnRun` ("not Available first, since it has nowhere to be available yet"). [status]
 * defaults to that bootstrap case; creating an *additional* champion from the Hub passes
 * `ChampionStatus.Available` instead, since it isn't joining a run immediately.
 */
fun createChampion(
    meta: MetaState,
    id: ChampionId,
    name: String,
    archetype: ArchetypeId,
    abilityBonuses: AbilityScores = AbilityScores.ZERO,
    status: ChampionStatus = ChampionStatus.OnRun,
    /** docs/65: when given, the champion starts wearing the archetype's `startingEquipment`. */
    cat: Catalog? = null,
): MetaState {
    require(id !in meta.roster) { "Champion ${id.raw} already exists" }
    val starting = cat?.archetypes?.get(archetype)?.startingEquipment.orEmpty().mapValues { (_, item) -> ItemInstance(item) }
    val record = ChampionRecord(id = id, name = name, archetype = archetype, abilityBonuses = abilityBonuses, status = status, equipment = Equipment(starting))
    return meta.copy(roster = meta.roster + (id to record))
}

/** Shared by [formParty] and the very-first-run bootstrap (`:app`'s composition root) — a fresh, full-health `PartyMember` built from a [ChampionRecord]'s persisted equipment and ability-score point-buy. */
fun ChampionRecord.toFreshPartyMember(cat: Catalog): PartyMember {
    val member = PartyMember(
        memberId = MemberId(id.raw), name = name, archetype = archetype,
        hp = 0, mana = 0, equipment = equipment, abilityBonuses = abilityBonuses, controller = Controller.Human,
        actionPatches = actionPatches,
    )
    return member.atFullHealth(cat)
}

sealed interface PartyFormationRejection {
    data class TooManyChampions(val requested: Int, val max: Int) : PartyFormationRejection
    data object EmptyParty : PartyFormationRejection
    data class ChampionNotAvailable(val id: ChampionId, val status: ChampionStatus) : PartyFormationRejection
}

sealed interface PartyFormationResult {
    data class Formed(val meta: MetaState, val party: List<PartyMember>) : PartyFormationResult
    data class Rejected(val reasons: List<PartyFormationRejection>) : PartyFormationResult
}

/**
 * Picks up to [maxPartySize] `Available` Champions off the roster for a new run, per doc10's "pick
 * up to 3 Champions from the roster upfront, no mid-run recruitment" — marks them `OnRun` and hands
 * back fresh, full-health `PartyMember`s built from their persisted equipment.
 */
fun formParty(meta: MetaState, championIds: List<ChampionId>, cat: Catalog): PartyFormationResult {
    val rejections = mutableListOf<PartyFormationRejection>()
    if (championIds.isEmpty()) rejections += PartyFormationRejection.EmptyParty
    val max = maxPartySize(meta)
    if (championIds.size > max) rejections += PartyFormationRejection.TooManyChampions(championIds.size, max)
    val records = championIds.map { meta.roster.getValue(it) }
    for (record in records) {
        if (record.status != ChampionStatus.Available) {
            rejections += PartyFormationRejection.ChampionNotAvailable(record.id, record.status)
        }
    }
    if (rejections.isNotEmpty()) return PartyFormationResult.Rejected(rejections)

    val updatedRoster = meta.roster + records.associate { it.id to it.copy(status = ChampionStatus.OnRun) }
    val party = records.map { it.toFreshPartyMember(cat) }
    return PartyFormationResult.Formed(meta.copy(roster = updatedRoster), party)
}
