package takagi.ru.monica.ui.cardwallet

import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.MutableState
import kotlin.math.ceil
import kotlin.math.floor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalAnimatedVisibilityScope
import takagi.ru.monica.ui.components.BankCardShape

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
    cardFace: @Composable (WalletListItem, Modifier) -> Unit = { card, modifier -> WalletStackFace(card, modifier) },
) {
    val cards = entry.cards
    if (cards.isEmpty()) return
    var layered by layeredState
    val looping = !layered && loopEnabled && cards.size > 1
    var openingSlot by remember(entry.stack.id, cards, layered) { mutableStateOf<Int?>(null) }
    var opening by remember(entry.stack.id, cards, layered) { mutableStateOf(false) }
    var reveal by remember(entry.stack.id, cards, layered) { mutableFloatStateOf(0f) }
    val latestOpenCard by rememberUpdatedState(onOpenCard)
    val latestCards by rememberUpdatedState(cards)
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
    var stepPx by remember { mutableFloatStateOf(1f) }
    var closing by remember(entry.stack.id) { mutableStateOf(false) }
    var closingIndex by remember(entry.stack.id) { mutableIntStateOf(-1) }
    val expansion = remember(entry.stack.id) { Animatable(if (animateEntrance) 0f else 1f) }
    val focusIndex by remember(cards.size, looping) {
        derivedStateOf { walletStackFocusIndex(position, cards.size, looping) }
    }
    val focusSlot by remember(cards.size, looping) {
        derivedStateOf { if (looping) position.roundToInt() else focusIndex }
    }
    val visibleRange by remember(cards.size, looping) {
        derivedStateOf { walletStackVisibleRange(position, cards.size, looping) }
    }
    val latestOnOpened by rememberUpdatedState(onOpened)
    val latestOnFocus by rememberUpdatedState(onFocusedCardChanged)
    val latestOnCollapse by rememberUpdatedState(onCollapseStart)
    val latestOnRevealCover by rememberUpdatedState(onRevealCover)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val scroll = rememberScrollableState { delta ->
        if (closing || !isNavigationActive || cards.size <= 1) return@rememberScrollableState 0f
        val old = position
        if (layered) {
            position = (old - delta / stepPx).coerceIn(0f, cards.lastIndex.toFloat())
            return@rememberScrollableState (old - position) * stepPx
        }
        if (looping) {
            position = walletStackLoopPosition(old - delta / stepPx * WALLET_STACK_DRAG_RESISTANCE, cards.size)
            return@rememberScrollableState delta
        }
        val pullingPastEnd = old <= 0f && delta > 0f || old >= cards.lastIndex && delta < 0f
        val overpull = abs(old - old.coerceIn(0f, cards.lastIndex.toFloat()))
        val resistance = WALLET_STACK_DRAG_RESISTANCE *
            if (pullingPastEnd) 0.24f / (1f + overpull * 6f) else 1f
        position = (old - delta / stepPx * resistance).coerceIn(-0.2f, cards.lastIndex + 0.2f)
        (old - position) * stepPx / resistance
    }
    val settleSpring = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.0005f)
    }
    val fling = remember(cards.lastIndex, looping, layered) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                if (closing) return 0f
                val velocity = walletStackReleaseVelocity(initialVelocity, stepPx)
                val target = walletStackSettleTarget(position, velocity, cards.lastIndex, looping)
                // This animation remains inside scrollable's mutation, so a new drag or
                // collapse cancels it immediately. No second idle-time snap is scheduled.
                animate(position, target, initialVelocity = velocity, animationSpec = settleSpring) { value, _ ->
                    position = if (looping) walletStackLoopPosition(value, cards.size)
                    else value.coerceIn(-0.2f, cards.lastIndex + 0.2f)
                }
                return 0f
            }
        }
    }
    fun moveFocusBy(offset: Int): Boolean {
        if (closing || opening || !isNavigationActive || cards.size <= 1) return false
        if (!looping && focusIndex + offset !in cards.indices) return false
        scope.launch {
            scroll.scroll {
                val target = if (looping) (position.roundToInt() + offset).toFloat()
                else (focusIndex + offset).coerceIn(0, cards.lastIndex).toFloat()
                animate(position, target, animationSpec = settleSpring) { value, _ ->
                    position = if (looping) walletStackLoopPosition(value, cards.size) else value
                }
            }
        }
        return true
    }
    val requestCollapse: () -> Unit = {
        if (!closing && !opening && isNavigationActive) {
            closingIndex = focusIndex
            closing = true
            latestOnCollapse(cards[focusIndex].id)
            scope.launch {
                scroll.stopScroll(MutatePriority.PreventUserInput)
                expansion.animateTo(0f, tween(if (reduceAnimations) 0 else 360, easing = FastOutSlowInEasing))
                // Paint the real cover underneath the matching final animation frame before
                // removing the overlay. This avoids an empty or stale-cover frame.
                latestOnRevealCover()
                repeat(2) { withFrameNanos { } }
                latestOnDismiss()
            }
        }
    }

    LaunchedEffect(entry.stack.id) {
        if (animateEntrance) expansion.animateTo(1f, tween(if (reduceAnimations) 0 else 420, easing = FastOutSlowInEasing))
        latestOnOpened()
    }
    val cardIds = remember(cards) { cards.map(WalletListItem::id) }
    LaunchedEffect(cardIds, looping, layered) {
        scroll.stopScroll(MutatePriority.PreventUserInput)
        // Member changes and mode switches preserve the card, not its old numeric slot.
        val restoredIndex = cardIds.indexOf(focusedCardId).takeIf { it >= 0 } ?: focusIndex
        position = restoredIndex.toFloat()
        if (closing) closingIndex = restoredIndex
        snapshotFlow { focusIndex }.distinctUntilChanged().collect {
            focusedCardId = cards[it].id
            latestOnFocus(focusedCardId)
        }
    }
    fun settleCard(slot: Int, show: Boolean) {
        if (opening || closing || !isNavigationActive) return
        opening = true
        openingSlot = slot
        val index = Math.floorMod(slot, cards.size)
        scope.launch {
            try {
                scroll.stopScroll(MutatePriority.PreventUserInput)
                val target = if (show) 1f else 0f
                animate(reveal, target, animationSpec = tween(if (reduceAnimations) 0 else 240)) { value, _ ->
                    reveal = value
                }
                if (show && isNavigationActive && openingSlot == slot && latestCards == cards) {
                    position = index.toFloat()
                    focusedCardId = cards[index].id
                    latestOnFocus(focusedCardId)
                    latestOpenCard(cards[index])
                    // Some hosts keep the browser composed underneath a detail dialog.
                    withFrameNanos { }
                }
            } finally {
                openingSlot = null
                reveal = 0f
                opening = false
            }
        }
    }
    val stackName = title ?: stringResource(R.string.wallet_stack_default_name)
    val nextLabel = stringResource(R.string.wallet_stack_next)
    val previousLabel = stringResource(R.string.wallet_stack_previous)
    WalletStackOverlay {
        // Keep early return/back presses inside the stack until its page is interactive.
        BackHandler(enabled = handlesBack, onBack = requestCollapse)
        HighRefreshDuringMotion(!reduceAnimations && (expansion.isRunning || scroll.isScrollInProgress))
        val background = MaterialTheme.colorScheme.surface
        val density = LocalDensity.current
        val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
        var windowOffset by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(
            Modifier.fillMaxSize().testTag("wallet_stack_browser")
                .onGloballyPositioned { windowOffset = it.positionInWindow() }
                .semantics { paneTitle = stackName }
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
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
                ?: Rect((widthPx - cardWidthPx) / 2, centerY - cardHeightPx / 2,
                    (widthPx + cardWidthPx) / 2, centerY + cardHeightPx / 2)
            val topPx = with(density) { viewportTop.toPx() }
            val bottomPx = with(density) { viewportBottom.toPx() }
            val gap = with(density) { 52.dp.toPx() }
            val deckHeight = cardHeightPx + cards.lastIndex * gap
            val overflow = (deckHeight - (bottomPx - topPx)).coerceAtLeast(0f)
            val stride = overflow / cards.lastIndex.coerceAtLeast(1)
            val deckStart = (bottomPx - deckHeight).coerceAtLeast(topPx)
            SideEffect { stepPx = if (layered) stride.coerceAtLeast(1f) else cardHeightPx * 0.9f }
            val deckRange by remember(cards.size, stride, gap, bottomPx, deckStart) {
                derivedStateOf {
                    val shift = position * stride
                    val first = floor(shift / gap).toInt().coerceIn(cards.indices)
                    val last = ceil((bottomPx - deckStart + shift) / gap).toInt().coerceIn(cards.indices)
                    (first - 1).coerceAtLeast(0)..last.coerceAtLeast(first)
                }
            }
            fun poseOf(slot: Int): WalletStackPose = if (layered) {
                WalletStackPose((widthPx - cardWidthPx) / 2, deckStart + gap * slot - position * stride, 1f)
            } else walletStackPose(slot, position, cardWidthPx, cardHeightPx, widthPx, centerY)
            val interactive = isNavigationActive && !closing && !opening && expansion.value > 0.95f
            val anchorIndex = if (closingIndex >= 0) closingIndex.coerceAtMost(cards.lastIndex) else focusIndex
            val anchorSlot = walletStackNearestSlot(anchorIndex, focusSlot, cards.size, looping)

            Box(Modifier.fillMaxSize().graphicsLayer { alpha = expansion.value }.background(background))
            Box(
                Modifier.fillMaxSize().testTag("wallet_stack_scroll")
                    .scrollable(scroll, Orientation.Vertical, flingBehavior = fling,
                        enabled = interactive && (!layered || overflow > 0f))
                    .semantics {
                        verticalScrollAxisRange = ScrollAxisRange(
                            { if (looping) focusIndex.toFloat() else position.coerceIn(0f, cards.lastIndex.toFloat()) },
                            { cards.lastIndex.toFloat() }
                        )
                        customActions = listOf(
                            CustomAccessibilityAction(nextLabel) { moveFocusBy(1) },
                            CustomAccessibilityAction(previousLabel) { moveFocusBy(-1) }
                        )
                    }
            ) {
                // Only the neighbourhood is composed; transformations read scroll state during
                // drawing, so an entire wallet or all its bitmaps are never animated per frame.
                (if (layered) deckRange else visibleRange).forEach { slot ->
                    val index = if (looping) Math.floorMod(slot, cards.size) else slot
                    val card = cards[index]
                    val primarySlot = walletStackNearestSlot(index, anchorSlot, cards.size, looping)
                    // Preserve the real card's remembered artwork when loop coordinates wrap.
                    key(card.id, slot - primarySlot) {
                        Box(
                            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                .size(faceWidth, faceHeight)
                                .zIndex(when {
                                    slot == openingSlot -> Float.MAX_VALUE
                                    layered -> slot.toFloat()
                                    slot == anchorSlot -> 30f
                                    else -> 20f - abs(slot - anchorSlot)
                                })
                                .graphicsLayer {
                                    val progress = expansion.value
                                    val travel = smoothStackProgress(progress / 0.65f)
                                    val spread = smoothStackProgress((progress - 0.32f) / 0.68f)
                                    val anchor = poseOf(anchorSlot)
                                    val pose = poseOf(slot)
                                    val selected = slot == openingSlot
                                    val restingScale = lerp(source.width / cardWidthPx, anchor.scale, travel) +
                                        (pose.scale - anchor.scale) * spread
                                    val scale = if (selected) lerp(restingScale, 1f, reveal) else restingScale
                                    scaleX = scale * cardWidthPx / faceWidthPx
                                    val sourceScaleY = source.height / cardHeightPx
                                    val scaleYCorrection = (sourceScaleY - source.width / cardWidthPx) * (1f - travel)
                                    scaleY = (scale + scaleYCorrection) * cardHeightPx / faceHeightPx
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    translationX = lerp(source.left, anchor.x, travel) + (pose.x - anchor.x) * spread
                                    translationY = lerp(source.top, anchor.y, travel) + (pose.y - anchor.y) * spread
                                    if (selected) {
                                        translationX = lerp(translationX, (widthPx - cardWidthPx) / 2, reveal)
                                        translationY = lerp(translationY, topPx, reveal)
                                    } else {
                                        translationY += reveal * bottomPx
                                    }
                                    val opacity = if (slot == anchorSlot) 1f else spread * pose.alpha
                                    alpha = if (selected) opacity else opacity * (1f - reveal)
                                }
                                .then(if (layered && overflow == 0f) {
                                    val travel = (deckStart + slot * gap - topPx).coerceAtLeast(cardHeightPx * 0.35f)
                                    Modifier.draggable(
                                        state = rememberDraggableState { delta ->
                                            reveal = (reveal - delta / travel).coerceIn(0f, 1f)
                                        },
                                        orientation = Orientation.Vertical,
                                        enabled = interactive,
                                        onDragStarted = { openingSlot = slot },
                                        onDragStopped = { velocity ->
                                            settleCard(slot, reveal - velocity / travel * 0.145f > 0.4f)
                                        },
                                    )
                                } else Modifier)
                                .clickable(enabled = interactive) { settleCard(slot, true) }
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
                                    (cards.size - 1).coerceAtMost(3),
                                    Modifier.fillMaxSize().graphicsLayer {
                                        alpha = 1f - smoothStackProgress((expansion.value - 0.32f) / 0.68f)
                                    }
                                )
                            }
                            cardFace(card, Modifier.fillMaxSize())
                            // Wash the artwork while keeping an opaque card surface. Fading the
                            // entire card would let text from cards behind it show through.
                            Box(
                                Modifier.fillMaxSize().clip(BankCardShape).graphicsLayer {
                                    alpha = if (layered || slot == openingSlot) 0f else (abs(slot - position) * 0.15f).coerceIn(0f, 0.8f) *
                                        smoothStackProgress((expansion.value - 0.32f) / 0.68f)
                                }.background(background)
                            )
                        }
                    }
                }
            }

            Box(
                Modifier.fillMaxWidth().height(viewportTop + 38.dp).align(Alignment.TopCenter)
                    .graphicsLayer { alpha = smoothStackProgress((expansion.value - 0.32f) / 0.68f) }
                    .background(Brush.verticalGradient(0f to background, 0.7f to background, 1f to Color.Transparent))
            )
            Box(
                Modifier.fillMaxWidth().height(maxHeight - viewportBottom + 28.dp).align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = smoothStackProgress((expansion.value - 0.32f) / 0.68f) }
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to background, 1f to background))
            )
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .padding(top = safeInsets.calculateTopPadding() + 12.dp, start = 24.dp, end = 16.dp)
                    .graphicsLayer { alpha = smoothStackProgress((expansion.value - 0.32f) / 0.68f) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalIconButton(
                    modifier = Modifier.testTag("wallet_stack_style"),
                    enabled = interactive,
                    onClick = { layered = !layered },
                ) {
                    Icon(
                        if (layered) Icons.Default.ViewCarousel else Icons.Default.Layers,
                        stringResource(if (layered) R.string.wallet_style_classic else R.string.wallet_style_layered),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(stackName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.wallet_stack_browse_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    sourceName(cards[focusIndex])?.let { source ->
                        Text(source, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (onManage != null) IconButton(onClick = { if (isNavigationActive) onManage() }, enabled = !closing && !opening) {
                    Icon(Icons.Default.MoreVert, stringResource(R.string.wallet_stack_manage))
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
                    .graphicsLayer { alpha = smoothStackProgress((expansion.value - 0.32f) / 0.68f) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.wallet_stack_position, focusIndex + 1, cards.size),
                    modifier = Modifier.testTag("wallet_stack_position"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = requestCollapse,
                    enabled = !closing && !opening,
                    modifier = Modifier.heightIn(min = 52.dp).testTag("wallet_stack_collapse")
                ) {
                    Icon(Icons.Default.Layers, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.wallet_stack_collapse))
                }
            }
        }
    }
}
