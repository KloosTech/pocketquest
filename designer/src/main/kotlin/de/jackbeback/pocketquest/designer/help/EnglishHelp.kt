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

        ActName to HelpEntry("Name", "What players see on the action button and in the battle log."),
        ActDescription to HelpEntry(
            "Description",
            "Flavour or tactical advice shown when the action is picked in battle. The mechanical text (damage, statuses, ...) is generated from the effects, so do not repeat it here.",
        ),
        ActProjectile to HelpEntry(
            "Projectile sprite",
            "A sprite that flies from the user to the target when the action resolves. None means no travel animation: the attacker just pulses. Visual only.",
        ),
        ActEffects to HelpEntry(
            "Effects",
            "What happens when the action is used, in order. Each effect runs for the units it names (see the Caster / Each target picker). Use Graph to see the flow, which matters once there are saves and pushes.",
        ),
        ActReactionTrigger to HelpEntry(
            "Reaction trigger",
            "The battle event that offers this action as a reaction. Only used when the cost slot is Reaction: with any other slot it is ignored, and a Reaction with no trigger is never offered.",
        ),

        ActTargetingPreview to HelpEntry(
            "Targeting preview",
            "The area one use covers, drawn the way the battle screen draws it, next to the effects as the player will read them. It updates as you edit.",
        ),
        ActPreview to HelpEntry(
            "Preview",
            "Runs the real battle engine on a throwaway scenario with average dice (no randomness), so the numbers are exactly what the resolver would produce.",
        ),
        EnName to HelpEntry("Name", "What players and the pool lists call this encounter."),
        EnMap to HelpEntry("Map", "The battle map the fight is played on. The map's spawn zones decide where everyone stands; the encounter only says who and how many."),
        EnEnemies to HelpEntry(
            "Enemies",
            "Which archetypes appear, how many of each, and in which spawn zone (role). Each one takes a free tile of that role in the map.",
            notEnforced = "If a zone has fewer free tiles than the count asks for, the extra enemies are silently left out. Check the map has enough tiles of that role.",
        ),
        EnRole to HelpEntry(
            "Spawn role",
            "Which kind of spawn zone on the map the unit is placed in. Enemy, Elite and Boss are just different zones: the role changes where a unit stands, not its stats or faction.",
        ),
        EnScaling to HelpEntry("Scaling", "Extra enemies added on top of the list above, depending on the act and the party size. Whole numbers, no curve."),
        EnScalePartySize to HelpEntry(
            "Extra enemies per party size",
            "Added once for each hero in the party, so 1 with a party of 3 adds 3 enemies. The extras are shared out one at a time across the enemy rows, starting from the first.",
        ),
        EnScaleAct to HelpEntry("Extra enemies per act", "Added once for each act after the first. Act 1 adds none, act 3 adds twice this."),
        EnGold to HelpEntry("Gold reward", "Gold given when the party wins: a random whole number between Min and Max, inclusive. Make them equal for a fixed reward."),
        EnLootSpawns to HelpEntry(
            "Loot spawns",
            "Lootable containers (authored in the Loot tab) placed in the map's loot-rarity zones, the same way enemies are placed in theirs.",
            notEnforced = "Like enemies, containers beyond the free tiles of that zone are silently left out.",
        ),
        FtName to HelpEntry("Name", "What players see where the feature is listed."),
        FtGrantsActions to HelpEntry("Grants actions", "Actions the bearer can use in addition to its archetype's. Today a feature reaches a unit only through an equipped item that grants it (the item's Grants feature field), so only heroes get features; an enemy archetype cannot."),
        FtModifiers to HelpEntry("Modifiers", "Stat changes, resistances and roll bonuses the bearer has while it carries the feature."),
        AuName to HelpEntry("Name", "What the player sees when this upgrade is offered."),
        AuAction to HelpEntry("Action", "The action this bespoke upgrade belongs to. It is only offered to characters who have that action."),
        AuDescription to HelpEntry("Description", "Flavour or a plain-language promise shown with the offer. The numbers are written out automatically from the patches."),
        AuPatches to HelpEntry(
            "Patches",
            "The changes this upgrade makes to the action, applied together once when the run is set up. A patch that makes no sense for the chosen action (a range bonus on a melee attack) is not offered.",
        ),
        AuReplaceWith to HelpEntry("Replaces with", "Leave empty for an enhancement (the patches below). Pick an action to make this a replacement lesson: the item's action becomes that authored variant instead. Enhancements already learned stay if they still fit the variant. An action can be replaced only once."),
        IuName to HelpEntry("Name", "What the player sees when the Forge offers this affix."),
        IuDescription to HelpEntry("Description", "A plain-language promise shown with the offer. The stat numbers are written out automatically."),
        IuValidSlots to HelpEntry("Valid slots", "Only items in these slots are offered this affix. None selected means every slot."),
        IuModifiers to HelpEntry("Modifiers", "Stat changes, resistances and roll bonuses the item gains while it carries this affix."),
        IuGrantsFeature to HelpEntry("Grants feature", "A feature (modifiers plus granted actions) the wearer gains. This is how an affix can give an item a brand new action."),
        TcTitle to HelpEntry("Title", "The heading on the screen when the party reaches this tile."),
        TcFlavor to HelpEntry("Flavor", "One line of scene-setting under the title. Empty uses a default hint."),
        TcScene to HelpEntry("Scene", "The picture shown above the equipment panel: the swordmaster's training ground, the library, or the smithy."),
        TcOptionCount to HelpEntry("Options offered", "How many choices (affixes or lessons) are drawn for the tapped item."),
        TcRepeatable to HelpEntry("Repeatable", "Off: the tile is used up after one purchase, like a campfire. On: the party may come back and buy again."),
        TcLessonCost to HelpEntry("Lesson cost (gold)", "What each lesson costs. 0 makes the Teacher free."),
        TcMaxLessons to HelpEntry("Lessons per action", "The most enhancements plus replacement one item can hold for a single action. Keeps builds specialised."),
        TcAllowReplace to HelpEntry("Allow replacement", "When off, this Teacher only offers enhancements, never swapping an action for its variant."),
        FgEnchantBaseCost to HelpEntry("Enchant base cost", "Gold for the first enchant level on an item."),
        FgEnchantCostPerLevel to HelpEntry("Cost per level", "Added to the price for every level the item already has, so later levels cost more."),
        FgAffixCost to HelpEntry("Affix cost", "Gold for adding one affix."),
        FgMaxEnchant to HelpEntry("Max enchant level", "How far this forge can take one item. Each level adds one point to each stat bonus and one damage to the item's damaging actions."),
        FgMaxAffixes to HelpEntry("Max affixes", "How many affixes one item may carry."),
        AuTest to HelpEntry("Test upgrade event", "Plays the upgrade offer for a chosen character and action so you can see what the player would see."),
        PatchIncreaseDamage to HelpEntry("Increase damage", "Adds a flat amount to every damage effect in the action, including attack damage rolls."),
        PatchReduceCost to HelpEntry("Reduce cost", "Lowers the action's AP cost. Never below 1: a free action could be repeated without limit."),
        PatchIncreaseRange to HelpEntry("Increase range", "Adds tiles to the action's range. Only for ranges counted in tiles, not Melee or Self."),
        PatchIncreaseTargets to HelpEntry("Increase targets", "Raises how many units one use can hit. Not for Single-shape actions, which always hit one."),
        PatchWidenArea to HelpEntry("Widen area", "Makes the area bigger: radius for a Sphere, length for a Cone or Line, the longer side for a Rect. This is the hit area, not how far a pushed unit travels."),
        PatchIncreasePush to HelpEntry("Increase push distance", "Adds tiles to how far a Push effect shoves its target. Only for actions that push."),
        PatchAppendStatus to HelpEntry("Append status on hit", "Adds a status application to the action. Only for actions with an attack roll or a save, and authored here rather than drawn from the general pool because the status has to fit the action's theme."),
        PatchIncreaseHits to HelpEntry("Increase hits", "Adds attacks to a multi-hit Roll attack, each rolled separately."),
        ItName to HelpEntry("Name", "What players see in the inventory, shops and loot."),
        ItIcon to HelpEntry("Icon", "The item's only picture, shown in the loot reveal and the editor. None falls back to a text-only chip."),
        ItDescription to HelpEntry("Description", "Flavour text for the in-game Guide. What the item does is written out automatically from its modifiers."),
        ItBasePrice to HelpEntry(
            "Base price",
            "Gold value of the item. Selling gives half of this, rounded down, even for an item that was looted and never bought. A shop sets its own buy price per listing.",
            example = "45 sells for 22.",
        ),
        ItGrantsFeature to HelpEntry(
            "Grants feature",
            "Equipping the item also gives its wearer a feature: the feature's modifiers, actions and damage steps. Use it to give a weapon its own attack.",
        ),
        ItTwoHanded to HelpEntry("Two-handed", "Occupies both the MainHand and OffHand slots, so it cannot be worn with an off-hand item."),
        ItValidSlots to HelpEntry(
            "Valid slots",
            "The equipment slots this item may go in. Nothing ticked means no restriction at all, so a sword could be put on a ring finger.",
        ),
        ItModifiers to HelpEntry("Modifiers", "Stat changes, resistances and roll bonuses while the item is equipped."),
        ItUseEffects to HelpEntry(
            "Use effects",
            "What happens when the player uses the item from the inventory; one copy is then used up. Empty means the item cannot be used. An item can be both equippable and usable.",
        ),
        HzName to HelpEntry("Name", "What players see where the hazard is described."),
        HzDescription to HelpEntry("Description", "Flavour text."),
        HzTint to HelpEntry("Tint", "The colour the hazard's tiles are painted on the board. Visual only: it changes nothing about how the hazard works. Default is red-orange."),
        HzOnEnter to HelpEntry(
            "On enter",
            "Effects that run each time a unit steps onto a tile with this hazard. Once per tile stepped, so a 3-tile walk through it runs them 3 times. Applies to everyone, heroes and enemies alike.",
        ),
        HzOnLeave to HelpEntry("On leave", "Effects that run each time a unit steps off a tile with this hazard, once per tile stepped. Everyone, heroes and enemies alike."),
        HzOnTurnStart to HelpEntry("On turn start", "Effects that run for whoever is standing on the tile when their turn starts."),
        HzOnTurnEnd to HelpEntry("On turn end", "Effects that run for whoever is standing on the tile when their turn ends."),
        ArName to HelpEntry("Name", "What players see for this character or monster."),
        ArPlayerCharacter to HelpEntry(
            "Player character",
            "Offers this archetype in character creation. Only a creation filter: it can still be placed as a monster in an encounter either way.",
        ),
        ArDescription to HelpEntry("Description", "Flavour text shown as the banner of the Inspect card."),
        ArActions to HelpEntry("Actions", "Everything this unit can do on its turn. Toggle an action to grant it. Features and items can grant more at run time."),
        ArSprite to HelpEntry("Sprite", "The board token. None draws a coloured circle, which is a permanent fallback and not an error."),
        ArAbilities to HelpEntry(
            "Ability scores",
            "Each score gives a modifier of (score - 10) / 2, rounded down: 10 is +0, 14 is +2, 8 is -1. Modifiers only matter where an effect names an ability: attack rolls and saving throws.",
        ),
        AbStr to HelpEntry("Strength", "Modifier added to attack rolls that use Str (the default) and to Str saves, and the DC of Str saves this unit forces."),
        AbDex to HelpEntry(
            "Dexterity",
            "Same, for Dex attacks (finesse, ranged) and Dex saves.",
            notEnforced = "It does not raise armour class or initiative; set Armor class directly.",
        ),
        AbCon to HelpEntry(
            "Constitution",
            "Con saves, the DC of Con saves this unit forces, and concentration checks.",
            notEnforced = "It does not add hit points; set Max HP directly.",
        ),
        AbInt to HelpEntry("Intelligence", "Only used where an attack or save names Int."),
        AbWis to HelpEntry("Wisdom", "Only used where an attack or save names Wis."),
        AbCha to HelpEntry("Charisma", "Only used where an attack or save names Cha."),
        ArCombatStats to HelpEntry("Combat stats", "Base values. Items, features and statuses add to or override them while a unit is in play."),
        ArMaxHp to HelpEntry("Max HP", "Health at the start of a battle. A unit at 0 is downed."),
        ArAc to HelpEntry("Armor class", "An attack roll must reach this number to hit (a natural 20 always hits, a natural 1 always misses)."),
        ArSpeed to HelpEntry("Speed (tiles)", "Tiles of movement available each turn. Refills at the start of the unit's turn."),
        ArMaxAp to HelpEntry("Max AP", "Action points available each turn, refilled at the start of the unit's turn. Actions spend them; see the action's cost."),
        ArMaxMana to HelpEntry("Max mana", "The mana pool for one encounter. It is filled when the encounter starts and not refilled each turn."),
        ArInnate to HelpEntry(
            "Innate modifiers",
            "Stat changes, resistances and roll bonuses this archetype always has, applied before items, features and statuses. The same kind of modifier as on a status, but permanent.",
        ),
        ArAiProfile to HelpEntry("AI profile", "Which behaviour profile drives this unit when the computer controls it. Ignored for player-controlled units. Standard is always available."),

        StBeneficial to HelpEntry(
            "Beneficial",
            "Whether this status helps its bearer. The AI uses it to tell a buff from a debuff, so an enemy applies debuffs to heroes and buffs to allies. Leave it on for buffs and turn it off for curses and damage over time.",
        ),
        StName to HelpEntry("Name", "What players see on the status pip, in tooltips and in the battle log."),
        StIcon to HelpEntry("Icon", "The small sprite drawn above any unit carrying this status. None means the status works but shows no icon."),
        StDescription to HelpEntry(
            "Description",
            "Flavour text for the in-game Guide. What the status mechanically does is written out automatically from its modifiers and hooks.",
        ),
        StStackPolicy to HelpEntry("Stack policy", "What happens when the status is applied to a unit that already has it."),
        StPolicyRefresh to HelpEntry("Refresh", "The new application replaces the old one: stacks go back to 1 (the applied amount is ignored) and the duration restarts."),
        StPolicyAddStacks to HelpEntry("Add stacks", "The applied stacks are added to the existing ones and the duration restarts."),
        StPolicyKeepStrongest to HelpEntry("Keep strongest", "Replaces the old one only if the new application has more stacks. Otherwise nothing happens, and nothing is reported."),
        StPolicyIndependent to HelpEntry("Independent", "Every application is a separate copy with its own stacks and duration, so a unit can carry several at once."),
        StDecay to HelpEntry(
            "Stack decay",
            "Stacks lost at the end of the bearer's own turn, whether or not the status was applied again. 0 means it never decays. At 0 stacks the status is removed.",
            example = "Bleed: 2 per turn, so 5 stacks become 3, then 1, then gone.",
        ),
        StModifiers to HelpEntry("Modifiers", "Changes to the bearer's stats while the status lasts. Applied once per stack, so 3 stacks of +1 armour give +3."),
        StOnTurnStart to HelpEntry(
            "On turn start",
            "Effects that run at the start of the bearer's turn: regeneration, damage over time. The stack count is available as Ticking status.",
        ),
        StOnMoved to HelpEntry("On moved", "Effects that run once for every tile the bearer steps, not once per move action. A 4-tile walk runs them 4 times."),
        StOnDeath to HelpEntry(
            "On death",
            "Effects that run once when the bearer dies. Caster is the dying unit itself, so Adjacent enemies means the neighbours of where it died.",
            example = "Bleed spreading to everyone next to the corpse.",
        ),
        StOnHit to HelpEntry(
            "On hit by attack",
            "Effects that run each time an attack roll lands on the bearer. A miss never runs them, and neither does damage without a roll (a damage-over-time tick, a spell with no attack).",
            example = "Pair with a multi-hit weapon: each landed hit adds a bleed stack.",
        ),

        TgtHeader to HelpEntry("Targeting", "How the action picks where it lands and who it hits. The grid next to it previews the area."),
        TgtMode to HelpEntry("Mode", "What the player aims at."),
        TgtModeSelf to HelpEntry("Self only", "Always the user. Range, line of sight and minimum range are ignored."),
        TgtModeSingle to HelpEntry("Single entity", "Aim at one unit within range. The tile must hold a unit that passes the filter."),
        TgtModePoint to HelpEntry(
            "Point",
            "Aim at any tile within range: a fireball, a summon, a teleport destination. The filter only applies to units the area catches.",
        ),
        TgtModeDirection to HelpEntry("Direction", "Like Point, but meant for Line and Cone shapes, which are drawn from the user toward the aimed tile."),
        TgtModePath to HelpEntry(
            "Path",
            "A move: pick a tile the user can walk to. Reach is the smaller of Range and the movement the user has left, and terrain costs count. Line of sight is ignored.",
        ),
        TgtRange to HelpEntry(
            "Range",
            "How far away the aimed tile may be, in tiles, diagonals counting as one step. Melee is 1, Self is 0.",
        ),
        TgtShape to HelpEntry(
            "Shape",
            "The area hit around the aimed tile: Single, Sphere (radius), Cone (length, angle), Line (length), Rect, or a hand-drawn Pattern. The grid on the right shows it.",
        ),
        TgtLoS to HelpEntry(
            "Requires line of sight",
            "The aimed tile, and each unit hit, must be visible from the user. Walls block it. Ignored for Self only and Path.",
        ),
        TgtMaxTargets to HelpEntry(
            "Max targets",
            "The most units one use can hit. If the area catches more, the ones kept are those with the lowest unit id, not the nearest. A Single shape always hits one.",
        ),
        TgtMinRange to HelpEntry(
            "Min range",
            "The nearest tile that can be aimed at, measured like Range. 0 means no minimum. Use it for a bow that cannot fire point blank.",
            example = "Min range 2 = cannot aim at the 8 tiles around the user.",
        ),
        TgtFaction to HelpEntry("Faction", "Only units of this faction count as targets. Any means every faction."),
        TgtAlive to HelpEntry("Require alive", "Skip downed or dead units. On by default; turn it off for a revive."),
        TgtExcludeSelf to HelpEntry("Exclude self", "The user is never a target, even if the area covers them."),
        TgtHasStatus to HelpEntry("Has status", "Only units that carry this status count as targets."),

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
        FxRollSave to HelpEntry(
            "Roll save",
            "The target rolls d20 + ability modifier against a DC. The Success list runs if they pass, the Fail list if they do not.",
            notEnforced = "The DC you enter is only used when nobody caused the effect (a status ticking on its own). Otherwise the DC is 10 + the caster's modifier in the same ability.",
        ),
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
