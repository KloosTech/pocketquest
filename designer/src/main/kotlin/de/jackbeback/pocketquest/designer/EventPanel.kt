package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EventChoice
import de.jackbeback.pocketquest.core.model.EventDef
import de.jackbeback.pocketquest.core.model.EventId
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkTextField

/**
 * docs/13-encounters-and-events.md's Events section — "handcrafted text + choices... 1-4 choices,
 * each can help or hurt." Same CRUD-list-on-the-left shape as [ItemPanel]/[EncounterPanel].
 */
@Composable
fun EventPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updateEvent(id: EventId, transform: (EventDef) -> EventDef) {
        val current = catalog.events[id] ?: return
        onCatalogChange(catalog.copy(events = catalog.events + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.events.values.toList(),
        idOf = { it.id },
        labelOf = { it.title },
        title = "EVENTS",
        newButtonLabel = "+ New Event",
        onNew = {
            val id = freshId(catalog.events.size, "event", ::EventId) { it in catalog.events }
            val def = EventDef(id = id, title = "New Event", body = "", choices = listOf(EventChoice(label = "Continue", outcomeText = "")))
            onCatalogChange(catalog.copy(events = catalog.events + (id to def)))
            id
        },
        modifier = modifier,
        noSelectionText = "No event selected.",
    ) { event, selectId ->
        EventEditor(
            event = event,
            catalog = catalog,
            onChange = { updated -> updateEvent(event.id) { updated } },
            onRemove = {
                onCatalogChange(catalog.copy(events = catalog.events - event.id))
                selectId(catalog.events.keys.firstOrNull { it != event.id })
            },
        )
    }
}

@Composable
private fun EventEditor(event: EventDef, catalog: Catalog, onChange: (EventDef) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("TITLE")
            InkButton("Remove Event", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(event.title, onValueChange = { onChange(event.copy(title = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("BODY (flavor text)") }
        InkTextField(event.body, onValueChange = { onChange(event.copy(body = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("CHOICES (1-4, each can help or hurt)") }
        if (event.choices.size !in 1..4) {
            KText("${event.choices.size} choices — must be 1..4", textStyle = TextStyle(color = DANGER, fontSize = 12.sp))
        }
        event.choices.forEachIndexed { index, choice ->
            EventChoiceEditor(
                choice = choice,
                catalog = catalog,
                onChange = { updated -> onChange(event.copy(choices = event.choices.toMutableList().also { it[index] = updated })) },
                onRemove = { onChange(event.copy(choices = event.choices.filterIndexed { i, _ -> i != index })) },
            )
        }
        InkButton(
            "+ Add Choice",
            modifier = Modifier.padding(top = 4.dp),
            onClick = { onChange(event.copy(choices = event.choices + EventChoice(label = "Choice", outcomeText = ""))) },
        )
    }
}

@Composable
private fun EventChoiceEditor(choice: EventChoice, catalog: Catalog, onChange: (EventChoice) -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.padding(top = 12.dp).border(1.dp, INK_FAINT).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("LABEL (the button text)", modifier = Modifier.padding(end = 8.dp))
            InkButton("Remove Choice", onClick = onRemove)
        }
        InkTextField(choice.label, onValueChange = { onChange(choice.copy(label = it)) }, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            KText(if (choice.check != null) "☑" else "☐", textStyle = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.padding(end = 4.dp))
            KText(
                "Ability check (roll to decide success/failure, instead of an unconditional outcome)",
                textStyle = TextStyle(color = INK, fontSize = 12.sp),
                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    onChange(choice.copy(check = if (choice.check != null) null else de.jackbeback.pocketquest.core.model.EventCheck(de.jackbeback.pocketquest.core.model.Ability.Str, 10)))
                },
            )
        }

        val check = choice.check
        if (check == null) {
            Box(modifier = Modifier.padding(top = 8.dp)) { InkLabel("OUTCOME TEXT (shown after picking, before effects apply)") }
            InkTextField(choice.outcomeText, onValueChange = { onChange(choice.copy(outcomeText = it)) }, modifier = Modifier.fillMaxWidth())

            Box(modifier = Modifier.padding(top = 8.dp)) { InkLabel("EFFECTS") }
            RunEffectListEditor(choice.effects, catalog, onChange = { onChange(choice.copy(effects = it)) })
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                InkLabel("ABILITY", modifier = Modifier.padding(end = 8.dp))
                de.jackbeback.pocketquest.ui.ink.InkSelect(
                    check.ability, de.jackbeback.pocketquest.core.model.Ability.entries, { it.name },
                    { onChange(choice.copy(check = check.copy(ability = it))) },
                    modifier = Modifier.padding(end = 16.dp),
                )
                InkLabel("DC", modifier = Modifier.padding(end = 8.dp))
                de.jackbeback.pocketquest.ui.ink.InkStepper(check.dc, min = 0, onValueChange = { onChange(choice.copy(check = check.copy(dc = it))) })
            }

            Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("ON SUCCESS (leave effects empty for \"only ever hurts\")") }
            InkTextField(choice.successText, onValueChange = { onChange(choice.copy(successText = it)) }, modifier = Modifier.fillMaxWidth())
            RunEffectListEditor(choice.successEffects, catalog, onChange = { onChange(choice.copy(successEffects = it)) }, modifier = Modifier.padding(top = 4.dp))

            Box(modifier = Modifier.padding(top = 12.dp)) { InkLabel("ON FAILURE (leave effects empty for \"only ever helps\")") }
            InkTextField(choice.failureText, onValueChange = { onChange(choice.copy(failureText = it)) }, modifier = Modifier.fillMaxWidth())
            RunEffectListEditor(choice.failureEffects, catalog, onChange = { onChange(choice.copy(failureEffects = it)) }, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
