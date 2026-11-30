package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as Pixel
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.theme.MonicaTheme
import kotlin.math.abs
import kotlin.math.roundToInt

class ScreenshotProtectionIndicatorTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun lightTransitionsAndCanReverse() = verify(dark = false)
    @Test fun darkLargeTextTransitionsAndCanReverse() = verify(dark = true)
    @Test fun reducedMotionAppliesTheNewColorsImmediately() = verify(dark = false, reduced = true)

    private fun verify(dark: Boolean, reduced: Boolean = false) {
        val checked = mutableStateOf(true)
        var dp = 1f
        compose.setContent {
            MonicaTheme(darkTheme = dark) {
                dp = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(dp, if (dark) 1.5f else 1f)) {
                    Column(Modifier.width(340.dp)) {
                        SettingsSection(title = "Security") {
                            ScreenshotProtectionSettingsItem(checked.value, reduced, { checked.value = it }, settingsSectionItemShape(1, 3))
                        }
                    }
                }
            }
        }
        val row = compose.onNode(hasClickAction() and hasText(compose.activity.getString(R.string.screenshot_protection)))
        // Trigger the same click action without a touch ripple overlaying the pixels being measured.
        fun toggle() = row.performSemanticsAction(SemanticsActions.OnClick)
        fun distance(a: Int, b: Int) = abs(Pixel.red(a) - Pixel.red(b)) +
            abs(Pixel.green(a) - Pixel.green(b)) + abs(Pixel.blue(a) - Pixel.blue(b))
        fun ink(bitmap: Bitmap, bg: Int, xRange: IntRange, yRange: IntRange): Int {
            var found = bg
            for (y in yRange) for (x in xRange) {
                val color = bitmap.getPixel(x, y)
                if (distance(color, bg) > distance(found, bg)) found = color
            }
            return found
        }
        data class Colors(val shield: Int, val status: Int, val background: Int)
        fun colors(): Colors {
            val bitmap = row.captureToImage().asAndroidBitmap()
            val cy = bitmap.height / 2
            val bg = bitmap.getPixel((7 * dp).roundToInt(), cy)
            val shield = ink(bitmap, bg, (17 * dp).roundToInt()..(39 * dp).roundToInt(),
                cy - (11 * dp).roundToInt()..cy + (11 * dp).roundToInt())
            val label = compose.activity.getString(if (checked.value) R.string.screenshot_protection_enabled else R.string.screenshot_protection_disabled)
            val status = compose.onNodeWithText(label, useUnmergedTree = true).captureToImage().asAndroidBitmap()
            return Colors(shield, ink(status, bg, 0 until status.width, 0 until status.height), bg)
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            val on = colors()
            toggle()
            compose.mainClock.advanceTimeBy(96)
            val middle = colors()
            compose.mainClock.advanceTimeBy(700)
            val off = colors()
            assertEquals(on.background, off.background)
            assertTrue(Pixel.red(off.shield) > Pixel.green(off.shield) && Pixel.red(off.shield) > Pixel.blue(off.shield))
            assertTrue(ColorUtils.calculateContrast(off.status, off.background) >= 4.5)
            assertTrue(distance(on.shield, off.shield) > 16 && distance(on.status, off.status) > 16)
            if (reduced) {
                assertEquals(off, middle)
            } else {
                assertTrue(distance(middle.shield, on.shield) > 4 && distance(middle.shield, off.shield) > 4)
                assertTrue(distance(middle.status, on.status) > 4 && distance(middle.status, off.status) > 4)
                toggle()
                compose.mainClock.advanceTimeBy(112)
                val returning = colors()
                toggle()
                compose.mainClock.advanceTimeByFrame()
                val reversed = colors()
                assertTrue(distance(reversed.shield, returning.shield) < distance(returning.shield, off.shield))
                compose.mainClock.advanceTimeBy(700)
                assertEquals(off, colors())
            }
        } finally { compose.mainClock.autoAdvance = true }
    }
}
