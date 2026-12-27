package takagi.ru.monica.ui.password

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt
import takagi.ru.monica.R
import takagi.ru.monica.ui.common.selection.selectionRotation
import takagi.ru.monica.ui.common.selection.selectionModeProgress

private enum class StackHeaderSlot {
    BadgePill,
    LayersIcon,
    CollapsedCount,
    CollapsedTitle,
    ExpandedCount,
    Favorite,
    EndAction,
    ToggleButton,
}

/**
 * Single persistent header shared by both collapsed and expanded stack states.
 *
 * Eliminates crossfade double-vision by:
 * 1. Keeping ONE [Icons.Default.Layers] glyph that slides, scales (16dp -> 18dp), and tint-lerps
 *    from the collapsed badge pill to the expanded header.
 * 2. Dissolving the tonal badge pill cleanly as it releases the icon and count.
 * 3. Separating collapsed text opacity ([0.00, 0.45]) and expanded count opacity ([0.50, 0.82])
 *    with a strict non-overlapping handoff window so two labels never render on top of each other.
 * 4. Measuring both collapsed and expanded header heights in one Layout pass so the moving
 *    [PasswordStackToggleButton] has exact pixel coordinates from frame 0, including at 1.5x font / RTL.
 */
@Composable
internal fun PasswordStackHeader(
    collapsedTitle: String,
    website: String,
    passwordCount: Int,
    effectiveExpanded: Boolean,
    isGroupFavorited: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    motion: PasswordStackMotion,
    onToggleExpand: () -> Unit,
    onToggleGroupSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selection = selectionModeProgress(isSelectionMode && !effectiveExpanded)
    val showToggle by remember(selection) { derivedStateOf { selection.value < 1f } }
    val badgeContainerColor = MaterialTheme.colorScheme.primaryContainer
    val collapsedIconTint = MaterialTheme.colorScheme.onPrimaryContainer
    val expandedIconTint = MaterialTheme.colorScheme.onSurfaceVariant
    val layersPainter = rememberVectorPainter(Icons.Default.Layers)
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!effectiveExpanded) Modifier.clickable(onClick = onToggleExpand)
                else Modifier
            ),
        content = {
            // 1. Dissolving tonal badge pill behind [Layers + count]
            Box(
                modifier = Modifier
                    .layoutId(StackHeaderSlot.BadgePill)
                    .graphicsLayer {
                        val p = motion.spatialProgress().coerceIn(0f, 1f)
                        val t = (p / 0.44f).coerceIn(0f, 1f)
                        val visible = 1f - t * t
                        alpha = visible
                        // Subtle M3E container release as the pill opens up into the header bar
                        scaleX = 1f + 0.14f * (1f - visible)
                        scaleY = 1f - 0.06f * (1f - visible)
                        shadowElevation = 2.dp.toPx() * visible
                        shape = RoundedCornerShape(lerp(18.dp, 12.dp, 1f - visible))
                        clip = true
                    }
                    .background(badgeContainerColor)
            )

            // 2. Single persistent Layers icon (glides, scales 16dp -> 18dp, tint-lerps in draw phase)
            Box(
                modifier = Modifier
                    .layoutId(StackHeaderSlot.LayersIcon)
                    .testTag("password_stack_layers")
                    .size(18.dp)
                    .graphicsLayer {
                        val p = motion.spatialProgress().coerceIn(0f, 1f)
                        val scale = lerpFloat(16f / 18f, 1f, p)
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBehind {
                        val p = motion.spatialProgress().coerceIn(0f, 1f)
                        val tint = lerp(collapsedIconTint, expandedIconTint, p)
                        with(layersPainter) {
                            draw(size = size, colorFilter = ColorFilter.tint(tint))
                        }
                    }
            )

            // 3. Collapsed pill count number (glides with icon, fully transparent by p = 0.45)
            Text(
                text = "$passwordCount",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = collapsedIconTint,
                maxLines = 1,
                modifier = Modifier
                    .layoutId(StackHeaderSlot.CollapsedCount)
                    .then(if (effectiveExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = motion.spatialProgress().coerceIn(0f, 1f)
                        val t = (p / 0.45f).coerceIn(0f, 1f)
                        alpha = 1f - t * t
                        val s = lerpFloat(1f, 0.90f, t)
                        scaleX = s
                        scaleY = s
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            )

            // 4. Collapsed title + website (glides gently downward toward emerging cards, gone by p = 0.44)
            Column(
                modifier = Modifier
                    .layoutId(StackHeaderSlot.CollapsedTitle)
                    .then(if (effectiveExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = motion.spatialProgress().coerceIn(0f, 1f)
                        val t = (p / 0.44f).coerceIn(0f, 1f)
                        alpha = 1f - t * t
                        translationY = 14.dp.toPx() * (t * t)
                        translationX = -6.dp.toPx() * t * dirSign
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            ) {
                Text(
                    text = collapsedTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (website.isNotBlank()) {
                    Text(
                        text = website,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 5. Expanded count label (strictly invisible until p = 0.50; zero overlap with collapsed text)
            Text(
                text = stringResource(R.string.passwords_count, passwordCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .layoutId(StackHeaderSlot.ExpandedCount)
                    .then(if (!effectiveExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = motion.spatialProgress().coerceIn(0f, 1f)
                        val enterT = ((p - 0.50f) / 0.32f).coerceIn(0f, 1f)
                        val eased = 1f - (1f - enterT) * (1f - enterT)
                        alpha = eased
                        translationX = 10.dp.toPx() * (1f - eased) * dirSign
                        translationY = 5.dp.toPx() * (1f - eased)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            )

            // 6. Group favorite heart (keeps fixed 20dp slot in collapsed mode so selection never shifts rows)
            if (isGroupFavorited) {
                Box(
                    modifier = Modifier
                        .layoutId(StackHeaderSlot.Favorite)
                        .size(20.dp)
                        .then(if (effectiveExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            val p = motion.spatialProgress().coerceIn(0f, 1f)
                            val t = (p / 0.38f).coerceIn(0f, 1f)
                            alpha = 1f - t * t
                            val s = lerpFloat(1f, 0.65f, t)
                            scaleX = s
                            scaleY = s
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                ) {
                    if (!isSelectionMode) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = stringResource(R.string.favorite),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // 7. Collapsed selection checkbox / aligned end slot (matches PasswordEntryCard column to 0dp)
            if (!effectiveExpanded) {
                Box(modifier = Modifier.layoutId(StackHeaderSlot.EndAction)) {
                    PasswordCardEndAction(
                        selecting = isSelectionMode,
                        checked = isSelected,
                        onToggle = onToggleGroupSelection,
                    ) {
                        // The persistent toggle button is placed over this aligned slot.
                        Spacer(Modifier.size(22.dp))
                    }
                }
            }

            // 8. Persistent moving/spinning toggle button (placed last for top z-order)
            if (effectiveExpanded || !isSelectionMode || showToggle) {
                PasswordStackToggleButton(
                    expanded = effectiveExpanded,
                    motion = motion,
                    onClick = onToggleExpand,
                    modifier = Modifier.layoutId(StackHeaderSlot.ToggleButton)
                        .selectionRotation(selection, checkbox = false),
                    enabled = effectiveExpanded || !isSelectionMode,
                )
            }
        }
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val loose = Constraints(
            minWidth = 0,
            maxWidth = maxWidth,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )

        val badgePillMeasurable = measurables.first { it.layoutId == StackHeaderSlot.BadgePill }
        val layersMeasurable = measurables.first { it.layoutId == StackHeaderSlot.LayersIcon }
        val collapsedCountMeasurable = measurables.first { it.layoutId == StackHeaderSlot.CollapsedCount }
        val collapsedTitleMeasurable = measurables.first { it.layoutId == StackHeaderSlot.CollapsedTitle }
        val expandedCountMeasurable = measurables.first { it.layoutId == StackHeaderSlot.ExpandedCount }
        val favoriteMeasurable = measurables.firstOrNull { it.layoutId == StackHeaderSlot.Favorite }
        val endActionMeasurable = measurables.firstOrNull { it.layoutId == StackHeaderSlot.EndAction }
        val toggleMeasurable = measurables.firstOrNull { it.layoutId == StackHeaderSlot.ToggleButton }

        val layersPlaceable = layersMeasurable.measure(loose)
        val collapsedCountPlaceable = collapsedCountMeasurable.measure(loose)
        val favoritePlaceable = favoriteMeasurable?.measure(loose)
        val endActionPlaceable = endActionMeasurable?.measure(loose)
        val togglePlaceable = toggleMeasurable?.measure(loose)

        val startPadPx = 16.dp.roundToPx()
        val pillHorizPadPx = 12.dp.roundToPx()
        val pillVertPadPx = 7.dp.roundToPx()
        val collapsedIconSizePx = 16.dp.roundToPx()
        val pillGapPx = 6.dp.roundToPx()
        val titleGapAfterPillPx = 12.dp.roundToPx()
        val trailingGapPx = 6.dp.roundToPx()
        val endInsetPx = PasswordActionEndInset.roundToPx()
        val endActionWidthPx = PasswordActionSize.roundToPx()
        val expandedToggleEndCenterPx = 28.dp.roundToPx()
        val pillSlideLeftPx = 4.dp.toPx()

        val pillWidth = pillHorizPadPx * 2 + collapsedIconSizePx + pillGapPx + collapsedCountPlaceable.width
        val pillHeight = maxOf(collapsedIconSizePx, collapsedCountPlaceable.height) + pillVertPadPx * 2
        val badgePillPlaceable = badgePillMeasurable.measure(Constraints.fixed(pillWidth, pillHeight))

        val favoriteReservePx = if (favoritePlaceable != null) favoritePlaceable.width + trailingGapPx else 0
        val collapsedTrailingReservePx = endInsetPx + endActionWidthPx + favoriteReservePx + trailingGapPx
        val collapsedTitleMaxWidth =
            (maxWidth - startPadPx - pillWidth - titleGapAfterPillPx - collapsedTrailingReservePx)
                .coerceAtLeast(0)
        val collapsedTitlePlaceable = collapsedTitleMeasurable.measure(
            Constraints(
                minWidth = 0,
                maxWidth = collapsedTitleMaxWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        )

        val expandedIconGapPx = 6.dp.roundToPx()
        val expandedToggleReservePx = expandedToggleEndCenterPx + 24.dp.roundToPx()
        val expandedCountMaxWidth =
            (maxWidth - startPadPx - layersPlaceable.width - expandedIconGapPx - expandedToggleReservePx)
                .coerceAtLeast(0)
        val expandedCountPlaceable = expandedCountMeasurable.measure(
            Constraints(
                minWidth = 0,
                maxWidth = expandedCountMaxWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        )

        val collapsedContentHeight = maxOf(
            pillHeight,
            collapsedTitlePlaceable.height,
            endActionWidthPx,
            favoritePlaceable?.height ?: 0,
        )
        val collapsedHeight = collapsedContentHeight + 32.dp.roundToPx()

        val expandedContentHeight = maxOf(
            expandedCountPlaceable.height,
            layersPlaceable.height,
            32.dp.roundToPx(),
        )
        val expandedHeight = expandedContentHeight + 24.dp.roundToPx()

        val p = motion.spatialProgress().coerceIn(0f, 1f)
        val headerHeight = lerpFloat(collapsedHeight.toFloat(), expandedHeight.toFloat(), p)
            .roundToInt()
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(width = maxWidth, height = headerHeight) {
            val currentP = motion.spatialProgress().coerceIn(0f, 1f)
            val centerY = lerpFloat(collapsedHeight / 2f, expandedHeight / 2f, currentP)

            // Badge pill dissolves smoothly while following the icon's upward/leading glide.
            val pillX = lerpFloat(
                startPadPx.toFloat(),
                (startPadPx - pillSlideLeftPx).coerceAtLeast(0f),
                currentP,
            ).roundToInt()
            val pillY = (centerY - pillHeight / 2f).roundToInt()
            badgePillPlaceable.placeRelative(pillX, pillY)

            // Collapsed title + website (vertical translation handled in graphicsLayer).
            val titleX = startPadPx + pillWidth + titleGapAfterPillPx
            val titleY = ((collapsedHeight - collapsedTitlePlaceable.height) / 2f).roundToInt()
            collapsedTitlePlaceable.placeRelative(titleX, titleY)

            // Single Layers icon: centered inside pill at p=0 -> leading header edge at p=1.
            val collapsedIconBoxX =
                startPadPx + pillHorizPadPx + collapsedIconSizePx / 2f - layersPlaceable.width / 2f
            val iconX = lerpFloat(collapsedIconBoxX, startPadPx.toFloat(), currentP).roundToInt()
            val iconY = (centerY - layersPlaceable.height / 2f).roundToInt()
            layersPlaceable.placeRelative(iconX, iconY)

            // Collapsed count number glides left with the icon before handing off.
            val collapsedCountStartX =
                (startPadPx + pillHorizPadPx + collapsedIconSizePx + pillGapPx).toFloat()
            val expandedLabelStartX = (startPadPx + layersPlaceable.width + expandedIconGapPx).toFloat()
            val collapsedCountX = lerpFloat(collapsedCountStartX, expandedLabelStartX, currentP).roundToInt()
            val collapsedCountY = (centerY - collapsedCountPlaceable.height / 2f).roundToInt()
            collapsedCountPlaceable.placeRelative(collapsedCountX, collapsedCountY)

            // Expanded count label stays locked to the moving vertical centerline right beside Layers.
            val expandedLabelY = (centerY - expandedCountPlaceable.height / 2f).roundToInt()
            expandedCountPlaceable.placeRelative(expandedLabelStartX.roundToInt(), expandedLabelY)

            // Favorite heart in collapsed row.
            if (favoritePlaceable != null) {
                val favX = maxWidth - endInsetPx - endActionWidthPx - trailingGapPx - favoritePlaceable.width
                val favY = ((collapsedHeight - favoritePlaceable.height) / 2f).roundToInt()
                favoritePlaceable.placeRelative(favX, favY)
            }

            // Selection checkbox / aligned slot in collapsed row.
            if (endActionPlaceable != null) {
                val endActionX = maxWidth - endInsetPx - endActionPlaceable.width
                val endActionY = ((collapsedHeight - endActionPlaceable.height) / 2f).roundToInt()
                endActionPlaceable.placeRelative(endActionX, endActionY)
            }

            // Persistent moving toggle button: aligned with endAction at p=0, tucked in corner at p=1.
            if (togglePlaceable != null) {
                val fromEndCenter = endInsetPx + endActionWidthPx / 2f
                val toEndCenter = expandedToggleEndCenterPx.toFloat()
                val endCenter = lerpFloat(fromEndCenter, toEndCenter, currentP)
                val toggleX = (maxWidth - endCenter - togglePlaceable.width / 2f).roundToInt()
                val toggleY = (centerY - togglePlaceable.height / 2f).roundToInt()
                togglePlaceable.placeRelative(toggleX, toggleY)
            }
        }
    }
}
