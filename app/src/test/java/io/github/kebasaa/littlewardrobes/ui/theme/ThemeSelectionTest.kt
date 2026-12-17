package io.github.kebasaa.littlewardrobes.ui.theme

import android.content.Context
import io.github.kebasaa.littlewardrobes.ui.settings.appearance.AppearanceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * System default / Light / Dark select the right colour scheme (WP-0.3 "Done when").
 * ThemeScreenshotTest checks the same end to end, on the rendered app.
 */
@RunWith(RobolectricTestRunner::class)
class ThemeSelectionTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun schemeFor(mode: ThemeMode, systemPrefersDark: Boolean) =
        colorSchemeFor(mode.isDark(systemPrefersDark), dynamicColor = false, context = context)

    @Test
    fun systemDefaultFollowsThePhone() {
        assertSame(LightColors, schemeFor(ThemeMode.SYSTEM, systemPrefersDark = false))
        assertSame(DarkColors, schemeFor(ThemeMode.SYSTEM, systemPrefersDark = true))
    }

    @Test
    fun lightIsLightWhateverThePhoneSays() {
        assertSame(LightColors, schemeFor(ThemeMode.LIGHT, systemPrefersDark = false))
        assertSame(LightColors, schemeFor(ThemeMode.LIGHT, systemPrefersDark = true))
    }

    @Test
    fun darkIsDarkWhateverThePhoneSays() {
        assertSame(DarkColors, schemeFor(ThemeMode.DARK, systemPrefersDark = false))
        assertSame(DarkColors, schemeFor(ThemeMode.DARK, systemPrefersDark = true))
    }

    @Test
    fun aFreshInstallUsesSystemDefaultAndTheLogoPalette() {
        assertEquals(AppearanceSettings(themeMode = ThemeMode.SYSTEM, dynamicColor = false), AppearanceSettings())
    }

    // Robolectric runs on SDK 35, where dynamic colour exists.
    @Test
    fun dynamicColourReplacesTheLogoPalette() {
        assertNotSame(LightColors, colorSchemeFor(darkTheme = false, dynamicColor = true, context = context))
        assertNotSame(DarkColors, colorSchemeFor(darkTheme = true, dynamicColor = true, context = context))
    }
}
