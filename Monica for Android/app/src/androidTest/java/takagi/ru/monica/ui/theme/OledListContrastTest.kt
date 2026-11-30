package takagi.ru.monica.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.ColorScheme as Palette
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.ui.components.TotpCodeCard
import takagi.ru.monica.ui.vaultv2.*
import takagi.ru.monica.viewmodel.CategoryFilter

class OledListContrastTest {
    @get:Rule val compose = createComposeRule()
    private val row = VaultV2FolderRowModel("fixture", "Saved accounts", "Personal", 3,
        CategoryFilter.Local, VaultV2FolderRowKind.FOLDER)
    private val otp = SecureItem(itemType = ItemType.TOTP, title = "Example", itemData = "{}")
    private var dark by mutableStateOf(true)
    private var oled by mutableStateOf(true)
    private var selected by mutableStateOf(false)
    private var palette by mutableStateOf(Palette.DEFAULT)
    private lateinit var colors: androidx.compose.material3.ColorScheme

    private fun show() = compose.setContent {
        MonicaTheme(darkTheme = dark, oledPureBlackEnabled = oled, colorScheme = palette) {
            val scheme = MaterialTheme.colorScheme
            SideEffect { colors = scheme }
            Column(Modifier.fillMaxSize().background(scheme.background).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(12.dp).testTag("canvas"))
                VaultV2FolderRow(row, onClick = {}, selected = selected)
                TotpCodeCard(otp, onCopyCode = {}, modifier = Modifier.testTag("otp"), isSelected = selected,
                    uniformAuthenticatorLayout = true, sharedTickSeconds = 12L, sharedProgressTimeMillis = 12000L,
                    parsedTotpData = TotpData(secret = "", issuer = "Example"),
                    appSettings = AppSettings(iconCardsEnabled = false))
            }
        }
    }

    // Sample the actual rendered fill, ignoring rounded corners, text and icons.
    private fun fill(tag: String): Int {
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val pixels = mutableMapOf<Int, Int>()
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) {
            val color = bitmap.getPixel(x, y)
            pixels[color] = (pixels[color] ?: 0) + 1
        }
        return pixels.maxBy { it.value }.key
    }

    @Test fun folderAndAuthenticatorStandOutOnBlackAndKeepSelection() {
        show()
        val canvas = fill("canvas")
        val folder = fill("vault_folder_fixture")
        val authenticator = fill("otp")
        android.util.Log.i("OledListContrast", "canvas=%08x folder=%08x authenticator=%08x".format(canvas, folder, authenticator))
        assertEquals(Color.Black.toArgb(), canvas)
        for (card in listOf(folder, authenticator)) {
            assertTrue("Card blends into canvas: %08x".format(card), ColorUtils.calculateContrast(card, canvas) >= 1.3)
            assertTrue(ColorUtils.calculateContrast(colors.onSurface.toArgb(), card) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(colors.onSurfaceVariant.toArgb(), card) >= 4.5)
        }
        compose.runOnIdle { selected = true }
        assertNotEquals(folder, fill("vault_folder_fixture"))
        assertNotEquals(authenticator, fill("otp"))
    }

    @Test fun oledOnlyOverridesDarkSurfacesAndPreservesPaletteAccents() {
        show()
        for (choice in listOf(Palette.DEFAULT, Palette.OCEAN_BLUE, Palette.CUSTOM)) {
            compose.runOnIdle { palette = choice; dark = false; oled = false }
            val light = compose.runOnIdle { colors }
            compose.runOnIdle { oled = true }
            compose.runOnIdle { assertEquals(light.surfaceContainerLow, colors.surfaceContainerLow); assertEquals(light.background, colors.background) }
            compose.runOnIdle { dark = true; oled = false }
            val normal = compose.runOnIdle { colors }
            compose.runOnIdle { oled = true }
            compose.runOnIdle {
                assertEquals(Color.Black, colors.surface)
                val levels = listOf(colors.surface, colors.surfaceContainerLowest, colors.surfaceContainerLow,
                    colors.surfaceContainer, colors.surfaceContainerHigh, colors.surfaceContainerHighest, colors.surfaceBright)
                assertTrue(levels.zipWithNext().all { (a, b) -> ColorUtils.calculateLuminance(a.toArgb()) < ColorUtils.calculateLuminance(b.toArgb()) })
                assertEquals(normal.primaryContainer, colors.primaryContainer)
                assertEquals(normal.onPrimaryContainer, colors.onPrimaryContainer)
            }
            compose.runOnIdle { oled = false }
            compose.runOnIdle { assertEquals(normal.surfaceContainer, colors.surfaceContainer); assertEquals(normal.background, colors.background) }
        }
    }
}
