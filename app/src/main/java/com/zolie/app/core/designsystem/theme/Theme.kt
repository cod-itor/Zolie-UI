package com.zolie.app.core.designsystem.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.preferences.ThemeMode

@Composable
fun ZolieTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val zolieColors = if (darkTheme) DarkZolieColors else LightZolieColors
    val materialColors = if (darkTheme) DarkMaterialColorScheme else LightMaterialColorScheme

    val isKhmer = LocaleController.current() == AppLocale.KHMER
    val typography = remember(isKhmer) { zolieTypography(isKhmer) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalZolieColors provides zolieColors) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = typography,
            shapes = ZolieShapes,
            content = content
        )
    }
}

object ZolieTheme {
    val colors: ZolieColors
        @Composable get() = LocalZolieColors.current
}