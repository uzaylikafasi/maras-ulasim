package com.uzaylikafasi.marasulasim.ui

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.uzaylikafasi.marasulasim.R

/*
 * 2.0 tasarım sistemi. Vurgu petrol rengi (turuncu/amber yok). Yeşil yalnız canlı veri, mor yalnız tahmin anlamına gelir.
 * Gece teması siyah değil lacivert; harita stiliyle (assets/harita/gece.json) aynı zemin ailesi.
 */
object Ink {
    // Gündüz
    val Bg = Color(0xFFF4F6F8)
    val Surface = Color(0xFFFFFFFF)
    val Surface2 = Color(0xFFF1F4F7)
    val Text = Color(0xFF0E1726)
    val Muted = Color(0xFF5B6576)
    val Line = Color(0xFFE3E7EC)
    val Primary = Color(0xFF0E6A7A)
    val PrimarySoft = Color(0xFFDDF0F2)
    val Live = Color(0xFF0F9F5A)
    val Estimate = Color(0xFF6D5BD0)
    val EstimateSoft = Color(0xFFECE9FB)
    val Danger = Color(0xFFC81E1E)
    // Gece
    val BgN = Color(0xFF0B111C)
    val SurfaceN = Color(0xFF141D2B)
    val Surface2N = Color(0xFF1B2638)
    val TextN = Color(0xFFE8EDF4)
    val MutedN = Color(0xFF93A0B4)
    val LineN = Color(0xFF243146)
    val PrimaryN = Color(0xFF5CC8D4)
    val PrimarySoftN = Color(0xFF123640)
    val LiveN = Color(0xFF3DDC84)
    val EstimateN = Color(0xFFA99BFF)
    val EstimateSoftN = Color(0xFF231F44)
    val DangerN = Color(0xFFFF8A80)
}

internal val lightColors = lightColorScheme(
    primary = Ink.Primary, onPrimary = Color.White, primaryContainer = Ink.PrimarySoft, onPrimaryContainer = Color(0xFF07414B),
    secondary = Ink.Muted, onSecondary = Color.White, secondaryContainer = Ink.Surface2, onSecondaryContainer = Ink.Text,
    tertiary = Ink.Estimate, onTertiary = Color.White, tertiaryContainer = Ink.EstimateSoft, onTertiaryContainer = Color(0xFF2E2470),
    background = Ink.Bg, onBackground = Ink.Text, surface = Ink.Surface, onSurface = Ink.Text,
    surfaceVariant = Ink.Surface2, onSurfaceVariant = Ink.Muted,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Ink.Bg, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Ink.Surface2,
    surfaceDim = Color(0xFFE6EAEE), surfaceBright = Color.White, surfaceTint = Color.Transparent,
    outline = Color(0xFFC9D0D8), outlineVariant = Ink.Line,
    error = Ink.Danger, onError = Color.White, errorContainer = Color(0xFFFDE7E7), onErrorContainer = Color(0xFF6B1010),
    inverseSurface = Color(0xFF1B2638), inverseOnSurface = Ink.TextN, inversePrimary = Ink.PrimaryN,
)

internal val darkColors = darkColorScheme(
    primary = Ink.PrimaryN, onPrimary = Color(0xFF00262C), primaryContainer = Ink.PrimarySoftN, onPrimaryContainer = Color(0xFFB8ECF1),
    secondary = Ink.MutedN, onSecondary = Ink.BgN, secondaryContainer = Ink.Surface2N, onSecondaryContainer = Ink.TextN,
    tertiary = Ink.EstimateN, onTertiary = Color(0xFF1A1440), tertiaryContainer = Ink.EstimateSoftN, onTertiaryContainer = Color(0xFFDCD6FF),
    background = Ink.BgN, onBackground = Ink.TextN, surface = Ink.SurfaceN, onSurface = Ink.TextN,
    surfaceVariant = Ink.Surface2N, onSurfaceVariant = Ink.MutedN,
    surfaceContainerLowest = Color(0xFF080D16), surfaceContainerLow = Ink.BgN, surfaceContainer = Ink.SurfaceN,
    surfaceContainerHigh = Ink.SurfaceN, surfaceContainerHighest = Ink.Surface2N,
    surfaceDim = Color(0xFF080D16), surfaceBright = Color(0xFF223048), surfaceTint = Color.Transparent,
    outline = Color(0xFF3A4A63), outlineVariant = Ink.LineN,
    error = Ink.DangerN, onError = Color(0xFF3A0B0B), errorContainer = Color(0xFF3A1414), onErrorContainer = Color(0xFFFFC9C4),
    inverseSurface = Ink.TextN, inverseOnSurface = Ink.BgN, inversePrimary = Ink.Primary,
)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Rakamlar eşit genişlikte: dakikalar ve saatler alt alta hizalı durur, geri sayımda titremez. */
const val TABULAR = "tnum"

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp, fontFeatureSettings = TABULAR)

internal val appTypography = Typography(
    displayLarge = style(48, 52, FontWeight.Bold, -1.0),
    displayMedium = style(40, 44, FontWeight.Bold, -0.8),
    displaySmall = style(32, 38, FontWeight.Bold, -0.6),
    headlineLarge = style(28, 34, FontWeight.Bold, -0.5),
    headlineMedium = style(24, 30, FontWeight.SemiBold, -0.4),
    headlineSmall = style(20, 26, FontWeight.SemiBold, -0.3),
    titleLarge = style(20, 26, FontWeight.SemiBold, -0.3),
    titleMedium = style(16, 22, FontWeight.SemiBold, -0.1),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 14, FontWeight.Medium, 0.2),
)
