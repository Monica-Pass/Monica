package takagi.ru.monica.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.screens.MonetPaletteOption

class MonetPickerTest {
    @get:Rule val ui = createComposeRule()

    @Test fun swatchesUseEachPaintingsOwnCardAndPigmentsInEveryMode() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var dark by mutableStateOf(false)
        var oled by mutableStateOf(false)
        var selected by mutableStateOf<MonetPalette?>(null)
        ui.setContent {
            MonicaTheme(darkTheme = dark, oledPureBlackEnabled = oled) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MonetPalette.entries.forEach { p ->
                        MonetPaletteOption(p, dark, oled, selected == p) { selected = p }
                    }
                }
            }
        }
        for (mode in 0..2) {
            ui.runOnIdle { dark = mode != 0; oled = mode == 2 }
            for (p in MonetPalette.entries) {
                val option = ui.onNode(hasText(ctx.getString(p.titleRes)) and hasClickAction())
                option.performScrollTo().assertIsDisplayed()
                val bitmap = option.captureToImage().asAndroidBitmap()
                val seen = mutableSetOf<Int>()
                for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2)
                    seen.add(bitmap.getPixel(x, y))
                val scheme = p.colors(mode != 0, mode == 2)
                val expected = listOf(scheme.surfaceContainerLow, scheme.primary, scheme.secondary,
                    scheme.tertiary, scheme.primaryContainer).map { it.toArgb() }
                val missing = expected.filterNot { it in seen }
                assertTrue("$p/$mode missing: ${missing.map { Integer.toHexString(it) }}", missing.isEmpty())
                // Check the swatch at rest; the press ripple intentionally tints the row.
                option.performClick().assertIsSelected()
            }
        }
    }
}
