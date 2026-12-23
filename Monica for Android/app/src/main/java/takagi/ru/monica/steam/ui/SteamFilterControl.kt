@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package takagi.ru.monica.steam.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion

/**
 * Material 3 Expressive inventory filter control placed alongside Search in the Steam inventory toolbar.
 *
 * Renders a compact, shape-morphing tonal trigger with an expressive count badge when filters are active,
 * anchored to a floating expressive popover containing independently combinable Tradable and Marketable
 * toggle tiles plus a quick Clear action.
 */
@Composable
internal fun SteamFilterControl(
    tradable: Boolean,
    marketable: Boolean,
    onChange: (Boolean, Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motionEnabled = takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled.current
    val motion = LocalApprovalMotion.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val activeCount = (if (tradable) 1 else 0) + (if (marketable) 1 else 0)
    var displayCount by remember { mutableIntStateOf(activeCount.coerceAtLeast(1)) }
    if (activeCount > 0) {
        SideEffect { displayCount = activeCount }
    }

    val filtersLabel = stringResource(R.string.filter_title)
    val tradableLabel = stringResource(R.string.steam_inventory_tradable)
    val marketableLabel = stringResource(R.string.steam_inventory_marketable)
    val triggerDescription = remember(filtersLabel, tradableLabel, marketableLabel, tradable, marketable) {
        buildList {
            if (tradable) add(tradableLabel)
            if (marketable) add(marketableLabel)
        }.takeIf { it.isNotEmpty() }?.let { active ->
            "$filtersLabel: ${active.joinToString(", ")}"
        } ?: filtersLabel
    }

    val triggerInteraction = remember { MutableInteractionSource() }
    val triggerPressed by triggerInteraction.collectIsPressedAsState()

    val triggerCorner by animateDpAsState(
        targetValue = when {
            triggerPressed -> 11.dp
            expanded -> 14.dp
            else -> 20.dp
        },
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "smFilterTriggerCorner",
    )
    val triggerContainer by animateColorAsState(
        targetValue = when {
            activeCount > 0 -> cs.primaryContainer
            expanded -> cs.secondaryContainer
            else -> cs.surfaceContainer
        },
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "smFilterTriggerBg",
    )
    val triggerContent by animateColorAsState(
        targetValue = when {
            activeCount > 0 -> cs.onPrimaryContainer
            expanded -> cs.onSecondaryContainer
            else -> cs.onSurfaceVariant
        },
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "smFilterTriggerFg",
    )

    Box(
        modifier = Modifier.padding(start = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = { expanded = !expanded },
            interactionSource = triggerInteraction,
            shape = RoundedCornerShape(triggerCorner),
            color = triggerContainer,
            contentColor = triggerContent,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .semantics { contentDescription = triggerDescription }
                .testTag("sm_filter_trigger"),
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                    .padding(horizontal = if (activeCount > 0) 10.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                AnimatedVisibility(
                    visible = activeCount > 0,
                    enter = if (motionEnabled) {
                        expandHorizontally(
                            animationSpec = motion.fastSpatialSpec(),
                            expandFrom = Alignment.Start,
                        ) + fadeIn(motion.fastEffectsSpec())
                    } else {
                        EnterTransition.None
                    },
                    exit = if (motionEnabled) {
                        shrinkHorizontally(
                            animationSpec = motion.fastSpatialSpec(),
                            shrinkTowards = Alignment.Start,
                        ) + fadeOut(motion.fastEffectsSpec())
                    } else {
                        ExitTransition.None
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(6.dp))
                        FilterActiveCountBadge(
                            count = displayCount,
                            bothActive = activeCount >= 2,
                            motionEnabled = motionEnabled,
                            motion = motion,
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(0.dp, 6.dp),
            shape = RoundedCornerShape(26.dp),
            containerColor = cs.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .widthIn(min = 252.dp, max = 308.dp)
                .testTag("sm_filter_popover"),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal=12.dp, vertical=4.dp), verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Row(Modifier.heightIn(min=44.dp).padding(start=6.dp), verticalAlignment=Alignment.CenterVertically) {
                    Text(filtersLabel, Modifier.weight(1f).semantics { heading() }, style=MaterialTheme.typography.titleSmall)
                    androidx.compose.material3.TextButton({ onChange(false,false) },enabled=activeCount>0) {
                        Text(stringResource(R.string.clear))
                    }
                }
                SteamFilterOptionTile(R.string.steam_inventory_tradable, Icons.Rounded.SwapHoriz, MaterialShapes.Clover4Leaf,
                    MaterialShapes.Cookie7Sided, tradable, true, false, motionEnabled, motion, "sm_filter_tradable") {
                    onChange(!tradable,marketable)
                }
                SteamFilterOptionTile(R.string.steam_inventory_marketable, Icons.Rounded.Storefront, MaterialShapes.Cookie6Sided,
                    MaterialShapes.Cookie7Sided, marketable, false, true, motionEnabled, motion, "sm_filter_marketable") {
                    onChange(tradable,!marketable)
                }
            }
        }
    }
}

@Composable
private fun FilterActiveCountBadge(
    count: Int,
    bothActive: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val cs = MaterialTheme.colorScheme
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val morph = remember { Morph(MaterialShapes.Cookie7Sided, MaterialShapes.Clover4Leaf) }
    val progress by animateFloatAsState(
        targetValue = if (bothActive) 1f else 0f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "smFilterCountMorph",
    )
    val rotation by animateFloatAsState(
        targetValue = when {
            !motionEnabled -> 0f
            bothActive -> if (isRtl) -18f else 18f
            else -> 0f
        },
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "smFilterCountRotate",
    )

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .graphicsLayer {
                rotationZ = rotation
                shape = FilterMorphPolygonShape(morph, progress)
                clip = true
            }
            .background(cs.primary)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                if (!motionEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (scaleIn(motion.fastSpatialSpec(), initialScale = 0.72f) + fadeIn(motion.fastEffectsSpec()))
                        .togetherWith(
                            scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec()),
                        )
                }
            },
            label = "smFilterCountText",
        ) { value ->
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = cs.onPrimary,
                modifier = Modifier.graphicsLayer { rotationZ = -rotation },
            )
        }
    }
}

@Composable
private fun SteamFilterOptionTile(
    @StringRes labelRes: Int,
    icon: ImageVector,
    inactivePolygon: RoundedPolygon,
    activePolygon: RoundedPolygon,
    checked: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    tag: String,
    onToggle: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val outerRadius = 20.dp
    val innerRadius = 6.dp
    val pressedRadius = 12.dp
    val radiusSpec = if (motionEnabled) {
        spring<Dp>(dampingRatio = 0.80f, stiffness = 620f)
    } else {
        snap()
    }
    val topRadius by animateDpAsState(
        targetValue = if (pressed) pressedRadius else if (isFirst) outerRadius else innerRadius,
        animationSpec = radiusSpec,
        label = "smFilterTileTop",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (pressed) pressedRadius else if (isLast) outerRadius else innerRadius,
        animationSpec = radiusSpec,
        label = "smFilterTileBottom",
    )
    val tileShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )

    val idleContainer = if (cs.surface.luminance() > 0.5f) {
        cs.surfaceContainerLowest
    } else {
        cs.surfaceContainer
    }
    val containerColor by animateColorAsState(
        targetValue = if (checked) cs.primaryContainer else idleContainer,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "smFilterTileBg",
    )
    val labelColor by animateColorAsState(
        targetValue = if (checked) cs.onPrimaryContainer else cs.onSurface,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "smFilterTileFg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (checked) cs.primary else cs.surfaceContainerHighest,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "smFilterBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = if (checked) cs.onPrimary else cs.onSurfaceVariant,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "smFilterBadgeFg",
    )

    val morph = remember(inactivePolygon, activePolygon) {
        Morph(inactivePolygon, activePolygon)
    }
    val morphProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "smFilterBadgeMorph",
    )
    val badgeRotation by animateFloatAsState(
        targetValue = when {
            !motionEnabled -> 0f
            checked -> if (isRtl) -14f else 14f
            else -> 0f
        },
        animationSpec = if (motionEnabled) motion.defaultSpatialSpec() else snap(),
        label = "smFilterBadgeRotate",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(tileShape)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .testTag(tag),
        shape = tileShape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        rotationZ = badgeRotation
                        shape = FilterMorphPolygonShape(morph, morphProgress)
                        clip = true
                    }
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier
                        .size(19.dp)
                        .graphicsLayer { rotationZ = -badgeRotation },
                )
            }

            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                color = labelColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            androidx.compose.material3.Checkbox(checked, null)
        }
    }
}

private class FilterMorphPolygonShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        val bounds = path.getBounds()
        path.translate(size.center - bounds.center)
        return Outline.Generic(path)
    }
}
