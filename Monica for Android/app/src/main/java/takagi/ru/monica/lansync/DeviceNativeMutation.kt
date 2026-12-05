package takagi.ru.monica.lansync

import takagi.ru.monica.repository.commitNativeOperation
import takagi.ru.monica.repository.mdbxExternalWriteLimits
import uniffi.mdbx_ffi.*
import java.util.UUID

/** One bounded native commit. Identity is stable when a durable intent is replayed. */
internal class DeviceNativeMutation(
    private val vault: MdbxVault,
    val operationId: String = UUID.randomUUID().toString(),
    val revision: MdbxVaultRevision = vault.getVaultRevision(),
    private val commit: ((String, List<MdbxWriteCommand>, List<MdbxAttachmentBatchCommand>) -> Unit)? = null,
) {
    private var entered = false
    fun id(slot: String): String = UUID.nameUUIDFromBytes("device-sync:$operationId:$slot".toByteArray()).toString()
    fun execute(kind: String, commands: List<MdbxWriteCommand>, attachments: List<MdbxAttachmentBatchCommand>) {
        if (commands.isEmpty() && attachments.isEmpty()) return
        check(!entered) { "A device sync intent must have only one native commit" }
        entered = true
        if (commit != null) commit.invoke(kind, commands, attachments)
        else vault.commitNativeOperation(revision, kind, commands, attachments, operationId,
            mdbxExternalWriteLimits(), externalContent = true)
    }
}
