package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.*
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.export.BitwardenJsonExportPermit
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.AuthenticatorExportResult
import takagi.ru.monica.transfer.exportAuthenticators
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun AuthenticatorExportAction(source: ImportDestination, option: ExportOption, enabled: Boolean) {
    val context = LocalContext.current
    val strings = rememberScreenStrings()
    val owner = LocalLifecycleOwner.current
    val security = remember { SecurityManager(context) }
    val scope = rememberCoroutineScope()
    val qr = option == ExportOption.GOOGLE_OTP_QR
    val lock by SessionManager.lockGeneration.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    var verifying by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var result by remember { mutableStateOf<AuthenticatorExportResult?>(null) }
    var work by remember { mutableStateOf<Job?>(null) }
    val alive = remember { AtomicBoolean(false) }
    fun dismiss() {
        work?.cancel()
        work = null
        picked = null
        verifying = false
        busy = false
        result = null
    }
    DisposableEffect(owner, lock, unlocked, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) alive.set(true)
            if (event == Lifecycle.Event.ON_PAUSE) {
                alive.set(false)
                dismiss()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { alive.set(false); dismiss(); owner.lifecycle.removeObserver(observer) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri?.scheme == "content" && enabled && SessionManager.isUnlocked.value) {
            picked = uri
            verifying = true
        }
    }
    Button(
        onClick = {
            if (qr) verifying = true else runCatching {
                picker.launch(exportDocumentSpec(option).fileName)
            }.onFailure { Toast.makeText(context, strings.get(R.string.export_data_error), Toast.LENGTH_LONG).show() }
        },
        enabled = enabled && !busy && unlocked,
        modifier = Modifier.testTag("database_export_start").fillMaxWidth().heightIn(min = 56.dp),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp))
        else Icon(if (qr) Icons.Default.QrCode else Icons.Default.Upload, null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (qr) R.string.start_export else R.string.transfer_choose_location))
    }
    fun current() = enabled && alive.get() && SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == lock
    if (verifying && unlocked) SecondaryPasswordVerificationDialog(
        manager = security,
        title = stringResource(R.string.export_data),
        icon = Icons.Default.Upload,
        message = stringResource(R.string.otp_export_warning),
        confirmText = stringResource(R.string.start_export),
        requirePassword = security.isMasterPasswordSet(),
        isRequestCurrent = { verifying && current() },
        onDismiss = ::dismiss,
        onSuccess = { generation ->
            if (verifying && current() && security.isDataReadCurrent(generation)) {
                val uri = if (qr) null else requireNotNull(picked)
                verifying = false
                busy = true
                work = scope.launch(Dispatchers.Main.immediate) {
                    var permit: BitwardenJsonExportPermit? = null
                    try {
                        val granted = BitwardenJsonExportPermit.grant(context, source, lock)
                        permit = granted
                        val exported = exportAuthenticators(context.applicationContext, source, uri, granted) {
                            current() && security.isDataReadCurrent(generation)
                        }
                        if (!current() || !security.isDataReadCurrent(generation)) return@launch
                        busy = false
                        if (exported.pages.isEmpty()) {
                            val status = if (exported.count == 0) R.string.no_authenticators_title else R.string.export_data_success
                            Toast.makeText(context, strings.get(status) + "\n" +
                                strings.get(R.string.otp_export_count, exported.count, exported.skipped), Toast.LENGTH_LONG).show()
                        } else {
                            result = exported
                            while (current() && security.isDataReadCurrent(generation) && granted.isCurrent(context, source)) delay(500)
                            result = null
                        }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) {
                        result = null
                        if (current()) Toast.makeText(context, strings.get(R.string.export_data_error), Toast.LENGTH_LONG).show()
                    } finally {
                        permit?.clear()
                        if (isActive) { picked = null; busy = false }
                    }
                }
            }
        },
    )
    if (unlocked) result?.let { GoogleMigrationPages(it, ::dismiss) }
}

@Composable
internal fun GoogleMigrationPages(result: AuthenticatorExportResult, close: () -> Unit) {
    var index by remember(result) { mutableIntStateOf(0) }
    val page = result.pages[index]
    val image by key(page) { rememberQrBitmap(page) }
    AlertDialog(
        onDismissRequest = close,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(stringResource(R.string.google_otp_qr)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.otp_export_count, result.count, result.skipped))
                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                    val bitmap = image
                    if (bitmap == null) CircularProgressIndicator()
                    else Image(bitmap.asImageBitmap(), stringResource(R.string.google_otp_qr),
                        Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconButton(onClick = { if (index > 0) index-- }, enabled = index > 0) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.previous))
                    }
                    Text("${index + 1} / ${result.pages.size}")
                    IconButton(onClick = { if (index < result.pages.lastIndex) index++ }, enabled = index < result.pages.lastIndex) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.next))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun rememberQrBitmap(page: String) = produceState<Bitmap?>(null) {
        value = withContext(Dispatchers.Default) {
            val matrix = QRCodeWriter().encode(page, BarcodeFormat.QR_CODE, 960, 960,
                mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
            val pixels = IntArray(matrix.width * matrix.height) {
                if (matrix[it % matrix.width, it / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
            Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.RGB_565)
        }
}
