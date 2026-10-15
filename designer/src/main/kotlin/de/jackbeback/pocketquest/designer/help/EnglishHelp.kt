package de.jackbeback.pocketquest.designer.help

import de.jackbeback.pocketquest.designer.help.HelpKey.*

/**
 * English wording. Every claim here was checked against the engine (`CanPerform.kt`, `Perform.kt`, `Handlers.kt`,
 * `EffectTemplateInstantiate.kt`, `Triggers.kt`); where a field is stored but not acted on, it says so in `notEnforced`.
 * Re-check the matching code when you change behaviour, and fix the line in the same commit (AGENTS.md).
 */
object EnglishHelp : HelpStrings {
    override val locale = "en"

    override fun entryOrNull(key: HelpKey): HelpEntry? = entries[key]

    private val entries: Map<HelpKey, HelpEntry> = mapOf(
        CostAction to HelpEntry(
            "Action slot",
            "Which per-turn allowance this action uses. Each slot is its own gate, not a price: Quick is not a cheaper Main.",
        ),
        CostMain to HelpEntry(
            "Main",
            "An ordinary action on your turn. It is paid for with AP; there is no separate once-per-turn Main flag.",
        ),
        CostQuick to HelpEntry(
            "Quick",
            "A bonus action: usable once per turn, in addition to your AP-paid actions. Refused if a Quick action was already used this turn.",
            example = "Second Wind, Dash-style boosts.",
        ),
        CostReaction to HelpEntry(
            "Reaction",
            "Used outside your turn in response to something (set the Reaction trigger). Costs mana, not AP. Once until the owner's next turn.",
        ),
        CostFree to HelpEntry(
            "Free",
            "Can be used at any time, not only on the owner's turn, and costs no slot.",
        ),
        CostMovement to HelpEntry(
            "Movement",
            "Spends tiles of the entity's per-turn movement budget instead of AP. A path-targeted move is priced by the real route length (terrain included), not by the number entered here.",
        ),
        CostAp to HelpEntry(
            "AP",
            "Action points taken from the entity's shared pool for this turn. Ignored for Movement actions, which spend tiles instead.",
            example = "2 = affordable only while at least 2 AP are left.",
        ),
        CostMana to HelpEntry(
            "Mana",
            "Taken from the per-encounter mana pool. The action is refused if there is not enough.",
        ),
        CostCharges to HelpEntry(
            "Charges (item)",
            "An item that is meant to be used up by this action.",
            notEnforced = "Content validation checks the item exists, but nothing consumes it or refuses the action when it is missing.",
        ),
        CostHp to HelpEntry(
            "HP cost",
            "Health the user is meant to lose when casting.",
            notEnforced = "The value is stored, but no code takes the health or checks it. Model it with a DealDamage on the Caster instead.",
        ),

        RefCasterAction to HelpEntry("Caster", "The unit using this action."),
        RefCasterStatus to HelpEntry(
            "Caster",
            "The unit that applied this status. If nobody did (it came from terrain or a trigger), the bearer itself. On the Death hook, the dying unit.",
        ),
        RefCasterHazard to HelpEntry(
            "Caster",
            "Whoever ignited this tile (a spell's caster). A hazard painted on the map has no igniter, so it is the unit standing on the tile.",
        ),
        RefCasterTrigger to HelpEntry("Caster", "The party member who stepped on the trigger cell."),
        RefEachTargetAction to HelpEntry(
            "Each target",
            "Every unit the action hits. The effect runs once per unit, in a fixed order, so results are repeatable from a seed.",
            example = "A fireball's damage runs once for each unit in the blast.",
        ),
        RefEachTargetStatus to HelpEntry("Each target", "The unit carrying the status (the bearer). Always exactly one unit."),
        RefEachTargetHazard to HelpEntry("Each target", "The unit that just entered, left, or is standing on the tile. Always exactly one unit."),
        RefEachTargetTrigger to HelpEntry("Each target", "Every living party member, not only the one who stepped on the cell."),
        RefSlot to HelpEntry(
            "Slot",
            "A named placeholder filled in by the game when the action is used.",
            notEnforced = "Nothing in the game fills slots yet, so this resolves to nobody and the effect does nothing. Use Caster or Each target.",
        ),
        RefAdjacentEnemies to HelpEntry(
            "Adjacent enemies",
            "Every living enemy of the Caster in the 8 tiles around them (diagonals count), except the Caster. Independent of the action's targets.",
            example = "Bleed spreading to neighbours when its bearer dies.",
        ),
        StackTicking to HelpEntry(
            "Ticking status",
            "The stack count of the status whose hook is running right now.",
            example = "Bleed: 2 per stack means 3 stacks deal 6.",
        ),
        StackStatusOn to HelpEntry(
            "Status on a unit",
            "The current stack count of a chosen status on a chosen unit, read when the action is used. Works anywhere.",
            example = "Shield Bash scaling with the Caster's Guard stacks.",
        ),

        WarnSlotNeverFilled to HelpEntry("Does nothing", "Slots are never filled by the game, so this picks nobody."),
        WarnTickingOutsideStatus to HelpEntry(
            "Does nothing here",
            "Only a status's own tick provides stacks. In an action, hazard or trigger the count is 0, so \"per stack\" adds nothing. Pick \"Status on a unit\" instead.",
        ),

        FxDealDamage to HelpEntry("Deal damage", "Fixed damage of a type, optionally plus an amount per status stack. No attack roll, no save."),
        FxApplyStatus to HelpEntry("Apply status", "Puts stacks of a status on the target for a duration. Optional Caster records who applied it (taunt and wards read that)."),
        FxRemoveStatus to HelpEntry("Remove status", "Takes a status off the target completely."),
        FxRollAttack to HelpEntry("Roll attack", "d20 + ability modifier + bonus against the target's armour class; on a hit rolls the damage dice. Hits > 1 makes independent attacks."),
        FxRollSave to HelpEntry("Roll save", "The target rolls d20 + ability against a DC. The Success list runs if they pass, the Fail list if they do not."),
        FxPush to HelpEntry("Push", "Moves the target away from a point, up to a distance, stopping at walls and units. \"On wall hit\" runs if it was stopped early."),
        FxTeleport to HelpEntry("Teleport", "Moves a unit to the action's aimed point, or to the last free tile along a line (a charge through enemies)."),
        FxSpawnEntity to HelpEntry("Spawn entity", "Creates a unit of an archetype at the action's aimed point."),
        FxDestroyEntity to HelpEntry("Destroy entity", "Removes the target from the battle at once, without damage or death effects."),
        FxHeal to HelpEntry("Heal", "Restores health up to the target's maximum."),
        FxShowMessage to HelpEntry("Show message", "Displays text to the player. Nothing else happens."),
        FxOpenGate to HelpEntry("Open gate", "Opens a gate on the map. One-way: there is no effect that closes it again."),
        FxSetTerrain to HelpEntry("Set terrain", "Changes a map cell to a different tile type at a fixed position."),
        FxSetHazard to HelpEntry("Set hazard", "Puts a hazard on the tile the action was aimed at, for a duration. Leave the hazard empty to clear whatever is there."),

        GroupStart to HelpEntry("Start", "Where the list begins. The first effect connects here."),
        GroupDamage to HelpEntry("Damage", "Hurts or removes a unit: Deal damage, Roll attack, Destroy entity."),
        GroupHeal to HelpEntry("Heal and cleanse", "Restores health or takes a status off: Heal, Remove status."),
        GroupStatus to HelpEntry("Status", "Puts a status on a unit."),
        GroupMovement to HelpEntry("Movement", "Moves a unit: Push, Teleport."),
        GroupBranch to HelpEntry("Branch", "Rolls a save and continues down the Success or the Fail path."),
        GroupWorld to HelpEntry("World", "Changes the map: terrain, hazards, gates."),
        GroupSummon to HelpEntry("Summon", "Creates a unit."),
        GroupMessage to HelpEntry("Message", "Shows text to the player and changes nothing else."),
        PortCast to HelpEntry("Cast", "The start of the list. Connect the first effect here."),
        PortThen to HelpEntry("Then", "The next effect runs after this one has finished, on the same targets."),
        PortSuccess to HelpEntry("Success", "Effects that run for each target that passes the save."),
        PortFail to HelpEntry("Fail", "Effects that run for each target that fails the save."),
        PortWallHit to HelpEntry(
            "Wall hit",
            "Effects that run if the push is stopped early by a wall or another unit. \"Each target\" there is the unit that was pushed.",
        ),
        LegendWires to HelpEntry(
            "Wires",
            "A wire means \"then\": the effect on the right runs after the one on the left. It never carries data. One wire out of each port, and none merge.",
        ),
    )
}
