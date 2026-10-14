package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.AbsorbPool
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DamageTag
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.StepCondition
import de.jackbeback.pocketquest.core.model.StepRef
import de.jackbeback.pocketquest.ui.ink.InkButton
import tech.kloos.kompound.dropdown.KDropdown
import tech.kloos.kompound.dropdown.KMultiDropdown
import tech.kloos.kompound.selection.KCheckbox
import tech.kloos.kompound.text.KText
import tech.kloos.kompound.textfield.KNumberField

/*
 * docs/64 phase 3c+: edits ONE DamageStep. Written directly on Kompound components (phase 4's way of working), not through
 * the Ink* facades. Pure parsing helpers are top-level so they can be unit-tested.
 */

/** `""` is `null`; anything else must be a non-negative whole number or this returns `Invalid`. */
internal sealed interface Parsed<out T> {
    data class Ok<T>(val value: T) : Parsed<T>
    data object Invalid : Parsed<Nothing>
}

internal fun parseOptionalInt(text: String): Parsed<Int?> = when {
    text.isBlank() -> Parsed.Ok(null)
    else -> text.toIntOrNull()?.takeIf { it >= 0 }?.let { Parsed.Ok(it) } ?: Parsed.Invalid
}

/** A fraction of damage, 0..1 inclusive. */
internal fun parseFraction(text: String): Parsed<Float> = text.toFloatOrNull()?.takeIf { it in 0f..1f }?.let { Parsed.Ok(it) } ?: Parsed.Invalid

internal fun parseFactor(text: String): Parsed<Float> = text.toFloatOrNull()?.takeIf { it >= 0f }?.let { Parsed.Ok(it) } ?: Parsed.Invalid

internal fun formatNumber(f: Float): String = if (f == f.toLong().toFloat()) f.toLong().toString() else f.toString()

/** Text fields keep what the user typed ("0." on the way to "0.5") and only report a value once it parses; invalid input is marked, never applied. */
@Composable
private fun <T> ParsedField(label: String, value: T, show: (T) -> String, parse: (String) -> Parsed<T>, onValue: (T) -> Unit, resetKey: Any, allowDecimal: Boolean = false, hint: String? = null, modifier: Modifier = Modifier.width(150.dp)) {
    var text by remember(resetKey) { mutableStateOf(show(value)) }
    val parsed = parse(text)
    KNumberField(
        value = text,
        onValueChange = { text = it; (parse(it) as? Parsed.Ok)?.let { ok -> onValue(ok.value) } },
        modifier = modifier,
        allowDecimal = allowDecimal,
        label = label,
        isError = parsed is Parsed.Invalid,
        supportingText = if (parsed is Parsed.Invalid) "Not applied: invalid" else hint,
    )
}

private fun StepRef.kind() = when (this) {
    StepRef.StatusSource -> "Whoever applied the status"
    StepRef.Attacker -> "The attacker"
    is StepRef.Fixed -> "A fixed entity"
}

private val refKinds = listOf("Whoever applied the status", "The attacker", "A fixed entity")

@Composable
private fun RefField(label: String, ref: StepRef, onChange: (StepRef) -> Unit, resetKey: Any) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        KDropdown(
            options = refKinds, selected = ref.kind(), label = label, modifier = Modifier.width(240.dp),
            onSelect = { onChange(when (it) { refKinds[0] -> StepRef.StatusSource; refKinds[1] -> StepRef.Attacker; else -> StepRef.Fixed(EntityId(0)) }) },
        )
        if (ref is StepRef.Fixed) {
            ParsedField("Entity id", ref.id.raw, { it.toString() }, { t -> t.toLongOrNull()?.takeIf { it >= 0 }?.let { Parsed.Ok(it) } ?: Parsed.Invalid }, { onChange(StepRef.Fixed(EntityId(it))) }, resetKey)
        }
    }
}

@Composable
private fun TypeField(label: String, value: DamageType?, onChange: (DamageType?) -> Unit) {
    KDropdown(
        options = listOf<DamageType?>(null) + DamageType.entries, selected = value, onSelect = onChange,
        optionLabel = { it?.name ?: "(any)" }, label = label, placeholder = "(any)", modifier = Modifier.width(170.dp),
    )
}

@Composable
private fun ConditionFields(c: StepCondition, onChange: (StepCondition) -> Unit, resetKey: Any) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            ParsedField("Within tiles of the other", c.refWithinTiles, { it?.toString().orEmpty() }, ::parseOptionalInt, { onChange(c.copy(refWithinTiles = it)) }, resetKey, hint = "blank = any distance", modifier = Modifier.width(200.dp))
            ParsedField("Max per round", c.maxPerRound, { it?.toString().orEmpty() }, ::parseOptionalInt, { onChange(c.copy(maxPerRound = it)) }, resetKey, hint = "not enforced by the engine yet", modifier = Modifier.width(200.dp))
        }
        KCheckbox(c.refMustBeHealthy, { onChange(c.copy(refMustBeHealthy = it)) }, label = { KText("The other must still be standing") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KMultiDropdown(DamageTag.entries, c.requiresTags, { onChange(c.copy(requiresTags = it)) }, optionLabel = { it.name }, label = "Only vs tags", placeholder = "any", modifier = Modifier.width(220.dp))
            KMultiDropdown(DamageTag.entries, c.excludesTags, { onChange(c.copy(excludesTags = it)) }, optionLabel = { it.name }, label = "Never vs tags", placeholder = "none", modifier = Modifier.width(220.dp))
        }
    }
}

/**
 * [resetKey] identifies WHICH step is being edited (owner + index): text fields restart from the model when it changes, but
 * not on every keystroke's own write-back. [onMove] is -1 / +1; the buttons are hidden when it is null.
 */
@Composable
fun DamageStepEditor(step: DamageStep, resetKey: Any, onChange: (DamageStep) -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier, onMove: ((Int) -> Unit)? = null) {
    val typeNames = remember { allDefaultSteps().map { it.title() } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KDropdown(
                options = typeNames, selected = step.title(), label = "Step type", modifier = Modifier.width(200.dp),
                onSelect = { name -> if (name != step.title()) onChange(allDefaultSteps().first { it.title() == name }) },
            )
            if (onMove != null) {
                InkButton("Earlier", onClick = { onMove(-1) })
                InkButton("Later", onClick = { onMove(1) })
            }
            InkButton("Remove step", onClick = onRemove)
        }
        KText("Runs in lane ${step.lane().title}. ${step.lane().blurb}")
        when (step) {
            is DamageStep.Retarget -> {
                RefField("Redirect to", step.to, { onChange(step.copy(to = it)) }, resetKey)
                ConditionFields(step.condition, { onChange(step.copy(condition = it)) }, resetKey)
            }
            is DamageStep.Split -> {
                RefField("Send a share to", step.to, { onChange(step.copy(to = it)) }, resetKey)
                ParsedField("Share (0 to 1)", step.fraction, ::formatNumber, ::parseFraction, { onChange(step.copy(fraction = it)) }, resetKey, allowDecimal = true, hint = "the rest stays on the original target")
                ConditionFields(step.condition, { onChange(step.copy(condition = it)) }, resetKey)
            }
            is DamageStep.Prevent -> ConditionFields(step.condition, { onChange(step.copy(condition = it)) }, resetKey)
            is DamageStep.Convert -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeField("From (blank = any)", step.from) { onChange(step.copy(from = it)) }
                KDropdown(DamageType.entries, step.to, { onChange(step.copy(to = it)) }, optionLabel = { it.name }, label = "To", modifier = Modifier.width(170.dp))
            }
            is DamageStep.Scale -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                ParsedField("Factor", step.factor, ::formatNumber, ::parseFactor, { onChange(step.copy(factor = it)) }, resetKey, allowDecimal = true, hint = "0.5 = resistance, 2 = vulnerability")
                TypeField("Only for type", step.onlyType) { onChange(step.copy(onlyType = it)) }
            }
            is DamageStep.Reduce -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                ParsedField("Flat amount", step.flat, { it.toString() }, { t -> t.toIntOrNull()?.takeIf { it >= 0 }?.let { Parsed.Ok(it) } ?: Parsed.Invalid }, { onChange(step.copy(flat = it)) }, resetKey)
                TypeField("Only for type", step.onlyType) { onChange(step.copy(onlyType = it)) }
            }
            is DamageStep.Absorb -> KDropdown(listOf(AbsorbPool.TargetTemp), step.pool, { onChange(step.copy(pool = it)) }, optionLabel = { "Temporary HP" }, label = "Pool", modifier = Modifier.width(200.dp))
            is DamageStep.Reflect -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                ParsedField("Share (0 to 1)", step.fraction, ::formatNumber, ::parseFraction, { onChange(step.copy(fraction = it)) }, resetKey, allowDecimal = true)
                TypeField("As type (blank = same)", step.type) { onChange(step.copy(type = it)) }
            }
        }
    }
}
