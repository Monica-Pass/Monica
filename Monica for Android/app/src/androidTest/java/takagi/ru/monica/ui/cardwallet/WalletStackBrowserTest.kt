package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.WalletStack
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.data.model.CardFaceLayout
import takagi.ru.monica.ui.screens.WalletHeroCardStage

@RunWith(AndroidJUnit4::class)
class WalletStackBrowserTest {
    @get:Rule val compose = createComposeRule()

    private val focused = AtomicLong(1)
    private val collapsedCover = AtomicLong(0)
    private val dismissals = AtomicInteger(0)
    private val reveals = AtomicInteger(0)
    private val managementRequests = AtomicInteger(0)
    private val detailOpens = AtomicInteger(0)
    private val detailClicks = AtomicInteger(0)
    private var closeBounds = Rect.Zero

    private val orders = mutableListOf<List<Long>>()

    private fun showBrowser(
        count: Int = 8,
        enterAnimated: Boolean = false,
        loopEnabled: Boolean = false,
        reduceAnimations: Boolean = false,
        inlineDetail: Boolean = false,
        detailReady: (() -> Boolean)? = null,
    ) {
        if (loopEnabled) focused.set(count.toLong())
        val cards = (1L..count.toLong()).map { id ->
            WalletListItem(
                id, WalletListItemType.BANK_CARD,
                SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Card $id", itemData = "{}"),
                bankCardData = BankCardData(
                    cardNumber = "411111111111${id.toString().padStart(4, '0')}",
                    cardholderName = "MONICA DEMO", expiryMonth = "09", expiryYear = "2030",
                    bankName = "Demo bank $id"
                )
            )
        }
        var entry by mutableStateOf(WalletStackListEntry.Stack(WalletStack("test", cards.map { it.id }), cards))
        var visible by mutableStateOf(true)
        val layered = mutableStateOf(false)
        var detailId by mutableStateOf<Long?>(null)
        var animateEntrance by mutableStateOf(enterAnimated)
        var coverId by mutableStateOf(focused.get())
        var coverRevealed by mutableStateOf(false)
        var origin by mutableStateOf<Rect?>(null)
        compose.setContent {
            MaterialTheme {
                WalletStackOverlayHost {
                    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp)) {
                        Text("Wallet underneath", Modifier.padding(bottom = 32.dp), style = MaterialTheme.typography.headlineMedium)
                        WalletStackCard(
                            entry = entry.copy(stack = entry.stack.copy(coverId = coverId)),
                            onClick = { visible = true; animateEntrance = true; coverRevealed = false },
                            onLongClick = {}, onManage = { managementRequests.incrementAndGet() },
                            onCoverBounds = { origin = it },
                            coverVisible = !visible || coverRevealed || detailId != null,
                            controlsVisible = !visible || detailId != null
                        )
                    }
                    if (detailId != null) {
                        Button(onClick = { detailId = null }) { Text("Return from card $detailId") }
                    } else if (visible) {
                        WalletStackBrowser(
                            entry = entry,
                            originBounds = origin,
                            initialCardId = focused.get(),
                            layeredState = layered,
                            animateEntrance = animateEntrance,
                            onOpened = { animateEntrance = false },
                            onFocusedCardChanged = { focused.set(it) },
                            onCollapseStart = { collapsedCover.set(it); coverId = it },
                            onRevealCover = { coverRevealed = true; reveals.incrementAndGet() },
                            onDismiss = { dismissals.incrementAndGet(); visible = false },
                            onOpenCard = {
                                if (inlineDetail) detailOpens.incrementAndGet() else detailId = it.id
                            },
                            cardFace = if (detailReady == null) null else { _, modifier ->
                                Box(modifier.background(Color.Red))
                            },
                            detailContent = if (!inlineDetail) null else { card, back ->
                                if (detailReady != null) {
                                    // The test detail has no scroller. Leave room for its field even in landscape.
                                    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().padding(20.dp)
                                        .wrapContentWidth().widthIn(max = 320.dp)) {
                                        if (detailReady()) {
                                            Box(Modifier.fillMaxWidth().aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO)
                                                .testTag("detail_face").walletDetailDrag(rememberScrollState(), back).background(Color.Red))
                                            Box(Modifier.fillMaxWidth().height(64.dp)
                                                .walletDetailFieldEntrance().background(Color.Blue))
                                        }
                                    }
                                } else Column(Modifier.fillMaxSize().statusBarsPadding()) {
                                    Button(
                                        onClick = { detailClicks.incrementAndGet(); back() },
                                        modifier = Modifier.onGloballyPositioned { closeBounds = it.boundsInRoot() },
                                    ) {
                                        Text("Close card ${card.id}")
                                    }
                                    Box(
                                        Modifier.fillMaxWidth().height(220.dp).testTag("detail_face")
                                            .walletDetailDrag(rememberScrollState(), back)
                                    )
                                }
                            },
                            onManage = {},
                            loopEnabled = loopEnabled,
                            reduceAnimations = reduceAnimations,
                            onReorder = { ids ->
                                orders += ids
                                val byId = cards.associateBy { it.id }
                                entry = entry.copy(stack = entry.stack.copy(memberIds = ids), cards = ids.map(byId::getValue))
                            },
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("wallet_stack_browser").assertIsDisplayed()
    }

    private fun capture(name: String, browser: Boolean = true) {
        val node = if (browser) compose.onNodeWithTag("wallet_stack_browser") else compose.onRoot()
        val image = node.captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir("wallet-stack-tests"), "$name.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun browsingKeepsCollapseButtonFixedAndCollapsesToTheBrowsedCard() {
        showBrowser()
        capture("expanded")
        val before = compose.onNodeWithTag("wallet_stack_collapse").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("wallet_stack_scroll").performTouchInput { swipeUp() }
        compose.waitUntil(10_000) { focused.get() > 1 }
        compose.waitForIdle()
        val browsedId = focused.get()
        capture("browsed")
        val after = compose.onNodeWithTag("wallet_stack_collapse").fetchSemanticsNode().boundsInRoot
        assertEquals(before, after)
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("wallet_stack_collapse").performClick()
            compose.mainClock.advanceTimeBy(160)
            capture("gathering")
            compose.mainClock.advanceTimeBy(128)
            capture("returning")
            compose.mainClock.advanceTimeBy(160)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        assertEquals(browsedId, collapsedCover.get())
        compose.onNodeWithTag("wallet_stack_browser").assertDoesNotExist()
        compose.onNodeWithText("Wallet underneath").assertIsDisplayed()
        capture("collapsed", browser = false)
    }

    @Test fun systemBackUsesTheSameCollapsePath() {
        showBrowser()
        Espresso.pressBack()
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        assertEquals(1L, collapsedCover.get())
        compose.onNodeWithTag("wallet_stack_browser").assertDoesNotExist()
    }

    @Test fun collapseInterruptsAFlingAndRepeatedTapsDismissOnlyOnce() {
        showBrowser()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("wallet_stack_scroll").performTouchInput { swipeUp(durationMillis = 120) }
            compose.mainClock.advanceTimeBy(32)
            compose.onNodeWithTag("wallet_stack_collapse").performTouchInput { doubleClick() }
            compose.mainClock.advanceTimeBy(500)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        assertTrue(collapsedCover.get() in 2L..8L)
        compose.onNodeWithTag("wallet_stack_browser").assertDoesNotExist()
    }

    @Test fun reachingTheFirstCardDoesNotDismissTheStack() {
        showBrowser()
        compose.onNodeWithTag("wallet_stack_scroll").performTouchInput { swipeDown() }
        compose.waitForIdle()
        assertEquals(0, dismissals.get())
        assertEquals(1L, focused.get())
        compose.onNodeWithTag("wallet_stack_collapse").assertIsDisplayed()
    }

    @Test fun returningFromDetailsRestoresTheSameFocusedCard() {
        showBrowser()
        compose.onNodeWithTag("wallet_stack_scroll").performTouchInput { swipeUp() }
        compose.waitUntil(10_000) { focused.get() > 1 }
        compose.waitForIdle()
        val id = focused.get()
        compose.onNodeWithTag("wallet_stack_card_$id").performClick()
        compose.onNodeWithText("Return from card $id").performClick()
        compose.waitForIdle()
        assertEquals(id, focused.get())
        compose.onNodeWithTag("wallet_stack_card_$id").assertIsDisplayed()
        compose.onNodeWithTag("wallet_stack_collapse").performClick()
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        assertEquals(id, collapsedCover.get())
    }

    @Test fun layeredCardOpensItsOwnDetailAndRestoresTheSameDeck() {
        showBrowser(count = 3)
        compose.onNodeWithTag("wallet_stack_style").performClick()
        compose.onNodeWithTag("wallet_stack_card_3").performClick()
        compose.onNodeWithText("Return from card 3").performClick()
        compose.waitForIdle()
        assertEquals(3L, focused.get())
        compose.onNodeWithTag("wallet_stack_card_3").assertIsDisplayed()
        compose.onNodeWithTag("wallet_stack_style").performClick()
        compose.onNodeWithTag("wallet_stack_collapse").performClick()
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        assertEquals(3L, collapsedCover.get())
    }

    @Test fun stackedDetailReturnsToTheSelectedCardAndBlocksEarlyTouches() {
        showBrowser(count = 3, inlineDetail = true)
        compose.onNodeWithTag("wallet_stack_style").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("wallet_stack_card_2").performTouchInput {
                // The next card covers the center of this one in the layered view.
                click(Offset(center.x, 12f))
            }
            compose.mainClock.advanceTimeBy(112)
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                // The moving detail intentionally hides its actions from accessibility.
                val bounds = compose.runOnIdle { closeBounds }
                assertTrue(!bounds.isEmpty)
                assertEquals(0, detailOpens.get())
                compose.onRoot().performTouchInput { click(bounds.center) }
                assertEquals(0, detailClicks.get())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("Close card 2").performClick()
        compose.onNodeWithTag("wallet_stack_card_2").assertIsDisplayed()
        assertEquals(1, detailOpens.get())
        assertEquals(1, detailClicks.get())
        assertEquals(2L, focused.get())
        assertEquals(0, dismissals.get())
        assertTrue(orders.isEmpty())
    }

    @Test fun posterBurstExtendsToTheCardEdgeWhileUnfolding() {
        var fold by mutableStateOf(1f)
        compose.setContent {
            MaterialTheme {
                CardFaceArtwork(
                    previewData = CardFacePreviewData(
                        title = "",
                        config = CardFaceConfig(layout = CardFaceLayout.Poster, autoMatch = true),
                    ),
                    bitmap = null,
                    displayMode = CardFaceDisplayMode.ALL,
                    modifier = Modifier.widthIn(max = 328.dp).fillMaxWidth()
                        .aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO).testTag("poster"),
                    folded = { fold },
                )
            }
        }
        for (fraction in listOf(.55f, 0f, .55f)) {
            compose.runOnIdle { fold = fraction }
            val face = compose.onNodeWithTag("poster").captureToImage().asAndroidBitmap()
            if (fraction == .55f) capture("poster-mid-fold", browser = false)
            // The burst extends below the moving layer, inside the card's own rounded clip.
            val inset = face.width / 5
            val y = (face.height * .91f).toInt()
            // Only the end side has artwork here, in either layout direction.
            assertTrue("Clipped burst at fold $fraction",
                face.getPixel(inset, y) != face.getPixel(face.width - inset, y))
        }
    }

    @Test fun foldedNumberTravelsBetweenPositionsAndRetracesItsPath() {
        var fold by mutableStateOf(1f)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.widthIn(max = 328.dp).fillMaxWidth().aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO)
                    .background(Color.Black).testTag("lettering")) {
                    WalletLettering(
                        pass = CardFacePreviewData(title = "Demo", identifier = "1234567890123456"),
                        style = CardFaceConfig(displayMode = CardFaceDisplayMode.CARD_NUMBER_ONLY),
                        ink = Color.White, accent = Color.White, shadow = null,
                        reservedTopEndWidth = 0.dp, folded = { fold }, bottom = { 1f },
                    )
                }
            }
        }
        // The number is the only ink. Two labels cross-fading at opposite edges would
        // leave the middle empty, even if their combined center of mass were correct.
        fun numberY(fraction: Float): Float {
            compose.runOnIdle { fold = fraction }
            val face = compose.onNodeWithTag("lettering").captureToImage().asAndroidBitmap()
            val pixels = IntArray(face.width * face.height)
            face.getPixels(pixels, 0, face.width, 0, 0, face.width, face.height)
            val rows = (0 until face.height).filter { y ->
                (0 until face.width).any { x -> android.graphics.Color.red(pixels[y * face.width + x]) > 80 }
            }
            assertTrue("Number disappeared at fold $fraction", rows.isNotEmpty())
            assertTrue("Number split at fold $fraction", rows.last() - rows.first() < face.height / 4)
            return (rows.first() + rows.last()) / (2f * face.height)
        }
        val edge = numberY(1f)
        val middle = numberY(.5f)
        val open = numberY(0f)
        assertTrue(edge > middle + .15f && middle > open + .15f)
        assertEquals(middle, numberY(.5f), .02f)
        assertEquals(open, numberY(0f), .02f)
    }

    @Test fun lateDetailKeepsTheCardOpaqueWhileFieldsFadeIn() {
        var ready by mutableStateOf(false)
        showBrowser(count = 2, inlineDetail = true, detailReady = { ready })
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("wallet_stack_card_1").performClick()
            compose.mainClock.advanceTimeUntil(timeoutMillis = 2_000) { detailOpens.get() == 1 }
            val browser = compose.onNodeWithTag("wallet_stack_browser")
            fun sample(): Bitmap {
                val image = browser.captureToImage().asAndroidBitmap()
                val redPixels = (0 until image.height).count { y ->
                    val pixel = image.getPixel(image.width / 2, y)
                    // Press ripple darkens red. A gap would expose the light background.
                    android.graphics.Color.red(pixel) >= 180 && android.graphics.Color.green(pixel) <= 10 &&
                        android.graphics.Color.blue(pixel) <= 10
                }
                assertTrue("Expected an opaque card, found $redPixels red pixels in ${image.width}x${image.height}", redPixels > minOf(image.width, image.height) / 4)
                return image
            }
            compose.mainClock.advanceTimeByFrame()
            sample()
            compose.runOnIdle { ready = true }
            var partial = false
            repeat(28) {
                compose.mainClock.advanceTimeByFrame()
                val image = sample()
                // Look for a partially revealed field below the card, independent of density.
                val x = image.width / 2
                if ((image.height / 4 until image.height).any { y ->
                        val pixel = image.getPixel(x, y)
                        android.graphics.Color.blue(pixel) > 245 && android.graphics.Color.red(pixel) in 20..230
                    }) partial = true
            }
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) assertTrue(partial)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertEquals(1, detailOpens.get())
    }

    @Test fun draggingDetailAcrossFieldsReturnsToTheLayeredCardWithoutSnappingBack() {
        showBrowser(count = 2, inlineDetail = true, detailReady = { true })
        compose.onNodeWithTag("wallet_stack_style").performClick()
        val card = compose.onNodeWithTag("wallet_stack_card_2")
        val restingTop = card.fetchSemanticsNode().boundsInRoot.top
        card.performClick()
        val face = compose.onNodeWithTag("detail_face").fetchSemanticsNode().boundsInRoot
        val browser = compose.onNodeWithTag("wallet_stack_browser")
        val root = browser.fetchSemanticsNode().boundsInRoot
        val distance = restingTop - face.top
        browser.performTouchInput {
            down(face.center - root.topLeft)
            moveBy(Offset(0f, face.height * 0.55f))
        }
        if (android.animation.ValueAnimator.areAnimatorsEnabled() && distance > face.height) {
            val image = browser.captureToImage().asAndroidBitmap()
            val y = (face.bottom - root.top + face.height * 0.15f).toInt()
            val pixel = image.getPixel(image.width / 2, y)
            assertTrue("Card must cover the field while dragging", android.graphics.Color.blue(pixel) < 20)
            browser.performTouchInput { moveBy(Offset(0f, distance - face.height * 0.55f)) }
            val pulled = browser.captureToImage().asAndroidBitmap()
            val nearBottom = (restingTop - root.top + face.height * 0.75f).toInt()
            assertTrue("Drag must reach the deck", android.graphics.Color.blue(pulled.getPixel(pulled.width / 2, nearBottom)) < 20)
        }
        browser.performTouchInput { up() }
        card.assertIsDisplayed()
        assertEquals(2L, focused.get())
        assertEquals(1, detailOpens.get())
        assertEquals(0, dismissals.get())
    }

    @Test fun standaloneBankNumberKeepsItsPositionDuringPullAndRebound() {
        val pull = WalletDetailPull()
        val config = CardFaceConfig(layout = CardFaceLayout.Bank)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
                    WalletHeroCardStage(
                        scrollState = rememberScrollState(), onNavigateBack = { dismissals.incrementAndGet() },
                        previewData = CardFacePreviewData(title = "Demo", identifier = "1234567890123456", config = config),
                        config = config, bitmap = null, enabled = true, showCustomizeChip = false,
                        onCustomizeClick = {}, typeBadge = {}, modifier = Modifier.widthIn(max = 360.dp).testTag("stage"),
                        pull = pull,
                    )
                }
            }
        }
        val root = compose.onRoot()
        val stage = compose.onNodeWithTag("stage").fetchSemanticsNode().boundsInRoot
        val height = stage.width / CardFaceImageProcessor.CARD_ASPECT_RATIO
        // Only the number is bright in this band between the heading and the divider.
        fun numberSpan(): IntRange {
            val image = root.captureToImage().asAndroidBitmap()
            val top = stage.top + pull.offset
            val rows = (top + height * .48f).toInt()..(top + height * .79f).toInt()
            val columns = (0 until image.width).filter { x ->
                rows.any { y -> android.graphics.Color.green(image.getPixel(x, y)) > 180 }
            }
            assertTrue("Missing card number", columns.isNotEmpty())
            return columns.first()..columns.last()
        }
        val resting = numberSpan()
        root.performTouchInput {
            down(stage.center)
            moveBy(Offset(0f, stage.height * .3f))
        }
        // A fractional translation can shift the first antialiased pixel across the threshold.
        fun assertAligned(span: IntRange) {
            assertTrue("Number moved from $resting to $span",
                abs(resting.first - span.first) <= 1 && abs(resting.last - span.last) <= 1)
        }
        assertAligned(numberSpan())
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) assertTrue(pull.offset > 0f)
        root.performTouchInput { cancel() }
        compose.waitForIdle()
        assertEquals(0f, pull.offset, 0f)
        assertAligned(numberSpan())
        assertEquals(0, dismissals.get())
    }

    @Test fun standalonePullFadesControlsAndKeepsTheCardAboveFieldsUntilExit() {
        val pull = WalletDetailPull()
        compose.setContent {
            Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()) {
                Box(Modifier.fillMaxWidth().height(50.dp).testTag("controls").then(pull.controls).background(Color.Black))
                Box(Modifier.fillMaxWidth().height(180.dp).testTag("face")
                    .walletDetailDrag(rememberScrollState(), { dismissals.incrementAndGet() }, pull)
                    .background(Color.Red))
                Box(Modifier.fillMaxWidth().height(48.dp).testTag("fields").background(Color.Blue))
            }
        }
        val face = compose.onNodeWithTag("face")
        val root = compose.onRoot()
        val controls = compose.onNodeWithTag("controls").fetchSemanticsNode().boundsInRoot.center
        val fields = compose.onNodeWithTag("fields").fetchSemanticsNode().boundsInRoot.center
        val bounds = face.fetchSemanticsNode().boundsInRoot
        fun pixel(point: Offset) = root.captureToImage().asAndroidBitmap().getPixel(point.x.toInt(), point.y.toInt())
        root.performTouchInput {
            down(bounds.center)
            moveBy(Offset(0f, bounds.height * 0.7f))
        }
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            assertEquals(android.graphics.Color.WHITE, pixel(controls))
            assertEquals(android.graphics.Color.RED, pixel(fields))
        }
        root.performTouchInput { cancel() }
        assertEquals(android.graphics.Color.BLACK, pixel(controls))
        assertEquals(android.graphics.Color.BLUE, pixel(fields))
        assertEquals(0, dismissals.get())
        face.performTouchInput { swipeDown() }
        assertEquals(1, dismissals.get())
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            assertEquals(android.graphics.Color.RED, pixel(fields))
        }
    }

    @Test fun cancellingDetailPullKeepsTheSameCardUntilSystemBack() {
        showBrowser(count = 3, inlineDetail = true)
        compose.onNodeWithTag("wallet_stack_card_1").performClick()
        compose.onNodeWithTag("detail_face").performTouchInput {
            down(center)
            moveBy(Offset(0f, height * 0.45f))
            cancel()
        }
        compose.onNodeWithText("Close card 1").assertIsDisplayed()
        assertEquals(1, detailOpens.get())
        Espresso.pressBack()
        compose.onNodeWithTag("wallet_stack_card_1").assertIsDisplayed()
        assertEquals(0, dismissals.get())
    }

    @Test fun pullingDetailBackWithMotionDisabledRestoresTheDeck() {
        showBrowser(count = 3, reduceAnimations = true, inlineDetail = true)
        compose.onNodeWithTag("wallet_stack_card_1").performClick()
        compose.onNodeWithTag("detail_face").performTouchInput { swipeDown() }
        compose.onNodeWithText("Close card 1").assertDoesNotExist()
        compose.onNodeWithTag("wallet_stack_card_1").assertIsDisplayed()
        assertEquals(1, detailOpens.get())
        assertEquals(0, dismissals.get())
    }

    private fun dragLayer(from: Long, to: Long, cancelled: Boolean = false) {
        fun bounds(id: Long) = compose.onNodeWithTag("wallet_stack_card_$id").fetchSemanticsNode().boundsInRoot
        val source = bounds(from)
        val destination = bounds(to)
        val deck = compose.onNodeWithTag("wallet_stack_scroll")
        val origin = deck.fetchSemanticsNode().boundsInRoot.topLeft
        val header = Offset(source.center.x, source.top + 12f) - origin
        deck.performTouchInput {
            down(header)
            advanceEventTime(650)
            moveBy(Offset.Zero)
            moveBy(Offset(0f, destination.top - source.top), delayMillis = 120)
            if (cancelled) cancel() else up()
        }
        compose.waitForIdle()
    }

    @Test fun layeredDragCommitsOnceAndKeepsTheDroppedCardFocused() {
        showBrowser(count = 3)
        compose.onNodeWithTag("wallet_stack_style").performClick()
        dragLayer(1, 2)
        assertEquals(listOf(listOf(2L, 1L, 3L)), orders)
        assertEquals(1L, focused.get())
        dragLayer(1, 3)
        assertEquals(listOf(2L, 3L, 1L), orders.last())
        assertEquals(1L, focused.get())
        dragLayer(1, 2)
        assertEquals(listOf(1L, 2L, 3L), orders.last())
        assertEquals(1L, focused.get())
        assertEquals(3, orders.size)
    }

    @Test fun cancellingALayeredDragRestoresOrderWithMotionDisabled() {
        showBrowser(count = 3, reduceAnimations = true)
        compose.onNodeWithTag("wallet_stack_style").performClick()
        dragLayer(2, 3, cancelled = true)
        assertTrue(orders.isEmpty())
        assertEquals(1L, focused.get())
        dragLayer(3, 1)
        assertEquals(listOf(listOf(3L, 1L, 2L)), orders)
        assertEquals(3L, focused.get())
    }

    @Test fun aLargeStackOnlyComposesNearbyCardFaces() {
        showBrowser(count = 1_000)
        compose.onNodeWithTag("wallet_stack_card_1").assertIsDisplayed()
        compose.onNodeWithTag("wallet_stack_card_500").assertDoesNotExist()
        compose.onNodeWithTag("wallet_stack_card_1000").assertDoesNotExist()
        assertEquals(0, dismissals.get())
    }

    @Test fun collapseHandsOffTheSameCardBeforeRemovingTheOverlay() {
        assertCollapseHandoff(loopEnabled = false)
    }

    @Test fun loopingCollapseHandsOffTheWrappedCardWithMatchingPixelsAndBounds() {
        assertCollapseHandoff(loopEnabled = true)
    }

    private fun assertCollapseHandoff(loopEnabled: Boolean) {
        showBrowser(enterAnimated = true, loopEnabled = loopEnabled)
        compose.waitForIdle()
        compose.onNodeWithTag("wallet_stack_scroll").performTouchInput { swipeUp(durationMillis = 600) }
        compose.waitForIdle()
        val id = focused.get()
        var finalFrame: Bitmap? = null
        var finalBounds: Rect? = null
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("wallet_stack_collapse").performClick()
            compose.mainClock.advanceTimeUntil(timeoutMillis = 1_000) { reveals.get() == 1 }
            assertEquals(0, dismissals.get())
            assertEquals(id, collapsedCover.get())
            val card = compose.onNodeWithTag("wallet_stack_card_$id")
            finalBounds = card.fetchSemanticsNode().boundsInWindow
            finalFrame = card.captureToImage().asAndroidBitmap()
            capture("handoff-before")
            compose.mainClock.advanceTimeBy(80)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        assertEquals(1, reveals.get())
        val cover = compose.onNodeWithTag("wallet_stack_cover", useUnmergedTree = true)
        val expectedBounds = requireNotNull(finalBounds)
        val coverBounds = cover.fetchSemanticsNode().boundsInWindow
        assertEquals(expectedBounds.left, coverBounds.left, 0.01f)
        assertEquals(expectedBounds.top, coverBounds.top, 0.01f)
        assertEquals(expectedBounds.right, coverBounds.right, 0.01f)
        assertEquals(expectedBounds.bottom, coverBounds.bottom, 0.01f)
        val coverFrame = cover.captureToImage().asAndroidBitmap()
        assertEquals(finalFrame!!.width, coverFrame.width)
        assertEquals(finalFrame!!.height, coverFrame.height)
        val controlsBounds = compose.onNodeWithTag("wallet_stack_controls", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow.translate(-coverBounds.topLeft).inflate(1f)
        // Compare the actual card interior across the overlay handoff, excluding the outer
        // shadow/rounded corners and controls, which fade in separately at their list size.
        var difference = 0L
        var channels = 0L
        for (y in coverFrame.height / 10 until coverFrame.height * 9 / 10) {
            for (x in coverFrame.width / 10 until coverFrame.width * 9 / 10) {
                if (x >= controlsBounds.left && x < controlsBounds.right &&
                    y >= controlsBounds.top && y < controlsBounds.bottom) continue
                val before = finalFrame!!.getPixel(x, y)
                val after = coverFrame.getPixel(x, y)
                for (shift in 0..16 step 8) {
                    difference += abs((before shr shift and 255) - (after shr shift and 255))
                    channels++
                }
            }
        }
        assertTrue("Card changed across handoff: ${difference.toDouble() / channels}",
            difference.toDouble() / channels < 1.0)
        capture("handoff-after", browser = false)
        compose.onNodeWithTag("wallet_stack_manage").assertIsDisplayed()
    }

    @Test fun countCapsuleKeepsItsRestingSizeThroughoutCollapseAndReveal() {
        showBrowser(count = 12)
        val restingBounds = compose.onNodeWithTag("wallet_stack_controls", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("wallet_stack_collapse").performClick()
            for (elapsed in listOf(160L, 128L, 112L, 32L, 48L, 96L)) {
                compose.mainClock.advanceTimeBy(elapsed)
                val capsules = compose.onAllNodesWithTag("wallet_stack_controls", useUnmergedTree = true)
                    .fetchSemanticsNodes()
                assertTrue(capsules.isNotEmpty())
                capsules.forEach { capsule ->
                    val bounds = capsule.boundsInWindow
                    assertEquals(restingBounds.width, bounds.width, 0.01f)
                    assertEquals(restingBounds.height, bounds.height, 0.01f)
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitUntil(10_000) { dismissals.get() == 1 }
        compose.onNodeWithTag("wallet_stack_manage").performClick()
        assertEquals(1, managementRequests.get())
        capture("capsule-settled", browser = false)
    }

    @Test fun draggingLiftsTheOutgoingCardBeforeItSlidesIntoTheBackSlot() {
        showBrowser()
        val scroll = compose.onNodeWithTag("wallet_stack_scroll")
        var liftedTop = 0f
        compose.mainClock.autoAdvance = false
        try {
            // On a short landscape display the bottom centre hits the collapse button.
            val faceHeight = compose.onNodeWithTag("wallet_stack_card_1").fetchSemanticsNode().boundsInRoot.height
            scroll.performTouchInput { down(Offset(width * 0.2f, height * 0.82f)) }
            for (step in 1..6) {
                scroll.performTouchInput { moveBy(Offset(0f, -faceHeight * 0.24f), delayMillis = 64) }
                compose.mainClock.advanceTimeByFrame()
                capture("drag-$step")
                if (step == 3) {
                    val outgoing = compose.onNodeWithTag("wallet_stack_card_1").fetchSemanticsNode().boundsInRoot
                    val incoming = compose.onNodeWithTag("wallet_stack_card_2").fetchSemanticsNode().boundsInRoot
                    assertTrue("Cards should clear each other before changing layers", outgoing.bottom < incoming.top)
                    liftedTop = outgoing.top
                }
            }
            scroll.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1_000)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitForIdle()
        assertEquals(2L, focused.get())
        val tucked = compose.onNodeWithTag("wallet_stack_card_1").fetchSemanticsNode().boundsInRoot
        assertTrue("The outgoing card should settle back below its lifted position", tucked.top > liftedTop)
        capture("drag-settled")
    }
}
