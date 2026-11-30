package takagi.ru.monica.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.ColorScheme as Palette
import takagi.ru.monica.ui.AuthenticatorPasskeyAnimatedContent
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.main.navigation.BottomNavItem

class AppearanceMotionTest {
    @get:Rule val ui = createComposeRule()

    @Test fun paletteRetargetsFromVisibleFrameAndReducedMotionSnapsWithoutRemounting() {
        var palette by mutableStateOf(Palette.OCEAN_BLUE)
        var enabled by mutableStateOf(true)
        lateinit var colors: ColorScheme
        var mounts = 0
        ui.mainClock.autoAdvance = false
        ui.setContent {
            MonicaTheme(darkTheme = false, colorScheme = palette, animateThemeChanges = enabled) {
                val scheme = MaterialTheme.colorScheme
                SideEffect { colors = scheme }
                DisposableEffect(Unit) { mounts++; onDispose {} }
                Box(Modifier.size(40.dp).testTag("paint").background(scheme.primary))
            }
        }
        val first = ui.runOnIdle { colors.primary }
        ui.runOnIdle { palette = Palette.SUNSET_ORANGE }
        ui.mainClock.advanceTimeBy(112)
        val mid = ui.runOnIdle { colors.primary }
        assertNotEquals(first, mid)
        assertEquals(mid, ui.onNodeWithTag("paint").captureToImage().toPixelMap()[10, 10])
        ui.runOnIdle { palette = Palette.FOREST_GREEN }
        ui.mainClock.advanceTimeByFrame()
        val next = ui.runOnIdle { colors.primary }
        assertTrue(kotlin.math.abs(next.red - mid.red) < 0.12f)
        ui.runOnIdle { enabled = false }
        ui.mainClock.advanceTimeByFrame()
        val green = ui.runOnIdle { colors.primary }
        assertNotEquals(mid, green)
        ui.runOnIdle { palette = Palette.SUNSET_ORANGE }
        ui.mainClock.advanceTimeByFrame()
        val orange = ui.runOnIdle { colors.primary }
        assertNotEquals(mid, orange)
        ui.runOnIdle { enabled = true; palette = Palette.FOREST_GREEN }
        ui.mainClock.advanceTimeBy(500)
        ui.runOnIdle { assertEquals(green, colors.primary); assertEquals(1, mounts) }
    }

    @Test fun darkOledTransitionRetainsContrastAndSettlesOnExactBlack() {
        var dark by mutableStateOf(false)
        lateinit var colors: ColorScheme
        ui.mainClock.autoAdvance = false
        ui.setContent {
            MonicaTheme(darkTheme = dark, oledPureBlackEnabled = true, colorScheme = Palette.OCEAN_BLUE,
                animateThemeChanges = true) {
                val scheme = MaterialTheme.colorScheme
                SideEffect { colors = scheme }
            }
        }
        val first = ui.runOnIdle { colors.background }
        ui.runOnIdle { dark = true }
        val fills = mutableSetOf<Color>()
        repeat(26) {
            ui.mainClock.advanceTimeByFrame()
            ui.runOnIdle {
                fills.add(colors.background)
                val ink = colors.onBackground.luminance()
                val bg = colors.background.luminance()
                assertTrue((maxOf(ink, bg) + .05f) / (minOf(ink, bg) + .05f) >= 4.49f)
            }
        }
        assertTrue(fills.size >= 5)
        ui.runOnIdle {
            assertNotEquals(first, colors.background)
            assertEquals(Color.Black, colors.background)
            assertEquals(Color(0xFF242424), colors.surfaceContainerLow)
        }
    }

    @Test fun dockShowsOnlyIncomingPageAndKeepsItsStateAcrossRapidSwitches() {
        var tab by mutableStateOf<BottomNavItem>(BottomNavItem.Passwords)
        var motion by mutableStateOf(true)
        val active = mutableSetOf<BottomNavItem>()
        var edit: () -> Unit = {}
        var currentText = ""
        ui.mainClock.autoAdvance = false
        ui.setContent {
            CompositionLocalProvider(LocalExpansionAnimationsEnabled provides motion) {
                Box(Modifier.size(80.dp).testTag("dock").background(Color.White)) {
                    AuthenticatorPasskeyAnimatedContent(tab) { item ->
                        var text by rememberSaveable { mutableStateOf("") }
                        DisposableEffect(item) { active.add(item); onDispose { active.remove(item) } }
                        SideEffect { edit = { text = "draft" }; currentText = text }
                        Box(Modifier.size(80.dp).background(Color.Black))
                    }
                }
            }
        }
        fun red() = ui.onNodeWithTag("dock").captureToImage().toPixelMap()[30, 30].red
        assertEquals(0f, red(), .005f)
        ui.runOnIdle { edit(); tab = BottomNavItem.Notes }
        ui.mainClock.advanceTimeByFrame()
        ui.runOnIdle { assertEquals(setOf(BottomNavItem.Notes), active) }
        assertTrue(red() > .01f)
        ui.runOnIdle { tab = BottomNavItem.VaultV2 }
        ui.mainClock.advanceTimeByFrame()
        ui.runOnIdle { motion = false; tab = BottomNavItem.Passwords }
        ui.mainClock.advanceTimeByFrame()
        ui.runOnIdle { assertEquals(setOf(BottomNavItem.Passwords), active); assertEquals("draft", currentText) }
        assertEquals(0f, red(), .005f)
    }
}
