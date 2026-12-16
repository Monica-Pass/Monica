package takagi.ru.monica.ui.common.dialog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.graphics.shapes.Morph
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.rememberOverlaySecurePolicy
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class VerificationAction(
    val emblem: ImageVector,
    val icon: ImageVector,
    val label: String,
    val destructive: Boolean = false,
)

/** The caller owns the password, request lifetime and authentication result. */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
internal fun VerificationDialog(
    action: VerificationAction,
    title: String,
    target: String?,
    message: String?,
    requirePassword: Boolean,
    password: String,
    error: String?,
    busy: Boolean,
    biometricAvailable: Boolean,
    motionEnabled: Boolean,
    closing: Boolean,
    onClosed: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onBiometric: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    passwordLabel: String = stringResource(R.string.master_password),
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    biometricHint: String? = null,
) {
    val motion = remember { MotionScheme.expressive() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val hasError = !error.isNullOrBlank()
    val showBiometric = requirePassword && biometricAvailable
    val canConfirm = confirmEnabled && !closing && !busy && (!requirePassword || password.isNotEmpty())

    LaunchedEffect(busy) {
        if (busy) keyboardController?.hide()
    }

    val progress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(closing, motionEnabled) {
        when {
            !motionEnabled -> progress.snapTo(if (closing) 0f else 1f)
            closing -> progress.animateTo(0f, motion.fastEffectsSpec())
            else -> progress.animateTo(1f, motion.fastSpatialSpec())
        }
        if (closing) onClosed()
    }

    val dismiss by rememberUpdatedState(onDismiss)
    val capturedDensity = LocalDensity.current
    val capturedLayoutDirection = LocalLayoutDirection.current
    val capturedConfiguration = LocalConfiguration.current
    val capturedResources = LocalResources.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            securePolicy = if (action.destructive) SecureFlagPolicy.SecureOn else rememberOverlaySecurePolicy(),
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
            val dialogContainerColor = if (isLight) {
                colorScheme.surfaceContainerLowest
            } else {
                colorScheme.surfaceContainerHigh
            }
            val panelColor = if (isLight) {
                colorScheme.surfaceContainerLow
            } else {
                colorScheme.surfaceContainer
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = true }
                    .safeDrawingPadding()
                    .pointerInput(Unit) { detectTapGestures { dismiss() } },
                contentAlignment = Alignment.Center,
            ) {
                val fontScale = capturedDensity.fontScale
                val horizontalMargin = if (maxWidth < 360.dp) 16.dp else 24.dp
                val dialogWidth = (maxWidth - horizontalMargin * 2)
                    .coerceAtMost(420.dp)
                    .coerceAtLeast(240.dp.coerceAtMost(maxWidth))
                val dialogMaxHeight = (maxHeight - 24.dp).coerceAtLeast(200.dp)

                val compactLayout = dialogWidth < 320.dp || fontScale >= 1.45f
                val stackActions = dialogWidth < 310.dp || fontScale >= 1.45f
                val stackHeader = dialogWidth < 310.dp && fontScale >= 1.7f
                val scrollFooterWithBody = dialogMaxHeight < 360.dp ||
                    (dialogMaxHeight < 440.dp && fontScale >= 1.55f)
                val innerHorizontalPadding = if (compactLayout) 18.dp else 24.dp
                val innerTopPadding = if (compactLayout) 20.dp else 24.dp
                val innerBottomPadding = if (compactLayout) 18.dp else 22.dp
                val scrollState = rememberScrollState()

                Surface(
                    modifier = modifier
                        .width(dialogWidth)
                        .heightIn(max = dialogMaxHeight)
                        .pointerInput(Unit) { detectTapGestures { /* keep interior taps inside */ } }
                        .graphicsLayer {
                            val fraction = progress.value
                            alpha = (fraction * 1.6f).coerceIn(0f, 1f)
                            scaleX = 0.94f + 0.06f * fraction
                            scaleY = scaleX
                            translationY = 14.dp.toPx() * (1f - fraction)
                        },
                    shape = RoundedCornerShape(30.dp),
                    color = dialogContainerColor,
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
                            DialogHeader(
                                action = action,
                                title = title,
                                hasError = hasError,
                                busy = busy,
                                stacked = stackHeader,
                                motionEnabled = motionEnabled,
                                motion = motion,
                            )

                            if (!target.isNullOrBlank() || !message.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                TargetCard(target, message, panelColor)
                            }

                            if (requirePassword) {
                                Spacer(modifier = Modifier.height(14.dp))

                                VerificationSection(
                                    passwordLabel = passwordLabel,
                                    password = password,
                                    error = error,
                                    hasError = hasError,
                                    busy = busy || closing,
                                    showBiometric = showBiometric,
                                    isLight = isLight,
                                    compactField = fontScale >= 1.5f,
                                    motionEnabled = motionEnabled,
                                    motion = motion,
                                    onPasswordChange = onPasswordChange,
                                    onBiometric = { if (!closing) onBiometric() },
                                )
                                if (!biometricHint.isNullOrBlank()) {
                                    Text(
                                        text = biometricHint,
                                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, end = 4.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                ErrorReveal(
                                    error = error,
                                    hasError = hasError,
                                    motionEnabled = motionEnabled,
                                    topSpacing = 10.dp,
                                )
                            }

                            if (scrollFooterWithBody) {
                                Spacer(modifier = Modifier.height(18.dp))
                                ActionFooter(
                                    action = action,
                                    canConfirm = canConfirm,
                                    busy = busy,
                                    isLight = isLight,
                                    stacked = stackActions,
                                    motionEnabled = motionEnabled,
                                    onDismiss = onDismiss,
                                    onConfirm = onConfirm,
                                )
                            }
                        }

                        if (!scrollFooterWithBody) {
                            val dividerAlpha by animateFloatAsState(
                                targetValue = if (scrollState.canScrollForward) 1f else 0f,
                                animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
                                label = "verificationScrollDivider",
                            )
                            if (dividerAlpha > 0.01f) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = colorScheme.outlineVariant.copy(alpha = 0.4f * dividerAlpha),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = innerHorizontalPadding,
                                        end = innerHorizontalPadding,
                                        top = 8.dp,
                                        bottom = innerBottomPadding,
                                    ),
                            ) {
                                ActionFooter(
                                    action = action,
                                    canConfirm = canConfirm,
                                    busy = busy,
                                    isLight = isLight,
                                    stacked = stackActions,
                                    motionEnabled = motionEnabled,
                                    onDismiss = onDismiss,
                                    onConfirm = onConfirm,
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
private fun DialogHeader(
    action: VerificationAction,
    title: String,
    hasError: Boolean,
    busy: Boolean,
    stacked: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colorScheme = MaterialTheme.colorScheme
    val emblem: @Composable () -> Unit = {
        HeroEmblem(
            action = action,
            hasError = hasError,
            busy = busy,
            motionEnabled = motionEnabled,
            motion = motion,
        )
    }
    val titleText: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
            modifier = modifier.semantics { heading() },
        )
    }

    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            emblem()
            titleText(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            emblem()
            titleText(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroEmblem(
    action: VerificationAction,
    hasError: Boolean,
    busy: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colorScheme = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Cookie7Sided, MaterialShapes.SoftBurst) }
    val morphProgress = remember { Animatable(if (hasError) 1f else 0f) }
    val rotation = remember { Animatable(if (hasError) 16f else 0f) }

    LaunchedEffect(hasError, motionEnabled) {
        val targetProgress = if (hasError) 1f else 0f
        val targetRotation = if (hasError) 16f else 0f
        if (motionEnabled) {
            launch { morphProgress.animateTo(targetProgress, animationSpec = motion.defaultSpatialSpec()) }
            launch { rotation.animateTo(targetRotation, animationSpec = motion.defaultSpatialSpec()) }
        } else {
            morphProgress.snapTo(targetProgress)
            rotation.snapTo(0f)
        }
    }

    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()
    val containerColor by animateColorAsState(
        targetValue = when {
            hasError && !busy -> colorScheme.error
            action.destructive -> colorScheme.errorContainer
            else -> colorScheme.primaryContainer
        },
        animationSpec = colorSpec,
        label = "verificationHeroBg",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            hasError && !busy -> colorScheme.onError
            action.destructive -> colorScheme.onErrorContainer
            else -> colorScheme.onPrimaryContainer
        },
        animationSpec = colorSpec,
        label = "verificationHeroFg",
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                rotationZ = rotation.value
                shape = MorphingPolygonShape(morph, morphProgress.value)
                clip = true
            }
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        val visualState = when {
            busy -> 2
            hasError -> 1
            else -> 0
        }
        AnimatedContent(
            targetState = visualState,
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
            label = "verificationHeroIcon",
        ) { state ->
            when (state) {
                2 -> BusySpinner(
                    color = contentColor,
                    motionEnabled = motionEnabled,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = -rotation.value },
                )
                1 -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = -rotation.value },
                )
                else -> Icon(
                    imageVector = action.emblem,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = -rotation.value },
                )
            }
        }
    }
}

@Composable
private fun TargetCard(
    target: String?,
    message: String?,
    panelColor: Color,
) {
    val colorScheme = MaterialTheme.colorScheme
    val trimmedMessage = message?.trim().orEmpty()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = panelColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!target.isNullOrBlank()) {
                Text(
                    text = target,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (trimmedMessage.isNotEmpty()) {
                Text(
                    text = trimmedMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VerificationSection(
    passwordLabel: String,
    password: String,
    error: String?,
    hasError: Boolean,
    busy: Boolean,
    showBiometric: Boolean,
    isLight: Boolean,
    compactField: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onPasswordChange: (String) -> Unit,
    onBiometric: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val connectedToBiometric = showBiometric && !hasError

    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val topRadius by animateDpAsState(
        targetValue = if (focused || hasError) 16.dp else 22.dp,
        animationSpec = cornerSpec,
        label = "verificationPasswordTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = when {
            connectedToBiometric -> 6.dp
            focused || hasError -> 16.dp
            else -> 22.dp
        },
        animationSpec = cornerSpec,
        label = "verificationPasswordBottomRadius",
    )
    val fieldShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            hasError -> colorScheme.errorContainer
            focused -> if (isLight) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerHighest
            else -> if (isLight) colorScheme.surfaceContainerLow else colorScheme.surfaceContainer
        },
        animationSpec = colorSpec,
        label = "verificationPasswordContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            hasError -> colorScheme.error
            focused -> colorScheme.primary
            else -> Color.Transparent
        },
        animationSpec = colorSpec,
        label = "verificationPasswordBorder",
    )

    val shakeOffsetDp = remember { Animatable(0f) }
    var previousError by remember { mutableStateOf(error) }
    LaunchedEffect(error, motionEnabled) {
        val newlyErrored = !error.isNullOrBlank() && error != previousError
        previousError = error
        if (newlyErrored && motionEnabled) {
            shakeOffsetDp.snapTo(0f)
            val offsets = listOf(-3f, 2f, 0f)
            for (targetOffset in offsets) {
                shakeOffsetDp.animateTo(
                    targetValue = targetOffset,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 1800f,
                    ),
                )
            }
        } else {
            shakeOffsetDp.snapTo(0f)
        }
    }

    val keyboard = LocalSoftwareKeyboardController.current
    val keyboardOptions = remember {
        KeyboardOptions.Default.copy(
            keyboardType = KeyboardType.Password,
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = shakeOffsetDp.value.dp.toPx() },
            shape = fieldShape,
            color = containerColor,
            border = if (borderColor.alpha > 0.01f) BorderStroke(1.5.dp, borderColor) else null,
        ) {
            // Keep editor state out of saved instance state, including selection and IME composition.
            CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
                TextField(
                    value = password,
                    onValueChange = { if (!busy) onPasswordChange(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_password"),
                    enabled = !busy,
                    readOnly = busy,
                    singleLine = true,
                    isError = hasError,
                    interactionSource = interactions,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = KeyboardActions(
                        onDone = { keyboard?.hide() },
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                    label = {
                        Text(
                            text = passwordLabel,
                            style = if (compactField && !focused && password.isEmpty()) {
                                MaterialTheme.typography.bodyMedium
                            } else LocalTextStyle.current,
                        )
                    },
                    leadingIcon = {
                        PasswordLeadingBadge(
                            focused = focused,
                            hasError = hasError,
                            compact = compactField,
                            motionEnabled = motionEnabled,
                            motion = motion,
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        errorContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        errorIndicatorColor = Color.Transparent,
                        focusedTextColor = colorScheme.onSurface,
                        unfocusedTextColor = colorScheme.onSurface,
                        disabledTextColor = colorScheme.onSurface.copy(alpha = 0.52f),
                        errorTextColor = colorScheme.onErrorContainer,
                        focusedLabelColor = colorScheme.primary,
                        unfocusedLabelColor = colorScheme.onSurfaceVariant,
                        disabledLabelColor = colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
                        errorLabelColor = colorScheme.error,
                        cursorColor = colorScheme.primary,
                        errorCursorColor = colorScheme.error,
                    ),
                )
            }
        }

        // Keep the join in layout when validation changes. Removing it for one frame
        // makes the centered dialog shrink just before it starts growing.
        if (showBiometric) Spacer(Modifier.height(3.dp))
        ErrorReveal(
            error = error,
            hasError = hasError,
            motionEnabled = motionEnabled,
            topSpacing = if (showBiometric) 5.dp else 8.dp,
            bottomSpacing = if (showBiometric) 8.dp else 0.dp,
        )

        if (showBiometric) {
            BiometricTile(
                label = stringResource(R.string.use_biometric),
                busy = busy,
                connectedTop = !hasError,
                motionEnabled = motionEnabled,
                motion = motion,
                onClick = { if (!busy) onBiometric() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PasswordLeadingBadge(
    focused: Boolean,
    hasError: Boolean,
    compact: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    if (compact) {
        val tint by animateColorAsState(
            targetValue = when {
                hasError -> colorScheme.error
                focused -> colorScheme.primary
                else -> colorScheme.onSurfaceVariant
            },
            animationSpec = colorSpec,
            label = "verificationLockCompactTint",
        )
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        return
    }

    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie6Sided) }
    val active = focused || hasError
    val progress = remember { Animatable(if (active) 1f else 0f) }
    LaunchedEffect(active, motionEnabled) {
        val target = if (active) 1f else 0f
        if (motionEnabled) {
            progress.animateTo(target, animationSpec = motion.fastSpatialSpec())
        } else {
            progress.snapTo(target)
        }
    }

    val badgeBg by animateColorAsState(
        targetValue = when {
            hasError -> colorScheme.error
            focused -> colorScheme.primary
            else -> colorScheme.surfaceContainerHighest
        },
        animationSpec = colorSpec,
        label = "verificationLockBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = when {
            hasError -> colorScheme.onError
            focused -> colorScheme.onPrimary
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = colorSpec,
        label = "verificationLockBadgeFg",
    )

    Box(
        modifier = Modifier
            .padding(start = 6.dp)
            .size(32.dp)
            .graphicsLayer {
                shape = MorphingPolygonShape(morph, progress.value)
                clip = true
            }
            .background(badgeBg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = badgeFg,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ErrorReveal(
    error: String?,
    hasError: Boolean,
    motionEnabled: Boolean,
    topSpacing: Dp = 8.dp,
    bottomSpacing: Dp = 0.dp,
) {
    val colorScheme = MaterialTheme.colorScheme
    var retainedError by remember { mutableStateOf(error.orEmpty()) }
    if (hasError) {
        retainedError = error.orEmpty()
    }

    val reveal = remember { Animatable(if (hasError) 1f else 0f) }
    LaunchedEffect(hasError, motionEnabled) {
        val target = if (hasError) 1f else 0f
        if (motionEnabled) {
            reveal.animateTo(target, tween(
                durationMillis = if (hasError) 360 else 300,
                easing = CubicBezierEasing(0.35f, 0f, 0.3f, 1f),
            ))
        } else {
            reveal.snapTo(target)
        }
        if (!hasError) retainedError = ""
    }

    if (retainedError.isNotBlank()) {
        SmoothHeightReveal(
            fraction = { if (motionEnabled) reveal.value else if (hasError) 1f else 0f },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 6.dp,
                        end = 6.dp,
                        top = topSpacing,
                        bottom = bottomSpacing,
                    )
                    .then(
                        if (hasError) {
                            Modifier
                                .semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                }
                                .testTag("delete_error")
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp),
                )
                Text(
                    text = if (hasError) error.orEmpty() else retainedError,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.error,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BiometricTile(
    label: String,
    busy: Boolean,
    connectedTop: Boolean,
    motionEnabled: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (motionEnabled) motion.fastSpatialSpec<Dp>() else snap()
    val colorSpec = if (motionEnabled) motion.fastEffectsSpec<Color>() else snap()

    val topRadius by animateDpAsState(
        targetValue = when {
            pressed && motionEnabled -> 14.dp
            connectedTop -> 6.dp
            else -> 18.dp
        },
        animationSpec = cornerSpec,
        label = "verificationBiometricTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (pressed && motionEnabled) 14.dp else 22.dp,
        animationSpec = cornerSpec,
        label = "verificationBiometricBottomRadius",
    )
    val containerColor by animateColorAsState(
        targetValue = if (busy) {
            colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
        } else {
            colorScheme.secondaryContainer
        },
        animationSpec = colorSpec,
        label = "verificationBiometricBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (busy) {
            colorScheme.onSurface.copy(alpha = 0.38f)
        } else {
            colorScheme.onSecondaryContainer
        },
        animationSpec = colorSpec,
        label = "verificationBiometricFg",
    )

    Surface(
        onClick = onClick,
        enabled = !busy,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius,
        ),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("delete_biometric"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = MaterialShapes.Clover4Leaf.toShape(),
                color = if (busy) {
                    colorScheme.onSurface.copy(alpha = 0.10f)
                } else {
                    colorScheme.primary
                },
                contentColor = if (busy) {
                    colorScheme.onSurface.copy(alpha = 0.38f)
                } else {
                    colorScheme.onPrimary
                },
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionFooter(
    action: VerificationAction,
    canConfirm: Boolean,
    busy: Boolean,
    isLight: Boolean,
    stacked: Boolean,
    motionEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val buttonPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    val cancelColors = ButtonDefaults.filledTonalButtonColors(
        containerColor = if (isLight) {
            colorScheme.surfaceContainerHigh
        } else {
            colorScheme.surfaceContainerHighest
        },
        contentColor = colorScheme.onSurface,
    )
    val busyContent = if (action.destructive) colorScheme.onErrorContainer else colorScheme.onPrimaryContainer
    val confirmColors = ButtonDefaults.buttonColors(
        containerColor = if (action.destructive) colorScheme.error else colorScheme.primary,
        contentColor = if (action.destructive) colorScheme.onError else colorScheme.onPrimary,
        disabledContainerColor = when {
            !busy -> colorScheme.onSurface.copy(alpha = 0.12f)
            action.destructive -> colorScheme.errorContainer
            else -> colorScheme.primaryContainer
        },
        disabledContentColor = if (busy) busyContent else colorScheme.onSurface.copy(alpha = 0.38f),
    )

    EqualSizeActionButtons(
        stacked = stacked,
        spacing = 10.dp,
        minButtonHeight = 48.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val cancelContent: @Composable () -> Unit = {
            Text(
                text = stringResource(R.string.cancel),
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
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
                colors = cancelColors,
                contentPadding = buttonPadding,
                modifier = Modifier.testTag("delete_cancel"),
            ) { cancelContent() }
        } else {
            FilledTonalButton(
                onClick = onDismiss,
                shape = CircleShape,
                colors = cancelColors,
                contentPadding = buttonPadding,
                modifier = Modifier.testTag("delete_cancel"),
            ) { cancelContent() }
        }

        val confirmContent: @Composable () -> Unit = {
            if (busy) {
                BusySpinner(
                    color = busyContent,
                    motionEnabled = motionEnabled,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = action.icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = action.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
            )
        }
        if (motionEnabled) {
            Button(
                onClick = { if (canConfirm) onConfirm() },
                enabled = canConfirm,
                shapes = ButtonDefaults.shapes(),
                colors = confirmColors,
                contentPadding = buttonPadding,
                modifier = Modifier.testTag("delete_confirm"),
            ) { confirmContent() }
        } else {
            Button(
                onClick = { if (canConfirm) onConfirm() },
                enabled = canConfirm,
                shape = CircleShape,
                colors = confirmColors,
                contentPadding = buttonPadding,
                modifier = Modifier.testTag("delete_confirm"),
            ) { confirmContent() }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BusySpinner(
    color: Color,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val clean = modifier.clearAndSetSemantics {}
    if (motionEnabled) {
        LoadingIndicator(modifier = clean, color = color)
    } else {
        LoadingIndicator(
            progress = { 0.35f },
            modifier = clean,
            color = color,
            polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class MorphingPolygonShape(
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

@Composable
private fun SmoothHeightReveal(
    fraction: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { alpha = fraction() },
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val naturalHeight = placeables.maxOfOrNull { it.height } ?: 0
        // Read during measurement so the frame, footer and tile move together without
        // recomposing the content or running a second animation on the outer surface.
        val currentHeight = (naturalHeight * fraction()).roundToInt()
        layout(constraints.maxWidth, constraints.constrainHeight(currentHeight)) {
            placeables.forEach { it.placeRelative(0, 0) }
        }
    }
}

@Composable
private fun EqualSizeActionButtons(
    stacked: Boolean,
    spacing: Dp,
    minButtonHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth.coerceAtLeast(0)
        val spacingPx = spacing.roundToPx()
        val minHeightPx = minButtonHeight.roundToPx()
        if (measurables.isEmpty()) {
            return@Layout layout(width, 0) {}
        }

        if (stacked || measurables.size == 1) {
            val tallest = measurables.maxOf { it.maxIntrinsicHeight(width) }
            val targetHeight = maxOf(minHeightPx, tallest)
            val childConstraints = Constraints(
                minWidth = width,
                maxWidth = width,
                minHeight = targetHeight,
                maxHeight = Constraints.Infinity,
            )
            val placeables = measurables.map { it.measure(childConstraints) }
            val totalHeight = placeables.sumOf { it.height } +
                spacingPx * (placeables.size - 1).coerceAtLeast(0)
            layout(width, constraints.constrainHeight(totalHeight)) {
                var y = 0
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height
                    if (index < placeables.lastIndex) y += spacingPx
                }
            }
        } else {
            val count = measurables.size
            val slotWidth = ((width - spacingPx * (count - 1)) / count).coerceAtLeast(0)
            val tallest = measurables.maxOf { it.maxIntrinsicHeight(slotWidth) }
            val targetHeight = maxOf(minHeightPx, tallest)
            val childConstraints = Constraints(
                minWidth = slotWidth,
                maxWidth = slotWidth,
                minHeight = targetHeight,
                maxHeight = Constraints.Infinity,
            )
            val placeables = measurables.map { it.measure(childConstraints) }
            val rowHeight = placeables.maxOf { it.height }
            layout(width, constraints.constrainHeight(rowHeight)) {
                var x = 0
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(x, 0)
                    x += slotWidth
                    if (index < placeables.lastIndex) x += spacingPx
                }
            }
        }
    }
}
