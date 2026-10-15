package de.jackbeback.pocketquest.designer.help

/**
 * Every piece of designer help, by stable name. The wording lives in [EnglishHelp] (and any other [HelpStrings]); a test
 * fails if a key has no English entry, so adding a key here is a compile-time-visible promise to explain it.
 */
enum class HelpKey {
    // --- Action cost (ActionDef.cost) ---
    CostAction, CostMain, CostQuick, CostReaction, CostFree, CostMovement,
    CostAp, CostMana, CostCharges, CostHp,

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
