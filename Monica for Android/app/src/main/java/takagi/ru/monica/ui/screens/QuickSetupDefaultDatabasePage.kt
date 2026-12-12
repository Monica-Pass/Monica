package takagi.ru.monica.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.uncategorizedPeer
import takagi.ru.monica.ui.quicksetup.LocalQuickSetupMotionEnabled
import takagi.ru.monica.ui.quicksetup.MorphingPolygonShape
import takagi.ru.monica.ui.haptic.hapticClick

/**
 * Scrollable step content for Quick Setup: "Default database in ALL".
 *
 * The outer Quick Setup scaffold owns vertical scrolling, the step header/sculpture,
 * and the primary Next/Confirm action. This page only stages the user's single choice
 * (remember last location = null, or a specific database root) and never writes to storage.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickSetupDefaultDatabasePage(
    options: List<AllCreateDefaultDatabaseOption>,
    selectedTarget: StorageTarget?,
    unavailableSelection: Boolean,
    onSelect: (StorageTarget?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = remember { MotionScheme.expressive() }
    val normalizedSelected = selectedTarget?.uncategorizedPeer()
    val matchedOption = remember(options, normalizedSelected) {
        normalizedSelected?.let { target ->
            options.firstOrNull { it.target.uncategorizedPeer() == target }
        }
    }
    val rememberSelected = !unavailableSelection && normalizedSelected == null

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Decorative live routing visual mirroring Step 2's PresetVisualStage.
        // Marked non-semantic so TalkBack and UI text queries go directly to the radio options.
        AllCreateRoutingPreviewStage(
            rememberSelected = rememberSelected,
            selectedOption = if (unavailableSelection) null else matchedOption,
            unavailableSelection = unavailableSelection,
            unavailableTarget = normalizedSelected,
            motionEnabled = motionEnabled,
            motion = motion,
        )

        AnimatedVisibility(
            visible = unavailableSelection,
            enter = if (motionEnabled) {
                expandVertically(motion.defaultSpatialSpec<IntSize>()) + fadeIn(motion.fastEffectsSpec())
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                shrinkVertically(motion.fastSpatialSpec<IntSize>()) + fadeOut(motion.fastEffectsSpec())
            } else {
                ExitTransition.None
            },
        ) {
            UnavailableSelectionBanner()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RememberLastLocationChoiceCard(
                selected = rememberSelected,
                motionEnabled = motionEnabled,
                motion = motion,
                onClick = { onSelect(null) },
            )

            if (options.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.all_create_default_database_fixed_section),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                        )
                        if (options.size > 1) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = options.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.size(2.dp))

                    options.forEachIndexed { index, option ->
                        val optionTarget = option.target.uncategorizedPeer()
                        val selected = !unavailableSelection && normalizedSelected == optionTarget
                        FixedDatabaseChoiceCard(
                            option = option,
                            selected = selected,
                            index = index,
                            total = options.size,
                            motionEnabled = motionEnabled,
                            motion = motion,
                            onClick = { onSelect(optionTarget) },
                        )
                    }
                }
            }
        }

        if (options.size <= 1) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SettingsSuggest,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.qs_data_optional),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Immutable
private data class RoutingPreviewState(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val polygon: RoundedPolygon,
    val tone: AllCreateDefaultSourceTone,
    val isUnavailable: Boolean,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AllCreateRoutingPreviewStage(
    rememberSelected: Boolean,
    selectedOption: AllCreateDefaultDatabaseOption?,
    unavailableSelection: Boolean,
    unavailableTarget: StorageTarget?,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f

    val previewState = when {
        unavailableSelection || (!rememberSelected && selectedOption == null) -> {
            val unavailableLabel = when (unavailableTarget) {
                is StorageTarget.Mdbx -> stringResource(
                    R.string.all_create_default_database_unavailable_typed,
                    stringResource(R.string.filter_mdbx),
                )
                is StorageTarget.KeePass -> stringResource(
                    R.string.all_create_default_database_unavailable_typed,
                    stringResource(R.string.create_target_keepass),
                )
                is StorageTarget.Bitwarden -> stringResource(
                    R.string.all_create_default_database_unavailable_typed,
                    stringResource(R.string.create_target_bitwarden),
                )
                is StorageTarget.MonicaLocal -> stringResource(
                    R.string.all_create_default_database_unavailable_typed,
                    stringResource(R.string.create_target_local),
                )
                null -> stringResource(R.string.all_create_default_database_title)
            }
            RoutingPreviewState(
                key = "unavailable_${unavailableTarget?.stableKey.orEmpty()}",
                title = unavailableLabel,
                subtitle = stringResource(R.string.all_create_default_database_summary),
                icon = Icons.Rounded.WarningAmber,
                polygon = MaterialShapes.SoftBurst,
                tone = AllCreateDefaultSourceTone.UNAVAILABLE,
                isUnavailable = true,
            )
        }
        rememberSelected -> RoutingPreviewState(
            key = "remember",
            title = stringResource(R.string.all_create_default_database_remember),
            subtitle = stringResource(R.string.all_create_default_database_remember_desc),
            icon = Icons.Rounded.History,
            polygon = MaterialShapes.Clover4Leaf,
            tone = AllCreateDefaultSourceTone.REMEMBER,
            isUnavailable = false,
        )
        else -> {
            val opt = selectedOption!!
            RoutingPreviewState(
                key = opt.key,
                title = opt.title,
                subtitle = opt.subtitle,
                icon = opt.icon,
                polygon = polygonForSourceTone(opt.tone),
                tone = opt.tone,
                isUnavailable = false,
            )
        }
    }

    val (targetBadgeBg, targetBadgeFg) = previewBadgeColors(previewState.tone)
    val badgeBg by animateColorAsState(
        targetValue = targetBadgeBg,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "routingPreviewBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = targetBadgeFg,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "routingPreviewBadgeFg",
    )

    var prevKey by remember { mutableStateOf(previewState.key) }
    var prevPolygon by remember { mutableStateOf(previewState.polygon) }
    var activePolygon by remember { mutableStateOf(previewState.polygon) }
    val morphProgress = remember { Animatable(1f) }
    val badgeScale = remember { Animatable(1f) }

    LaunchedEffect(previewState.key, previewState.polygon, motionEnabled) {
        val keyChanged = previewState.key != prevKey
        val polygonChanged = previewState.polygon != activePolygon
        if (!keyChanged && !polygonChanged) return@LaunchedEffect

        prevKey = previewState.key
        if (polygonChanged) {
            prevPolygon = activePolygon
            activePolygon = previewState.polygon
        }
        if (!motionEnabled) {
            morphProgress.snapTo(1f)
            badgeScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (polygonChanged) {
            launch {
                morphProgress.snapTo(0f)
                morphProgress.animateTo(1f, animationSpec = motion.defaultSpatialSpec())
            }
        }
        launch {
            badgeScale.snapTo(0.88f)
            badgeScale.animateTo(1f, animationSpec = motion.fastSpatialSpec())
        }
    }

    val morph = remember(prevPolygon, activePolygon) {
        if (prevPolygon == activePolygon) null else Morph(prevPolygon, activePolygon)
    }
    val restShape = activePolygon.toShape()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { },
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountTree,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.filter_all),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = colors.outline,
                    modifier = Modifier.size(14.dp),
                )

                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.create_new),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = if (previewState.isUnavailable) colors.error else colors.primary,
                    modifier = Modifier.size(14.dp),
                )

                Surface(
                    shape = CircleShape,
                    color = if (previewState.isUnavailable) colors.errorContainer else colors.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.create_target_section_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewState.isUnavailable) colors.onErrorContainer else colors.onSecondaryContainer,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainerLowest,
                border = if (previewState.isUnavailable) {
                    BorderStroke(1.dp, colors.error.copy(alpha = 0.4f))
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                scaleX = badgeScale.value
                                scaleY = badgeScale.value
                                shape = morph?.let { MorphingPolygonShape(it, morphProgress.value) }
                                    ?: restShape
                                clip = true
                            }
                            .background(badgeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = previewState.icon,
                            transitionSpec = {
                                if (motionEnabled) {
                                    (scaleIn(motion.fastSpatialSpec(), initialScale = 0.7f) +
                                        fadeIn(motion.fastEffectsSpec()))
                                        .togetherWith(
                                            scaleOut(motion.fastSpatialSpec(), targetScale = 0.75f) +
                                                fadeOut(motion.fastEffectsSpec()),
                                        )
                                } else {
                                    EnterTransition.None togetherWith ExitTransition.None
                                }
                            },
                            label = "routingPreviewIcon",
                        ) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = previewState.key to (previewState.title to previewState.subtitle),
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "routingPreviewCopy",
                        modifier = Modifier.weight(1f),
                    ) { (_, copy) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = copy.first,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (previewState.isUnavailable) colors.error else colors.onSurface,
                                maxLines = if (largeText) 3 else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (copy.second.isNotBlank()) {
                                Text(
                                    text = copy.second,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = if (largeText) 3 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UnavailableSelectionBanner() {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_setup_database_unavailable_notice"),
        shape = RoundedCornerShape(22.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = MaterialShapes.SoftBurst.toShape(),
                color = colors.error,
                contentColor = colors.onError,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.all_create_default_database_unavailable_notice),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RememberLastLocationChoiceCard(
    selected: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberDatabaseChoiceShape(
        index = 0,
        count = 1,
        pressed = pressed,
        motionEnabled = motionEnabled,
        outer = 24.dp,
        pressedRadius = 16.dp,
    )

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "qsDbRememberContainer",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "qsDbRememberTitle",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_setup_database_remember")
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = hapticClick(onClick),
                )
                .heightIn(min = 70.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DatabaseMorphIconBadge(
                icon = Icons.Rounded.History,
                active = selected,
                activePolygon = MaterialShapes.Clover4Leaf,
                activeContainer = colors.primary,
                activeContent = colors.onPrimary,
                inactiveContainer = colors.surfaceContainerHigh,
                inactiveContent = colors.primary,
                motionEnabled = motionEnabled,
                motion = motion,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.all_create_default_database_remember),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = if (largeText) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.all_create_default_database_remember_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        colors.onPrimaryContainer.copy(alpha = 0.84f)
                    } else {
                        colors.onSurfaceVariant
                    },
                    maxLines = if (largeText) 4 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ChoiceRadioIndicator(
                selected = selected,
                motionEnabled = motionEnabled,
                motion = motion,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FixedDatabaseChoiceCard(
    option: AllCreateDefaultDatabaseOption,
    selected: Boolean,
    index: Int,
    total: Int,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberDatabaseChoiceShape(
        index = index,
        count = total,
        pressed = pressed,
        motionEnabled = motionEnabled,
    )

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "qsDbOptionContainer",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) colors.onSecondaryContainer else colors.onSurface,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "qsDbOptionTitle",
    )
    val (activeBadgeBg, activeBadgeFg) = optionBadgeColors(option.tone, selected = true)
    val (inactiveBadgeBg, inactiveBadgeFg) = optionBadgeColors(option.tone, selected = false)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_setup_database_${option.key}")
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = hapticClick(onClick),
                )
                .heightIn(min = 66.dp)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DatabaseMorphIconBadge(
                icon = option.icon,
                active = selected,
                activePolygon = polygonForSourceTone(option.tone),
                activeContainer = activeBadgeBg,
                activeContent = activeBadgeFg,
                inactiveContainer = inactiveBadgeBg,
                inactiveContent = inactiveBadgeFg,
                motionEnabled = motionEnabled,
                motion = motion,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = if (largeText) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (option.subtitle.isNotBlank()) {
                    Text(
                        text = option.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            colors.onSecondaryContainer.copy(alpha = 0.84f)
                        } else {
                            colors.onSurfaceVariant
                        },
                        maxLines = if (largeText) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            ChoiceRadioIndicator(
                selected = selected,
                motionEnabled = motionEnabled,
                motion = motion,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DatabaseMorphIconBadge(
    icon: ImageVector,
    active: Boolean,
    activePolygon: RoundedPolygon,
    activeContainer: Color,
    activeContent: Color,
    inactiveContainer: Color,
    inactiveContent: Color,
    motionEnabled: Boolean,
    motion: MotionScheme,
    size: Dp = 40.dp,
    iconSize: Dp = 19.dp,
) {
    val progress = remember { Animatable(if (active) 1f else 0f) }

    LaunchedEffect(active, motionEnabled) {
        val target = if (active) 1f else 0f
        if (motionEnabled) {
            progress.animateTo(target, animationSpec = motion.fastSpatialSpec())
        } else {
            progress.snapTo(target)
        }
    }

    val morph = remember(activePolygon) { Morph(MaterialShapes.Circle, activePolygon) }
    val bg by animateColorAsState(
        targetValue = if (active) activeContainer else inactiveContainer,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "qsDbMorphBadgeBg",
    )
    val fg by animateColorAsState(
        targetValue = if (active) activeContent else inactiveContent,
        animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
        label = "qsDbMorphBadgeFg",
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                shape = MorphingPolygonShape(morph, progress.value)
                clip = true
            }
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(iconSize),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChoiceRadioIndicator(
    selected: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colors = MaterialTheme.colorScheme
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.72f,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
        label = "qsDbRadioScale",
    )

    if (selected) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = checkScale
                    scaleY = checkScale
                }
                .clip(CircleShape)
                .background(colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(15.dp),
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(1.8.dp, colors.outlineVariant, CircleShape),
        )
    }
}

@Composable
private fun rememberDatabaseChoiceShape(
    index: Int,
    count: Int,
    pressed: Boolean,
    motionEnabled: Boolean,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
    pressedRadius: Dp = 14.dp,
): Shape {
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
        label = "qsDbChoiceTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (pressed) pressedRadius else baseBottom,
        animationSpec = spec,
        label = "qsDbChoiceBottomCorner",
    )
    return RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun polygonForSourceTone(tone: AllCreateDefaultSourceTone): RoundedPolygon = when (tone) {
    AllCreateDefaultSourceTone.REMEMBER -> MaterialShapes.Clover4Leaf
    AllCreateDefaultSourceTone.MONICA_LOCAL -> MaterialShapes.Pentagon
    AllCreateDefaultSourceTone.MDBX -> MaterialShapes.Cookie6Sided
    AllCreateDefaultSourceTone.KEEPASS -> MaterialShapes.Gem
    AllCreateDefaultSourceTone.BITWARDEN -> MaterialShapes.Cookie7Sided
    AllCreateDefaultSourceTone.UNAVAILABLE -> MaterialShapes.SoftBurst
    AllCreateDefaultSourceTone.LOADING -> MaterialShapes.Clover4Leaf
}

@Composable
private fun previewBadgeColors(tone: AllCreateDefaultSourceTone): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (tone) {
        AllCreateDefaultSourceTone.REMEMBER -> colors.primary to colors.onPrimary
        AllCreateDefaultSourceTone.MONICA_LOCAL -> colors.secondary to colors.onSecondary
        AllCreateDefaultSourceTone.MDBX -> colors.tertiary to colors.onTertiary
        AllCreateDefaultSourceTone.KEEPASS -> colors.primary to colors.onPrimary
        AllCreateDefaultSourceTone.BITWARDEN -> colors.tertiary to colors.onTertiary
        AllCreateDefaultSourceTone.UNAVAILABLE -> colors.error to colors.onError
        AllCreateDefaultSourceTone.LOADING -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
}

@Composable
private fun optionBadgeColors(
    tone: AllCreateDefaultSourceTone,
    selected: Boolean,
): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (tone) {
        AllCreateDefaultSourceTone.MONICA_LOCAL -> if (selected) {
            colors.secondary to colors.onSecondary
        } else {
            colors.secondaryContainer to colors.onSecondaryContainer
        }
        AllCreateDefaultSourceTone.MDBX -> if (selected) {
            colors.tertiary to colors.onTertiary
        } else {
            colors.tertiaryContainer to colors.onTertiaryContainer
        }
        AllCreateDefaultSourceTone.KEEPASS -> if (selected) {
            colors.primary to colors.onPrimary
        } else {
            colors.primaryContainer to colors.onPrimaryContainer
        }
        AllCreateDefaultSourceTone.BITWARDEN -> if (selected) {
            colors.tertiary to colors.onTertiary
        } else {
            colors.tertiaryContainer to colors.onTertiaryContainer
        }
        else -> if (selected) {
            colors.primary to colors.onPrimary
        } else {
            colors.surfaceContainerHigh to colors.onSurfaceVariant
        }
    }
}
