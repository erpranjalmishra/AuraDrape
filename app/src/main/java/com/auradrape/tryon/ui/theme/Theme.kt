package com.auradrape.tryon.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class EditorialTokens(
    val isDark: Boolean,
    val canvas: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val berryStart: Color,
    val berryEnd: Color,
    val berryBrush: Brush,
    val darkBannerBg: Color,
    val darkBannerBorder: Color,
    val blushBrush: Brush,
    val pillInkBg: Color,
    val pillInkFg: Color,
    val amberAccent: Color,
    val plumAccent: Color,
    val safeGreen: Color,
    val navGlassTint: Color,
    val navGlassSheen: Color,
    val navBorderTop: Color,
    val navBorderBottom: Color,
    val navBlurRadius: Dp
)

private val LightTokens = EditorialTokens(
    isDark = false,
    canvas = Color(0xFFF7F3EE),
    cardSurface = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFECE6DF),
    subtleSurface = Color(0xFFF1ECE6),
    divider = Color(0xFFEAE3DB),
    textPrimary = Color(0xFF141416),
    textSecondary = Color(0xFF5E5853),
    berryStart = Color(0xFFD8005E),
    berryEnd = Color(0xFF9C0047),
    berryBrush = Brush.linearGradient(listOf(Color(0xFFD8005E), Color(0xFF9C0047))),
    darkBannerBg = Color(0xFF0A0A0D),
    darkBannerBorder = Color(0xFF232329),
    blushBrush = Brush.linearGradient(listOf(Color(0xFFFDEFF3), Color(0xFFF9DFE8))),
    pillInkBg = Color(0xFF0D0D10),
    pillInkFg = Color(0xFFFFFFFF),
    amberAccent = Color(0xFFEBA205),
    plumAccent = Color(0xFF6A3277),
    safeGreen = Color(0xFF15803D),
    navGlassTint = Color(0xFF242228).copy(alpha = 0.68f),
    navGlassSheen = Color.White.copy(alpha = 0.16f),
    navBorderTop = Color.White.copy(alpha = 0.45f),
    navBorderBottom = Color.White.copy(alpha = 0.14f),
    navBlurRadius = 26.dp
)

private val DarkTokens = EditorialTokens(
    isDark = true,
    canvas = Color(0xFF000000),
    cardSurface = Color(0xFF14141A),
    cardBorder = Color(0xFF2D2D38),
    subtleSurface = Color(0xFF1E1E26),
    divider = Color(0xFF292934),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFD8D2CC),
    berryStart = Color(0xFFFF2A7A),
    berryEnd = Color(0xFFB50054),
    berryBrush = Brush.linearGradient(listOf(Color(0xFFFF2A7A), Color(0xFFB50054))),
    darkBannerBg = Color(0xFF191921),
    darkBannerBorder = Color(0xFF343442),
    blushBrush = Brush.linearGradient(listOf(Color(0xFF2A121E), Color(0xFF1D1322))),
    pillInkBg = Color(0xFFF7F4F0),
    pillInkFg = Color(0xFF0A0A0D),
    amberAccent = Color(0xFFF2B229),
    plumAccent = Color(0xFFB267C6),
    safeGreen = Color(0xFF34D399),
    navGlassTint = Color(0xFF18171E).copy(alpha = 0.72f),
    navGlassSheen = Color.White.copy(alpha = 0.10f),
    navBorderTop = Color.White.copy(alpha = 0.34f),
    navBorderBottom = Color.White.copy(alpha = 0.12f),
    navBlurRadius = 26.dp
)

val LocalEditorialTokens = staticCompositionLocalOf { LightTokens }

private val AuraDrapeLightScheme = lightColorScheme(
    primary = Color(0xFFD8005E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFCE4EC),
    onPrimaryContainer = Color(0xFF4A0023),
    secondary = Color(0xFF6A3277),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E2F7),
    onSecondaryContainer = Color(0xFF350E42),
    tertiary = Color(0xFFD68D00),
    onTertiary = Color.White,
    background = Color(0xFFF7F3EE),
    onBackground = Color(0xFF141416),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141416),
    surfaceVariant = Color(0xFFF1ECE6),
    onSurfaceVariant = Color(0xFF5E5853),
    outline = Color(0xFFECE6DF)
)

private val AuraDrapeDarkScheme = darkColorScheme(
    primary = Color(0xFFFF408A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A122C),
    onPrimaryContainer = Color(0xFFFFDCE8),
    secondary = Color(0xFFC880DC),
    onSecondary = Color(0xFF240030),
    secondaryContainer = Color(0xFF361A44),
    onSecondaryContainer = Color(0xFFF5DEFF),
    tertiary = Color(0xFFF8BE42),
    onTertiary = Color(0xFF261700),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF14141A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF22222B),
    onSurfaceVariant = Color(0xFFD8D2CC),
    outline = Color(0xFF383846)
)

val AuraDrapeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 25.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val AuraDrapeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AuraDrapeTheme(
    darkTheme: Boolean,
    glassBlurIntensity: Float = 0.78f,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkTokens else LightTokens
    val clamped = glassBlurIntensity.coerceIn(0.35f, 1.0f)
    val tokens = base.copy(
        navBlurRadius = (12f + clamped * 22f).dp
    )
    val scheme: ColorScheme = if (darkTheme) AuraDrapeDarkScheme else AuraDrapeLightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalEditorialTokens provides tokens) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AuraDrapeTypography,
            shapes = AuraDrapeShapes,
            content = content
        )
    }
}
