package com.zolie.app.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.zolie.app.core.designsystem.theme.LocalZolieColors
import com.zolie.app.core.designsystem.theme.ZolieColors
import com.zolie.app.core.designsystem.theme.ZolieTheme

/** Plain greys so photos carry the colour: purple only for brand and "active", pink only for "liked". */
object HomeLook {
    val DarkBackground = Color(0xFF000000)
    val DarkRaise = Color(0xFF141416)
    val DarkLine = Color(0xFF232326)
    val LightBackground = Color(0xFFFFFFFF)
    val LightRaise = Color(0xFFF3F3F5)
    val LightLine = Color(0xFFEAEAEE)
    val LikedDark = Color(0xFFFF4D6D)
    val LikedLight = Color(0xFFF0284A)
    val PhotoGapDark = Color(0xFF0A0910)

    fun neutral(base: ZolieColors): ZolieColors = if (base.isDark) {
        base.copy(
            brandPrimary = Color(0xFFA673FF),
            brandPrimaryContainer = DarkRaise,
            brandOnPrimaryContainer = Color(0xFFA673FF),
            surfaceBackground = DarkBackground,
            surfaceDefault = DarkBackground,
            surfaceContainer = DarkRaise,
            surfaceContainerTint = DarkBackground,
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFA1A1A8),
            textTertiary = Color(0xFF6E6E76),
            iconDefault = Color(0xFFF5F5F7),
            iconInactive = Color(0xFFF5F5F7),
            borderDefault = DarkLine,
            borderSubtle = DarkLine
        )
    } else {
        base.copy(
            brandPrimary = Color(0xFF7B2FF2),
            brandPrimaryContainer = LightRaise,
            brandOnPrimaryContainer = Color(0xFF7B2FF2),
            surfaceBackground = LightBackground,
            surfaceDefault = LightBackground,
            surfaceContainer = LightRaise,
            surfaceContainerTint = LightBackground,
            textPrimary = Color(0xFF0B0B0F),
            textSecondary = Color(0xFF5E5E66),
            textTertiary = Color(0xFF8E8E96),
            iconDefault = Color(0xFF0B0B0F),
            iconInactive = Color(0xFF0B0B0F),
            borderDefault = LightLine,
            borderSubtle = LightLine
        )
    }

    @Composable
    fun liked(): Color = if (ZolieTheme.colors.isDark) LikedDark else LikedLight
}

/** Home's own colours for the chosen style. Only Home and its rows sit inside this; sheets and other screens don't. */
@Composable
fun HomeStyleColors(layout: HomeLayout, content: @Composable () -> Unit) {
    val base = ZolieTheme.colors
    val colors = remember(base, layout) { if (HomePrefsRules.usesNeutralLook(layout)) HomeLook.neutral(base) else base }
    CompositionLocalProvider(LocalZolieColors provides colors, content = content)
}
