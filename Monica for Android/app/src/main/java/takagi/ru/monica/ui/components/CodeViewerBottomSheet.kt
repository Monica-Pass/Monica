package takagi.ru.monica.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.google.zxing.common.BitMatrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import kotlin.math.abs
import kotlin.math.roundToInt

private const val STAGE_FADE_OUT_MS = 75
private const val STAGE_FADE_IN_MS = 105
private const val LOADING_REVEAL_DELAY_MS = 110L
private const val SAVE_FEEDBACK_DURATION_MS = 1200L

internal enum class CodeUnavailableReason {
    UNSUPPORTED_CHARACTERS,
    TOO_WIDE_FOR_SCREEN,
    ENCODE_FAILED,
}

@Immutable
internal sealed interface CodeRenderResult {
    val format: FieldBarcodeFormat

    @Immutable
    data class Ready(
        override val format: FieldBarcodeFormat,
        val bitmap: Bitmap,
        val moduleSizePx: Int,
    ) : CodeRenderResult

    @Immutable
    data class Unavailable(
        override val format: FieldBarcodeFormat,
        val reason: CodeUnavailableReason,
        val customMessage: String? = null,
    ) : CodeRenderResult
}

private data class SessionCodeCacheKey(
    val format: FieldBarcodeFormat,
    val availableWidthPx: Int,
    val qrTargetPx: Int,
    val barcodeHeightPx: Int,
)

/**
 * Encodes a genuine ZXing matrix (via [createFieldBarcodeMatrix]) into an exact integer-pixel
 * monochrome [Bitmap]. Preserves quiet zones and rejects oversized Code 128 without shrinking bars.
 */
internal fun encodeCodeSheetBitmap(
    value: String,
    format: FieldBarcodeFormat,
    availableWidthPx: Int,
    qrTargetPx: Int,
    barcodeHeightPx: Int,
): CodeRenderResult {
    if (value.isEmpty() || availableWidthPx <= 0) {
        return CodeRenderResult.Unavailable(format, CodeUnavailableReason.ENCODE_FAILED)
    }
    return when (format) {
        FieldBarcodeFormat.QR_CODE -> encodeQrCodeBitmap(
            value = value,
            targetSquarePx = qrTargetPx.coerceAtMost(availableWidthPx),
        )
        FieldBarcodeFormat.CODE_128 -> encodeCode128Bitmap(
            value = value,
            availableWidthPx = availableWidthPx,
            barcodeHeightPx = barcodeHeightPx,
        )
    }
}

private fun encodeQrCodeBitmap(
    value: String,
    targetSquarePx: Int,
): CodeRenderResult {
    if (targetSquarePx <= 0) {
        return CodeRenderResult.Unavailable(FieldBarcodeFormat.QR_CODE, CodeUnavailableReason.ENCODE_FAILED)
    }
    return runCatching {
        val rawMatrix = createFieldBarcodeMatrix(value, FieldBarcodeFormat.QR_CODE, 1, 1)
        if (rawMatrix.width > targetSquarePx || rawMatrix.height > targetSquarePx) {
            return CodeRenderResult.Unavailable(
                format = FieldBarcodeFormat.QR_CODE,
                reason = CodeUnavailableReason.TOO_WIDE_FOR_SCREEN,
            )
        }
        val modulePx = (targetSquarePx / maxOf(rawMatrix.width, rawMatrix.height)).coerceAtLeast(1)
        CodeRenderResult.Ready(
            format = FieldBarcodeFormat.QR_CODE,
            bitmap = rawMatrix.toIntegerScaledSquareBitmap(modulePx),
            moduleSizePx = modulePx,
        )
    }.getOrElse {
        CodeRenderResult.Unavailable(FieldBarcodeFormat.QR_CODE, CodeUnavailableReason.ENCODE_FAILED)
    }
}

private fun encodeCode128Bitmap(
    value: String,
    availableWidthPx: Int,
    barcodeHeightPx: Int,
): CodeRenderResult {
    if (!canEncodeAsCode128(value)) {
        return CodeRenderResult.Unavailable(
            format = FieldBarcodeFormat.CODE_128,
            reason = CodeUnavailableReason.UNSUPPORTED_CHARACTERS,
        )
    }
    if (barcodeHeightPx <= 0) {
        return CodeRenderResult.Unavailable(FieldBarcodeFormat.CODE_128, CodeUnavailableReason.ENCODE_FAILED)
    }
    return runCatching {
        val minimalMatrix = createFieldBarcodeMatrix(value, FieldBarcodeFormat.CODE_128, 1, 1)
        if (minimalMatrix.width > availableWidthPx) {
            return CodeRenderResult.Unavailable(
                format = FieldBarcodeFormat.CODE_128,
                reason = CodeUnavailableReason.TOO_WIDE_FOR_SCREEN,
            )
        }
        val matrix = createFieldBarcodeMatrix(value, FieldBarcodeFormat.CODE_128, availableWidthPx, barcodeHeightPx)
        if (matrix.width > availableWidthPx) {
            return CodeRenderResult.Unavailable(
                format = FieldBarcodeFormat.CODE_128,
                reason = CodeUnavailableReason.TOO_WIDE_FOR_SCREEN,
            )
        }
        val modulePx = (availableWidthPx / minimalMatrix.width).coerceAtLeast(1)
        CodeRenderResult.Ready(
            format = FieldBarcodeFormat.CODE_128,
            bitmap = matrix.toLinearBarcodeBitmap(),
            moduleSizePx = modulePx,
        )
    }.getOrElse {
        CodeRenderResult.Unavailable(FieldBarcodeFormat.CODE_128, CodeUnavailableReason.ENCODE_FAILED)
    }
}

private fun BitMatrix.toIntegerScaledSquareBitmap(modulePx: Int): Bitmap {
    val srcW = width
    val srcH = height
    val outW = srcW * modulePx
    val outH = srcH * modulePx
    val pixels = IntArray(outW * outH)
    val rowTemplate = IntArray(outW)

    for (my in 0 until srcH) {
        var xOut = 0
        for (mx in 0 until srcW) {
            val color = if (get(mx, my)) AndroidColor.BLACK else AndroidColor.WHITE
            rowTemplate.fill(color, xOut, xOut + modulePx)
            xOut += modulePx
        }
        val startRow = my * modulePx
        for (dy in 0 until modulePx) {
            System.arraycopy(rowTemplate, 0, pixels, (startRow + dy) * outW, outW)
        }
    }
    return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, outW, 0, 0, outW, outH)
    }
}

private fun BitMatrix.toLinearBarcodeBitmap(): Bitmap {
    val w = width
    val h = height
    val row = IntArray(w) { x -> if (get(x, 0)) AndroidColor.BLACK else AndroidColor.WHITE }
    val pixels = IntArray(w * h)
    for (y in 0 until h) {
        System.arraycopy(row, 0, pixels, y * w, w)
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

/**
 * Material 3 Expressive bottom-anchored QR / Code 128 viewer sheet.
 *
 * - Truly bottom-anchored inside a full-screen edge-to-edge modal [Dialog] (`Alignment.BottomCenter`),
 *   keeping the bottom edge fixed on every frame as the stage morphs between square QR and linear
 *   Code 128 heights.
 * - Single height driver (`stageHeightAnim`) with critically damped physics (`DampingRatioNoBouncy`,
 *   stiffness 460), cleanly reversible mid-flight with zero overshoot and zero competing height animations.
 * - Clean-swap state machine with [ContainedLoadingIndicator] shape bridge tied to the same height
 *   progress; never paints over a scannable code, never crops or distorts barcode modules.
 * - Strictly gates image export so only the active, settled format's bitmap can be saved.
 * - Keeps zero secrets or bitmaps in `rememberSaveable`, preserves window security policy, and
 *   unmounts content + clears bitmap caches immediately on dismiss, lock, or host disposal.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
internal fun CodeViewerBottomSheet(
    sessionKey: Any,
    title: String,
    value: String?,
    resolutionError: String? = null,
    onDismiss: () -> Unit,
    sheetTestTag: String = "content_block_detail_sheet",
    qrErrorRes: Int = R.string.content_block_qr_error,
    imageContentDescriptionOverride: String? = null,
    barcodeHeightPxOverride: Int? = null,
    persistFormatEnumOnly: Boolean = false,
    showSaveAction: Boolean = true,
    onPauseHideSecrets: () -> Unit = {},
    onCustomSaveImage: ((FieldBarcodeFormat, Bitmap) -> Unit)? = null,
    extraContent: (@Composable ColumnScope.(tonalPanelColor: Color) -> Unit)? = null,
) {
    val context = LocalContext.current
    val motionEnabled = localExpressiveMotionEnabled()

    // Format enum is non-secret; secrets and bitmaps are never saved in rememberSaveable.
    var selectedFormat by if (persistFormatEnumOnly) {
        rememberSaveable { mutableStateOf(FieldBarcodeFormat.QR_CODE) }
    } else {
        remember(sessionKey) { mutableStateOf(FieldBarcodeFormat.QR_CODE) }
    }
    var dismissed by remember(sessionKey) { mutableStateOf(false) }
    var saveFeedbackNonce by remember(sessionKey) { mutableIntStateOf(0) }
    var saveFeedbackActive by remember(sessionKey) { mutableStateOf(false) }
    var saving by remember(sessionKey) { mutableStateOf(false) }
    var saveError by remember(sessionKey) { mutableStateOf(false) }
    var exportBitmap by remember(sessionKey) { mutableStateOf<Bitmap?>(null) }
    val scrollState = remember(sessionKey) { ScrollState(0) }
    val sessionCache = remember(sessionKey, value) { mutableMapOf<SessionCodeCacheKey, CodeRenderResult>() }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnPauseHideSecrets by rememberUpdatedState(onPauseHideSecrets)
    val latestCustomSave by rememberUpdatedState(onCustomSaveImage)
    val scope = rememberCoroutineScope()

    fun commitDismiss() {
        if (dismissed) return
        dismissed = true
        exportBitmap = null
        sessionCache.clear()
        latestOnDismiss()
    }

    // Dismiss immediately on vault lock; on ON_PAUSE hide revealed text without breaking
    // an in-progress system CreateDocument picker launched from Save.
    SecretLifecycleLockGuard(
        active = !dismissed,
        sessionKey = sessionKey,
        clearOnPause = false,
        onClear = ::commitDismiss,
    )
    SecretLifecycleLockGuard(
        active = !dismissed,
        sessionKey = sessionKey,
        clearOnPause = true,
        onClear = { latestOnPauseHideSecrets() },
    )

    DisposableEffect(sessionKey, sessionCache) {
        onDispose {
            exportBitmap = null
            sessionCache.clear()
        }
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val snapshot = exportBitmap
        exportBitmap = null
        if (uri != null && !dismissed) {
            scope.launch {
                saving = true
                try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(snapshot)
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use {
                            check(snapshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    }
                    saveFeedbackNonce += 1
                    Toast.makeText(context, R.string.common_account_saved, Toast.LENGTH_SHORT).show()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    saveError = true
                } finally {
                    saving = false
                }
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

    LaunchedEffect(selectedFormat) {
        saveFeedbackActive = false
        saveError = false
    }

    // Capture host locals before entering the separate Dialog window.
    val capturedDensity = LocalDensity.current
    val capturedLayoutDirection = LocalLayoutDirection.current
    val capturedConfiguration = LocalConfiguration.current
    val capturedResources = LocalResources.current
    val hostContainerSize = LocalWindowInfo.current.containerSize
    val hostSafeDrawing = WindowInsets.safeDrawing.asPaddingValues()

    val hostWidthDp = if (hostContainerSize.width > 0) {
        with(capturedDensity) { hostContainerSize.width.toDp() }
    } else {
        capturedConfiguration.screenWidthDp.dp
    }
    val hostHeightDp = if (hostContainerSize.height > 0) {
        with(capturedDensity) { hostContainerSize.height.toDp() }
    } else {
        capturedConfiguration.screenHeightDp.dp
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

    HighRefreshDuringMotion(
        active = motionEnabled && (scrimProgress.isRunning || entranceOffsetPx.isRunning || dragOffsetPx.isRunning),
        enabled = motionEnabled,
    )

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
            commitDismiss()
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
        onDismissRequest = ::commitDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = rememberOverlaySecurePolicy(),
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

        CompositionLocalProvider(
            LocalDensity provides capturedDensity,
            LocalLayoutDirection provides capturedLayoutDirection,
            LocalConfiguration provides capturedConfiguration,
            LocalResources provides capturedResources,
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrimBaseColor.copy(alpha = effectiveScrimAlpha))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::commitDismiss,
                        ),
                )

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
                        .testTag(sheetTestTag),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = sheetContainerColor,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(sheetNestedScroll),
                    ) {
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

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState)
                                .testTag("code_sheet_scroll")
                                .padding(
                                    start = horizontalPadding,
                                    end = horizontalPadding,
                                    bottom = bottomSafeDp + 20.dp,
                                ),
                        ) {
                            CodeSheetHeader(
                                title = title,
                                selectedFormat = selectedFormat,
                                onClose = ::commitDismiss,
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
                                value = value,
                                resolutionError = resolutionError,
                                selectedFormat = selectedFormat,
                                usableHeightDp = usableHeightDp,
                                narrowScreen = narrowScreen,
                                unavailableContainerColor = tonalPanelColor,
                                motionEnabled = motionEnabled,
                                qrErrorRes = qrErrorRes,
                                imageContentDescriptionOverride = imageContentDescriptionOverride,
                                barcodeHeightPxOverride = barcodeHeightPxOverride,
                                sessionCache = sessionCache,
                                onReadyForSaveChanged = { readyForSave = it },
                            )

                            if (extraContent != null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                extraContent(tonalPanelColor)
                            }

                            if (showSaveAction) {
                                Spacer(modifier = Modifier.height(14.dp))

                                val verifiedReady = readyForSave?.takeIf { it.format == selectedFormat }
                                val saveEnabled = verifiedReady != null && !saving && !dismissed

                                FilledTonalButton(
                                    onClick = {
                                        val snapshot = verifiedReady ?: return@FilledTonalButton
                                        if (snapshot.format != selectedFormat) return@FilledTonalButton
                                        saveError = false
                                        val custom = latestCustomSave
                                        if (custom != null) {
                                            saveFeedbackNonce += 1
                                            custom(snapshot.format, snapshot.bitmap)
                                        } else {
                                            exportBitmap = snapshot.bitmap
                                            exporter.launch(
                                                if (snapshot.format == FieldBarcodeFormat.QR_CODE) {
                                                    "Monica_QR.png"
                                                } else {
                                                    "Monica_Barcode.png"
                                                },
                                            )
                                        }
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
                                        .testTag("qr_content_save_image"),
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
                                        text = stringResource(R.string.save),
                                        style = MaterialTheme.typography.labelLarge,
                                        softWrap = true,
                                        maxLines = Int.MAX_VALUE,
                                        overflow = TextOverflow.Clip,
                                    )
                                }

                                if (saveError) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.content_block_save_error),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.error,
                                    )
                                }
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
    selectedFormat: FieldBarcodeFormat,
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
                    imageVector = if (selectedFormat == FieldBarcodeFormat.QR_CODE) {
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
                .testTag("code_sheet_close"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close),
                tint = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CodeFormatSwitcher(
    selectedFormat: FieldBarcodeFormat,
    onSelectFormat: (FieldBarcodeFormat) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldBarcodeFormat.entries.forEachIndexed { index, format ->
            val isSelected = selectedFormat == format
            val shapes = if (index == 0) {
                ButtonGroupDefaults.connectedLeadingButtonShapes()
            } else {
                ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { checked -> if (checked) onSelectFormat(format) },
                shapes = shapes,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 46.dp)
                    .semantics { selected = isSelected }
                    .testTag("qr_content_format_${format.name}"),
            ) {
                Icon(
                    imageVector = if (format == FieldBarcodeFormat.QR_CODE) {
                        Icons.Rounded.QrCode2
                    } else {
                        BarcodeVectorIcon
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(format.labelRes),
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
 * Single-driver animated stage for QR square <-> Code 128 strip <-> unavailable notice.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CodePreviewStage(
    sessionKey: Any,
    value: String?,
    resolutionError: String?,
    selectedFormat: FieldBarcodeFormat,
    usableHeightDp: Dp,
    narrowScreen: Boolean,
    unavailableContainerColor: Color,
    motionEnabled: Boolean,
    qrErrorRes: Int,
    imageContentDescriptionOverride: String?,
    barcodeHeightPxOverride: Int?,
    sessionCache: MutableMap<SessionCodeCacheKey, CodeRenderResult>,
    onReadyForSaveChanged: (CodeRenderResult.Ready?) -> Unit,
) {
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val paperPaddingDp = if (narrowScreen) 12.dp else 18.dp
    val innerQuietPadDp = 6.dp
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
        val barcodeBarsHeightPx = barcodeHeightPxOverride ?: with(density) { barcodeBarsHeightDp.roundToPx() }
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

        val instantResult: CodeRenderResult? = remember(sessionKey, cacheKey, value, resolutionError) {
            when {
                resolutionError != null -> CodeRenderResult.Unavailable(
                    format = selectedFormat,
                    reason = CodeUnavailableReason.ENCODE_FAILED,
                    customMessage = resolutionError,
                )
                value == null -> null
                selectedFormat == FieldBarcodeFormat.CODE_128 && !canEncodeAsCode128(value) ->
                    CodeRenderResult.Unavailable(
                        format = FieldBarcodeFormat.CODE_128,
                        reason = CodeUnavailableReason.UNSUPPORTED_CHARACTERS,
                    )
                else -> sessionCache[cacheKey]
            }
        }

        var encodedResult by remember(sessionKey, cacheKey, value, resolutionError) {
            mutableStateOf(instantResult)
        }
        var encoding by remember(sessionKey, cacheKey, value, resolutionError) {
            mutableStateOf(instantResult == null)
        }

        LaunchedEffect(sessionKey, cacheKey, value, resolutionError) {
            if (instantResult != null) {
                encodedResult = instantResult
                encoding = false
                return@LaunchedEffect
            }
            val currentValue = value
            if (currentValue == null) {
                encoding = true
                return@LaunchedEffect
            }
            encoding = true
            val result = try {
                withContext(Dispatchers.Default) {
                    encodeCodeSheetBitmap(
                        value = currentValue,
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
            if (selectedFormat == FieldBarcodeFormat.QR_CODE) qrPaperPx.toFloat() else stageWidthPx.toFloat()
        }
        val initialHeightPx = remember(sessionKey) {
            when {
                selectedFormat == FieldBarcodeFormat.QR_CODE -> qrPaperPx.toFloat()
                instantResult is CodeRenderResult.Unavailable -> unavailableMinHeightPx.toFloat()
                else -> barcodePaperHeightPx.toFloat()
            }
        }
        val initialWhiteProgress = remember(sessionKey) {
            if (instantResult is CodeRenderResult.Unavailable) 0f else 1f
        }

        var displayedResult by remember(sessionKey) { mutableStateOf(instantResult) }
        var hasEverShownResult by remember(sessionKey) { mutableStateOf(instantResult != null) }
        var showLoading by remember(sessionKey) { mutableStateOf(false) }
        var measuredUnavailableHeightPx by remember(sessionKey, density.fontScale, stageWidthPx) {
            mutableIntStateOf(unavailableMinHeightPx)
        }

        val stageWidthAnim = remember(sessionKey) { Animatable(initialWidthPx) }
        val stageHeightAnim = remember(sessionKey) { Animatable(initialHeightPx) }
        val paperToneAnim = remember(sessionKey) { Animatable(initialWhiteProgress) }
        val contentAlphaAnim = remember(sessionKey) { Animatable(if (instantResult != null) 1f else 0f) }

        HighRefreshDuringMotion(
            active = motionEnabled && (
                stageWidthAnim.isRunning ||
                    stageHeightAnim.isRunning ||
                    paperToneAnim.isRunning ||
                    contentAlphaAnim.isRunning
                ),
            enabled = motionEnabled,
        )

        fun targetWidthFor(result: CodeRenderResult): Float = when (result) {
            is CodeRenderResult.Ready -> when (result.format) {
                FieldBarcodeFormat.QR_CODE -> qrPaperPx.toFloat()
                FieldBarcodeFormat.CODE_128 -> stageWidthPx.toFloat()
            }
            is CodeRenderResult.Unavailable -> stageWidthPx.toFloat()
        }

        fun targetHeightFor(result: CodeRenderResult): Float = when (result) {
            is CodeRenderResult.Ready -> when (result.format) {
                FieldBarcodeFormat.QR_CODE -> qrPaperPx.toFloat()
                FieldBarcodeFormat.CODE_128 -> (result.bitmap.height + 2 * paperPaddingPx).toFloat()
            }
            is CodeRenderResult.Unavailable ->
                maxOf(unavailableMinHeightPx, measuredUnavailableHeightPx).toFloat()
        }

        val latestOnReadyForSave by rememberUpdatedState(onReadyForSaveChanged)

        // Strict active-format save gating: never enables save for stale format or mid-transition.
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
                // Mid-flight reversal back to the already-mounted format, or viewport resize.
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

            // Clean-swap transition between two distinct results (QR <-> Code 128 <-> Unavailable):
            if (contentAlphaAnim.value > 0.01f) {
                contentAlphaAnim.animateTo(
                    0f,
                    animationSpec = tween(STAGE_FADE_OUT_MS, easing = FastOutLinearInEasing),
                )
            } else {
                contentAlphaAnim.snapTo(0f)
            }

            displayedResult = target
            if (target is CodeRenderResult.Unavailable) {
                withFrameNanos { }
            }

            val targetW = targetWidthFor(target)
            val targetH = targetHeightFor(target)
            val targetTone = if (target is CodeRenderResult.Ready) 1f else 0f

            val widthJob = launch { stageWidthAnim.animateTo(targetW, geometrySpring) }
            val heightJob = launch { stageHeightAnim.animateTo(targetH, geometrySpring) }
            val toneJob = launch {
                paperToneAnim.animateTo(targetTone, tween(180, easing = LinearOutSlowInEasing))
            }
            widthJob.join()
            heightJob.join()
            toneJob.join()

            contentAlphaAnim.animateTo(
                1f,
                animationSpec = tween(STAGE_FADE_IN_MS, easing = LinearOutSlowInEasing),
            )
        }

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
        val showPlaceholder = showLoading || (
            motionEnabled && currentDisplayed !is CodeRenderResult.Unavailable &&
                contentAlphaAnim.value <= 0.005f
            )
        val settledReady = verifiedReadyForSave != null && !showPlaceholder
        val settledDescription = if (settledReady && currentDisplayed is CodeRenderResult.Ready) {
            imageContentDescriptionOverride ?: stringResource(currentDisplayed.format.labelRes)
        } else {
            null
        }
        val loadingDescription = stringResource(R.string.loading)
        val containerColor = lerp(
            start = unavailableContainerColor,
            stop = Color.White,
            fraction = paperToneAnim.value.coerceIn(0f, 1f),
        )

        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("qr_content_preview"),
            content = {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = containerColor,
                    modifier = Modifier.fillMaxSize(),
                ) {}

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = if (showPlaceholder) 1f else contentAlphaAnim.value.coerceIn(0f, 1f)
                    },
                ) {
                    when {
                        showPlaceholder -> {
                            val heightSpan = abs(qrPaperPx - barcodePaperHeightPx).coerceAtLeast(1)
                            val minH = minOf(qrPaperPx, barcodePaperHeightPx)
                            ContainedLoadingIndicator(
                                progress = {
                                    if (!motionEnabled) {
                                        0.5f
                                    } else {
                                        ((stageHeightAnim.value - minH) / heightSpan).coerceIn(0f, 1f)
                                    }
                                },
                                containerColor = colorScheme.primaryContainer,
                                indicatorColor = colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag("code_sheet_loading")
                                    .clearAndSetSemantics { contentDescription = loadingDescription },
                            )
                        }

                        currentDisplayed is CodeRenderResult.Ready -> {
                            val bmp = currentDisplayed.bitmap
                            val bmpWidthDp = with(density) { bmp.width.toDp() }
                            val bmpHeightDp = with(density) { bmp.height.toDp() }
                            // Rectangular white scan surface strictly inside the outer rounded corners
                            // preserves unbroken white quiet borders on all four edges and corners.
                            Box(
                                modifier = Modifier
                                    .background(Color.White)
                                    .then(
                                        if (settledDescription != null) {
                                            Modifier
                                                .semantics { contentDescription = settledDescription }
                                                .testTag("code_sheet_image")
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(innerQuietPadDp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.size(width = bmpWidthDp, height = bmpHeightDp),
                                    contentScale = ContentScale.None,
                                    filterQuality = FilterQuality.None,
                                )
                            }
                        }

                        currentDisplayed is CodeRenderResult.Unavailable -> {
                            UnavailableCodeNotice(
                                format = currentDisplayed.format,
                                reason = currentDisplayed.reason,
                                customMessage = currentDisplayed.customMessage,
                                qrErrorRes = qrErrorRes,
                            )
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
                    val fgX = (boxConstraints.maxWidth - foregroundPlaceable.width) / 2
                    val fgY = (animatedH - foregroundPlaceable.height) / 2
                    foregroundPlaceable.placeRelative(fgX, fgY)
                }
            }
        }
    }
}

@Composable
private fun UnavailableCodeNotice(
    format: FieldBarcodeFormat,
    reason: CodeUnavailableReason,
    customMessage: String?,
    qrErrorRes: Int,
) {
    val colorScheme = MaterialTheme.colorScheme
    val message = customMessage ?: stringResource(
        when {
            reason == CodeUnavailableReason.TOO_WIDE_FOR_SCREEN && format == FieldBarcodeFormat.CODE_128 ->
                R.string.field_barcode_linear_too_wide
            format == FieldBarcodeFormat.CODE_128 ->
                R.string.field_barcode_linear_failed
            else -> qrErrorRes
        },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("qr_content_error"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
        )
    }
}

/**
 * Google Material Symbols Rounded `barcode`, Apache-2.0.
 * Exact official geometry normalized from a 960-unit viewport to 24dp.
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
