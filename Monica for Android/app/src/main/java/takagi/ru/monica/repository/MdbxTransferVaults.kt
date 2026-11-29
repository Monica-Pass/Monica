package takagi.ru.monica.repository

import takagi.ru.monica.data.LocalMdbxDatabase
import uniffi.mdbx_ffi.MdbxVault

/** All two-vault operations acquire writer leases in database-id order, across both directions. */
internal suspend fun <T> Mdbx2VaultSessionExecutor.withTransferVaults(
    sourceId: Long, targetId: Long,
    block: suspend (LocalMdbxDatabase, MdbxVault, MdbxSourceLease, LocalMdbxDatabase, MdbxVault, MdbxSourceLease) -> T,
): T {
    require(sourceId != targetId)
    return if (sourceId < targetId) withMutatingVault(sourceId) { source, vault ->
        val sourceLease = checkNotNull(MdbxSourceLease.active())
        withNativeReadVault(targetId) { target, destination ->
            block(source, vault, sourceLease, target, destination, checkNotNull(MdbxSourceLease.active()))
        }
    } else withNativeReadVault(targetId) { target, destination ->
        val targetLease = checkNotNull(MdbxSourceLease.active())
        withMutatingVault(sourceId) { source, vault ->
            block(source, vault, checkNotNull(MdbxSourceLease.active()), target, destination, targetLease)
        }
    }
}
