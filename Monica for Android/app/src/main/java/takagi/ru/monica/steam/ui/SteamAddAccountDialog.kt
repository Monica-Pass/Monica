package takagi.ru.monica.steam.ui

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.ApprovalSteamIcon
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

internal enum class SteamAddAccountMethod {
    MAFILE, KEY_ONLY, LOGIN, QR_LOGIN
}

private sealed interface SteamDialogOutcome {
    data class Choose(val id: SteamAddAccountMethod) : SteamDialogOutcome
    data object Dismiss : SteamDialogOutcome
}

private enum class SteamPairPosition {
    TOP,
    BOTTOM,
}

private enum class SteamToneRole {
    PRIMARY,
    SECONDARY,
    TERTIARY,
}

private data class SteamAddOption(
    val id: SteamAddAccountMethod,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val restPolygon: RoundedPolygon,
    val activePolygon: RoundedPolygon,
    val toneRole: SteamToneRole,
    val position: SteamPairPosition,
    val staggerIndex: Int,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun buildSteamImportOptions(): List<SteamAddOption> = listOf(
    SteamAddOption(
        id = SteamAddAccountMethod.MAFILE,
        labelRes = R.string.steam_add_method_mafile,
        icon = Icons.Rounded.UploadFile,
        restPolygon = MaterialShapes.Cookie7Sided,
        activePolygon = MaterialShapes.SoftBurst,
        toneRole = SteamToneRole.PRIMARY,
        position = SteamPairPosition.TOP,
        staggerIndex = 0,
    ),
    SteamAddOption(
        id = SteamAddAccountMethod.KEY_ONLY,
        labelRes = R.string.steam_add_method_key_only,
        icon = Icons.Rounded.Key,
        restPolygon = MaterialShapes.Clover4Leaf,
        activePolygon = MaterialShapes.Cookie6Sided,
        toneRole = SteamToneRole.SECONDARY,
        position = SteamPairPosition.BOTTOM,
        staggerIndex = 1,
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun buildSteamSignInOptions(): List<SteamAddOption> = listOf(
    SteamAddOption(
        id = SteamAddAccountMethod.LOGIN,
        labelRes = R.string.steam_add_method_login,
        icon = Icons.AutoMirrored.Rounded.Login,
        restPolygon = MaterialShapes.Sunny,
        activePolygon = MaterialShapes.Cookie9Sided,
        toneRole = SteamToneRole.TERTIARY,
        position = SteamPairPosition.TOP,
        staggerIndex = 2,
    ),
    SteamAddOption(
        id = SteamAddAccountMethod.QR_LOGIN,
        labelRes = R.string.steam_add_method_qr_login,
        icon = Icons.Rounded.QrCode2,
        restPolygon = MaterialShapes.Cookie6Sided,
        activePolygon = MaterialShapes.Sunny,
        toneRole = SteamToneRole.PRIMARY,
        position = SteamPairPosition.BOTTOM,
        staggerIndex = 3,
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SteamAddAccountDialog(
    onChoose: (SteamAddAccountMethod) -> Unit,
    onDismiss: () -> Unit,
) {
    val motionEnabled = localExpressiveMotionEnabled()
    val motion = remember { MotionScheme.expressive() }
    val importOptions = remember { buildSteamImportOptions() }
    val signInOptions = remember { buildSteamSignInOptions() }

    val latestOnChoose by rememberUpdatedState(onChoose)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    var pendingOutcome by remember { mutableStateOf<SteamDialogOutcome?>(null) }
    var outcomeDispatched by remember { mutableStateOf(false) }

    val dialogProgress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    val heroMorphProgress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    val heroRotation = remember { Animatable(if (motionEnabled) -18f else 0f) }

    fun requestOutcome(outcome: SteamDialogOutcome) {
        if (pendingOutcome != null) return
        pendingOutcome = outcome
    }

    LaunchedEffect(pendingOutcome, motionEnabled) {
        val currentOutcome = pendingOutcome
        if (currentOutcome == null) {
            if (motionEnabled) {
                launch {
                    dialogProgress.animateTo(1f, motion.defaultSpatialSpec())
                }
                launch {
                    delay(40L)
                    launch { heroMorphProgress.animateTo(1f, motion.defaultSpatialSpec()) }
                    launch { heroRotation.animateTo(0f, motion.defaultSpatialSpec()) }
                }
            } else {
                dialogProgress.snapTo(1f)
                heroMorphProgress.snapTo(1f)
                heroRotation.snapTo(0f)
            }
        } else {
            if (motionEnabled) {
                if (currentOutcome is SteamDialogOutcome.Choose) {
                    delay(75L)
                }
                dialogProgress.animateTo(0f, motion.fastEffectsSpec())
            } else {
                dialogProgress.snapTo(0f)
            }
            if (!outcomeDispatched) {
                outcomeDispatched = true
                when (currentOutcome) {
                    is SteamDialogOutcome.Choose -> latestOnChoose(currentOutcome.id)
                    SteamDialogOutcome.Dismiss -> latestOnDismiss()
                }
            }
        }
    }

    val capturedDensity = LocalDensity.current
    val capturedLayoutDirection = LocalLayoutDirection.current
    val capturedConfiguration = LocalConfiguration.current
    val capturedResources = LocalResources.current

    Dialog(
        onDismissRequest = { requestOutcome(SteamDialogOutcome.Dismiss) },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        CompositionLocalProvider(
            LocalDensity provides capturedDensity,
            LocalLayoutDirection provides capturedLayoutDirection,
            LocalConfiguration provides capturedConfiguration,
            LocalResources provides capturedResources,
        ) {
            val colorScheme = MaterialTheme.colorScheme
            val isLight = colorScheme.surface.luminance() > 0.5f
            val dialogContainerColor = colorScheme.surfaceContainerLow
            val optionRestColor = if (isLight) {
                colorScheme.surfaceContainerLowest
            } else {
                colorScheme.surfaceContainerHigh
            }
            val cancelContainerColor = if (isLight) {
                colorScheme.surfaceContainerHigh
            } else {
                lerp(colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, 0.35f)
            }
            val chosenId = (pendingOutcome as? SteamDialogOutcome.Choose)?.id

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { requestOutcome(SteamDialogOutcome.Dismiss) }
                    }
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center,
            ) {
                val fontScale = capturedDensity.fontScale
                val horizontalMargin = if (maxWidth < 360.dp) 16.dp else 22.dp
                val dialogWidth = (maxWidth - horizontalMargin * 2)
                    .coerceAtMost(380.dp)
                    .coerceAtLeast(240.dp.coerceAtMost(maxWidth))
                val dialogMaxHeight = (maxHeight - 24.dp).coerceAtLeast(200.dp)

                val compactLayout = dialogWidth < 320.dp || fontScale >= 1.45f
                val stackHeader = (dialogWidth < 340.dp && fontScale >= 1.8f) ||
                    (dialogWidth < 300.dp && fontScale >= 1.5f)
                val showTrailingChevron = !(fontScale >= 1.9f && dialogWidth < 330.dp)
                val scrollFooterWithBody = dialogMaxHeight < 380.dp ||
                    (dialogMaxHeight < 480.dp && fontScale >= 1.55f)

                val innerHorizontalPadding = if (compactLayout) 16.dp else 20.dp
                val innerTopPadding = if (compactLayout) 18.dp else 20.dp
                val innerBottomPadding = if (compactLayout) 16.dp else 18.dp
                val scrollState = rememberScrollState()

                Surface(
                    modifier = Modifier
                        .width(dialogWidth)
                        .heightIn(max = dialogMaxHeight)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .graphicsLayer {
                            val progress = dialogProgress.value
                            alpha = (progress * 1.45f).coerceIn(0f, 1f)
                            val scale = 0.90f + 0.10f * progress
                            scaleX = scale
                            scaleY = scale
                            translationY = 18.dp.toPx() * (1f - progress)
                        },
                    shape = RoundedCornerShape(30.dp),
                    color = dialogContainerColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 8.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState)
                                .padding(
                                    start = innerHorizontalPadding,
                                    end = innerHorizontalPadding,
                                    top = innerTopPadding,
                                    bottom = if (scrollFooterWithBody) innerBottomPadding else 14.dp,
                                ),
                        ) {
                            SteamDialogHeader(
                                title = stringResource(R.string.steam_add_account_title),
                                stacked = stackHeader,
                                compact = compactLayout,
                                emblemChosenPulse = chosenId != null,
                                heroMorphProgress = { heroMorphProgress.value },
                                heroRotationDeg = { heroRotation.value },
                                motionEnabled = motionEnabled,
                                motion = motion,
                            )

                            Spacer(modifier = Modifier.height(if (compactLayout) 14.dp else 16.dp))

                            SteamOptionPairGroup(
                                options = importOptions,
                                restContainerColor = optionRestColor,
                                chosenId = chosenId,
                                compact = compactLayout,
                                showChevron = showTrailingChevron,
                                motionEnabled = motionEnabled,
                                motion = motion,
                                onChoose = { optionId ->
                                    requestOutcome(SteamDialogOutcome.Choose(optionId))
                                },
                            )

                            Spacer(modifier = Modifier.height(if (compactLayout) 8.dp else 10.dp))

                            SteamOptionPairGroup(
                                options = signInOptions,
                                restContainerColor = optionRestColor,
                                chosenId = chosenId,
                                compact = compactLayout,
                                showChevron = showTrailingChevron,
                                motionEnabled = motionEnabled,
                                motion = motion,
                                onChoose = { optionId ->
                                    requestOutcome(SteamDialogOutcome.Choose(optionId))
                                },
                            )

                            if (scrollFooterWithBody) {
                                Spacer(modifier = Modifier.height(14.dp))
                                SteamCancelButton(
                                    label = stringResource(R.string.cancel),
                                    containerColor = cancelContainerColor,
                                    motionEnabled = motionEnabled,
                                    onClick = { requestOutcome(SteamDialogOutcome.Dismiss) },
                                )
                            }
                        }

                        if (!scrollFooterWithBody) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = innerHorizontalPadding,
                                        end = innerHorizontalPadding,
                                        bottom = innerBottomPadding,
                                    ),
                            ) {
                                SteamCancelButton(
                                    label = stringResource(R.string.cancel),
                                    containerColor = cancelContainerColor,
                                    motionEnabled = motionEnabled,
                                    onClick = { requestOutcome(SteamDialogOutcome.Dismiss) },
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
private fun SteamDialogHeader(
    title: String,
    stacked: Boolean,
    compact: Boolean,
    emblemChosenPulse: Boolean,
    heroMorphProgress: () -> Float,
    heroRotationDeg: () -> Float,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colorScheme = MaterialTheme.colorScheme
    val emblemSize = if (compact) 40.dp else 44.dp
    val iconSize = if (compact) 20.dp else 22.dp
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val pulseScale by animateFloatAsState(
        targetValue = if (emblemChosenPulse && motionEnabled) 1.06f else 1f,
        animationSpec = if (motionEnabled) motion.fastSpatialSpec<Float>() else snap(),
        label = "steamHeroPulse",
    )

    val emblem: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(emblemSize)
                .graphicsLayer {
                    val rotation = heroRotationDeg()
                    scaleX = pulseScale
                    scaleY = pulseScale
                    rotationZ = rotation
                    shape = SteamMorphingPolygonShape(morph, heroMorphProgress())
                    clip = true
                }
                .background(colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ApprovalSteamIcon,
                contentDescription = null,
                tint = colorScheme.onPrimary,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer { rotationZ = -heroRotationDeg() },
            )
        }
    }

    val titleText: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
            modifier = textModifier.semantics { heading() },
        )
    }

    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            emblem()
            titleText(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 14.dp),
        ) {
            emblem()
            titleText(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamOptionPairGroup(
    options: List<SteamAddOption>,
    restContainerColor: Color,
    chosenId: SteamAddAccountMethod?,
    compact: Boolean,
    showChevron: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onChoose: (SteamAddAccountMethod) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { option ->
            SteamOptionTile(
                option = option,
                restContainerColor = restContainerColor,
                chosen = chosenId == option.id,
                dimmed = chosenId != null && chosenId != option.id,
                compact = compact,
                showChevron = showChevron,
                motionEnabled = motionEnabled,
                motion = motion,
                onClick = { onChoose(option.id) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamOptionTile(
    option: SteamAddOption,
    restContainerColor: Color,
    chosen: Boolean,
    dimmed: Boolean,
    compact: Boolean,
    showChevron: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = isPressed || chosen

    val itemReveal = remember(option.id) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(option.id, motionEnabled) {
        if (motionEnabled) {
            if (itemReveal.value < 1f) {
                delay(option.staggerIndex * 28L)
                itemReveal.animateTo(1f, motion.fastSpatialSpec())
            }
        } else {
            itemReveal.snapTo(1f)
        }
    }

    val badgeMorphProgress = remember(option.id) { Animatable(if (active) 1f else 0f) }
    val badgeRotation = remember(option.id) { Animatable(if (active) 16f else 0f) }
    LaunchedEffect(active, motionEnabled) {
        val targetMorph = if (active) 1f else 0f
        val targetAngle = if (active && motionEnabled) 16f else 0f
        if (motionEnabled) {
            launch { badgeMorphProgress.animateTo(targetMorph, motion.fastSpatialSpec()) }
            launch { badgeRotation.animateTo(targetAngle, motion.fastSpatialSpec()) }
        } else {
            badgeMorphProgress.snapTo(targetMorph)
            badgeRotation.snapTo(0f)
        }
    }

    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val floatSpec = if (motionEnabled) motion.fastSpatialSpec<Float>() else snap()
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val effectsFloatSpec = if (motionEnabled) motion.fastEffectsSpec<Float>() else snap()

    val outerRadius = if (compact) 20.dp else 22.dp
    val innerRadius = 6.dp
    val activeRadius = 14.dp

    val baseTopRadius = if (option.position == SteamPairPosition.TOP) outerRadius else innerRadius
    val baseBottomRadius = if (option.position == SteamPairPosition.BOTTOM) outerRadius else innerRadius

    val topRadius by animateDpAsState(
        targetValue = if (active && motionEnabled) activeRadius else baseTopRadius,
        animationSpec = cornerSpec,
        label = "steamOptionTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (active && motionEnabled) activeRadius else baseBottomRadius,
        animationSpec = cornerSpec,
        label = "steamOptionBottomRadius",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled) 0.985f else 1f,
        animationSpec = floatSpec,
        label = "steamOptionScale",
    )
    val dimAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.56f else 1f,
        animationSpec = effectsFloatSpec,
        label = "steamOptionDim",
    )
    val chevronNudge by animateDpAsState(
        targetValue = if (active && motionEnabled) 3.dp else 0.dp,
        animationSpec = cornerSpec,
        label = "steamOptionChevronNudge",
    )

    val accent = colorScheme.resolveSteamAccent(option.toneRole)
    val targetTileContainer = when {
        chosen -> accent.softContainer
        isPressed -> lerp(restContainerColor, accent.softContainer, 0.42f)
        else -> restContainerColor
    }
    val targetTextColor = if (chosen) accent.onSoftContainer else colorScheme.onSurface
    val targetBadgeContainer = if (active) accent.strongContainer else accent.softContainer
    val targetBadgeContent = if (active) accent.onStrongContainer else accent.onSoftContainer
    val targetChevronColor = when {
        chosen -> accent.onSoftContainer
        isPressed -> accent.strongContainer
        else -> colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }

    val tileContainerColor by animateColorAsState(
        targetValue = targetTileContainer,
        animationSpec = colorSpec,
        label = "steamOptionTileBg",
    )
    val labelColor by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = colorSpec,
        label = "steamOptionLabelFg",
    )
    val badgeContainerColor by animateColorAsState(
        targetValue = targetBadgeContainer,
        animationSpec = colorSpec,
        label = "steamOptionBadgeBg",
    )
    val badgeContentColor by animateColorAsState(
        targetValue = targetBadgeContent,
        animationSpec = colorSpec,
        label = "steamOptionBadgeFg",
    )
    val chevronColor by animateColorAsState(
        targetValue = targetChevronColor,
        animationSpec = colorSpec,
        label = "steamOptionChevronFg",
    )

    val tileShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val badgeMorph = remember(option.restPolygon, option.activePolygon) {
        Morph(option.restPolygon, option.activePolygon)
    }
    val badgeSize = if (compact) 36.dp else 40.dp
    val badgeIconSize = if (compact) 18.dp else 20.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val reveal = itemReveal.value
                val combinedScale = (0.96f + 0.04f * reveal) * pressScale
                alpha = reveal.coerceIn(0f, 1f) * dimAlpha
                scaleX = combinedScale
                scaleY = combinedScale
                translationY = 10.dp.toPx() * (1f - reveal)
            }
            .clip(tileShape)
            .background(tileContainerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accent.strongContainer),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides labelColor) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (compact) 54.dp else 58.dp)
                    .padding(
                        horizontal = if (compact) 12.dp else 14.dp,
                        vertical = if (compact) 10.dp else 11.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 13.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(badgeSize)
                        .graphicsLayer {
                            val angle = badgeRotation.value
                            rotationZ = angle
                            shape = SteamMorphingPolygonShape(badgeMorph, badgeMorphProgress.value)
                            clip = true
                        }
                        .background(badgeContainerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = badgeContentColor,
                        modifier = Modifier
                            .size(badgeIconSize)
                            .graphicsLayer { rotationZ = -badgeRotation.value },
                    )
                }

                Text(
                    text = stringResource(option.labelRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = labelColor,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f),
                )

                if (showChevron) {
                    val rtlSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = chevronColor,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                translationX = chevronNudge.toPx() * rtlSign
                            },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteamCancelButton(
    label: String,
    containerColor: Color,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = ButtonDefaults.filledTonalButtonColors(
        containerColor = containerColor,
        contentColor = colorScheme.onSurface,
    )
    val contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    val buttonModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)

    val buttonContent: @Composable () -> Unit = {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
        )
    }

    if (motionEnabled) {
        FilledTonalButton(
            onClick = onClick,
            shapes = ButtonDefaults.shapes(),
            colors = colors,
            contentPadding = contentPadding,
            modifier = buttonModifier,
        ) { buttonContent() }
    } else {
        FilledTonalButton(
            onClick = onClick,
            shape = CircleShape,
            colors = colors,
            contentPadding = contentPadding,
            modifier = buttonModifier,
        ) { buttonContent() }
    }
}

private data class SteamAccentPalette(
    val softContainer: Color,
    val onSoftContainer: Color,
    val strongContainer: Color,
    val onStrongContainer: Color,
)

private fun ColorScheme.resolveSteamAccent(role: SteamToneRole): SteamAccentPalette = when (role) {
    SteamToneRole.PRIMARY -> SteamAccentPalette(
        softContainer = primaryContainer,
        onSoftContainer = onPrimaryContainer,
        strongContainer = primary,
        onStrongContainer = onPrimary,
    )
    SteamToneRole.SECONDARY -> SteamAccentPalette(
        softContainer = secondaryContainer,
        onSoftContainer = onSecondaryContainer,
        strongContainer = secondary,
        onStrongContainer = onSecondary,
    )
    SteamToneRole.TERTIARY -> SteamAccentPalette(
        softContainer = tertiaryContainer,
        onSoftContainer = onTertiaryContainer,
        strongContainer = tertiary,
        onStrongContainer = onTertiary,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal data class SteamMorphingPolygonShape(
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
