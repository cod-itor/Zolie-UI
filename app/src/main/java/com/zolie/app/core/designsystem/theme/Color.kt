package com.zolie.app.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand & Palette Primitives
val Purple50 = Color(0xFFF6F2FF)
val Purple100 = Color(0xFFEDE5FF)
val Purple200 = Color(0xFFDCCBFF)
val Purple300 = Color(0xFFC3A6FF)
val Purple400 = Color(0xFFA673FF)
val Purple600 = Color(0xFF7B2FF2)
val Purple800 = Color(0xFF521AA6)
val Purple900 = Color(0xFF3B137A)

val Neutral0 = Color(0xFFFFFFFF)
val Neutral50 = Color(0xFFFAF9FC)
val Neutral100 = Color(0xFFF3F1F7)
val Neutral200 = Color(0xFFE9E6F0)
val Neutral300 = Color(0xFFD2CEDC)
val Neutral400 = Color(0xFFA49FB3)
val Neutral500 = Color(0xFF79748A)
val Neutral600 = Color(0xFF58536B)
val Neutral700 = Color(0xFF3F3B51)
val Neutral800 = Color(0xFF2A2737)
val Neutral900 = Color(0xFF1B1924)
val Neutral950 = Color(0xFF111018)

val AccentPinkLight = Color(0xFFF43F6E)
val AccentPinkContainerLight = Color(0xFFFFF1F4)
val AccentPinkDark = Color(0xFFFF6B8F)
val AccentPinkContainerDark = Color(0xFF6B0D2D)

val SunContainerLight = Color(0xFFFFF4D6)
val SunContainerDark = Color(0xFF3A2D12)

val InfoContainerLight = Color(0xFFD9F6F2)
val InfoContainerDark = Color(0xFF153431)

@Immutable
data class ZolieColors(
    val brandPrimary: Color,
    val brandOnPrimary: Color,
    val brandPrimaryContainer: Color,
    val brandOnPrimaryContainer: Color,
    val brandAccent: Color,
    val brandAccentContainer: Color,
    val surfaceBackground: Color,
    val surfaceDefault: Color,
    val surfaceContainer: Color,
    val surfaceContainerTint: Color,
    val surfaceInverse: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textLink: Color,
    val iconDefault: Color,
    val iconInactive: Color,
    val borderDefault: Color,
    val borderSubtle: Color,
    val statusError: Color,
    val statusSuccess: Color,
    val sunContainer: Color,
    val infoContainer: Color,
    val isDark: Boolean
)

val LightZolieColors = ZolieColors(
    brandPrimary = Purple600,
    brandOnPrimary = Neutral0,
    brandPrimaryContainer = Purple100,
    brandOnPrimaryContainer = Purple800,
    brandAccent = AccentPinkLight,
    brandAccentContainer = AccentPinkContainerLight,
    surfaceBackground = Neutral0,
    surfaceDefault = Neutral0,
    surfaceContainer = Neutral100,
    surfaceContainerTint = Purple50,
    surfaceInverse = Neutral900,
    textPrimary = Neutral900,
    textSecondary = Neutral600,
    textTertiary = Neutral500,
    textLink = Purple600,
    iconDefault = Neutral900,
    iconInactive = Neutral700,
    borderDefault = Neutral300,
    borderSubtle = Neutral200,
    statusError = Color(0xFFDC2626),
    statusSuccess = Color(0xFF16A34A),
    sunContainer = SunContainerLight,
    infoContainer = InfoContainerLight,
    isDark = false
)

val DarkZolieColors = ZolieColors(
    brandPrimary = Purple400,
    brandOnPrimary = Neutral0,
    brandPrimaryContainer = Purple800,
    brandOnPrimaryContainer = Purple100,
    brandAccent = AccentPinkDark,
    brandAccentContainer = AccentPinkContainerDark,
    surfaceBackground = Neutral950,
    surfaceDefault = Neutral900,
    surfaceContainer = Neutral800,
    surfaceContainerTint = Neutral800,
    surfaceInverse = Neutral100,
    textPrimary = Neutral50,
    textSecondary = Neutral300,
    textTertiary = Neutral400,
    textLink = Purple300,
    iconDefault = Neutral50,
    iconInactive = Neutral400,
    borderDefault = Neutral600,
    borderSubtle = Neutral700,
    statusError = Color(0xFFF87171),
    statusSuccess = Color(0xFF4ADE80),
    sunContainer = SunContainerDark,
    infoContainer = InfoContainerDark,
    isDark = true
)

val LightMaterialColorScheme = lightColorScheme(
    primary = LightZolieColors.brandPrimary,
    onPrimary = LightZolieColors.brandOnPrimary,
    primaryContainer = LightZolieColors.brandPrimaryContainer,
    onPrimaryContainer = LightZolieColors.brandOnPrimaryContainer,
    secondary = LightZolieColors.brandAccent,
    onSecondary = Neutral0,
    secondaryContainer = LightZolieColors.brandAccentContainer,
    onSecondaryContainer = AccentPinkContainerDark,
    background = LightZolieColors.surfaceBackground,
    onBackground = LightZolieColors.textPrimary,
    surface = LightZolieColors.surfaceDefault,
    onSurface = LightZolieColors.textPrimary,
    surfaceVariant = LightZolieColors.surfaceContainer,
    onSurfaceVariant = LightZolieColors.textSecondary,
    outline = LightZolieColors.borderDefault,
    outlineVariant = LightZolieColors.borderSubtle,
    error = LightZolieColors.statusError,
    onError = Neutral0
)

val DarkMaterialColorScheme = darkColorScheme(
    primary = DarkZolieColors.brandPrimary,
    onPrimary = DarkZolieColors.brandOnPrimary,
    primaryContainer = DarkZolieColors.brandPrimaryContainer,
    onPrimaryContainer = DarkZolieColors.brandOnPrimaryContainer,
    secondary = DarkZolieColors.brandAccent,
    onSecondary = Neutral0,
    secondaryContainer = DarkZolieColors.brandAccentContainer,
    onSecondaryContainer = AccentPinkContainerLight,
    background = DarkZolieColors.surfaceBackground,
    onBackground = DarkZolieColors.textPrimary,
    surface = DarkZolieColors.surfaceDefault,
    onSurface = DarkZolieColors.textPrimary,
    surfaceVariant = DarkZolieColors.surfaceContainer,
    onSurfaceVariant = DarkZolieColors.textSecondary,
    outline = DarkZolieColors.borderDefault,
    outlineVariant = DarkZolieColors.borderSubtle,
    error = DarkZolieColors.statusError,
    onError = Neutral950
)

val LocalZolieColors = staticCompositionLocalOf { LightZolieColors }