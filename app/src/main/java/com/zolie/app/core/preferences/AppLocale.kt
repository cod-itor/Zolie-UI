package com.zolie.app.core.preferences

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.os.LocaleListCompat

enum class AppLocale(val tag: String) {
    ENGLISH("en"),
    KHMER("km");

    companion object {
        fun fromTag(raw: String?): AppLocale {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return if (normalized == KHMER.tag || normalized.startsWith("${KHMER.tag}-")) {
                KHMER
            } else {
                ENGLISH
            }
        }
    }
}

object LocaleController {
    @Composable
    fun current(): AppLocale {
        val configTag = LocalConfiguration.current.locales[0]?.language
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val tag = if (!appLocales.isEmpty) {
            appLocales[0]?.language
        } else {
            configTag
        }
        return AppLocale.fromTag(tag)
    }

    fun apply(locale: AppLocale) {
        val target = LocaleListCompat.forLanguageTags(locale.tag)
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != target.toLanguageTags()) {
            AppCompatDelegate.setApplicationLocales(target)
        }
    }
}