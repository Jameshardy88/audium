package app.homeplay.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.homeplay.R

/*
 * Audium's own colours: Black, White and Acid Lime, used roughly in golden-ratio proportions
 * (about 62% black, 24% white, 14% lime). Lime is the accent. Artwork colours are separate.
 */
val Ink = Color(0xFF0F1014)
val Paper = Color(0xFFF2F2F0)
val Lime = Color(0xFFB8F01E)
/** Lime stepped towards black by the golden ratio, for a second accent shade. */
val LimeDeep = Color(0xFF779918)
/** White stepped towards black by the golden ratio, for secondary text. */
val PaperDim = Color(0xFF9C9D9A)

val Accent = Lime
/** Lime is too pale to read as text on white, so light mode uses a deeper shade for text. */
private val AccentLight = Color(0xFF5F7A0F)

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
    Font(R.font.inter_800, FontWeight.ExtraBold),
)

private fun style(size: Int, weight: FontWeight, spacing: Double = 0.0, line: Int = (size * 1.3).toInt()) =
    TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.em)

private val AppTypography = Typography(
    displaySmall = style(34, FontWeight.ExtraBold, -0.025, 40),   // large screen titles
    headlineMedium = style(28, FontWeight.Bold, -0.02),
    headlineSmall = style(24, FontWeight.Bold, -0.02),
    titleLarge = style(21, FontWeight.Bold, -0.015),                // shelf headings
    titleMedium = style(17, FontWeight.SemiBold, -0.01),
    titleSmall = style(15, FontWeight.SemiBold, -0.005),
    bodyLarge = style(17, FontWeight.Normal, -0.01),
    bodyMedium = style(15, FontWeight.Normal, -0.005),
    bodySmall = style(13, FontWeight.Normal),
    labelLarge = style(15, FontWeight.SemiBold),
    labelMedium = style(12, FontWeight.Medium),
    labelSmall = style(11, FontWeight.Medium),
)

private val Dark = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    secondary = Accent,
    onSecondary = Ink,
    background = Ink,
    onBackground = Paper,
    surface = Ink,
    onSurface = Paper,
    surfaceVariant = Color(0xFF1C1D22),
    onSurfaceVariant = PaperDim,
    surfaceContainer = Color(0xFF17181C),
    surfaceContainerHigh = Color(0xFF1E1F24),
    surfaceContainerHighest = Color(0xFF292A30),
    surfaceContainerLow = Color(0xFF131418),
    outline = Color(0xFF34353B),
    outlineVariant = Color(0xFF222328),
)

private val Light = lightColorScheme(
    primary = AccentLight,
    onPrimary = Paper,
    secondary = AccentLight,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF2F2F7),
    onSurfaceVariant = Color(0xFF6E6E73),
    surfaceContainer = Color(0xFFF5F5F8),
    surfaceContainerHigh = Color(0xFFEDEDF2),
    surfaceContainerHighest = Color(0xFFE5E5EA),
    surfaceContainerLow = Color(0xFFF9F9FB),
    outline = Color(0xFFD1D1D6),
    outlineVariant = Color(0xFFE5E5EA),
)

@Composable
fun HomeplayTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) Dark else Light
    MaterialTheme(colorScheme = scheme, typography = AppTypography) {
        // Text drawn outside a Surface should still use the light-on-dark (or dark-on-light) colour.
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
    }
}
