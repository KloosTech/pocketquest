package de.jackbeback.pocketquest.ui.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import tech.kloos.kompound.text.KText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.kloos.kompound.buttons.KButton
import tech.kloos.kompound.chip.KChip
import tech.kloos.kompound.selection.KCheckbox
import tech.kloos.kompound.selection.KSwitch
import tech.kloos.kompound.buttons.KButtonVariant
import tech.kloos.kompound.dropdown.KDropdown
import tech.kloos.kompound.text.KText
import tech.kloos.kompound.text.KTextDefaults
import tech.kloos.kompound.textfield.KTextField
import tech.kloos.kompound.tooltip.KTooltip

/**
 * doc16's shared "ink register" widget set, now a thin facade over Kompound (docs/64 phase 1): every
 * signature is unchanged so call sites need no edits, the look comes from [InkKompoundTheme] and these
 * must be called under it. Call sites migrate to `K*` directly screen by screen (docs/64 phase 4); delete
 * a facade only when nothing calls it.
 *
 * Deviations from "just use the Kompound component", each with its reason:
 * - [InkSelect] with an `itemContent` keeps a hand-built dropdown: `KDropdown` has no per-row content
 *   slot (needed for thumbnail rows in the prop picker). Upstream gap — add `itemContent` to `KDropdown`.
 * - [InkStepper] is composed from buttons: Kompound has no stepper. Upstream gap — `KStepper`.
 */
/** [flashColor], when set, overrides the normal emphasized/plain background entirely — a caller-driven transient state (e.g. "flash green after a successful save") rather than a persistent style. */
@Composable
fun InkButton(label: String, modifier: Modifier = Modifier, emphasized: Boolean = false, flashColor: Color? = null, onClick: () -> Unit) {
    KButton(
        onClick = onClick,
        modifier = modifier,
        variant = if (emphasized) KButtonVariant.Filled else KButtonVariant.Outlined,
        style = InkKStyles.button(flashColor),
    ) { KText(label) }
}

@Composable
fun InkTextField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    KTextField(value = value, onValueChange = onValueChange, modifier = modifier, singleLine = singleLine, style = InkKStyles.field)
}

/**
 * Hand-built dropdown, kept ONLY for [InkSelect]'s `itemContent` case (see the deviation note on the file header). Original rationale: no `compose.material` `DropdownMenu`. Scrolls once its option list
 * grows past a few entries (e.g. picking one of 74 props). [itemContent], when given, replaces the
 * plain [label] text for each row in the OPEN list only — the closed button always shows [label] of
 * [selected], since a thumbnail-sized button would be a much bigger layout change than a "make
 * browsing the open list easier" ask calls for. Defaults to null so every existing call site (plain
 * text options) is unaffected.
 */
@Composable
private fun <T> InkSelectCustomRows(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: (@Composable (T) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .border(1.dp, INK_FAINT)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            KText(label(selected), textStyle = TextStyle(color = INK, fontSize = 13.sp))
        }
        if (open) {
            Column(
                modifier = Modifier
                    .border(1.dp, INK)
                    .background(PAPER)
                    .widthIn(max = 260.dp)
                    // A caller's own root Column can be `.verticalScroll()`'d now (the editor
                    // panels' scroll-everything pass) — that ancestor hands this dropdown an
                    // infinite max-height constraint to grow into, and Compose disallows a
                    // scrollable measured under infinite height. `heightIn` caps it to a real
                    // bound regardless of what any ancestor offers, fixing the crash and (as a
                    // side effect) keeping a 74-option dropdown from growing absurdly tall.
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { option ->
                    Box(
                        modifier = Modifier
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onSelect(option)
                                open = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        if (itemContent != null) itemContent(option) else KText(label(option), textStyle = TextStyle(color = INK, fontSize = 13.sp))
                    }
                }
            }
        }
    }
}

@Composable
fun <T> InkSelect(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: (@Composable (T) -> Unit)? = null,
) {
    if (itemContent != null) InkSelectCustomRows(selected, options, label, onSelect, modifier, itemContent)
    // widthIn: KDropdown fills its parent's width; the ink select wrapped its content (and capped its list at 260 dp).
    else KDropdown(options = options, selected = selected, onSelect = onSelect, modifier = Modifier.widthIn(max = 280.dp).then(modifier), optionLabel = label, style = InkKStyles.field)
}

@Composable
fun InkStepper(value: Int, onValueChange: (Int) -> Unit, min: Int = 0, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        InkButton("-", onClick = { if (value > min) onValueChange(value - 1) })
        Box(modifier = Modifier.size(32.dp, 24.dp), contentAlignment = Alignment.Center) {
            KText("$value", textStyle = TextStyle(color = INK, fontSize = 13.sp))
        }
        InkButton("+", onClick = { onValueChange(value + 1) })
    }
}

@Composable
fun InkLabel(text: String, modifier: Modifier = Modifier) {
    KText(text, modifier = modifier, textStyle = KTextDefaults.caption())
}

/** Hover/long-press tooltip. Was desktop-only (`onPointerEvent`); `KTooltip` is common code, so this also works on touch. */
@Composable
fun InkTooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    KTooltip(text = text, modifier = modifier, content = content)
}

/**
 * A pick-many toggle ("filter chip"): selected shows a check. Replaces five hand-built copies (`GuideChip`, `ArchetypeToggle`,
 * `SlotToggle`, `IdToggle`, `ActionToggle`) that all drew the same bordered box with a leading check mark. Keeps their 8 dp
 * trailing gap so existing rows lay out the same.
 */
@Composable
fun InkToggleChip(label: String, selected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    KChip(label = label, onClick = onToggle, modifier = modifier.padding(end = 8.dp), selected = selected)
}

/** A labelled yes/no box ("requires LoS"). Replaces the hand-drawn ☐/☑ text glyph row. */
@Composable
fun InkCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    KCheckbox(checked, onCheckedChange, modifier) { KText(label) }
}

/** A labelled on/off switch (settings). */
@Composable
fun InkSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    KSwitch(checked, onCheckedChange, modifier) { KText(label) }
}
