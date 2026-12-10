package com.zolie.app

import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferencesMappingTest {
    @Test
    fun themeModeParsesApiValuesAndDefaultsToSystem() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromApi("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromApi("DARK"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromApi(" system "))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromApi("unknown"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromApi(null))
    }

    @Test
    fun appLocaleParsesKhmerAndEnglishTags() {
        assertEquals(AppLocale.KHMER, AppLocale.fromTag("km"))
        assertEquals(AppLocale.KHMER, AppLocale.fromTag("km-KH"))
        assertEquals(AppLocale.KHMER, AppLocale.fromTag(" KM "))
        assertEquals(AppLocale.ENGLISH, AppLocale.fromTag("en"))
        assertEquals(AppLocale.ENGLISH, AppLocale.fromTag("en-US"))
        assertEquals(AppLocale.ENGLISH, AppLocale.fromTag(null))
    }
}