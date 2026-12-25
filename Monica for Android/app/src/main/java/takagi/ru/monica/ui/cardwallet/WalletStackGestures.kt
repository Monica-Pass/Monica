package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Holds transient drag-and-drop reorder state for the layered wallet deck.
 * Keeps the picked card smoothly lifted above neighbors, eases it back into its final z-order
 * slot on release, and restores the pre-drag snapshot on cancellation or interruption.
 */
@Stable
internal class WalletLayeredReorderState {
    var liftedCardId by mutableStateOf<Long?>(null)
        private set
    var held by mutableStateOf(false)
        private set
    var draggedY by mutableFloatStateOf(0f)
        private set
    var dropProgress by mutableFloatStateOf(0f)
        private set
    var releasedLift by mutableFloatStateOf(0f)
        private set
    var localCards by mutableStateOf<List<WalletListItem>?>(null)
        private set

    private var originalCards: List<WalletListItem>? = null
    private var lastExternalIds: List<Long>? = null
    private var dropJob: Job? = null

    val isActive: Boolean
        get() = liftedCardId != null

    fun start(cards: List<WalletListItem>, slot: Int, initialY: Float): Boolean {
        if (slot !in cards.indices || cards.size <= 1) return false
        dropJob?.cancel()
        dropJob = null
        originalCards = cards
        localCards = cards
        dropProgress = 0f
        releasedLift = 0f
        draggedY = initialY
        liftedCardId = cards[slot].id
        held = true
        return true
    }

    fun drag(
        deltaY: Float,
        deckStart: Float,
        topPx: Float,
        bottomPx: Float,
        gapPx: Float,
        overflow: Float,
        currentDeckShift: Float,
    ): Float {
        val activeId = liftedCardId
        val current = localCards
        if (!held || activeId == null || current == null || current.size <= 1) return currentDeckShift
        val step = walletLayeredDragStep(
            currentDraggedY = draggedY,
            deltaY = deltaY,
            currentDeckShift = currentDeckShift,
            deckStart = deckStart,
            topPx = topPx,
            bottomPx = bottomPx,
            gapPx = gapPx,
            overflow = overflow,
            lastIndex = current.lastIndex,
        )
        draggedY = step.draggedY
        val from = current.indexOfFirst { it.id == activeId }
        if (from >= 0 && from != step.targetSlot) {
            localCards = current.toMutableList().apply { add(step.targetSlot, removeAt(from)) }
        }
        return step.deckShift
    }

    fun finish(
        cancel: Boolean,
        currentPickup: Float,
        motionEnabled: Boolean,
        scope: CoroutineScope,
        onFocusSlot: (Int, Long) -> Unit,
        onCommitOrder: (List<Long>) -> Unit,
    ) {
        if (!held) return
        val activeId = liftedCardId ?: run {
            resetDropVisuals()
            return
        }
        val snapshotOriginal = originalCards
        releasedLift = currentPickup
        held = false
        if (cancel) {
            localCards = null
        }
        val finalCards = localCards ?: snapshotOriginal ?: run {
            resetDropVisuals()
            return
        }
        val changed = !cancel && snapshotOriginal != null &&
            (finalCards.size != snapshotOriginal.size ||
                finalCards.indices.any { finalCards[it].id != snapshotOriginal[it].id })
        if (!cancel && !changed) {
            localCards = null
        }
        if (!cancel) {
            val slot = finalCards.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
            onFocusSlot(slot, activeId)
        }
        if (changed) {
            onCommitOrder(finalCards.map(WalletListItem::id))
        }
        if (!motionEnabled) {
            resetDropVisuals()
            return
        }
        dropJob?.cancel()
        dropJob = scope.launch {
            try {
                animate(0f, 1f, animationSpec = tween(360, easing = LinearEasing)) { fraction, _ ->
                    dropProgress = fraction
                }
            } finally {
                resetDropVisuals()
            }
        }
    }

    fun cancelImmediate() {
        dropJob?.cancel()
        dropJob = null
        if (held) {
            localCards = null
        }
        resetDropVisuals()
    }

    fun reconcileExternalCards(externalIds: List<Long>) {
        val previous = lastExternalIds
        lastExternalIds = externalIds
        if (previous == null || previous == externalIds) return
        val current = localCards
        val matchesLocal = current != null &&
            current.size == externalIds.size &&
            current.indices.all { current[it].id == externalIds[it] }
        if (matchesLocal) {
            // Authoritative storage caught up with the local reorder; keep any landing animation smooth.
            localCards = null
            originalCards = null
        } else {
            rejectOrder()
        }
    }

    fun rejectOrder() {
        localCards = null
        originalCards = null
        dropJob?.cancel()
        resetDropVisuals()
    }

    private fun resetDropVisuals() {
        originalCards = null
        held = false
        liftedCardId = null
        dropProgress = 0f
        releasedLift = 0f
        dropJob = null
    }
}

@Composable
internal fun Modifier.walletLayeredReorderGesture(
    enabled: Boolean,
    reorderState: WalletLayeredReorderState,
    canStart: () -> Boolean,
    cardsProvider: () -> List<WalletListItem>,
    deckStartProvider: () -> Float,
    deckShiftProvider: () -> Float,
    onDeckShiftChange: (Float) -> Unit,
    widthPxProvider: () -> Float,
    cardWidthPxProvider: () -> Float,
    cardHeightPxProvider: () -> Float,
    topPxProvider: () -> Float,
    bottomPxProvider: () -> Float,
    gapPxProvider: () -> Float,
    overflowProvider: () -> Float,
    pickupProvider: () -> Float,
    motionEnabledProvider: () -> Boolean,
    scope: CoroutineScope,
    onBeforeStart: () -> Unit,
    onFocusSlot: (Int, Long) -> Unit,
    onCommitOrder: (List<Long>) -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val latestCanStart by rememberUpdatedState(canStart)
    val latestCards by rememberUpdatedState(cardsProvider)
    val latestDeckStart by rememberUpdatedState(deckStartProvider)
    val latestDeckShift by rememberUpdatedState(deckShiftProvider)
    val latestOnDeckShiftChange by rememberUpdatedState(onDeckShiftChange)
    val latestWidthPx by rememberUpdatedState(widthPxProvider)
    val latestCardWidthPx by rememberUpdatedState(cardWidthPxProvider)
    val latestCardHeightPx by rememberUpdatedState(cardHeightPxProvider)
    val latestTopPx by rememberUpdatedState(topPxProvider)
    val latestBottomPx by rememberUpdatedState(bottomPxProvider)
    val latestGapPx by rememberUpdatedState(gapPxProvider)
    val latestOverflow by rememberUpdatedState(overflowProvider)
    val latestPickup by rememberUpdatedState(pickupProvider)
    val latestMotionEnabled by rememberUpdatedState(motionEnabledProvider)
    val latestOnBeforeStart by rememberUpdatedState(onBeforeStart)
    val latestOnFocusSlot by rememberUpdatedState(onFocusSlot)
    val latestOnCommitOrder by rememberUpdatedState(onCommitOrder)

    if (!enabled) return this
    return pointerInput(reorderState) {
        detectDragGesturesAfterLongPress(
            onDragStart = { touch ->
                if (!latestCanStart()) return@detectDragGesturesAfterLongPress
                val currentCards = latestCards()
                val deckStart = latestDeckStart()
                val deckShift = latestDeckShift()
                val gap = latestGapPx()
                val deckTop = deckStart - deckShift
                val slot = walletLayeredCardSlotAt(
                    touchX = touch.x,
                    touchY = touch.y,
                    widthPx = latestWidthPx(),
                    cardWidthPx = latestCardWidthPx(),
                    cardHeightPx = latestCardHeightPx(),
                    deckTop = deckTop,
                    topPx = latestTopPx(),
                    bottomPx = latestBottomPx(),
                    gapPx = gap,
                    count = currentCards.size,
                ) ?: return@detectDragGesturesAfterLongPress
                latestOnBeforeStart()
                if (reorderState.start(currentCards, slot, deckTop + slot * gap)) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
            onDrag = { change, dragAmount ->
                if (reorderState.held) {
                    change.consume()
                    val updatedShift = reorderState.drag(
                        deltaY = dragAmount.y,
                        deckStart = latestDeckStart(),
                        topPx = latestTopPx(),
                        bottomPx = latestBottomPx(),
                        gapPx = latestGapPx(),
                        overflow = latestOverflow(),
                        currentDeckShift = latestDeckShift(),
                    )
                    latestOnDeckShiftChange(updatedShift)
                }
            },
            onDragEnd = {
                reorderState.finish(
                    cancel = false,
                    currentPickup = latestPickup(),
                    motionEnabled = latestMotionEnabled(),
                    scope = scope,
                    onFocusSlot = latestOnFocusSlot,
                    onCommitOrder = latestOnCommitOrder,
                )
            },
            onDragCancel = {
                reorderState.finish(
                    cancel = true,
                    currentPickup = latestPickup(),
                    motionEnabled = latestMotionEnabled(),
                    scope = scope,
                    onFocusSlot = latestOnFocusSlot,
                    onCommitOrder = latestOnCommitOrder,
                )
            },
        )
    }
}

@Composable
internal fun Modifier.walletLayeredExtractGesture(
    enabled: Boolean,
    canStart: () -> Boolean,
    slotAt: (Offset) -> Int?,
    travelForSlot: (Int) -> Float,
    onStart: (Int) -> Unit,
    onDrag: (Float) -> Unit,
    onFinish: (slot: Int, velocityPxPerSec: Float, cancelled: Boolean) -> Unit,
): Modifier {
    val latestCanStart by rememberUpdatedState(canStart)
    val latestSlotAt by rememberUpdatedState(slotAt)
    val latestTravelForSlot by rememberUpdatedState(travelForSlot)
    val latestOnStart by rememberUpdatedState(onStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnFinish by rememberUpdatedState(onFinish)

    if (!enabled) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!latestCanStart()) return@awaitEachGesture
            val slot = latestSlotAt(down.position) ?: return@awaitEachGesture
            var started = false
            var accumulatedY = 0f
            val tracker = VelocityTracker()
            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                // Pulling a card upward extracts it; downward drags stay passive.
                if (over < 0f && latestCanStart()) {
                    started = true
                    accumulatedY = over
                    val travel = latestTravelForSlot(slot).coerceAtLeast(1f)
                    tracker.addPosition(down.uptimeMillis, Offset.Zero)
                    tracker.addPosition(change.uptimeMillis, Offset(0f, accumulatedY))
                    latestOnStart(slot)
                    latestOnDrag(over / travel)
                    change.consume()
                }
            }
            if (!started || start == null) return@awaitEachGesture
            val travel = latestTravelForSlot(slot).coerceAtLeast(1f)
            var completed = false
            try {
                completed = verticalDrag(start.id) { change ->
                    val dy = change.positionChange().y
                    if (dy != 0f) {
                        accumulatedY += dy
                        tracker.addPosition(change.uptimeMillis, Offset(0f, accumulatedY))
                        latestOnDrag(dy / travel)
                        change.consume()
                    }
                }
            } finally {
                val velocityY = if (completed) tracker.calculateVelocity().y else 0f
                latestOnFinish(slot, velocityY, !completed)
            }
        }
    }
}
