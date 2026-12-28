package takagi.ru.monica.data

import androidx.room.Room
import takagi.ru.monica.ui.timeline.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.*

class CredentialTrashTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun keyIsUnavailableUntilRestoredAndCannotReplaceAnotherCredential() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java)
            .addCallback(ItemJournal.passwordCallback).build()
        try {
            SessionManager.markUnlocked()
            val dao = db.passkeyDao()
            val owner = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title="owner", website="", username="", password="",
                passkeyBindings="""[{"credentialId":"dGVzdA","future":42},{"credentialId":"other"}]"""))
            val key = PasskeyEntry(credentialId="dGVzdA", rpName="test", rpId="example.invalid", userId="id",
                userName="name", userDisplayName="display", publicKey="public", privateKeyAlias="shared", boundPasswordId=owner)
            val id = dao.insertCopy(key)
            val current = dao.getPasskeyByRecordId(id)!!
            val generation = SessionManager.lockGeneration.value
            val cancelled = kotlinx.coroutines.Job().apply { cancel() }
            val failure = runCatching {
                kotlinx.coroutines.withContext(cancelled) { db.trashPasskey(current, generation) }
            }.exceptionOrNull()
            assertTrue(failure is kotlinx.coroutines.CancellationException)
            assertEquals(current, dao.getPasskeyByRecordId(id))
            db.trashPasskey(current, generation)
            assertNull(dao.getPasskeyByRecordId(id))
            assertNull(dao.getLocalPasskeyById(key.credentialId))
            assertTrue(dao.getRegistrationCredentialIds(listOf(key.rpId)).isEmpty())
            assertTrue(dao.getDiscoverablePasskeysSync().isEmpty())
            assertTrue(dao.getAllPasskeysSync().isEmpty())
            assertEquals(1, dao.countByPrivateKeyAlias("shared"))
            assertFalse(db.passwordEntryDao().getPasswordEntryById(owner)!!.passkeyBindings.contains("dGVzdA"))
            val archived = dao.trashed().single()
            assertTrue(runCatching { dao.update(current) }.isFailure)
            val other = dao.insertCopy(key.copy(boundPasswordId=null))
            assertTrue(runCatching { db.restorePasskey(id, archived.trashedAt!!, generation) }.isFailure)
            assertEquals(2, dao.countByPrivateKeyAlias("shared"))
            dao.deleteByRecordId(other)
            assertTrue(runCatching { db.restorePasskey(id, archived.trashedAt!!, generation - 1) }.isFailure)
            db.restorePasskey(id, archived.trashedAt!!, generation)
            assertEquals(current, dao.getPasskeyByRecordId(id))
            assertTrue(db.passwordEntryDao().getPasswordEntryById(owner)!!.passkeyBindings.contains("future"))
            assertEquals(listOf("DELETE","RESTORE"), ItemJournal.read(db).filter { it.family=="passkey" }.map { it.action })
            assertTrue(runCatching { db.purgePasskey(id, archived.trashedAt!!, generation) }.isFailure)
            assertNotNull(dao.getPasskeyByRecordId(id))
        } finally { db.close() }
    }

    @Test fun timelineSeparatesFamiliesAndHidesUnavailableSources() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java)
            .addCallback(ItemJournal.passwordCallback).build()
        try {
            SessionManager.markUnlocked()
            val secure = db.secureItemDao()
            val types = ItemType.entries.filterNot { it == ItemType.PASSWORD }
            val ids = types.map { type ->
                val row = SecureItem(itemType = type, title = type.name, itemData = "private-synthetic")
                val id = secure.insert(row)
                secure.update(row.copy(id = id, title = "changed-${type.name}"))
                secure.softDelete(id)
                secure.restore(id)
                id
            }
            val extra = listOf("WIFI", "SSH_KEY", "GPG_KEY", "API_KEY", "API_TOKEN")
            for (type in extra) db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = type,
                website = "", username = "", password = "private-synthetic", loginType = type))
            db.passkeyDao().insert(PasskeyEntry(credentialId = "test", rpId = "test.invalid", rpName = "test",
                userId = "id", userName = "user", userDisplayName = "name", publicKey = "", privateKeyAlias = ""))
            secure.insert(SecureItem(itemType = ItemType.NOTE, title = "locked", itemData = "", bitwardenVaultId = 9))
            val events = withTimeout(10000) {
                timelineItems(context, db, context.resources, mapOf("local" to TimelineSource("local"))).first()
            }
            for (id in ids) {
                val actions = events.filter { it.itemId == "secure:$id" }
                assertEquals(listOf(EventKind.CREATE, EventKind.EDIT, EventKind.DELETE, EventKind.RESTORE), actions.map { it.kind })
                assertFalse(actions.any { it.inTrash })
            }
            assertTrue(events.none { it.title == "locked" || it.toString().contains("private-synthetic") })
            assertTrue(events.any { it.itemId == "passkey:1" })
            assertTrue(events.any { it.itemId == "password:1" })
            for (type in extra) assertEquals(1, events.count { TimelineFilters(itemType = timelineType(type)).matches(it) })
            assertEquals(events.size, events.distinctBy { it.id }.size)
        } finally { db.close() }
    }

    @Test fun mdbxTrashRestoresNativeCredentialAfterReopening() = runBlocking {
        val f = takagi.ru.monica.credentialexchange.TransferFixture()
        try {
            val target = f.mdbx()
            val key = takagi.ru.monica.credentialexchange.TargetedImportCoordinator.exchangeContent(f.decoded())
                .passkeys.single().copy(id = 0, boundPasswordId = null, backupEligible = true, backupState = false)
            val row = f.mdbx.saveNativePasskeys(listOf(key.copy(mdbxDatabaseId = target.databaseId))).single()
            val editor = takagi.ru.monica.repository.MdbxNativePasskeyEditor(f.context, f.db, f.security)
            val gen = SessionManager.lockGeneration.value
            editor.archive(row, gen)
            assertNull(f.db.passkeyDao().getPasskeyByRecordId(row.id))
            val archived = checkNotNull(f.db.passkeyDao().trashedById(row.id))
            assertTrue(runCatching { editor.changeTrash(archived, false, gen - 1) }.isFailure)
            takagi.ru.monica.repository.Mdbx2NativeReadSessions.clear()
            editor.changeTrash(archived, false, gen)
            val restored = f.mdbx.loadNativePasskey(checkNotNull(f.db.passkeyDao().getPasskeyByRecordId(row.id)))
            assertEquals(row.credentialId, restored.credentialId)
            f.assertKeySigns(takagi.ru.monica.passkey.PasskeyPrivateKeyStore.resolve(f.context, restored.privateKeyAlias))
        } finally { f.close() }
    }

    @Test fun nearbySteamDeleteRejectsStaleRequestsAndReplayedCopies() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java)
            .addCallback(ItemJournal.steamCallback).build()
        try {
            SessionManager.markUnlocked()
            val security = takagi.ru.monica.security.SecurityManager(context)
            val store = takagi.ru.monica.lansync.DeviceSteamSyncStore(db, security) { null }
            val dao = db.steamAccountDao()
            val repo = SteamAccountRepository(dao, security)
            val payload = org.json.JSONObject().put("steamid", "76561198000000000")
                .put("account_name", "fixture").put("device_id", "android:fixture")
                .put("shared_secret", "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=")
            repo.upsertFromMaFile(takagi.ru.monica.steam.importer.SteamMaFileParser().parse(payload.toString()))
            val original = dao.getAccounts().single()
            val snapshot = store.snapshots().single()
            val globalId = java.util.UUID.randomUUID().toString()
            assertNull(store.apply(globalId, snapshot.localId, "stale", true, snapshot.data, null))
            assertEquals(original, dao.getById(original.id))
            val removed = store.apply(globalId, snapshot.localId, snapshot.guard, true, snapshot.data, null)
            assertTrue(checkNotNull(removed).deleted)
            assertTrue(store.snapshots().isEmpty())
            assertNull(store.apply(globalId, snapshot.localId, null, false, snapshot.data, null))
            assertEquals(original.sharedSecret, dao.trashed().single().sharedSecret)
            assertEquals(listOf("DELETE"), ItemJournal.read(db).map { it.action })
        } finally { db.close() }
    }

    @Test fun steamTrashHidesSelectionAndRejectsLateUpdates() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java)
            .addCallback(ItemJournal.steamCallback).build()
        try {
            SessionManager.markUnlocked()
            val dao = db.steamAccountDao()
            val id = dao.insertCopy(SteamAccountEntity(steamId="owner", accountName="name", displayName="name",
                deviceId="device", sharedSecret="synthetic", identitySecret=null, revocationCode=null, tokenGid=null,
                accessToken=null,refreshToken=null,steamLoginSecure=null,rawSteamGuardJson="{}",selected=true))
            val row = dao.getById(id)!!
            dao.moveToTrash(row, SessionManager.lockGeneration.value)
            assertNull(dao.getById(id))
            assertNull(dao.getSelected())
            assertEquals(0, dao.count())
            assertEquals(0, dao.updateSessionIfCurrent(id,"owner",null,null,"late",null,null,1L))
            assertTrue(runCatching { dao.update(row) }.isFailure)
            val archived = dao.trashed().single()
            assertEquals(row.sharedSecret, archived.sharedSecret)
            assertEquals(1, dao.restore(id, archived.trashedAt!!))
            assertEquals(row.sharedSecret, dao.getById(id)!!.sharedSecret)
            assertEquals(0, dao.purge(id, archived.trashedAt!!))
            assertEquals(listOf("DELETE","RESTORE"), ItemJournal.read(db).map { it.action })
        } finally { db.close() }
    }
}
