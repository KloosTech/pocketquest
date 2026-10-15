package de.jackbeback.pocketquest.designer.help

import androidx.compose.runtime.compositionLocalOf
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.StackRef

/**
 * Where an effect list runs. The engine fills `Ref.Caster`/`Ref.EachTarget` differently in each (verified against
 * `Handlers.kt` `statusTickEffects`/`hazardTickEffects`, `Triggers.kt` `fireTriggerIfAny` and `Perform.kt`), so the
 * pickers explain themselves per context and flag options that do nothing there (Improvements.md E-03).
 */
enum class RefContext { Action, StatusHook, Hazard, MapTrigger }

/**
 * Set once by [de.jackbeback.pocketquest.designer.graph.EffectListEditor]; a composition local rather than a parameter
 * so the nested `RollSave`/`Push` lists, the graph inspector and the full-window editor all inherit it without every
 * signature in between growing an argument.
 */
val LocalRefContext = compositionLocalOf { RefContext.Action }

/** What a picker shows for one option in one context: its [help] wording and, if it would do nothing, a [warning]. */
data class OptionHelp(val help: HelpKey, val warning: HelpKey? = null)

fun refOptionHelp(ref: Ref, context: RefContext): OptionHelp = when (ref) {
    is Ref.Caster -> OptionHelp(
        when (context) {
            RefContext.Action -> HelpKey.RefCasterAction
            RefContext.StatusHook -> HelpKey.RefCasterStatus
            RefContext.Hazard -> HelpKey.RefCasterHazard
            RefContext.MapTrigger -> HelpKey.RefCasterTrigger
        },
    )
    is Ref.EachTarget -> OptionHelp(
        when (context) {
            RefContext.Action -> HelpKey.RefEachTargetAction
            RefContext.StatusHook -> HelpKey.RefEachTargetStatus
            RefContext.Hazard -> HelpKey.RefEachTargetHazard
            RefContext.MapTrigger -> HelpKey.RefEachTargetTrigger
        },
    )
    // Nothing in the engine ever fills an entity slot (only STATUS_STACKS_SLOT, an int, is produced), so Slot resolves to
    // nobody in every context. Flagged everywhere until a producer exists.
    is Ref.Slot -> OptionHelp(HelpKey.RefSlot, warning = HelpKey.WarnSlotNeverFilled)
    is Ref.AdjacentEnemies -> OptionHelp(HelpKey.RefAdjacentEnemies)
}

fun stackOptionHelp(stack: StackRef, context: RefContext): OptionHelp = when (stack) {
    // Only a status's own tick supplies the stack count; anywhere else the multiplier reads 0 and `perStack` does nothing.
    is StackRef.TickingStatus -> OptionHelp(
        HelpKey.StackTicking,
        warning = if (context == RefContext.StatusHook) null else HelpKey.WarnTickingOutsideStatus,
    )
    is StackRef.StatusOn -> OptionHelp(HelpKey.StackStatusOn)
}
