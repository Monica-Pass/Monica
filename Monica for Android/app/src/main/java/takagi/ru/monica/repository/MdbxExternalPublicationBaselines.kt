package takagi.ru.monica.repository

import uniffi.mdbx_ffi.MdbxIncrementalSyncCheckpoint

/** Bounded, non-secret optimization hints; recovery never depends on this process cache. */
internal object MdbxExternalPublicationBaselines {
    data class Snapshot(val batchId: String, val lineage: String, val included: StreamFingerprint?)

    private data class Baseline(val vaultId: String, val commits: String, val deltas: String,
        val fingerprint: StreamFingerprint?, val lineage: String = java.util.UUID.randomUUID().toString(),
        val snapshot: Snapshot? = null)
    private val values = LinkedHashMap<String, Baseline>(32, 0.75f, true)

    @Synchronized fun matching(source: String, vaultId: String, beforeMutation: MdbxIncrementalSyncCheckpoint?): StreamFingerprint? {
        val value = values[source] ?: return null
        return value.fingerprint.takeIf { value.vaultId == vaultId && beforeMutation != null &&
            value.commits == beforeMutation.commitInventory && value.deltas == beforeMutation.deltaInventory }
    }

    @Synchronized fun verified(source: String, vaultId: String, checkpoint: MdbxIncrementalSyncCheckpoint, fingerprint: StreamFingerprint) {
        values[source] = Baseline(vaultId, checkpoint.commitInventory, checkpoint.deltaInventory,
            fingerprint.copy(digest = fingerprint.digest.clone()))
        while (values.size > 32) values.remove(values.keys.first())
    }

    /** Authorized reads append audit deltas; they cannot remove the already included state. */
    @Synchronized fun observedRead(source: String, vaultId: String,
        before: MdbxIncrementalSyncCheckpoint, after: MdbxIncrementalSyncCheckpoint) {
        val value = values[source] ?: return
        if (value.vaultId == vaultId && value.commits == before.commitInventory &&
            value.deltas == before.deltaInventory && before.commitInventory == after.commitInventory)
            values[source] = value.copy(deltas = after.deltaInventory)
    }

    /** A guarded editor transaction appends history; it retains the previously included publication. */
    @Synchronized fun observedLocalCommit(source: String, vaultId: String,
        before: MdbxIncrementalSyncCheckpoint?, after: MdbxIncrementalSyncCheckpoint) {
        val value = values[source] ?: return
        if (value.vaultId == vaultId && before != null && value.commits == before.commitInventory && value.deltas == before.deltaInventory)
            values[source] = value.copy(commits = after.commitInventory, deltas = after.deltaInventory)
        else values.remove(source)
    }

    @Synchronized fun invalidate(source: String) { values.remove(source) }

    // A cold snapshot can have no prior document proof. Still track guarded local
    // appends so reconciliation can apply its delta without replaying all history.
    @Synchronized fun trackSnapshot(source: String, vaultId: String, checkpoint: MdbxIncrementalSyncCheckpoint,
        batchId: String, included: StreamFingerprint?): String {
        val value = if (lineage(source, vaultId, checkpoint) != null) checkNotNull(values[source])
            else Baseline(vaultId, checkpoint.commitInventory, checkpoint.deltaInventory, null)
        values[source] = value.copy(snapshot = Snapshot(batchId, value.lineage, included))
        while (values.size > 32) values.remove(values.keys.first())
        return value.lineage
    }

    // A later editor commit can advance the live checkpoint. Only reuse the proof captured
    // for this exact immutable batch, never the current working copy's document fingerprint.
    @Synchronized fun preparedSnapshot(source: String, vaultId: String, batchId: String): Snapshot? =
        values[source]?.takeIf { it.vaultId == vaultId }?.snapshot?.takeIf { it.batchId == batchId }

    @Synchronized fun lineage(source: String, vaultId: String, checkpoint: MdbxIncrementalSyncCheckpoint): String? =
        values[source]?.takeIf { it.vaultId == vaultId && it.commits == checkpoint.commitInventory &&
            it.deltas == checkpoint.deltaInventory }?.lineage
}
