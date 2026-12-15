package takagi.ru.monica.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.google.zxing.BarcodeFormat
import takagi.ru.monica.R
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.credentialexchange.ImportDestinationKind
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.TotpMigrationReviewDialog
import takagi.ru.monica.util.GoogleMigrationBatch
import takagi.ru.monica.util.TotpParseResult
import takagi.ru.monica.viewmodel.TotpViewModel

@Composable
internal fun GoogleAuthenticatorImport(destination: ImportDestination, model: TotpViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val strings = rememberScreenStrings()
    val lock by SessionManager.lockGeneration.collectAsState()
    val initial = remember { lock }
    val unlocked by SessionManager.isUnlocked.collectAsState()
    if (!unlocked || initial != lock) {
        LaunchedEffect(Unit) { close() }
        return
    }
    val targets = remember(destination) {
        listOf(when (destination.kind) {
            ImportDestinationKind.LOCAL -> StorageTarget.MonicaLocal(null)
            ImportDestinationKind.MDBX -> StorageTarget.Mdbx(destination.databaseId)
            ImportDestinationKind.KEEPASS -> StorageTarget.KeePass(destination.databaseId, null)
            ImportDestinationKind.BITWARDEN -> StorageTarget.Bitwarden(destination.databaseId, null)
        })
    }
    val batch = remember { GoogleMigrationBatch() }
    var lastScan by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var review by remember { mutableStateOf<List<TotpParseResult>?>(null) }
    var saving by remember { mutableStateOf(false) }
    BackHandler { if (!saving) close() }
    val items = review
    if (items == null) key(attempt) {
        val scan = attempt
        QrScannerScreen(
            onNavigateBack = close,
            subtitle = if (batch.received == 0) stringResource(R.string.google_otp_scan)
                else stringResource(R.string.google_otp_scan) + " · ${batch.received}/${batch.size}",
            allowedFormats = listOf(BarcodeFormat.QR_CODE),
            requireSingleResult = true,
            resultValidator = { it != lastScan && it.startsWith("otpauth-migration://offline?", ignoreCase = true) },
            invalidResultMessage = if (batch.received == 0) stringResource(R.string.qr_invalid_authenticator)
                else stringResource(R.string.google_otp_scan) + " · ${batch.received}/${batch.size}",
            onQrCodeScanned = { value ->
                if (scan == attempt && review == null && initial == SessionManager.lockGeneration.value) {
                    lastScan = value
                    try {
                        review = batch.accept(value)
                    } catch (_: Exception) {
                        Toast.makeText(context, strings.get(R.string.qr_invalid_authenticator), Toast.LENGTH_SHORT).show()
                    }
                    attempt++
                }
            },
        )
    } else TotpMigrationReviewDialog(
        items = items,
        existingTitleFor = { model.findTotpByData(it, targets)?.title },
        isSaving = saving,
        onDismiss = { if (!saving) close() },
        onImport = { selected ->
            if (!saving && SessionManager.isUnlocked.value && initial == SessionManager.lockGeneration.value) {
                saving = true
                model.saveTotpMigrationBatch(items = selected, targets = targets, onComplete = { result ->
                    saving = false
                    if (initial == SessionManager.lockGeneration.value) {
                        Toast.makeText(context, strings.get(R.string.qr_authenticator_migration_result,
                            result.importedCount, result.duplicateCount, result.failedCount), Toast.LENGTH_LONG).show()
                        close()
                    }
                })
            }
        },
    )
}
