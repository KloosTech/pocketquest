package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.PAPER

/** Presets rather than a continuous slider — matches every other picker in this codebase (`InkSelect`, discrete options). `1f` is Director.kt's original authored pacing, kept as the way back to it. */
private val ANIMATION_SPEED_OPTIONS = listOf(1f, 1.5f, 2f, 3f, 4f)

/**
 * [settings]/[onSettingsChanged] (docs: gameplay-pacing toggles) are the first real thing this
 * screen configures — no persisted-settings mechanism or audio system exists anywhere yet, so
 * [settings] lives only as long as the composition above it (`RunApp`'s own `remember`), reset
 * every app launch. Also doubles as the only way to abandon an active run for testing (restarting
 * a campaign otherwise means force-quitting). [onEndCampaign] is null when reached from
 * `HubScreen` (no active run to end); non-null when reached from the in-run battle-log menu.
 */
@Composable
fun SettingsScreen(
    settings: GameplaySettings = GameplaySettings(),
    onSettingsChanged: (GameplaySettings) -> Unit = {},
    onBack: () -> Unit,
    onEndCampaign: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxSize().background(PAPER).padding(24.dp)) {
        BasicText("Settings", style = TextStyle(color = INK, fontSize = 20.sp))
        Spacer(modifier = Modifier.size(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Animation speed", style = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.padding(end = 12.dp))
            InkSelect(
                selected = settings.animationSpeed,
                options = ANIMATION_SPEED_OPTIONS,
                label = { "${it}x" },
                onSelect = { onSettingsChanged(settings.copy(animationSpeed = it)) },
            )
        }
        Spacer(modifier = Modifier.size(4.dp))
        BasicText("Global — scales every animation's duration (walk, pulse, telegraph, dice tumble, projectile, etc). 1x is the original pacing.", style = TextStyle(color = INK_FAINT, fontSize = 12.sp))
        Spacer(modifier = Modifier.size(20.dp))
        SettingsToggleRow(
            label = "Attack roll animation",
            enabled = settings.attackRollAnimationEnabled,
            onToggle = { onSettingsChanged(settings.copy(attackRollAnimationEnabled = it)) },
        )
        Spacer(modifier = Modifier.size(8.dp))
        SettingsToggleRow(
            label = "Save roll animation",
            enabled = settings.saveRollAnimationEnabled,
            onToggle = { onSettingsChanged(settings.copy(saveRollAnimationEnabled = it)) },
        )
        Spacer(modifier = Modifier.size(4.dp))
        BasicText("Off skips the dice-tumble display to speed up the turn loop — the roll itself and its result are unaffected.", style = TextStyle(color = INK_FAINT, fontSize = 12.sp))
        Spacer(modifier = Modifier.size(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Enemy AI turn timeout (seconds)", style = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.padding(end = 12.dp))
            InkStepper(settings.aiTurnTimeoutSeconds, min = 1, onValueChange = { onSettingsChanged(settings.copy(aiTurnTimeoutSeconds = it)) })
        }
        Spacer(modifier = Modifier.size(4.dp))
        BasicText("Failsafe only — force-ends an enemy's turn if it hasn't acted within this long, so a stuck turn can't leave the game unplayable.", style = TextStyle(color = INK_FAINT, fontSize = 12.sp))
        Spacer(modifier = Modifier.size(16.dp))
        InkButton("Back", onClick = onBack)
        if (onEndCampaign != null) {
            Spacer(modifier = Modifier.size(24.dp))
            InkButton("End Campaign", onClick = onEndCampaign)
        }
    }
}

@Composable
private fun SettingsToggleRow(label: String, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, style = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.padding(end = 12.dp))
        InkButton(if (enabled) "On" else "Off", emphasized = enabled, onClick = { onToggle(!enabled) })
    }
}
