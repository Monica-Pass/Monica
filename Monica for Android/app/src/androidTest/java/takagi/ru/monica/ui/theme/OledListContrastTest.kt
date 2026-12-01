package takagi.ru.monica.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.test.platform.app.InstrumentationRegistry
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.ui.cardwallet.CardFaceArtwork
import takagi.ru.monica.ui.cardwallet.CardFacePreviewData
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.password.StackedPasswordGroup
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

    @Test fun oledKeepsPasswordStacksCardFacesAndRecentRowsNearBlack() {
        val entries = (1L..3L).map { PasswordEntry(id = it, title = "Example", username = "account", website = "", password = "") }
        val recent = VaultV2Item("demo", VaultV2ItemType.NOTE, "Sample note", "Personal", false, "demo", emptyList())
        compose.setContent {
            MonicaTheme(darkTheme = true, oledPureBlackEnabled = true, colorScheme = palette) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.testTag("stack")) {
                        StackedPasswordGroup(entries, isExpanded = false, stackCardMode = StackCardMode.AUTO,
                            onToggleExpand = {}, onPasswordClick = {}, onSwipeLeft = {}, onSwipeRight = {},
                            onGroupSwipeRight = {}, onToggleFavorite = {}, onToggleGroupCover = {}, isSelectionMode = false,
                            selectedPasswords = emptySet(), onToggleSelection = {}, onOpenMultiPasswordDialog = {},
                            onLongClick = {}, enableSharedBounds = false)
                    }
                    CardFaceArtwork(CardFacePreviewData("Studio card", "Personal"), null, CardFaceDisplayMode.ALL,
                        Modifier.fillMaxWidth().height(128.dp).testTag("face"))
                    OverviewItemRow(recent, RoundedCornerShape(12.dp), false, false, onClick = {}, rowTag = "recent")
                    Box(Modifier.size(12.dp).testTag("canvas"))
                }
            }
        }
        for (preset in listOf(Palette.DEFAULT, Palette.WATER_LILIES)) {
            compose.runOnIdle { palette = preset }
            val fills = listOf("recent", "face", "stack").map(::fill)
            android.util.Log.i("OledCardFills", "$preset " + fills.joinToString { "%08x".format(it) })
            val args = InstrumentationRegistry.getArguments()
            if (args.getString("paletteFrames") == "true") {
                val ctx = InstrumentationRegistry.getInstrumentation().targetContext
                java.io.File(ctx.cacheDir, "oled-cards-${preset.name}.png").outputStream().use {
                    compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            assertEquals(Color.Black.toArgb(), fill("canvas"))
            val luma = fills.map(ColorUtils::calculateLuminance)
            assertTrue("Recessed row, card face and stack: $luma", luma.zipWithNext().all { (a,b) -> a < b })
            assertTrue("Recent rows must remain visible on black", luma.first() >= 0.008)
            assertTrue("Large card surfaces must remain near black", luma.last() <= 0.023)
        }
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
