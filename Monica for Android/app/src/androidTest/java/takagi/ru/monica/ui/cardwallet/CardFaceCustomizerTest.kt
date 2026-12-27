package takagi.ru.monica.ui.cardwallet

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import takagi.ru.monica.data.model.CardFaceLayout
import takagi.ru.monica.data.model.CardWalletDataCodec
import org.junit.Assert.assertTrue
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.ui.theme.MonicaTheme

@RunWith(AndroidJUnit4::class)
class CardFaceCustomizerTest {
    @get:Rule val compose = createComposeRule()
    private val appContext get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val configuration get() = Configuration(appContext.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
    private val editorConfiguration by lazy { mutableStateOf(configuration) }
    private val previewContext get() = appContext.createConfigurationContext(configuration)
    private val applied = AtomicReference<CardFaceEditResult>()

    private fun SemanticsNodeInteraction.activate() =
        assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)

    private fun showEditor(withImage: Boolean = true) {
        val card = BankCardData("4242424242424242", "MONICA USER", "09", "29", bankName = "Monica", brand = "Visa")
        val bitmap = cover()
        val localized = previewContext
        compose.setContent {
            val pickerOwner = checkNotNull(LocalActivityResultRegistryOwner.current)
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalConfiguration provides editorConfiguration.value,
                LocalActivityResultRegistryOwner provides pickerOwner
            ) {
                MonicaTheme(darkTheme = false) {
                    CardFaceCustomizer(
                        title = "MONICA DAILY",
                        cardData = card,
                        initialConfig = if (withImage) CardFaceConfig("monica_card_face_0123456789abcdef.jpg") else null,
                        initialBitmap = bitmap.takeIf { withImage },
                        imageSelectionAllowed = true,
                        imageSelectionWarning = null,
                        onDismiss = {},
                        onApply = applied::set
                    )
                }
            }
        }
    }

    @Test
    fun numberOnlyAndBrandToggleAreSavedTogether() {
        showEditor()
        capture("all")
        compose.onNodeWithText(previewContext.getString(R.string.card_style_content)).activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_show_brand)).performScrollTo().activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_display_identifier, previewContext.getString(R.string.card_face_identifier_bank)))
            .performScrollTo().activate()
        scrollToTop()
        compose.onAllNodesWithText("MONICA DAILY").assertCountEquals(0)
        compose.onNodeWithText("••••  ••••  ••••  4242").assertIsDisplayed()
        capture("number")
        compose.onNodeWithText(previewContext.getString(R.string.save)).activate()
        compose.waitForIdle()
        val result = requireNotNull(applied.get())
        assertEquals(CardFaceDisplayMode.CARD_NUMBER_ONLY, result.config?.displayMode)
        assertFalse(requireNotNull(result.config).showBrandIcon)
    }

    @Test
    fun hiddenModeRemovesCardTextAndPreservesTheImageReference() {
        showEditor()
        compose.onNodeWithText(previewContext.getString(R.string.card_style_content)).activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_display_hidden)).performScrollTo().activate()
        scrollToTop()
        compose.onAllNodesWithText("MONICA DAILY").assertCountEquals(0)
        compose.onAllNodesWithText("••••  ••••  ••••  4242").assertCountEquals(0)
        capture("hidden")
        compose.onNodeWithText(previewContext.getString(R.string.save)).activate()
        compose.waitForIdle()
        val config = requireNotNull(applied.get()).config
        assertEquals(CardFaceDisplayMode.HIDDEN, config?.displayMode)
        assertEquals("monica_card_face_0123456789abcdef.jpg", config?.imageAttachmentName)
    }

    @Test fun tappingBuiltInArtworkReplacesAutoMatchAndKeepsTheFullCardVisible() {
        showEditor(withImage = false)
        val autoMatch = compose.onNodeWithText(previewContext.getString(R.string.card_style_match))
        autoMatch.assertIsOn()
        compose.onNodeWithContentDescription(previewContext.getString(R.string.card_face_stack_preview))
            .assertDoesNotExist()
        // In landscape the horizontal strip is below the fold of the vertical editor.
        compose.onNodeWithText(previewContext.getString(R.string.image_sources_choose)).performScrollTo()
        val sunset = compose.onNodeWithTag("wallet_template_strip_${WalletFaceTemplate.Sunset.ordinal}")
        sunset.performScrollTo().assertIsDisplayed().performTouchInput { click() }
        sunset.assertIsSelected()
        autoMatch.assertIsOff()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_processing)).assertDoesNotExist()
        compose.onNodeWithText(previewContext.getString(R.string.save)).assertIsEnabled()
        scrollToTop()
        compose.onNodeWithText("MONICA USER").assertIsDisplayed()
        capture("manual")
        val result = saveArtwork()
        assertFalse(requireNotNull(result.config).autoMatch)
        assertTrue(requireNotNull(result.imageBytes).isNotEmpty())
    }

    @Test fun builtInDesignCanHideTheCardholderAndProducesAnAttachment() {
        showEditor()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_templates)).performScrollTo().activate()
        compose.onNodeWithTag("wallet_template_0").performScrollTo().activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_style_content)).activate()
        compose.onNodeWithText(previewContext.getString(R.string.cardholder_name)).performScrollTo().activate()
        scrollToTop()
        compose.onAllNodesWithText("MONICA USER").assertCountEquals(0)
        val result = saveArtwork()
        assertTrue(requireNotNull(result.config).hideFooterStart)
        assertTrue(requireNotNull(result.imageBytes).isNotEmpty())
        assertEquals(1280, requireNotNull(result.previewBitmap).width)
    }

    @Test fun swipeGalleryThenTapLibraryAndReopenSelectedDesign() {
        showEditor(withImage = false)
        fun openGallery() {
            compose.onNodeWithText(previewContext.getString(R.string.card_face_templates))
                .performScrollTo().assertIsDisplayed().performTouchInput { click() }
        }
        fun tile(template: WalletFaceTemplate) = compose.onNodeWithTag("wallet_template_" + template.ordinal)
        openGallery()
        val transit = tile(WalletFaceTemplate.Transit)
        transit.performScrollTo().performTouchInput { click() }
        transit.assertDoesNotExist()
        openGallery()
        transit.assertIsSelected()
        val sunset = tile(WalletFaceTemplate.Sunset)
        sunset.performScrollTo().performTouchInput { click() }
        sunset.assertDoesNotExist()
        compose.onNodeWithTag("wallet_template_strip_" + WalletFaceTemplate.Sunset.ordinal).assertIsSelected()
        compose.onNodeWithTag("wallet_template_strip_" + WalletFaceTemplate.Transit.ordinal)
            .performScrollTo().performTouchInput { click() }
        openGallery()
        val library = tile(WalletFaceTemplate.Library)
        transit.assertIsSelected().performScrollTo().assertIsDisplayed()
        // Tap promptly after an upward swipe, without waiting for animations to settle.
        compose.mainClock.autoAdvance = false
        try {
            transit.performTouchInput {
                swipe(center, center.copy(y = center.y - height * 2.5f), durationMillis = 180)
            }
            compose.mainClock.advanceTimeBy(112)
            library.assertIsDisplayed().performTouchInput { click() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        library.assertDoesNotExist()
        compose.onNodeWithTag("wallet_template_strip_" + WalletFaceTemplate.Library.ordinal).assertIsSelected()
        openGallery()
        library.assertIsSelected()
        compose.onNodeWithTag("wallet_template_close").performTouchInput { click() }
        library.assertDoesNotExist()
        openGallery()
        library.assertIsSelected().performScrollTo().performTouchInput { click() }
        library.assertDoesNotExist()
        val saved = saveArtwork()
        assertTrue(requireNotNull(saved.imageBytes).isNotEmpty())
        val pixel = requireNotNull(saved.previewBitmap).getPixel(10, 10)
        assertTrue(Color.red(pixel) > Color.blue(pixel))
    }

    @Test fun builtInDesignCanBeSelectedFromAllTemplatesWhileAutoMatchIsOn() {
        showEditor(withImage = false)
        val autoMatch = compose.onNodeWithText(previewContext.getString(R.string.card_style_match))
        autoMatch.assertIsOn()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_templates)).performScrollTo().activate()
        val bank = compose.onNodeWithTag("wallet_template_" + WalletFaceTemplate.Bank.ordinal)
        bank.performScrollTo().activate()
        autoMatch.assertIsOff()
        compose.onNodeWithTag("wallet_template_strip_" + WalletFaceTemplate.Bank.ordinal).assertIsSelected()
        scrollToTop()
        compose.onNodeWithText("MONICA USER").assertIsDisplayed()
        val result = saveArtwork()
        assertFalse(requireNotNull(result.config).autoMatch)
        assertTrue(requireNotNull(result.imageBytes).isNotEmpty())
    }

    @Test fun reEnablingAutoMatchThenSwitchingTemplatesSavesOnlyTheLastChoice() {
        showEditor(withImage = false)
        val autoMatch = compose.onNodeWithText(previewContext.getString(R.string.card_style_match))
        val sunset = compose.onNodeWithTag("wallet_template_strip_" + WalletFaceTemplate.Sunset.ordinal)
        val dusk = compose.onNodeWithTag("wallet_template_strip_" + WalletFaceTemplate.Dusk.ordinal)
        sunset.performScrollTo().activate()
        autoMatch.assertIsOff().activate()
        autoMatch.assertIsOn()
        dusk.activate()
        dusk.assertIsSelected().activate()
        autoMatch.assertIsOff()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_processing)).assertDoesNotExist()
        val result = saveArtwork()
        assertFalse(requireNotNull(result.config).autoMatch)
        val bytes = requireNotNull(result.imageBytes)
        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val pixel = decoded.getPixel(10, 10)
        assertTrue(Color.blue(pixel) > Color.red(pixel))
    }

    private fun saveArtwork(): CardFaceEditResult {
        compose.onNodeWithText(previewContext.getString(R.string.save)).activate()
        compose.waitUntil(10_000) { applied.get() != null }
        return requireNotNull(applied.get())
    }

    @Test fun effectPercentageUpdatesWhenOnlyTheConfigurationLocaleChanges() {
        showEditor(withImage = false)
        compose.onNodeWithText(previewContext.getString(R.string.card_style_match)).activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_style_effects)).activate()
        val slider = compose.onNodeWithContentDescription(previewContext.getString(R.string.card_style_brightness))
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(82f) }
        fun assertPercentage(locale: Locale) {
            val expected = java.text.NumberFormat.getPercentInstance(locale).format(0.82)
            assertEquals(expected, slider.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        }
        assertPercentage(Locale.SIMPLIFIED_CHINESE)
        compose.runOnIdle {
            editorConfiguration.value = configuration.apply { setLocale(Locale.FRANCE) }
        }
        assertPercentage(Locale.FRANCE)
    }

    @Test fun layoutAndEffectsSaveWithoutAnImage() {
        showEditor(withImage = false)
        fun click(label: Int) = compose.onNodeWithText(previewContext.getString(label)).activate()
        fun adjust(label: Int, value: Float) {
            compose.onNodeWithContentDescription(previewContext.getString(label)).performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        }
        click(R.string.card_style_match)
        compose.onNodeWithText(previewContext.getString(R.string.card_style_match)).assertIsOff()
        click(R.string.card_style_effects)
        adjust(R.string.card_style_brightness, 82f)
        adjust(R.string.card_style_blur, 35f)
        click(R.string.card_style_content)
        compose.onNodeWithText(previewContext.getString(R.string.card_style_layout_poster)).performScrollTo().activate()
        adjust(R.string.card_style_weight, 750f)
        adjust(R.string.card_style_width, 80f)
        click(R.string.save)
        compose.waitForIdle()
        val result = requireNotNull(applied.get())
        assertEquals(null, result.imageBytes)
        val style = requireNotNull(result.config)
        assertEquals(CardFaceConfig(autoMatch = false, layout = CardFaceLayout.Poster,
            brightness = 82, blur = 35, weight = 750, width = 80), style)
        assertEquals(style, CardWalletDataCodec.parseCardFaceConfig(CardWalletDataCodec.encodeCardFaceConfig(style)))
    }

    @Test fun removingAnImageKeepsTheChosenLayout() {
        showEditor()
        compose.onNodeWithText(previewContext.getString(R.string.card_style_content)).activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_style_layout_ticket)).performScrollTo().activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_style_artwork)).activate()
        compose.onNodeWithText(previewContext.getString(R.string.card_face_remove)).performScrollTo().activate()
        compose.onNodeWithText(previewContext.getString(R.string.save)).activate()
        compose.waitForIdle()
        val result = requireNotNull(applied.get())
        assertEquals(null, result.previewBitmap)
        assertEquals(null, result.config?.imageAttachmentName)
        assertEquals(CardFaceLayout.Ticket, result.config?.layout)
    }

    @Test fun compatibilityBlurPreservesFlatTonesAndSoftensEdges() = kotlinx.coroutines.runBlocking<Unit> {
        val source = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK)
        Canvas(source).drawRect(32f, 0f, 64f, 32f, Paint().apply { color = Color.WHITE })
        val softened = blurCardBackground(source, 100)
        assertEquals(Color.BLACK, softened.getPixel(0, 0))
        assertEquals(Color.WHITE, softened.getPixel(63, 31))
        assertTrue(Color.red(softened.getPixel(31, 16)) in 1..127)
        assertEquals(Color.BLACK, source.getPixel(31, 16))
    }

    private fun scrollToTop() {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -10_000f) }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        // Compose can only capture dialog windows on Android 9 and newer.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        compose.waitForIdle()
        val image = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        val directory = File(appContext.cacheDir, "card-face-review").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun cover(): Bitmap = Bitmap.createBitmap(1280, 807, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply {
            drawPaint(Paint().apply {
                shader = LinearGradient(0f, 0f, 1280f, 807f, Color.rgb(18, 63, 88), Color.rgb(73, 154, 163), Shader.TileMode.CLAMP)
            })
            drawCircle(1150f, 40f, 580f, Paint().apply { color = Color.argb(48, 189, 230, 223) })
            drawCircle(1190f, -80f, 420f, Paint().apply { color = Color.argb(45, 224, 241, 223) })
        }
    }
}
