package takagi.ru.monica.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion

private const val KEEPASS_RISING_ENTER_STIFFNESS = 380f
private const val KEEPASS_RISING_RETURN_STIFFNESS = 460f
private const val KEEPASS_PAGE_VISIBILITY_THRESHOLD = 0.001f

/**
 * Draw-phase entrance choreography scope provided to KeePass create/open forms hosted inside
 * [KeePassCreateMotionHost]. Reads progress exclusively in `graphicsLayer` to avoid per-frame
 * recomposition and prevent double-layered title overlap with the receding management list.
 */
@Stable
internal class KeePassCreateMotionScope internal constructor(
    private val motionEnabled: Boolean,
    private val progressProvider: () -> Float,
) {
    @Composable
    fun Modifier.keePassCreateSectionEntrance(stage: Int): Modifier {
        if (!motionEnabled) return this
        return graphicsLayer {
            val p = progressProvider().coerceIn(0f, 1f)
            if (p >= 0.999f) return@graphicsLayer
            val start = (0.14f + stage * 0.04f).coerceAtMost(0.32f)
            val end = (0.64f + stage * 0.06f).coerceAtMost(0.92f)
            val eased = dbMgmtSmoothstep(start, end, p)
            alpha = eased
            val shiftDp = if (stage == 0) 6.dp else (10 + stage * 3).dp
            translationY = shiftDp.toPx() * (1f - eased)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    }

    companion object {
        val None = KeePassCreateMotionScope(motionEnabled = false, progressProvider = { 1f })
    }
}

internal val LocalKeePassCreateMotionScope = compositionLocalOf { KeePassCreateMotionScope.None }

/**
 * Scalar-phase Material 3 Expressive "Rising Sheet" (升幕展页) transition host for KeePass
 * database creation/open routes.
 *
 * Security & lifecycle invariants:
 * - Only scalar [isFormPage] and [formSessionId] participate in transitions; no form inputs or
 *   credentials are ever snapshotted or retained across dismissal.
 * - Entering (`false -> true`): [managerContent] recedes into depth and is pointer-blocked and
 *   removed from accessibility from frame 0; once settled (`progress >= 0.999f`), [managerContent]
 *   unmounts while its scroll state is retained externally via `SaveableStateHolder`.
 * - Returning (`true -> false`): [formContent] is unmounted in the exact same composition frame
 *   (frame 0) with zero exit delay, immediately disposing all password/keyfile inputs and focus;
 *   [managerContent] is crisp and interactive from frame 0 as it glides back from depth under a
 *   subtle translucent tonal veil (`max alpha <= 0.12`, zero text/credentials, non-blocking).
 * - Lock (`forceImmediateDismiss = true`): snaps immediately to `0f` with no exit veil.
 * - Interruption: rapid back/re-enter smoothly reverses from live progress, with `key(formSessionId)`
 *   guaranteeing a fresh empty form on every re-entry.
 */
@Composable
internal fun KeePassCreateMotionHost(
    isFormPage: Boolean,
    formSessionId: Long,
    forceImmediateDismiss: Boolean = false,
    launchedFromSheet: Boolean = false,
    pageBackgroundColor: Color = databaseManagementPageBackgroundColor(),
    modifier: Modifier = Modifier,
    managerContent: @Composable () -> Unit,
    formContent: @Composable KeePassCreateMotionScope.() -> Unit,
) {
    val motionEnabled = databaseManagementMotionEnabled()
    val effectiveFormOpen = isFormPage && !forceImmediateDismiss
    val progress = remember { Animatable(if (effectiveFormOpen) 1f else 0f) }

    LaunchedEffect(effectiveFormOpen, forceImmediateDismiss, motionEnabled) {
        val target = if (effectiveFormOpen) 1f else 0f
        if (!motionEnabled || forceImmediateDismiss) {
            progress.snapTo(target)
        } else if (progress.value != target) {
            progress.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = if (effectiveFormOpen) KEEPASS_RISING_ENTER_STIFFNESS else KEEPASS_RISING_RETURN_STIFFNESS,
                    visibilityThreshold = KEEPASS_PAGE_VISIBILITY_THRESHOLD,
                ),
            )
        }
    }

    val readProgress: () -> Float = {
        if (!motionEnabled || forceImmediateDismiss) {
            if (effectiveFormOpen) 1f else 0f
        } else {
            progress.value.coerceIn(0f, 1f)
        }
    }

    val isSettledAtForm by remember(motionEnabled, forceImmediateDismiss) {
        derivedStateOf { !motionEnabled || forceImmediateDismiss || progress.value >= 0.999f }
    }
    val hasActiveExitProgress by remember(motionEnabled, forceImmediateDismiss) {
        derivedStateOf { motionEnabled && !forceImmediateDismiss && progress.value > 0.001f }
    }
    val isInFlight by remember(motionEnabled, forceImmediateDismiss, effectiveFormOpen) {
        derivedStateOf {
            if (!motionEnabled || forceImmediateDismiss) {
                false
            } else {
                val p = progress.value
                if (effectiveFormOpen) p < 0.999f else p > 0.001f
            }
        }
    }
    HighRefreshDuringMotion(active = isInFlight, enabled = motionEnabled)

    val showManager = !(effectiveFormOpen && isSettledAtForm)
    val showExitVeil = !effectiveFormOpen && hasActiveExitProgress
    val isDarkSurface = pageBackgroundColor.luminance() < 0.5f

    val formScope = remember(motionEnabled, effectiveFormOpen, forceImmediateDismiss) {
        KeePassCreateMotionScope(
            motionEnabled = motionEnabled && !forceImmediateDismiss,
            progressProvider = readProgress,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor),
    ) {
        // Layer 1: Non-sensitive database management list backdrop.
        if (showManager) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (effectiveFormOpen) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = readProgress()
                            if (p <= 0.0005f) return@graphicsLayer
                            val scale = dbMgmtLerpFloat(1f, 0.965f, p)
                            scaleX = scale
                            scaleY = scale
                            translationY = -14.dp.toPx() * p
                            if (effectiveFormOpen) {
                                alpha = dbMgmtLerpFloat(1f, 0.30f, dbMgmtSmoothstep(0.0f, 0.48f, p))
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                        },
                ) {
                    managerContent()
                }

                // Tonal depth scrim over the receding manager during enter only.
                if (motionEnabled && effectiveFormOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = readProgress()
                                val maxScrim = if (launchedFromSheet) {
                                    if (isDarkSurface) 0.10f else 0.06f
                                } else {
                                    if (isDarkSurface) 0.24f else 0.14f
                                }
                                alpha = maxScrim * p
                            }
                            .background(Color.Black),
                    )
                }

                // Pointer shield: blocks any touch to the receding manager/sheet from frame 0 of entering.
                if (effectiveFormOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            },
                    )
                }
            }
        }

        // Layer 2: Live Create/Open KeePass form (immediately unmounted at frame 0 on back/lock).
        if (effectiveFormOpen) {
            key(formSessionId) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("keepass_create_motion_surface")
                        .semantics {
                            this[VaultMotionProgress] = readProgress()
                        }
                        .graphicsLayer {
                            val p = readProgress()
                            if (p >= 0.9995f) return@graphicsLayer
                            val rem = 1f - p
                            val travelPx = minOf(size.height * 0.14f, 92.dp.toPx())
                            translationY = travelPx * rem
                            val scale = dbMgmtLerpFloat(0.98f, 1f, p)
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 0.85f)
                            val topRadius = (28f * rem).dp
                            shape = RoundedCornerShape(
                                topStart = topRadius,
                                topEnd = topRadius,
                            )
                            clip = topRadius.value > 0.5f
                            shadowElevation = 14.dp.toPx() * rem
                            alpha = dbMgmtSmoothstep(0.0f, 0.14f, p)
                        }
                        .background(pageBackgroundColor),
                ) {
                    CompositionLocalProvider(LocalKeePassCreateMotionScope provides formScope) {
                        formScope.formContent()
                    }
                }
            }
        }

        // Layer 3: Subtle translucent directional tonal veil (max alpha 0.12) during return.
        // Zero text/credentials, non-blocking, keeps returning list legible from frame 0.
        if (showExitVeil) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("keepass_create_motion_veil")
                    .semantics {
                        this[VaultMotionProgress] = readProgress()
                    }
                    .graphicsLayer {
                        val p = readProgress()
                        val rem = 1f - p
                        val travelPx = minOf(size.height * 0.11f, 72.dp.toPx())
                        translationY = travelPx * rem
                        val scale = dbMgmtLerpFloat(0.985f, 1f, p)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 0.85f)
                        val topRadius = (28f * rem).dp
                        shape = RoundedCornerShape(
                            topStart = topRadius,
                            topEnd = topRadius,
                        )
                        clip = topRadius.value > 0.5f
                        alpha = 0.12f * p
                    }
                    .background(pageBackgroundColor),
            )
        }
    }
}
