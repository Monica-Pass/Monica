package takagi.ru.monica.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

// Keep the production anchor and reserve extra width only for enlarged text.
internal val UnifiedCategoryFilterChipMenuOffset = DpOffset(48.dp, 6.dp)
internal val UnifiedCategoryFilterChipMenuMaxHeight = 412.dp

@Composable
internal fun rememberUnifiedCategoryFilterChipMenuWidth(): Dp {
    val available = LocalConfiguration.current.screenWidthDp.dp - 24.dp
    val preferred = if (LocalDensity.current.fontScale > 1.15f) 292.dp else 256.dp
    return minOf(preferred, available)
}
