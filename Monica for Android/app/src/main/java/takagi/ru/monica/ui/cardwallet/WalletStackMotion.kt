package takagi.ru.monica.ui.cardwallet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val WALLET_STACK_DRAG_RESISTANCE = 0.62f

internal data class WalletStackPose(
    val x: Float,
    val y: Float,
    val scale: Float,
    val alpha: Float = 1f,
)

/** Keep the scroll coordinate small, including after repeated backwards laps. */
internal fun walletStackLoopPosition(position: Float, count: Int): Float {
    if (count <= 1) return 0f
    val remainder = position % count
    return if (remainder < 0f) (remainder + count).let { if (it >= count) 0f else it } else remainder
}

internal fun walletStackFocusIndex(position: Float, count: Int, looping: Boolean): Int {
    if (count <= 1) return 0
    return if (looping) Math.floorMod(position.roundToInt(), count)
    else position.roundToInt().coerceIn(0, count - 1)
}

/** A bounded window of virtual slots lets the last card lead directly into the first. */
internal fun walletStackVisibleRange(position: Float, count: Int, looping: Boolean): IntRange {
    if (count <= 0) return IntRange.EMPTY
    val center = floor(position).toInt()
    return if (looping && count > 1) center - 3..center + 4
    else (center - 3).coerceAtLeast(0)..(center + 4).coerceAtMost(count - 1)
}

/** Choose one accessible copy per real card, nearest to the focused virtual slot. */
internal fun walletStackNearestSlot(index: Int, referenceSlot: Int, count: Int, looping: Boolean): Int {
    if (!looping || count <= 1) return index
    val distance = Math.floorMod(index - referenceSlot, count)
    return referenceSlot + if (distance > count / 2) distance - count else distance
}

/**
 * A departing card lifts clear of its neighbour before slipping into the upper back slot.
 * At the half-card layer change the faces do not intersect, in either scroll direction.
 */
internal fun walletStackPose(
    index: Int, position: Float, cardWidth: Float, cardHeight: Float, width: Float, centerY: Float,
): WalletStackPose {
    val distance = index - position
    val depth = abs(distance)
    val scale = (1f - 0.1f * depth * depth / (0.4f + depth)).coerceAtLeast(0.72f)
    val offset = if (distance < 0f) {
        if (depth <= 1f) {
            val lift = sin(PI.toFloat() * depth)
            // The slot curve and lift have matching tangents at both ends.
            -(0.72f * depth - 0.45f * depth * depth + 0.13f * depth * depth * depth + 0.54f * lift * lift)
        }
        else -0.4f - 0.21f * (depth - 1f) / (1f + (depth - 1f) * 0.18f)
    } else {
        if (depth <= 1f) 0.72f * depth
        else 0.72f + 0.72f * (depth - 1f) / (1f + (depth - 1f) * 0.45f)
    }
    return WalletStackPose(
        x = (width - cardWidth * scale) / 2f,
        y = centerY + offset * cardHeight - cardHeight * scale / 2f,
        scale = scale,
        // Recycle only at the hidden viewport edges, identically in both modes.
        alpha = smoothStackProgress((4f - depth) / 0.7f),
    )
}

internal fun walletStackReleaseVelocity(velocityPx: Float, stepPx: Float): Float =
    (-velocityPx / stepPx.coerceAtLeast(1f) * WALLET_STACK_DRAG_RESISTANCE).coerceIn(-3.4f, 3.4f)

/** Short, bounded momentum instead of a list fling that runs through many cards. */
internal fun walletStackSettleTarget(
    position: Float, velocity: Float, lastIndex: Int, looping: Boolean = false,
): Float {
    if (lastIndex <= 0) return 0f
    val target = (position + velocity.coerceIn(-3.4f, 3.4f) * 0.14f).roundToInt()
    // Animate through the seam before normalizing; clamping here would jump or stop.
    return (if (looping) target else target.coerceIn(0, lastIndex)).toFloat()
}

internal fun smoothStackProgress(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal data class WalletLayeredDragStep(
    val draggedY: Float,
    val deckShift: Float,
    val targetSlot: Int,
)

/** Visible layered deck slice with a one-card buffer on both edges for smooth scrolling and drag. */
internal fun walletLayeredVisibleRange(
    deckShift: Float,
    deckStart: Float,
    bottomPx: Float,
    gapPx: Float,
    count: Int,
): IntRange {
    if (count <= 0) return IntRange.EMPTY
    val safeGap = gapPx.coerceAtLeast(1f)
    val first = floor(deckShift / safeGap).toInt().coerceIn(0, count - 1)
    val last = ceil((bottomPx - deckStart + deckShift) / safeGap).toInt().coerceIn(0, count - 1)
    return (first - 1).coerceAtLeast(0)..(last + 1).coerceAtMost(count - 1).coerceAtLeast(first)
}

/** Position a tall layered deck so the focused card enters cleanly inside the viewport. */
internal fun walletLayeredTargetShift(
    slot: Int,
    deckStart: Float,
    topPx: Float,
    bottomPx: Float,
    cardHeightPx: Float,
    gapPx: Float,
    overflow: Float,
): Float {
    if (overflow <= 0f) return 0f
    val desiredTop = topPx + (bottomPx - topPx - cardHeightPx).coerceAtLeast(0f) * 0.35f
    return (deckStart + slot * gapPx - desiredTop).coerceIn(0f, overflow)
}

/** Hit-test the topmost visible card slot under a pointer coordinate in the layered deck. */
internal fun walletLayeredCardSlotAt(
    touchX: Float,
    touchY: Float,
    widthPx: Float,
    cardWidthPx: Float,
    cardHeightPx: Float,
    deckTop: Float,
    topPx: Float,
    bottomPx: Float,
    gapPx: Float,
    count: Int,
): Int? {
    if (count <= 0) return null
    if (touchY < topPx || touchY > bottomPx) return null
    if (abs(touchX - widthPx / 2f) > cardWidthPx / 2f) return null
    val last = count - 1
    val localY = touchY - deckTop
    if (localY < 0f || localY > last * gapPx + cardHeightPx) return null
    return (localY / gapPx.coerceAtLeast(1f)).toInt().coerceIn(0, last)
}

/** Advance a lifted layered card, auto-scrolling tall decks while keeping the picked header reachable. */
internal fun walletLayeredDragStep(
    currentDraggedY: Float,
    deltaY: Float,
    currentDeckShift: Float,
    deckStart: Float,
    topPx: Float,
    bottomPx: Float,
    gapPx: Float,
    overflow: Float,
    lastIndex: Int,
): WalletLayeredDragStep {
    val desiredY = currentDraggedY + deltaY
    val maxHeaderY = maxOf(topPx, bottomPx - gapPx)
    val boundedY = desiredY.coerceIn(topPx, maxHeaderY)
    val nextShift = (currentDeckShift + (desiredY - boundedY)).coerceIn(0f, overflow)
    val deckTop = deckStart - nextShift
    val clampedY = boundedY.coerceIn(deckTop, deckTop + lastIndex * gapPx)
    val targetSlot = ((clampedY - deckTop) / gapPx.coerceAtLeast(1f)).roundToInt().coerceIn(0, lastIndex)
    return WalletLayeredDragStep(clampedY, nextShift, targetSlot)
}

/**
 * Compute a non-intersecting card pose across classic/layered mode blending and card extraction.
 * Cards stay in their resting z-order: upper cards recede upward/behind while lower cards fan downward in front.
 */
internal fun walletStackRevealPose(
    slot: Int,
    selectedSlot: Int,
    classicPose: WalletStackPose,
    layeredTopY: Float,
    blend: Float,
    reveal: Float,
    topPx: Float,
    viewportHeightPx: Float,
    cardWidthPx: Float,
    cardHeightPx: Float,
    widthPx: Float,
    gapPx: Float,
    pageTravelPx: Float,
): WalletStackPose {
    val progress = reveal.coerceIn(0f, 1f)
    val p = blend.coerceIn(0f, 1f)

    val destinationY = when {
        slot == selectedSlot -> topPx
        slot < selectedSlot -> -cardHeightPx - (selectedSlot - slot) * gapPx
        else -> viewportHeightPx + (slot - selectedSlot) * gapPx
    }
    val classicScale = classicPose.scale + ((if (slot == selectedSlot) 1f else 0.9f) - classicPose.scale) * progress
    val classicY = classicPose.y + (destinationY - classicPose.y) * progress
    val classicX = (widthPx - cardWidthPx * classicScale) / 2f
    val classicAlpha = if (slot == selectedSlot) {
        classicPose.alpha + (1f - classicPose.alpha) * progress
    } else {
        classicPose.alpha * (1f - smoothStackProgress(progress * 1.5f))
    }

    val offset = (slot - selectedSlot).toFloat()
    val behind = (-offset).coerceIn(0f, 1f)
    val depth = behind * progress
    val below = offset.coerceIn(0f, 1f)
    val layeredTargetY = topPx + below * pageTravelPx + (offset - 1f).coerceAtLeast(0f) * gapPx - behind * topPx
    val layeredScale = 1f - 0.055f * depth
    val layeredY = layeredTopY + (layeredTargetY - layeredTopY) * progress
    val layeredX = (widthPx - cardWidthPx * layeredScale) / 2f
    val layeredAlpha = 1f - depth * depth

    return WalletStackPose(
        x = classicX + (layeredX - classicX) * p,
        y = classicY + (layeredY - classicY) * p,
        scale = classicScale + (layeredScale - classicScale) * p,
        alpha = classicAlpha + (layeredAlpha - classicAlpha) * p,
    )
}
