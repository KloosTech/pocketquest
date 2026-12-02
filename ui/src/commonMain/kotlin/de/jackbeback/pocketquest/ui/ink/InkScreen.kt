package de.jackbeback.pocketquest.ui.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.kloos.kompound.text.KText

/**
 * Shared chrome for the plain full-screen pages (character creation, Hub, Settings, ...), so they
 * stop being a heading and a stack of left-aligned buttons: safe-area padding, a title with an
 * ornamental rule under it, scrolling content, and a [bottomBar] pinned to the bottom edge for the
 * screen's primary action(s), where a thumb reaches. [trailing] sits opposite the title (a menu,
 * a Back button).
 */
@Composable
fun InkScreen(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxSize().background(PAPER).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            KText(title, textStyle = TextStyle(color = INK, fontSize = 26.sp), modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            KText(subtitle, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
        }
        Spacer(Modifier.height(8.dp))
        OrnamentRule()
        Spacer(Modifier.height(16.dp))
        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
        if (bottomBar != null) {
            Spacer(Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = bottomBar)
        }
    }
}

/** A thin double rule with a small diamond in the middle — the page's one bit of decoration. */
@Composable
fun OrnamentRule(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxWidth().height(10.dp)) {
        val mid = size.width / 2f
        val y = size.height / 2f
        val gap = 10.dp.toPx()
        drawLine(INK, Offset(0f, y), Offset(mid - gap, y), strokeWidth = 1.5.dp.toPx())
        drawLine(INK, Offset(mid + gap, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx())
        drawLine(INK_FAINT, Offset(0f, y + 3.dp.toPx()), Offset(mid - gap, y + 3.dp.toPx()), strokeWidth = 0.75.dp.toPx())
        drawLine(INK_FAINT, Offset(mid + gap, y + 3.dp.toPx()), Offset(size.width, y + 3.dp.toPx()), strokeWidth = 0.75.dp.toPx())
        val d = 5.dp.toPx()
        drawPath(Path().apply { moveTo(mid, y - d); lineTo(mid + d, y); lineTo(mid, y + d); lineTo(mid - d, y); close() }, INK, style = Fill)
    }
}

/** A sheet-coloured card with an ink border: groups related controls on a [InkScreen]. [selected] thickens the border and fills it. */
@Composable
fun InkPanel(modifier: Modifier = Modifier, selected: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth()
            .background(if (selected) PAPER_SHEET else PAPER)
            .border(if (selected) 2.5.dp else 1.5.dp, if (selected) INK else INK_FAINT)
            .padding(14.dp),
        content = content,
    )
}
