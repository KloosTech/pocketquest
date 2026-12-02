package de.jackbeback.pocketquest.designer.help

/**
 * Every piece of designer help, by stable name. The wording lives in [EnglishHelp] (and any other [HelpStrings]); a test
 * fails if a key has no English entry, so adding a key here is a compile-time-visible promise to explain it.
 */
enum class HelpKey {
    // --- Action cost (ActionDef.cost) ---
    CostAction, CostMain, CostQuick, CostReaction, CostFree, CostMovement,
    CostAp, CostMana, CostCharges, CostHp,

    // --- Action editor fields ---
    ActName, ActDescription, ActProjectile, ActEffects, ActReactionTrigger, ActTargetingPreview, ActPreview,

    // --- Encounter editor fields ---
    EnName, EnMap, EnEnemies, EnRole, EnScaling, EnScalePartySize, EnScaleAct, EnGold, EnLootSpawns,

    // --- Feature editor fields ---
    FtName, FtGrantsActions, FtModifiers,

    // --- Action upgrade editor fields ---
    AuName, AuAction, AuDescription, AuPatches, AuTest,
    PatchIncreaseDamage, PatchReduceCost, PatchIncreaseRange, PatchIncreaseTargets, PatchWidenArea, PatchIncreasePush,
    PatchAppendStatus, PatchIncreaseHits,
    AuReplaceWith,

    // --- Item upgrade (Forge affix) editor fields + Forge/Teacher tile settings (docs/65) ---
    IuName, IuDescription, IuValidSlots, IuModifiers, IuGrantsFeature,
    TcTitle, TcFlavor, TcScene, TcOptionCount, TcRepeatable, TcLessonCost, TcMaxLessons, TcAllowReplace,
    FgEnchantBaseCost, FgEnchantCostPerLevel, FgAffixCost, FgMaxEnchant, FgMaxAffixes,

    // --- Item editor fields ---
    ItName, ItIcon, ItDescription, ItBasePrice, ItGrantsFeature, ItTwoHanded, ItValidSlots, ItModifiers, ItUseEffects,

    // --- Hazard editor fields ---
    HzName, HzDescription, HzTint, HzOnEnter, HzOnLeave, HzOnTurnStart, HzOnTurnEnd,

    // --- Archetype editor fields ---
    ArName, ArPlayerCharacter, ArDescription, ArActions, ArSprite, ArAbilities, AbStr, AbDex, AbCon, AbInt, AbWis, AbCha,
    ArCombatStats, ArMaxHp, ArAc, ArSpeed, ArMaxAp, ArMaxMana, ArInnate, ArAiProfile,

    // --- Status editor fields ---
    StBeneficial,
    StName, StIcon, StDescription, StStackPolicy, StPolicyRefresh, StPolicyAddStacks, StPolicyKeepStrongest, StPolicyIndependent,
    StDecay, StModifiers, StOnTurnStart, StOnMoved, StOnDeath, StOnHit,

    // --- Targeting ---
    TgtHeader, TgtMode, TgtModeSelf, TgtModeSingle, TgtModePoint, TgtModeDirection, TgtModePath,
    TgtRange, TgtShape, TgtLoS, TgtMaxTargets, TgtMinRange,
    TgtFaction, TgtAlive, TgtExcludeSelf, TgtHasStatus,

    // --- "Who" pickers (Ref / StackRef), wording depends on where the effect list lives, see RefContext ---
    RefCasterAction, RefCasterStatus, RefCasterHazard, RefCasterTrigger,
    RefEachTargetAction, RefEachTargetStatus, RefEachTargetHazard, RefEachTargetTrigger,
    RefSlot, RefAdjacentEnemies,
    StackTicking, StackStatusOn,

    // --- Warnings the pickers show when an option does nothing where it is used ---
    WarnSlotNeverFilled, WarnTickingOutsideStatus,

    // --- Effect kinds (EffectTemplate) ---
    FxDealDamage, FxApplyStatus, FxRemoveStatus, FxRollAttack, FxRollSave, FxPush, FxTeleport, FxSpawnEntity,
    FxDestroyEntity, FxHeal, FxShowMessage, FxOpenGate, FxSetTerrain, FxSetHazard,

    // --- Effect graph: header colour groups, ports and the legend ---
    GroupStart, GroupDamage, GroupHeal, GroupStatus, GroupMovement, GroupBranch, GroupWorld, GroupSummon, GroupMessage,
    PortCast, PortThen, PortSuccess, PortFail, PortWallHit, LegendWires,
}
