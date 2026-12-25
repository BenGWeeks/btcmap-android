package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LucideIconTest {
    @Test
    fun controlsAndPinsResolveAndCustomNamesCanFallBack() {
        for (glyph in listOf("bookmark_add", "share", "settings", "my_location", "restaurant", "event", "storefront")) {
            assertNotNull(lucidePath(glyph))
        }
        assertEquals(lucidePathData("bolt"), lucidePathData("rocket_launch"))
        assertEquals(lucidePathData("bookmark"), lucidePathData("bookmark_added"))
        assertEquals(lucidePathData("pedal_bike"), lucidePathData("directions_bike"))
        assertNotNull(lucidePath("radio_button_unchecked"))
        assertNull(lucidePath("3d_rotation"))
    }

    @Test
    fun mappedPathsParseInsideTheIconViewport() {
        val names = MATERIAL_SYMBOL_NAMES.filter { lucidePathData(it) != null }
        assertTrue(names.size >= 100)
        for (name in names) {
            val bounds = assertNotNull(lucidePath(name)).getBounds()
            assertTrue(bounds.left >= -1 && bounds.top >= -1 && bounds.bottom <= 25 && bounds.right <= 25, "$name $bounds")
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun missingFontNeverRendersARawSymbolName() = runComposeUiTest {
        setContent { AppTheme { MaterialSymbol("3d_rotation", "Rotate") } }
        onNodeWithContentDescription("Rotate").assertExists()
        onNodeWithText("3d_rotation").assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun labelSurvivesWithoutExposingTheSymbolKey() = runComposeUiTest {
        setContent { AppTheme { MaterialSymbol("my_location", "Locate me") } }
        onNodeWithContentDescription("Locate me").assertExists()
        onNodeWithText("my_location").assertDoesNotExist()
    }
}
