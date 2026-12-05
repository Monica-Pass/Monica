package takagi.ru.monica.ui.theme

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.core.graphics.ColorUtils
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.ColorScheme as Preset
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.passkey.PasskeyAuthPhase
import takagi.ru.monica.passkey.PasskeyAuthScreen
import java.io.File
import kotlin.math.min

class MonetSurfaceTest {
    @get:Rule val ui = createComposeRule()
    private val paintings = listOf(Preset.WATER_LILIES, Preset.IMPRESSION_SUNRISE, Preset.JAPANESE_BRIDGE,
        Preset.HAYSTACKS, Preset.ROUEN_CATHEDRAL, Preset.PARLIAMENT_FOG)

    @Test fun backgroundsAndCardsDistinguishPaintingsAndKeepTextReadable() {
        var preset by mutableStateOf(paintings.first())
        var dark by mutableStateOf(false)
        var oled by mutableStateOf(false)
        lateinit var colors: androidx.compose.material3.ColorScheme
        val fixture = PasskeyEntry(credentialId = "", rpId = "example.invalid", rpName = "Personal",
            userDisplayName = "Example account", userName = "demo@example.invalid", userId = "",
            publicKey = "", privateKeyAlias = "", useCount = 3)
        val capture = InstrumentationRegistry.getArguments().getString("monetFixture") == "true"
        ui.setContent {
            MonicaTheme(darkTheme = dark, oledPureBlackEnabled = oled, colorScheme = preset) {
                val palette = MaterialTheme.colorScheme
                SideEffect { colors = palette }
                PasskeyAuthScreen(fixture, PasskeyAuthPhase.Ready, true, {}, {}, {})
            }
        }
        val backgrounds = mutableListOf<List<Int>>()
        val cards = mutableListOf<List<Int>>()
        for (mode in listOf("day", "night", "oled")) {
            val back = mutableListOf<Int>()
            val card = mutableListOf<Int>()
            for (painting in paintings) {
                ui.runOnIdle { preset = painting; dark = mode != "day"; oled = mode == "oled" }
                val scheme = ui.runOnIdle { colors }
                val image = ui.onRoot().captureToImage().asAndroidBitmap()
                val background = scheme.background.toArgb()
                val container = scheme.surfaceContainer.toArgb()
                val pixels = mutableMapOf<Int, Int>()
                for (y in 0 until image.height step 7) for (x in 0 until image.width step 7) {
                    val pixel = image.getPixel(x, y)
                    pixels[pixel] = 1 + (pixels[pixel] ?: 0)
                }
                val total = pixels.values.sum()
                assertTrue("Rendered canvas: $painting/$mode", (pixels[background] ?: 0) > total / 10)
                assertTrue("Rendered card: $painting/$mode", (pixels[container] ?: 0) > total / 40)
                if (capture) {
                    val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
                    File(dir, "monet-${mode}-${painting.name}.png").outputStream().use { stream ->
                        Bitmap.createScaledBitmap(image, 300, image.height * 300 / image.width, true)
                            .compress(Bitmap.CompressFormat.PNG, 100, stream)
                    }
                }
                listOf(scheme.background, scheme.surfaceContainerLow, scheme.surfaceContainer,
                    scheme.surfaceContainerHigh, scheme.surfaceContainerHighest).forEach { fill ->
                    for (ink in listOf(scheme.onSurface, scheme.onSurfaceVariant))
                        assertTrue("$painting/$mode text", ColorUtils.calculateContrast(ink.toArgb(), fill.toArgb()) >= 4.5)
                }
                assertTrue(ColorUtils.calculateContrast(scheme.primary.toArgb(), scheme.onPrimary.toArgb()) >= 4.5)
                if (mode == "oled") {
                    assertEquals(Color.Black.toArgb(), background)
                    assertTrue(ColorUtils.calculateContrast(scheme.surfaceContainerLow.toArgb(), background) >= 1.3)
                }
                back.add(background)
                card.add(container)
            }
            backgrounds.add(back)
            cards.add(card)
        }
        // Pairwise CIELAB distance: changing the icon alone or tinting the surfaces by one RGB step is insufficient.
        fun nearest(fills: List<Int>): Double {
            val lab = fills.map { DoubleArray(3).also { out -> ColorUtils.colorToLAB(it, out) } }
            var closest = Double.POSITIVE_INFINITY
            for (i in lab.indices) for (j in 0 until i) closest = min(closest, ColorUtils.distanceEuclidean(lab[i], lab[j]))
            return closest
        }
        for (fills in backgrounds.take(2) + cards) assertTrue("Closest painted surfaces: ${nearest(fills)}", nearest(fills) >= 4.0)
    }
}
