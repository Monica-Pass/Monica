package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxNativeTypedEditorTest : MdbxAutofillFixture() {
    private val ownedIds = mutableSetOf<Long>()
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    @After fun clearTypedState() {
        ownedIds.forEach { id -> listOf("secure", "passkey").forEach { kind ->
            val journal = MdbxOperationJournal(context, security, kind)
            journal.read(id)?.let { journal.complete(id, it.operationId) }
        } }
        Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked()
    }
    private fun <T> native(f: Fixture, action: (MdbxVault) -> T): T {
        val vault = openVault(f.file.path, vaultPassword, "typed-editor-peer")
        return try { action(vault) } finally { vault.close() }
    }
    private suspend fun note(): Pair<Fixture, SecureItem> {
        unlock()
        val data = """{"content":"original","future":{"precise":900719925474099312345},"customFields":[{"label":"a","value":"old","vendor":{"n":null}}]}"""
        val f = fixture(type = "note", payload = buildJsonObject {
            put("item_data", data); put("future", Json.parseToJsonElement("[null,900719925474099312345]"))
        }.toString()).also { ownedIds += it.databaseId }
        val row = SecureItem(itemType = ItemType.NOTE, title = "stale", itemData = "stale", mdbxDatabaseId = f.databaseId,
            replicaGroupId = f.objectId)
        return f to row.copy(id = database.secureItemDao().insertItem(row))
    }
    @Test fun noteRoundTripPreservesExtensionsAndNoopCreatesNoCommit() = runBlocking {
        val (f, row) = note(); val editor = MdbxNativeSecureEditor(context, database, security)
        val loaded = editor.load(row)
        val initial = native(f) { it.diagnosticsSummary().commitCount }
        editor.save(listOf(loaded))
        assertEquals(initial, native(f) { it.diagnosticsSummary().commitCount })
        val changed = loaded.copy(itemData = """{"content":"edited","customFields":[{"label":"a","value":"new"}]}""")
        val saved = editor.save(listOf(changed)).single()
        assertEquals(row.id, saved.id)
        native(f) { vault ->
            assertEquals(initial + 1uL, vault.diagnosticsSummary().commitCount)
            val detail = readMdbxNativeObject(vault, f.objectId)
            val payload = Json.parseToJsonElement(detail.payload).jsonObject
            assertEquals(Json.parseToJsonElement("[null,900719925474099312345]"), payload["future"])
            val data = Json.parseToJsonElement(payload.getValue("item_data").jsonPrimitive.content).jsonObject
            assertEquals("900719925474099312345", data.getValue("future").jsonObject.getValue("precise").jsonPrimitive.content)
            assertEquals(Json.parseToJsonElement("""{"n":null}"""), data.getValue("customFields").jsonArray.single().jsonObject["vendor"])
            assertEquals(f.folderId, detail.summary.collectionId)
        }
    }
    @Test fun independentEditAndBackgroundRejectOldForm() = runBlocking {
        val (f, row) = note(); val editor = MdbxNativeSecureEditor(context, database, security)
        val loaded = editor.load(row)
        replace(f, "note", """{"item_data":"{\"content\":\"external\"}"}""")
        assertTrue(runCatching { editor.save(listOf(loaded.copy(title = "stale"))) }.isFailure)
        val fresh = editor.load(row)
        val before = native(f) { it.diagnosticsSummary().commitCount }
        Mdbx2NativeReadSessions.updateForeground(false); Mdbx2NativeReadSessions.updateForeground(true)
        assertTrue(runCatching { editor.save(listOf(fresh.copy(title = "late"))) }.isFailure)
        assertEquals(before, native(f) { it.diagnosticsSummary().commitCount })
    }
    @Test fun committedCreateWithFailedRoomProjectionRecoversWithoutDuplicateOrOverwrite() = runBlocking {
        val (f, _) = note(); val editor = MdbxNativeSecureEditor(context, database, security)
        val draft = SecureItem(itemType = ItemType.NOTE, title = "new", itemData = """{"content":"synthetic secret"}""",
            mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId)
        val before = native(f) { it.diagnosticsSummary().commitCount }
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER typed_projection_fail BEFORE INSERT ON secure_items BEGIN SELECT RAISE(ABORT, 'synthetic projection failure'); END")
        try { assertTrue(runCatching { editor.save(listOf(draft)) }.isFailure) }
        finally { database.openHelper.writableDatabase.execSQL("DROP TRIGGER typed_projection_fail") }
        assertEquals(before + 1uL, native(f) { it.diagnosticsSummary().commitCount })
        val pending = requireNotNull(MdbxOperationJournal(context, security).read(f.databaseId))
        val id = pending.targets.single().objectId
        native(f) { vault -> vault.executeWriteOperation(UUID.randomUUID().toString(), "peer-after-commit", listOf(
            MdbxWriteCommand.UpdateEntry(id, f.folderId, "note", "peer title", """{"item_data":"{\"content\":\"peer\"}"}"""))) }
        val count = native(f) { it.diagnosticsSummary().commitCount }
        val recovered = MdbxNativeSecureEditor(context, database, security).save(listOf(draft)).single()
        assertEquals("peer title", recovered.title)
        assertEquals(id, MdbxNativeReference.decode(recovered.mdbxNativeRef)!!.objectId)
        assertEquals(count, native(f) { it.diagnosticsSummary().commitCount })
        assertNull(MdbxOperationJournal(context, security).read(f.databaseId))
    }
    @Test fun deleteAndRestoreUseNativeTombstoneWithoutRebuildingPayload() = runBlocking {
        val (f, row) = note(); val editor = MdbxNativeSecureEditor(context, database, security)
        val original = native(f) { readMdbxNativeObject(it, f.objectId).payload }
        val loaded = editor.load(row)
        val deleted = editor.save(listOf(loaded.copy(isDeleted = true))).single()
        assertTrue(deleted.isDeleted)
        assertTrue(native(f) { it.getObjectSummary(f.objectId)!!.deleted })
        val restored = editor.save(listOf(deleted.copy(isDeleted = false))).single()
        assertFalse(restored.isDeleted)
        assertEquals(original, native(f) { readMdbxNativeObject(it, f.objectId).payload })
    }
    @Test fun futureSchemaRejectsTypedEditAndKeepsOriginal() = runBlocking {
        val (f, row) = note()
        native(f) { v -> val original = readMdbxNativeObject(v, f.objectId)
            v.updateObject(f.folderId, f.objectId, "note", original.summary.title, original.payload, 9u) }
        assertTrue(runCatching { MdbxNativeSecureEditor(context, database, security).load(row) }.isFailure)
        assertEquals(9u, native(f) { it.getObjectSummary(f.objectId)!!.payloadSchemaVersion })
    }
    @Test fun passkeyUsageUsesNativeRequestAuthorityAndPreservesUnknownFields() = runBlocking {
        val pair = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val privateKey = android.util.Base64.encodeToString(pair.private.encoded, android.util.Base64.NO_WRAP)
        val publicKey = android.util.Base64.encodeToString(pair.public.encoded, android.util.Base64.NO_WRAP)
        val base = PasskeyEntry(credentialId = "synthetic-credential", rpId = "example.test", rpName = "Example",
            userId = "synthetic-user", userName = "user", userDisplayName = "User", publicKey = publicKey, privateKeyAlias = privateKey)
        val payload = JsonObject(MdbxPasskeyPayload.known(base) { it } + ("future" to Json.parseToJsonElement("{\"big\":900719925474099312345}")))
        val f = fixture("passkey", payload.toString()).also { ownedIds += it.databaseId }
        val ref = native(f) { MdbxNativeReference.from(f.databaseId, it.info().vaultId, it.getObjectSummary(f.objectId)!!).encode() }
        val row = base.copy(mdbxDatabaseId = f.databaseId, mdbxNativeRef = ref, mdbxFolderId = f.folderId)
        val persisted = row.copy(id = database.passkeyDao().insertCopy(row))
        SessionManager.markLocked()
        val editor = MdbxNativePasskeyEditor(context, database, security)
        val read = editor.load(persisted, active::get)
        val count = native(f) { it.diagnosticsSummary().commitCount }
        editor.save(listOf(read.copy(useCount = read.useCount + 1, lastUsedAt = read.lastUsedAt + 1)), request = active::get)
        assertFalse(SessionManager.isUnlocked.value)
        native(f) { vault ->
            assertEquals(count + 1uL, vault.diagnosticsSummary().commitCount)
            val saved = Json.parseToJsonElement(readMdbxNativeObject(vault, f.objectId).payload).jsonObject
            assertEquals(payload["future"], saved["future"])
            assertEquals(1, saved.getValue("use_count").jsonPrimitive.int)
        }
        active.set(false)
        assertTrue(runCatching { editor.load(persisted, active::get) }.isFailure)
    }
    @Test fun typedMoveKeepsAttachmentUuidContentAndSingleCommit() = runBlocking {
        val (f, row) = note()
        val attachment = UUID.randomUUID().toString()
        val target = UUID.randomUUID().toString()
        val bytes = "synthetic native attachment".toByteArray()
        native(f) { v ->
            v.executeCompositeWriteOperation(UUID.randomUUID().toString(), "fixture-target",
                listOf(MdbxWriteCommand.CreateProject(target, "destination")),
                listOf(MdbxAttachmentBatchCommand.Create(attachment, f.folderId, f.objectId, "sample.txt", "text/plain", bytes)))
        }
        val editor = MdbxNativeSecureEditor(context, database, security)
        val current = editor.load(row)
        val before = native(f) { it.diagnosticsSummary().commitCount }
        val original = native(f) { readMdbxNativeObject(it, f.objectId).payload }
        editor.save(listOf(current.copy(mdbxFolderId = target)))
        native(f) { v ->
            assertEquals(before + 1uL, v.diagnosticsSummary().commitCount)
            val moved = readMdbxNativeObject(v, f.objectId)
            assertEquals(target, moved.summary.collectionId)
            assertEquals(original, moved.payload)
            assertEquals(attachment, moved.attachmentRecords.single().id)
            assertArrayEquals(bytes, v.readAttachmentContent(attachment, 1024uL))
            assertTrue(v.listAttachments(f.folderId, f.objectId).isEmpty())
        }
    }

    private suspend fun typedRoundTrip(type: ItemType, objectType: String, data: String, field: String) {
        unlock()
        val extension = Json.parseToJsonElement("""{"precise":900719925474099312345,"nil":null,"empty":""}""")
        val original = JsonObject(Json.parseToJsonElement(data).jsonObject + ("vendor" to extension))
        val source = buildJsonObject { put("item_data", original.toString()); put("vendor", extension) }
        val f = fixture(objectType, source.toString()).also { ownedIds += it.databaseId }
        val stub = SecureItem(itemType = type, title = "stub", itemData = "", mdbxDatabaseId = f.databaseId, replicaGroupId = f.objectId)
        val row = stub.copy(id = database.secureItemDao().insertItem(stub))
        val editor = MdbxNativeSecureEditor(context, database, security)
        val loaded = editor.load(row)
        val count = native(f) { it.diagnosticsSummary().commitCount }
        editor.save(listOf(loaded))
        assertEquals(count, native(f) { it.diagnosticsSummary().commitCount })
        // The typed form does not know the vendor fields; the adapter must retain them.
        val form = JsonObject(MdbxSecurePayload.itemProjection(type, data) + (field to JsonPrimitive("edited")))
        val saved = editor.save(listOf(loaded.copy(itemData = form.toString()))).single()
        native(f) { vault ->
            assertEquals(count + 1uL, vault.diagnosticsSummary().commitCount)
            val result = Json.parseToJsonElement(readMdbxNativeObject(vault, f.objectId).payload).jsonObject
            assertEquals(extension, result["vendor"])
            val item = Json.parseToJsonElement(result.getValue("item_data").jsonPrimitive.content).jsonObject
            assertEquals(extension, item["vendor"])
            assertEquals(JsonPrimitive("edited"), item[field])
            assertEquals(f.objectId, MdbxNativeReference.decode(saved.mdbxNativeRef)!!.objectId)
            assertFalse(result.containsKey("notes"))
        }
        val reopened = MdbxNativeSecureEditor(context, database, security).load(saved)
        assertEquals(saved.mdbxNativeRef, reopened.mdbxNativeRef)
    }

    @Test fun cardNativeRoundTrip() = runBlocking { typedRoundTrip(ItemType.BANK_CARD, "card",
        """{"cardNumber":"1234","cardholderName":"Synthetic","expiryMonth":"1","expiryYear":"2030"}""", "cardholderName") }
    @Test fun passwordOnlyPowerRejectsTotpBeforeCommitAndCanTrashProjected336Create() = runBlocking {
        unlock()
        val f = fixture(mode = uniffi.mdbx_ffi.MdbxTigaMode.POWER).also { ownedIds += it.databaseId }
        val editor = MdbxNativeSecureEditor(context, database, security)
        val journal = MdbxOperationJournal(context, security)
        val draft = SecureItem(itemType = ItemType.TOTP, title = "Synthetic",
            itemData = """{"secret":"JBSWY3DPEHPK3PXP","issuer":"Synthetic"}""",
            mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId)
        val initial = native(f) { it.diagnosticsSummary().commitCount }
        assertTrue(runCatching { editor.save(listOf(draft)) }.exceptionOrNull() is MdbxDisclosureDeniedException)
        assertEquals(initial, native(f) { it.diagnosticsSummary().commitCount })
        assertNull(journal.read(f.databaseId))

        // Reproduce the 336 state between the native commit and the failed disclosure.
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        val id = UUID.randomUUID().toString()
        val operation = UUID.randomUUID().toString()
        val ref = sessions.withMutatingVault(f.databaseId) { source, vault ->
            val payload = buildJsonObject { put("item_data", draft.itemData) }.toString()
            vault.commitNativeOperation(vault.getVaultRevision(), "monica-secure-edit",
                listOf(MdbxWriteCommand.CreateEntry(id, f.folderId, "totp", draft.title, payload)), operationId = operation)
            journal.write(f.databaseId, MdbxOperationJournal.Pending(MdbxOperationJournal.source(source),
                vault.info().vaultId, "fixture", operation, listOf(MdbxOperationJournal.Target("secure", 0, id)),
                "fixture", "fixture"))
            MdbxNativeReference.from(f.databaseId, vault.info().vaultId, requireNotNull(vault.getObjectSummary(id)))
        }
        val projected = draft.copy(replicaGroupId = id, mdbxNativeRef = ref.encode(), itemData = "")
        val row = projected.copy(id = database.secureItemDao().insertItem(projected))
        assertTrue(runCatching { editor.load(row) }.exceptionOrNull() is MdbxDisclosureDeniedException)
        val stale = row.copy(isDeleted = true, mdbxNativeRef = ref.copy(revision = "stale").encode())
        assertTrue(runCatching { editor.save(listOf(stale)) }.isFailure)
        assertEquals(operation, journal.read(f.databaseId)?.operationId)
        Mdbx2NativeReadSessions.updateForeground(false)
        assertTrue(runCatching { editor.save(listOf(row.copy(isDeleted = true))) }.isFailure)
        Mdbx2NativeReadSessions.updateForeground(true)
        val trashed = editor.save(listOf(row.copy(isDeleted = true))).single()
        assertTrue(trashed.isDeleted)
        assertEquals(row.id, trashed.id)
        assertTrue(native(f) { it.getObjectSummary(id)!!.deleted })
        assertNull(journal.read(f.databaseId))
        assertTrue(runCatching { editor.save(listOf(trashed.copy(isDeleted = false))) }.isFailure)
        assertTrue(native(f) { it.getObjectSummary(id)!!.deleted })
    }

    @Test fun totpNativeRoundTrip() = runBlocking { typedRoundTrip(ItemType.TOTP, "totp",
        """{"secret":"JBSWY3DPEHPK3PXP","issuer":"Synthetic"}""", "issuer") }
    @Test fun documentNativeRoundTrip() = runBlocking { typedRoundTrip(ItemType.DOCUMENT, "document-ref",
        """{"documentType":"PASSPORT","documentNumber":"SYNTHETIC","fullName":"Synthetic"}""", "fullName") }
    @Test fun addressNativeRoundTrip() = runBlocking { typedRoundTrip(ItemType.BILLING_ADDRESS, "billing-address",
        """{"city":"Synthetic"}""", "city") }
    @Test fun paymentAccountNativeRoundTrip() = runBlocking { typedRoundTrip(ItemType.PAYMENT_ACCOUNT, "payment-account",
        """{"provider":"Synthetic"}""", "provider") }

    @Test fun cancelledBeforeNativeAndRejectedRevisionDoNotBlockNextOperation() = runBlocking {
        val (f, _) = note()
        val journal = MdbxOperationJournal(context, security)
        val pending = MdbxOperationJournal.Pending("synthetic-source", "synthetic-vault", "request",
            UUID.randomUUID().toString(), listOf(MdbxOperationJournal.Target("secure", 0, f.objectId)), "revision", "commands")
        journal.withLock(f.databaseId) {
            journal.write(f.databaseId, pending)
            assertTrue(runCatching { journal.commit(f.databaseId, pending, true,
                { throw kotlinx.coroutines.CancellationException("synthetic cancellation") }, { error("must not enter native") }) }.isFailure)
            assertNull(journal.read(f.databaseId))
            native(f) { vault ->
                val old = vault.getVaultRevision()
                vault.executeWriteOperation(UUID.randomUUID().toString(), "peer", listOf(
                    MdbxWriteCommand.UpdateEntry(f.objectId, f.folderId, "note", "peer", """{"item_data":"{\"content\":\"peer\"}"}""")))
                val count = vault.diagnosticsSummary().commitCount
                journal.write(f.databaseId, pending)
                val result = runCatching { journal.commit(f.databaseId, pending, true, {}) {
                    vault.commitNativeOperation(old, "rejected", listOf(MdbxWriteCommand.DeleteEntry(f.objectId, f.folderId)),
                        operationId = pending.operationId)
                } }
                assertEquals(MdbxNativeWriteFailureCode.REVISION_CONFLICT,
                    (result.exceptionOrNull() as? MdbxNativeWriteNotApplied)?.code)
                assertNull(journal.read(f.databaseId))
                assertEquals(count, vault.diagnosticsSummary().commitCount)
                assertFalse(vault.getObjectSummary(f.objectId)!!.deleted)
            }
        }
    }

    @Test fun nativePasskeyDuplicateIsRejectedEvenWhenRoomHasNoProjection() = runBlocking {
        unlock()
        val pair = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val base = PasskeyEntry(credentialId="c3ludGhldGljLWNyZWRlbnRpYWw",rpId="example.test",rpName="Synthetic",
            userId="synthetic-user",userName="user",userDisplayName="User",
            publicKey=android.util.Base64.encodeToString(pair.public.encoded,android.util.Base64.NO_WRAP),
            privateKeyAlias=android.util.Base64.encodeToString(pair.private.encoded,android.util.Base64.NO_WRAP))
        val f=fixture("passkey",MdbxPasskeyPayload.known(base) { it }.toString()).also { ownedIds += it.databaseId }
        val editor=MdbxNativePasskeyEditor(context,database,security)
        val before=native(f) { it.diagnosticsSummary().commitCount }
        val draft=base.copy(mdbxDatabaseId=f.databaseId,mdbxFolderId=f.folderId)
        assertTrue(database.passkeyDao().getByMdbxDatabaseId(f.databaseId).isEmpty())
        assertTrue(runCatching { editor.save(listOf(draft)) }.isFailure)
        assertEquals(before,native(f) { it.diagnosticsSummary().commitCount })
        val distinct=draft.copy(credentialId="YW5vdGhlci1jcmVkZW50aWFs")
        assertTrue(runCatching { editor.save(listOf(distinct,distinct.copy(userName="other"))) }.isFailure)
        assertEquals(before,native(f) { it.diagnosticsSummary().commitCount })
        val saved=editor.save(listOf(distinct)).single()
        assertEquals(before+1uL,native(f) { it.diagnosticsSummary().commitCount })
        editor.save(listOf(saved))
        assertEquals(before+1uL,native(f) { it.diagnosticsSummary().commitCount })
    }

}
