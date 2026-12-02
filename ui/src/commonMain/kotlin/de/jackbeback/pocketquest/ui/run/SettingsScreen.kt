package de.jackbeback.pocketquest.ui.run

import de.jackbeback.pocketquest.ui.ink.InkSwitch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkPanel
import de.jackbeback.pocketquest.ui.ink.InkScreen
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
    var confirmingEnd by remember { mutableStateOf(false) }
    InkScreen(
        title = "Settings",
        bottomBar = { InkButton("Back", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = onBack) },
    ) {
        InkPanel {
            InkLabel("PACING")
            Spacer(Modifier.height(10.dp))
            KText("Animation speed", textStyle = TextStyle(color = INK, fontSize = 15.sp))
            Spacer(Modifier.height(6.dp))
            InkSelect(
                selected = settings.animationSpeed,
                options = ANIMATION_SPEED_OPTIONS,
                label = { "${it}x" },
                onSelect = { onSettingsChanged(settings.copy(animationSpeed = it)) },
            )
            Hint("Scales every animation's duration (walk, pulse, telegraph, dice, projectile). 1x is the original pacing.")
            Spacer(Modifier.height(14.dp))
            SettingsToggleRow("Attack roll animation", settings.attackRollAnimationEnabled) { onSettingsChanged(settings.copy(attackRollAnimationEnabled = it)) }
            Spacer(Modifier.height(8.dp))
            SettingsToggleRow("Save roll animation", settings.saveRollAnimationEnabled) { onSettingsChanged(settings.copy(saveRollAnimationEnabled = it)) }
            Hint("Off skips the dice-tumble display to speed up the turn loop; the roll and its result are unaffected.")
        }
        Spacer(Modifier.height(14.dp))
        InkPanel {
            InkLabel("SAFETY")
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                KText("Enemy turn timeout (seconds)", textStyle = TextStyle(color = INK, fontSize = 15.sp), modifier = Modifier.weight(1f))
                InkStepper(settings.aiTurnTimeoutSeconds, min = 1, onValueChange = { onSettingsChanged(settings.copy(aiTurnTimeoutSeconds = it)) })
            }
            Hint("Failsafe only: force-ends an enemy's turn if it hasn't acted within this long, so a stuck turn can't leave the game unplayable.")
        }
        if (onEndCampaign != null) {
            Spacer(Modifier.height(14.dp))
            InkPanel {
                InkLabel("DANGER ZONE")
                Spacer(Modifier.height(10.dp))
                if (!confirmingEnd) {
                    InkButton("End Campaign", modifier = Modifier.fillMaxWidth(), onClick = { confirmingEnd = true })
                } else {
                    KText("End this campaign? The run is abandoned and cannot be resumed. Its gold and items are lost; your champions return home.", textStyle = TextStyle(color = DANGER, fontSize = 14.sp))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkButton("Yes, end it", modifier = Modifier.weight(1f), emphasized = true, onClick = onEndCampaign)
                        InkButton("Keep playing", modifier = Modifier.weight(1f), onClick = { confirmingEnd = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Spacer(Modifier.height(4.dp))
    KText(text, textStyle = TextStyle(color = INK_FAINT, fontSize = 12.sp))
}

@Composable
private fun SettingsToggleRow(label: String, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    InkSwitch(label, enabled, onToggle, Modifier.fillMaxWidth())
}
