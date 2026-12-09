package takagi.ru.monica.ui.screens

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.camera.view.PreviewView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.withResumed
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionState
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.zxing.BarcodeFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.ui.scanner.DecodedBarcode
import takagi.ru.monica.ui.scanner.QrCameraScanSession
import takagi.ru.monica.ui.scanner.QrScanRestartReason
import takagi.ru.monica.ui.scanner.QrScannerDiagnostics
import takagi.ru.monica.ui.scanner.QrScannerGalleryActionButton
import takagi.ru.monica.ui.scanner.QrScannerOverlay
import takagi.ru.monica.ui.scanner.QrScannerPermissionView
import takagi.ru.monica.ui.scanner.QrScannerViewfinderFrame
import takagi.ru.monica.ui.scanner.ZxingBarcodeDecoder
import takagi.ru.monica.ui.scanner.selectScanCandidates
import java.util.concurrent.atomic.AtomicBoolean

private val DEFAULT_SCANNER_FORMATS = listOf(
    BarcodeFormat.QR_CODE,
    BarcodeFormat.CODE_128,
    BarcodeFormat.CODE_39,
    BarcodeFormat.CODE_93,
    BarcodeFormat.EAN_13,
    BarcodeFormat.EAN_8,
    BarcodeFormat.UPC_A,
    BarcodeFormat.UPC_E,
    BarcodeFormat.ITF,
    BarcodeFormat.CODABAR,
    BarcodeFormat.DATA_MATRIX,
    BarcodeFormat.AZTEC,
    BarcodeFormat.PDF_417
)

/**
 * QR码扫描屏幕
 * 用于扫描TOTP密钥的QR码
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun QrScannerScreen(
    onQrCodeScanned: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    allowedFormats: Collection<BarcodeFormat> = DEFAULT_SCANNER_FORMATS,
    resultValidator: (String) -> Boolean = { true },
    invalidResultMessage: String? = null,
    diagnosticLabel: String? = null,
    onDiagnostic: ((String) -> Unit)? = null,
    preserveWhitespace: Boolean = false,
    requireSingleResult: Boolean = false,
    onBarcodeScanned: ((String, BarcodeFormat) -> Unit)? = null,
    bottomContent: @Composable (launchGallery: () -> Unit) -> Unit = { launchGallery ->
        DefaultQrScannerBottomContent(launchGallery = launchGallery)
    }
) {
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)
    
    // 添加权限状态监听，在页面显示时自动检查权限
    LaunchedEffect(Unit) {
        if (!cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }
    
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        when {
            cameraPermissionState.status.isGranted -> {
                QrCodeScanner(
                    onQrCodeScanned = onQrCodeScanned,
                    onNavigateBack = onNavigateBack,
                    title = title ?: stringResource(R.string.scan_qr_code_title),
                    subtitle = subtitle ?: stringResource(R.string.qr_align_hint),
                    allowedFormats = allowedFormats,
                    resultValidator = resultValidator,
                    invalidResultMessage = invalidResultMessage,
                    diagnosticLabel = diagnosticLabel,
                    onDiagnostic = onDiagnostic,
                    preserveWhitespace = preserveWhitespace,
                    requireSingleResult = requireSingleResult,
                    onBarcodeScanned = onBarcodeScanned,
                    bottomContent = bottomContent
                )
            }
            else -> {
                CameraPermissionRequest(
                    permissionState = cameraPermissionState,
                    onNavigateBack = onNavigateBack
                )
            }
        }
    }
}

/**
 * 请求相机权限界面
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun CameraPermissionRequest(
    permissionState: PermissionState,
    onNavigateBack: () -> Unit
) {
    QrScannerPermissionView(
        onRequestPermission = { permissionState.launchPermissionRequest() },
        onNavigateBack = onNavigateBack
    )
}

@Composable
private fun QrCodeScanner(
    onQrCodeScanned: (String) -> Unit,
    onNavigateBack: () -> Unit,
    title: String,
    subtitle: String,
    allowedFormats: Collection<BarcodeFormat>,
    resultValidator: (String) -> Boolean,
    invalidResultMessage: String?,
    diagnosticLabel: String?,
    onDiagnostic: ((String) -> Unit)?,
    preserveWhitespace: Boolean,
    requireSingleResult: Boolean,
    onBarcodeScanned: ((String, BarcodeFormat) -> Unit)?,
    bottomContent: @Composable (launchGallery: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val lifecycleOwner = LocalLifecycleOwner.current
    val galleryDecoder = remember(allowedFormats, preserveWhitespace) {
        ZxingBarcodeDecoder(allowedFormats, preserveWhitespace)
    }
    val scope = rememberCoroutineScope()
    val scanConsumed = remember { AtomicBoolean(false) }
    val diagnostics = remember(diagnosticLabel, onDiagnostic) {
        if (diagnosticLabel != null && onDiagnostic != null) {
            QrScannerDiagnostics(diagnosticLabel, onDiagnostic)
        } else {
            null
        }
    }
    val currentValidator = rememberUpdatedState(resultValidator)
    val currentRequireSingleResult = rememberUpdatedState(requireSingleResult)
    var galleryJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) galleryJob?.cancel()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            galleryJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val currentOnQrCodeScanned = rememberUpdatedState(onQrCodeScanned)
    val currentOnBarcodeScanned = rememberUpdatedState(onBarcodeScanned)
    val currentInvalidResultMessage = rememberUpdatedState(invalidResultMessage)
    var scanGeneration by remember { mutableIntStateOf(0) }
    var pendingRestartReason by remember { mutableStateOf<QrScanRestartReason?>(null) }
    // AndroidView keeps its factory result. Recovery must rebind the visible view,
    // rather than create a new PreviewView that never gets attached to the window.
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    // A navigation destination already animates the complete screen.
    val usesScreenTransition = takagi.ru.monica.ui.LocalAnimatedVisibilityScope.current != null
    var showOverlay by remember { mutableStateOf(usesScreenTransition) }
    var invalidCandidateSeen by remember { mutableStateOf(false) }
    var multipleCandidatesSeen by remember { mutableStateOf(false) }

    val acceptResult: (DecodedBarcode?) -> Boolean = acceptResult@{ raw ->
        val value = raw?.text?.let { if (preserveWhitespace) it else it.trim() }
            ?.takeIf { it.isNotBlank() } ?: return@acceptResult false
        if (!currentValidator.value(value) || !scanConsumed.compareAndSet(false, true)) {
            return@acceptResult false
        }
        try {
            val detailed = currentOnBarcodeScanned.value
            if (detailed != null) detailed(value, raw.format) else currentOnQrCodeScanned.value(value)
            diagnostics?.logResultAccepted()
            true
        } catch (error: Exception) {
            scanConsumed.set(false)
            diagnostics?.logResultDeliveryFailed(error)
            false
        }
    }

    val cameraSession = remember(
        context,
        lifecycleOwner,
        previewView,
        allowedFormats,
        preserveWhitespace,
        scanGeneration,
        requireSingleResult,
        diagnostics
    ) {
        QrCameraScanSession(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            allowedFormats = allowedFormats,
            preserveWhitespace = preserveWhitespace,
            generation = scanGeneration,
            confirmBothPolarities = requireSingleResult,
            diagnostics = diagnostics,
            onCandidates = { _, _, _ -> false },
            onDecodedCandidates = { candidates, _, _ ->
                val selection = selectScanCandidates(candidates, currentRequireSingleResult.value, currentValidator.value)
                val value = selection.singleOrNull()
                if (candidates.isNotEmpty()) {
                    multipleCandidatesSeen = selection.size > 1
                    invalidCandidateSeen = selection.isEmpty()
                }
                // The camera session dispatches validation and acceptance together
                // on the main thread, after releasing the frame and checking liveness.
                value != null && acceptResult(value)
            },
            onRestartRequested = { reason ->
                if (!scanConsumed.get() && pendingRestartReason == null) {
                    pendingRestartReason = reason
                }
            }
        )
    }
    val currentCameraSession = rememberUpdatedState(cameraSession)

    // 图片选择器 - 使用 GetContent 以兼容所有设备
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            diagnostics?.logGalleryStart()
            galleryJob?.cancel()
            galleryJob = scope.launch {
                processImageWithZxing(
                    context = context,
                    uri = uri,
                    decoder = galleryDecoder,
                    diagnostics = diagnostics,
                    resultValidator = currentValidator.value,
                    requireSingleResult = currentRequireSingleResult.value,
                    beforeDelivery = { lifecycleOwner.lifecycle.withResumed { } },
                    onResult = { acceptResult(it) },
                    onMultiple = {
                        multipleCandidatesSeen = true
                        invalidCandidateSeen = false
                        Toast.makeText(context, screenStrings.get(R.string.qr_multiple_codes), Toast.LENGTH_SHORT).show()
                    },
                    onInvalid = {
                        multipleCandidatesSeen = false
                        invalidCandidateSeen = true
                        Toast.makeText(
                            context,
                            currentInvalidResultMessage.value ?: screenStrings.get(R.string.qr_not_found),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onNotFound = {
                        multipleCandidatesSeen = false
                        invalidCandidateSeen = false
                        Toast.makeText(context, screenStrings.get(R.string.qr_not_found), Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    DisposableEffect(cameraSession) {
        cameraSession.start()
        onDispose { cameraSession.close() }
    }

    LaunchedEffect(cameraSession, scanConsumed) {
        while (!scanConsumed.get()) {
            delay(QR_SCAN_HEALTH_TICK_MS)
            cameraSession.tick()
        }
    }

    LaunchedEffect(pendingRestartReason) {
        pendingRestartReason ?: return@LaunchedEffect
        delay(QR_SCAN_SESSION_RESTART_DELAY_MS)
        scanGeneration += 1
        pendingRestartReason = null
    }

    LaunchedEffect(diagnostics) {
        val activeDiagnostics = diagnostics ?: return@LaunchedEffect
        activeDiagnostics.logScannerStarted(
            requestedFormats = allowedFormats.size
        )
        while (!scanConsumed.get()) {
            delay(QR_SCAN_DIAG_HEARTBEAT_MS)
            activeDiagnostics.logHeartbeat(currentCameraSession.value.isProcessingFrame())
        }
    }

    LaunchedEffect(Unit) {
        showOverlay = true
    }
    
    val warningMessage = when {
        multipleCandidatesSeen -> stringResource(R.string.qr_multiple_codes)
        invalidCandidateSeen && invalidResultMessage != null -> invalidResultMessage
        else -> null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        QrScannerOverlay(
            title = title,
            subtitle = subtitle,
            warningMessage = warningMessage,
            showOverlay = showOverlay,
            onNavigateBack = onNavigateBack,
            bottomContent = {
                bottomContent { photoPickerLauncher.launch("image/*") }
            }
        )
    }
}

@Composable
private fun DefaultQrScannerBottomContent(
    launchGallery: () -> Unit
) {
    QrScannerGalleryActionButton(
        text = stringResource(R.string.qr_pick_from_gallery),
        onClick = launchGallery,
        modifier = Modifier.widthIn(min = 196.dp, max = 280.dp)
    )
}

@Composable
internal fun ScannerFrame(
    modifier: Modifier = Modifier
) {
    QrScannerViewfinderFrame(modifier = modifier)
}

internal suspend fun processImageWithZxing(
    context: Context,
    uri: Uri,
    decoder: ZxingBarcodeDecoder,
    diagnostics: QrScannerDiagnostics?,
    resultValidator: (String) -> Boolean,
    requireSingleResult: Boolean = false,
    beforeDelivery: suspend () -> Unit = {},
    onMultiple: () -> Unit = {},
    onResult: (DecodedBarcode) -> Unit,
    onInvalid: () -> Unit,
    onNotFound: () -> Unit
) {
    val startedAt = SystemClock.elapsedRealtime()
    val bitmap = withContext(Dispatchers.IO) { loadDownsampledBitmap(context, uri) }
    if (bitmap == null) {
        diagnostics?.logGalleryDecodeFailed(IllegalStateException("bitmap_decode_failed"))
        onNotFound()
        return
    }

    val candidates = try {
        withContext(Dispatchers.Default) { decoder.decodeBitmapBarcodes(bitmap) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        diagnostics?.logGalleryScanFailed(error)
        onNotFound()
        return
    } finally {
        bitmap.recycle()
    }

    beforeDelivery()
    val selected = selectScanCandidates(candidates, requireSingleResult, resultValidator)
    diagnostics?.logGalleryResult(
        durationMs = SystemClock.elapsedRealtime() - startedAt,
        barcodeCount = candidates.size,
        candidateCount = selected.size,
        matched = selected.size == 1,
        invalid = candidates.isNotEmpty() && selected.isEmpty()
    )
    when {
        selected.size > 1 -> onMultiple()
        selected.size == 1 -> onResult(selected.single())
        candidates.isEmpty() -> onNotFound()
        else -> onInvalid()
    }
}

private fun loadDownsampledBitmap(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > GALLERY_MAX_DIMENSION) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }.getOrNull()
}

private const val QR_SCAN_DIAG_HEARTBEAT_MS = 30_000L
private const val QR_SCAN_HEALTH_TICK_MS = 500L
private const val QR_SCAN_SESSION_RESTART_DELAY_MS = 450L
private const val GALLERY_MAX_DIMENSION = 2048
