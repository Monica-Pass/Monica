package takagi.ru.monica.ui

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.GeneratorPreferences
import takagi.ru.monica.ui.components.CredentialGeneratorSheet
import takagi.ru.monica.ui.components.GeneratorSuggestion
import java.io.File

class CredentialGeneratorSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var applied: String? = null
    private var dismissed = false
    @Test fun fullHeightEmailAliasDownDragHasNoBackwardJump() {
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        val scale = InstrumentationRegistry.getArguments().getString("dragScale")?.toFloat() ?: 1f
        show(username = true, scale = scale, suggestions = listOf(
            GeneratorSuggestion("Email", "synthetic@example.invalid"),
            GeneratorSuggestion("Phone", "12345678900"),
            GeneratorSuggestion("Email", "second@example.invalid")))
        awaitResult(); mode("EMAIL")
        compose.onNodeWithTag("credential_generator_scroll").performScrollToNode(hasTestTag("generator_kind_EMAIL"))
        compose.waitForIdle()
        captureWindow("drag-before")
        val root = compose.onNode(isRoot() and hasAnyDescendant(hasTestTag("credential_generator_scroll")))
        val sheet = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        val trace = org.json.JSONArray()
        fun sample(): Float {
            val pane = sheet.fetchSemanticsNode().boundsInRoot
            val body = compose.onNodeWithTag("credential_generator_scroll").fetchSemanticsNode().boundsInRoot
            val mode = compose.onNodeWithTag("generator_kind_EMAIL").fetchSemanticsNode().boundsInRoot
            val scroll = compose.onNodeWithTag("credential_generator_scroll").fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
            trace.put(org.json.JSONObject().put("sheetTop", pane.top).put("sheetHeight", pane.height)
                .put("bodyTop", body.top).put("modeTop", mode.top).put("scroll", scroll.value())
                .put("maxScroll", scroll.maxValue()))
            return pane.top
        }
        compose.mainClock.autoAdvance = false
        try {
            val start = root.fetchSemanticsNode().boundsInRoot.let {
                Offset(sheet.fetchSemanticsNode().boundsInRoot.left + 12f, it.height * .60f)
            }
            val initialTop = sample()
            var previous = initialTop
            root.performTouchInput { down(start) }
            repeat(32) { step ->
                root.performTouchInput { moveTo(start + Offset(0f, (step + 1) * 5f), delayMillis = 16) }
                compose.mainClock.advanceTimeByFrame()
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                val top = sample()
                assertTrue("Sheet moved backwards during downward drag: $previous -> $top", top >= previous - 2f)
                previous = top
            }
            assertTrue("The drag must actually move the sheet", previous > initialTop + 50f)
            captureWindow("drag-held")
            repeat(8) {
                compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
                val top = sample()
                assertTrue("Sheet snapped back while the pointer was held: $previous -> $top", top >= previous - 2f)
                previous = top
            }
            root.performTouchInput { up() }
        } finally {
            File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "sheet-drag-trace.json")
                .writeText(trace.toString())
            compose.mainClock.autoAdvance = true
        }
    }
    private fun show(username: Boolean = false, prefs: GeneratorPreferences = GeneratorPreferences(), large: Boolean = false, suggestions: List<GeneratorSuggestion>? = null, scale: Float = 1f, rtl: Boolean = false, motion: Boolean = true, motionState: State<Boolean>? = null) {
        compose.runOnUiThread {
            compose.activity.setTurnScreenOn(true)
            compose.activity.setShowWhenLocked(true)
            compose.activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, if (large) 2f else 1f),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides (motionState?.value ?: motion)) {
                MaterialTheme(colorScheme = if (large) darkColorScheme() else lightColorScheme()) {
                    CredentialGeneratorSheet(username, suggestions ?: listOf(GeneratorSuggestion("Fixture", if (username) "sample@example.com" else "test-template-secret")),
                        prefs, { dismissed = true }, { applied = it })
                }
            }
        }
    }
    private fun result(): String = compose.onNodeWithTag("generator_result").fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    private fun awaitResult() { compose.waitUntil(10_000) {
        compose.onAllNodesWithTag("generator_result").fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.any { it.text.isNotEmpty() } == true && compose.onAllNodesWithTag("generator_apply").fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == false
    } }
    private fun node(tag: String) = compose.onNodeWithTag(tag).performScrollTo()
    private fun mode(name: String) {
        node("generator_kind_$name").performClick(); awaitResult()
    }
    private fun capture(name: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "generator-ui").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            compose.onNodeWithTag("credential_generator_scroll").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun longPasswordAndLargeFontRemainUsableAndTemplatesShowPlaintext() {
        show(prefs = GeneratorPreferences(symbolLength = 128), large = true); awaitResult()
        assertEquals(128, result().length)
        node("generator_suggestions"); compose.onNodeWithText("test-template-secret").assertExists()
        capture("password-dark-large")
        val expected = result(); node("generator_apply").performClick(); assertEquals(expected, applied)
        node("generator_suggestions").assertIsDisplayed()
        compose.onNodeWithTag("generator_suggestion_0").performClick()
        compose.waitUntil(5_000) { applied == "test-template-secret" }
        node("generator_symbols").assertIsDisplayed()
        capture("password-options-dark-large")
        for (label in listOf("A-Z", "a-z", "0-9", "!@#")) {
            compose.onNodeWithText(label, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
                    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); action(layouts)
                    val layout = layouts.single()
                    assertFalse(layout.multiParagraph.didExceedMaxLines)
                    assertEquals(2f, layout.layoutInput.density.fontScale, .001f)
                    for (line in 0 until layout.lineCount) {
                        assertFalse(layout.isLineEllipsized(line))
                        assertTrue(layout.getLineLeft(line) >= -1f)
                        assertTrue(layout.getLineRight(line) <= layout.size.width + 1f)
                        assertTrue(layout.getLineTop(line) >= -1f)
                        assertTrue(layout.getLineBottom(line) <= layout.size.height + 1f)
                    }
                    assertEquals(label.length, layout.getLineEnd(layout.lineCount - 1))
                }
        }
        node("generator_length_value").assertTextEquals("128")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); action(layouts)
                val layout = layouts.single()
                assertFalse(layout.multiParagraph.didExceedMaxLines)
                assertEquals(3, layout.getLineEnd(layout.lineCount - 1))
                for (line in 0 until layout.lineCount) {
                    assertFalse(layout.isLineEllipsized(line))
                    assertTrue(layout.getLineLeft(line) >= -1f)
                    assertTrue(layout.getLineRight(line) <= layout.size.width + 1f)
                    assertTrue(layout.getLineTop(line) >= -1f)
                    assertTrue(layout.getLineBottom(line) <= layout.size.height + 1f)
                }
            }
    }
    @Test fun invalidCharacterSelectionCannotApplyStaleResult() {
        show(); awaitResult(); capture("password-light")
        listOf("upper", "lower", "numbers", "symbols").forEach { node("generator_$it").performClick() }
        node("generator_apply").assertIsNotEnabled(); compose.onNodeWithTag("generator_error").assertExists()
        assertNull(applied)
        node("generator_lower").performClick(); awaitResult(); assertTrue(result().all { it in 'a'..'z' })
        val before = result(); node("generator_refresh").performClick(); awaitResult(); assertNotEquals(before, result())
    }
    @Test fun usernameAndEmailAliasUseExplicitInput() {
        show(username = true); awaitResult(); assertTrue(result().matches(Regex("[a-z0-9]{12}")))
        mode("EMAIL"); assertTrue(result().matches(Regex("sample\\+[a-z0-9]{5}@example\\.com")))
        node("generator_email").performTextReplacement("person@example.org"); awaitResult()
        assertTrue(result().matches(Regex("person\\+[a-z0-9]{5}@example\\.org")))
        node("generator_apply").performClick(); assertEquals(result(), applied)
        capture("username-email")
        node("generator_email").performTextReplacement("invalid")
        node("generator_apply").assertIsNotEnabled()
    }
    @Test fun pinAndPhraseSwitchAndLengthControlsRegenerate() {
        show(); awaitResult(); mode("PIN"); assertTrue(result().matches(Regex("[0-9]{6}"))); capture("pin")
        node("generator_length_increase").performClick(); awaitResult(); assertEquals(7, result().length)
        mode("PHRASE"); assertEquals(5, result().split('-').size); capture("phrase")
        node("generator_length_decrease").performClick(); awaitResult(); assertEquals(4, result().split('-').size)
    }
    @Test fun draggingRetainsResultAndSliderPositionUntilRelease() {
        show(username = true); awaitResult()
        val before = result()
        val slider = node("generator_length_slider")
        val top = slider.fetchSemanticsNode().boundsInRoot.top
        slider.performTouchInput { down(center); moveTo(centerRight, delayMillis = 500) }
        compose.waitForIdle()
        assertEquals(before, result())
        compose.onNodeWithTag("generator_apply").assertIsNotEnabled()
        assertEquals(top, slider.fetchSemanticsNode().boundsInRoot.top, 1f)
        slider.performTouchInput { up() }
        awaitResult()
        assertEquals(32, result().length)
        assertEquals(top, slider.fetchSemanticsNode().boundsInRoot.top, 1f)
        capture("drag-released")
    }

    @Test fun longPasswordShrinksTextWithinFixedCard() {
        show(prefs = GeneratorPreferences(symbolLength = 12)); awaitResult()
        val slider = node("generator_length_slider")
        val top = slider.fetchSemanticsNode().boundsInRoot.top
        slider.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(128f) }
        awaitResult()
        assertEquals(128, result().length)
        assertEquals(top, slider.fetchSemanticsNode().boundsInRoot.top, 1f)
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("generator_result").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.single().layoutInput.style.fontSize.value < 24f)
        val layout = layouts.single()
        if (layout.layoutInput.density.fontScale <= 1f) {
            assertTrue("Normal-size text must fit the capped viewport", layout.size.height <= 96f * compose.density.density + 1f)
        } else if (layout.size.height > 96f * compose.density.density) {
            assertEquals("Accessibility overflow must first reach the readable minimum", 12f, layout.layoutInput.style.fontSize.value, .01f)
        }
        capture("password-auto-fit")
    }

    private fun verifySuggestionHeight(username: Boolean, large: Boolean) {
        val full = "long-account-value-".repeat(24)
        val suggestions = (0 until 12).map { index ->
            GeneratorSuggestion(if (index < 6) "Preset" else "A much longer saved suggestion label", if (index < 6) "short" else full)
        }
        show(username = username, large = large, suggestions = suggestions)
        awaitResult()
        val row = node("generator_suggestions")
        val height = row.getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val controlsTop = compose.onNodeWithTag("generator_length_slider").getUnclippedBoundsInRoot().top
        val shortHeight = compose.onNodeWithTag("generator_suggestion_0").getUnclippedBoundsInRoot().let { it.bottom - it.top }
        row.performScrollToIndex(11)
        compose.waitForIdle()
        assertEquals(height, row.getUnclippedBoundsInRoot().let { it.bottom - it.top })
        assertEquals(controlsTop, compose.onNodeWithTag("generator_length_slider").getUnclippedBoundsInRoot().top)
        assertEquals(shortHeight, compose.onNodeWithTag("generator_suggestion_11").getUnclippedBoundsInRoot().let { it.bottom - it.top })
        capture(if (large) "suggestions-large" else "suggestions-username")
        compose.onNodeWithTag("generator_suggestion_11").performClick()
        compose.runOnIdle { assertEquals(full, applied) }
        row.performScrollToIndex(0)
        assertEquals(height, row.getUnclippedBoundsInRoot().let { it.bottom - it.top })
        assertEquals(controlsTop, compose.onNodeWithTag("generator_length_slider").getUnclippedBoundsInRoot().top)
    }
    @Test fun usernameSuggestionsKeepHeightWhenScrolling() = verifySuggestionHeight(username = true, large = false)
    @Test fun passwordSuggestionsKeepHeightAtDoubleFontScale() = verifySuggestionHeight(username = false, large = true)

    private fun captureWindow(name: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try { File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "account-generator-$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        } } finally { bitmap.recycle() }
    }

    @Test fun expressiveModesRespectFontScaleAndSelectionDoesNotApply() {
        show(username = true, large = true, scale = 1.3f); awaitResult()
        val before = result()
        node("generator_kind_USERNAME").assertIsSelected()
        node("generator_kind_EMAIL").assertIsDisplayed()
        captureWindow("modes-large")
        val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(takagi.ru.monica.R.string.cg_email_alias)
        compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("generator_kind_EMAIL")), useUnmergedTree = true)
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); action(layouts)
                val layout = layouts.single()
                assertEquals(2f, layout.layoutInput.density.fontScale, .001f)
                assertFalse(layout.multiParagraph.didExceedMaxLines)
                assertEquals(layout.layoutInput.text.length, layout.getLineEnd(layout.lineCount - 1))
                for (line in 0 until layout.lineCount) {
                    assertFalse(layout.isLineEllipsized(line))
                    assertTrue(layout.getLineLeft(line) >= -1f)
                    assertTrue(layout.getLineRight(line) <= layout.size.width + 1f)
                    assertTrue(layout.getLineBottom(line) <= layout.size.height + 1f)
                }
            }
        assertNull(applied); assertEquals(before, result())
        mode("EMAIL"); node("generator_kind_EMAIL").assertIsSelected()
        assertNull(applied); assertTrue(result().startsWith("sample+"))
        node("generator_apply").performClick(); assertEquals(result(), applied)
    }

    @Test fun compactRtlKeepsAllPasswordModesAndUseAction() {
        show(scale = .9f, rtl = true); awaitResult()
        for (kind in listOf("SYMBOL", "PHRASE", "PIN")) node("generator_kind_$kind").assertIsDisplayed()
        captureWindow("modes-rtl")
        mode("PIN"); assertTrue(result().matches(Regex("[0-9]{6}")))
        node("generator_apply").performClick(); assertEquals(result(), applied)
    }

    @Test fun systemBackDismissesWithoutApplyingGeneratedValue() {
        show(); awaitResult(); assertNull(applied)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitUntil { dismissed }; assertNull(applied)
    }

    @Test fun integratedMinimumControlsRetainValuesAcrossCharacterToggle() {
        show(); awaitResult()
        repeat(3) { node("generator_upper_increase").performClick() }
        awaitResult(); node("generator_upper_value").assertTextEquals("3")
        node("generator_upper").performClick(); awaitResult()
        assertTrue(result().none { it.isUpperCase() })
        node("generator_upper").performClick(); awaitResult()
        node("generator_upper_value").assertTextEquals("3")
        assertTrue(result().count { it.isUpperCase() } >= 3)
        captureWindow("minimum-controls")
    }

    @Test fun allMinimumCountsApplyAndExcessBlocksUseWithoutLosingValues() {
        show(); awaitResult()
        for (kind in listOf("upper", "lower", "numbers", "symbols")) {
            repeat(2) { node("generator_${kind}_increase").performClick() }
            node("generator_$kind").assertIsOn()
            node("generator_${kind}_value").assertTextEquals("2")
        }
        awaitResult()
        repeat(5) { node("generator_upper_increase").performClick() }
        node("generator_apply").assertIsNotEnabled(); assertNull(applied)
        node("generator_upper").performClick(); awaitResult()
        assertTrue(result().none { it.isUpperCase() })
        node("generator_upper").performClick()
        node("generator_apply").assertIsNotEnabled()
        node("generator_upper_value").assertTextEquals("7")
        node("generator_upper_decrease").performClick(); awaitResult()
        val value = result()
        assertEquals(12, value.length)
        assertEquals(6, value.count { it.isUpperCase() })
        assertEquals(2, value.count { it.isLowerCase() })
        assertEquals(2, value.count { it.isDigit() })
        assertEquals(2, value.count { !it.isLetterOrDigit() })
        captureWindow("all-minimum-counts")
        node("generator_apply").performClick(); assertEquals(value, applied)
    }

    @Test fun disablingMotionDuringRefreshReturnsToRest() {
        val enabled = mutableStateOf(true)
        show(username = true, suggestions = emptyList(), motionState = enabled); awaitResult()
        node("generator_refresh")
        val output = compose.onNodeWithTag("generator_result")
        val restingWidth = output.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("generator_refresh").performClick()
            repeat(2) { compose.mainClock.advanceTimeByFrame() }
            assertTrue(output.fetchSemanticsNode().boundsInRoot.width < restingWidth - 1f)
            compose.runOnUiThread { enabled.value = false }
            repeat(3) { compose.mainClock.advanceTimeByFrame() }
            assertEquals(restingWidth, output.fetchSemanticsNode().boundsInRoot.width, 1f)
            compose.mainClock.advanceTimeBy(400)
            assertEquals(restingWidth, output.fetchSemanticsNode().boundsInRoot.width, 1f)
        } finally { compose.mainClock.autoAdvance = true }
        awaitResult(); node("generator_apply").performClick(); assertEquals(result(), applied)
    }

    private fun verifyRefreshMotion(enabled: Boolean) {
        show(username = true, suggestions = emptyList(), motion = enabled); awaitResult()
        node("generator_refresh")
        val resultNode = compose.onNodeWithTag("generator_result")
        val beforeWidth = resultNode.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("generator_refresh").performClick()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeByFrame()
            val duringWidth = resultNode.fetchSemanticsNode().boundsInRoot.width
            if (enabled) assertTrue("Refresh should visibly scale the result during the spring", duringWidth < beforeWidth - 1f)
            else assertEquals(beforeWidth, duringWidth, 1f)
            compose.mainClock.advanceTimeBy(1200)
            assertEquals(beforeWidth, resultNode.fetchSemanticsNode().boundsInRoot.width, 1f)
        } finally { compose.mainClock.autoAdvance = true }
        awaitResult(); assertNull(applied)
        node("generator_apply").performClick(); assertEquals(result(), applied)
    }
    @Test fun refreshSpringHasIntermediateFrameAndSettles() = verifyRefreshMotion(true)
    @Test fun disabledMotionKeepsResultStationaryAndUseWorks() = verifyRefreshMotion(false)
}
