package takagi.ru.monica.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

@Composable
internal fun animatedPalette(target: ColorScheme, enabled: Boolean): ColorScheme {
    if (!enabled) return target
    // A new target cancels the old tween. Its starting point is the last displayed frame.
    return produceState(target, target) {
        val start = value
        if (start !== target) {
            animate(0f, 1f, animationSpec = tween(360, easing = FastOutSlowInEasing)) { fraction, _ ->
                value = paletteFrame(start, target, fraction)
            }
        }
    }.value
}

// During a light/dark inversion the interpolated text and fill can briefly be the same gray.
private fun readable(ink: Color, fill: Color): Color {
    val bg = fill.luminance()
    val fg = ink.luminance()
    if (maxOf(bg, fg) + 0.05f >= 4.5f * (minOf(bg, fg) + 0.05f)) return ink
    return if (bg > 0.179f) Color.Black else Color.White
}

internal fun paletteFrame(start: ColorScheme, end: ColorScheme, t: Float): ColorScheme {
    if (t <= 0f) return start
    if (t >= 1f) return end
    val inverseSurface = lerp(start.inverseSurface, end.inverseSurface, t)
    val primary = lerp(start.primary, end.primary, t)
    val primaryContainer = lerp(start.primaryContainer, end.primaryContainer, t)
    val secondary = lerp(start.secondary, end.secondary, t)
    val secondaryContainer = lerp(start.secondaryContainer, end.secondaryContainer, t)
    val tertiary = lerp(start.tertiary, end.tertiary, t)
    val tertiaryContainer = lerp(start.tertiaryContainer, end.tertiaryContainer, t)
    val background = lerp(start.background, end.background, t)
    val surface = lerp(start.surface, end.surface, t)
    val surfaceVariant = lerp(start.surfaceVariant, end.surfaceVariant, t)
    val error = lerp(start.error, end.error, t)
    val errorContainer = lerp(start.errorContainer, end.errorContainer, t)
    val primaryFixed = lerp(start.primaryFixed, end.primaryFixed, t)
    val primaryFixedDim = lerp(start.primaryFixedDim, end.primaryFixedDim, t)
    val secondaryFixed = lerp(start.secondaryFixed, end.secondaryFixed, t)
    val secondaryFixedDim = lerp(start.secondaryFixedDim, end.secondaryFixedDim, t)
    val tertiaryFixed = lerp(start.tertiaryFixed, end.tertiaryFixed, t)
    val tertiaryFixedDim = lerp(start.tertiaryFixedDim, end.tertiaryFixedDim, t)
    return end.copy(
        primary = primary,
        onPrimary = readable(lerp(start.onPrimary, end.onPrimary, t), primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = readable(lerp(start.onPrimaryContainer, end.onPrimaryContainer, t), primaryContainer),
        inversePrimary = lerp(start.inversePrimary, end.inversePrimary, t),
        secondary = secondary,
        onSecondary = readable(lerp(start.onSecondary, end.onSecondary, t), secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = readable(lerp(start.onSecondaryContainer, end.onSecondaryContainer, t), secondaryContainer),
        tertiary = tertiary,
        onTertiary = readable(lerp(start.onTertiary, end.onTertiary, t), tertiary),
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = readable(lerp(start.onTertiaryContainer, end.onTertiaryContainer, t), tertiaryContainer),
        background = background,
        onBackground = readable(lerp(start.onBackground, end.onBackground, t), background),
        surface = surface,
        onSurface = readable(lerp(start.onSurface, end.onSurface, t), surface),
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = readable(lerp(start.onSurfaceVariant, end.onSurfaceVariant, t), surfaceVariant),
        surfaceTint = lerp(start.surfaceTint, end.surfaceTint, t),
        inverseSurface = inverseSurface,
        inverseOnSurface = readable(lerp(start.inverseOnSurface, end.inverseOnSurface, t), inverseSurface),
        error = error,
        onError = readable(lerp(start.onError, end.onError, t), error),
        errorContainer = errorContainer,
        onErrorContainer = readable(lerp(start.onErrorContainer, end.onErrorContainer, t), errorContainer),
        outline = lerp(start.outline, end.outline, t),
        outlineVariant = lerp(start.outlineVariant, end.outlineVariant, t),
        scrim = lerp(start.scrim, end.scrim, t),
        surfaceBright = lerp(start.surfaceBright, end.surfaceBright, t),
        surfaceDim = lerp(start.surfaceDim, end.surfaceDim, t),
        surfaceContainer = lerp(start.surfaceContainer, end.surfaceContainer, t),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, end.surfaceContainerHigh, t),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, end.surfaceContainerHighest, t),
        surfaceContainerLow = lerp(start.surfaceContainerLow, end.surfaceContainerLow, t),
        surfaceContainerLowest = lerp(start.surfaceContainerLowest, end.surfaceContainerLowest, t),
        primaryFixed = primaryFixed,
        primaryFixedDim = primaryFixedDim,
        onPrimaryFixed = readable(lerp(start.onPrimaryFixed, end.onPrimaryFixed, t), primaryFixed),
        onPrimaryFixedVariant = readable(lerp(start.onPrimaryFixedVariant, end.onPrimaryFixedVariant, t), primaryFixedDim),
        secondaryFixed = secondaryFixed,
        secondaryFixedDim = secondaryFixedDim,
        onSecondaryFixed = readable(lerp(start.onSecondaryFixed, end.onSecondaryFixed, t), secondaryFixed),
        onSecondaryFixedVariant = readable(lerp(start.onSecondaryFixedVariant, end.onSecondaryFixedVariant, t), secondaryFixedDim),
        tertiaryFixed = tertiaryFixed,
        tertiaryFixedDim = tertiaryFixedDim,
        onTertiaryFixed = readable(lerp(start.onTertiaryFixed, end.onTertiaryFixed, t), tertiaryFixed),
        onTertiaryFixedVariant = readable(lerp(start.onTertiaryFixedVariant, end.onTertiaryFixedVariant, t), tertiaryFixedDim),
    )
}
