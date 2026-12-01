package takagi.ru.monica.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.screens.CustomColorEditor
import takagi.ru.monica.ui.screens.PaletteGallery

class PaletteLivePreviewTest {
    @get:Rule val ui = createComposeRule()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = ctx.getString(id)
    private fun tap(id: Int) = ui.onNodeWithText(text(id)).performClick()
    private fun open() = ui.onNodeWithText(text(R.string.ocean_blue_scheme)).performClick()
    private fun contrast(value: Float) = ui.onNodeWithContentDescription(text(R.string.palette_contrast))
        .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
    private fun dialogButton(id: Int) = ui.onNode(hasText(text(id)) and
        hasAnyAncestor(hasTestTag("palette_color_picker"))).performClick()
    private fun paint(tag: String, color: Color) {
        val bitmap = ui.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        if (InstrumentationRegistry.getArguments().getString("paletteFrames") == "true") {
            java.io.File(ctx.cacheDir, "live-${tag}-${color.toArgb().toUInt().toString(16)}.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { screen ->
                java.io.File(ctx.cacheDir, "live-screen-${tag}-${color.toArgb().toUInt().toString(16)}.png").outputStream().use {
                    screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                screen.recycle()
            }
        }
        val wanted = color.toArgb()
        var pixels = 0
        for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) {
            if (bitmap.getPixel(x, y) == wanted) pixels++
        }
        assertTrue("$tag must actually paint ${wanted.toUInt().toString(16)}, found $pixels pixels", pixels > 10)
    }
    private fun base(settings: AppSettings) = basePalette(ctx, settings.themeMode == ThemeMode.DARK,
        settings.oledPureBlackEnabled, settings.colorScheme, settings.customPrimaryColor,
        settings.customSecondaryColor, settings.customTertiaryColor, settings.customNeutralColor,
        settings.customNeutralVariantColor)

    @Test fun sheetAndGalleryFollowDraftAndSaveDoesNotFlashBeforePersistenceArrives() {
        var settings by mutableStateOf(AppSettings(colorScheme = ColorScheme.OCEAN_BLUE,
            themeMode = ThemeMode.LIGHT, reduceAnimations = true))
        var accepted: PaletteTuning? = null
        ui.setContent { MaterialTheme { PaletteGallery(settings, {}, { _, v -> accepted = v }, {}, {}) } }
        val original = base(settings)
        open()
        val slider = ui.onNodeWithContentDescription(text(R.string.palette_contrast))
        slider.performTouchInput { down(center); moveTo(percentOffset(0.85f, 0.5f)) }
        val liveContrast = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current.toInt()
        assertTrue("Dragging must update before the finger is released", liveContrast > 0)
        paint("palette_editor_footer", tunePalette(original, PaletteTuning(contrast = liveContrast)).surfaceContainer)
        ui.runOnIdle { assertNull(accepted) }
        slider.performTouchInput { up() }
        tap(R.string.palette_vivid)
        tap(R.string.palette_invert)
        val draft = PaletteTuning(PaletteStyle.VIVID, liveContrast, true)
        val colors = tunePalette(original, draft)
        assertNotEquals(original.surfaceContainer, colors.surfaceContainer)
        paint("palette_editor_footer", colors.surfaceContainer)
        paint("palette_editor", colors.primary)
        ui.runOnIdle { assertTrue(settings.paletteAdjustments.isEmpty()); assertNull(accepted) }
        tap(R.string.save)
        ui.onNodeWithTag("palette_editor").assertDoesNotExist()
        paint("palette_gallery", colors.background)
        ui.runOnIdle { assertEquals(draft, accepted) }
        // Simulate the asynchronous preference flow receiving the accepted value later.
        ui.runOnIdle { settings = settings.copy(paletteAdjustments = mapOf(ColorScheme.OCEAN_BLUE to draft)) }
        paint("palette_gallery", colors.background)
        open()
        ui.onNodeWithContentDescription(text(R.string.reset_custom_colors)).performClick()
        paint("palette_editor_footer", original.surfaceContainer)
        tap(R.string.cancel)
        paint("palette_gallery", colors.background)
        ui.runOnIdle { assertEquals(draft, settings.paletteAdjustments[ColorScheme.OCEAN_BLUE]) }
    }

    @Test fun nestedPrimaryPickerChangesLiveAndCancelRestoresOnlyItsDraft() {
        var settings by mutableStateOf(AppSettings(colorScheme = ColorScheme.OCEAN_BLUE,
            themeMode = ThemeMode.DARK, oledPureBlackEnabled = true, reduceAnimations = true))
        ui.setContent { MaterialTheme { PaletteGallery(settings, {}, { p, v ->
            settings = settings.copy(paletteAdjustments = settings.paletteAdjustments + (p to v))
        }, {}, {}) } }
        open(); contrast(30f); tap(R.string.primary_color)
        ui.onNode(hasSetTextAction()).performTextReplacement("#E65100")
        val changed = tunePalette(base(settings), PaletteTuning(contrast = 30, primary = 0xffe65100.toInt()))
        paint("palette_color_picker", changed.primary)
        ui.runOnIdle { assertTrue(settings.paletteAdjustments.isEmpty()) }
        // Drag hue without confirming the nested dialog, then cancel the entire nested change.
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo) and hasAnyAncestor(hasTestTag("palette_color_picker")))[0]
            .performSemanticsAction(SemanticsActions.SetProgress) { it(190f) }
        dialogButton(R.string.cancel)
        paint("palette_editor_footer", tunePalette(base(settings), PaletteTuning(contrast = 30)).surfaceContainer)
        tap(R.string.save)
        ui.runOnIdle { assertEquals(PaletteTuning(contrast = 30), settings.paletteAdjustments[ColorScheme.OCEAN_BLUE]) }
        open(); tap(R.string.primary_color)
        ui.onNode(hasSetTextAction()).performTextReplacement("#1B5E20")
        dialogButton(R.string.save)
        tap(R.string.cancel)
        ui.runOnIdle { assertNull(settings.paletteAdjustments.getValue(ColorScheme.OCEAN_BLUE).primary) }
        paint("palette_gallery", Color.Black)
    }

    @Test fun customSeedsThemeTheEditorAndPickerBeforeApplyAndCancelReverts() {
        var settings by mutableStateOf(AppSettings(colorScheme = ColorScheme.CUSTOM,
            themeMode = ThemeMode.LIGHT, reduceAnimations = true))
        var applied = 0
        ui.setContent { MaterialTheme { CustomColorEditor(settings, {}) { p,s,t,n,v ->
            applied++
            settings = settings.copy(customPrimaryColor=p, customSecondaryColor=s,
                customTertiaryColor=t, customNeutralColor=n, customNeutralVariantColor=v)
        } } }
        ui.onNodeWithText(text(R.string.primary_color)).performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("#E65100")
        val changedSettings = settings.copy(customPrimaryColor = 0xffe65100)
        paint("palette_color_picker", base(changedSettings).primary)
        ui.runOnIdle { assertEquals(0, applied) }
        dialogButton(R.string.cancel)
        ui.onNodeWithText(text(R.string.apply_custom_colors)).performScrollTo().performClick()
        ui.runOnIdle { assertEquals(1, applied); assertEquals(0xff6650a4, settings.customPrimaryColor) }
        ui.onNodeWithText(text(R.string.primary_color)).performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("#E65100")
        dialogButton(R.string.save)
        ui.onNodeWithText(text(R.string.apply_custom_colors)).performScrollTo().performClick()
        ui.runOnIdle { assertEquals(2, applied); assertEquals(0xffe65100, settings.customPrimaryColor) }
    }

    @Test fun reducedMotionAndAmoledApplyDraftOnNextFrameAndDismissRestores() {
        val settings = AppSettings(colorScheme = ColorScheme.OCEAN_BLUE, themeMode = ThemeMode.DARK,
            oledPureBlackEnabled = true, reduceAnimations = true)
        var saves = 0
        ui.setContent { MaterialTheme { PaletteGallery(settings, {}, { _, _ -> saves++ }, {}, {}) } }
        open()
        ui.onNodeWithContentDescription(text(R.string.palette_contrast)).assertExists()
        ui.mainClock.autoAdvance = false
        contrast(-65f)
        ui.mainClock.advanceTimeByFrame()
        paint("palette_editor_footer", tunePalette(base(settings), PaletteTuning(contrast = -65)).surfaceContainer)
        ui.mainClock.autoAdvance = true
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        ui.waitForIdle()
        ui.onNodeWithTag("palette_editor").assertDoesNotExist()
        paint("palette_gallery", Color.Black)
        ui.runOnIdle { assertEquals(0, saves) }
        open()
        paint("palette_editor_footer", base(settings).surfaceContainer)
    }
    @Test fun largeTextDraftAnimatesThroughVisibleColorsAndRemainsScrollable() {
        val settings = AppSettings(colorScheme = ColorScheme.OCEAN_BLUE, themeMode = ThemeMode.LIGHT)
        ui.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(density.density, 1.5f)) {
                MaterialTheme { PaletteGallery(settings, {}, { _, _ -> }, {}, {}) }
            }
        }
        open()
        val original = base(settings).surfaceContainer
        paint("palette_editor_footer", original)
        ui.mainClock.autoAdvance = false
        contrast(100f)
        ui.mainClock.advanceTimeBy(128)
        val frame = ui.onNodeWithTag("palette_editor_footer").captureToImage().asAndroidBitmap().getPixel(2, 2)
        val target = tunePalette(base(settings), PaletteTuning(contrast = 100)).surfaceContainer
        assertNotEquals("A live edit must show an intermediate frame", original.toArgb(), frame)
        assertNotEquals("Animation must not jump immediately to its final color", target.toArgb(), frame)
        ui.mainClock.advanceTimeBy(400)
        paint("palette_editor_footer", target)
        ui.mainClock.autoAdvance = true
        ui.onNodeWithText(text(R.string.primary_color)).performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("#E65100")
        dialogButton(R.string.cancel)
        tap(R.string.cancel)
        paint("palette_gallery", base(settings).background)
    }

}
