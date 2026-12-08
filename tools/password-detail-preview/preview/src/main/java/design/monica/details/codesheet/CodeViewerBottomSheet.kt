package design.monica.details.codesheet

import android.animation.ValueAnimator
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val STAGE_FADE_OUT_MS = 75
private const val STAGE_FADE_IN_MS = 105
private const val LOADING_REVEAL_DELAY_MS = 110L
private const val SAVE_FEEDBACK_DURATION_MS = 1200L

private data class SessionCodeCacheKey(
    val format: CodeFormat,
    val availableWidthPx: Int,
    val qrTargetPx: Int,
    val barcodeHeightPx: Int,
)

/**
 * Material 3 Expressive bottom sheet for viewing a password detail QR / Code 128 code.
 *
 * Key architectural guarantees:
 * - Truly bottom-anchored inside a full-screen edge-to-edge modal `Dialog` window (`Alignment.BottomCenter`),
 *   completely eliminating `ModalBottomSheet` dynamic anchor jumps while the stage smoothly contracts
 *   from a square QR to a horizontal Code 128 strip (or expands back) on every frame.
 * - Single height driver (`stageHeightPx`) with critically damped physics (`DampingRatioNoBouncy`),
 *   reversible mid-flight under rapid tapping with zero competing height animations.
 * - Clean-swap visual state machine: old code fades out before unmount, paper smoothly morphs to the
 *   new dimensions, and the new exact integer-pixel ZXing bitmap fades in only once the stage can hold
 *   its full uncropped width and height — never cropping, distorting, or ghosting two scannable patterns.
 * - Save action is strictly enabled only when the displayed bitmap matches the currently selected format
 *   and generation/transition has settled; never allows saving an older format while switching.
 * - Re-applies host [LocalDensity] and [LocalLayoutDirection] inside the separate dialog window, respects
 *   `reduceMotion` and system animator scale, keeps no secrets in `savedState`, and unmounts code + text
 *   immediately on dismiss or host disposal.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
fun CodeViewerBottomSheet(
    sessionKey: Any,
    fixture: CodeSheetFixture,
    initialFormat: CodeFormat = CodeFormat.QR_CODE,
    reduceMotion: Boolean = false,
    onSaveImagePreview: (format: CodeFormat, widthPx: Int, heightPx: Int) -> Unit,
    onCopyValuePreview: (fieldLabel: String) -> Unit,
    onDismiss: (CodeSheetDismissReason) -> Unit,
) {
    val motionEnabled = !reduceMotion && ValueAnimator.areAnimatorsEnabled()

    // Ephemeral session state — intentionally never stored in rememberSaveable.
    var selectedFormat by remember(sessionKey) { mutableStateOf(initialFormat) }
    var valueRevealed by remember(sessionKey) { mutableStateOf(false) }
    var valueMenuExpanded by remember(sessionKey) { mutableStateOf(false) }
    var dismissed by remember(sessionKey) { mutableStateOf(false) }
    var saveFeedbackNonce by remember(sessionKey) { mutableIntStateOf(0) }
    var saveFeedbackActive by remember(sessionKey) { mutableStateOf(false) }
    val scrollState = remember(sessionKey) { ScrollState(0) }
    val sessionCache = remember(sessionKey) { mutableMapOf<SessionCodeCacheKey, CodeRenderResult>() }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnSave by rememberUpdatedState(onSaveImagePreview)
    val latestOnCopy by rememberUpdatedState(onCopyValuePreview)

    fun commitDismiss(reason: CodeSheetDismissReason) {
        if (dismissed) return
        dismissed = true
        valueMenuExpanded = false
        valueRevealed = false
        sessionCache.clear()
        latestOnDismiss(reason)
    }

    DisposableEffect(sessionKey) {
        onDispose {
            sessionCache.clear()
            if (!dismissed) {
                dismissed = true
                latestOnDismiss(CodeSheetDismissReason.HOST_DISPOSED)
            }
        }
    }

    LaunchedEffect(saveFeedbackNonce, selectedFormat) {
        if (saveFeedbackNonce > 0) {
            saveFeedbackActive = true
            delay(SAVE_FEEDBACK_DURATION_MS)
            saveFeedbackActive = false
        }
    }

    // Reset subtle save confirmation immediately if user switches format.
    LaunchedEffect(selectedFormat) {
        saveFeedbackActive = false
    }

    // Capture host density, direction, window bounds, and safe drawing insets before Dialog window.
    val capturedDensity = LocalDensity.current
    val capturedLayoutDirection = LocalLayoutDirection.current
    val hostContainerSize = LocalWindowInfo.current.containerSize
    val configuration = LocalConfiguration.current
    val hostSafeDrawing = WindowInsets.safeDrawing.asPaddingValues()

    val hostWidthDp = if (hostContainerSize.width > 0) {
        with(capturedDensity) { hostContainerSize.width.toDp() }
    } else {
        configuration.screenWidthDp.dp
    }
    val hostHeightDp = if (hostContainerSize.height > 0) {
        with(capturedDensity) { hostContainerSize.height.toDp() }
    } else {
        configuration.screenHeightDp.dp
    }
    val topSafeDp = hostSafeDrawing.calculateTopPadding().coerceAtLeast(24.dp)
    val bottomSafeDp = hostSafeDrawing.calculateBottomPadding()
    val usableHeightDp = (hostHeightDp - topSafeDp - bottomSafeDp).coerceAtLeast(260.dp)
    val sheetMaxHeightDp = (hostHeightDp - topSafeDp - 16.dp).coerceAtLeast(260.dp)
    val narrowScreen = hostWidthDp < 350.dp
    val horizontalPadding = if (narrowScreen) 16.dp else 20.dp

    val colorScheme = MaterialTheme.colorScheme
    val isLight = colorScheme.surface.luminance() > 0.5f
    val sheetContainerColor = if (isLight) colorScheme.surface else colorScheme.surfaceContainerLow
    val tonalPanelColor = if (isLight) colorScheme.surfaceContainer else colorScheme.surfaceContainerHigh
    val scrimBaseColor = BottomSheetDefaults.ScrimColor

    val scope = rememberCoroutineScope()
    val entranceSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val entranceEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val initialEntrancePx = with(capturedDensity) { 44.dp.toPx() }
    val scrimProgress = remember(sessionKey, motionEnabled) {
        Animatable(if (motionEnabled) 0f else 1f)
    }
    val entranceOffsetPx = remember(sessionKey, motionEnabled) {
        Animatable(if (motionEnabled) initialEntrancePx else 0f)
    }
    val dragOffsetPx = remember(sessionKey) { Animatable(0f) }
    var sheetHeightPx by remember(sessionKey) { mutableIntStateOf(0) }

    LaunchedEffect(sessionKey, motionEnabled) {
        if (!motionEnabled) {
            scrimProgress.snapTo(1f)
            entranceOffsetPx.snapTo(0f)
        } else {
            launch { scrimProgress.animateTo(1f, animationSpec = entranceEffectsSpec) }
            launch { entranceOffsetPx.animateTo(0f, animationSpec = entranceSpatialSpec) }
        }
    }

    val dismissDistancePx = with(capturedDensity) { 108.dp.toPx() }
    val dismissVelocityPx = with(capturedDensity) { 650.dp.toPx() }

    suspend fun settleDrag(velocityY: Float) {
        val dynamicThreshold = if (sheetHeightPx > 0) {
            minOf(dismissDistancePx, (sheetHeightPx * 0.28f).coerceAtLeast(dismissDistancePx * 0.6f))
        } else {
            dismissDistancePx
        }
        if (dragOffsetPx.value > dynamicThreshold || velocityY > dismissVelocityPx) {
            commitDismiss(CodeSheetDismissReason.SWIPE_DOWN)
        } else if (motionEnabled) {
            dragOffsetPx.animateTo(0f, animationSpec = entranceSpatialSpec)
        } else {
            dragOffsetPx.snapTo(0f)
        }
    }

    val sheetNestedScroll = remember(sessionKey, motionEnabled, sheetHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val deltaY = available.y
                if (deltaY < 0f && dragOffsetPx.value > 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = maxOf(deltaY, -dragOffsetPx.value)
                    scope.launch {
                        dragOffsetPx.snapTo((dragOffsetPx.value + consumedY).coerceAtLeast(0f))
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val deltaY = available.y
                if (deltaY > 0f && source == NestedScrollSource.UserInput) {
                    scope.launch {
                        dragOffsetPx.snapTo((dragOffsetPx.value + deltaY).coerceAtLeast(0f))
                    }
                    return Offset(0f, deltaY)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    settleDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetPx.value > 0f) {
                    settleDrag(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    Dialog(
        onDismissRequest = { commitDismiss(CodeSheetDismissReason.BACK_OR_OUTSIDE) },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.apply {
                setDimAmount(0f)
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                @Suppress("DEPRECATION")
                statusBarColor = AndroidColor.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = AndroidColor.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    isNavigationBarContrastEnforced = false
                }
            }
        }

        // Re-apply host density & layout direction inside the separate Dialog window.
        CompositionLocalProvider(
            LocalDensity provides capturedDensity,
            LocalLayoutDirection provides capturedLayoutDirection,
        ) {
            val dragFraction = if (sheetHeightPx > 0) {
                (dragOffsetPx.value / sheetHeightPx.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val effectiveScrimAlpha =
                (scrimBaseColor.alpha * scrimProgress.value * (1f - dragFraction)).coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = true },
            ) {
                // Full-screen translucent scrim behind the bottom-anchored sheet.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrimBaseColor.copy(alpha = effectiveScrimAlpha))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { commitDismiss(CodeSheetDismissReason.BACK_OR_OUTSIDE) },
                        ),
                )

                // Bottom-anchored M3E sheet container: bottom edge stays mathematically locked to
                // screen bottom on every frame of height contraction/expansion.
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = sheetMaxHeightDp)
                        .onSizeChanged { sheetHeightPx = it.height }
                        .graphicsLayer {
                            translationY = (entranceOffsetPx.value + dragOffsetPx.value).coerceAtLeast(0f)
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { /* absorb blank-area taps inside sheet */ }
                        }
                        .testTag(CodeSheetTestTags.SHEET),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = sheetContainerColor,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(sheetNestedScroll),
                    ) {
                        // Direct drag handle zone for smooth swipe-down dismissal.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    state = rememberDraggableState { delta ->
                                        scope.launch {
                                            dragOffsetPx.snapTo((dragOffsetPx.value + delta).coerceAtLeast(0f))
                                        }
                                    },
                                    onDragStopped = { velocity ->
                                        scope.launch { settleDrag(velocity) }
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            BottomSheetDefaults.DragHandle()
                        }

                        // Single scrollable content region ensuring all controls + Save stay reachable
                        // under 1.5x/2.0x font scale and 320dp narrow viewports.
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState)
                                .testTag(CodeSheetTestTags.SCROLL)
                                .padding(
                                    start = horizontalPadding,
                                    end = horizontalPadding,
                                    bottom = bottomSafeDp + 20.dp,
                                ),
                        ) {
                            CodeSheetHeader(
                                title = fixture.title,
                                selectedFormat = selectedFormat,
                                onClose = { commitDismiss(CodeSheetDismissReason.CLOSE_BUTTON) },
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            CodeFormatSwitcher(
                                selectedFormat = selectedFormat,
                                onSelectFormat = { format ->
                                    if (selectedFormat != format) {
                                        selectedFormat = format
                                    }
                                },
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            var readyForSave by remember(sessionKey) {
                                mutableStateOf<CodeRenderResult.Ready?>(null)
                            }

                            CodePreviewStage(
                                sessionKey = sessionKey,
                                value = fixture.value,
                                selectedFormat = selectedFormat,
                                usableHeightDp = usableHeightDp,
                                narrowScreen = narrowScreen,
                                isLight = isLight,
                                unavailableContainerColor = tonalPanelColor,
                                motionEnabled = motionEnabled,
                                sessionCache = sessionCache,
                                onReadyForSaveChanged = { readyForSave = it },
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            MaskedValueRow(
                                fieldLabel = fixture.fieldLabel,
                                value = fixture.value,
                                revealed = valueRevealed,
                                menuExpanded = valueMenuExpanded,
                                containerColor = tonalPanelColor,
                                onOpenMenu = { valueMenuExpanded = true },
                                onDismissMenu = { valueMenuExpanded = false },
                                onCopy = {
                                    valueMenuExpanded = false
                                    latestOnCopy(fixture.fieldLabel)
                                },
                                onToggleReveal = {
                                    valueMenuExpanded = false
                                    valueRevealed = !valueRevealed
                                },
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            val verifiedReady = readyForSave?.takeIf { it.format == selectedFormat }
                            val saveEnabled = verifiedReady != null && !dismissed

                            FilledTonalButton(
                                onClick = {
                                    val snapshot = verifiedReady ?: return@FilledTonalButton
                                    if (snapshot.format != selectedFormat) return@FilledTonalButton
                                    saveFeedbackNonce += 1
                                    latestOnSave(
                                        snapshot.format,
                                        snapshot.bitmap.width,
                                        snapshot.bitmap.height,
                                    )
                                },
                                enabled = saveEnabled,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag(CodeSheetTestTags.SAVE),
                            ) {
                                Icon(
                                    imageVector = if (saveFeedbackActive) {
                                        Icons.Rounded.Check
                                    } else {
                                        Icons.Rounded.Download
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = selectedFormat.saveActionZh,
                                    style = MaterialTheme.typography.labelLarge,
                                    softWrap = true,
                                    maxLines = Int.MAX_VALUE,
                                    overflow = TextOverflow.Clip,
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
private fun CodeSheetHeader(
    title: String,
    selectedFormat: CodeFormat,
    onClose: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialShapes.Clover4Leaf.toShape(),
            color = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (selectedFormat == CodeFormat.QR_CODE) {
                        Icons.Rounded.QrCode2
                    } else {
                        BarcodeVectorIcon
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
            modifier = Modifier
                .weight(1f)
                .padding(top = 8.dp)
                .semantics { heading() },
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(44.dp)
                .testTag(CodeSheetTestTags.CLOSE),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CodeFormatSwitcher(
    selectedFormat: CodeFormat,
    onSelectFormat: (CodeFormat) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodeFormat.entries.forEachIndexed { index, format ->
            val selected = selectedFormat == format
            val shapes = if (index == 0) {
                ButtonGroupDefaults.connectedLeadingButtonShapes()
            } else {
                ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
            ToggleButton(
                checked = selected,
                onCheckedChange = { checked -> if (checked) onSelectFormat(format) },
                shapes = shapes,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 46.dp)
                    .testTag(
                        if (format == CodeFormat.QR_CODE) {
                            CodeSheetTestTags.QR
                        } else {
                            CodeSheetTestTags.BARCODE
                        },
                    ),
            ) {
                Icon(
                    imageVector = if (format == CodeFormat.QR_CODE) {
                        Icons.Rounded.QrCode2
                    } else {
                        BarcodeVectorIcon
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = format.labelZh,
                    style = MaterialTheme.typography.labelLarge,
                    softWrap = true,
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

/**
 * Single-driver animated stage for QR square <-> Code 128 horizontal strip <-> unavailable notice.
 *
 * Guarantees:
 * - Only one height animation (`stageHeightPx`) and synchronized width/tone animations.
 * - Old pattern fades completely to alpha 0 and unmounts before new pattern mounts.
 * - Paper morphs to the exact target dimensions before fading the new code in, so neither QR
 *   nor Code 128 is ever cropped or scaled to fractional pixels.
 * - Rapid back-and-forth format switching interrupts cleanly mid-flight without jumping.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CodePreviewStage(
    sessionKey: Any,
    value: String,
    selectedFormat: CodeFormat,
    usableHeightDp: androidx.compose.ui.unit.Dp,
    narrowScreen: Boolean,
    isLight: Boolean,
    unavailableContainerColor: Color,
    motionEnabled: Boolean,
    sessionCache: MutableMap<SessionCodeCacheKey, CodeRenderResult>,
    onReadyForSaveChanged: (CodeRenderResult.Ready?) -> Unit,
) {
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val paperPaddingDp = if (narrowScreen) 12.dp else 14.dp
    val barcodeBarsHeightDp = 96.dp
    val unavailableMinHeightDp = 104.dp

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stageWidthPx = constraints.maxWidth.coerceAtLeast(1)
        val paperPaddingPx = with(density) { paperPaddingDp.roundToPx() }
        val maxQrPaperDp = minOf(
            maxWidth,
            240.dp,
            (usableHeightDp * 0.36f).coerceAtLeast(168.dp),
        )
        val qrPaperPx = with(density) { maxQrPaperDp.roundToPx() }.coerceIn(1, stageWidthPx)
        val qrInnerTargetPx = (qrPaperPx - 2 * paperPaddingPx).coerceAtLeast(1)
        val barcodeAvailableWidthPx = (stageWidthPx - 2 * paperPaddingPx).coerceAtLeast(1)
        val barcodeBarsHeightPx = with(density) { barcodeBarsHeightDp.roundToPx() }
        val barcodePaperHeightPx = barcodeBarsHeightPx + 2 * paperPaddingPx
        val unavailableMinHeightPx = with(density) { unavailableMinHeightDp.roundToPx() }

        val cacheKey = remember(
            selectedFormat,
            barcodeAvailableWidthPx,
            qrInnerTargetPx,
            barcodeBarsHeightPx,
        ) {
            SessionCodeCacheKey(
                format = selectedFormat,
                availableWidthPx = barcodeAvailableWidthPx,
                qrTargetPx = qrInnerTargetPx,
                barcodeHeightPx = barcodeBarsHeightPx,
            )
        }

        // Fast synchronous resolution when ineligible or already cached for this open sheet.
        val instantResult: CodeRenderResult? = remember(sessionKey, cacheKey, value) {
            when {
                selectedFormat == CodeFormat.CODE_128 && !canEncodeAsCode128(value) ->
                    CodeRenderResult.Unavailable(
                        format = CodeFormat.CODE_128,
                        reason = CodeUnavailableReason.UNSUPPORTED_CHARACTERS,
                    )
                else -> sessionCache[cacheKey]
            }
        }

        var encodedResult by remember(sessionKey, cacheKey) { mutableStateOf(instantResult) }
        var encoding by remember(sessionKey, cacheKey) { mutableStateOf(instantResult == null) }

        LaunchedEffect(sessionKey, cacheKey, value) {
            if (instantResult != null) {
                encodedResult = instantResult
                encoding = false
                return@LaunchedEffect
            }
            encoding = true
            val result = try {
                withContext(Dispatchers.Default) {
                    encodePreviewCode(
                        value = value,
                        format = selectedFormat,
                        availableWidthPx = barcodeAvailableWidthPx,
                        qrTargetPx = qrInnerTargetPx,
                        barcodeHeightPx = barcodeBarsHeightPx,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            }
            sessionCache[cacheKey] = result
            encodedResult = result
            encoding = false
        }

        val initialWidthPx = remember(sessionKey) {
            if (selectedFormat == CodeFormat.QR_CODE) qrPaperPx.toFloat() else stageWidthPx.toFloat()
        }
        val initialHeightPx = remember(sessionKey) {
            when {
                selectedFormat == CodeFormat.QR_CODE -> qrPaperPx.toFloat()
                instantResult is CodeRenderResult.Unavailable -> unavailableMinHeightPx.toFloat()
                else -> barcodePaperHeightPx.toFloat()
            }
        }
        val initialWhiteProgress = remember(sessionKey) {
            if (instantResult is CodeRenderResult.Unavailable) 0f else 1f
        }

        var displayedResult by remember(sessionKey) { mutableStateOf<CodeRenderResult?>(instantResult) }
        var hasEverShownResult by remember(sessionKey) { mutableStateOf(instantResult != null) }
        var showLoading by remember(sessionKey) { mutableStateOf(false) }
        var measuredUnavailableHeightPx by remember(sessionKey, density.fontScale, stageWidthPx) {
            mutableIntStateOf(unavailableMinHeightPx)
        }

        val stageWidthAnim = remember(sessionKey) { Animatable(initialWidthPx) }
        val stageHeightAnim = remember(sessionKey) { Animatable(initialHeightPx) }
        val paperToneAnim = remember(sessionKey) { Animatable(initialWhiteProgress) }
        val contentAlphaAnim = remember(sessionKey) { Animatable(if (instantResult != null) 1f else 0f) }

        fun targetWidthFor(result: CodeRenderResult): Float = when (result) {
            is CodeRenderResult.Ready -> when (result.format) {
                CodeFormat.QR_CODE -> qrPaperPx.toFloat()
                CodeFormat.CODE_128 -> stageWidthPx.toFloat()
            }
            is CodeRenderResult.Unavailable -> stageWidthPx.toFloat()
        }

        fun targetHeightFor(result: CodeRenderResult): Float = when (result) {
            is CodeRenderResult.Ready -> when (result.format) {
                CodeFormat.QR_CODE -> qrPaperPx.toFloat()
                CodeFormat.CODE_128 -> (result.bitmap.height + 2 * paperPaddingPx).toFloat()
            }
            is CodeRenderResult.Unavailable ->
                maxOf(unavailableMinHeightPx, measuredUnavailableHeightPx).toFloat()
        }

        val latestOnReadyForSave by rememberUpdatedState(onReadyForSaveChanged)

        // Strict save gating: never allows saving old format or saving during generation/fade-out.
        val verifiedReadyForSave = encodedResult
            ?.takeIf { !encoding }
            ?.let { it as? CodeRenderResult.Ready }
            ?.takeIf { ready ->
                ready.format == selectedFormat &&
                    displayedResult === ready &&
                    contentAlphaAnim.value >= 0.99f
            }

        SideEffect {
            latestOnReadyForSave(verifiedReadyForSave)
        }

        // Critically damped geometry spring: smooth, snappy, zero overshoot (so height never dips
        // below the bitmap), and velocity-preserving when reversed mid-flight.
        val geometrySpring = remember {
            spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 460f,
            )
        }

        LaunchedEffect(
            sessionKey,
            selectedFormat,
            encodedResult,
            encoding,
            qrPaperPx,
            stageWidthPx,
            barcodePaperHeightPx,
            motionEnabled,
        ) {
            val target = encodedResult

            if (encoding || target == null) {
                // Immediately hide stale format if user switched away while new format encodes.
                if (displayedResult?.format != selectedFormat) {
                    if (motionEnabled && contentAlphaAnim.value > 0.01f) {
                        contentAlphaAnim.animateTo(
                            0f,
                            animationSpec = tween(STAGE_FADE_OUT_MS, easing = FastOutLinearInEasing),
                        )
                    } else {
                        contentAlphaAnim.snapTo(0f)
                    }
                    displayedResult = null
                }
                delay(LOADING_REVEAL_DELAY_MS)
                showLoading = true
                return@LaunchedEffect
            }

            showLoading = false

            if (!motionEnabled) {
                displayedResult = target
                hasEverShownResult = true
                if (target is CodeRenderResult.Unavailable) {
                    withFrameNanos { }
                }
                stageWidthAnim.snapTo(targetWidthFor(target))
                stageHeightAnim.snapTo(targetHeightFor(target))
                paperToneAnim.snapTo(if (target is CodeRenderResult.Ready) 1f else 0f)
                contentAlphaAnim.snapTo(1f)
                return@LaunchedEffect
            }

            if (!hasEverShownResult) {
                // Very first result after initial sheet open: snap to exact geometry and fade in.
                displayedResult = target
                hasEverShownResult = true
                if (target is CodeRenderResult.Unavailable) {
                    withFrameNanos { }
                }
                stageWidthAnim.snapTo(targetWidthFor(target))
                stageHeightAnim.snapTo(targetHeightFor(target))
                paperToneAnim.snapTo(if (target is CodeRenderResult.Ready) 1f else 0f)
                contentAlphaAnim.animateTo(
                    1f,
                    animationSpec = tween(STAGE_FADE_IN_MS, easing = LinearOutSlowInEasing),
                )
                return@LaunchedEffect
            }

            val previous = displayedResult
            if (previous === target) {
                // Interrupted switch back to the already-mounted format, or viewport resize.
                val targetW = targetWidthFor(target)
                val targetH = targetHeightFor(target)
                val targetTone = if (target is CodeRenderResult.Ready) 1f else 0f
                val geomJobW = launch { stageWidthAnim.animateTo(targetW, geometrySpring) }
                val geomJobH = launch { stageHeightAnim.animateTo(targetH, geometrySpring) }
                val geomJobT = launch {
                    paperToneAnim.animateTo(targetTone, tween(180, easing = LinearOutSlowInEasing))
                }
                geomJobW.join()
                geomJobH.join()
                geomJobT.join()
                if (contentAlphaAnim.value < 1f) {
                    contentAlphaAnim.animateTo(
                        1f,
                        animationSpec = tween(STAGE_FADE_IN_MS, easing = LinearOutSlowInEasing),
                    )
                }
                return@LaunchedEffect
            }

            // Clean-swap transition between two distinct results (e.g., QR <-> Code 128):
            // 1. Rapidly fade out old content (skipped in 0ms if already mid-flight at alpha 0).
            if (contentAlphaAnim.value > 0.01f) {
                contentAlphaAnim.animateTo(
                    0f,
                    animationSpec = tween(STAGE_FADE_OUT_MS, easing = FastOutLinearInEasing),
                )
            } else {
                contentAlphaAnim.snapTo(0f)
            }

            // 2. Swap mounted content while invisible (zero overlap, zero clipping).
            displayedResult = target
            if (target is CodeRenderResult.Unavailable) {
                // Wait one composition/layout frame so multi-line text height at current fontScale is exact.
                withFrameNanos { }
            }

            val targetW = targetWidthFor(target)
            val targetH = targetHeightFor(target)
            val targetTone = if (target is CodeRenderResult.Ready) 1f else 0f

            // 3. Synchronously morph width, height (single driver), and container tone.
            val widthJob = launch { stageWidthAnim.animateTo(targetW, geometrySpring) }
            val heightJob = launch { stageHeightAnim.animateTo(targetH, geometrySpring) }
            val toneJob = launch {
                paperToneAnim.animateTo(targetTone, tween(180, easing = LinearOutSlowInEasing))
            }
            widthJob.join()
            heightJob.join()
            toneJob.join()

            // 4. Reveal new uncropped, exact-pixel content cleanly.
            contentAlphaAnim.animateTo(
                1f,
                animationSpec = tween(STAGE_FADE_IN_MS, easing = LinearOutSlowInEasing),
            )
        }

        // If an unavailable message wraps differently after a fontScale change, keep height synced.
        LaunchedEffect(measuredUnavailableHeightPx, displayedResult, motionEnabled) {
            if (displayedResult is CodeRenderResult.Unavailable && contentAlphaAnim.value >= 0.99f) {
                val targetH = maxOf(unavailableMinHeightPx, measuredUnavailableHeightPx).toFloat()
                if (abs(stageHeightAnim.value - targetH) > 1f) {
                    if (motionEnabled) {
                        stageHeightAnim.animateTo(targetH, geometrySpring)
                    } else {
                        stageHeightAnim.snapTo(targetH)
                    }
                }
            }
        }

        val currentDisplayed = displayedResult
        val isShowingReadyCode = currentDisplayed is CodeRenderResult.Ready
        // A real M3E shape bridges the clean-swap interval. The same height driver morphs
        // the indicator, so it reverses with the paper and adds no wait or competing clock.
        // Show it only while the code is fully invisible: never paint over a scannable pattern.
        val showPlaceholder = showLoading || (
            motionEnabled && currentDisplayed !is CodeRenderResult.Unavailable &&
                contentAlphaAnim.value <= 0.005f
            )
        val containerColor = lerp(
            start = unavailableContainerColor,
            stop = Color.White,
            fraction = paperToneAnim.value.coerceIn(0f, 1f),
        )
        // Custom Layout:
        // - Child 0: morphing container surface (exact white scan paper bounds when Ready -> `code_sheet_image`)
        // - Child 1: uncropped foreground content (pixel-exact Bitmap OR multi-line Unavailable notice OR Loading)
        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                val surfaceModifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isShowingReadyCode) {
                            Modifier
                                .semantics {
                                    contentDescription = currentDisplayed.format.labelZh
                                }
                                .testTag(CodeSheetTestTags.IMAGE)
                        } else {
                            Modifier
                        },
                    )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = containerColor,
                    modifier = surfaceModifier,
                ) {}

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = if (showPlaceholder) 1f else contentAlphaAnim.value.coerceIn(0f, 1f)
                    },
                ) {
                    when {
                        showPlaceholder -> {
                            ContainedLoadingIndicator(
                                progress = {
                                    if (!motionEnabled) 0.5f else (
                                        (stageHeightAnim.value - barcodePaperHeightPx) /
                                            (qrPaperPx - barcodePaperHeightPx).coerceAtLeast(1)
                                        ).coerceIn(0f, 1f)
                                },
                                containerColor = colorScheme.primaryContainer,
                                indicatorColor = colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag(CodeSheetTestTags.LOADING)
                                    .clearAndSetSemantics { contentDescription = "正在切换码格式" },
                            )
                        }

                        currentDisplayed is CodeRenderResult.Ready -> {
                            val bmp = currentDisplayed.bitmap
                            val bmpWidthDp = with(density) { bmp.width.toDp() }
                            val bmpHeightDp = with(density) { bmp.height.toDp() }
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.size(width = bmpWidthDp, height = bmpHeightDp),
                                contentScale = ContentScale.None,
                                filterQuality = FilterQuality.None,
                            )
                        }

                        currentDisplayed is CodeRenderResult.Unavailable -> {
                            UnavailableCodeNotice(reason = currentDisplayed.reason)
                        }
                    }
                }
            },
        ) { measurables, boxConstraints ->
            val animatedW = stageWidthAnim.value.roundToInt().coerceIn(1, boxConstraints.maxWidth)
            val animatedH = stageHeightAnim.value.roundToInt().coerceAtLeast(1)

            val backgroundPlaceable = measurables[0].measure(Constraints.fixed(animatedW, animatedH))

            val foregroundConstraints = when {
                currentDisplayed is CodeRenderResult.Unavailable && !showPlaceholder -> Constraints(
                    minWidth = stageWidthPx,
                    maxWidth = stageWidthPx,
                    minHeight = unavailableMinHeightPx,
                    maxHeight = Constraints.Infinity,
                )
                else -> Constraints(
                    minWidth = 0,
                    maxWidth = boxConstraints.maxWidth,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                )
            }
            val foregroundPlaceable = measurables[1].measure(foregroundConstraints)

            if (currentDisplayed is CodeRenderResult.Unavailable && !showPlaceholder) {
                val naturalH = foregroundPlaceable.height.coerceAtLeast(unavailableMinHeightPx)
                if (measuredUnavailableHeightPx != naturalH) {
                    measuredUnavailableHeightPx = naturalH
                }
            }

            layout(boxConstraints.maxWidth, animatedH) {
                val bgX = ((boxConstraints.maxWidth - animatedW) / 2).coerceAtLeast(0)
                backgroundPlaceable.placeRelative(bgX, 0)

                val shouldPlaceForeground = showPlaceholder || contentAlphaAnim.value > 0.005f
                if (shouldPlaceForeground) {
                    val fgX = ((boxConstraints.maxWidth - foregroundPlaceable.width) / 2)
                    val fgY = ((animatedH - foregroundPlaceable.height) / 2)
                    foregroundPlaceable.placeRelative(fgX, fgY)
                }
            }
        }
    }
}

@Composable
private fun UnavailableCodeNotice(reason: CodeUnavailableReason) {
    val colorScheme = MaterialTheme.colorScheme
    val headline = when (reason) {
        CodeUnavailableReason.UNSUPPORTED_CHARACTERS -> "当前内容不支持条形码"
        CodeUnavailableReason.TOO_WIDE_FOR_SCREEN -> "当前屏幕较窄，无法显示此条形码"
        CodeUnavailableReason.ENCODE_FAILED -> "无法生成条码"
    }
    val detail = when (reason) {
        CodeUnavailableReason.UNSUPPORTED_CHARACTERS -> "条形码仅支持 80 位以内的英文、数字与常见符号"
        CodeUnavailableReason.TOO_WIDE_FOR_SCREEN -> "请改用二维码查看或横向展开页面"
        CodeUnavailableReason.ENCODE_FAILED -> "请改用二维码查看"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(CodeSheetTestTags.ERROR),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = headline,
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun MaskedValueRow(
    fieldLabel: String,
    value: String,
    revealed: Boolean,
    menuExpanded: Boolean,
    containerColor: Color,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onCopy: () -> Unit,
    onToggleReveal: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = onOpenMenu,
            shape = shape,
            color = containerColor,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .semantics {
                    stateDescription = if (revealed) "已显示内容" else "已隐藏内容"
                }
                .testTag(CodeSheetTestTags.VALUE),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = fieldLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.primary,
                        softWrap = true,
                        maxLines = Int.MAX_VALUE,
                        overflow = TextOverflow.Clip,
                    )
                    Text(
                        text = if (revealed) value else "••••••••",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = if (revealed) FontFamily.Monospace else FontFamily.SansSerif,
                        ),
                        color = colorScheme.onSurface,
                        softWrap = true,
                        maxLines = if (revealed) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Clip,
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "更多操作",
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = onDismissMenu,
            modifier = Modifier
                .semantics { testTagsAsResourceId = true }
                .testTag(CodeSheetTestTags.MENU),
        ) {
            DropdownMenuItem(
                text = { Text("复制") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onCopy,
                modifier = Modifier.testTag(CodeSheetTestTags.COPY),
            )
            DropdownMenuItem(
                text = { Text(if (revealed) "隐藏" else "显示") },
                leadingIcon = {
                    Icon(
                        imageVector = if (revealed) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onToggleReveal,
                modifier = Modifier.testTag(CodeSheetTestTags.REVEAL),
            )
        }
    }
}

/**
 * Google Material Symbols Rounded `barcode`, Apache-2.0.
 * Exact official geometry normalized from a 960-unit viewport to 24dp.
 * https://github.com/google/material-design-icons/blob/master/symbols/web/barcode/materialsymbolsrounded/barcode_24px.svg
 */
internal val BarcodeVectorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LinearBarcode",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        val bars = listOf(
            1f to 3f,
            4f to 6f,
            7f to 8f,
            10f to 12f,
            13f to 16f,
            17f to 18f,
            20f to 23f,
        )
        bars.forEach { (left, right) ->
            path(fill = SolidColor(Color.Black)) {
                moveTo(left, 5f)
                lineTo(right, 5f)
                lineTo(right, 19f)
                lineTo(left, 19f)
                close()
            }
        }
    }.build()
}
