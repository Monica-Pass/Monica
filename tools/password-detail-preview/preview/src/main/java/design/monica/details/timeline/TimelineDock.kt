@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.timeline

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.LocalApprovalMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion

@Composable
internal fun TimelineDock(
    calendar: Boolean,
    motion: Boolean,
    onCalendar: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    val compactWidth = configuration.screenWidthDp < 360
    val largeText = fontScale >= 1.35f
    val showLabels = configuration.screenWidthDp >= 300 && !(compactWidth && fontScale >= 1.75f)

    val dockHeight = if (compactWidth) 56.dp else 60.dp
    val pillPadding = 4.dp
    val dockGap = if (compactWidth) 8.dp else 10.dp
    val iconSize = if (compactWidth) 18.dp else 20.dp

    Row(
        modifier = modifier.height(dockHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dockGap),
    ) {
        Surface(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxHeight(),
            shape = CircleShape,
            color = cs.surfaceContainerHigh,
            contentColor = cs.onSurface,
        ) {
            TimelineModeSwitch(
                calendar = calendar,
                motion = motion,
                showLabels = showLabels,
                compact = compactWidth,
                largeText = largeText,
                iconSize = iconSize,
                onCalendar = onCalendar,
                modifier = Modifier.padding(pillPadding).fillMaxHeight(),
            )
        }

        DockBackFab(
            motion = motion,
            size = dockHeight,
            onClick = onBack,
        )
    }
}

@Composable
private fun TimelineModeSwitch(
    calendar: Boolean,
    motion: Boolean,
    showLabels: Boolean,
    compact: Boolean,
    largeText: Boolean,
    iconSize: Dp,
    onCalendar: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val targetSlide = if (calendar) 1f else 0f
    val slideState = animateFloatAsState(
        targetValue = targetSlide,
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlDockModeSlide",
    )
    val animating by remember(targetSlide) {
        derivedStateOf { abs(slideState.value - targetSlide) > 0.002f }
    }
    HighRefreshDuringMotion(animating, enabled = motion)

    val listLabel = stringResource(R.string.tl_list_label)
    val calendarLabel = stringResource(R.string.tl_calendar_label)
    val listDesc = stringResource(R.string.tl_ui_view_list)
    val calendarDesc = stringResource(R.string.tl_ui_view_calendar)

    Layout(
        modifier = modifier
            .selectableGroup()
            .clip(CircleShape),
        content = {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val s = slideState.value.coerceIn(0f, 1f)
                        val midFlight = 4f * s * (1f - s)
                        scaleY = 1f - 0.05f * midFlight
                    }
                    .clip(CircleShape)
                    .background(cs.secondaryContainer),
            )
            DockModeTab(
                selected = !calendar,
                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                label = listLabel,
                accessibilityLabel = listDesc,
                tag = "tl_list",
                showLabel = showLabels,
                compact = compact,
                largeText = largeText,
                iconSize = iconSize,
                motion = motion,
                onClick = { onCalendar(false) },
            )
            DockModeTab(
                selected = calendar,
                icon = Icons.Rounded.CalendarMonth,
                label = calendarLabel,
                accessibilityLabel = calendarDesc,
                tag = "tl_calendar",
                showLabel = showLabels,
                compact = compact,
                largeText = largeText,
                iconSize = iconSize,
                motion = motion,
                onClick = { onCalendar(true) },
            )
        },
    ) { measurables, constraints ->
        val indicatorMeasurable = measurables[0]
        val listMeasurable = measurables[1]
        val calMeasurable = measurables[2]

        val innerHeight = constraints.maxHeight
        val gapPx = 2.dp.roundToPx()
        val minTabPx = 48.dp.roundToPx()
        val availableForTabs = (constraints.maxWidth - gapPx).coerceAtLeast(0)

        val idealList = listMeasurable.maxIntrinsicWidth(innerHeight).coerceAtLeast(minTabPx)
        val idealCal = calMeasurable.maxIntrinsicWidth(innerHeight).coerceAtLeast(minTabPx)

        val listW: Int
        val calW: Int
        if (idealList + idealCal <= availableForTabs) {
            listW = idealList
            calW = idealCal
        } else {
            val floor = minOf(minTabPx, availableForTabs / 2)
            val sum = (idealList + idealCal).coerceAtLeast(1)
            val proportional = (availableForTabs.toLong() * idealList / sum).toInt()
            listW = proportional.coerceIn(floor, (availableForTabs - floor).coerceAtLeast(floor))
            calW = (availableForTabs - listW).coerceAtLeast(0)
        }

        val calX = listW + gapPx
        val totalWidth = (calX + calW).coerceIn(constraints.minWidth, constraints.maxWidth)

        // Pin the leading edge against the track boundary on spring overshoot for an elastic bumper feel.
        val slide = slideState.value
        val leftEdge = (calX * slide).roundToInt().coerceIn(0, totalWidth)
        val rightEdge = (listW + (totalWidth - listW) * slide).roundToInt().coerceIn(leftEdge, totalWidth)
        val pillX = leftEdge
        val pillW = (rightEdge - leftEdge).coerceAtLeast(0)

        val indicatorPlaceable = indicatorMeasurable.measure(Constraints.fixed(pillW, innerHeight))
        val listPlaceable = listMeasurable.measure(Constraints.fixed(listW, innerHeight))
        val calPlaceable = calMeasurable.measure(Constraints.fixed(calW, innerHeight))

        layout(totalWidth, innerHeight) {
            indicatorPlaceable.placeRelative(pillX, 0)
            listPlaceable.placeRelative(0, 0)
            calPlaceable.placeRelative(calX, 0)
        }
    }
}

@Composable
private fun DockModeTab(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    accessibilityLabel: String,
    tag: String,
    showLabel: Boolean,
    compact: Boolean,
    largeText: Boolean,
    iconSize: Dp,
    motion: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val tint by animateColorAsState(
        targetValue = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        animationSpec = if (motion) motionScheme.fastEffectsSpec() else snap(),
        label = "tlDockTabTint",
    )
    val contentScale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            selected -> 1f
            else -> 0.97f
        },
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlDockTabScale",
    )

    val horizontalPadding = when {
        !showLabel -> 12.dp
        compact || largeText -> 10.dp
        else -> 14.dp
    }
    val itemSpacing = if (compact || largeText) 5.dp else 7.dp
    val textStyle = if (largeText) {
        MaterialTheme.typography.labelMedium
    } else {
        MaterialTheme.typography.labelLarge
    }

    Box(
        modifier = Modifier
            .testTag(tag)
            .clip(CircleShape)
            .semantics { contentDescription = accessibilityLabel }
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(color = cs.onSecondaryContainer),
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = horizontalPadding)
                .graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(itemSpacing, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
            if (showLabel) {
                Text(
                    text = label,
                    style = textStyle,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = tint,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DockBackFab(
    motion: Boolean,
    size: Dp,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motionScheme = LocalApprovalMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 14.dp else 20.dp,
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlDockBackRadius",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = if (motion) motionScheme.fastSpatialSpec() else snap(),
        label = "tlDockBackScale",
    )
    val backDesc = stringResource(R.string.tl_ui_back)

    FloatingActionButton(
        onClick = onClick,
        modifier = Modifier.size(size).testTag("tl_back").graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        },
        shape = RoundedCornerShape(cornerRadius),
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
        ),
        containerColor = cs.primaryContainer,
        contentColor = cs.onPrimaryContainer,
        interactionSource = interactionSource,
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, backDesc)
    }
}
