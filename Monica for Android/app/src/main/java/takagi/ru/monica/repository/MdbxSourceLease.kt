package takagi.ru.monica.repository

import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.LocalMdbxDatabaseDao
import uniffi.mdbx_ffi.MdbxVault
import kotlin.coroutines.CoroutineContext

/** Bound to the borrowed connection, not merely the next cache lookup. All checks run on IO. */
internal class MdbxSourceLease(
    private val source: LocalMdbxDatabase,
    private val dao: LocalMdbxDatabaseDao,
    private val vault: MdbxVault,
    private val request: CoroutineContext,
) {
    private val fingerprint = MdbxOperationJournal.source(source)
    private val vaultId = vault.info().vaultId
    fun verifySource() {
        val current = checkNotNull(dao.getDatabaseByIdForNativeCheck(source.id)) { "MDBX source removed; recovery retained" }
        check(MdbxOperationJournal.source(current) == fingerprint) { "MDBX source changed; recovery retained" }
        check(vault.info().vaultId == vaultId) { "MDBX vault identity changed; recovery retained" }
    }
    fun beforeWrite() { request.ensureActive(); MdbxUserWriteIntent.beforeWrite(); verifySource() }
    fun verifyPending(pending: MdbxOperationJournal.Pending) {
        verifySource()
        check(pending.source == fingerprint && pending.vaultId == vaultId) { "MDBX recovery belongs to another source" }
    }
    fun verifyUnentered(pending: MdbxOperationJournal.Pending) {
        verifyPending(pending)
        check(!pending.nativeStarted && vault.getOperationReceipt(pending.operationId) == null) {
            "MDBX recovery entry requires receipt reconciliation"
        }
    }
    fun context() = current.asContextElement(this)
    companion object {
        private val current = ThreadLocal<MdbxSourceLease?>()
        fun active(): MdbxSourceLease? = current.get()
    }
}
