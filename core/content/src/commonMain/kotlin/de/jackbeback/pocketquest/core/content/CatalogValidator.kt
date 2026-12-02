package de.jackbeback.pocketquest.core.content

import de.jackbeback.pocketquest.core.model.AiCondition
import de.jackbeback.pocketquest.core.model.AiGoal
import de.jackbeback.pocketquest.core.model.AiProfileId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.EncounterTier
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.StackRef
import de.jackbeback.pocketquest.core.model.RunEffect
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.rules.action.appliesTo

/** The zero-config default every [de.jackbeback.pocketquest.core.model.Archetype.aiProfile] starts at — always valid even absent from `catalog.aiProfiles`, matching `Catalog.aiProfileOrDefault`'s own leniency. Any OTHER explicitly-authored id must resolve for real. */
private val DEFAULT_AI_PROFILE = AiProfileId("standard")

private tailrec fun unwrapNot(condition: AiCondition): AiCondition =
    if (condition is AiCondition.Not) unwrapNot(condition.condition) else condition

class CatalogValidationException(val problems: List<String>) : Exception(problems.joinToString("\n"))

/**
 * Referential integrity only — every id one part of the catalog names
 * (an archetype's action list, an effect template's status, a cost's item
 * charges, a target filter's required status, a feature's granted actions)
 * must resolve inside the same catalog. Everything else (stat names,
 * damage types, ability scores) is already enforced by the type system at
 * parse time and needs no separate check here.
 */
object CatalogValidator {

    fun validate(catalog: Catalog) {
        val problems = mutableListOf<String>()

        for (archetype in catalog.archetypes.values) {
            // docs/65: starting gear must exist and be wearable where it is placed.
            for ((slot, itemId) in archetype.startingEquipment) {
                val item = catalog.items[itemId]
                if (item == null) {
                    problems += "Archetype '${archetype.id.raw}' starts with unknown item '${itemId.raw}'"
                } else if (item.validSlots.isNotEmpty() && slot !in item.validSlots) {
                    problems += "Archetype '${archetype.id.raw}' starts with '${itemId.raw}' in $slot, which that item cannot occupy"
                }
            }
            for (actionId in archetype.actions) {
                if (actionId !in catalog.actions) {
                    problems += "Archetype '${archetype.id.raw}' references unknown action '${actionId.raw}'"
                }
            }
            if (archetype.aiProfile != DEFAULT_AI_PROFILE && archetype.aiProfile !in catalog.aiProfiles) {
                problems += "Archetype '${archetype.id.raw}' references unknown AI profile '${archetype.aiProfile.raw}'"
            }
        }

        for (profile in catalog.aiProfiles.values) {
            for (tier in profile.tiers) {
                // Not(...) is the one place an AiCondition nests another — unwrap it first so a
                // negated check (e.g. `Not(HasStatus(danglingId))`) is still caught, not silently
                // skipped by a flat `is` check that only ever saw the outer Not.
                when (val condition = unwrapNot(tier.condition)) {
                    is AiCondition.HasStatus -> if (condition.status !in catalog.statuses) {
                        problems += "AI profile '${profile.id.raw}' has a tier that checks for unknown status '${condition.status.raw}'"
                    }
                    is AiCondition.AnyAllyHasStatus -> if (condition.status !in catalog.statuses) {
                        problems += "AI profile '${profile.id.raw}' has a tier that checks allies for unknown status '${condition.status.raw}'"
                    }
                    is AiCondition.AnyEnemyHasStatus -> if (condition.status !in catalog.statuses) {
                        problems += "AI profile '${profile.id.raw}' has a tier that checks enemies for unknown status '${condition.status.raw}'"
                    }
                    is AiCondition.CanUseAction -> condition.actionId?.let { actionId ->
                        if (actionId !in catalog.actions) {
                            problems += "AI profile '${profile.id.raw}' has a CanUseAction tier referencing unknown action '${actionId.raw}'"
                        }
                    }
                    else -> Unit
                }
                val goal = tier.goal
                if (goal is AiGoal.UseAction) {
                    goal.actionId?.let { actionId ->
                        if (actionId !in catalog.actions) {
                            problems += "AI profile '${profile.id.raw}' has a UseAction goal pinned to unknown action '${actionId.raw}'"
                        }
                    }
                }
            }
        }

        for (action in catalog.actions.values) {
            action.cost.charges?.let { itemId ->
                if (itemId !in catalog.items) {
                    problems += "Action '${action.id.raw}' costs unknown item charges '${itemId.raw}'"
                }
            }
            action.targeting.filter.hasStatus?.let { statusId ->
                if (statusId !in catalog.statuses) {
                    problems += "Action '${action.id.raw}' filters on unknown status '${statusId.raw}'"
                }
            }
            action.effects.forEach { checkEffectTemplate(it, "action '${action.id.raw}'", catalog, problems) }
        }

        for (status in catalog.statuses.values) {
            status.onTurnStart.forEach {
                checkEffectTemplate(it, "status '${status.id.raw}'.onTurnStart", catalog, problems)
            }
            status.onMoved.forEach {
                checkEffectTemplate(it, "status '${status.id.raw}'.onMoved", catalog, problems)
            }
            status.onDeath.forEach {
                checkEffectTemplate(it, "status '${status.id.raw}'.onDeath", catalog, problems)
            }
        }

        // docs/63-hazard-tiles.md: same shape as the status hook-list check just above.
        for (hazard in catalog.hazards.values) {
            hazard.onEnter.forEach { checkEffectTemplate(it, "hazard '${hazard.id.raw}'.onEnter", catalog, problems) }
            hazard.onLeave.forEach { checkEffectTemplate(it, "hazard '${hazard.id.raw}'.onLeave", catalog, problems) }
            hazard.onTurnStart.forEach { checkEffectTemplate(it, "hazard '${hazard.id.raw}'.onTurnStart", catalog, problems) }
            hazard.onTurnEnd.forEach { checkEffectTemplate(it, "hazard '${hazard.id.raw}'.onTurnEnd", catalog, problems) }
        }

        // docs/36-map-triggers.md: same referential-integrity check as an action's own effects.
        for (map in catalog.maps.values) {
            for (trigger in map.triggers) {
                trigger.effects.forEach {
                    checkEffectTemplate(it, "map '${map.id.raw}' trigger '${trigger.id.raw}'", catalog, problems)
                }
            }
            // docs/63-hazard-tiles.md: a static hazard placement referencing an unknown HazardId.
            for (zone in map.hazardZones) {
                if (zone.hazard !in catalog.hazards) {
                    problems += "Map '${map.id.raw}' hazard zone references unknown hazard '${zone.hazard.raw}'"
                }
            }
        }

        for (item in catalog.items.values) {
            item.grantsFeature?.let { featureId ->
                if (featureId !in catalog.features) {
                    problems += "Item '${item.id.raw}' grants unknown feature '${featureId.raw}'"
                }
            }
            for (effect in item.useEffects) checkRunEffect(effect, "Item '${item.id.raw}'.useEffects", catalog, problems)
        }

        for (loot in catalog.loot.values) {
            for (entry in loot.table) {
                if (entry.item !in catalog.items) {
                    problems += "Loot '${loot.id.raw}' references unknown item '${entry.item.raw}'"
                }
            }
        }

        // docs/61-flexible-encounters-and-trigger-zones.md: TriggerZoneDef's own pinned-content
        // references — the zone definitions themselves, independent of which maps use them.
        for (def in catalog.triggerZones.values) {
            when (val content = def.content) {
                is TriggerContent.Encounter -> {
                    val pinned = content.pinned
                    if (pinned != null && pinned !in catalog.encounters) {
                        problems += "TriggerZoneDef '${def.id.raw}' pins unknown encounter '${pinned.raw}'"
                    }
                }
                is TriggerContent.Event -> {
                    val pinned = content.pinned
                    if (pinned != null && pinned !in catalog.events) {
                        problems += "TriggerZoneDef '${def.id.raw}' pins unknown event '${pinned.raw}'"
                    }
                }
                is TriggerContent.Shop -> {
                    val pinned = content.pinned
                    if (pinned != null && pinned !in catalog.shops) {
                        problems += "TriggerZoneDef '${def.id.raw}' pins unknown shop '${pinned.raw}'"
                    }
                }
                TriggerContent.Rest, is TriggerContent.Upgrade, is TriggerContent.Forge -> Unit
            }
        }

        // docs/60-overworld-exploration.md structural sanity (every authored tile must actually be
        // on the map, the party needs somewhere to stand) plus docs/61's triggerZone references and
        // the "exactly one Boss-tier tile per map" rule, now resolved through each zone's
        // TriggerZoneDef instead of a bare `kind` field — aggregated across every zone on the map,
        // not just within one, since two different zones (or the same TriggerZoneDef painted onto
        // two zones) could each carry Boss-tier tiles.
        for (map in catalog.overworldMaps.values) {
            fun inBounds(pos: GridPos) = pos.col in 0 until map.width && pos.row in 0 until map.height
            if (!inBounds(map.partyStart)) {
                problems += "Overworld map '${map.id.raw}' has partyStart ${map.partyStart} outside its ${map.width}x${map.height} bounds"
            }
            var bossTiles = 0
            for (zone in map.markerZones) {
                val def = catalog.triggerZones[zone.triggerZone]
                if (def == null) {
                    problems += "Overworld map '${map.id.raw}' has a marker zone referencing unknown trigger zone '${zone.triggerZone.raw}'"
                }
                for (tile in zone.tiles) {
                    if (!inBounds(tile)) {
                        problems += "Overworld map '${map.id.raw}' has a marker zone tile $tile outside its ${map.width}x${map.height} bounds"
                    }
                }
                val content = def?.content
                if (content is TriggerContent.Encounter && content.tier == EncounterTier.Boss) {
                    bossTiles += zone.tiles.size
                }
            }
            if (bossTiles > 1) {
                problems += "Overworld map '${map.id.raw}' has $bossTiles Boss-tier tiles — there is only ever one boss, author a single tile"
            }
            for (pos in map.tileTextures.keys) {
                if (!inBounds(pos)) {
                    problems += "Overworld map '${map.id.raw}' has a tileTextures entry at $pos outside its ${map.width}x${map.height} bounds"
                }
            }
        }
        for ((act, mapId) in catalog.actOverworldMaps) {
            if (mapId !in catalog.overworldMaps) {
                problems += "actOverworldMaps act $act references unknown overworld map '${mapId.raw}'"
            }
        }

        // docs/59-action-upgrades.md: an authored upgrade pointed at an unknown action is a dangling
        // reference like any other; one whose patches could never legally apply (per that patch's own
        // `appliesTo`) is exactly the kind of silent-content-bug this validator exists to catch —
        // "upgrade X" that quietly does nothing the moment a player picks it.
        for (upgrade in catalog.actionUpgrades.values) {
            val action = catalog.actions[upgrade.actionId]
            if (action == null) {
                problems += "Action upgrade '${upgrade.id.raw}' references unknown action '${upgrade.actionId.raw}'"
                continue
            }
            for (patch in upgrade.patches) {
                if (!patch.appliesTo(action)) {
                    problems += "Action upgrade '${upgrade.id.raw}' has a patch that can never apply to '${upgrade.actionId.raw}'"
                }
            }
            // docs/65: a replacement lesson points at a real action and carries no patches (it would be ignored).
            val replacement = upgrade.replaceWith
            if (replacement != null) {
                if (replacement !in catalog.actions) problems += "Action upgrade '${upgrade.id.raw}' replaces with unknown action '${replacement.raw}'"
                if (upgrade.patches.isNotEmpty()) problems += "Action upgrade '${upgrade.id.raw}' sets both patches and replaceWith; patches would be ignored"
            } else if (upgrade.patches.isEmpty()) {
                problems += "Action upgrade '${upgrade.id.raw}' has neither patches nor replaceWith, so it does nothing"
            }
            // A lesson reaches an item through a feature's granted actions; an action nobody grants or lists is unreachable.
            if (catalog.features.values.none { upgrade.actionId in it.grantsActions } && catalog.archetypes.values.none { upgrade.actionId in it.actions }) {
                problems += "Action upgrade '${upgrade.id.raw}' targets '${upgrade.actionId.raw}', which no feature grants and no archetype lists, so it can never be learned"
            }
        }

        // docs/65: Forge pool entries must reference real features and sensible slots.
        for (affix in catalog.itemUpgrades.values) {
            val feature = affix.grantsFeature
            if (feature != null && feature !in catalog.features) problems += "Item upgrade '${affix.id.raw}' grants unknown feature '${feature.raw}'"
            if (affix.modifiers.isEmpty() && affix.damageSteps.isEmpty() && affix.healSteps.isEmpty() && feature == null) {
                problems += "Item upgrade '${affix.id.raw}' changes nothing (no modifiers, steps or feature)"
            }
        }

        for (feature in catalog.features.values) {
            for (actionId in feature.grantsActions) {
                if (actionId !in catalog.actions) {
                    problems += "Feature '${feature.id.raw}' grants unknown action '${actionId.raw}'"
                }
            }
        }

        // docs/16-art-direction.md: "a zone with fewer tiles than needed is a content validation
        // error, caught at load time" — the encounter names WHAT spawns and HOW MANY per role, the
        // map's own spawn zones say WHERE; if the zone can't fit what the encounter asks for,
        // startEncounter would have nowhere to put them.
        for (encounter in catalog.encounters.values) {
            val map = catalog.maps[encounter.mapId]
            if (map == null) {
                problems += "Encounter '${encounter.id.raw}' references unknown map '${encounter.mapId.raw}'"
                continue
            }
            for (spawn in encounter.enemies) {
                if (spawn.archetype !in catalog.archetypes) {
                    problems += "Encounter '${encounter.id.raw}' references unknown archetype '${spawn.archetype.raw}'"
                }
            }
            for (lootSpawn in encounter.lootSpawns) {
                if (lootSpawn.loot !in catalog.loot) {
                    problems += "Encounter '${encounter.id.raw}' references unknown loot container '${lootSpawn.loot.raw}'"
                }
            }
            // docs/37-lootable-containers.md: enemies and loot spawns both pop from the same
            // per-role pooled tile lists, so both feed the same needed-vs-available check.
            val neededByRole = (encounter.enemies.map { it.role to it.count } + encounter.lootSpawns.map { it.role to it.count })
                .groupBy({ it.first }, { it.second }).mapValues { (_, counts) -> counts.sum() }
            for ((role, needed) in neededByRole) {
                val available = map.spawns.filter { it.role == role }.sumOf { it.tiles.size }
                if (available < needed) {
                    problems += "Encounter '${encounter.id.raw}' needs $needed $role spawn tile(s) on map '${map.id.raw}' but only $available are available"
                }
            }
        }

        for (shop in catalog.shops.values) {
            for (entry in shop.stock) {
                if (entry.item !in catalog.items) {
                    problems += "Shop '${shop.id.raw}' references unknown item '${entry.item.raw}'"
                }
            }
        }

        for ((i, pool) in catalog.encounterPools.withIndex()) {
            for (id in pool.entries) {
                if (id !in catalog.encounters) problems += "EncounterPool[$i] (act ${pool.act}/${pool.tier}) references unknown encounter '${id.raw}'"
            }
        }
        for ((i, pool) in catalog.eventPools.withIndex()) {
            for (id in pool.entries) {
                if (id !in catalog.events) problems += "EventPool[$i] (act ${pool.act}) references unknown event '${id.raw}'"
            }
        }
        for ((i, pool) in catalog.shopPools.withIndex()) {
            for (id in pool.entries) {
                if (id !in catalog.shops) problems += "ShopPool[$i] (act ${pool.act}) references unknown shop '${id.raw}'"
            }
        }

        for (event in catalog.events.values) {
            if (event.choices.isEmpty() || event.choices.size > 4) {
                problems += "Event '${event.id.raw}' has ${event.choices.size} choices, must be 1..4"
            }
            for ((i, choice) in event.choices.withIndex()) {
                for (effect in choice.effects) {
                    checkRunEffect(effect, "Event '${event.id.raw}' choice $i", catalog, problems)
                }
                for (effect in choice.successEffects) {
                    checkRunEffect(effect, "Event '${event.id.raw}' choice $i (success)", catalog, problems)
                }
                for (effect in choice.failureEffects) {
                    checkRunEffect(effect, "Event '${event.id.raw}' choice $i (failure)", catalog, problems)
                }
            }
        }

        if (problems.isNotEmpty()) throw CatalogValidationException(problems)
    }

    private fun checkRunEffect(effect: RunEffect, owner: String, catalog: Catalog, problems: MutableList<String>) {
        when (effect) {
            is RunEffect.GrantItem ->
                if (effect.item !in catalog.items) problems += "$owner references unknown item '${effect.item.raw}'"
            is RunEffect.LoseItem ->
                if (effect.item !in catalog.items) problems += "$owner references unknown item '${effect.item.raw}'"
            is RunEffect.ForceCombat ->
                if (effect.encounter !in catalog.encounters) problems += "$owner references unknown encounter '${effect.encounter.raw}'"
            is RunEffect.GrantCurrency, is RunEffect.DamageParty, is RunEffect.HealParty -> Unit
        }
    }

    private fun checkEffectTemplate(template: EffectTemplate, owner: String, catalog: Catalog, problems: MutableList<String>) {
        when (template) {
            is EffectTemplate.ApplyStatus ->
                if (template.status !in catalog.statuses) {
                    problems += "$owner references unknown status '${template.status.raw}'"
                }

            is EffectTemplate.RollSave -> {
                template.onSuccess.forEach { checkEffectTemplate(it, "$owner.onSuccess", catalog, problems) }
                template.onFail.forEach { checkEffectTemplate(it, "$owner.onFail", catalog, problems) }
            }

            is EffectTemplate.SpawnEntity ->
                if (template.archetype !in catalog.archetypes) {
                    problems += "$owner references unknown archetype '${template.archetype.raw}'"
                }

            is EffectTemplate.RemoveStatus ->
                if (template.status !in catalog.statuses) {
                    problems += "$owner references unknown status '${template.status.raw}'"
                }

            is EffectTemplate.DealDamage -> {
                val stacksOf = template.stacksOf
                if (stacksOf is StackRef.StatusOn && stacksOf.status !in catalog.statuses) {
                    problems += "$owner references unknown status '${stacksOf.status.raw}' in stacksOf"
                }
            }

            is EffectTemplate.SetHazard -> {
                val hazard = template.hazard
                if (hazard != null && hazard !in catalog.hazards) {
                    problems += "$owner references unknown hazard '${hazard.raw}'"
                }
            }

            is EffectTemplate.RollAttack, is EffectTemplate.Push, is EffectTemplate.Teleport,
            is EffectTemplate.DestroyEntity, is EffectTemplate.Heal, is EffectTemplate.ShowMessage,
            // OpenGate/SetTerrain reference map-local ids (GateId) or literal data (GridPos/TileType) —
            // nothing catalog-wide to check, same bucket as every other no-reference template above.
            is EffectTemplate.OpenGate, is EffectTemplate.SetTerrain,
            -> Unit
        }
    }
}
