package eu.cleardays.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.theme.DarkColors
import eu.cleardays.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventLookTest {
    @Test
    fun aKeyGivesItsColorAndSymbol() {
        assertEquals(EventColor.PURPLE, eventColor("purple"))
        assertEquals(EventSymbol.SMOKE_FREE, eventSymbol("smoke_free"))
    }

    @Test
    fun unknownKeysGiveBlueAndStar() {
        assertEquals(EventColor.BLUE, eventColor("gone"))
        assertEquals(EventSymbol.STAR, eventSymbol("gone"))
    }

    @Test
    fun keysAreUnique() {
        assertEquals(10, EventColor.entries.size)
        assertEquals(10, EventColor.entries.map { it.key }.toSet().size)
        assertEquals(30, EventSymbol.entries.size)
        assertEquals(30, EventSymbol.entries.map { it.key }.toSet().size)
    }

    @Test
    fun everyColorStandsOutInItsTheme() {
        for (color in EventColor.entries) {
            for (ground in listOf(LightColors.page, LightColors.card, LightColors.raised)) {
                assertTrue("$color light", contrast(color.light, ground) >= 3)
            }
            for (ground in listOf(DarkColors.page, DarkColors.card, DarkColors.raised)) {
                assertTrue("$color dark", contrast(color.dark, ground) >= 3)
            }
        }
    }

    @Test
    fun everyTypeHasALookOfItsOwn() {
        assertEquals(EventColor.BLUE to EventSymbol.FLAG, defaultLook(EventType.COUNTDOWN))
        assertEquals(EventColor.TEAL to EventSymbol.STAR, defaultLook(EventType.DAYS_SINCE))
        assertEquals(EventColor.PINK to EventSymbol.CAKE, defaultLook(EventType.BIRTHDAY))
        assertEquals(EventColor.RED to EventSymbol.FAVORITE, defaultLook(EventType.ANNIVERSARY))
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
