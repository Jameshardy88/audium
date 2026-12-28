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

val Accent = Color(0xFFFF375F)
private val AccentLight = Color(0xFFFF2D55)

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
    onPrimary = Color.White,
    secondary = Accent,
    background = Color(0xFF0B0B0D),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF0B0B0D),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF1C1C1F),
    onSurfaceVariant = Color(0xFF98989F),
    surfaceContainer = Color(0xFF161618),
    surfaceContainerHigh = Color(0xFF1F1F22),
    surfaceContainerHighest = Color(0xFF2A2A2E),
    surfaceContainerLow = Color(0xFF121214),
    outline = Color(0xFF3A3A3E),
    outlineVariant = Color(0xFF26262A),
)

private val Light = lightColorScheme(
    primary = AccentLight,
    onPrimary = Color.White,
    secondary = AccentLight,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111113),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111113),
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
