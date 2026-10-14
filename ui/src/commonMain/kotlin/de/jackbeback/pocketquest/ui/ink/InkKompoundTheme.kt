package de.jackbeback.pocketquest.ui.ink

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.style.contentPadding
import androidx.compose.foundation.style.selected
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.kloos.kompound.theme.KDensity
import tech.kloos.kompound.theme.KompoundColors
import tech.kloos.kompound.theme.KompoundTheme
import tech.kloos.kompound.theme.KompoundTokens

/**
 * docs/64: themes Kompound to doc16's ink-on-parchment look from the constants in `InkTheme.kt` — the
 * single place the game's Kompound look is defined. Adjust the design here (colours, corner radius, type
 * scale), never at call sites. Gaps in what a theme can express belong upstream in Kompound.
 *
 * Single mode (no dark scheme): the game has one look. [density] is Compact for the designer (dense
 * forms) and Comfortable for the player-facing game (touch targets).
 */
private val inkColorScheme = lightColorScheme(
    primary = INK,
    onPrimary = PAPER,
    primaryContainer = PAPER_SHEET,
    onPrimaryContainer = INK,
    secondary = INK_FAINT,
    onSecondary = PAPER,
    secondaryContainer = PAPER_SHEET,
    onSecondaryContainer = INK,
    tertiary = ACCENT,
    onTertiary = INK,
    tertiaryContainer = PAPER_SHEET,
    onTertiaryContainer = INK,
    background = PAPER,
    onBackground = INK,
    surface = PAPER,
    onSurface = INK,
    surfaceVariant = PAPER_SHEET,
    onSurfaceVariant = INK_FAINT,
    surfaceContainerLowest = PAPER,
    surfaceContainerLow = PAPER,
    surfaceContainer = PAPER_SHEET,
    surfaceContainerHigh = PAPER_SHEET,
    surfaceContainerHighest = PAPER_SHEET,
    outline = INK,
    outlineVariant = INK_FAINT,
    error = DANGER,
    onError = PAPER,
    errorContainer = PAPER_SHEET,
    onErrorContainer = DANGER,
)

/** Hard-cornered like the ink widgets' 1 dp square borders; a hair of rounding only so focus rings do not look clipped. */
private val inkShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(1.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(4.dp),
)

/** The ink widgets used 11-14 sp throughout; Material's defaults (14-16 sp body) would reflow every screen. */
private val inkTypography = Typography(
    displayLarge = TextStyle(fontSize = 32.sp), displayMedium = TextStyle(fontSize = 28.sp), displaySmall = TextStyle(fontSize = 24.sp),
    headlineLarge = TextStyle(fontSize = 22.sp), headlineMedium = TextStyle(fontSize = 20.sp), headlineSmall = TextStyle(fontSize = 18.sp),
    titleLarge = TextStyle(fontSize = 17.sp), titleMedium = TextStyle(fontSize = 15.sp), titleSmall = TextStyle(fontSize = 14.sp),
    bodyLarge = TextStyle(fontSize = 14.sp), bodyMedium = TextStyle(fontSize = 13.sp), bodySmall = TextStyle(fontSize = 11.sp),
    labelLarge = TextStyle(fontSize = 14.sp), labelMedium = TextStyle(fontSize = 12.sp), labelSmall = TextStyle(fontSize = 11.sp),
)

@Composable
fun InkKompoundTheme(density: KDensity = KDensity.Comfortable, content: @Composable () -> Unit) {
    val tokens = remember(density) {
        val base = KompoundTokens.Light
        base.copy(
            colors = base.colors.copy(
                success = OK, onSuccess = PAPER, successContainer = PAPER_SHEET, onSuccessContainer = OK,
                warning = WARNING, onWarning = PAPER, warningContainer = PAPER_SHEET, onWarningContainer = WARNING,
                info = INK_FAINT, onInfo = PAPER, infoContainer = PAPER_SHEET, onInfoContainer = INK,
            ),
            density = density,
        )
    }
    KompoundTheme(colorScheme = inkColorScheme, typography = inkTypography, shapes = inkShapes, tokens = tokens, content = content)
}

/**
 * Per-component style overrides merged over Kompound's defaults by the `Ink*` facades (the one place
 * the ink metrics live). Kompound's defaults are Material-sized (56 dp fields, pill buttons); the ink
 * register is a dense 28-32 dp square-cornered one, so the designer's long forms keep their rhythm.
 * If these grow past a handful of properties, upstream a "dense" preset to Kompound instead.
 */
object InkKStyles {
    /** [flash], when set, replaces the container colour (a caller-driven transient state, see `InkButton`). */
    fun button(flash: androidx.compose.ui.graphics.Color? = null): androidx.compose.foundation.style.Style = androidx.compose.foundation.style.Style {
        shape(RoundedCornerShape(2.dp))
        minHeight(30.dp)
        contentPadding(horizontal = 12.dp, vertical = 4.dp)
        if (flash != null) background(flash)
    }
    /** A dense list row (Kompound's default is 48-56 dp tall, which makes a 20-entry editor sidebar scroll for no reason). */
    val listRow: androidx.compose.foundation.style.Style = androidx.compose.foundation.style.Style {
        minHeight(30.dp)
        contentPadding(horizontal = 8.dp, vertical = 4.dp)
        // Sidebars are PAPER_SHEET; Kompound's selected colour is the same sheet tone there, so the selection must be the lighter paper.
        selected { background(PAPER) }
    }
    val field: androidx.compose.foundation.style.Style = androidx.compose.foundation.style.Style {
        shape(RoundedCornerShape(1.dp))
        minHeight(30.dp)
        contentPadding(horizontal = 8.dp, vertical = 4.dp)
    }
}
