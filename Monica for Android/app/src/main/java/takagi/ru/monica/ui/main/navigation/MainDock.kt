package takagi.ru.monica.ui.main.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

@Composable
internal fun RowScope.MainDockItem(
    item: BottomNavItem,
    selected: Boolean,
    reduceAnimations: Boolean,
    onClick: () -> Unit,
) {
    val feedback = rememberHapticFeedback()
    val interactions = remember { MutableInteractionSource() }
    val pressed = interactions.collectIsPressedAsState()
    val targetFill = when {
        selected -> 1f
        pressed.value -> 0.32f
        else -> 0f
    }
    val fill = animateFloatAsState(
        targetValue = targetFill,
        animationSpec = if (reduceAnimations || pressed.value || selected) snap() else tween(90),
        label = "Dock selection",
    )
    // Start inactive tabs at the pressed radius so even a tap shorter than one frame rounds out.
    val roundness = animateFloatAsState(
        targetValue = if (selected && !pressed.value) 1f else 0f,
        animationSpec = when {
            reduceAnimations -> snap()
            pressed.value -> snap()
            selected -> tween(170)
            else -> tween(90)
        },
        label = "Dock corners",
    )
    val colors = NavigationBarItemDefaults.colors()
    // Material's pill-shaped ripple would otherwise draw a second outline over the pressed shape.
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        NavigationBarItem(
            selected = selected,
            interactionSource = interactions,
            colors = colors.copy(selectedIndicatorColor = Color.Transparent),
            onClick = {
                if (!selected) feedback.performLightClick()
                onClick()
            },
            label = { DockLabel(stringResource(item.shortLabelRes())) },
            icon = {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    modifier = Modifier.drawBehind {
                        val opacity = if (targetFill > 0f) targetFill else fill.value
                        if (opacity == 0f) return@drawBehind
                        // Match the Material indicator without changing icon measurement or tap bounds.
                        val width = lerp(40.dp.toPx(), 56.dp.toPx(), (opacity / 0.32f).coerceAtMost(1f))
                        val height = 32.dp.toPx()
                        val radius = lerp(6.dp.toPx(), height / 2f, if (pressed.value) 0f else roundness.value)
                        drawRoundRect(
                            color = colors.selectedIndicatorColor,
                            topLeft = center - Offset(width / 2f, height / 2f),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(radius),
                            alpha = opacity,
                        )
                    },
                )
            },
        )
    }
}
