package takagi.ru.monica.keepass

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.decode
import app.keemobile.kotpass.database.encode
import app.keemobile.kotpass.database.header.KdfParameters
import app.keemobile.kotpass.database.modifiers.modifyParentGroup
import app.keemobile.kotpass.models.Entry
import app.keemobile.kotpass.models.EntryFields
import app.keemobile.kotpass.models.EntryValue
import app.keemobile.kotpass.models.Meta
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.sync.KEEPASS_REMOTE_SYNC_DEDUPE_KEY
import takagi.ru.monica.sync.SyncKey
import takagi.ru.monica.sync.SyncPhase
import takagi.ru.monica.sync.SyncRequest
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskAwaitResult
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.sync.SyncTrigger
import takagi.ru.monica.ui.password.design.isCurrentForKeePass
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.utils.KeePassWorkingCopyJournal
import takagi.ru.monica.workers.KeePassRemoteUploadWorker
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Real Room, KDBX codec and WebDAV HTTP requests; all records and endpoints are synthetic. */
@RunWith(AndroidJUnit4::class)
class KeePassConflictMergeInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val room = PasswordDatabase.getDatabase(context)
    private val dao = room.localKeePassDatabaseDao()
    private val pending = room.keepassPendingChangeDao()

    @Test fun unlockFindsReplacedFileEvenWhenRoomStillReportsInSync() = runBlocking {
        scenario {
            startInSync()
            val save = interruptPasswordSave()
            assertFalse(room.keepassRemoteSyncStateDao().getState(id)!!.hasLocalChanges)
            KeePassRemoteUploadWorker.enqueueIfPending(context)
            withTimeout(15000) {
                room.keepassRemoteSyncStateDao().getStateFlow(id).first {
                    it?.workingHash == save.targetHash && !it.hasLocalChanges
                }
            }
            assertFalse(service.flushPendingRemoteUpload(id))
            assertFalse(KeePassWorkingCopyJournal.exists(context, id))
            assertEquals(1, remote.putConditions.size)
            assertArrayEquals(working.readBytes(), remote.bytes)
            assertEquals(2, decode(remote.bytes).content.group.entries.size)
            assertEquals(save.changes.single(), pending.getByChangeId(id, save.changes.single().changeId)!!.toChangeSet())
        }
    }

    @Test fun interruptedBeforeReplacementDoesNotQueueAnEditOrWriteRemote() = runBlocking {
        scenario {
            startInSync()
            interruptPasswordSave(replace = false)
            assertFalse(service.flushPendingRemoteUpload(id))
            assertFalse(KeePassWorkingCopyJournal.exists(context, id))
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
            assertTrue(remote.putConditions.isEmpty())
            assertArrayEquals(working.readBytes(), remote.bytes)
        }
    }

    @Test fun manualSyncAfterInterruptedCommitPreservesBothSidesOfConflict() = runBlocking {
        scenario {
            val otherClient = remote.bytes
            startInSync()
            val save = interruptPasswordSave()
            remote.bytes = otherClient
            assertTrue(service.syncRemoteDatabase(id).isFailure)
            assertEquals(KeePassSyncStatus.CONFLICT, dao.getDatabaseById(id)!!.lastSyncStatus)
            assertFalse(service.flushPendingRemoteUpload(id))
            assertEquals(save.changes, pending.getUnfinishedChangesByDatabase(id).map { it.toChangeSet() })
            assertEquals(save.targetHash, KeePassSourceSafety.revisionOf(working).sha256)
            assertArrayEquals(otherClient, remote.bytes)
            assertTrue(remote.putConditions.isEmpty())
        }
    }

    @Test fun unknownRevisionAndChangedRemoteBindingRetainTheInterruptedSave() = runBlocking {
        scenario {
            startInSync()
            val save = interruptPasswordSave()
            val target = working.readBytes()
            working.writeBytes(encode(base))
            assertTrue(runCatching { service.flushPendingRemoteUpload(id) }.isFailure)
            working.writeBytes(target)
            val sources = room.keepassRemoteSourceDao()
            val source = sources.getSourceById(dao.getDatabaseById(id)!!.sourceId!!)!!
            sources.updateSource(source.copy(remotePath = "elsewhere.kdbx"))
            assertTrue(service.syncRemoteDatabase(id).isFailure)
            assertEquals(save, journal.read(id))
            assertFalse(room.keepassRemoteSyncStateDao().getState(id)!!.hasLocalChanges)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
            assertTrue(remote.putConditions.isEmpty())
        }
    }

    @Test fun staleJournalAfterRoomCommitIsIdempotent() = runBlocking {
        scenario {
            startInSync()
            val save = interruptPasswordSave()
            service.recoverWorkingCopy(id)
            journal.prepare(save)
            service.recoverWorkingCopy(id)
            assertEquals(save.changes, pending.getUnfinishedChangesByDatabase(id).map { it.toChangeSet() })
            assertFalse(KeePassWorkingCopyJournal.exists(context, id))
            assertTrue(service.flushPendingRemoteUpload(id))
            assertFalse(service.flushPendingRemoteUpload(id))
            assertEquals(1, remote.putConditions.size)
        }
    }

    @Test fun passwordAddedDuringRemoteComparisonSurvivesAndUploadsOnce() = runBlocking {
        scenario {
            startInSync()
            val blocked = CountDownLatch(1)
            val release = CountDownLatch(1)
            remote.onRead = {
                blocked.countDown()
                check(release.await(15, TimeUnit.SECONDS))
            }
            val sync = async(Dispatchers.IO) { service.syncRemoteDatabase(id).getOrThrow() }
            try {
                assertTrue(blocked.await(5, TimeUnit.SECONDS))
                val registration = requireNotNull(dao.getDatabaseById(id))
                assertEquals(KeePassSyncStatus.SYNCING, registration.lastSyncStatus)
                assertTrue(registration.passwordWriteAvailability().canOperate)
                withTimeout(5000) { addPassword("during comparison") }
                assertEquals(2, decode(working.readBytes()).content.group.entries.size)
                assertTrue(remote.putConditions.isEmpty())
            } finally { release.countDown() }
            sync.await()
            assertArrayEquals(working.readBytes(), remote.bytes)
            assertEquals(1, remote.putConditions.size)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
        }
    }

    @Test fun anotherSaveDuringReadbackIsNotAcknowledgedByTheFirstUpload() = runBlocking {
        scenario {
            startInSync()
            val blocked = CountDownLatch(1)
            val release = CountDownLatch(1)
            remote.onRead = {
                if (remote.putConditions.size == 1) {
                    blocked.countDown()
                    check(release.await(15, TimeUnit.SECONDS))
                }
            }
            try {
                addPassword("first")
                assertTrue(blocked.await(10, TimeUnit.SECONDS))
                withTimeout(5000) { addPassword("second") }
                assertEquals(3, decode(working.readBytes()).content.group.entries.size)
                assertEquals(2, decode(remote.bytes).content.group.entries.size)
                assertTrue(requireNotNull(room.keepassRemoteSyncStateDao().getState(id)).hasLocalChanges)
            } finally { release.countDown() }
            withTimeout(25000) {
                room.keepassRemoteSyncStateDao().getStateFlow(id).first { it?.hasLocalChanges == false }
            }
            assertArrayEquals(working.readBytes(), remote.bytes)
            assertEquals(listOf("\"revision-1\"", "\"revision-2\""), remote.putConditions)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
        }
    }

    @Test fun passwordSaveDuringComparePreservesConcurrentRemoteEditForReview() = runBlocking {
        scenario {
            val otherClient = remote.bytes
            startInSync()
            remote.bytes = otherClient
            val blocked = CountDownLatch(1)
            val release = CountDownLatch(1)
            remote.onRead = {
                blocked.countDown()
                check(release.await(15, TimeUnit.SECONDS))
            }
            val sync = async(Dispatchers.IO) { service.syncRemoteDatabase(id) }
            try {
                assertTrue(blocked.await(5, TimeUnit.SECONDS))
                withTimeout(5000) { addPassword("for review") }
            } finally { release.countDown() }
            assertTrue(sync.await().isFailure)
            assertFalse(service.flushPendingRemoteUpload(id))
            assertEquals(KeePassSyncStatus.CONFLICT, dao.getDatabaseById(id)!!.lastSyncStatus)
            assertTrue(remote.putConditions.isEmpty())
            assertArrayEquals(otherClient, remote.bytes)
            assertEquals(2, decode(working.readBytes()).content.group.entries.size)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isNotEmpty())
        }
    }

    @Test fun manualSyncAfterLostReadbackSettlesTheAlreadyUploadedSave() = runBlocking {
        recoverLostReadback { service.syncRemoteDatabase(id).getOrThrow() }
    }

    @Test fun lostReadbackLeavesLocalSavePendingAndRetryDoesNotDuplicateTheWrite() = runBlocking {
        recoverLostReadback { service.flushPendingRemoteUpload(id) }
    }

    private suspend fun recoverLostReadback(retry: suspend Fixture.() -> Unit) {
        scenario {
            startInSync()
            remote.failReadAfterWrite = true
            addPassword("lost receipt")
            val states = room.keepassRemoteSyncStateDao()
            val failed = withTimeout(15000) {
                states.getStateFlow(id).first { it?.syncPhase == KeePassSyncPhase.FAILED }
            }
            assertTrue(requireNotNull(failed).hasLocalChanges)
            assertEquals(2, decode(working.readBytes()).content.group.entries.size)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isNotEmpty())
            remote.failReadAfterWrite = false
            KeePassKdbxService.invalidateProcessCache(id)
            retry()
            assertEquals(1, remote.putConditions.size)
            assertArrayEquals(working.readBytes(), remote.bytes)
            assertFalse(requireNotNull(states.getState(id)).hasLocalChanges)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
        }
    }

    @Test fun failedRefreshOfAnExistingConflictKeepsBothCopiesAndBlocksUploads() = runBlocking {
        scenario {
            val local = working.readBytes()
            val peer = remote.bytes.copyOf()
            remote.failRead = true
            assertTrue(service.syncRemoteDatabase(id).isFailure)
            remote.failRead = false
            assertEquals(KeePassSyncPhase.CONFLICT, room.keepassRemoteSyncStateDao().getState(id)?.syncPhase)
            assertEquals(KeePassSyncStatus.CONFLICT, dao.getDatabaseById(id)?.lastSyncStatus)
            assertFalse(service.flushPendingRemoteUpload(id))
            assertTrue(remote.putConditions.isEmpty())
            assertArrayEquals(local, working.readBytes())
            assertArrayEquals(peer, remote.bytes)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isNotEmpty())
        }
    }

    @Test fun failedUploadRecoversUsingRegisteredCredentialsButSkipsConflicts() = runBlocking {
        scenario {
            takagi.ru.monica.security.SessionManager.markUnlocked()
            remote.bytes = baseFile.readBytes()
            assertFalse(service.flushPendingRemoteUpload(id))
            assertTrue(remote.putConditions.isEmpty())
            val states = room.keepassRemoteSyncStateDao()
            states.insertState(requireNotNull(states.getState(id)).copy(
                syncPhase = KeePassSyncPhase.FAILED, remoteEtag = remote.etag, hasRemoteChanges = false
            ))
            dao.updateSyncStatus(id, KeePassSyncStatus.FAILED, "Synthetic failure", null)
            remote.onRead = {
                takagi.ru.monica.security.SessionManager.markLocked()
            }
            assertTrue(runCatching { service.flushPendingRemoteUpload(id) }.isFailure)
            assertFalse(service.flushPendingRemoteUpload(id))
            assertTrue(remote.putConditions.isEmpty())
            assertTrue(requireNotNull(states.getState(id)).hasLocalChanges)
            remote.onRead = null
            takagi.ru.monica.security.SessionManager.markUnlocked()
            // The unlock worker and an explicit flush can reach the same mutex in either order.
            service.flushPendingRemoteUpload(id)
            assertFalse(service.flushPendingRemoteUpload(id))
            assertEquals(listOf("\"revision-1\""), remote.putConditions)
            assertArrayEquals(working.readBytes(), remote.bytes)
            assertFalse(requireNotNull(states.getState(id)).hasLocalChanges)
            assertEquals(KeePassSyncStatus.IN_SYNC, dao.getDatabaseById(id)!!.lastSyncStatus)
        }
    }

    @Test fun lockDuringConflictResolutionRetainsBothCopies() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            val local = working.readBytes()
            val original = remote.bytes.copyOf()
            remote.onRead = {
                takagi.ru.monica.security.SessionManager.markLocked()
                takagi.ru.monica.security.SessionManager.markUnlocked()
            }
            assertTrue(resolve(review).isFailure)
            assertTrue(remote.putConditions.isEmpty())
            assertArrayEquals(local, working.readBytes())
            assertArrayEquals(original, remote.bytes)
            assertFalse(service.isDatabaseUnlocked(id))
            assertEquals(KeePassSyncStatus.CONFLICT, dao.getDatabaseById(id)!!.lastSyncStatus)
        }
    }

    @Test fun invalidWorkingCopyCannotReplaceTheOnlyReadableRemoteCopy() = runBlocking {
        scenario {
            takagi.ru.monica.security.SessionManager.markUnlocked()
            remote.bytes = baseFile.readBytes()
            val original = remote.bytes.copyOf()
            working.writeBytes(byteArrayOf(1, 2, 3))
            assertTrue(service.syncRemoteDatabase(id).isFailure)
            assertTrue(remote.putConditions.isEmpty())
            assertArrayEquals(original, remote.bytes)
            assertArrayEquals(original, baseFile.readBytes())
        }
    }

    @Test fun metadataOnlyChangeUploadsLocalCopyAndRepeatedSyncSkipsPut() = runBlocking {
        scenario {
            takagi.ru.monica.security.SessionManager.markUnlocked()
            remote.bytes = baseFile.readBytes()
            val local = working.readBytes()
            service.syncRemoteDatabase(id).getOrThrow()
            assertArrayEquals(local, remote.bytes)
            assertArrayEquals(local, baseFile.readBytes())
            assertEquals(KeePassSyncStatus.IN_SYNC, dao.getDatabaseById(id)!!.lastSyncStatus)
            remote.etag = "\"metadata-only\""
            service.syncRemoteDatabase(id).getOrThrow()
            assertEquals(listOf("\"revision-1\""), remote.putConditions)
            assertEquals(remote.etag, room.keepassRemoteSyncStateDao().getState(id)!!.remoteEtag)
        }
    }

    @Test fun currentMergeReadsRemoteAndKeepsBothClientsEntries() = runBlocking {
        scenario {
            takagi.ru.monica.security.SessionManager.markUnlocked()
            val localId = UUID.randomUUID()
            val remoteId = UUID.randomUUID()
            working.writeBytes(encode(base.modifyParentGroup { copy(entries = entries + entry("local-extra", "").copy(uuid = localId)) }))
            remote.bytes = encode(base.modifyParentGroup { copy(entries = entries + entry("remote-extra", "").copy(uuid = remoteId)) })
            val store = KeePassMonicaPasswordStore(service)
            store.refresh(id)
            store.mergeCurrentDatabase(id)
            val saved = decode(remote.bytes)
            assertEquals(setOf(localId, remoteId) + base.content.group.entries.single().uuid,
                saved.content.group.entries.map { it.uuid }.toSet())
            assertArrayEquals(remote.bytes, working.readBytes())
            assertArrayEquals(remote.bytes, baseFile.readBytes())
            assertEquals(listOf("\"revision-1\""), remote.putConditions)
            assertEquals(KeePassSyncStatus.IN_SYNC, dao.getDatabaseById(id)!!.lastSyncStatus)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
        }
    }

    @Test fun currentMergeRejectsAThirdClientWriteAndPreservesLocalCopy() = runBlocking {
        scenario {
            takagi.ru.monica.security.SessionManager.markUnlocked()
            val store = KeePassMonicaPasswordStore(service)
            store.refresh(id)
            val before = working.readBytes()
            val remoteBefore = remote.bytes.copyOf()
            remote.raceOnPut = true
            assertTrue(runCatching { store.mergeCurrentDatabase(id) }.isFailure)
            assertArrayEquals(before, working.readBytes())
            assertArrayEquals(remoteBefore, remote.bytes)
            assertFalse(pending.getUnfinishedChangesByDatabase(id).isEmpty())
            assertTrue(store.isDatabaseAvailable(id))
        }
    }

    @Test fun independentFieldsMergeAndSyncStatusAndPendingQueueFinishTogether() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            assertEquals(0, review.snapshot.ambiguousCount)
            val result = resolve(review).getOrThrow()
            assertEquals(0, result.conflictCopyCount)
            assertEquals(2, result.retainedRecoveryCopies)
            val merged = decode(working.readBytes()).content.group.entries.single()
            assertEquals("local-user", merged.fields.getValue("UserName").content)
            assertEquals("remote-note", merged.fields.getValue("Notes").content)
            assertEquals(PASSKEY_METADATA, merged.fields.getValue("MonicaPasskey").content)
            assertTrue(merged.fields.getValue("MonicaPasskey") is EntryValue.Encrypted)
            assertArrayEquals(working.readBytes(), baseFile.readBytes())
            assertArrayEquals(working.readBytes(), remote.bytes)
            assertEquals(listOf("\"revision-1\""), remote.putConditions)
            val registration = dao.getDatabaseById(id)!!
            assertEquals(KeePassSyncStatus.IN_SYNC, registration.lastSyncStatus)
            assertNull(registration.lastSyncError)
            assertNotNull(registration.lastSyncedAt)
            val state = room.keepassRemoteSyncStateDao().getState(id)!!
            assertFalse(state.hasLocalChanges)
            assertFalse(state.hasRemoteChanges)
            assertEquals(KeePassSourceSafety.revisionOf(working).sha256, state.baseHash)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
            assertEquals(KeePassPendingChange.STATUS_COMPLETED, pending.getByChangeId(id, "fixture-change")!!.status)
            assertTrue(service.listRecoveryCopies(id).all { it.verified })
            assertTrue(service.syncRemoteDatabase(id).isSuccess)
            assertEquals(1, remote.putConditions.size)
        }
    }

    @Test fun disputedFieldsCannotBypassReviewWithAnEmptySelection() = runBlocking {
        scenario {
            remote.bytes = encode(base.modifyParentGroup { copy(entries = listOf(entry("remote-user", "remote-note"))) })
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            assertTrue(resolve(review).isFailure)
            assertTrue(remote.putConditions.isEmpty())
            val disputedField = review.snapshot.items.flatMap { it.details }.single { it.label == "UserName" }
            service.resolveCurrentRemoteConflict(id, KeePassConflictDecision.MERGE,
                review.localRevision.sha256, review.remoteRevision.sha256,
                mapOf(disputedField.id to KeePassConflictResolutionSide.REMOTE)).getOrThrow()
            val merged = decode(working.readBytes()).content.group.entries.single()
            assertEquals("remote-user", merged.fields.getValue("UserName").content)
            assertEquals("remote-note", merged.fields.getValue("Notes").content)
        }
    }

    @Test fun aLocalEditAfterReviewCannotBeOverwritten() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            val newer = encode(base.modifyParentGroup { copy(entries = listOf(entry("new-local-user", "base-note"))) })
            working.writeBytes(newer)
            KeePassKdbxService.invalidateProcessCache(id)
            assertTrue(resolve(review).isFailure)
            assertArrayEquals(newer, working.readBytes())
            assertTrue(remote.putConditions.isEmpty())
        }
    }

    @Test fun aRemoteEditAfterReviewPreventsAllWritesAndRetainsPendingChanges() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            remote.bytes = encode(base.modifyParentGroup { copy(entries = listOf(entry("new-remote-user", "new-note"))) })
            remote.etag = "\"revision-2\""
            val original = working.readBytes()
            assertTrue(resolve(review).isFailure)
            assertArrayEquals(original, working.readBytes())
            assertEquals(0, remote.putConditions.size)
            assertEquals(KeePassPendingChange.STATUS_BLOCKED, pending.getByChangeId(id, "fixture-change")!!.status)
        }
    }

    @Test fun aChangeBetweenVersionCheckAndPutIsRejectedByTheServer() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            val original = working.readBytes()
            val originalBase = baseFile.readBytes()
            remote.raceOnPut = true
            assertTrue(resolve(review).isFailure)
            assertEquals(listOf("\"revision-1\""), remote.putConditions)
            assertEquals("\"racing-device\"", remote.etag)
            assertArrayEquals(original, working.readBytes())
            assertArrayEquals(originalBase, baseFile.readBytes())
            assertEquals(KeePassSyncStatus.CONFLICT, dao.getDatabaseById(id)!!.lastSyncStatus)
            assertEquals(KeePassPendingChange.STATUS_BLOCKED, pending.getByChangeId(id, "fixture-change")!!.status)
            assertEquals(2, service.listRecoveryCopies(id).size)
        }
    }

    @Test fun aConditionalFailureIsVisibleUntilManualResolutionSucceeds() = runBlocking {
        scenario {
            remote.bytes = baseFile.readBytes()
            val state = room.keepassRemoteSyncStateDao().getState(id)!!
            room.keepassRemoteSyncStateDao().insertState(state.copy(remoteEtag = remote.etag))
            remote.raceOnPut = true
            val key = SyncKey(KEEPASS_REMOTE_SYNC_DEDUPE_KEY)
            val request = SyncRequest(UUID.randomUUID().toString(), SyncTarget.KeePassDatabase(id),
                SyncTrigger.MANUAL, System.currentTimeMillis(), dedupeKey = key)
            val result = SyncTaskRunner.requestAndAwait(request) { service.syncRemoteDatabase(id).getOrThrow() }
            assertTrue(result is SyncTaskAwaitResult.Failed)
            assertEquals(KeePassSyncStatus.CONFLICT, dao.getDatabaseById(id)!!.lastSyncStatus)
            val tasks = SyncTaskRunner.observe(key).filterNotNull()
            val failure = withTimeout(5_000) { tasks.first { it.lastFinishedAtMillis != null } }
            assertTrue(failure.phase == SyncPhase.CONFLICT || failure.phase == SyncPhase.FAILED)
            assertTrue(failure.isCurrentForKeePass(id, state.lastSuccessAt))

            remote.raceOnPut = false
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            resolve(review, KeePassConflictDecision.USE_REMOTE).getOrThrow()
            val resolved = dao.getDatabaseById(id)!!
            assertEquals(KeePassSyncStatus.IN_SYNC, resolved.lastSyncStatus)
            val successAt = requireNotNull(room.keepassRemoteSyncStateDao().getState(id)?.lastSuccessAt)
            assertEquals(resolved.lastSyncedAt, successAt)
            assertFalse(tasks.first().isCurrentForKeePass(id, successAt))
            assertTrue(failure.copy(lastFinishedAtMillis = successAt + 1).isCurrentForKeePass(id, successAt))
            assertFalse(failure.isCurrentForKeePass(id + 1, null))
        }
    }

    @Test fun lostWriteVerificationKeepsLocalCopiesAndCanBeReviewedAgain() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            val original = working.readBytes()
            val originalBase = baseFile.readBytes()
            remote.failReadAfterWrite = true
            assertTrue(resolve(review).isFailure)
            assertArrayEquals(original, working.readBytes())
            assertArrayEquals(originalBase, baseFile.readBytes())
            assertEquals(KeePassPendingChange.STATUS_BLOCKED, pending.getByChangeId(id, "fixture-change")!!.status)
            remote.failReadAfterWrite = false
            val refreshed = service.inspectCurrentRemoteConflict(id).getOrThrow()
            assertNotEquals(review.remoteRevision, refreshed.remoteRevision)
            assertTrue(resolve(refreshed).isSuccess)
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
        }
    }

    @Test fun wholeRemoteChoiceDoesNotUploadAndCancelsOnlyThisDatabasesReviewedChanges() = runBlocking {
        scenario {
            val review = service.inspectCurrentRemoteConflict(id).getOrThrow()
            assertTrue(resolve(review, KeePassConflictDecision.USE_REMOTE).isSuccess)
            assertArrayEquals(remote.bytes, working.readBytes())
            assertTrue(remote.putConditions.isEmpty())
            assertEquals(KeePassPendingChange.STATUS_CANCELLED, pending.getByChangeId(id, "fixture-change")!!.status)
            assertEquals(KeePassSyncStatus.IN_SYNC, dao.getDatabaseById(id)!!.lastSyncStatus)
        }
    }

    @Test fun settlementDoesNotConsumeOtherDatabasesOrNewChanges() = runBlocking {
        scenario {
            val otherId = dao.insertDatabase(LocalKeePassDatabase(name = "Other synthetic database", filePath = "unused"))
            try {
                listOf(KeePassPendingChange.STATUS_PENDING, KeePassPendingChange.STATUS_IN_PROGRESS, KeePassPendingChange.STATUS_FAILED)
                    .forEach { status -> pending.insert(change(id, status).copy(status = status, lastError = "old failure", nextAttemptAt = 999999)) }
                val foreignId = pending.insert(change(otherId, "foreign"))
                val reviewedIds = pending.getUnfinishedChangesByDatabase(id).map { it.id }
                pending.insert(change(id, "created-later"))
                pending.settleConflictChanges(id, reviewedIds + foreignId, false, 12345)
                assertEquals(KeePassPendingChange.STATUS_COMPLETED, pending.getByChangeId(id, "fixture-change")!!.status)
                assertEquals(KeePassPendingChange.STATUS_BLOCKED, pending.getByChangeId(otherId, "foreign")!!.status)
                assertEquals(KeePassPendingChange.STATUS_BLOCKED, pending.getByChangeId(id, "created-later")!!.status)
                listOf(KeePassPendingChange.STATUS_PENDING, KeePassPendingChange.STATUS_IN_PROGRESS, KeePassPendingChange.STATUS_FAILED)
                    .forEach { status ->
                        val completed = pending.getByChangeId(id, status)!!
                        assertEquals(KeePassPendingChange.STATUS_COMPLETED, completed.status)
                        assertEquals(12345L, completed.completedAt)
                        assertNull(completed.lastError)
                        assertNull(completed.nextAttemptAt)
                    }
                pending.settleConflictChanges(id, reviewedIds, true, 23456)
                assertEquals(KeePassPendingChange.STATUS_COMPLETED, pending.getByChangeId(id, "fixture-change")!!.status)
            } finally {
                pending.deleteByDatabase(otherId)
                dao.deleteDatabaseById(otherId)
            }
        }
    }

    @Test fun largePendingQueuesCanBeSettledWithoutExceedingSqlParameterLimits() = runBlocking {
        scenario {
            room.withTransaction {
                repeat(1100) { pending.insert(change(id, "batch-$it")) }
                val repository = KeePassPendingChangeRepository(pending)
                val reviewed = repository.getUnfinishedChangesByDatabase(id).map { it.id }
                repository.settleConflictChanges(id, reviewed, false, 12345)
            }
            assertTrue(pending.getUnfinishedChangesByDatabase(id).isEmpty())
            assertEquals(KeePassPendingChange.STATUS_COMPLETED, pending.getByChangeId(id, "batch-1099")!!.status)
        }
    }

    internal suspend fun scenario(block: suspend Fixture.() -> Unit) {
        MockWebServer().use { server ->
            val fixture = Fixture(server)
            val restore = takagi.ru.monica.repository.Mdbx2RealWebDavInstrumentedTest()
                .configureLoopbackHttpFixture(context, "http://127.0.0.1/", UUID.randomUUID().toString())
            try {
                takagi.ru.monica.security.SessionManager.markUnlocked()
                fixture.initialize()
                fixture.block()
            } finally {
                try { fixture.close() } finally { restore() }
            }
        }
    }

    internal inner class Fixture(server: MockWebServer) {
        val root = File(context.filesDir, "keepass-conflict-test-${UUID.randomUUID()}").apply { mkdirs() }
        val working = File(root, "working.kdbx")
        val baseFile = File(root, "base.kdbx")
        private val security = SecurityManager(context)
        val service = KeePassKdbxService(context, dao, security)
        private val credentials = Credentials.from(EncryptedValue.fromString("Synthetic conflict test password"))
        private val entryId = UUID.randomUUID()
        val base: KeePassDatabase.Ver4x = KeePassDatabase.Ver4x.create(
            rootName = "Root", meta = Meta(generator = "Conflict fixture", name = "Conflict fixture"), credentials = credentials
        ).let { created ->
            val seed = when (val kdf = created.header.kdfParameters) {
                is KdfParameters.Aes -> kdf.seed
                is KdfParameters.Argon2 -> kdf.salt
            }
            created.copy(header = created.header.copy(kdfParameters = KdfParameters.Aes(rounds = 100U, seed = seed)))
        }.modifyParentGroup { copy(entries = listOf(entry("base-user", "base-note"))) } as KeePassDatabase.Ver4x
        val remote = Remote(encode(base.modifyParentGroup { copy(entries = listOf(entry("base-user", "remote-note"))) }))
        private val endpoint = server.url("/").toString()
        var id = 0L
        private var sourceId = 0L

        init { server.dispatcher = remote }

        suspend fun initialize() {
            working.writeBytes(encode(base.modifyParentGroup { copy(entries = listOf(entry("local-user", "base-note"))) }))
            baseFile.writeBytes(encode(base))
            sourceId = room.keepassRemoteSourceDao().insertSource(KeepassRemoteSource(
                providerType = KeePassRemoteProviderType.WEBDAV, displayName = "Synthetic WebDAV",
                remotePath = "fixture.kdbx", baseUrl = endpoint
            ))
            id = dao.insertDatabase(LocalKeePassDatabase(
                name = "Conflict fixture", filePath = working.relativeTo(context.filesDir).path,
                sourceType = KeePassDatabaseSourceType.REMOTE_WEBDAV, sourceId = sourceId,
                openMode = KeePassOpenMode.WORKING_COPY,
                workingCopyPath = working.relativeTo(context.filesDir).path,
                cacheCopyPath = baseFile.relativeTo(context.filesDir).path,
                encryptedPassword = security.encryptData("Synthetic conflict test password"),
                lastSyncStatus = KeePassSyncStatus.CONFLICT, lastSyncError = "Synthetic conflict"
            ))
            room.keepassRemoteSyncStateDao().insertState(KeepassRemoteSyncState(
                databaseId = id, remoteEtag = "\"base-revision\"",
                baseHash = KeePassSourceSafety.revisionOf(baseFile).sha256,
                workingHash = KeePassSourceSafety.revisionOf(working).sha256,
                hasLocalChanges = true, hasRemoteChanges = true, syncPhase = KeePassSyncPhase.CONFLICT
            ))
            pending.insert(change(id, "fixture-change"))
        }

        suspend fun startInSync(source: KeePassDatabase.Ver4x? = null) {
            pending.deleteByDatabase(id)
            if (source != null) baseFile.writeBytes(encode(source.copy(credentials = credentials)))
            remote.bytes = baseFile.readBytes()
            working.writeBytes(remote.bytes)
            val hash = KeePassSourceSafety.revisionOf(working).sha256
            room.keepassRemoteSyncStateDao().insertState(KeepassRemoteSyncState(
                databaseId = id, remoteEtag = remote.etag, baseHash = hash, workingHash = hash
            ))
            dao.updateSyncStatus(id, KeePassSyncStatus.IN_SYNC, null, System.currentTimeMillis())
        }

        val journal = KeePassWorkingCopyJournal(context, security)

        // Recreate the durable state on either side of rename with the Room transaction rolled back.
        suspend fun interruptPasswordSave(replace: Boolean = true): KeePassWorkingCopyJournal.Save {
            val change = KeePassChangeSet(databaseId = id, target = KeePassChangeTarget.PASSWORD,
                operation = KeePassChangeOperation.CREATE_ENTRY, entryUuid = UUID.randomUUID().toString(),
                baseFingerprint = null, entryPatch = KeePassEntryCreatePatch(
                    targetGroupUuid = base.content.group.uuid.toString(),
                    fields = listOf(KeePassFieldChange("Title", "Recovered entry"),
                        KeePassFieldChange("Password", "synthetic recovery value", true))))
            val target = encode(KeePassChangeSetApplier().apply(base, change).updatedDatabase)
            val save = KeePassWorkingCopyJournal.Save(id, service.workingBinding(dao.getDatabaseById(id)!!),
                KeePassSourceSafety.revisionOf(working).sha256, KeePassSourceSafety.revisionOf(target).sha256, listOf(change))
            journal.prepare(save)
            if (replace) working.writeBytes(target)
            KeePassKdbxService.invalidateProcessCache(id)
            return save
        }

        suspend fun addPassword(title: String) {
            val browser = service.openNativeBrowser(id).getOrThrow()
            val draft = KeePassMonicaPasswordDraft(UUID.randomUUID(), false, browser.rootGroup.identity.groupUuid,
                listOf(KeePassFieldChange("Title", title), KeePassFieldChange("Password", "synthetic", true)))
            service.saveMonicaPasswordDrafts(id, listOf(draft), emptySet(), browser.sourceRevision.sha256).getOrThrow()
        }

        fun entry(user: String, note: String) = Entry(uuid = entryId, fields = EntryFields.of(
            "Title" to EntryValue.Plain("Account"), "UserName" to EntryValue.Plain(user),
            "Notes" to EntryValue.Plain(note), "Password" to EntryValue.Encrypted(EncryptedValue.fromString("fixture-password")),
            "MonicaPasskey" to EntryValue.Encrypted(EncryptedValue.fromString(PASSKEY_METADATA))
        ))
        fun encode(database: KeePassDatabase): ByteArray = ByteArrayOutputStream().use { out -> database.encode(out); out.toByteArray() }
        fun decode(bytes: ByteArray): KeePassDatabase = bytes.inputStream().use { KeePassDatabase.decode(it, credentials) }
        suspend fun resolve(preview: KeePassRemoteConflictPreview, decision: KeePassConflictDecision = KeePassConflictDecision.MERGE) =
            service.resolveCurrentRemoteConflict(id, decision, preview.localRevision.sha256, preview.remoteRevision.sha256)

        suspend fun close() {
            if (id != 0L) {
                journal.complete(id)
                service.listRecoveryCopies(id).forEach { service.deleteRecoveryCopy(it).getOrThrow() }
                KeePassKdbxService.invalidateProcessCache(id)
                pending.deleteByDatabase(id)
                dao.deleteDatabaseById(id)
            }
            if (sourceId != 0L) room.keepassRemoteSourceDao().deleteSourceById(sourceId)
            check(root.canonicalFile.parentFile == context.filesDir.canonicalFile && root.name.startsWith("keepass-conflict-test-"))
            root.deleteRecursively()
        }
    }

    private fun change(databaseId: Long, changeId: String) = KeePassPendingChange.fromChangeSet(
        KeePassChangeSet(changeId = changeId, databaseId = databaseId, entryUuid = "fixture-entry",
            target = KeePassChangeTarget.PASSWORD, operation = KeePassChangeOperation.FIELD_PATCH,
            baseFingerprint = "fixture-fingerprint",
            fieldPatch = KeePassFieldChangePatch(managedScope = KeePassManagedFieldScope.PASSWORD,
                replacementFields = listOf(KeePassFieldChange("UserName", "local-user")),
                baseFields = listOf(KeePassFieldBaseValue("UserName", "base-user")))) ,
        status = KeePassPendingChange.STATUS_BLOCKED
    )

    internal class Remote(@Volatile var bytes: ByteArray) : Dispatcher() {
        @Volatile var etag = "\"revision-1\""
        @Volatile var onRead: (() -> Unit)? = null
        @Volatile var raceOnPut = false
        @Volatile var failRead = false
        @Volatile var failReadAfterWrite = false
        @Volatile var responseDelayMs = 0L
        val putConditions = mutableListOf<String?>()
        @Synchronized override fun dispatch(request: RecordedRequest): MockResponse = when (request.method) {
            "HEAD" -> MockResponse().setResponseCode(200)
            "PROPFIND" -> MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml").setBody(
                """<?xml version="1.0" encoding="utf-8"?><d:multistatus xmlns:d="DAV:"><d:response>
                    <d:href>/fixture.kdbx</d:href><d:propstat><d:prop><d:displayname>fixture.kdbx</d:displayname>
                    <d:getetag>${etag.replace("\"", "&quot;")}</d:getetag><d:getcontentlength>${bytes.size}</d:getcontentlength>
                    <d:resourcetype/></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                    </d:response></d:multistatus>""".trimIndent()
            )
            "GET" -> if (failRead || (failReadAfterWrite && putConditions.isNotEmpty())) MockResponse().setResponseCode(503)
                else {
                    onRead?.invoke()
                    MockResponse().setResponseCode(200).setBody(Buffer().write(bytes))
                }
            "PUT" -> {
                putConditions += request.getHeader("If-Match")
                if (raceOnPut) etag = "\"racing-device\""
                if (request.getHeader("If-Match") != etag) MockResponse().setResponseCode(412)
                else {
                    bytes = request.body.readByteArray()
                    etag = "\"revision-${putConditions.size + 1}\""
                    MockResponse().setResponseCode(204)
                }
            }
            else -> MockResponse().setResponseCode(405)
        }.setHeadersDelay(responseDelayMs, TimeUnit.MILLISECONDS)
    }

    private companion object {
        const val PASSKEY_METADATA = "{\"credentialId\":\"synthetic\",\"signCount\":0,\"BE\":true,\"BS\":true}"
    }
}
