package takagi.ru.monica.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.screens.PaletteGlyph
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.core.graphics.ColorUtils
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.screens.PaletteGallery

class PaletteStudioTest {
    @get:Rule val ui = createComposeRule()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = ctx.getString(id)

    @Test fun secondTapEditsOnlyThatPresetAndCancelDiscardsTheDraft() {
        var settings by mutableStateOf(AppSettings(colorScheme = ColorScheme.DEFAULT, isPlusActivated = false))
        ui.setContent {
            MonicaTheme { PaletteGallery(settings, { settings = settings.copy(colorScheme = it) },
                { p, v -> settings = settings.copy(paletteAdjustments = settings.paletteAdjustments + (p to v)) }, {}, {}) }
        }
        fun tap(id: Int) = ui.onNodeWithText(text(id)).performClick()
        val ocean = text(R.string.ocean_blue_scheme)
        ui.onNodeWithText(ocean).performClick().assertIsSelected()
        ui.onNodeWithText(text(R.string.palette_style)).assertDoesNotExist()
        ui.onNodeWithText(ocean).performClick()
        tap(R.string.palette_vivid)
        tap(R.string.palette_invert)
        ui.onNodeWithContentDescription(text(R.string.palette_contrast)).performSemanticsAction(SemanticsActions.SetProgress) { it(65f) }
        tap(R.string.save)
        ui.runOnIdle { assertEquals(PaletteTuning(PaletteStyle.VIVID,65,true), settings.paletteAdjustments[ColorScheme.OCEAN_BLUE]) }
        tap(R.string.default_color_scheme)
        tap(R.string.default_color_scheme)
        ui.onNodeWithText(text(R.string.palette_invert)).assertIsOff()
        tap(R.string.cancel)
        ui.onNodeWithText(ocean).performClick()
        ui.onNodeWithText(ocean).performClick()
        ui.onNodeWithContentDescription(text(R.string.reset_custom_colors)).performClick()
        tap(R.string.cancel)
        ui.runOnIdle { assertTrue(settings.paletteAdjustments.getValue(ColorScheme.OCEAN_BLUE).invert) }
        ui.onNodeWithText(ocean).performClick()
        ui.onNodeWithContentDescription(text(R.string.reset_custom_colors)).performClick()
        tap(R.string.save)
        ui.runOnIdle { assertEquals(PaletteTuning.Default, settings.paletteAdjustments[ColorScheme.OCEAN_BLUE]) }
    }

    @Test fun badgeMorphsThroughIntermediateOutlinesAndReversesFromItsVisibleShape() {
        var selected by mutableStateOf(false)
        var motion by mutableStateOf(true)
        val ink = Color(0xFF80CBC4)
        val colors = lightColorScheme(surfaceContainerHigh = ink, primary = ink, tertiary = ink, outline = ink)
        ui.mainClock.autoAdvance = false
        ui.setContent {
            Box(Modifier.size(96.dp).background(Color.Black).testTag("badge")) {
                PaletteGlyph(colors, selected, Modifier.size(96.dp), motion)
            }
        }
        fun frame(index: Int): BooleanArray {
            val bitmap = ui.onNodeWithTag("badge").captureToImage().asAndroidBitmap()
            if (InstrumentationRegistry.getArguments().getString("paletteFrames") == "true") {
                java.io.File(ctx.cacheDir, "palette-badge-$index.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            return BooleanArray(bitmap.width * bitmap.height) {
                android.graphics.Color.green(bitmap.getPixel(it % bitmap.width, it / bitmap.width)) > 100
            }
        }
        fun distance(a: BooleanArray, b: BooleanArray) = a.indices.count { a[it] != b[it] }
        val circle = frame(0)
        ui.runOnIdle { selected = true }
        ui.mainClock.advanceTimeBy(128)
        val expanding = frame(1)
        ui.mainClock.advanceTimeBy(64)
        val turning = frame(2)
        ui.runOnIdle { selected = false }
        ui.mainClock.advanceTimeByFrame()
        val reversed = frame(3)
        ui.mainClock.advanceTimeBy(112)
        val returning = frame(4)
        ui.mainClock.advanceTimeBy(320)
        assertArrayEquals(circle, frame(5))
        ui.runOnIdle { motion = false; selected = true }
        ui.mainClock.advanceTimeByFrame()
        val badge = frame(6)
        val full = distance(circle, badge)
        assertTrue("The selected silhouette should be visible", full > circle.size / 30)
        assertTrue(distance(circle, expanding) in 1 until distance(circle, turning))
        assertTrue(distance(circle, turning) < full)
        assertTrue("Reversal must start at the visible outline", distance(turning, reversed) < full / 4)
        assertTrue(distance(circle, returning) in 1 until distance(circle, reversed))
        ui.runOnIdle { selected = false }
        ui.mainClock.advanceTimeByFrame()
        assertArrayEquals(circle, frame(7))
        ui.runOnIdle { motion = true; selected = false }
        ui.mainClock.advanceTimeByFrame()
        ui.runOnIdle { selected = true }
        ui.mainClock.advanceTimeBy(352)
        assertArrayEquals(badge, frame(8))
    }

    @Test fun everyPresetKeepsReadableTextAndBlackOledAtContrastExtremes() {
        for (preset in ColorScheme.entries) for (mode in 0..2) {
            val base = basePalette(ctx, mode != 0, mode == 2, preset, 0xff254c81, 0xff876721, 0xff4c915a, 0xff818491, 0xff777781)
            assertSame(base, tunePalette(base, PaletteTuning.Default))
            for (level in listOf(-100,100)) {
                val tuned = tunePalette(base, PaletteTuning(PaletteStyle.VIVID, level, true, 0xffed9529.toInt()))
                for (fill in listOf(tuned.surface, tuned.surfaceContainerLow, tuned.surfaceContainerHighest)) {
                    for (ink in listOf(tuned.onSurface,tuned.onSurfaceVariant)) {
                        assertTrue("$preset/$mode/$level", ColorUtils.calculateContrast(ink.toArgb(), fill.toArgb()) >= 4.48)
                    }
                }
                assertTrue(ColorUtils.calculateContrast(tuned.onPrimary.toArgb(),tuned.primary.toArgb()) >= 4.48)
                if (mode == 2) {
                    assertEquals(Color.Black, tuned.background)
                    assertNotEquals(tuned.background, tuned.surfaceContainerLow)
                }
                assertEquals(base.error, tuned.error)
            }
        }
    }
}
