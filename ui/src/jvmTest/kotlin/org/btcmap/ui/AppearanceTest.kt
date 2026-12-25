package org.btcmap.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.btcmap.settings.Appearance
import org.btcmap.settings.MapStyle
import org.btcmap.settings.appearance
import org.btcmap.settings.isDark
import org.btcmap.settings.mapStyle

class AppearanceTest {
    @Test
    fun automaticPreviewShowsBothThemesAndRespectsTheHostStyleSet() {
        for (bundled in listOf(false, true)) {
            val auto = MapStyle.Auto.previews(bundled)
            assertEquals(if (bundled) MapStyle.DarkMatter else MapStyle.Dark, MapStyle.DarkMatter.previewStyle(bundled))
            assertEquals(MapStyle.Liberty.previews(bundled).single(), auto.first())
            val dark = MapStyle.Dark.previews(bundled).single()
            val darkMatter = MapStyle.DarkMatter.previews(bundled).single()
            assertEquals(2, auto.distinct().size)
            assertEquals(darkMatter, auto.last())
            assertEquals(bundled, dark != darkMatter)
        }
    }

    @Test
    fun systemIsTheDefaultAndExplicitMapStylesAreIndependent() {
        val settings = testSettings(testDatabase())
        assertEquals(Appearance.System, settings.appearance)
        for (systemDark in listOf(false, true)) {
            assertEquals(systemDark, settings.appearance.isDark(systemDark))
            assertTrue(Appearance.Dark.isDark(systemDark))
            assertTrue(Appearance.Bitcoin.isDark(systemDark))
            assertFalse(Appearance.Light.isDark(systemDark))
        }
        settings.mapStyle = MapStyle.Bright
        settings.appearance = Appearance.Bitcoin
        assertFalse(settings.mapStyle.isDark(settings.appearance.isDark(false)))
        settings.putString("appearance", "unknown")
        assertEquals(Appearance.System, settings.appearance)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun nestedMapThemeInheritsTheBitcoinPalette() = runComposeUiTest {
        setContent {
            AppTheme(appearance = Appearance.Bitcoin) {
                AppTheme {
                    assertEquals(BitcoinScheme.primary, MaterialTheme.colorScheme.primary)
                    assertTrue(LocalAppDark.current)
                }
                AppTheme(darkTheme = false) {
                    assertFalse(LocalAppDark.current)
                    assertEquals(btcmapColorScheme(false).primary, MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
