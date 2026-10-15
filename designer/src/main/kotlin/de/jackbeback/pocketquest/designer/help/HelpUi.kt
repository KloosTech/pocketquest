package de.jackbeback.pocketquest.designer.help

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import tech.kloos.kompound.text.KText
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkTooltip

/** The tooltip body for [this]: title, text, example, then the not-enforced warning, one per line. */
fun HelpEntry.tooltipText(): String = buildString {
    append(title)
    append("\n").append(text)
    example?.let { append("\n\nExample: ").append(it) }
    notEnforced?.let { append("\n\nNot enforced: ").append(it) }
}

/** Wraps [content] in a hover/long-press tooltip that explains [key]. */
@Composable
fun HelpTip(key: HelpKey, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val entry = LocalHelpStrings.current.entry(key)
    InkTooltip(entry.tooltipText(), modifier, content)
}

/**
 * A form caption that explains itself on hover. A faint "ⓘ" marks it as explained; controls next to it stay unmarked so
 * dense rows do not fill with icons (Improvements.md E-02).
 */
@Composable
fun HelpLabel(text: String, key: HelpKey, modifier: Modifier = Modifier) {
    HelpTip(key, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel(text)
            InkLabel(" ⓘ")
        }
    }
}

/** The closed-select caption for an option: its title, with a warning mark if it does nothing where it is used. */
fun optionCaption(strings: HelpStrings, option: OptionHelp): String {
    val title = strings.entry(option.help).title
    return if (option.warning != null) "$title ⚠" else title
}

/**
 * One row of an explained dropdown: the option's title, its meaning in grey underneath, and — when it would do nothing
 * where it is used — the reason in red. Feed it to `InkSelect(itemContent = …)`.
 */
@Composable
fun OptionRow(option: OptionHelp) {
    val strings = LocalHelpStrings.current
    val entry = strings.entry(option.help)
    Column(modifier = Modifier.widthIn(max = 240.dp)) {
        KText(entry.title, textStyle = TextStyle(color = INK, fontSize = 13.sp))
        KText(entry.text, textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp))
        // A context warning is the more specific of the two, so it wins over the entry's own not-enforced line.
        val problem = option.warning?.let { strings.entry(it).text } ?: entry.notEnforced
        problem?.let { KText("⚠ $it", textStyle = TextStyle(color = DANGER, fontSize = 11.sp)) }
    }
}
