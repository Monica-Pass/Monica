package takagi.ru.monica.ui.cardwallet

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalAnimatedVisibilityScope
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.BankCardShape
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

/** A scene overlay keeps card scrolling independent from the list's pull/swipe actions. */
@Composable
internal fun WalletStackBrowser(
    entry: WalletStackListEntry.Stack,
    originBounds: Rect?,
    initialCardId: Long,
    animateEntrance: Boolean,
    onOpened: () -> Unit,
    onFocusedCardChanged: (Long) -> Unit,
    onCollapseStart: (Long) -> Unit,
    onRevealCover: () -> Unit,
    onDismiss: () -> Unit,
    onOpenCard: (WalletListItem) -> Unit,
    onManage: (() -> Unit)?,
    title: String? = null,
    reduceAnimations: Boolean = false,
    sourceName: (WalletListItem) -> String? = { null },
    loopEnabled: Boolean = false,
    layeredState: MutableState<Boolean> = rememberSaveable { mutableStateOf(false) },
    cardFace: (@Composable (WalletListItem, Modifier) -> Unit)? = null,
    onReorder: (suspend (List<Long>) -> Unit)? = null,
    detailContent: (@Composable (WalletListItem, () -> Unit) -> Unit)? = null,
    returningFromDetail: Boolean = false,
    animatePaneOpen: Boolean = false,
) {
    val cards = entry.cards
    if (cards.isEmpty()) return

    val motionEnabled = !reduceAnimations &&
        LocalExpansionAnimationsEnabled.current &&
        ValueAnimator.areAnimatorsEnabled()
    var layered by layeredState
    val reorderState = remember(entry.stack.id) { WalletLayeredReorderState() }
    val context = LocalContext.current
    val displayCards = remember(cards, reorderState.localCards) {
        reorderState.localCards?.let { ordered ->
            // An optimistic order must never retain removed or stale card content.
            val current = cards.associateBy(WalletListItem::id)
            if (ordered.size == cards.size && ordered.all { it.id in current }) {
                ordered.map { current.getValue(it.id) }
            } else cards
        } ?: cards
    }
    val latestDisplayCards by rememberUpdatedState(displayCards)

    val blend by animateFloatAsState(
        targetValue = if (layered) 1f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 1f, stiffness = 155f) else snap(),
        label = "wallet_stack_mode_blend",
    )
    val changing by remember { derivedStateOf { blend > 0.001f && blend < 0.999f } }
    val looping = !layered && blend == 0f && loopEnabled && displayCards.size > 1

    val pickup by animateFloatAsState(
        targetValue = if (reorderState.held && motionEnabled) 1f else 0f,
        animationSpec = if (motionEnabled) tween(145) else snap(),
        label = "wallet_stack_reorder_lift",
    )

    val navigation = LocalAnimatedVisibilityScope.current?.transition
    // Overlay callbacks can outlive the navigation frame that created them. Read the
    // transition when an action runs instead of capturing its returning/exiting state.
    val handlesBack by remember(navigation) {
        derivedStateOf { navigation == null || navigation.targetState == EnterExitState.Visible }
    }
    val isNavigationActive by remember(navigation) {
        derivedStateOf { handlesBack && (navigation == null || navigation.currentState == EnterExitState.Visible) }
    }
    val scope = rememberCoroutineScope()

    var position by rememberSaveable(entry.stack.id) {
        mutableFloatStateOf(cards.indexOfFirst { it.id == initialCardId }.coerceAtLeast(0).toFloat())
    }
    var focusedCardId by rememberSaveable(entry.stack.id) {
        mutableLongStateOf(cards[walletStackFocusIndex(position, cards.size, looping)].id)
    }
    var deckShift by rememberSaveable(entry.stack.id) { mutableFloatStateOf(0f) }

    var stepPx by remember { mutableFloatStateOf(1f) }
    var overflowPx by remember { mutableFloatStateOf(0f) }
    var deckStartPx by remember { mutableFloatStateOf(0f) }
    var topPxRef by remember { mutableFloatStateOf(0f) }
    var bottomPxRef by remember { mutableFloatStateOf(1f) }
    var cardHeightPxRef by remember { mutableFloatStateOf(1f) }
    var gapPxRef by remember { mutableFloatStateOf(1f) }

    var closing by remember(entry.stack.id) { mutableStateOf(false) }
    var closingIndex by remember(entry.stack.id) { mutableIntStateOf(-1) }
    // Only the ID survives a trip to the editor. Resolve the actual card from the live stack.
    var detailId by rememberSaveable(entry.stack.id) { mutableStateOf<Long?>(null) }
    val restoredSlot = remember(entry.stack.id) {
        val id = if (returningFromDetail) initialCardId else detailId
        cards.indexOfFirst { it.id == id }.takeIf { it >= 0 }
    }
    var extractingSlot by remember(entry.stack.id) { mutableStateOf(restoredSlot) }
    var extractingId by remember(entry.stack.id) { mutableStateOf(restoredSlot?.let { cards[it].id }) }
    var reveal by remember(entry.stack.id) { mutableFloatStateOf(if (restoredSlot != null) 1f else 0f) }
    var detailBounds by remember(entry.stack.id) { mutableStateOf<Rect?>(null) }
    var pullingDetail by remember(entry.stack.id) { mutableStateOf(false) }
    var extractJob by remember(entry.stack.id) { mutableStateOf<Job?>(null) }
    val extracting by remember { derivedStateOf { extractingSlot != null || reveal > 0f } }
    val detailAtRest by remember(entry.stack.id) {
        derivedStateOf { detailId != null && reveal == 1f && !pullingDetail }
    }
    val expansion = remember(entry.stack.id) { Animatable(if (animateEntrance) 0f else 1f) }

    val focusIndex by remember(displayCards.size, looping) {
        derivedStateOf { walletStackFocusIndex(position, displayCards.size, looping) }
    }
    val focusSlot by remember(displayCards.size, looping) {
        derivedStateOf { if (looping) position.roundToInt() else focusIndex }
    }
    val visibleRange by remember(displayCards.size, looping) {
        derivedStateOf { walletStackVisibleRange(position, displayCards.size, looping) }
    }

    val latestOnOpened by rememberUpdatedState(onOpened)
    val latestOnFocus by rememberUpdatedState(onFocusedCardChanged)
    val latestOnCollapse by rememberUpdatedState(onCollapseStart)
    val latestOnRevealCover by rememberUpdatedState(onRevealCover)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOpenCard by rememberUpdatedState(onOpenCard)
    val latestOnReorder by rememberUpdatedState(onReorder)

    fun cancelExtractImmediate() {
        extractJob?.cancel()
        extractJob = null
        pullingDetail = false
        detailId = null
        detailBounds = null
        extractingId = null
        extractingSlot = null
        reveal = 0f
    }

    val scroll = rememberScrollableState { delta ->
        if (closing || !isNavigationActive || reorderState.isActive || extracting || displayCards.size <= 1) {
            return@rememberScrollableState 0f
        }
        if (layered) {
            if (overflowPx <= 0f) return@rememberScrollableState 0f
            val oldShift = deckShift.coerceIn(0f, overflowPx)
            val nextShift = (oldShift - delta).coerceIn(0f, overflowPx)
            deckShift = nextShift
            val stride = overflowPx / displayCards.lastIndex.coerceAtLeast(1)
            if (stride > 0f) {
                position = (nextShift / stride).coerceIn(0f, displayCards.lastIndex.toFloat())
            }
            return@rememberScrollableState oldShift - nextShift
        }
        val old = position
        if (looping) {
            position = walletStackLoopPosition(old - delta / stepPx * WALLET_STACK_DRAG_RESISTANCE, displayCards.size)
            return@rememberScrollableState delta
        }
        val pullingPastEnd = old <= 0f && delta > 0f || old >= displayCards.lastIndex && delta < 0f
        val overpull = abs(old - old.coerceIn(0f, displayCards.lastIndex.toFloat()))
        val resistance = WALLET_STACK_DRAG_RESISTANCE *
            if (pullingPastEnd) 0.24f / (1f + overpull * 6f) else 1f
        position = (old - delta / stepPx * resistance).coerceIn(-0.2f, displayCards.lastIndex + 0.2f)
        (old - position) * stepPx / resistance
    }

    val settleSpring = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.0005f)
    }
    val layeredFlingSpring = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 260f, visibilityThreshold = 0.5f)
    }
    val fling = remember(displayCards.lastIndex, looping, layered, motionEnabled) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                if (closing || reorderState.isActive || extracting) return 0f
                if (layered) {
                    if (overflowPx <= 0f) return 0f
                    val startShift = deckShift.coerceIn(0f, overflowPx)
                    val targetShift = (startShift - initialVelocity * 0.14f).coerceIn(0f, overflowPx)
                    val stride = overflowPx / displayCards.lastIndex.coerceAtLeast(1)
                    if (!motionEnabled) {
                        deckShift = targetShift
                        if (stride > 0f) position = (targetShift / stride).coerceIn(0f, displayCards.lastIndex.toFloat())
                        return 0f
                    }
                    animate(
                        initialValue = startShift,
                        targetValue = targetShift,
                        initialVelocity = -initialVelocity,
                        animationSpec = layeredFlingSpring,
                    ) { value, _ ->
                        val clamped = value.coerceIn(0f, overflowPx)
                        deckShift = clamped
                        if (stride > 0f) position = (clamped / stride).coerceIn(0f, displayCards.lastIndex.toFloat())
                    }
                    return 0f
                }
                val velocity = walletStackReleaseVelocity(initialVelocity, stepPx)
                val target = walletStackSettleTarget(position, velocity, displayCards.lastIndex, looping)
                if (!motionEnabled) {
                    position = if (looping) walletStackLoopPosition(target, displayCards.size)
                    else target.coerceIn(0f, displayCards.lastIndex.toFloat())
                    return 0f
                }
                // This animation remains inside scrollable's mutation, so a new drag or
                // collapse cancels it immediately. No second idle-time snap is scheduled.
                animate(position, target, initialVelocity = velocity, animationSpec = settleSpring) { value, _ ->
                    position = if (looping) walletStackLoopPosition(value, displayCards.size)
                    else value.coerceIn(-0.2f, displayCards.lastIndex + 0.2f)
                }
                return 0f
            }
        }
    }

    fun moveFocusBy(offset: Int): Boolean {
        if (closing || extracting || reorderState.isActive || !isNavigationActive || displayCards.size <= 1) return false
        if (!looping && focusIndex + offset !in displayCards.indices) return false
        scope.launch {
            scroll.scroll {
                val target = if (looping) (position.roundToInt() + offset).toFloat()
                else (focusIndex + offset).coerceIn(0, displayCards.lastIndex).toFloat()
                val targetShift = if (layered && overflowPx > 0f) {
                    walletLayeredTargetShift(
                        slot = target.roundToInt(),
                        deckStart = deckStartPx,
                        topPx = topPxRef,
                        bottomPx = bottomPxRef,
                        cardHeightPx = cardHeightPxRef,
                        gapPx = gapPxRef,
                        overflow = overflowPx,
                    )
                } else {
                    deckShift
                }
                if (!motionEnabled) {
                    position = if (looping) walletStackLoopPosition(target, displayCards.size) else target
                    if (layered) deckShift = targetShift
                    return@scroll
                }
                val startShift = deckShift
                val startPos = position
                animate(0f, 1f, animationSpec = settleSpring) { progress, _ ->
                    val interpolated = lerp(startPos, target, progress)
                    position = if (looping) walletStackLoopPosition(interpolated, displayCards.size) else interpolated
                    if (layered && overflowPx > 0f) {
                        deckShift = lerp(startShift, targetShift, progress).coerceIn(0f, overflowPx)
                    }
                }
            }
        }
        return true
    }

    fun startExtract(slot: Int) {
        val currentCards = latestDisplayCards
        if (currentCards.isEmpty()) return
        extractingSlot = slot
        extractingId = currentCards[Math.floorMod(slot, currentCards.size)].id
        reveal = 0f
    }

    fun settleExtract(slot: Int, show: Boolean, velocityRevealPerSec: Float, tapped: Boolean = false) {
        extractJob?.cancel()
        val end = if (show) 1f else 0f
        pullingDetail = false
        extractJob = scope.launch {
            scroll.stopScroll(MutatePriority.PreventUserInput)
            if (motionEnabled && reveal != end) {
                val cap = abs(end - reveal) * 14f
                animate(
                    initialValue = reveal,
                    targetValue = end,
                    initialVelocity = velocityRevealPerSec.coerceIn(-cap, cap),
                    animationSpec = if (tapped) tween(440, easing = FastOutSlowInEasing)
                    else spring(dampingRatio = 1f, stiffness = 180f, visibilityThreshold = 0.001f),
                ) { value, _ -> reveal = value.coerceIn(0f, 1f) }
            }
            reveal = end
            val currentCards = latestDisplayCards
            if (currentCards.isEmpty()) {
                cancelExtractImmediate()
                return@launch
            }
            val index = Math.floorMod(slot, currentCards.size)
            val card = currentCards[index]
            if (!show || !isNavigationActive || closing || extractingSlot != slot || extractingId != card.id) {
                cancelExtractImmediate()
                return@launch
            }
            if (detailId == null) {
                position = index.toFloat()
                extractingSlot = index
                focusedCardId = card.id
                latestOnFocus(card.id)
                if (detailContent != null) detailId = card.id
                latestOpenCard(card)
            }
            if (detailContent == null) {
                // The destination owns the next frame for split panes and external dialogs.
                withFrameNanos { }
                cancelExtractImmediate()
            }
            extractJob = null
        }
    }

    val haptic = rememberHapticFeedback()
    fun openCard(slot: Int) {
        if (!isNavigationActive || closing || extracting || reorderState.isActive || changing) return
        haptic.performLightClick()
        if (detailContent != null || animatePaneOpen) {
            startExtract(slot)
            settleExtract(slot, show = true, velocityRevealPerSec = 0f, tapped = detailContent != null)
            return
        }
        // A separate navigation scene owns its entrance and must start in this frame.
        val currentCards = latestDisplayCards
        if (currentCards.isEmpty()) return
        val index = Math.floorMod(slot, currentCards.size)
        val card = currentCards[index]
        position = index.toFloat()
        focusedCardId = card.id
        latestOnFocus(card.id)
        scope.launch { scroll.stopScroll(MutatePriority.PreventUserInput) }
        latestOpenCard(card)
    }

    val requestCollapse: () -> Unit = {
        if (!closing && !extracting && !reorderState.isActive && isNavigationActive) {
            val currentCards = latestDisplayCards
            val targetIndex = focusIndex.coerceIn(0, currentCards.lastIndex)
            closingIndex = targetIndex
            closing = true
            latestOnCollapse(currentCards[targetIndex].id)
            scope.launch {
                scroll.stopScroll(MutatePriority.PreventUserInput)
                if (motionEnabled) {
                    expansion.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
                } else {
                    expansion.snapTo(0f)
                }
                // Paint the real cover underneath the matching final animation frame before
                // removing the overlay. This avoids an empty or stale-cover frame.
                latestOnRevealCover()
                repeat(2) { withFrameNanos { } }
                latestOnDismiss()
            }
        }
    }

    val handleBack: () -> Unit = {
        when {
            reorderState.held -> {
                reorderState.finish(
                    cancel = true,
                    currentPickup = pickup,
                    motionEnabled = motionEnabled,
                    scope = scope,
                    onFocusSlot = { slot, cardId ->
                        position = slot.toFloat()
                        focusedCardId = cardId
                        latestOnFocus(cardId)
                    },
                    onCommitOrder = {},
                )
            }
            extractingSlot != null -> {
                if (isNavigationActive) extractingSlot?.let { settleExtract(it, show = false, velocityRevealPerSec = 0f) }
            }
            else -> requestCollapse()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                reorderState.cancelImmediate()
                if (detailId == null || pullingDetail || extractJob?.isActive == true) cancelExtractImmediate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            reorderState.cancelImmediate()
            extractJob?.cancel()
        }
    }

    LaunchedEffect(isNavigationActive) {
        if (!isNavigationActive) {
            reorderState.cancelImmediate()
            if (detailId == null) cancelExtractImmediate()
        }
    }

    LaunchedEffect(entry.stack.id) {
        if (returningFromDetail && restoredSlot != null) settleExtract(restoredSlot, false, 0f)
    }

    LaunchedEffect(displayCards, detailContent != null) {
        val slot = extractingSlot
        if (slot == null || displayCards[Math.floorMod(slot, displayCards.size)].id != extractingId ||
            (detailId != null && detailContent == null)
        ) cancelExtractImmediate()
    }

    LaunchedEffect(layered) {
        if (!layered) reorderState.cancelImmediate()
    }

    LaunchedEffect(entry.stack.id) {
        if (animateEntrance) {
            if (motionEnabled) {
                expansion.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            } else {
                expansion.snapTo(1f)
            }
        }
        latestOnOpened()
    }

    val cardIds = remember(cards) { cards.map(WalletListItem::id) }
    LaunchedEffect(cardIds, looping, layered) {
        reorderState.reconcileExternalCards(cardIds)
        scroll.stopScroll(MutatePriority.PreventUserInput)
        // Member changes and mode switches preserve the card, not its old numeric slot.
        val currentCards = reorderState.localCards ?: cards
        val restoredIndex = currentCards.indexOfFirst { it.id == focusedCardId }
            .takeIf { it >= 0 }
            ?: focusIndex.coerceIn(0, currentCards.lastIndex)
        position = restoredIndex.toFloat()
        if (closing) closingIndex = restoredIndex
        snapshotFlow { focusIndex }.distinctUntilChanged().collect { index ->
            // A drop can update position before composition publishes the new display order.
            val liveCards = reorderState.localCards ?: cards
            if (index in liveCards.indices) {
                focusedCardId = liveCards[index].id
                latestOnFocus(focusedCardId)
            }
        }
    }

    val stackName = title ?: stringResource(R.string.wallet_stack_default_name)
    val nextLabel = stringResource(R.string.wallet_stack_next)
    val previousLabel = stringResource(R.string.wallet_stack_previous)

    WalletStackOverlay {
        // Keep early return/back presses inside the stack until its page is interactive.
        BackHandler(enabled = handlesBack, onBack = handleBack)
        HighRefreshDuringMotion(
            motionEnabled && (
                expansion.isRunning ||
                    scroll.isScrollInProgress ||
                    changing ||
                    reorderState.isActive ||
                    extractJob?.isActive == true || pullingDetail || (extracting && detailId == null)
                )
        )
        val background = MaterialTheme.colorScheme.surface
        val density = LocalDensity.current
        val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
        var windowOffset by remember { mutableStateOf(Offset.Zero) }

        BoxWithConstraints(
            Modifier.fillMaxSize().testTag("wallet_stack_browser")
                .onGloballyPositioned { windowOffset = it.positionInWindow() }
                .semantics { paneTitle = stackName }
        ) {
            val showStyleIcons = density.fontScale <= 1.15f && maxWidth >= 360.dp
            val widthPx = with(density) { maxWidth.toPx() }
            val maxHeightPx = with(density) { maxHeight.toPx() }
            val viewportTop = safeInsets.calculateTopPadding() + 88.dp
            val viewportBottom = maxHeight - safeInsets.calculateBottomPadding() - 116.dp
            val availableHeight = (viewportBottom - viewportTop).coerceAtLeast(80.dp)
            val cardWidth = minOf(maxWidth - 40.dp, 560.dp, availableHeight * CardFaceImageProcessor.CARD_ASPECT_RATIO)
            val cardHeight = cardWidth / CardFaceImageProcessor.CARD_ASPECT_RATIO
            val cardWidthPx = with(density) { cardWidth.toPx() }
            val cardHeightPx = with(density) { cardHeight.toPx() }
            // Lay out artwork at the list cover's real size so text and shadows match
            // when the moving card returns to the list.
            val faceWidth = originBounds?.width?.takeIf { it > 0f }
                ?.let { with(density) { it.toDp() } } ?: cardWidth
            val faceHeight = originBounds?.height?.takeIf { it > 0f }
                ?.let { with(density) { it.toDp() } } ?: (faceWidth / CardFaceImageProcessor.CARD_ASPECT_RATIO)
            val faceWidthPx = with(density) { faceWidth.toPx() }
            val faceHeightPx = with(density) { faceHeight.toPx() }
            val centerY = with(density) { ((viewportTop + viewportBottom) / 2).toPx() }
            val source = originBounds?.takeIf { it.width > 0 && it.height > 0 }
                ?.translate(-windowOffset)
                ?: Rect(
                    (widthPx - cardWidthPx) / 2,
                    centerY - cardHeightPx / 2,
                    (widthPx + cardWidthPx) / 2,
                    centerY + cardHeightPx / 2,
                )
            val topPx = with(density) { viewportTop.toPx() }
            val bottomPx = with(density) { viewportBottom.toPx() }
            val gap = with(density) { 52.dp.toPx() }
            val deckHeight = cardHeightPx + displayCards.lastIndex * gap
            val overflow = (deckHeight - (bottomPx - topPx)).coerceAtLeast(0f)
            val deckStart = (bottomPx - deckHeight).coerceAtLeast(topPx)
            val pageTravelPx = maxOf(cardHeightPx, maxHeightPx - topPx)

            SideEffect {
                stepPx = (cardHeightPx * 0.9f).coerceAtLeast(1f)
                overflowPx = overflow
                deckStartPx = deckStart
                topPxRef = topPx
                bottomPxRef = bottomPx
                cardHeightPxRef = cardHeightPx
                gapPxRef = gap
            }

            LaunchedEffect(layered, overflow) {
                if (layered) {
                    deckShift = walletLayeredTargetShift(
                        slot = focusIndex,
                        deckStart = deckStart,
                        topPx = topPx,
                        bottomPx = bottomPx,
                        cardHeightPx = cardHeightPx,
                        gapPx = gap,
                        overflow = overflow,
                    )
                } else {
                    deckShift = 0f
                }
            }

            val deckRange by remember(displayCards.size, deckStart, bottomPx, gap) {
                derivedStateOf {
                    walletLayeredVisibleRange(
                        deckShift = deckShift.coerceIn(0f, overflow),
                        deckStart = deckStart,
                        bottomPx = bottomPx,
                        gapPx = gap,
                        count = displayCards.size,
                    )
                }
            }
            val composedSlots by remember(
                displayCards,
                looping,
                blend,
                deckRange,
                visibleRange,
                reorderState.liftedCardId,
                extractingSlot,
            ) {
                derivedStateOf {
                    val count = displayCards.size
                    if (count == 0) return@derivedStateOf emptyList<Int>()
                    val base = when {
                        blend <= 0.001f -> visibleRange.toList()
                        blend >= 0.999f -> deckRange.toList()
                        else -> {
                            val clampedClassic = visibleRange.first.coerceAtLeast(0)..visibleRange.last.coerceAtMost(count - 1)
                            val union = LinkedHashSet<Int>(clampedClassic.count() + deckRange.count())
                            for (s in clampedClassic) union.add(s)
                            for (s in deckRange) union.add(s)
                            union.toList()
                        }
                    }
                    val liftedId = reorderState.liftedCardId
                    val extraSlot = when {
                        liftedId != null && !looping -> displayCards.indexOfFirst { it.id == liftedId }.takeIf { it >= 0 }
                        extractingSlot != null && !looping -> extractingSlot?.takeIf { it in 0 until count }
                        else -> null
                    }
                    if (extraSlot != null && extraSlot !in base) base + extraSlot else base
                }
            }

            val interactive = isNavigationActive && !closing && !extracting && !reorderState.isActive && expansion.value > 0.95f
            val anchorIndex = if (closingIndex >= 0) closingIndex.coerceAtMost(displayCards.lastIndex) else focusIndex
            val anchorSlot = walletStackNearestSlot(anchorIndex, focusSlot, displayCards.size, looping)
            val chromeAlpha by remember {
                derivedStateOf {
                    smoothStackProgress((expansion.value - 0.32f) / 0.68f) * (1f - smoothStackProgress(reveal * 1.6f))
                }
            }

            Box(Modifier.fillMaxSize().zIndex(-2f).graphicsLayer { alpha = expansion.value }.background(background))

            val slot = extractingSlot
            val selected = slot?.let { displayCards[Math.floorMod(it, displayCards.size)] }
            val showingDetail = detailContent != null && selected != null && selected.id == extractingId
            // A slow lookup can finish after the card has stopped moving. Keep the stack
            // face in front until the measured destination has painted underneath it.
            val measured by remember(entry.stack.id) { derivedStateOf { detailBounds != null } }
            val arrival = remember(extractingId) { Animatable(0f) }
            LaunchedEffect(arrival, measured, motionEnabled) {
                if (measured) {
                    if (motionEnabled) arrival.animateTo(1f, tween(340, easing = LinearEasing))
                    else arrival.snapTo(1f)
                }
            }
            val arrived by remember(arrival) { derivedStateOf { arrival.value == 1f } }
            val detailSettled = showingDetail && detailAtRest && arrived
            if (detailContent != null && slot != null && selected != null && selected.id == extractingId) {
                val restingTop = if (layered) {
                    deckStart - deckShift.coerceIn(0f, overflow) + slot * gap
                } else centerY - cardHeightPx / 2f
                val travel = restingTop - (detailBounds?.top ?: topPx)
                val dragDistance = travel.coerceAtLeast(cardHeightPx * 0.55f)
                val motion = WalletDetailMotion(
                    onBounds = { bounds -> detailBounds = bounds.translate(-windowOffset) },
                    onPull = { distance ->
                        if (isNavigationActive && detailId == selected.id && extractJob?.isActive != true) {
                            pullingDetail = true
                            if (motionEnabled) reveal = (1f - distance / dragDistance).coerceIn(0f, 1f)
                        }
                    },
                    onRelease = { close, velocity ->
                        if (pullingDetail && extractingId == selected.id) {
                            settleExtract(slot, !close, -velocity / dragDistance)
                        }
                    },
                    showHero = { reveal >= 0.95f && arrival.value >= 0.75f },
                    contentProgress = { minOf(reveal, arrival.value) },
                )
                // The live detail stays behind the moving cards until its own hero can take over.
                key(selected.id) {
                    CompositionLocalProvider(LocalWalletDetailMotion provides motion) {
                        Box(
                            Modifier.fillMaxSize().zIndex(if (detailSettled) 1f else -1f)
                                .graphicsLayer {
                                    // Fade the detail toolbar and fields before the deck controls return.
                                    alpha = smoothStackProgress((reveal - 0.6f) / 0.35f) *
                                        smoothStackProgress(arrival.value / 0.72f)
                                }
                                .then(if (detailSettled) Modifier else Modifier.clearAndSetSemantics { })
                        ) {
                            detailContent(selected, handleBack)
                        }
                    }
                }
                if (!detailSettled || !isNavigationActive) {
                    // Block fresh touches during return without cancelling the active drag.
                    Box(Modifier.fillMaxSize().zIndex(2f).pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    })
                }
            }

            val scrollModifier = Modifier.fillMaxSize().testTag("wallet_stack_scroll")
                .then(if (showingDetail) Modifier.clearAndSetSemantics { } else Modifier)
                .scrollable(
                    state = scroll,
                    orientation = Orientation.Vertical,
                    flingBehavior = fling,
                    enabled = interactive && (!layered || overflow > 0f),
                )
                .walletLayeredExtractGesture(
                    enabled = layered && overflow == 0f,
                    canStart = { interactive && !changing && overflow == 0f },
                    slotAt = { touch ->
                        walletLayeredCardSlotAt(
                            touchX = touch.x,
                            touchY = touch.y,
                            widthPx = widthPx,
                            cardWidthPx = cardWidthPx,
                            cardHeightPx = cardHeightPx,
                            deckTop = deckStart - deckShift.coerceIn(0f, overflow),
                            topPx = topPx,
                            bottomPx = bottomPx,
                            gapPx = gap,
                            count = displayCards.size,
                        )
                    },
                    travelForSlot = { slot ->
                        (deckStart - deckShift.coerceIn(0f, overflow) + slot * gap - topPx)
                            .coerceAtLeast(cardHeightPx * 0.35f)
                    },
                    onStart = ::startExtract,
                    onDrag = { deltaFraction ->
                        if (extractingSlot != null && extractJob?.isActive != true) {
                            reveal = (reveal - deltaFraction).coerceIn(0f, 1f)
                        }
                    },
                    onFinish = { slot, velocityY, cancelled ->
                        if (extractingSlot == slot && extractJob?.isActive != true) {
                            val travel = (deckStart - deckShift.coerceIn(0f, overflow) + slot * gap - topPx)
                                .coerceAtLeast(cardHeightPx * 0.35f)
                            val revealVelocity = (-velocityY / travel).coerceIn(-6f, 6f)
                            val show = !cancelled && (reveal + revealVelocity * 0.145f > 0.40f)
                            settleExtract(slot, show, revealVelocity)
                        }
                    },
                )
                .walletLayeredReorderGesture(
                    enabled = layered && onReorder != null,
                    reorderState = reorderState,
                    canStart = { interactive && !changing && reorderState.localCards == null && displayCards.size > 1 },
                    cardsProvider = { displayCards },
                    deckStartProvider = { deckStart },
                    deckShiftProvider = { deckShift.coerceIn(0f, overflow) },
                    onDeckShiftChange = { updatedShift ->
                        deckShift = updatedShift.coerceIn(0f, overflow)
                    },
                    widthPxProvider = { widthPx },
                    cardWidthPxProvider = { cardWidthPx },
                    cardHeightPxProvider = { cardHeightPx },
                    topPxProvider = { topPx },
                    bottomPxProvider = { bottomPx },
                    gapPxProvider = { gap },
                    overflowProvider = { overflow },
                    pickupProvider = { pickup },
                    motionEnabledProvider = { motionEnabled },
                    scope = scope,
                    onBeforeStart = {
                        scope.launch { scroll.stopScroll(MutatePriority.PreventUserInput) }
                    },
                    onFocusSlot = { slot, cardId ->
                        position = slot.toFloat()
                        focusedCardId = cardId
                        latestOnFocus(cardId)
                    },
                    onCommitOrder = { orderedIds ->
                        val save = latestOnReorder
                        scope.launch {
                            try {
                                checkNotNull(save)(orderedIds)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                reorderState.rejectOrder()
                                position = cards.indexOfFirst { it.id == focusedCardId }.coerceAtLeast(0).toFloat()
                                android.widget.Toast.makeText(context, R.string.wallet_stack_save_error, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
                .semantics {
                    verticalScrollAxisRange = ScrollAxisRange(
                        { if (looping) focusIndex.toFloat() else position.coerceIn(0f, displayCards.lastIndex.toFloat()) },
                        { displayCards.lastIndex.toFloat() }
                    )
                    customActions = listOf(
                        CustomAccessibilityAction(nextLabel) { moveFocusBy(1) },
                        CustomAccessibilityAction(previousLabel) { moveFocusBy(-1) }
                    )
                }

            Box(scrollModifier) {
                // Only the neighbourhood is composed; transformations read scroll state during
                // drawing, so an entire wallet or all its bitmaps are never animated per frame.
                composedSlots.forEach { slot ->
                    val index = if (looping) Math.floorMod(slot, displayCards.size) else slot
                    val card = displayCards[index]
                    val primarySlot = walletStackNearestSlot(index, anchorSlot, displayCards.size, looping)
                    // Preserve the real card's remembered artwork when loop coordinates wrap or reorder shifts slots.
                    key(card.id, slot - primarySlot) {
                        val floating = reorderState.liftedCardId == card.id && slot == primarySlot && layered
                        val animatedSlot by animateFloatAsState(
                            targetValue = slot.toFloat(),
                            animationSpec = if (motionEnabled && layered && reorderState.isActive && !floating) {
                                spring(dampingRatio = 1f, stiffness = 460f)
                            } else {
                                snap()
                            },
                            label = "wallet_stack_slot",
                        )

                        // Reserve the last part of the gesture for handing off two aligned faces.
                        fun cardTravelProgress() = if (showingDetail) (reveal / 0.95f).coerceAtMost(1f) else reveal

                        fun Modifier.cardLayer(overlay: Boolean): Modifier = graphicsLayer {
                            val progress = expansion.value
                            val travel = smoothStackProgress(progress / 0.65f)
                            val spread = smoothStackProgress((progress - 0.32f) / 0.68f)
                            val p = blend
                            val selectedSlot = extractingSlot ?: anchorSlot

                            val classicSlotPose = walletStackPose(slot, position, cardWidthPx, cardHeightPx, widthPx, centerY)
                            val classicAnchorPose = walletStackPose(anchorSlot, position, cardWidthPx, cardHeightPx, widthPx, centerY)
                            val deckTop = deckStart - deckShift.coerceIn(0f, overflow)
                            val layeredSlotY = deckTop + animatedSlot * gap
                            val layeredAnchorY = deckTop + anchorSlot * gap

                            val cardTravel = cardTravelProgress()
                            val pose = walletStackRevealPose(
                                slot = slot,
                                selectedSlot = selectedSlot,
                                classicPose = classicSlotPose,
                                layeredTopY = layeredSlotY,
                                blend = p,
                                reveal = cardTravel,
                                topPx = topPx,
                                viewportHeightPx = maxHeightPx,
                                cardWidthPx = cardWidthPx,
                                cardHeightPx = cardHeightPx,
                                widthPx = widthPx,
                                gapPx = gap,
                                pageTravelPx = pageTravelPx,
                            )
                            val anchorPose = WalletStackPose(
                                x = lerp(classicAnchorPose.x, (widthPx - cardWidthPx) / 2f, p),
                                y = lerp(classicAnchorPose.y, layeredAnchorY, p),
                                scale = lerp(classicAnchorPose.scale, 1f, p),
                                alpha = lerp(classicAnchorPose.alpha, 1f, p),
                            )

                            if (floating) {
                                val landing = FastOutSlowInEasing.transform(reorderState.dropProgress)
                                val initialLift = if (reorderState.held) pickup else reorderState.releasedLift
                                val lift = initialLift * (1f - landing)
                                val liftScale = 1f + 0.025f * lift
                                val fromY = reorderState.draggedY - 8.dp.toPx() * initialLift
                                val destinationY = deckTop + slot * gap
                                val currentY = fromY + (destinationY - fromY) * landing
                                scaleX = liftScale * cardWidthPx / faceWidthPx
                                scaleY = liftScale * cardHeightPx / faceHeightPx
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = (widthPx - cardWidthPx * liftScale) / 2f
                                translationY = currentY
                                alpha = if (overlay) {
                                    1f - smoothStackProgress((reorderState.dropProgress - 0.65f) / 0.28f)
                                } else {
                                    1f
                                }
                                shadowElevation = if (overlay) 12.dp.toPx() * lift else 0f
                                shape = BankCardShape
                                clip = overlay
                            } else {
                                val restingScale = lerp(source.width / cardWidthPx, anchorPose.scale, travel) +
                                    (pose.scale - anchorPose.scale) * spread
                                scaleX = restingScale * cardWidthPx / faceWidthPx
                                val sourceScaleY = source.height / cardHeightPx
                                val scaleYCorrection = (sourceScaleY - source.width / cardWidthPx) * (1f - travel)
                                scaleY = (restingScale + scaleYCorrection) * cardHeightPx / faceHeightPx
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = lerp(source.left, anchorPose.x, travel) + (pose.x - anchorPose.x) * spread

                                val classicExpandY = lerp(source.top, anchorPose.y, travel) + (pose.y - anchorPose.y) * spread
                                val layeredFrontOutY = if (slot > anchorSlot && progress < 1f) {
                                    val slideAway = minOf(cardHeightPx * 0.45f, gap * 2.5f)
                                    lerp(source.top, anchorPose.y, travel) + (pose.y - anchorPose.y) + (1f - spread) * slideAway
                                } else {
                                    classicExpandY
                                }
                                translationY = lerp(classicExpandY, layeredFrontOutY, p)

                                if (slot == extractingSlot) {
                                    detailBounds?.let { target ->
                                        val alignment = smoothStackProgress(cardTravel) *
                                            smoothStackProgress(arrival.value / 0.75f)
                                        translationX += (target.left - (widthPx - cardWidthPx) / 2f) * alignment
                                        translationY += (target.top - topPx) * alignment
                                        scaleX += (target.width - cardWidthPx) / faceWidthPx * alignment
                                        scaleY += (target.height - cardHeightPx) / faceHeightPx * alignment
                                    }
                                }

                                alpha = if (slot == anchorSlot) {
                                    if (reveal > 0f) pose.alpha else 1f
                                } else {
                                    val expandAlpha = if (slot > anchorSlot && p > 0f) {
                                        lerp(spread, smoothStackProgress((spread - 0.18f) / 0.82f), p)
                                    } else {
                                        spread
                                    }
                                    expandAlpha * pose.alpha
                                }
                                if (showingDetail && slot == extractingSlot) {
                                    val handoff = minOf((reveal - 0.95f) / 0.05f, (arrival.value - 0.75f) / 0.25f)
                                    alpha *= 1f - smoothStackProgress(handoff)
                                }
                            }
                        }

                        val cardZIndex = when {
                            layered -> slot + 1f
                            slot == anchorSlot -> 30f
                            else -> 20f - abs(slot - anchorSlot)
                        }

                        Box(
                            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                .size(faceWidth, faceHeight)
                                .zIndex(cardZIndex)
                                .cardLayer(overlay = false)
                                .clickable(enabled = interactive) { openCard(slot) }
                                .then(
                                    if (slot == primarySlot) Modifier.testTag("wallet_stack_card_${card.id}")
                                        .semantics(mergeDescendants = true) { contentDescription = card.item.title }
                                    // Small stacks repeat visually across the seam, but assistive
                                    // technology should still encounter each real card only once.
                                    else Modifier.clearAndSetSemantics { }
                                )
                        ) {
                            if (slot == anchorSlot) {
                                WalletStackBackplates(
                                    (displayCards.size - 1).coerceAtMost(3),
                                    Modifier.fillMaxSize().graphicsLayer {
                                        alpha = 1f - smoothStackProgress((expansion.value - 0.32f) / 0.68f)
                                    }
                                )
                            }
                            if (cardFace != null) {
                                cardFace(card, Modifier.fillMaxSize())
                            } else {
                                fun coveredEdge(): Float {
                                    val classic = (position - slot).coerceIn(-1f, 1f)
                                    val stacked = if (slot < displayCards.lastIndex) 1f else 0f
                                    return lerp(classic, stacked, blend)
                                }
                                WalletStackFace(
                                    card, Modifier.fillMaxSize(),
                                    folded = {
                                        val spread = smoothStackProgress((expansion.value - 0.32f) / 0.68f)
                                        val unfold = if (slot == extractingSlot) cardTravelProgress() else 0f
                                        abs(coveredEdge()) * spread * (1f - unfold)
                                    },
                                    bottom = { if (coveredEdge() < 0f) 1f else 0f },
                                )
                            }
                            // Wash the artwork while keeping an opaque card surface. Fading the
                            // entire card would let text from cards behind it show through.
                            Box(
                                Modifier.fillMaxSize().clip(BankCardShape).graphicsLayer {
                                    alpha = if (slot == extractingSlot) {
                                        0f
                                    } else {
                                        (abs(slot - position) * 0.15f).coerceIn(0f, 0.8f) *
                                            (1f - blend) *
                                            smoothStackProgress((expansion.value - 0.32f) / 0.68f)
                                    }
                                }.background(background)
                            )
                        }

                        // Fade the lifted face into the exact same pose underneath neighboring cards on landing.
                        if (floating) {
                            Box(
                                Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                    .size(faceWidth, faceHeight)
                                    .zIndex(displayCards.size + 4f)
                                    .clearAndSetSemantics { }
                                    .cardLayer(overlay = true)
                            ) {
                                if (cardFace != null) cardFace(card, Modifier.fillMaxSize())
                                else WalletStackFace(card, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }

            val topScrimHeight = viewportTop + lerpDp(38.dp, 10.dp, blend)
            val bottomScrimHeight = maxHeight - viewportBottom + lerpDp(28.dp, 10.dp, blend)
            Box(
                Modifier.fillMaxWidth().height(topScrimHeight).align(Alignment.TopCenter)
                    .graphicsLayer { alpha = chromeAlpha }
                    .background(Brush.verticalGradient(0f to background, 0.7f to background, 1f to Color.Transparent))
            )
            Box(
                Modifier.fillMaxWidth().height(bottomScrimHeight).align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = chromeAlpha }
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to background, 1f to background))
            )

            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .then(if (showingDetail) Modifier.clearAndSetSemantics { } else Modifier)
                    .padding(
                        top = safeInsets.calculateTopPadding() + 12.dp,
                        start = 20.dp,
                        end = if (onManage != null) 8.dp else 16.dp,
                    )
                    .graphicsLayer { alpha = chromeAlpha },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stackName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.wallet_stack_browse_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    sourceName(displayCards[focusIndex])?.let { sourceLabel ->
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                WalletStackStyleSwitcher(
                    layered = layered,
                    enabled = interactive,
                    showIcons = showStyleIcons,
                    onSelect = { targetMode ->
                        if (layered != targetMode && interactive) {
                            scope.launch { scroll.stopScroll(MutatePriority.PreventUserInput) }
                            position = focusIndex.toFloat()
                            layered = targetMode
                        }
                    },
                )
                if (onManage != null) {
                    IconButton(
                        onClick = { if (isNavigationActive) onManage() },
                        enabled = !closing && !extracting && !reorderState.isActive,
                    ) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.wallet_stack_manage))
                    }
                }
            }

            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
                    .then(if (showingDetail) Modifier.clearAndSetSemantics { } else Modifier)
                    .graphicsLayer { alpha = chromeAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.wallet_stack_position, focusIndex + 1, displayCards.size),
                    modifier = Modifier.testTag("wallet_stack_position"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = requestCollapse,
                    enabled = !closing && !extracting && !reorderState.isActive,
                    modifier = Modifier.heightIn(min = 52.dp).testTag("wallet_stack_collapse"),
                ) {
                    Icon(Icons.Rounded.Layers, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.wallet_stack_collapse))
                }
            }
        }
    }
}

@Composable
private fun WalletStackStyleSwitcher(
    layered: Boolean,
    enabled: Boolean,
    showIcons: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(false, true).forEach { mode ->
            val active = layered == mode
            val shape = if (active) {
                CircleShape
            } else {
                RoundedCornerShape(
                    topStart = if (mode) 6.dp else 24.dp,
                    topEnd = if (mode) 24.dp else 6.dp,
                    bottomEnd = if (mode) 24.dp else 6.dp,
                    bottomStart = if (mode) 6.dp else 24.dp,
                )
            }
            Surface(
                selected = active,
                onClick = { if (!active) onSelect(mode) },
                enabled = enabled,
                shape = shape,
                color = if (active) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant,
                modifier = if (!active) Modifier.testTag("wallet_stack_style") else Modifier,
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (showIcons) 12.dp else 10.dp,
                        vertical = 9.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showIcons) {
                        Icon(
                            imageVector = if (mode) Icons.Rounded.Layers else Icons.Rounded.ViewCarousel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = stringResource(if (mode) R.string.wallet_style_layered else R.string.wallet_style_classic),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
