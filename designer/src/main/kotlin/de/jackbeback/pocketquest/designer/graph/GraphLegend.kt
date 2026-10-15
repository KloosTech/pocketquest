package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpTip
import de.jackbeback.pocketquest.designer.help.LocalHelpStrings
import de.jackbeback.pocketquest.designer.help.entry
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkLabel
import tech.kloos.kompound.text.KText

/** Test tag of the legend body. */
const val GRAPH_LEGEND_TAG = "graph-legend"

/**
 * What the colours, ports and wires of the effect graph mean (Improvements.md E-04). The swatches are [FxGroup.color], the
 * same function that paints node headers, and the wording is the glossary's, so this cannot drift from the nodes it explains.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphLegend(modifier: Modifier = Modifier) {
    val strings = LocalHelpStrings.current
    Column(modifier.testTag(GRAPH_LEGEND_TAG).border(1.dp, INK_FAINT).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InkLabel("HEADER COLOURS — what the effect does")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FxGroup.entries.forEach { group ->
                HelpTip(group.help) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(group.color()))
                        KText(" " + strings.entry(group.help).title)
                    }
                }
            }
        }
        InkLabel("PORTS — hover a node for its own")
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(PORT_OUT, PORT_NEXT, PORT_SUCCESS, PORT_FAIL, PORT_WALL_HIT).forEach { port ->
                val key = portHelpKey(port) ?: return@forEach
                val e = strings.entry(key)
                KText("${e.title}: ${e.text}")
            }
        }
        KText(strings.entry(HelpKey.LegendWires).text)
    }
}

/** A "Legend" button that shows or hides [GraphLegend] under the row it sits in. */
@Composable
fun GraphLegendButton(shown: Boolean, onToggle: () -> Unit) {
    de.jackbeback.pocketquest.ui.ink.InkButton("Legend", emphasized = shown, onClick = onToggle)
}
