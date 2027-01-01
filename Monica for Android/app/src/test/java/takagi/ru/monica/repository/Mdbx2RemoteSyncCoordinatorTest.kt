package takagi.ru.monica.repository

import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.VaultSyncReporter
import takagi.ru.monica.sync.VaultSyncStep
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.MdbxSyncCheckpointState
import takagi.ru.monica.data.MdbxSyncResumeState
import takagi.ru.monica.data.MdbxSyncStateDao
import takagi.ru.monica.data.MdbxSyncStateEntity
import takagi.ru.monica.data.MdbxSyncStateStore
import takagi.ru.monica.utils.MdbxDirectoryReader
import takagi.ru.monica.utils.MdbxRemoteObject
import takagi.ru.monica.utils.MdbxRemoteSyncPaths
import takagi.ru.monica.utils.MdbxRemoteTransport
import takagi.ru.monica.utils.MdbxRemoteWriteMode

class Mdbx2RemoteSyncCoordinatorTest {

    @Test
    fun busyVaultDefersOnlyNewReadDeltasAndNeverAcknowledgesThemEarly() = runBlocking {
        val root = tempDirectory("mdbx2-audit-during-upload")
        try {
            val memory = MemoryTransport()
            val engine = FakeEngine("vault-a", "device-a")
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val remote = "vaults/main.mdbx"
            sync.publishBootstrap(1, remote, memory)
            var duringUpload: () -> Unit = engine::recordReadAudit
            val busy = object : MdbxRemoteTransport by memory {
                override val deferConcurrentReadDeltas = true
                override suspend fun writeFrom(
                    path: String, source: File, mode: MdbxRemoteWriteMode, expectedVersion: String?,
                ): MdbxRemoteObject {
                    val result = memory.writeFrom(path, source, mode, expectedVersion)
                    if (path.endsWith(".mdbxsync")) duringUpload()
                    return result
                }
            }
            engine.advance("c1")
            val beforeRead = engine.checkpoint()
            val first = sync.synchronize(1, remote, busy)
            assertEquals(1, first.uploadedSegments)
            assertEquals(beforeRead, first.publishedCheckpoint)
            assertEquals(beforeRead, MdbxSyncStateStore(dao).read(1).exportCheckpoint)
            assertTrue(beforeRead != engine.checkpoint())
            duringUpload = {}
            val next = coordinator(root, engine, dao).synchronize(1, remote, busy)
            assertEquals(1, next.uploadedSegments)
            assertEquals(engine.checkpoint(), next.publishedCheckpoint)

            engine.advance("c2")
            duringUpload = { engine.advance("c3") }
            val edited = sync.synchronize(1, remote, busy)
            assertEquals(2, edited.uploadedSegments)
            assertEquals(engine.checkpoint(), edited.publishedCheckpoint)

            engine.advance("c4")
            memory.failNextSegmentWrite = true
            assertTrue(runCatching { sync.synchronize(1, remote, busy) }.isFailure)
            engine.recordReadAudit()
            duringUpload = {}
            val retry = coordinator(root, engine, dao).synchronize(1, remote, busy)
            assertEquals(2, retry.uploadedSegments)
            assertEquals(engine.checkpoint(), retry.publishedCheckpoint)
            assertEquals(null, MdbxSyncStateStore(dao).read(1).pendingSegment)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun localEditWithMissingRemoteBlobRecoversBeforePublication() = runBlocking {
        val root = tempDirectory("mdbx2-missing-blob-local-edit")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val target = FakeEngine("vault-a", "device-b")
            val sourceSync = coordinator(root, source, FakeStateDao())
            val targetDao = FakeStateDao()
            val targetSync = coordinator(root, target, targetDao)
            val path = "vaults/main.mdbx"
            sourceSync.publishBootstrap(1, path, transport)
            targetSync.registerDownloadedBootstrap(2, path)
            val bytes = ByteArray(700_000) { (it % 251).toByte() }
            val blobId = source.addAvailableBlob(bytes)
            source.advance("remote-with-attachment")
            sourceSync.synchronize(1, path, transport)
            target.expectBlob(blobId, bytes.size.toULong())
            target.advance("local-edit-before-attachment-download")

            val reporter = VaultSyncReporter(SyncTarget.MdbxVault(2))
            val stages = mutableListOf<VaultSyncStep>()
            val observed = object : MdbxRemoteTransport by transport {
                override suspend fun readTo(path: String, destination: File) {
                    val frame = reporter.progress.value
                    stages += frame.step
                    if (frame.step == VaultSyncStep.RECEIVE_SEGMENTS) {
                        assertEquals(0, frame.completed)
                        assertEquals(1, frame.total)
                    }
                    transport.readTo(path, destination)
                }
            }
            val report = kotlinx.coroutines.withContext(reporter) { targetSync.synchronize(2, path, observed) }
            assertTrue(stages.contains(VaultSyncStep.DOWNLOAD_ATTACHMENT))
            assertTrue(stages.contains(VaultSyncStep.RECEIVE_SEGMENTS))
            assertTrue(target.hasBlob(blobId, bytes.size.toULong()))
            assertEquals(1, report.uploadedSegments)
            assertEquals(1, report.downloadedBlobs)
            assertEquals(null, MdbxSyncStateStore(targetDao).read(2).pendingSegment)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun missingBlobRecoveryFailurePreservesLocalChangesAndRetriesAfterRestart() = runBlocking {
        for (failure in listOf("absent", "corrupt", "timeout")) {
            val root = tempDirectory("mdbx2-blob-recovery-$failure")
            try {
                val transport = MemoryTransport()
                val engine = FakeEngine("vault-a", "device-a")
                val dao = FakeStateDao()
                val sync = coordinator(root, engine, dao)
                val path = "vaults/main.mdbx"
                sync.publishBootstrap(1, path, transport)
                val initial = MdbxSyncStateStore(dao).read(1)
                val bytes = "encrypted-attachment".toByteArray()
                val blobId = engine.addAvailableBlob(bytes)
                engine.expectBlob(blobId, bytes.size.toULong())
                engine.advance("unsynced-local-edit")
                val blobPath = MdbxRemoteSyncPaths.blobPath(path, blobId)
                val file = File(root, "remote-blob").apply { writeBytes(bytes) }
                if (failure != "absent") {
                    if (failure == "corrupt") file.writeBytes(ByteArray(bytes.size))
                    transport.writeFrom(blobPath, file, MdbxRemoteWriteMode.CREATE_ONLY)
                }
                val failing = object : MdbxRemoteTransport by transport {
                    override suspend fun readTo(path: String, destination: File) {
                        if (failure == "timeout" && path == blobPath) {
                            throw java.net.SocketTimeoutException("timeout")
                        }
                        transport.readTo(path, destination)
                    }
                }
                val error = runCatching { sync.synchronize(1, path, failing) }.exceptionOrNull()
                assertNotNull("$failure must not acknowledge unsynchronized changes", error)
                assertEquals(initial.exportCheckpoint, MdbxSyncStateStore(dao).read(1).exportCheckpoint)
                assertEquals(initial.syncedCommitInventory, MdbxSyncStateStore(dao).read(1).syncedCommitInventory)
                assertEquals("unsynced-local-edit", engine.checkpoint().commitInventory)
                assertTrue(transport.writeOrder.none { it.endsWith(".mdbxsync") })

                file.writeBytes(bytes)
                transport.writeFrom(blobPath, file, MdbxRemoteWriteMode.REPLACE)
                val restarted = coordinator(root, engine, dao)
                val report = restarted.synchronize(1, path, transport)
                assertEquals(1, report.uploadedSegments)
                assertEquals(1, report.downloadedBlobs)
                assertTrue(engine.hasBlob(blobId, bytes.size.toULong()))
                assertEquals(0, restarted.synchronize(1, path, transport).uploadedSegments)
            } finally { root.deleteRecursively() }
        }
    }

    @Test
    fun bootstrapAttachmentIsRecoveredEvenWithoutNewSegments() = runBlocking {
        val root = tempDirectory("mdbx2-bootstrap-blob-recovery")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver")
            val sync = coordinator(root, engine, FakeStateDao())
            val path = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, path)
            val bytes = "bootstrap-attachment".toByteArray()
            val blobId = engine.addAvailableBlob(bytes)
            engine.expectBlob(blobId, bytes.size.toULong())
            val file = File(root, "blob").apply { writeBytes(bytes) }
            transport.writeFrom(MdbxRemoteSyncPaths.blobPath(path, blobId), file, MdbxRemoteWriteMode.CREATE_ONLY)
            val report = sync.synchronize(1, path, transport)
            assertEquals(1, report.downloadedBlobs)
            assertEquals(0, report.uploadedSegments)
            assertEquals(0, report.downloadedSegments)
            assertTrue(engine.hasBlob(blobId, bytes.size.toULong()))
            assertEquals(0, sync.synchronize(1, path, transport).downloadedBlobs)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun referencedStateWaitsWithoutAcknowledgementAndResumesAfterDependencyArrives() = runBlocking {
        val root = tempDirectory("mdbx2-state-dependencies")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver").apply { requireState = true }
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val path = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, path)
            val before = engine.checkpoint()
            publishFixtureSegment(root, transport, path, "a-dependent-state", "c1", "c2")
            val waiting = sync.synchronize(1, path, transport)
            assertEquals(1, waiting.blockedStreams)
            assertEquals(before, engine.checkpoint())
            val saved = MdbxSyncStateStore(dao).read(1)
            assertEquals(0L, saved.remoteStreams.single().nextSequence)
            assertTrue(saved.remoteStreams.single().blockedReason!!.contains("referenced state"))
            publishFixtureSegment(root, transport, path, "z-state-owner", "c0", "c1")
            val resumed = coordinator(root, engine, dao).synchronize(1, path, transport)
            assertEquals(0, resumed.blockedStreams)
            assertEquals(2, resumed.appliedCommits)
            assertEquals(2, resumed.downloadedSegments)
            assertEquals("c2", engine.checkpoint().commitInventory)
            assertEquals(0, sync.synchronize(1, path, transport).downloadedSegments)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun localChangesDuringDirectoryListingRemainPendingForNextSync() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-edit-during-list")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "device-a")
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val remotePath = "vaults/main.mdbx"
            sync.publishBootstrap(1L, remotePath, transport)
            val published = engine.checkpoint()
            val editingTransport = object : MdbxRemoteTransport by transport {
                override suspend fun list(path: String?): List<MdbxRemoteObject> {
                    if (path == MdbxRemoteSyncPaths.streamsRoot(remotePath)) {
                        engine.advance("local-during-list")
                    }
                    return transport.list(path)
                }
            }

            val report = sync.synchronize(1L, remotePath, editingTransport)
            assertEquals(published, report.publishedCheckpoint)
            assertEquals(published.commitInventory, report.syncedCommitInventory)
            assertEquals(published.commitInventory, MdbxSyncStateStore(dao).read(1L).syncedCommitInventory)
            assertEquals(published, MdbxSyncStateStore(dao).read(1L).exportCheckpoint)
            assertTrue(engine.checkpoint() != published)
            assertEquals(1, sync.synchronize(1L, remotePath, transport).uploadedSegments)
            assertEquals(engine.checkpoint(), MdbxSyncStateStore(dao).read(1L).exportCheckpoint)
            assertEquals(0, sync.synchronize(1L, remotePath, transport).uploadedSegments)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun localChangesDuringRemoteDownloadAreNotSkippedByApply() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-edit-during-download")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val target = FakeEngine("vault-a", "device-b")
            val targetDao = FakeStateDao()
            val sourceSync = coordinator(root, source, FakeStateDao())
            val targetSync = coordinator(root, target, targetDao)
            val remotePath = "vaults/main.mdbx"
            sourceSync.publishBootstrap(1L, remotePath, transport)
            targetSync.registerDownloadedBootstrap(2L, remotePath)
            val published = target.checkpoint()
            source.advance("remote-change")
            sourceSync.synchronize(1L, remotePath, transport)
            val editingTransport = object : MdbxRemoteTransport by transport {
                override suspend fun readTo(path: String, destination: File) {
                    if (path.endsWith(".mdbxsync")) target.advance("local-during-download")
                    transport.readTo(path, destination)
                }
            }

            val report = targetSync.synchronize(2L, remotePath, editingTransport)
            assertEquals(1, report.appliedCommits)
            assertEquals(published, report.publishedCheckpoint)
            assertEquals(published.commitInventory, report.syncedCommitInventory)
            assertEquals(published.commitInventory, MdbxSyncStateStore(targetDao).read(2L).syncedCommitInventory)
            assertEquals(published, MdbxSyncStateStore(targetDao).read(2L).exportCheckpoint)
            assertEquals(1, targetSync.synchronize(2L, remotePath, transport).uploadedSegments)
            assertEquals(0, targetSync.synchronize(2L, remotePath, transport).uploadedSegments)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun publishedAuditDoesNotEchoAnIncomingEditUnlessCoverageIsUnknown() = runBlocking {
        for (verified in listOf(true, false)) {
            val root = tempDirectory("mdbx2-audit-coverage")
            try {
                val remote = "vaults/main.mdbx"
                val transport = MemoryTransport()
                val engine = FakeEngine("vault-a", "receiver").apply { verifyDivergentInterval = verified }
                val dao = FakeStateDao()
                val sync = coordinator(root, engine, dao)
                sync.registerDownloadedBootstrap(1, remote)
                engine.recordReadAudit()
                val audit = engine.checkpoint()
                publishFixtureSegment(root, transport, remote, "source", "c0", "c1")
                val report = sync.synchronize(1, remote, transport)
                assertEquals(1, report.uploadedSegments)
                assertEquals(1, report.appliedCommits)
                val state = MdbxSyncStateStore(dao).read(1)
                assertEquals(if (verified) engine.checkpoint() else audit, state.exportCheckpoint)
                val peer = state.remoteStreams.single { it.streamId.startsWith("source/") }
                assertEquals("dc1", peer.checkpoint.deltaInventory)
                val reopened = coordinator(root, engine, dao)
                assertEquals(if (verified) 0 else 1, reopened.synchronize(1, remote, transport).uploadedSegments)
                assertEquals(0, reopened.synchronize(1, remote, transport).uploadedSegments)
            } finally {
                root.deleteRecursively()
            }
        }
    }

    @Test
    fun readOnlyAuditDuringDownloadDoesNotMakeReceivedCommitsLookUnsynced() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-audit-during-download")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val target = FakeEngine("vault-a", "device-b").apply { verifyDivergentInterval = true }
            val targetDao = FakeStateDao()
            val sourceSync = coordinator(root, source, FakeStateDao())
            val targetSync = coordinator(root, target, targetDao)
            val remotePath = "vaults/main.mdbx"
            sourceSync.publishBootstrap(1L, remotePath, transport)
            targetSync.registerDownloadedBootstrap(2L, remotePath)
            val published = target.checkpoint()
            source.advance("remote-change")
            sourceSync.synchronize(1L, remotePath, transport)
            val readingTransport = object : MdbxRemoteTransport by transport {
                override suspend fun readTo(path: String, destination: File) {
                    if (path.endsWith(".mdbxsync")) target.recordReadAudit()
                    transport.readTo(path, destination)
                }
            }

            val report = targetSync.synchronize(2L, remotePath, readingTransport)
            assertEquals(1, report.appliedCommits)
            assertEquals(target.checkpoint().commitInventory, report.syncedCommitInventory)
            assertEquals(report.syncedCommitInventory, MdbxSyncStateStore(targetDao).read(2L).syncedCommitInventory)
            assertEquals(published, report.publishedCheckpoint)
            assertEquals(published, MdbxSyncStateStore(targetDao).read(2L).exportCheckpoint)
            assertEquals(1, targetSync.synchronize(2L, remotePath, transport).uploadedSegments)
            assertEquals(0, targetSync.synchronize(2L, remotePath, transport).uploadedSegments)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun bootstrapFastForwardAndDuplicatePublicationAreIdempotent() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-fast-forward")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val target = FakeEngine("vault-a", "device-b")
            val sourceDao = FakeStateDao()
            val targetDao = FakeStateDao()
            val sourceCoordinator = coordinator(root, source, sourceDao)
            val targetCoordinator = coordinator(root, target, targetDao)
            val remotePath = "vaults/main.mdbx"

            sourceCoordinator.publishBootstrap(1L, remotePath, transport)
            val downloaded = File(root, "target.mdbx")
            targetCoordinator.downloadBootstrapTo(remotePath, transport, downloaded)
            assertTrue(downloaded.isFile)
            targetCoordinator.registerDownloadedBootstrap(2L, remotePath)

            source.advance("c1")
            assertEquals(1, sourceCoordinator.synchronize(1L, remotePath, transport).uploadedSegments)
            val received = targetCoordinator.synchronize(2L, remotePath, transport)
            assertEquals(1, received.downloadedSegments)
            assertEquals("c1", target.checkpoint().commitInventory)

            val duplicate = sourceCoordinator.synchronize(1L, remotePath, transport)
            assertEquals(0, duplicate.uploadedSegments)
            assertEquals(0, duplicate.downloadedSegments)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun divergentStreamsRemainVisibleAndMissingSequenceBlocksOnlyThatStream() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-divergence")
        try {
            val transport = MemoryTransport()
            val a = FakeEngine("vault-a", "device-a")
            val b = FakeEngine("vault-a", "device-b")
            val ca = coordinator(root, a, FakeStateDao())
            val cb = coordinator(root, b, FakeStateDao())
            val remotePath = "vaults/main.mdbx"
            ca.publishBootstrap(1L, remotePath, transport)
            cb.registerDownloadedBootstrap(2L, remotePath)

            a.advance("a1")
            b.advance("b1")
            ca.synchronize(1L, remotePath, transport)
            cb.synchronize(2L, remotePath, transport)

            val streamRoot = MdbxRemoteSyncPaths.streamsRoot(remotePath)
            assertEquals(2, transport.list(streamRoot).count { it.isDirectory })

            // Publish only sequence 1 for a third stream; the receiver must
            // retain it remotely but refuse to apply it until sequence 0 exists.
            val gapEngine = FakeEngine("vault-a", "device-gap")
            gapEngine.advance("g1")
            val first = File(root, "gap-0.mdbxsync")
            gapEngine.exportSegment(first, gapEngine.checkpoint().copy(commitInventory = "c0", deltaInventory = "d0"), null, 128u)
            val secondBase = gapEngine.checkpoint()
            gapEngine.advance("g2")
            val second = File(root, "gap-1.mdbxsync")
            val secondInfo = gapEngine.exportSegment(second, secondBase, null, 128u)
            transport.writeFrom(
                MdbxRemoteSyncPaths.segmentPath(remotePath, "device-gap", "transfer-device-gap", secondInfo.segmentIndex, secondInfo.payloadSha256Hex),
                second,
                MdbxRemoteWriteMode.CREATE_ONLY
            )
            val blocked = cb.synchronize(2L, remotePath, transport)
            assertTrue(blocked.blockedStreams >= 1)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pendingSegmentSurvivesFailureAndCoordinatorRestart() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-restart")
        try {
            val transport = MemoryTransport().apply { failNextSegmentWrite = true }
            val engine = FakeEngine("vault-a", "device-a")
            val dao = FakeStateDao()
            val first = coordinator(root, engine, dao)
            val remotePath = "vaults/main.mdbx"
            first.publishBootstrap(1L, remotePath, transport)
            val bytes = "pending-segment-attachment".toByteArray()
            val blobId = engine.addAvailableBlob(bytes)
            engine.advance("c1")

            assertTrue(runCatching { first.synchronize(1L, remotePath, transport) }.isFailure)
            assertNotNull(MdbxSyncStateStore(dao).read(1L).pendingSegment)

            // Recovery must also handle a durable segment created by a previous
            // attempt, with an attachment now available only on the remote.
            engine.expectBlob(blobId, bytes.size.toULong())

            val restarted = coordinator(root, engine, dao)
            val report = restarted.synchronize(1L, remotePath, transport)
            assertEquals(1, report.uploadedSegments)
            assertEquals(1, report.downloadedBlobs)
            assertTrue(MdbxSyncStateStore(dao).read(1L).pendingSegment == null)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun immutableCollisionLeavesPendingStateForManualRecovery() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-collision")
        try {
            val transport = MemoryTransport().apply { rejectSegmentWrites = true }
            val engine = FakeEngine("vault-a", "device-a")
            val dao = FakeStateDao()
            val coordinator = coordinator(root, engine, dao)
            val remotePath = "vaults/main.mdbx"
            coordinator.publishBootstrap(1L, remotePath, transport)
            engine.advance("c1")

            assertTrue(runCatching { coordinator.synchronize(1L, remotePath, transport) }.isFailure)
            val pending = MdbxSyncStateStore(dao).read(1L).pendingSegment
            assertNotNull(pending)
            assertTrue(File(pending!!.path).isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun conflictingDigestForAppliedSequenceBlocksTheStream() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-conflicting-digest")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val target = FakeEngine("vault-a", "device-b")
            val sourceCoordinator = coordinator(root, source, FakeStateDao())
            val targetCoordinator = coordinator(root, target, FakeStateDao())
            val remotePath = "vaults/main.mdbx"
            sourceCoordinator.publishBootstrap(1L, remotePath, transport)
            targetCoordinator.registerDownloadedBootstrap(2L, remotePath)
            source.advance("c1")
            sourceCoordinator.synchronize(1L, remotePath, transport)
            targetCoordinator.synchronize(2L, remotePath, transport)

            val conflicting = File(root, "conflicting.mdbxsync").apply { writeText("conflicting") }
            val digest = MdbxRemoteSyncPaths.sha256Hex(conflicting)
            transport.writeFrom(
                MdbxRemoteSyncPaths.segmentPath(
                    remotePath,
                    "device-a",
                    "transfer-device-a",
                    0u,
                    digest
                ),
                conflicting,
                MdbxRemoteWriteMode.CREATE_ONLY
            )
            assertTrue(targetCoordinator.synchronize(2L, remotePath, transport).blockedStreams >= 1)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun blobPublishesBeforeSegmentAndInterruptedDownloadDoesNotEchoRemoteChange() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-blob-resume")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val target = FakeEngine("vault-a", "device-b")
            val sourceDao = FakeStateDao()
            val targetDao = FakeStateDao()
            val sourceCoordinator = coordinator(root, source, sourceDao)
            val targetCoordinator = coordinator(root, target, targetDao)
            val remotePath = "vaults/main.mdbx"
            sourceCoordinator.publishBootstrap(1L, remotePath, transport)
            targetCoordinator.registerDownloadedBootstrap(2L, remotePath)

            val ciphertext = ByteArray(700_000) { index -> (index % 251).toByte() }
            val blobId = source.addAvailableBlob(ciphertext)
            target.expectBlob(blobId, ciphertext.size.toULong())
            source.advance("c1")
            sourceCoordinator.synchronize(1L, remotePath, transport)

            val blobWrite = transport.writeOrder.indexOfFirst { "/blobs/" in it }
            val segmentWrite = transport.writeOrder.indexOfFirst { it.endsWith(".mdbxsync") }
            assertTrue(blobWrite >= 0 && segmentWrite > blobWrite)

            transport.failNextBlobRead = true
            assertTrue(runCatching { targetCoordinator.synchronize(2L, remotePath, transport) }.isFailure)
            val interruptedState = MdbxSyncStateStore(targetDao).read(2L)
            assertTrue(interruptedState.remoteStreams.isEmpty())
            assertEquals("c0", interruptedState.exportCheckpoint?.commitInventory)

            targetCoordinator.synchronize(2L, remotePath, transport)
            assertTrue(target.hasBlob(blobId, ciphertext.size.toULong()))
            assertTrue(transport.writeOrder.none { "/device-b/" in it && it.endsWith(".mdbxsync") })

            // This reference is introduced by the incoming segment, after the initial repair scan.
            val incoming = byteArrayOf(1, 2, 3)
            val incomingBlob = source.addAvailableBlob(incoming)
            source.advance("c2")
            sourceCoordinator.synchronize(1L, remotePath, transport)
            val duringReceive = object : MdbxRemoteTransport by transport {
                override suspend fun readTo(path: String, destination: File) {
                    transport.readTo(path, destination)
                    if (path.endsWith(".mdbxsync")) target.expectBlob(incomingBlob, incoming.size.toULong())
                }
            }
            val previousStreams = MdbxSyncStateStore(targetDao).read(2L).remoteStreams
            transport.failNextBlobRead = true
            assertTrue(runCatching { targetCoordinator.synchronize(2L, remotePath, duringReceive) }.isFailure)
            assertEquals("c2", target.checkpoint().commitInventory)
            assertEquals(previousStreams, MdbxSyncStateStore(targetDao).read(2L).remoteStreams)
            val restarted = coordinator(root, target, targetDao)
            val repaired = restarted.synchronize(2L, remotePath, transport)
            assertTrue(target.hasBlob(incomingBlob, incoming.size.toULong()))
            assertEquals(0, repaired.uploadedSegments)
            assertEquals(1, repaired.downloadedSegments)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun verifiedBlobSidecarAvoidsRepeatedDownloadsAcrossCoordinatorRestart() = runBlocking {
        val root = tempDirectory("mdbx2-coordinator-blob-sidecar")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val sourceDao = FakeStateDao()
            val first = coordinator(root, source, sourceDao)
            val remotePath = "vaults/main.mdbx"
            first.publishBootstrap(1L, remotePath, transport)

            source.addAvailableBlob(ByteArray(700_000) { index -> (index % 241).toByte() })
            source.advance("c1")
            assertEquals(1, first.synchronize(1L, remotePath, transport).uploadedBlobs)
            assertEquals(0, transport.blobReadCount)

            source.advance("c2")
            val restarted = coordinator(root, source, sourceDao)
            val second = restarted.synchronize(1L, remotePath, transport)
            assertEquals(1, second.uploadedSegments)
            assertEquals(0, second.uploadedBlobs)
            assertEquals(0, transport.blobReadCount)
            assertTrue(File(File(root, source.deviceId), "sync-state-1.json").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun existingAttachmentChecksOverlapButFailureStopsSegmentPublication() = runBlocking {
        val root = tempDirectory("mdbx2-parallel-blobs")
        try {
            val memory = MemoryTransport()
            val engine = FakeEngine("vault-a", "device-a")
            val sync = coordinator(root, engine, FakeStateDao())
            val path = "vaults/main.mdbx"
            sync.publishBootstrap(1, path, memory)
            repeat(9) { engine.addAvailableBlob(byteArrayOf(it.toByte())) }
            engine.advance("c1")
            assertEquals(9, sync.synchronize(1, path, memory).uploadedBlobs)
            val writes = memory.writeOrder.size
            var active = 0
            var peak = 0
            var checks = 0
            var wrongSize = true
            val transport = object : MdbxRemoteTransport by memory {
                override val parallelDirectoryReads = true
                override suspend fun stat(path: String): MdbxRemoteObject? {
                    if ("/blobs/" !in path) return memory.stat(path)
                    checks++
                    peak = maxOf(peak, ++active)
                    try {
                        yield()
                        val item = requireNotNull(memory.stat(path))
                        return if (wrongSize) item.copy(sizeBytes = 1234) else item
                    } finally { active-- }
                }
            }
            engine.advance("c2")
            assertTrue(runCatching { sync.synchronize(1, path, transport) }.exceptionOrNull() is IOException)
            assertEquals(writes, memory.writeOrder.size)
            wrongSize = false
            checks = 0
            val report = sync.synchronize(1, path, transport)
            assertEquals(9, checks)
            assertEquals(4, peak)
            assertEquals(0, report.uploadedBlobs)
            assertEquals(1, report.uploadedSegments)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun reversedParentDependenciesResolveBeyondFourPassesWithoutRedownloading() = runBlocking {
        val root = tempDirectory("mdbx2-reversed-parents")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver").apply { requireParents = true }
            val sync = coordinator(root, engine, FakeStateDao())
            val remotePath = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1L, remotePath)
            // Directory names are deliberately the reverse of commit ancestry.
            for (index in 1..6) {
                publishFixtureSegment(root, transport, remotePath,
                    deviceId = "device-${7 - index}", base = "c${index - 1}", result = "c$index")
            }

            val report = sync.synchronize(1L, remotePath, transport)
            assertEquals(0, report.blockedStreams)
            assertEquals(6, report.appliedCommits)
            assertEquals("c6", engine.checkpoint().commitInventory)
            assertEquals(6, report.downloadedSegments)
            assertTrue(transport.segmentReads.values.all { it == 1 })
            assertEquals(0, sync.synchronize(1L, remotePath, transport).downloadedSegments)
            assertTrue(File(File(root, engine.deviceId), "incoming").listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun stalledParentIsDownloadedOnceAndCanResumeAfterParentArrives() = runBlocking {
        val root = tempDirectory("mdbx2-stalled-parent")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver").apply { requireParents = true }
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val remotePath = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1L, remotePath)
            val baseline = engine.checkpoint()
            publishFixtureSegment(root, transport, remotePath, "a-child", "c1", "c2")

            val stalled = sync.synchronize(1L, remotePath, transport)
            assertEquals(1, stalled.blockedStreams)
            assertEquals(1, stalled.downloadedSegments)
            assertEquals(0, stalled.appliedCommits)
            assertEquals(baseline, engine.checkpoint())
            val state = MdbxSyncStateStore(dao).read(1L)
            assertEquals(baseline, state.exportCheckpoint)
            assertEquals(0L, state.remoteStreams.single().nextSequence)

            publishFixtureSegment(root, transport, remotePath, "z-parent", "c0", "c1")
            val resumed = coordinator(root, engine, dao).synchronize(1L, remotePath, transport)
            assertEquals(0, resumed.blockedStreams)
            assertEquals(2, resumed.downloadedSegments)
            assertEquals("c2", engine.checkpoint().commitInventory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun reopeningBootstrapOnSameDeviceRecoversItsPreviouslyPublishedSegments() = runBlocking {
        val root = tempDirectory("mdbx2-reopen-same-device")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "device-a")
            val publisher = coordinator(File(root, "publisher"), source, FakeStateDao())
            val remotePath = "vaults/main.mdbx"
            publisher.publishBootstrap(1L, remotePath, transport)
            source.advance("c1")
            assertEquals(0, publisher.synchronize(1L, remotePath, transport).downloadedSegments)

            val restored = FakeEngine("vault-a", "device-a")
            val receiver = coordinator(File(root, "restored"), restored, FakeStateDao())
            receiver.registerDownloadedBootstrap(2L, remotePath)
            val report = receiver.synchronize(2L, remotePath, transport)
            assertEquals(1, report.downloadedSegments)
            assertEquals("c1", restored.checkpoint().commitInventory)
            assertEquals(0, receiver.synchronize(2L, remotePath, transport).downloadedSegments)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun completeStreamTreeReceivesPeersAndFallsBackForMissingAcknowledgedStreams() = runBlocking {
        val root = tempDirectory("mdbx2-stream-tree")
        try {
            val memory = MemoryTransport()
            val receiver = FakeEngine("vault-a", "receiver")
            val sync = coordinator(root, receiver, FakeStateDao())
            val remote = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, remote)
            publishFixtureSegment(root, memory, remote, "source", "c0", "c1")
            val prefix = MdbxRemoteSyncPaths.streamsRoot(remote)
            val paths = memory.writeOrder.filter { it.endsWith(".mdbxsync") }.map { it.removePrefix("$prefix/") }
            assertEquals(1, paths.size)
            var tree = paths
            val planned = mutableListOf<String>()
            val transport = object : MdbxRemoteTransport by memory {
                override suspend fun listStreamTree(streamsRoot: String): List<String> = tree
                override fun planSegmentRead(path: String) { planned += path }
            }
            memory.listPaths.clear()
            assertEquals(1, sync.synchronize(1, remote, transport).appliedCommits)
            assertTrue(memory.listPaths.isEmpty())
            assertEquals(listOf(prefix + "/" + paths.single()), planned)
            planned.clear()
            assertEquals(0, sync.synchronize(1, remote, transport).downloadedSegments)
            assertTrue(planned.isEmpty())
            tree = emptyList()
            assertEquals(0, sync.synchronize(1, remote, transport).appliedCommits)
            assertTrue(memory.listPaths.contains(prefix))
            tree = paths + (paths.single().substringBeforeLast('-') + "-" + "b".repeat(64) + ".mdbxsync")
            assertEquals(1, sync.synchronize(1, remote, transport).blockedStreams)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun parallelListingSharesTheLimitAcrossDevices() = runBlocking {
        val root = tempDirectory("mdbx2-parallel-devices")
        try {
            val memory = MemoryTransport()
            val sync = coordinator(root, FakeEngine("vault-a", "receiver"), FakeStateDao())
            val remote = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, remote)
            val streams = MdbxRemoteSyncPaths.streamsRoot(remote)
            repeat(9) { index ->
                memory.ensureDirectory(MdbxRemoteSyncPaths.streamRoot(remote, "device-$index", "g") + "/segments")
            }
            var active = 0
            var devicePeak = 0
            var segmentPeak = 0
            val transport = object : MdbxRemoteTransport by memory {
                override val parallelDirectoryReads = true
                override suspend fun list(path: String?): List<MdbxRemoteObject> {
                    if (path == null || path == streams) return memory.list(path)
                    active++
                    try {
                        if (path.endsWith("/segments")) segmentPeak = maxOf(segmentPeak, active)
                        else devicePeak = maxOf(devicePeak, active)
                        kotlinx.coroutines.yield()
                        return memory.list(path)
                    } finally { active-- }
                }
            }
            sync.synchronize(1, remote, transport)
            assertEquals(4, devicePeak)
            assertEquals(4, segmentPeak)
            assertEquals(9, memory.listPaths.filter { it.endsWith("/segments") }.distinct().size)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun groupedHistoryReadsOverlapAndRejectPartialWalks() = runBlocking {
        val root = tempDirectory("mdbx2-grouped-history")
        try {
            val memory = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver")
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val remote = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, remote)
            val before = MdbxSyncStateStore(dao).read(1)
            publishFixtureSegment(root, memory, remote, "source", "c0", "c1")
            repeat(64) { index ->
                memory.ensureDirectory(MdbxRemoteSyncPaths.streamRoot(remote, "source", "z$index") + "/segments")
            }
            var active = 0
            var peak = 0
            var visited = 0
            var failure: Exception? = null
            val transport = object : MdbxRemoteTransport by memory, MdbxDirectoryReader {
                override val parallelDirectoryReads = true
                override suspend fun listChildren(parent: MdbxRemoteObject, subdirectory: String?) = memory.list(parent.path)
                override suspend fun listSubdirectories(
                    parents: List<MdbxRemoteObject>, subdirectory: String
                ): Map<String, List<MdbxRemoteObject>> {
                    check(parents.size in 1..16)
                    active++
                    peak = maxOf(peak, active)
                    try {
                        yield()
                        if (parents.size == 1) failure?.let { throw it }
                        visited += parents.size
                        return parents.associate { it.path to memory.list(it.path + "/" + subdirectory) }
                    } finally { active-- }
                }
            }
            for (error in listOf(IOException("interrupted"), CancellationException("cancelled"))) {
                failure = error
                val thrown = runCatching { sync.synchronize(1, remote, transport) }.exceptionOrNull()
                assertTrue(error.javaClass.isInstance(thrown))
                assertEquals(0, active)
                assertEquals(before, MdbxSyncStateStore(dao).read(1))
                assertTrue(memory.segmentReads.isEmpty())
            }
            failure = null
            visited = 0
            assertEquals(1, sync.synchronize(1, remote, transport).appliedCommits)
            assertEquals(4, peak)
            assertEquals(65, visited)
            assertEquals("c1", engine.checkpoint().commitInventory)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun receiveDownloadsDuringPublicationButOnlyAppliesAfterConfirmation() = runBlocking {
        val root = tempDirectory("mdbx2-concurrent-transfer")
        try {
            val memory = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver")
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val remote = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, remote)
            publishFixtureSegment(root, memory, remote, "source", "c0", "c1")
            engine.recordReadAudit()
            var read = kotlinx.coroutines.CompletableDeferred<Unit>()
            var failUpload = true
            val transport = object : MdbxRemoteTransport by memory {
                override val parallelSegmentTransfers = true
                override suspend fun openStreamDirectories(streamsRoot: String) = memory.list(streamsRoot)
                override suspend fun readTo(path: String, destination: File) {
                    memory.readTo(path, destination)
                    read.complete(Unit)
                    if (!failUpload) throw CancellationException("download cancelled")
                }
                override suspend fun writeFrom(
                    path: String, source: File, mode: MdbxRemoteWriteMode, expectedVersion: String?
                ): MdbxRemoteObject {
                    kotlinx.coroutines.withTimeout(3000) { read.await() }
                    assertEquals("c0", engine.checkpoint().commitInventory)
                    if (failUpload) throw IOException("upload interrupted")
                    return memory.writeFrom(path, source, mode, expectedVersion)
                }
            }
            val failure = runCatching { sync.synchronize(1, remote, transport) }.exceptionOrNull()
            assertEquals("upload interrupted", failure?.message)
            assertEquals("c0", engine.checkpoint().commitInventory)
            assertNotNull(MdbxSyncStateStore(dao).read(1).pendingSegment)
            assertTrue(File(root, "receiver/incoming").listFiles().orEmpty().isEmpty())

            // A cancelled download must not lose the receipt of a successful retry.
            read = kotlinx.coroutines.CompletableDeferred()
            failUpload = false
            val cancelled = runCatching { sync.synchronize(1, remote, transport) }.exceptionOrNull()
            assertTrue(cancelled is CancellationException)
            assertEquals("c0", engine.checkpoint().commitInventory)
            assertEquals(null, MdbxSyncStateStore(dao).read(1).pendingSegment)
            assertTrue(File(root, "receiver/incoming").listFiles().orEmpty().isEmpty())

            val report = sync.synchronize(1, remote, memory)
            assertEquals(0, report.uploadedSegments)
            assertEquals(1, report.downloadedSegments)
            assertEquals(1, report.appliedCommits)
            assertEquals(3, memory.segmentReads.values.single())
            assertTrue(File(root, "receiver/incoming").listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun parallelListingIsBoundedAndDoesNotApplyIncompleteResults() = runBlocking {
        val root = tempDirectory("mdbx2-parallel-list")
        try {
            val memory = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver")
            val dao = FakeStateDao()
            val sync = coordinator(root, engine, dao)
            val remote = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1, remote)
            val before = MdbxSyncStateStore(dao).read(1)
            publishFixtureSegment(root, memory, remote, "source", "c0", "c1")
            repeat(9) { index ->
                memory.ensureDirectory(MdbxRemoteSyncPaths.streamRoot(remote, "source", "z$index") + "/segments")
            }
            var active = 0
            var peak = 0
            var failure: Exception? = null
            val transport = object : MdbxRemoteTransport by memory {
                override val parallelDirectoryReads = true
                override suspend fun list(path: String?): List<MdbxRemoteObject> {
                    if (path == null || !path.endsWith("/segments")) return memory.list(path)
                    active++
                    peak = maxOf(peak, active)
                    try {
                        yield()
                        if (path.endsWith("/z5/segments")) failure?.let { throw it }
                        return memory.list(path)
                    } finally { active-- }
                }
            }
            for (error in listOf(IOException("interrupted"), CancellationException("cancelled"))) {
                failure = error
                val thrown = runCatching { sync.synchronize(1, remote, transport) }.exceptionOrNull()
                assertTrue(error.javaClass.isInstance(thrown))
                assertEquals(0, active)
                assertEquals(before, MdbxSyncStateStore(dao).read(1))
                assertTrue(memory.segmentReads.isEmpty())
            }
            failure = null
            memory.listPaths.clear()
            assertEquals(1, sync.synchronize(1, remote, transport).appliedCommits)
            assertEquals(4, peak)
            assertEquals(10, memory.listPaths.filter { it.endsWith("/segments") }.distinct().size)
            assertEquals("c1", engine.checkpoint().commitInventory)
        } finally { root.deleteRecursively() }
    }

    @Test
    fun listingUsesKnownSegmentsDirectoryWithoutRedundantMetadataProbes() = runBlocking {
        val root = tempDirectory("mdbx2-list-requests")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver")
            val sync = coordinator(root, engine, FakeStateDao())
            val remotePath = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1L, remotePath)
            publishFixtureSegment(root, transport, remotePath, "source", "c0", "c1")

            sync.synchronize(1L, remotePath, transport)
            assertEquals(emptyList<String>(), transport.statPaths)
            assertEquals(listOf(
                MdbxRemoteSyncPaths.streamsRoot(remotePath),
                "${MdbxRemoteSyncPaths.streamsRoot(remotePath)}/source",
                "${MdbxRemoteSyncPaths.streamsRoot(remotePath)}/source/transfer-source/segments"
            ), transport.listPaths)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pagedPublicationKeepsOneGenerationAndVerifiesEachBlobOncePerSync() = runBlocking {
        val root = tempDirectory("mdbx2-paged-publication")
        try {
            val transport = MemoryTransport()
            val source = FakeEngine("vault-a", "source")
            val dao = FakeStateDao()
            val sync = coordinator(root, source, dao)
            val remotePath = "vaults/main.mdbx"
            sync.publishBootstrap(1L, remotePath, transport)
            val blobId = source.addAvailableBlob(byteArrayOf(1, 2, 3, 4))
            source.queuePages("c1", "c2", "c3")

            val report = sync.synchronize(1L, remotePath, transport)
            assertEquals(3, report.uploadedSegments)
            assertEquals(1, report.uploadedBlobs)
            assertEquals(0, report.downloadedSegments)
            assertEquals(1, transport.statPaths.count { it == MdbxRemoteSyncPaths.blobPath(remotePath, blobId) })
            val paths = transport.writeOrder.filter { it.endsWith(".mdbxsync") }
            assertEquals(1, paths.map { it.substringBeforeLast('/') }.distinct().size)
            val state = MdbxSyncStateStore(dao).read(1L)
            assertEquals(null, state.exportResume)
            assertEquals(3L, state.remoteStreams.single().nextSequence)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun interruptedPagedPublicationResumesSameGenerationAfterRestart() = runBlocking {
        val root = tempDirectory("mdbx2-paged-restart")
        try {
            val transport = MemoryTransport().apply { failOnSegmentWriteNumber = 2 }
            val source = FakeEngine("vault-a", "source")
            val dao = FakeStateDao()
            val sync = coordinator(root, source, dao)
            val remotePath = "vaults/main.mdbx"
            sync.publishBootstrap(1L, remotePath, transport)
            source.queuePages("c1", "c2", "c3")
            assertTrue(runCatching { sync.synchronize(1L, remotePath, transport) }.isFailure)
            val interrupted = MdbxSyncStateStore(dao).read(1L)
            assertEquals(1u, interrupted.exportResume?.nextSegmentIndex)
            assertEquals(1u, interrupted.pendingSegment?.segmentIndex)

            val report = coordinator(root, source, dao).synchronize(1L, remotePath, transport)
            assertEquals(2, report.uploadedSegments)
            val paths = transport.writeOrder.filter { it.endsWith(".mdbxsync") }
            assertEquals(3, paths.size)
            assertEquals(1, paths.map { it.substringBeforeLast('/') }.distinct().size)
            assertEquals("c3", MdbxSyncStateStore(dao).read(1L).exportCheckpoint?.commitInventory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun arrivingSegmentZeroInitializesPreviouslyGappedStreamFromAuthenticatedBase() = runBlocking {
        val root = tempDirectory("mdbx2-gap-recovery")
        try {
            val transport = MemoryTransport()
            val engine = FakeEngine("vault-a", "receiver").apply { requireParents = true }
            val sync = coordinator(root, engine, FakeStateDao())
            val remotePath = "vaults/main.mdbx"
            sync.registerDownloadedBootstrap(1L, remotePath)
            publishFixtureSegment(root, transport, remotePath, "a-child", "c2", "c3", sequence = 1)
            assertEquals(1, sync.synchronize(1L, remotePath, transport).blockedStreams)
            publishFixtureSegment(root, transport, remotePath, "a-child", "c1", "c2")
            publishFixtureSegment(root, transport, remotePath, "z-parent", "c0", "c1")

            val report = sync.synchronize(1L, remotePath, transport)
            assertEquals(0, report.blockedStreams)
            assertEquals("c3", engine.checkpoint().commitInventory)
        } finally {
            root.deleteRecursively()
        }
    }

    private suspend fun publishFixtureSegment(
        root: File,
        transport: MemoryTransport,
        remotePath: String,
        deviceId: String,
        base: String,
        result: String,
        sequence: Int = 0
    ) {
        val file = File(root, "$deviceId-$sequence.mdbxsync")
        file.writeText(listOf("vault-a", deviceId, "transfer-$deviceId", sequence, base, "d$base", result, "d$result").joinToString("|"))
        transport.writeFrom(MdbxRemoteSyncPaths.segmentPath(remotePath, deviceId, "transfer-$deviceId", sequence.toUInt(),
            MdbxRemoteSyncPaths.sha256Hex(file)), file, MdbxRemoteWriteMode.CREATE_ONLY)
    }

    private fun coordinator(
        root: File,
        engine: Mdbx2SyncEngine,
        dao: FakeStateDao
    ): Mdbx2RemoteSyncCoordinator = Mdbx2RemoteSyncCoordinator(
        rootDirectory = File(root, engine.deviceId),
        sessions = object : Mdbx2SyncSessionProvider {
            override suspend fun <T> withSession(
                databaseId: Long,
                block: suspend (Mdbx2SyncEngine) -> T
            ): T = block(engine)
        },
        stateStore = MdbxSyncStateStore(dao)
    )

    private fun tempDirectory(prefix: String): File =
        File.createTempFile(prefix, "").also { it.delete(); it.mkdirs() }

    private class FakeStateDao : MdbxSyncStateDao {
        private val values = ConcurrentHashMap<Long, MdbxSyncStateEntity>()

        override suspend fun get(databaseId: Long): MdbxSyncStateEntity? = values[databaseId]
        override suspend fun upsert(state: MdbxSyncStateEntity) { values[state.databaseId] = state }
        override suspend fun delete(databaseId: Long) { values.remove(databaseId) }
    }

    private class MemoryTransport : MdbxRemoteTransport {
        private val files = linkedMapOf<String, ByteArray>()
        private val directories = linkedSetOf<String>()
        val writeOrder = mutableListOf<String>()
        val statPaths = mutableListOf<String>()
        val listPaths = mutableListOf<String>()
        val segmentReads = mutableMapOf<String, Int>()
        var failNextSegmentWrite: Boolean = false
        var failNextBlobRead: Boolean = false
        var rejectSegmentWrites: Boolean = false
        var blobReadCount: Int = 0
        var failOnSegmentWriteNumber: Int? = null
        private var segmentWriteAttempts = 0

        override suspend fun testConnection() = Unit

        override suspend fun stat(path: String): MdbxRemoteObject? {
            val normalized = MdbxRemoteSyncPaths.normalizePath(path)
            statPaths += normalized
            files[normalized]?.let { return MdbxRemoteObject(normalized, false, it.size.toLong(), normalized) }
            if (normalized in directories) return MdbxRemoteObject(normalized, true)
            return null
        }

        override suspend fun list(path: String?): List<MdbxRemoteObject> {
            val normalized = path?.let(MdbxRemoteSyncPaths::normalizePath).orEmpty()
            listPaths += normalized
            val prefix = if (normalized.isBlank()) "" else "$normalized/"
            val children = linkedSetOf<String>()
            files.keys.filter { it.startsWith(prefix) }.forEach { child ->
                val suffix = child.removePrefix(prefix)
                children += suffix.substringBefore('/')
            }
            directories.filter { it.startsWith(prefix) }.forEach { child ->
                val suffix = child.removePrefix(prefix)
                if (suffix.isNotBlank()) children += suffix.substringBefore('/')
            }
            return children.map { name ->
                val childPath = if (normalized.isBlank()) name else "$normalized/$name"
                val directory = childPath in directories || files.keys.any { it.startsWith("$childPath/") }
                val bytes = files[childPath]
                MdbxRemoteObject(childPath, directory, bytes?.size?.toLong(), childPath)
            }.sortedBy(MdbxRemoteObject::path)
        }

        override suspend fun ensureDirectory(path: String) {
            val normalized = MdbxRemoteSyncPaths.normalizePath(path)
            var current = ""
            normalized.split('/').forEach { part ->
                current = if (current.isBlank()) part else "$current/$part"
                directories += current
            }
        }

        override suspend fun readTo(path: String, destination: File) {
            val normalized = MdbxRemoteSyncPaths.normalizePath(path)
            if (normalized.endsWith(".mdbxsync")) segmentReads[normalized] = (segmentReads[normalized] ?: 0) + 1
            if ("/blobs/" in normalized) blobReadCount += 1
            if (failNextBlobRead && "/blobs/" in normalized) {
                failNextBlobRead = false
                throw IOException("simulated Blob download interruption")
            }
            val bytes = files[normalized]
                ?: throw IOException("missing remote object")
            destination.parentFile?.mkdirs()
            destination.writeBytes(bytes)
        }

        override suspend fun writeFrom(
            path: String,
            source: File,
            mode: MdbxRemoteWriteMode,
            expectedVersion: String?
        ): MdbxRemoteObject {
            val normalized = MdbxRemoteSyncPaths.normalizePath(path)
            if (normalized.endsWith(".mdbxsync")) {
                segmentWriteAttempts++
                if (segmentWriteAttempts == failOnSegmentWriteNumber) {
                    throw IOException("simulated paged publication interruption")
                }
            }
            if (rejectSegmentWrites && normalized.endsWith(".mdbxsync")) {
                throw IOException("immutable collision")
            }
            if (failNextSegmentWrite && normalized.endsWith(".mdbxsync")) {
                failNextSegmentWrite = false
                throw IOException("simulated interruption")
            }
            val bytes = source.readBytes()
            val existing = files[normalized]
            if (mode == MdbxRemoteWriteMode.CREATE_ONLY && existing != null) {
                if (existing.contentEquals(bytes)) {
                    return MdbxRemoteObject(normalized, false, bytes.size.toLong(), normalized)
                }
                throw IOException("immutable collision")
            }
            files[normalized] = bytes
            writeOrder += normalized
            ensureDirectory(normalized.substringBeforeLast('/', "_root_"))
            return MdbxRemoteObject(normalized, false, bytes.size.toLong(), normalized)
        }
    }

    private class FakeEngine(
        override val vaultId: String,
        override val deviceId: String
    ) : Mdbx2SyncEngine {
        private var token = "c0"
        private var auditRevision = 0
        private var nextIndex = 0u
        private val transferId = "transfer-$deviceId"
        private val blobSizes = linkedMapOf<String, ULong>()
        private val blobContents = linkedMapOf<String, ByteArray>()
        private val blobWrites = linkedMapOf<String, ByteArrayOutputStream>()
        private val knownCommits = mutableSetOf("c0")
        var verifyDivergentInterval = false
        var requireParents = false
        var requireState = false
        private val queuedPages = ArrayDeque<String>()
        private var paginating = false
        private var pageGeneration = 0

        fun advance(nextToken: String) { token = nextToken; knownCommits += nextToken }

        fun recordReadAudit() { auditRevision++ }

        fun queuePages(vararg tokens: String) {
            paginating = true
            queuedPages.addAll(tokens)
            advance(tokens.last())
        }

        fun addAvailableBlob(bytes: ByteArray): String {
            val blobId = sha256Hex(bytes)
            blobSizes[blobId] = bytes.size.toULong()
            blobContents[blobId] = bytes.copyOf()
            return blobId
        }

        fun expectBlob(blobId: String, totalSize: ULong) {
            blobSizes[blobId] = totalSize
            blobContents.remove(blobId)
        }

        override suspend fun checkpoint(): MdbxSyncCheckpointState =
            MdbxSyncCheckpointState(token, if (auditRevision == 0) "d$token" else "d$token-audit-$auditRevision")

        override suspend fun createBootstrap(destination: File): Mdbx2BootstrapInfo {
            check(!destination.exists()) { "Bootstrap destination must be unpublished" }
            destination.writeText("bootstrap:$vaultId:$token")
            return Mdbx2BootstrapInfo(vaultId, checkpoint(), destination.length().toULong())
        }

        override suspend fun exportSegment(
            destination: File,
            base: MdbxSyncCheckpointState,
            resume: takagi.ru.monica.data.MdbxSyncResumeState?,
            pageSize: UInt
        ): Mdbx2SegmentInfo {
            check(!destination.exists()) { "Segment destination must be unpublished" }
            val index = if (paginating) resume?.nextSegmentIndex ?: 0u else nextIndex++
            val generation = if (paginating) resume?.transferId ?: "pages-$deviceId-${pageGeneration++}" else transferId
            val result = if (paginating) {
                val nextToken = queuedPages.removeFirst()
                MdbxSyncCheckpointState(nextToken, "d$nextToken")
            } else checkpoint()
            val payload = listOf(
                vaultId, deviceId, generation, index,
                base.commitInventory, base.deltaInventory,
                result.commitInventory, result.deltaInventory,
                !paginating || queuedPages.isEmpty()
            ).joinToString("|")
            destination.writeText(payload)
            return segmentInfo(destination, payload)
        }

        override suspend fun inspectSegment(source: File): Mdbx2SegmentInfo =
            segmentInfo(source, source.readText())

        override suspend fun applySegment(
            source: File,
            expectedBase: MdbxSyncCheckpointState,
            expectedResume: takagi.ru.monica.data.MdbxSyncResumeState?
        ): Mdbx2SegmentApplyResult {
            val before = checkpoint()
            val info = inspectSegment(source)
            require(info.base == expectedBase)
            if (requireState && info.base.commitInventory !in knownCommits) {
                return Mdbx2SegmentApplyResult(expectedBase, expectedResume, 0u, 0u, 0u, 0u,
                    before, before, missingStateDependencies = true)
            }
            if (requireParents && info.base.commitInventory !in knownCommits) {
                return Mdbx2SegmentApplyResult(expectedBase, expectedResume, 0u, 0u, 0u, 2u, before, before)
            }
            token = info.result.commitInventory
            knownCommits += token
            val after = checkpoint()
            return Mdbx2SegmentApplyResult(
                info.result, info.nextResume, 1u, 0u, 0u, 0u, before, after,
                receivedOnly = verifyDivergentInterval || (before == info.base && after == info.result)
            )
        }

        override suspend fun listBlobReferences(cursor: String?, pageSize: UInt) =
            Mdbx2BlobReferencePage(
                items = blobSizes.entries.sortedBy { it.key }.map { (blobId, _) ->
                    Mdbx2BlobReference(
                        blobId = blobId,
                        totalSize = blobContents[blobId]?.size?.toULong(),
                        availability = if (blobContents.containsKey(blobId)) {
                            Mdbx2BlobAvailability.AVAILABLE
                        } else {
                            Mdbx2BlobAvailability.MISSING
                        }
                    )
                },
                nextCursor = null
            )
        override suspend fun hasBlob(blobId: String, totalSize: ULong) = blobSession.hasBlob(blobId, totalSize)

        override suspend fun <T> withBlobTransfer(block: suspend (Mdbx2BlobTransferSession) -> T): T = block(blobSession)

        private val blobSession = object : Mdbx2BlobTransferSession {
            override fun hasBlob(blobId: String, totalSize: ULong) =
                blobContents[blobId]?.size?.toULong() == totalSize
            override fun readBlobChunk(
                blobId: String,
                totalSize: ULong,
                offset: ULong,
                maxBytes: UInt
            ): Mdbx2BlobChunk {
                val bytes = blobContents[blobId] ?: error("missing fake Blob")
                require(bytes.size.toULong() == totalSize)
                val start = offset.toInt()
                val end = minOf(bytes.size, start + maxBytes.toInt())
                return Mdbx2BlobChunk(
                    blobId = blobId,
                    totalSize = totalSize,
                    offset = offset,
                    ciphertext = bytes.copyOfRange(start, end),
                    isLast = end == bytes.size
                )
            }
            override fun writeBlobChunk(
                blobId: String,
                totalSize: ULong,
                offset: ULong,
                ciphertext: ByteArray,
                finalize: Boolean
            ) {
                val output = blobWrites.getOrPut(blobId) { ByteArrayOutputStream() }
                require(output.size().toULong() == offset)
                output.write(ciphertext)
                if (finalize) {
                    val bytes = output.toByteArray()
                    require(bytes.size.toULong() == totalSize)
                    require(sha256Hex(bytes) == blobId)
                    blobContents[blobId] = bytes
                    blobWrites.remove(blobId)
                }
            }
            override fun acquireBlobLease(blobId: String, ownerId: String, nowUnixSecs: Long, ttlSecs: Long) = Unit
            override fun releaseBlobLease(blobId: String, ownerId: String) = Unit
            override fun abortBlobTransfer(blobId: String, ownerId: String) {
                blobWrites.remove(blobId)
            }
        }

        private fun segmentInfo(file: File, payload: String): Mdbx2SegmentInfo {
            val parts = payload.split('|')
            require(parts.size in 8..9)
            val base = MdbxSyncCheckpointState(parts[4], parts[5])
            val result = MdbxSyncCheckpointState(parts[6], parts[7])
            val digest = MdbxRemoteSyncPaths.sha256Hex(file)
            val isLast = parts.getOrNull(8)?.toBoolean() ?: true
            return Mdbx2SegmentInfo(
                vaultId = parts[0],
                sourceDeviceId = parts[1],
                transferId = parts[2],
                segmentIndex = parts[3].toUInt(),
                isLast = isLast,
                base = base,
                result = result,
                nextResume = if (isLast) null else MdbxSyncResumeState(parts[2], parts[3].toUInt() + 1u, digest),
                commitCount = 1u,
                deltaCount = 1u,
                payloadSha256Hex = digest,
                fileSizeBytes = file.length().toULong()
            )
        }

        private fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
