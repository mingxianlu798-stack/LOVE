package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Immutable
data class StationeryColors(
    val canvas: Color,
    val card: Color,
    val elevated: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val hairline: Color,
    val userBubble: Color,
    val companionBubble: Color,
    val evidenceHighlight: Color,
    val sageAccent: Color,
    val auraWarm: Color,
    val auraRose: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val starfieldBg: Color,
    val starGold: Color,
    val starRose: Color,
    val starSage: Color,
    val starViolet: Color,
    val starSky: Color,
    val isDark: Boolean
)

val LightStationeryColors = StationeryColors(
    canvas = PaperCanvasLight,
    card = PaperCardLight,
    elevated = PaperElevatedLight,
    inkPrimary = InkPrimaryLight,
    inkSecondary = InkSecondaryLight,
    inkMuted = InkMutedLight,
    accent = TerracottaLight,
    accentSoft = TerracottaSoftLight,
    hairline = HairlineLight,
    userBubble = UserBubbleLight,
    companionBubble = CompanionBubbleLight,
    evidenceHighlight = EvidenceHighlightLight,
    sageAccent = SageAccentLight,
    auraWarm = AuraWarmLight,
    auraRose = AuraRoseLight,
    glassSurface = GlassSurfaceLight,
    glassBorder = GlassBorderLight,
    starfieldBg = StarfieldBgLight,
    starGold = StarGoldLight,
    starRose = StarRoseLight,
    starSage = StarSageLight,
    starViolet = StarVioletLight,
    starSky = StarSkyLight,
    isDark = false
)

val DarkStationeryColors = StationeryColors(
    canvas = PaperCanvasDark,
    card = PaperCardDark,
    elevated = PaperElevatedDark,
    inkPrimary = InkPrimaryDark,
    inkSecondary = InkSecondaryDark,
    inkMuted = InkMutedDark,
    accent = TerracottaDark,
    accentSoft = TerracottaSoftDark,
    hairline = HairlineDark,
    userBubble = UserBubbleDark,
    companionBubble = CompanionBubbleDark,
    evidenceHighlight = EvidenceHighlightDark,
    sageAccent = SageAccentDark,
    auraWarm = AuraWarmDark,
    auraRose = AuraRoseDark,
    glassSurface = GlassSurfaceDark,
    glassBorder = GlassBorderDark,
    starfieldBg = StarfieldBgDark,
    starGold = StarGoldDark,
    starRose = StarRoseDark,
    starSage = StarSageDark,
    starViolet = StarVioletDark,
    starSky = StarSkyDark,
    isDark = true
)

val LocalStationeryColors = staticCompositionLocalOf { LightStationeryColors }

private val LightColorScheme = lightColorScheme(
    primary = TerracottaLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = TerracottaSoftLight,
    onPrimaryContainer = Color(0xFF5A2233),
    secondary = SageAccentLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDF4EF),
    onSecondaryContainer = Color(0xFF2B4232),
    background = PaperCanvasLight,
    onBackground = InkPrimaryLight,
    surface = PaperCanvasLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = PaperCardLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = HairlineLight,
    outlineVariant = HairlineLight
)

private val DarkColorScheme = darkColorScheme(
    primary = TerracottaDark,
    onPrimary = Color(0xFF3A1522),
    primaryContainer = TerracottaSoftDark,
    onPrimaryContainer = Color(0xFFFFE2EC),
    secondary = SageAccentDark,
    onSecondary = Color(0xFF1A2B1F),
    secondaryContainer = Color(0xFF28342C),
    onSecondaryContainer = Color(0xFFD7ECDC),
    background = PaperCanvasDark,
    onBackground = InkPrimaryDark,
    surface = PaperCanvasDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = PaperCardDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = HairlineDark,
    outlineVariant = HairlineDark
)

@Composable
fun AiqingShijiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val stationeryColors = if (useDark) DarkStationeryColors else LightStationeryColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalStationeryColors provides stationeryColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
