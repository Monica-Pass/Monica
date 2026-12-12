package takagi.ru.monica.ui.quicksetup

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Whether expressive animations are enabled (false when reduceMotion or animator scale is 0). */
internal val LocalQuickSetupMotionEnabled = staticCompositionLocalOf { true }

/** Official Material 3 Expressive motion scheme shared across Quick Setup transitions. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val LocalQuickSetupMotion = staticCompositionLocalOf { MotionScheme.expressive() }

/**
 * Monica's M3 Expressive grouped-item corner geometry:
 * outer corners stay generous (22.dp) while adjacent inner corners tighten (6.dp).
 */
internal fun groupedCardShape(
    index: Int,
    count: Int,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(
        topStart = outer,
        topEnd = outer,
        bottomStart = inner,
        bottomEnd = inner,
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = inner,
        topEnd = inner,
        bottomStart = outer,
        bottomEnd = outer,
    )
    else -> RoundedCornerShape(inner)
}

/** Tactile corner morphing matching Monica's expressive pressed feedback. */
@Composable
internal fun rememberInteractiveGroupedShape(
    index: Int,
    count: Int,
    pressed: Boolean,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
    pressedRadius: Dp = 14.dp,
): Shape {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val baseTop = if (count <= 1 || index == 0) outer else inner
    val baseBottom = if (count <= 1 || index == count - 1) outer else inner
    val spec = if (motionEnabled) {
        spring<Dp>(dampingRatio = 0.82f, stiffness = 620f)
    } else {
        snap()
    }
    val topCorner by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseTop,
        animationSpec = spec,
        label = "groupedTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseBottom,
        animationSpec = spec,
        label = "groupedBottomCorner",
    )
    return RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )
}
