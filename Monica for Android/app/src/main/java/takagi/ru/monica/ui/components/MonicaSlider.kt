/*
 * Adapted from ImageToolbox FancySlider.kt.
 * Copyright (c) 2026 T8RIN (Malik Mukhametzyanov)
 * Licensed under the Apache License, Version 2.0.
 * https://www.apache.org/licenses/LICENSE-2.0
 * Distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND.
 *
 * Modified for Monica, 2026-11-25: use the standard Material3 interaction engine,
 * distance-based wheel rotation, retained touch targets, app/system preferences,
 * and throttled user-action haptics. See assets/licenses/ImageToolbox.txt.
 */
package takagi.ru.monica.ui.components

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.roundToInt
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

internal val MonicaSliderTrackThickness = 38.dp
internal val MonicaSliderWheelDiameter = 26.dp
internal const val MonicaSliderWheelRollTweenMs = 80

/** Distance-based wheel rotation so the scalloped thumb rolls without slipping along [travelPx]. */
internal fun monicaSliderWheelRotation(
    fraction: Float,
    travelPx: Float,
    wheelDiameterPx: Float,
    reverseDirection: Boolean = false,
): Float {
    if (travelPx <= 0f || wheelDiameterPx <= 0f) return 0f
    val direction = if (reverseDirection) -1f else 1f
    return direction * fraction.coerceIn(0f, 1f) * travelPx / (PI.toFloat() * wheelDiameterPx) * 360f
}

/** Whether Monica's slider wheel rolling animations are allowed under app and system settings. */
@Composable
internal fun rememberMonicaSliderMotionEnabled(): Boolean =
    LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled()

/** Caches the scaled [SliderWheelShape] path for custom Canvas-rendered sliders. */
internal class MonicaSliderWheelPathCache {
    private var cachedDiameter: Float = -1f
    private var cachedPath: Path? = null

    fun pathFor(diameterPx: Float, layoutDirection: LayoutDirection, density: Density): Path {
        val existing = cachedPath
        if (existing != null && cachedDiameter == diameterPx) return existing
        val outline = SliderWheelShape.createOutline(
            size = Size(diameterPx, diameterPx),
            layoutDirection = layoutDirection,
            density = density,
        ) as Outline.Generic
        cachedDiameter = diameterPx
        cachedPath = outline.path
        return outline.path
    }
}

/** Draws [SliderWheelShape] centered at [center] with optional press halo, drop shadow, and outline. */
internal fun DrawScope.drawMonicaSliderWheel(
    center: Offset,
    diameterPx: Float,
    rotationDegrees: Float,
    color: Color,
    pathCache: MonicaSliderWheelPathCache,
    shadowColor: Color = Color.Transparent,
    shadowOffsetY: Float = 0f,
    haloColor: Color = Color.Transparent,
    haloRadiusPx: Float = 0f,
    borderColor: Color = Color.Transparent,
    borderWidthPx: Float = 0f,
) {
    if (diameterPx <= 0f) return
    if (haloColor.alpha > 0f && haloRadiusPx > 0f) {
        drawCircle(color = haloColor, radius = haloRadiusPx, center = center)
    }
    val wheelPath = pathCache.pathFor(diameterPx, layoutDirection, this)
    val radius = diameterPx / 2f
    if (shadowColor.alpha > 0f) {
        rotate(degrees = rotationDegrees, pivot = Offset(center.x, center.y + shadowOffsetY)) {
            translate(left = center.x - radius, top = center.y - radius + shadowOffsetY) {
                drawPath(path = wheelPath, color = shadowColor)
            }
        }
    }
    rotate(degrees = rotationDegrees, pivot = center) {
        translate(left = center.x - radius, top = center.y - radius) {
            drawPath(path = wheelPath, color = color)
            if (borderColor.alpha > 0f && borderWidthPx > 0f) {
                drawPath(path = wheelPath, color = borderColor, style = Stroke(width = borderWidthPx))
            }
        }
    }
}

/** ImageToolbox's filled track and rolling thumb, with Material's input and semantics. */
@Composable
fun MonicaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(
        activeTrackColor = MaterialTheme.colorScheme.primaryContainer,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        thumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
        activeTickColor = MaterialTheme.colorScheme.onPrimaryContainer,
        inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    state.value = value
    val haptic = rememberHapticFeedback()
    val ticks = remember(steps, valueRange) { SliderTickGate(value, valueRange, steps) }
    // Reloading a setting or changing it elsewhere never produces a vibration.
    SideEffect { ticks.synchronize(value) }
    val layoutDirection = LocalLayoutDirection.current
    val motion = rememberMonicaSliderMotionEnabled()
    var trackWidth by remember { mutableIntStateOf(0) }
    val thumbDiameter = with(LocalDensity.current) { MonicaSliderWheelDiameter.toPx() }
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0f) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
    val targetRotation = monicaSliderWheelRotation(
        fraction = fraction,
        travelPx = trackWidth.toFloat(),
        wheelDiameterPx = thumbDiameter,
        reverseDirection = layoutDirection == LayoutDirection.Rtl,
    )
    // Integer detents can jump by almost a whole petal, making the wheel look stationary.
    // Interpolate those angles; initialise at the measured position without a startup spin.
    val wheelRotation by if (motion && trackWidth > 0) {
        animateFloatAsState(
            targetRotation,
            tween(MonicaSliderWheelRollTweenMs, easing = LinearEasing),
            label = "sliderWheelRotation",
        )
    } else {
        rememberUpdatedState(0f)
    }

    Slider(
        state = state,
        onValueChange = { next ->
            if (enabled) {
                if (ticks.onUserValue(next, SystemClock.uptimeMillis())) haptic.performSliderTick()
                onValueChange(next)
            }
        },
        modifier = modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp),
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource,
        thumb = {
            Spacer(
                Modifier
                    .zIndex(1f)
                    .size(MonicaSliderWheelDiameter)
                    .graphicsLayer {
                        rotationZ = wheelRotation
                    }
                    .indication(interactionSource, ripple(bounded = false, radius = 24.dp))
                    .hoverable(interactionSource, enabled)
                    .background(if (enabled) colors.thumbColor else colors.disabledThumbColor, SliderWheelShape)
            )
        },
        track = {
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(MonicaSliderTrackThickness).onSizeChanged { trackWidth = it.width }) {
                val active = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor
                val inactive = if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor
                val activeTick = if (enabled) colors.activeTickColor else colors.disabledActiveTickColor
                val inactiveTick = if (enabled) colors.inactiveTickColor else colors.disabledInactiveTickColor
                val isRtl = layoutDirection == LayoutDirection.Rtl
                val cap = size.height / 2f
                // Extend rounded caps beyond the thumb centres, as in FancyTrack.
                drawRoundRect(inactive, Offset(-cap, 0f), Size(size.width + cap * 2, size.height), CornerRadius(cap))
                val left = if (isRtl) size.width * (1f - fraction) - cap else -cap
                drawRoundRect(active, Offset(left, 0f), Size(size.width * fraction + cap * 2, size.height), CornerRadius(cap))
                if (steps > 0) {
                    // Keep dense integer ranges readable without drawing thousands of points.
                    val intervals = (steps + 1).coerceAtMost(100)
                    for (index in 0..intervals) {
                        val tick = index.toFloat() / intervals
                        val visual = if (isRtl) 1f - tick else tick
                        drawCircle(if (tick <= fraction) activeTick else inactiveTick,
                            radius = 1.dp.toPx(), center = Offset(size.width * visual, center.y))
                    }
                }
            }
            }
        },
    )
}

/** One tick per crossed detent, at most once every 32 ms; no queued catch-up buzz. */
internal class SliderTickGate(
    initialValue: Float,
    private val range: ClosedFloatingPointRange<Float>,
    steps: Int,
) {
    private val intervals = if (steps > 0) steps + 1 else 100
    private fun bucket(value: Float): Int {
        val span = range.endInclusive - range.start
        return if (span > 0f) (((value - range.start) / span).coerceIn(0f, 1f) * intervals).roundToInt() else 0
    }
    private var previous = bucket(initialValue)
    private var lastTick: Long? = null
    fun synchronize(value: Float) { previous = bucket(value) }
    fun onUserValue(value: Float, now: Long): Boolean {
        val next = bucket(value)
        val changed = next != previous
        previous = next
        if (!changed || lastTick?.let { now - it < 32L } == true) return false
        lastTick = now
        return true
    }
}
