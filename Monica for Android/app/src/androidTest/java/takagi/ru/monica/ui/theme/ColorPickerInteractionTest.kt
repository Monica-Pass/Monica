package takagi.ru.monica.ui.theme

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.screens.ColorPickerDialog

class ColorPickerInteractionTest {
    @get:Rule val ui = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun button(id: Int) = ui.onNode(hasText(context.getString(id)) and
        hasAnyAncestor(hasTestTag("picker_footer")))
    private fun set(tag: String, value: Float) = ui.onNodeWithTag(tag)
        .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(value)) }
    private fun value(tag: String) = ui.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.ProgressBarRangeInfo].current
    private fun hex(text: String) = ui.onNodeWithTag("picker_hex").performScrollTo().performTextReplacement(text)
    private fun shot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("paletteFrames") != "true") return
        ui.waitForIdle()
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            java.io.File(context.cacheDir, "picker-$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }

    @Test fun planeUsesBothAxesAndHeldDragSurvivesLiveThemeChanges() {
        var draft by mutableStateOf(Color.Red)
        var saves = 0
        ui.setContent {
            MaterialTheme(lightColorScheme(primary = draft)) {
                ColorPickerDialog(Color.Red, { draft = it }, { saves++ }, {})
            }
        }
        val plane = ui.onNodeWithTag("picker_sv").performScrollTo()
        plane.performTouchInput { down(percentOffset(.25f, .25f)) }
        ui.runOnIdle { assertTrue(draft.red > draft.green); assertTrue(draft.green > 0f); assertEquals(0, saves) }
        val before = draft
        plane.performTouchInput { moveTo(percentOffset(.8f, .65f)) }
        ui.runOnIdle { assertNotEquals(before, draft); assertTrue(draft.red < before.red) }
        plane.performTouchInput { up() }
        val inset = with(ui.density) { androidx.compose.ui.unit.Dp(12f).toPx() }
        plane.performTouchInput { click(Offset(inset, inset)) }
        ui.runOnIdle { assertEquals(Color.White, draft) }
        plane.performTouchInput { click(Offset(width - inset, inset)) }
        ui.runOnIdle { assertEquals(Color.Red, draft) }
        plane.performTouchInput { click(Offset(width / 2f, height - inset)) }
        ui.runOnIdle { assertEquals(Color.Black, draft) }
        // Verify the field actually renders the red/white/black gradients, beyond state assertions.
        val bitmap = plane.captureToImage().asAndroidBitmap()
        assertTrue(android.graphics.Color.red(bitmap.getPixel(bitmap.width / 2, bitmap.height / 8)) > 180)
        assertTrue(android.graphics.Color.green(bitmap.getPixel(bitmap.width / 8, bitmap.height / 8)) > 150)
        assertTrue(android.graphics.Color.red(bitmap.getPixel(bitmap.width / 2, bitmap.height * 7 / 8)) < 60)
        shot("light")
    }

    @Test fun hueSupportsTouchAccessibilityKeyboardAndSurvivesAchromaticHex() {
        var draft = Color.Red
        ui.setContent { MaterialTheme(darkColorScheme()) { ColorPickerDialog(Color.Red, { draft = it }, {}, {}) } }
        val hue = ui.onNodeWithTag("picker_hue").performScrollTo()
        hue.performTouchInput { click(center) }
        ui.runOnIdle { assertEquals(Color.Cyan.toArgb(), draft.toArgb()) }
        set("picker_hue", 240f)
        hex("#808080")
        assertEquals(240f, value("picker_hue"), .01f)
        set("picker_saturation", 100f); set("picker_brightness", 100f)
        ui.runOnIdle { assertEquals(Color.Blue, draft) }
        hex("#000000")
        assertEquals(240f, value("picker_hue"), .01f)
        set("picker_saturation", 100f); set("picker_brightness", 100f)
        ui.runOnIdle { assertEquals(Color.Blue, draft) }
        hue.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        hue.performKeyInput { keyDown(Key.MoveHome); keyUp(Key.MoveHome) }
        assertEquals(0f, value("picker_hue"), .01f)
        hue.performKeyInput { keyDown(Key.DirectionRight); keyUp(Key.DirectionRight) }
        assertEquals(1f, value("picker_hue"), .01f)
        shot("dark")
    }

    @Test fun malformedHexCannotSaveAndManualPasteAcceptsOnlyCompleteRgb() {
        var draft = Color.Red
        var saved: Color? = null
        ui.setContent { MaterialTheme { ColorPickerDialog(Color.Red, { draft = it }, { saved = it }, {}) } }
        for (invalid in listOf("#12", "#12GG00", "1234567", "#１２３４５６", "#12345678")) {
            hex(invalid)
            button(R.string.save).assertIsNotEnabled()
            ui.runOnIdle { assertEquals(Color.Red, draft); assertNull(saved) }
        }
        hex(" aBcDeF ")
        ui.onNodeWithTag("picker_hex").assertTextContains("#ABCDEF")
        button(R.string.save).assertIsEnabled()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        var prior: ClipData? = null
        ui.runOnIdle { prior = clipboard.primaryClip; clipboard.setPrimaryClip(ClipData.newPlainText("color", "#1565c0")) }
        try {
            ui.onNodeWithTag("picker_paste").performScrollTo().performClick()
            ui.runOnIdle { assertEquals(Color(0xFF1565C0), draft) }
            ui.onNodeWithTag("picker_copy").performClick()
            ui.runOnIdle { assertEquals("#1565C0", clipboard.primaryClip!!.getItemAt(0).text.toString()) }
            ui.runOnIdle { clipboard.setPrimaryClip(ClipData.newPlainText("invalid color", "not a color")) }
            ui.onNodeWithTag("picker_paste").performClick()
            button(R.string.save).assertIsNotEnabled()
            ui.runOnIdle { assertEquals(Color(0xFF1565C0), draft) }
            hex("#123456")
            button(R.string.save).performClick()
            ui.runOnIdle { assertEquals(Color(0xFF123456), saved) }
        } finally {
            ui.runOnIdle { prior?.let(clipboard::setPrimaryClip) ?: clipboard.clearPrimaryClip() }
        }
    }

    @Test fun swatchSelectionResetAndCancelRetainOpeningColor() {
        var visible by mutableStateOf(true)
        var draft by mutableStateOf(Color(0xFF6650A4))
        var saves = 0
        ui.setContent { MaterialTheme { if (visible) ColorPickerDialog(Color(0xFF6650A4), { draft = it },
            { saves++; visible = false }, { draft = Color(0xFF6650A4); visible = false }) } }
        val swatch = ui.onNodeWithTag("picker_swatch_#1565C0")
        // Bring the horizontal strip into the vertical viewport before scrolling within it.
        swatch.onParent().performScrollTo()
        swatch.performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        ui.onNodeWithTag("picker_swatch_#6650A4").assertIsNotSelected()
        ui.runOnIdle { assertEquals(Color(0xFF1565C0), draft) }
        ui.onNodeWithTag("picker_reset").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(Color(0xFF6650A4), draft) }
        hex("#123456")
        button(R.string.cancel).performClick()
        ui.onNodeWithTag("palette_color_picker").assertDoesNotExist()
        ui.runOnIdle { assertEquals(Color(0xFF6650A4), draft); assertEquals(0, saves) }
    }

    @Test fun largeFontRtlAndKeyboardKeepFooterReachable() {
        var saved: Color? = null
        ui.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f),
                LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(darkColorScheme(background = Color.Black)) {
                    ColorPickerDialog(Color(0xFF6650A4), {}, { saved = it }, {})
                }
            }
        }
        button(R.string.cancel).assertIsDisplayed()
        button(R.string.save).assertIsDisplayed()
        shot("large-rtl")
        ui.onNodeWithTag("picker_hex").performScrollTo().performClick().performTextReplacement("#E65100")
        ui.waitForIdle()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        ui.onNodeWithTag("picker_hex").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue("Hex stays left-to-right inside an RTL page",
            layout.getBoundingBox(0).left < layout.getBoundingBox(1).left)
        button(R.string.save).assertIsDisplayed()
        button(R.string.cancel).assertIsDisplayed()
        shot("large-rtl-ime")
        button(R.string.save).performClick()
        ui.runOnIdle { assertEquals(Color(0xFFE65100), saved) }
    }

    @Test fun draftRestoresAndSystemBackCancelsWithoutCommit() {
        var visible by mutableStateOf(true)
        var saves = 0
        var cancels = 0
        val restoration = StateRestorationTester(ui)
        restoration.setContent { MaterialTheme { if (visible) ColorPickerDialog(Color.Red, {}, { saves++ },
            { cancels++; visible = false }) } }
        hex("#25936A")
        restoration.emulateSavedInstanceStateRestore()
        ui.onNodeWithTag("picker_hex").assertTextContains("#25936A")
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        ui.waitForIdle()
        ui.onNodeWithTag("palette_color_picker").assertDoesNotExist()
        ui.runOnIdle { assertEquals(0, saves); assertEquals(1, cancels) }
    }
}
