package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.SlotKey
import de.jackbeback.pocketquest.designer.help.LocalHelpStrings
import de.jackbeback.pocketquest.designer.help.LocalRefContext
import de.jackbeback.pocketquest.designer.help.OptionRow
import de.jackbeback.pocketquest.designer.help.optionCaption
import de.jackbeback.pocketquest.designer.help.refOptionHelp
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkTextField

/** The options a [Ref] picker offers, in display order. The value is a representative [Ref] (a [Ref.Slot] with a blank key). */
internal val REF_CHOICES: List<Ref> = listOf(Ref.Caster, Ref.EachTarget, Ref.Slot(SlotKey("")), Ref.AdjacentEnemies)

private fun sameKind(a: Ref, b: Ref) = a::class == b::class

/**
 * Every [EffectTemplate][de.jackbeback.pocketquest.core.model.EffectTemplate] field that names
 * "who/what" this effect acts on/with is a [Ref] — one small picker reused everywhere one of those
 * fields appears, rather than re-authoring the same dropdown per effect kind.
 *
 * Each option explains itself for the list it sits in ([LocalRefContext]) and is flagged when it would do nothing
 * there — see [refOptionHelp] (Improvements.md E-03).
 */
@Composable
fun RefPicker(ref: Ref, onChange: (Ref) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalRefContext.current
    val strings = LocalHelpStrings.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        InkSelect(
            selected = REF_CHOICES.first { sameKind(it, ref) },
            options = REF_CHOICES,
            label = { optionCaption(strings, refOptionHelp(if (sameKind(it, ref)) ref else it, context)) },
            onSelect = { choice -> onChange(if (sameKind(choice, ref)) ref else choice) },
            itemContent = { OptionRow(refOptionHelp(it, context)) },
        )
        if (ref is Ref.Slot) {
            InkTextField(
                ref.key.raw,
                onValueChange = { onChange(Ref.Slot(SlotKey(it))) },
                modifier = Modifier.width(120.dp),
            )
        }
    }
}
