package takagi.ru.monica.ui.common.pull

import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Velocity
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll

@Stable
data class PullToSearchStateHandle(
    val currentOffset: Float,
    val nestedScrollConnection: NestedScrollConnection,
    val gestureModifier: Modifier,
    val onVerticalDrag: (Float) -> Unit,
    val onDragEnd: () -> Unit,
    val onDragCancel: () -> Unit
)

@Composable
fun rememberPullToSearchState(
    isSearchExpanded: Boolean,
    searchTriggerDistance: Float,
    maxDragDistance: Float,
    onSearchTriggered: () -> Unit
): PullToSearchStateHandle {
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticFeedback()
    val onSearchTriggeredState by rememberUpdatedState(onSearchTriggered)
    var currentOffset by remember { mutableFloatStateOf(0f) }
    val searchExpandedState by rememberUpdatedState(isSearchExpanded)
    val focusDistance = with(LocalDensity.current) { 8.dp.toPx() }
    val returnMotion = remember { PullReturnMotion(focusDistance) }
    val animateReturn by rememberUpdatedState(
        LocalExpansionAnimationsEnabled.current && !LocalReduceAnimations.current
    )
    val gesture = remember {
        PullSearchGestureState(
            canTriggerSearch = { !searchExpandedState },
            onSearchThresholdReached = { haptic.performPullThreshold() },
            onSearchTriggered = {
                returnMotion.queueSearch { if (!searchExpandedState) onSearchTriggeredState() }
            },
            onGestureStarted = returnMotion::cancelSearch,
        )
    }

    fun updateOffset(newOffset: Float) {
        currentOffset = newOffset
        gesture.updatePull(currentOffset >= searchTriggerDistance)
    }

    fun interruptCollapseAnimation() = returnMotion.interrupt()

    fun collapsePullOffsetSmoothly(velocity: Float = 0f) {
        returnMotion.start(scope, currentOffset, maxDragDistance, velocity, animateReturn) {
            currentOffset = it
        }
    }

    fun onVerticalDrag(dragAmount: Float) {
        if (searchExpandedState) return
        // Empty content can use the drag callbacks without a nested scroll modifier.
        if (!gesture.isGestureActive) gesture.beginGesture()
        if (!gesture.canPull) return
        interruptCollapseAnimation()
        if (dragAmount < 0f) {
            updateOffset((currentOffset + dragAmount).coerceAtLeast(0f))
            return
        }
        if (dragAmount == 0f) return
        updateOffset(
            calculateSearchPullOffset(
                currentOffset = currentOffset,
                dragDelta = dragAmount,
                maxDragDistance = maxDragDistance
            )
        )
    }

    val onDragEnd: () -> Unit = {
        gesture.releaseSearch()
        collapsePullOffsetSmoothly()
    }
    val onDragCancel: () -> Unit = {
        gesture.cancelGesture()
        collapsePullOffsetSmoothly()
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            returnMotion.cancelSearch()
            gesture.cancelGesture()
            collapsePullOffsetSmoothly()
        }
    }

    val nestedScrollConnection = remember(searchTriggerDistance, maxDragDistance) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentOffset > 0f && available.y < 0f) {
                    interruptCollapseAnimation()
                    val newOffset = (currentOffset + available.y).coerceAtLeast(0f)
                    val consumed = currentOffset - newOffset
                    updateOffset(newOffset)
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput || searchExpandedState) return Offset.Zero
                gesture.onScroll(contentConsumed = consumed.y != 0f)
                if (
                    available.y > 0f &&
                    gesture.canPull
                ) {
                    interruptCollapseAnimation()
                    updateOffset(
                        calculateSearchPullOffset(
                            currentOffset = currentOffset,
                            dragDelta = available.y,
                            maxDragDistance = maxDragDistance
                        )
                    )
                    return available
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val wasPulled = currentOffset > 0f
                gesture.releaseSearch()
                collapsePullOffsetSmoothly(available.y)
                return if (wasPulled) Velocity(0f, available.y) else Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!gesture.isGestureActive && currentOffset > 0f) {
                    collapsePullOffsetSmoothly()
                }
                return Velocity.Zero
            }
        }
    }

    return PullToSearchStateHandle(
        currentOffset = currentOffset,
        nestedScrollConnection = nestedScrollConnection,
        gestureModifier = Modifier.observePullSearchGesture(gesture).nestedScroll(nestedScrollConnection),
        onVerticalDrag = ::onVerticalDrag,
        onDragEnd = onDragEnd,
        onDragCancel = onDragCancel
    )
}
