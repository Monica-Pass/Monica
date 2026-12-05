package takagi.ru.monica.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@Composable
internal fun noteExpressiveMotionEnabled(): Boolean =
    !LocalReduceAnimations.current && LocalExpansionAnimationsEnabled.current

/**
 * Compact Material 3 Expressive tonal icon button with 48dp touch target,
 * borderless tonal fill, and spring-driven corner morph & press feedback.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteTonalIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    activeContainerColor: Color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    activeContentColor: Color = MaterialTheme.colorScheme.onTertiaryContainer,
    restingCorner: Dp = 22.dp,
    activeCorner: Dp = 14.dp,
    pressedCorner: Dp = 12.dp,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp
) {
    val animate = noteExpressiveMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val spatialSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val scaleSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Float>() else snap()
    val effectsSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val targetCorner = when {
        pressed && enabled -> pressedCorner
        active -> activeCorner
        else -> restingCorner
    }
    val corner by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = spatialSpec,
        label = "noteTonalActionCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = scaleSpec,
        label = "noteTonalActionScale"
    )
    val animatedContainer by animateColorAsState(
        targetValue = if (active) activeContainerColor else containerColor,
        animationSpec = effectsSpec,
        label = "noteTonalActionContainer"
    )
    val animatedContent by animateColorAsState(
        targetValue = if (active) activeContentColor else contentColor,
        animationSpec = effectsSpec,
        label = "noteTonalActionContent"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .size(visualSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            shape = RoundedCornerShape(corner),
            color = animatedContainer,
            contentColor = animatedContent
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

/**
 * Borderless Material 3 Expressive segmented mode switch (Edit / Preview).
 * A shared capsule slides between equal, stable tabs; both contours remain concentric pills.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteModeSegmentedSwitch(
    isMarkdownPreview: Boolean,
    onModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false
) {
    // The host's shared-transition safe mode must not disable this local control's motion.
    val animate = LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled()
    val effectsSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val targetPosition = if (isMarkdownPreview) 1f else 0f
    val position = if (animate) {
        animateFloatAsState(
            targetValue = targetPosition,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "noteModeIndicatorPosition"
        )
    } else {
        rememberUpdatedState(targetPosition)
    }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val indicatorColor = MaterialTheme.colorScheme.primary

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        modifier = modifier
            .width(IntrinsicSize.Max)
            .height(IntrinsicSize.Min)
            .selectableGroup()
            .drawBehind {
                // Normal editing stays compact; the fullscreen toolbar has room for a 44dp track.
                val trackTop = (if (expanded) 2.dp else 6.dp).toPx()
                val inset = 3.dp.toPx()
                val trackHeight = size.height - trackTop * 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f)
                )
                val segmentWidth = (size.width - inset * 2f) / 2f
                val progress = position.value.coerceIn(0f, 1f)
                val visualProgress = if (isRtl) 1f - progress else progress
                val capsuleHeight = trackHeight - inset * 2f
                drawRoundRect(
                    color = indicatorColor,
                    topLeft = Offset(inset + segmentWidth * visualProgress, trackTop + inset),
                    size = Size(segmentWidth, capsuleHeight),
                    cornerRadius = CornerRadius(capsuleHeight / 2f)
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        NoteModeSegment(
            label = stringResource(R.string.note_mode_edit),
            icon = Icons.Rounded.Edit,
            selected = !isMarkdownPreview,
            onClick = { onModeChange(false) },
            animate = animate,
            effectsSpec = effectsSpec,
            expanded = expanded,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        NoteModeSegment(
            label = stringResource(R.string.note_mode_preview),
            icon = Icons.Rounded.Visibility,
            selected = isMarkdownPreview,
            onClick = { onModeChange(true) },
            animate = animate,
            effectsSpec = effectsSpec,
            expanded = expanded,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NoteModeSegment(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    animate: Boolean,
    effectsSpec: androidx.compose.animation.core.FiniteAnimationSpec<Color>,
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Float>() else snap()

    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = effectsSpec,
        label = "noteModeSegContent"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = scaleSpec,
        label = "noteModeSegScale"
    )

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = if (expanded) 16.dp else 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(if (expanded) 18.dp else 14.dp)
        )
        Text(
            text = label,
            style = if (expanded) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Normal-mode Material 3 Expressive top bar:
 * tonal back squircle, bold title, and a cohesive right-side tonal action group.
 */
@Composable
internal fun NoteExpressiveNormalTopBar(
    isEditing: Boolean,
    isFavorite: Boolean,
    onNavigateBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onEnterFullScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NoteTonalIconAction(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.back),
            onClick = onNavigateBack,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = stringResource(if (isEditing) R.string.edit_note else R.string.new_note),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            NoteTonalIconAction(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(R.string.favorite),
                onClick = onToggleFavorite,
                active = isFavorite,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                activeContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                activeContentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )

            if (isEditing) {
                NoteTonalIconAction(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.delete),
                    onClick = onDelete,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.error
                )
            }

            NoteTonalIconAction(
                icon = Icons.Rounded.Fullscreen,
                contentDescription = stringResource(R.string.legacy_ui_fullscreen_edit),
                onClick = onEnterFullScreen,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Full-screen Material 3 Expressive top bar:
 * compact tonal exit button, centered mode pill, and vibrant tonal/primary save button.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteExpressiveFullScreenTopBar(
    isMarkdownPreview: Boolean,
    onModeChange: (Boolean) -> Unit,
    canSave: Boolean,
    isSaving: Boolean,
    onExit: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animate = noteExpressiveMotionEnabled()
    val effectsSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val saveActive = canSave && !isSaving

    val saveContainer by animateColorAsState(
        targetValue = if (saveActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = effectsSpec,
        label = "fullScreenSaveContainer"
    )
    val saveContent by animateColorAsState(
        targetValue = if (saveActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = effectsSpec,
        label = "fullScreenSaveContent"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NoteTonalIconAction(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.legacy_ui_fullscreen_exit),
            onClick = onExit,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        )

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            NoteModeSegmentedSwitch(
                isMarkdownPreview = isMarkdownPreview,
                onModeChange = onModeChange,
                expanded = true,
                modifier = Modifier.widthIn(max = 240.dp)
            )
        }

        if (isSaving) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        } else {
            NoteTonalIconAction(
                icon = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.save),
                onClick = onSave,
                enabled = saveActive,
                active = saveActive,
                containerColor = saveContainer,
                activeContainerColor = saveContainer,
                contentColor = saveContent,
                activeContentColor = saveContent,
                restingCorner = 22.dp,
                activeCorner = 16.dp,
                pressedCorner = 12.dp
            )
        }
    }
}

/**
 * Paired Material 3 Expressive floating bottom dock:
 * horizontal Markdown pill toolbar + side-by-side morphing Save FAB in one unified row.
 * Eliminates FAB/toolbar stacking overlap while keeping every control >= 48dp.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteExpressiveBottomDock(
    showToolbar: Boolean,
    showSaveButton: Boolean,
    canSave: Boolean,
    isSaving: Boolean,
    onSaveClick: () -> Unit,
    toolbarContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val animate = noteExpressiveMotionEnabled()
    if (!showToolbar && !showSaveButton) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        AnimatedVisibility(
            visible = showToolbar,
            modifier = Modifier.weight(1f, fill = true),
            enter = if (animate) {
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
            } else {
                fadeIn(snap())
            },
            exit = if (animate) {
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
            } else {
                fadeOut(snap())
            }
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart
            ) {
                toolbarContent()
            }
        }

        if (showToolbar && showSaveButton) {
            Spacer(modifier = Modifier.width(10.dp))
        }

        if (showSaveButton) {
            NoteExpressiveSaveFab(
                canSave = canSave,
                isSaving = isSaving,
                onClick = onSaveClick
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteExpressiveSaveFab(
    canSave: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animate = noteExpressiveMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val active = canSave && !isSaving

    val spatialSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val scaleSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Float>() else snap()
    val effectsSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 14.dp
            active -> 18.dp
            else -> 28.dp
        },
        animationSpec = spatialSpec,
        label = "noteSaveFabCorner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = scaleSpec,
        label = "noteSaveFabScale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = effectsSpec,
        label = "noteSaveFabContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = effectsSpec,
        label = "noteSaveFabContent"
    )
    val saveLabel = stringResource(R.string.save)

    Surface(
        onClick = onClick,
        modifier = modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                contentDescription = saveLabel
                role = Role.Button
            },
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = if (active) 4.dp else 1.dp,
        interactionSource = interactionSource
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                    color = contentColor
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
