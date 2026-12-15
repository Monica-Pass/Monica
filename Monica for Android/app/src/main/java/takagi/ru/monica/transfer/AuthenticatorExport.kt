package takagi.ru.monica.transfer

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import takagi.ru.monica.bitwarden.export.BitwardenJsonExportPermit
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.util.AuthenticatorTransfer
import takagi.ru.monica.util.TotpDataResolver

internal class AuthenticatorExportResult(val pages: List<String>, val count: Int, val skipped: Int)

internal suspend fun exportAuthenticators(
    context: Context, source: ImportDestination, output: Uri?, permit: BitwardenJsonExportPermit,
    active: () -> Boolean,
): AuthenticatorExportResult = withContext(Dispatchers.IO) {
    suspend fun checkSession() {
        currentCoroutineContext().ensureActive()
        check(active() && permit.isCurrent(context, source))
    }
    check(permit.consume(context, source))
    checkSession()
    val snapshot = DatabaseExportSnapshotLoader(context).load(source, BackupPreferences(includeImages = false))
    val security = SecurityManager(context)
    val entries = mutableListOf<TotpData>()
    for (item in snapshot.secureItems) {
        if (item.isDeleted || item.itemType != ItemType.TOTP) continue
        checkSession()
        entries += requireNotNull(TotpDataResolver.parseStoredItemData(item.itemData, item.title,
            decryptIfNeeded = security::decryptDataIfMonicaCiphertext))
    }
    val bound = entries.mapNotNull { item -> item.boundPasswordId?.let { it to item.secret.trimEnd('=') } }.toSet()
    for (password in snapshot.passwords) {
        if (password.isDeleted || password.authenticatorKey.isBlank()) continue
        checkSession()
        val value = security.decryptDataIfMonicaCiphertext(password.authenticatorKey)
        val item = requireNotNull(TotpDataResolver.fromAuthenticatorKey(value, password.title, password.username))
        if ((password.id to item.secret.trimEnd('=')) !in bound) entries += item
    }
    val supported = entries.filter {
        if (output == null) AuthenticatorTransfer.supportsGoogle(it) else it.otpType == OtpType.TOTP
    }
    checkSession()
    val skipped = entries.size - supported.size
    if (supported.isEmpty()) return@withContext AuthenticatorExportResult(emptyList(), 0, skipped)
    if (output == null) {
        val pages = AuthenticatorTransfer.googlePages(supported)
        checkSession()
        return@withContext AuthenticatorExportResult(pages, supported.size, skipped)
    }
    require(output.scheme == "content")
    val bytes = AuthenticatorTransfer.csv(supported).toByteArray()
    var started = false
    try {
        checkSession()
        requireNotNull(context.contentResolver.openOutputStream(output, "wt")).use { stream ->
            started = true
            for (offset in bytes.indices step 16384) {
                checkSession()
                stream.write(bytes, offset, minOf(bytes.size - offset, 16384))
            }
            stream.flush()
            checkSession()
        }
    } catch (error: Throwable) {
        if (started) withContext(NonCancellable) {
            runCatching { context.contentResolver.openOutputStream(output, "wt")?.close() }
        }
        throw error
    } finally { bytes.fill(0) }
    AuthenticatorExportResult(emptyList(), supported.size, skipped)
}
