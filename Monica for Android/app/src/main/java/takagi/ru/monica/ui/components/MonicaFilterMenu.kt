package takagi.ru.monica.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.components.rememberUnifiedCategoryFilterChipMenuWidth
import takagi.ru.monica.ui.components.UnifiedCategoryFilterChipMenuMaxHeight
import androidx.compose.ui.unit.DpOffset

/** Keep Material's anchored enter/exit animation and the caller's interface scale. */
@Composable
internal fun MonicaFilterMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offset: DpOffset = UnifiedCategoryFilterChipMenuOffset,
    contentTag: String = "filter_menu_content",
    frameTag: String = "filter_menu_frame",
    maxWidth: Dp = Dp.Unspecified,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val width = rememberUnifiedCategoryFilterChipMenuWidth().let { if (maxWidth == Dp.Unspecified) it else minOf(it, maxWidth) }
    // Remain composed while closing so DropdownMenu can finish its exit transition.
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 10.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.width(width).testTag(frameTag),
    ) {
        // Material's popup uses system density. Convert its fixed width and height
        // budget back into the caller's density without changing their physical size.
        val popupDensity = LocalDensity.current
        val maxHeight = minOf(UnifiedCategoryFilterChipMenuMaxHeight,
            (LocalConfiguration.current.screenHeightDp.dp - 96.dp).coerceAtLeast(128.dp))
        val contentHeight = with(density) {
            with(popupDensity) { (maxHeight - 16.dp).toPx() }.toDp()
        }
        CompositionLocalProvider(LocalDensity provides density, LocalContext provides context,
            LocalConfiguration provides configuration) {
            // Bound the inner scrolling column; reserve the menu's own 8dp top/bottom padding.
            // The outer menu already fixes its width. Answer its intrinsic sizing probe here
            // instead of walking every folder and filter chip on each animation frame.
            val contentWidth = with(density) { with(popupDensity) { width.toPx() }.toDp() }
            Column(Modifier.width(contentWidth)
                .then(FilterMenuContentBounds(contentWidth, contentHeight))
                .heightIn(max = contentHeight)
                .testTag(contentTag)) { content() }
        }
    }
}

/** The parent only uses these queries to choose its already-known width. Actual layout still
 * measures the content normally, so the footer and wrapped rows keep their natural height. */
private data class FilterMenuContentBounds(val width: Dp, val height: Dp) : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = width.roundToPx()
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = width.roundToPx()
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = height.roundToPx()
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = height.roundToPx()
}
