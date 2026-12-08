package design.monica.details.vaultmotion

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.Window
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import design.monica.details.expansion.DatabaseCardExpandableBody
import design.monica.details.expansion.DatabaseCardExpansionClock
import design.monica.details.expansion.DatabaseCardMorphingMedallion
import design.monica.details.expansion.databaseCardIdentityMotion
import design.monica.details.expansion.dbCardLerp
import design.monica.details.expansion.dbCardSmoothstep
import design.monica.details.expansion.rememberDatabaseCardExpansionClock
import design.monica.details.expansion.rememberScaledInteractiveShape
import design.monica.details.expansion.scaledEffectsColorSpec
import design.monica.details.motion.MotionCornerRadii
import design.monica.details.motion.MotionFieldShape
import design.monica.details.motion.motionInnerTileColor
import design.monica.details.motion.motionTintedCardSurfaceColor

/**
 * Resolves local form motion independently of any global shared-transition safe mode,
 * honoring both the preview `reduceMotion` toggle and the OS `animator_duration_scale` setting.
 */
@Composable
internal fun rememberVaultFormMotionEnabled(reduceMotion: Boolean): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var systemAnimatorsEnabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START) {
                systemAnimatorsEnabled = ValueAnimator.areAnimatorsEnabled()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return !reduceMotion && systemAnimatorsEnabled
}

@Composable
internal fun rememberVaultFormForeground(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return foreground
}

/**
 * Temporarily prefers the display's highest refresh rate at the current physical resolution
 * while an active motion is running, and releases immediately once motion settles.
 * Never pass continuous idle effects (such as ambient starlight) into [active].
 */
@Composable
internal fun VaultFormHighRefreshDuringMotion(
    active: Boolean,
    enabled: Boolean,
) {
    if (!active || !enabled) return
    val view = LocalView.current
    val context = LocalContext.current
    val window = remember(view, context) {
        (view.parent as? DialogWindowProvider)?.window ?: context.findHostActivity()?.window
    } ?: return

    DisposableEffect(view, window) {
        val display = view.display
        val power = view.context.getSystemService(PowerManager::class.java)
        val release = if (
            display != null &&
            ValueAnimator.areAnimatorsEnabled() &&
            power?.isPowerSaveMode != true
        ) {
            val current = display.mode
            val fastestRate = display.supportedModes.asSequence()
                .filter {
                    it.physicalWidth == current.physicalWidth &&
                        it.physicalHeight == current.physicalHeight
                }
                .maxOfOrNull { it.refreshRate } ?: 0f
            VaultMotionRefreshRequests.acquire(window, fastestRate)
        } else {
            null
        }
        onDispose { release?.invoke() }
    }
}

private object VaultMotionRefreshRequests {
    private data class Request(val rate: Float, var users: Int = 1)
    private val active = mutableMapOf<Window, Request>()

    fun acquire(window: Window, rate: Float): (() -> Unit)? {
        val params = window.attributes
        val existing = active[window]
        if (existing != null) {
            existing.users++
        } else {
            if (rate <= 61f || params.preferredDisplayModeId != 0 || params.preferredRefreshRate != 0f) {
                return null
            }
            params.preferredRefreshRate = rate
            window.attributes = params
            active[window] = Request(rate)
        }
        return { release(window) }
    }

    private fun release(window: Window) {
        val request = active[window] ?: return
        if (--request.users > 0) return
        active.remove(window)
        val params = window.attributes
        if (params.preferredRefreshRate == request.rate) {
            params.preferredRefreshRate = 0f
            window.attributes = params
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Software detent haptic dispatcher modeled on Monica's `InteractionHaptics.kt` and
 * `MonicaSlider.kt`'s `SliderTickGate`.
 *
 * - Never fires on initialization, recomposition, or color transitions.
 * - Enforces a 32ms minimum interval so rapid crossing never produces queued buzzes.
 * - Submits at most one signal (View `CONTEXT_CLICK` first, `Vibrator` fallback only if rejected).
 * - Software dispatch does not guarantee physical motor vibration on emulators or OEM devices.
 */
@Stable
internal class VaultFormHaptics(
    private val context: Context,
    private val view: View,
    val enabled: Boolean,
) {
    private var lastTickUptimeMs: Long? = null
    var dispatchCount by mutableIntStateOf(0)
        private set

    fun performDetentTick(): Boolean {
        if (!enabled) return false
        val now = SystemClock.uptimeMillis()
        if (lastTickUptimeMs?.let { now - it < 32L } == true) return false
        lastTickUptimeMs = now
        dispatchCount += 1
        if (!performViewTick()) {
            performVibratorTick()
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun performViewTick(): Boolean {
        if (!view.isAttachedToWindow || !view.isShown) return false
        val previous = view.isHapticFeedbackEnabled
        return try {
            view.isHapticFeedbackEnabled = true
            view.performHapticFeedback(
                HapticFeedbackConstants.CONTEXT_CLICK,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
            )
        } catch (_: RuntimeException) {
            false
        } finally {
            view.isHapticFeedbackEnabled = previous
        }
    }

    private fun performVibratorTick(): Boolean {
        if (!view.isAttachedToWindow || !view.isShown) return false
        return runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
            } ?: return false
            if (!vibrator.hasVibrator()) return false
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            } else {
                VibrationEffect.createOneShot(
                    10L,
                    if (vibrator.hasAmplitudeControl()) 56 else VibrationEffect.DEFAULT_AMPLITUDE,
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator.vibrate(
                    effect,
                    VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(
                    effect,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            }
            true
        }.getOrDefault(false)
    }
}

@Composable
internal fun rememberVaultFormHaptics(enabled: Boolean): VaultFormHaptics {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view, enabled) {
        VaultFormHaptics(context = context, view = view, enabled = enabled)
    }
}

@Composable
internal fun vaultFormEmbeddedTintedColor(expanded: Boolean): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return if (expanded) {
        if (dark) {
            lerp(scheme.surfaceContainer, scheme.primaryContainer, 0.30f)
        } else {
            lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, 0.30f)
        }
    } else {
        motionInnerTileColor()
    }
}

/**
 * Decorative 360° spinning M3E expand/collapse chevron driven by [DatabaseCardExpansionClock],
 * placed inside a full-row clickable header without nested clickable conflicts.
 */
@Composable
internal fun VaultFormTogglePill(
    clock: DatabaseCardExpansionClock,
    modifier: Modifier = Modifier,
) {
    val restContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val expandedContainer = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    Box(
        modifier = modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    val spatial = clock.spatialProgress()
                    val spin = clock.expressiveProgress()
                    rotationZ = 360f * spin * dirSign
                    val scale = dbCardLerp(1f, 32f / 36f, spatial)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            val spatial = clock.spatialProgress()
            val spin = clock.expressiveProgress().coerceIn(0f, 1f)

            val containerBlend = dbCardSmoothstep(0.04f, 0.72f, spatial)
            val cornerFraction = dbCardLerp(0.34f, 0.50f, spatial)
            val radius = size.minDimension * cornerFraction
            drawRoundRect(
                color = lerp(restContainer, expandedContainer, containerBlend),
                cornerRadius = CornerRadius(radius, radius),
            )

            val morph = dbCardSmoothstep(0.16f, 0.84f, spin)
            val halfWidth = dbCardLerp(5.6f, 5.1f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = dbCardLerp(2.05f, 1.95f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * Shared Bitwarden-grade expandable section reusing [DatabaseCardExpansionClock],
 * [DatabaseCardExpandableBody], and [DatabaseCardMorphingMedallion].
 *
 * Supports both standalone card form (KeePass「高级加密选项」) and embedded form panel
 * (MDBX「解锁方式」) while blocking pointer & accessibility input whenever collapsed or collapsing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VaultFormExpandableSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    motionEnabled: Boolean,
    timeScale: Float,
    toggleTag: String,
    bodyTag: String,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    content: @Composable ColumnScope.(DatabaseCardExpansionClock) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val clock = rememberDatabaseCardExpansionClock(
        expanded = expanded,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
    )
    VaultFormHighRefreshDuringMotion(active = clock.isMoving, enabled = motionEnabled)

    val colors = MaterialTheme.colorScheme
    val colorSpec = scaledEffectsColorSpec(motionEnabled = motionEnabled, timeScale = timeScale)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val restingRadius = if (embedded) 16.dp else if (expanded) 28.dp else 24.dp
    val pressedRadius = if (embedded) 12.dp else 18.dp
    val surfaceShape = rememberScaledInteractiveShape(
        radii = MotionCornerRadii.uniform(restingRadius),
        pressed = pressed,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
        pressedRadius = pressedRadius,
    )
    val containerBg by animateColorAsState(
        targetValue = if (embedded) {
            vaultFormEmbeddedTintedColor(expanded = expanded)
        } else {
            motionTintedCardSurfaceColor(expanded = expanded)
        },
        animationSpec = colorSpec,
        label = "vaultFormExpandBg_$toggleTag",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = surfaceShape,
        color = containerBg,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(toggleTag)
                    .semantics {
                        stateDescription =
                            "${if (expanded) "expanded" else "collapsed"};progress=${clock.progressStateDescription()}"
                    }
                    .clip(surfaceShape)
                    .clickable(
                        role = Role.Button,
                        interactionSource = interactionSource,
                        indication = ripple(color = colors.primary),
                        onClickLabel = if (expanded) "收起$title" else "展开$title",
                        onClick = {
                            if (expanded) {
                                focusManager.clearFocus(force = false)
                            }
                            onToggle()
                        },
                    )
                    .heightIn(min = if (embedded) 68.dp else 72.dp)
                    .padding(
                        start = if (embedded) 14.dp else 16.dp,
                        end = if (embedded) 10.dp else 12.dp,
                        top = if (embedded) 12.dp else 14.dp,
                        bottom = if (embedded) 12.dp else 14.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DatabaseCardMorphingMedallion(
                    icon = icon,
                    containerColor = if (expanded) {
                        colors.primaryContainer
                    } else {
                        colors.secondaryContainer.copy(alpha = 0.65f)
                    },
                    contentColor = if (expanded) colors.onPrimaryContainer else colors.primary,
                    clock = clock,
                    fromPolygon = MaterialShapes.Circle,
                    toPolygon = MaterialShapes.Cookie6Sided,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.databaseCardIdentityMotion(clock, title = true),
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.databaseCardIdentityMotion(clock, depth = 0),
                    )
                }
                VaultFormTogglePill(clock = clock)
            }

            DatabaseCardExpandableBody(
                clock = clock,
                interactive = expanded,
                modifier = Modifier.testTag(bodyTag),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (embedded) 12.dp else 16.dp,
                            end = if (embedded) 12.dp else 16.dp,
                            top = if (embedded) 4.dp else 2.dp,
                            bottom = if (embedded) 12.dp else 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (embedded) 2.dp else 12.dp),
                ) {
                    content(clock)
                }
            }
        }
    }
}

/**
 * Smooth conditional reveal reusing [DatabaseCardExpansionClock] and [DatabaseCardExpandableBody],
 * ensuring hidden sub-panels block touch/a11y input during collapse and unmount cleanly at rest.
 */
@Composable
internal fun VaultFormAnimatedReveal(
    visible: Boolean,
    motionEnabled: Boolean,
    timeScale: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val clock = rememberDatabaseCardExpansionClock(
        expanded = visible,
        motionEnabled = motionEnabled,
        timeScale = timeScale,
    )
    VaultFormHighRefreshDuringMotion(active = clock.isMoving, enabled = motionEnabled)
    DatabaseCardExpandableBody(
        clock = clock,
        interactive = visible,
        modifier = modifier,
        content = content,
    )
}

/**
 * Borderless tonal-surface text field matching Monica's `LocalFilledEntryForm = true` style,
 * supporting enabled/disabled states for MDBX unlock methods. Ephemeral only (`remember`).
 */
@Composable
internal fun VaultFormFilledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        readOnly = readOnly,
        singleLine = true,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = trailingIcon,
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = MotionFieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
            errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}
