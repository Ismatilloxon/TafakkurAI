package com.example.tafakkurai.settings

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.Tweaks
import com.example.tafakkurai.spiritual.InMemorySpiritualPersistence
import com.example.tafakkurai.ui.AppearanceMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppearanceModeTest {

    @Test
    fun fresh_install_follows_the_phone_and_still_asks() {
        val tweaks = Tweaks(InMemorySpiritualPersistence())

        assertEquals(AppearanceMode.SYSTEM, tweaks.mode)
        assertFalse(tweaks.hasChosenMode)
    }

    @Test
    fun automatic_resolves_through_the_phone_setting() {
        val tweaks = Tweaks(InMemorySpiritualPersistence())

        assertEquals(tweaks.darkTheme, tweaks.themeKey(AppearanceMode.SYSTEM, systemDark = true))
        assertEquals(tweaks.lightTheme, tweaks.themeKey(AppearanceMode.SYSTEM, systemDark = false))
    }

    @Test
    fun a_pinned_mode_ignores_the_phone_setting() {
        val tweaks = Tweaks(InMemorySpiritualPersistence())

        assertEquals(tweaks.darkTheme, tweaks.themeKey(AppearanceMode.DARK, systemDark = false))
        assertEquals(tweaks.lightTheme, tweaks.themeKey(AppearanceMode.LIGHT, systemDark = true))
    }

    @Test
    fun choosing_a_mode_is_persisted_and_ends_the_setup_step() {
        val prefs = InMemorySpiritualPersistence()
        Tweaks(prefs).mode = AppearanceMode.LIGHT

        val restored = Tweaks(prefs)
        assertEquals(AppearanceMode.LIGHT, restored.mode)
        assertTrue(restored.hasChosenMode)
    }

    @Test
    fun a_mode_stored_by_an_earlier_version_is_kept() {
        val prefs = InMemorySpiritualPersistence()
        prefs.put(AppPrefs.APPEARANCE_MODE, "dark")

        val tweaks = Tweaks(prefs)
        assertEquals(AppearanceMode.DARK, tweaks.mode)
        assertTrue(tweaks.hasChosenMode)
    }

    @Test
    fun an_unknown_mode_falls_back_to_automatic() {
        val tweaks = Tweaks(InMemorySpiritualPersistence())
        tweaks.mode = "sepia"

        assertEquals(AppearanceMode.SYSTEM, tweaks.mode)
    }
}
