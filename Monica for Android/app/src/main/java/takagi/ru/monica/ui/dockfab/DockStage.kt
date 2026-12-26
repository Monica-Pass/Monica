package takagi.ru.monica.ui.dockfab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import takagi.ru.monica.R
import takagi.ru.monica.data.DockEntry as Entry
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.hapticClick

@Composable
internal fun DockStage(
    dock: List<Entry>,
    selected: Entry,
    slots: List<Entry?>,
    autoHide: Boolean,
    onSelect: (Entry) -> Unit,
    onSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalExpansionAnimationsEnabled.current
    val showDock = !(autoHide && dock.size <= 1)
    val slotBeside = slots.getOrNull(0)
    val slotAbove = slots.getOrNull(1)

    Column(
        modifier = modifier.testTag("dock_stage"),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        LivePageCanvas(
            selected = selected,
            slotBeside = slotBeside,
            slotAbove = slotAbove,
            motionEnabled = motionEnabled,
            onSlot = onSlot,
            modifier = Modifier.fillMaxWidth(),
        )

        AnimatedVisibility(
            visible = showDock,
            enter = if (motionEnabled) {
                expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(180))
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(140))
            } else {
                ExitTransition.None
            },
        ) {
            DockBar(
                dock = dock,
                selected = selected,
                motionEnabled = motionEnabled,
                onSelect = onSelect,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun LivePageCanvas(
    selected: Entry,
    slotBeside: Entry?,
    slotAbove: Entry?,
    motionEnabled: Boolean,
    onSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val canvasBg by animateColorAsState(
        targetValue = colors.surfaceContainerLowest,
        animationSpec = if (motionEnabled) tween(200) else snap(),
        label = "canvasBg",
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = canvasBg,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActivePageHeader(
                    selected = selected,
                    motionEnabled = motionEnabled,
                )
                PageSilhouette(
                    selected = selected,
                    motionEnabled = motionEnabled,
                )
            }

            FabCluster(
                selected = selected,
                slotBeside = slotBeside,
                slotAbove = slotAbove,
                motionEnabled = motionEnabled,
                onSlot = onSlot,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActivePageHeader(
    selected: Entry,
    motionEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val directionSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f

    val targetPolygon = remember(selected) { polygonFor(selected) }
    var fromPolygon by remember { mutableStateOf(targetPolygon) }
    var toPolygon by remember { mutableStateOf(targetPolygon) }
    val morphProgress = remember { Animatable(1f) }
    val emblemRotation = remember { Animatable(0f) }

    LaunchedEffect(selected, motionEnabled) {
        if (targetPolygon != toPolygon) {
            fromPolygon = toPolygon
            toPolygon = targetPolygon
            if (motionEnabled) {
                morphProgress.snapTo(0f)
                launch {
                    morphProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.68f,
                            stiffness = 380f,
                        ),
                    )
                }
                launch {
                    emblemRotation.snapTo(-18f * directionSign)
                    emblemRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.65f,
                            stiffness = 340f,
                        ),
                    )
                }
            } else {
                morphProgress.snapTo(1f)
                emblemRotation.snapTo(0f)
            }
        }
    }

    val morph = remember(fromPolygon, toPolygon) { Morph(fromPolygon, toPolygon) }
    val shape = remember(morph, morphProgress.value) {
        StageMorphShape(morph, morphProgress.value)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .graphicsLayer { rotationZ = emblemRotation.value }
                .clip(shape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    if (motionEnabled) {
                        (scaleIn(spring(0.75f, 450f), initialScale = 0.72f) + fadeIn(tween(150)))
                            .togetherWith(scaleOut(tween(110), targetScale = 0.78f) + fadeOut(tween(110)))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "activePageIcon",
            ) { entry ->
                Icon(
                    imageVector = entry.icon,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        AnimatedContent(
            targetState = selected,
            modifier = Modifier.weight(1f, fill = false),
            transitionSpec = {
                if (motionEnabled) {
                    fadeIn(tween(170)).togetherWith(fadeOut(tween(110)))
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
            },
            label = "activePageTitle",
        ) { entry ->
            Text(
                text = stringResource(entry.label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PageSilhouette(
    selected: Entry,
    motionEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    AnimatedContent(
        targetState = selected,
        transitionSpec = {
            if (motionEnabled) {
                fadeIn(tween(200)).togetherWith(fadeOut(tween(120)))
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
        label = "pageSilhouette",
    ) { entry ->
        when (entry) {
            Entry.CARD_WALLET -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainer),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 10.dp, bottom = 8.dp)
                                .width(44.dp)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerHighest),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainerLow),
                    )
                }
            }
            Entry.AUTHENTICATOR, Entry.STEAM -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SilhouetteRow(colors.surfaceContainer, colors.surfaceContainerHighest, 0.88f)
                    SilhouetteRow(colors.surfaceContainerLow, colors.surfaceContainerHigh, 0.72f)
                }
            }
            Entry.GENERATOR -> {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.surfaceContainer),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .height(18.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerLow),
                        )
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(18.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerLow),
                        )
                    }
                }
            }
            Entry.NOTES -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerLow),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.56f)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerLow),
                    )
                }
            }
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SilhouetteRow(colors.surfaceContainer, colors.surfaceContainerHighest, 0.92f)
                    SilhouetteRow(colors.surfaceContainerLow, colors.surfaceContainerHigh, 0.76f)
                }
            }
        }
    }
}

@Composable
private fun SilhouetteRow(
    barColor: Color,
    accentColor: Color,
    widthFraction: Float,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(24.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(barColor)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
    }
}

@Composable
private fun FabCluster(
    selected: Entry,
    slotBeside: Entry?,
    slotAbove: Entry?,
    motionEnabled: Boolean,
    onSlot: (Int) -> Unit,
) {
    val mainFabSize = 52.dp
    val miniFabSize = 42.dp
    val clusterGap = 8.dp
    val centerOffset = (mainFabSize - miniFabSize) / 2

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(clusterGap),
    ) {
        MiniSlotFab(
            index = 1,
            entry = slotAbove,
            size = miniFabSize,
            motionEnabled = motionEnabled,
            onClick = { onSlot(1) },
            modifier = Modifier.padding(end = centerOffset),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(clusterGap),
        ) {
            MiniSlotFab(
                index = 0,
                entry = slotBeside,
                size = miniFabSize,
                motionEnabled = motionEnabled,
                onClick = { onSlot(0) },
            )

            MainStageFab(
                selected = selected,
                size = mainFabSize,
                motionEnabled = motionEnabled,
            )
        }
    }
}

@Composable
private fun MiniSlotFab(
    index: Int,
    entry: Entry?,
    size: Dp,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val filled = entry != null
    val isAction = entry?.action == true

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val targetContainer = when {
        !filled -> colors.surfaceContainerHigh
        isAction -> colors.tertiaryContainer
        else -> colors.secondaryContainer
    }
    val targetContent = when {
        !filled -> colors.onSurfaceVariant.copy(alpha = 0.72f)
        isAction -> colors.onTertiaryContainer
        else -> colors.onSecondaryContainer
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = if (motionEnabled) tween(200) else snap(),
        label = "slotContainer_$index",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = if (motionEnabled) tween(180) else snap(),
        label = "slotContent_$index",
    )
    val targetCorner = when {
        pressed -> 11.dp
        !filled -> size / 2
        isAction -> 15.dp
        else -> 13.dp
    }
    val cornerRadius by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.66f, stiffness = 460f)
        } else {
            snap()
        },
        label = "slotCorner_$index",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.62f, stiffness = 620f)
        } else {
            snap()
        },
        label = "slotScale_$index",
    )

    val slotName = stringResource(R.string.dock_slot, index + 1)
    val valueLabel = stringResource(entry?.label ?: R.string.not_set)
    val description = "$slotName, $valueLabel"

    Surface(
        onClick = hapticClick(onClick),
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .testTag("stage_slot_$index")
            .semantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = entry,
                transitionSpec = {
                    if (motionEnabled) {
                        (scaleIn(spring(0.72f, 440f), initialScale = 0.65f) + fadeIn(tween(150)))
                            .togetherWith(scaleOut(tween(110), targetScale = 0.7f) + fadeOut(tween(110)))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "slotIcon_$index",
            ) { current ->
                Icon(
                    imageVector = current?.icon ?: Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(if (current != null) 20.dp else 18.dp),
                )
            }
        }
    }
}

@Composable
private fun MainStageFab(
    selected: Entry,
    size: Dp,
    motionEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val pulse = remember { Animatable(1f) }
    var lastEntry by remember { mutableStateOf(selected) }

    LaunchedEffect(selected, motionEnabled) {
        if (selected != lastEntry) {
            lastEntry = selected
            if (motionEnabled) {
                pulse.snapTo(0.92f)
                pulse.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.58f,
                        stiffness = 420f,
                    ),
                )
            } else {
                pulse.snapTo(1f)
            }
        }
    }

    val cornerRadius by animateDpAsState(
        targetValue = if (selected.ordinal % 2 == 0) 16.dp else 20.dp,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.68f, stiffness = 380f)
        } else {
            snap()
        },
        label = "mainFabCorner",
    )
    val mainDescription = stringResource(R.string.create)

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = colors.primary,
        contentColor = colors.onPrimary,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
            }
            .testTag("stage_main_fab")
            .semantics { contentDescription = mainDescription },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun DockBar(
    dock: List<Entry>,
    selected: Entry,
    motionEnabled: Boolean,
    onSelect: (Entry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val itemGap = 4.dp
    val horizontalPadding = 6.dp
    val minItemWidth = 44.dp

    Surface(
        modifier = modifier.testTag("stage_dock"),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerHigh,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 5.dp),
        ) {
            val totalItems = (dock.size + 1).coerceAtLeast(1)
            val totalGaps = itemGap * (totalItems - 1)
            val itemWidth = ((maxWidth - totalGaps) / totalItems).coerceAtLeast(minItemWidth)
            val stepPx = with(density) { (itemWidth + itemGap).toPx() }
            val viewportPx = with(density) { maxWidth.toPx() }

            LaunchedEffect(selected, dock, stepPx, viewportPx, motionEnabled) {
                val index = dock.indexOf(selected)
                if (index >= 0 && scrollState.maxValue > 0) {
                    val centerTarget = ((index + 0.5f) * stepPx - viewportPx / 2f)
                        .toInt()
                        .coerceIn(0, scrollState.maxValue)
                    if (motionEnabled) {
                        scrollState.animateScrollTo(
                            value = centerTarget,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    } else {
                        scrollState.scrollTo(centerTarget)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(itemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dock.forEach { entry ->
                    DockEntryItem(
                        entry = entry,
                        isSelected = entry == selected,
                        width = itemWidth,
                        motionEnabled = motionEnabled,
                        onClick = { onSelect(entry) },
                    )
                }

                DockSettingsBadge(width = itemWidth)
            }
        }
    }
}

@Composable
private fun DockEntryItem(
    entry: Entry,
    isSelected: Boolean,
    width: Dp,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val containerColor by animateColorAsState(
        targetValue = if (isSelected) colors.primaryContainer else Color.Transparent,
        animationSpec = if (motionEnabled) tween(190) else snap(),
        label = "dockItemBg_${entry.name}",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = if (motionEnabled) tween(180) else snap(),
        label = "dockItemFg_${entry.name}",
    )
    val cornerRadius by animateDpAsState(
        targetValue = when {
            pressed -> 12.dp
            isSelected -> 16.dp
            else -> 22.dp
        },
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.68f, stiffness = 440f)
        } else {
            snap()
        },
        label = "dockItemCorner_${entry.name}",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.92f
            isSelected -> 1.04f
            else -> 1f
        },
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.64f, stiffness = 540f)
        } else {
            snap()
        },
        label = "dockItemScale_${entry.name}",
    )
    val label = stringResource(entry.label)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .testTag("stage_dock_${entry.name}")
            .semantics {
                contentDescription = label
                semanticsSelected = isSelected
                role = Role.Tab
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            )
        }
    }
}

@Composable
private fun DockSettingsBadge(width: Dp) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.nav_settings)
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .testTag("stage_dock_settings")
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun polygonFor(entry: Entry): RoundedPolygon = when (entry) {
    Entry.VAULT_V2 -> MaterialShapes.Clover4Leaf
    Entry.PASSWORDS -> MaterialShapes.Cookie6Sided
    Entry.AUTHENTICATOR -> MaterialShapes.SoftBurst
    Entry.CARD_WALLET -> MaterialShapes.Pentagon
    Entry.GENERATOR -> MaterialShapes.Sunny
    Entry.NOTES -> MaterialShapes.Gem
    Entry.SEND -> MaterialShapes.Cookie7Sided
    Entry.PASSKEY -> MaterialShapes.Cookie9Sided
    Entry.STEAM, Entry.SEARCH, Entry.STEAM_REFRESH -> MaterialShapes.Circle
    Entry.TOP -> MaterialShapes.Pill
    Entry.RECENT -> MaterialShapes.Cookie4Sided
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class StageMorphShape(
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
