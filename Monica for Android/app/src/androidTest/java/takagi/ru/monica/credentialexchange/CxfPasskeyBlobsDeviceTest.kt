package takagi.ru.monica.credentialexchange

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.passkey.*
import takagi.ru.monica.data.trashPasskey
import takagi.ru.monica.data.restorePasskey
import takagi.ru.monica.data.purgePasskey
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.KeePassKdbxService

class CxfPasskeyBlobsDeviceTest {
    @Test fun encryptedBackupRecoversWebsiteDataAfterPurgingOriginalPrfKey() = runBlocking {
        val fixture = TransferFixture()
        try { with(fixture) {
            val sample = decoded().items.single()
            val key = sample.passkeys.single().copy(blobs = PasskeyBlobs.parse(PrfMigrationFixture.prfOnly))
            val wire = CxfCredentialCodec.encode(listOf(sample.copy(logins = emptyList(), passkeys = listOf(key))), "fixture", setOf("passkey"))
            assertEquals(1, importer.importExchange(CxfCredentialCodec.decode(wire), ImportDestination.Local).imported)
            val row = importedKeys(ImportDestination.Local).single()
            val generation = SessionManager.lockGeneration.value
            val impact = passkeyImpact(context, listOf(row, row.copy(privateKeyAlias = ""),
                row.copy(syncStatus = "REFERENCE")), generation)
            assertEquals(setOf(PasskeyRemoval.TRASH, PasskeyRemoval.DETACH), impact.actions)
            assertEquals(1, impact.prf)
            assertEquals(1, impact.unknown)
            fun decrypt(material: String?) {
                val seeds = requireNotNull(PasskeyBlobMaterial.unpack(material)).blobs.fields.getValue("hmacCredentials").jsonObject
                val allow = org.json.JSONArray().put(JSONObject().put("id", credentialId).put("type", "public-key"))
                PrfMigrationFixture.verifyResults(requireNotNull(PasskeyPrf.evaluateVerified(seeds,
                    PrfMigrationFixture.request(credentialId), credentialId, allow)))
            }
            decrypt(PasskeyPrivateKeyStore.resolve(context, row.privateKeyAlias))
            val file = model.prepareZipBackup(backupEncryptionPassword = "Fixture backup password", source = ImportDestination.Local).getOrThrow().first
            try {
                db.trashPasskey(row, generation)
                assertTrue(importedKeys(ImportDestination.Local).isEmpty())
                val archived = requireNotNull(db.passkeyDao().trashedById(row.id))
                val store = takagi.ru.monica.viewmodel.CredentialTrashStore(context.applicationContext as android.app.Application, db, security)
                val item = store.list(generation).single { it.id == row.id && it.originalData == takagi.ru.monica.viewmodel.CredentialKind.PASSKEY }
                assertTrue(item.retainUntilReviewed)
                assertEquals(-1, store.categories(listOf(item), 1).single().items.single().daysRemaining)
                db.restorePasskey(row.id, requireNotNull(archived.trashedAt), generation)
                val again = importedKeys(ImportDestination.Local).single()
                decrypt(PasskeyPrivateKeyStore.resolve(context, again.privateKeyAlias))
                db.trashPasskey(again, generation)
                val time = requireNotNull(db.passkeyDao().trashedById(row.id)?.trashedAt)
                passkeys.cleanupDeletedPasskey(db.purgePasskey(row.id, time, generation))
                assertNull(db.passkeyDao().trashedById(row.id))
                assertTrue(importedKeys(ImportDestination.Local).isEmpty())
                assertNull(PasskeyPrivateKeyStore.resolve(context, row.privateKeyAlias))
                val target = mdbx()
                assertTrue(model.importZipBackup(android.net.Uri.fromFile(file), "Fixture backup password", target).getOrThrow() >= 1)
                val exported = CredentialExchangeExporter(context).prepare(target, setOf("passkey"))
                val restored = CxfCredentialCodec.decode(exported.json).items.flatMap { it.passkeys }.single { it.credentialId == credentialId }
                val seeds = restored.blobs!!.fields.getValue("hmacCredentials").jsonObject
                val allow = org.json.JSONArray().put(JSONObject().put("id", credentialId).put("type", "public-key"))
                PrfMigrationFixture.verifyResults(requireNotNull(PasskeyPrf.evaluateVerified(seeds,
                    PrfMigrationFixture.request(credentialId), credentialId, allow)))
            } finally { file.delete() }
        } } finally { fixture.close() }
    }

    @Test fun independentWireBatchImportsIntoNativeMdbxAndExportsEveryKey() = runBlocking {
        val fixture = TransferFixture()
        try { with(fixture) {
            val plainKey = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(pair.private.encoded)
            val fields = listOf(null, """{"credBlob":"AP/+","largeBlob":{"data":"","uncompressedSize":0}}""",
                """{"largeBlob":{"uncompressedSize":5,"data":"eJzLSM3JyQcABiwCFQ=="}}""",
                """{"largeBlob":{"uncompressedSize":"5","data":"y0jNyckHAA"},"hmacCredentials":${PrfMigrationFixture.material}}""")
            val items = org.json.JSONArray()
            fun addItem(i: Int, credential: JSONObject) {
                items.put(JSONObject().put("id", CxfCredentialCodec.base64Url("item-$i".toByteArray()))
                    .put("title", "$prefix-$i").put("credentials", org.json.JSONArray().put(credential)))
            }
            repeat(247) { i ->
                addItem(i, JSONObject("""{"type":"basic-auth","username":{"fieldType":"string","value":"user-$i"},"password":{"fieldType":"concealed-string","value":"fixture-$i"}}"""))
            }
            val ids = fields.indices.map { CxfCredentialCodec.base64Url("$prefix-key-$it".toByteArray()) }
            fields.forEachIndexed { i, ext ->
                val credential = JSONObject().put("type", "passkey").put("username", "test-$i")
                    .put("userDisplayName", "Fixture").put("credentialId", ids[i]).put("rpId", rpId)
                    .put("userHandle", userHandle).put("key", plainKey)
                if (ext != null) credential.put("fido2Extensions", JSONObject(ext))
                addItem(247 + i, credential)
            }
            val account = JSONObject().put("id","AQ").put("username","fixture").put("email","")
                .put("collections",org.json.JSONArray()).put("items",items)
            val wire = JSONObject("""{"version":{"major":1,"minor":0},"exporterRpId":"fixture.invalid","exporterDisplayName":"Independent fixture","timestamp":1700000000}""")
                .put("accounts", org.json.JSONArray().put(account))
            val target = mdbx()
            val source = CxfCredentialCodec.decode(wire.toString())
            val preview = target.eligibleExchange(source)
            assertEquals(247, preview.passwordCount)
            assertEquals(4, preview.passkeyCount)
            assertEquals(0, preview.skippedCount)
            val result = importer.importExchange(source, target)
            assertEquals(0, result.failed)
            assertEquals(0, result.skipped)
            assertEquals(251, result.imported)
            takagi.ru.monica.repository.Mdbx2NativeReadSessions.clear()
            val output = JSONObject(CredentialExchangeExporter(context).prepare(target, setOf("basic-auth", "passkey")).json)
                .getJSONArray("accounts").getJSONObject(0).getJSONArray("items")
            val exported = (0 until output.length()).flatMap { i ->
                val a = output.getJSONObject(i).getJSONArray("credentials")
                (0 until a.length()).map(a::getJSONObject)
            }
            assertEquals(247, exported.count { it.getString("type") == "basic-auth" })
            val keys = exported.filter { it.getString("type") == "passkey" }.associateBy { it.getString("credentialId") }
            assertEquals(ids.toSet(), keys.keys)
            val nativeKeys = mdbx.readStoredEntries(target.databaseId).filter { it.entryType == "passkey" }
            ids.forEachIndexed { i, id ->
                val key = keys.getValue(id)
                assertEquals(plainKey, key.getString("key"))
                assertKeySigns(key.getString("key"))
                val extension = key.optJSONObject("fido2Extensions")?.let { Json.parseToJsonElement(it.toString()).jsonObject }
                val nativeEntry = nativeKeys.single {
                    it.entryType == "passkey" && JSONObject(it.payloadJson).optString("credential_id") == id
                }
                val stored = Json.parseToJsonElement(nativeEntry.payloadJson).jsonObject["fido2_extensions"]
                assertEquals(fields[i]?.let { Json.parseToJsonElement(it) }, stored)
                if (i == 1) assertEquals("AP_-", extension!!.getValue("credBlob").jsonPrimitive.content)
                if (i >= 2) assertEquals(Json.parseToJsonElement("""{"uncompressedSize":5,"data":"y0jNyckHAA"}"""),
                    extension!!.getValue("largeBlob"))
                if (i == 3) assertEquals(PrfMigrationFixture.prfOnly["hmacCredentials"], extension!!["hmacCredentials"])
                if (extension != null) {
                    val blobs = PasskeyBlobs.parse(extension)
                    if (i == 1) {
                        assertArrayEquals(byteArrayOf(0, -1, -2), blobs.credentialBytes())
                        assertArrayEquals(byteArrayOf(), blobs.largeBytes())
                        assertEquals("AwA", extension.getValue("largeBlob").jsonObject.getValue("data").jsonPrimitive.content)
                    }
                    else assertArrayEquals("hello".toByteArray(), blobs.largeBytes())
                }
            }
        } } finally { fixture.close() }
    }

    @Test fun portableExtensionsSurviveListCopyAndEncryptedBackupRestore() = runBlocking {
        val fixture = TransferFixture()
        try { with(fixture) {
            val sample = decoded().items.single()
            val item = sample.copy(logins = emptyList(), passkeys = sample.passkeys.map { it.copy(blobs = PasskeyBlobs.parse(PrfMigrationFixture.combined)) })
            val wire = CxfCredentialCodec.encode(listOf(item), "fixture", setOf("passkey"))
            assertEquals(1, importer.importExchange(CxfCredentialCodec.decode(wire), ImportDestination.Local).imported)
            val row = importedKeys(ImportDestination.Local).single()
            assertEquals(PasskeyPortability.WithPrf(PasskeyPortability.PORTABLE), PasskeyPortability.inspect(context, row))
            val vm = takagi.ru.monica.viewmodel.PasskeyViewModel(passkeys, context, db.localKeePassDatabaseDao(), security,
                takagi.ru.monica.utils.StringResolver { _, _ -> "Fixture transfer" })
            try {
                val unsupported = bitwarden()
                for (copy in listOf(false, true)) {
                    val failure = vm.transferPasskey(unsupported.passkey(row).copy(id = row.id), copy).exceptionOrNull()
                    assertEquals(PasskeyMoveIssueReason.PRF_UNSUPPORTED_TARGET, (failure as? PasskeyTransferBlockedException)?.reason)
                    assertTrue(importedKeys(unsupported).isEmpty())
                    assertEquals(row.privateKeyAlias, importedKeys(ImportDestination.Local).single().privateKeyAlias)
                }
                for (target in listOf(keepass(), mdbx())) {
                    vm.transferPasskey(target.passkey(row).copy(id = row.id), copy = true).getOrThrow()
                    target.keepassId?.let(KeePassKdbxService::invalidateProcessCache)
                    val exported = CredentialExchangeExporter(context).prepare(target, setOf("passkey"))
                    val key = CxfCredentialCodec.decode(exported.json).items.flatMap { it.passkeys }.single()
                    assertEquals(PrfMigrationFixture.combined, key.blobs!!.fields)
                    assertEquals(item.passkeys.single().publicKey, key.publicKey)
                }
            } finally { vm.viewModelScope.cancel() }
            assertEquals(row.privateKeyAlias, importedKeys(ImportDestination.Local).single().privateKeyAlias)
            val target = mdbx()
            val file = model.prepareZipBackup(backupEncryptionPassword = "Fixture backup password", source = ImportDestination.Local).getOrThrow().first
            try {
                assertTrue(model.importZipBackup(android.net.Uri.fromFile(file), "Fixture backup password", target).getOrThrow() >= 1)
                val exported = CredentialExchangeExporter(context).prepare(target, setOf("passkey"))
                val restored = CxfCredentialCodec.decode(exported.json).items.flatMap { it.passkeys }.single { it.credentialId == credentialId }
                assertEquals(PrfMigrationFixture.combined, restored.blobs!!.fields)
                assertEquals(item.passkeys.single().publicKey, restored.publicKey)
            } finally { file.delete() }
        } } finally { fixture.close() }
    }

    @Test fun movingToVerifiedVaultsKeepsBothPrfOutputs() = runBlocking {
        for (useKeePass in listOf(true, false)) {
            val fixture = TransferFixture()
            try { with(fixture) {
                val sample = decoded().items.single()
                val key = sample.passkeys.single().copy(blobs = PasskeyBlobs.parse(PrfMigrationFixture.prfOnly))
                val wire = CxfCredentialCodec.encode(listOf(sample.copy(logins = emptyList(), passkeys = listOf(key))), "fixture", setOf("passkey"))
                assertEquals(1, importer.importExchange(CxfCredentialCodec.decode(wire), ImportDestination.Local).imported)
                val source = importedKeys(ImportDestination.Local).single()
                val target = if (useKeePass) keepass() else mdbx()
                val vm = takagi.ru.monica.viewmodel.PasskeyViewModel(passkeys, context, db.localKeePassDatabaseDao(), security,
                    takagi.ru.monica.utils.StringResolver { _, _ -> "Fixture transfer" })
                try { vm.transferPasskey(target.passkey(source).copy(id = source.id), copy = false).getOrThrow() }
                finally { vm.viewModelScope.cancel() }
                target.keepassId?.let(KeePassKdbxService::invalidateProcessCache)
                val saved = CxfCredentialCodec.decode(CredentialExchangeExporter(context).prepare(target, setOf("passkey")).json)
                    .items.flatMap { it.passkeys }.single { it.credentialId == source.credentialId }
                assertTrue(importedKeys(ImportDestination.Local).isEmpty())
                assertEquals(key.publicKey, saved.publicKey)
                val seeds = saved.blobs!!.fields.getValue("hmacCredentials").jsonObject
                val id = source.credentialId
                val allow = org.json.JSONArray().put(JSONObject().put("id", id).put("type", "public-key"))
                PrfMigrationFixture.verifyResults(requireNotNull(PasskeyPrf.evaluateVerified(seeds, PrfMigrationFixture.request(id), id, allow)))
                if (!useKeePass) {
                    val sourceInMdbx = importedKeys(target).single()
                    val mover = takagi.ru.monica.viewmodel.PasskeyViewModel(passkeys, context, db.localKeePassDatabaseDao(), security,
                        takagi.ru.monica.utils.StringResolver { _, _ -> "Fixture transfer" })
                    try {
                        for (copy in listOf(true, false)) {
                            val next = mdbx()
                            mover.transferPasskey(next.passkey(sourceInMdbx).copy(id = sourceInMdbx.id), copy).getOrThrow()
                            takagi.ru.monica.repository.Mdbx2NativeReadSessions.clear()
                            val migrated = CxfCredentialCodec.decode(CredentialExchangeExporter(context).prepare(next, setOf("passkey")).json)
                                .items.flatMap { it.passkeys }.single()
                            assertEquals(id, migrated.credentialId)
                            assertEquals(key.publicKey, migrated.publicKey)
                            assertEquals(key.blobs!!.fields, migrated.blobs!!.fields)
                            val nativeSeeds = requireNotNull(migrated.blobs).fields.getValue("hmacCredentials").jsonObject
                            PrfMigrationFixture.verifyResults(requireNotNull(PasskeyPrf.evaluateVerified(nativeSeeds, PrfMigrationFixture.request(id), id, allow)))
                            assertEquals(copy, importedKeys(target).isNotEmpty())
                        }
                    } finally { mover.viewModelScope.cancel() }
                }
            } } finally { fixture.close() }
        }
    }

    @Test fun unknownAndroidReceiverGetsOnlyOrdinaryKeysWhileMonicaRetainsThePrfCredential() = runBlocking {
        val fixture = TransferFixture()
        try { with(fixture) {
            val target = keepass()
            val item = decoded().items.single()
            val ordinary = item.passkeys.single()
            val withPrf = ordinary.copy(credentialId = CxfCredentialCodec.base64Url("prf-only".toByteArray()),
                blobs = PasskeyBlobs.parse(PrfMigrationFixture.combined))
            val both = item.copy(logins = emptyList(), passkeys = listOf(ordinary, withPrf))
            val wire = CxfCredentialCodec.encode(listOf(both), "fixture", setOf("passkey"))
            assertEquals(2, importer.importExchange(CxfCredentialCodec.decode(wire), target).imported)
            KeePassKdbxService.invalidateProcessCache(target.databaseId)
            val exporter = CredentialExchangeExporter(context)
            val forApp = exporter.prepareForAndroidReceiver(target, setOf("passkey"))
            assertEquals(1, forApp.passkeyCount)
            assertEquals(1, forApp.skippedPrfPasskeys)
            assertEquals(0, forApp.skippedPasskeys)
            val received = CxfCredentialCodec.decode(forApp.json).items.flatMap { it.passkeys }.single()
            assertEquals(ordinary.credentialId, received.credentialId)
            assertNull(received.blobs)
            assertFalse(forApp.json.contains("hmacCredentials"))
            val retained = CxfCredentialCodec.decode(exporter.prepare(target, setOf("passkey")).json)
                .items.flatMap { it.passkeys }.single { it.credentialId == withPrf.credentialId }
            assertEquals(PrfMigrationFixture.combined, retained.blobs!!.fields)
            assertEquals(withPrf.publicKey, retained.publicKey)
        } } finally { fixture.close() }
    }

    @Test fun prfSelectsOnlyTheMatchingCredentialOrFallsBackToEval() {
        val material = PrfMigrationFixture.prfOnly.getValue("hmacCredentials").jsonObject
        val allow = org.json.JSONArray("""[{"type":"public-key","id":"AQ"},{"type":"public-key","id":"Ag"}]""")
        val req = PrfMigrationFixture.request("Ag")
        val match = requireNotNull(PasskeyPrf.evaluateVerified(material, req, "Ag", allow))
        PrfMigrationFixture.verifyResults(match)
        val default = requireNotNull(PasskeyPrf.evaluateVerified(material, req, "AQ", allow)).getJSONObject("results")
        assertEquals(match.getJSONObject("results").getString("second"), default.getString("first"))
        assertEquals(1, default.length())
        req.remove("eval")
        assertNull(PasskeyPrf.evaluateVerified(material, req, "AQ", allow))
        assertTrue(runCatching { PasskeyPrf.evaluateVerified(material, req, "AQ", null) }.isFailure)
        assertTrue(runCatching { PasskeyPrf.evaluateVerified(material, PrfMigrationFixture.request("Aw"), "AQ", allow) }.isFailure)
        assertTrue(runCatching { PasskeyPrf.evaluateVerified(material, JSONObject("""{"eval":{"first":"!!"}}"""), "AQ", null) }.isFailure)
        assertNull(PasskeyPrf.evaluateVerified(material, JSONObject(), "AQ", null))
    }

    @Test fun selectedVaultRetainsProtectedBytesOrSkipsOnlyTheAffectedCredential() = runBlocking {
        val fixture = TransferFixture()
        try { with(fixture) {
            val ext = PrfMigrationFixture.combined
            val original = decoded().items.single()
            val item = original.copy(passkeys = original.passkeys.map { it.copy(blobs = PasskeyBlobs.parse(ext)) })
            val source = CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(item), "Fixture", setOf("basic-auth", "passkey")))
            for (target in listOf(ImportDestination.Local, keepass(), mdbx(), bitwarden())) {
                val preview = target.eligibleExchange(source)
                val result = importer.importExchange(source, target)
                assertEquals(target.kind.name, 0, result.failed)
                if (target.bitwardenId != null) {
                    assertEquals(0, preview.passkeyCount)
                    assertEquals(1, result.imported)
                    assertEquals(mapOf(CxfCredentialCodec.SkipReason.BW_PRF_CRED_LARGE to 1), result.skippedDuringDecode)
                    assertTrue(importedKeys(target).isEmpty())
                    continue
                }
                assertEquals(1, preview.passkeyCount)
                assertEquals(target.kind.name, 2, result.imported)
                assertEquals(0, result.skipped)
                val row = importedKeys(target).single()
                assertTrue(PasskeyPrivateKeyStore.isProtectedReference(row.privateKeyAlias))
                val parts = checkNotNull(PasskeyBlobMaterial.unpack(PasskeyPrivateKeyStore.resolve(context, row.privateKeyAlias)))
                assertKeySigns(parts.key)
                val read = PasskeyBlobAssertion.read(JSONObject("""{"getCredBlob":true,"largeBlob":{"read":true}}"""), parts.blobs)
                assertArrayEquals(byteArrayOf(0xa1.toByte(), 0x68) + "credBlob".toByteArray() + byteArrayOf(0x43, 0, -1, -2), read.signedExtensions)
                assertEquals("aGVsbG8", read.clientResults.getJSONObject("largeBlob").getString("blob"))
                val write = PasskeyBlobAssertion.read(JSONObject("""{"largeBlob":{"write":"YQ"}}"""), parts.blobs)
                assertFalse(write.clientResults.getJSONObject("largeBlob").getBoolean("written"))
                target.keepassId?.let { KeePassKdbxService.invalidateProcessCache(it) }
                // Parse actual exporter output independently of the CXF codec.
                val entries = JSONObject(CredentialExchangeExporter(context).prepare(target, setOf("passkey")).json)
                    .getJSONArray("accounts").getJSONObject(0).getJSONArray("items")
                val credential = (0 until entries.length()).map { entries.getJSONObject(it).getJSONArray("credentials").getJSONObject(0) }
                    .single { it.getString("credentialId") == credentialId }
                assertEquals(item.passkeys.single().key, credential.getString("key"))
                val out = credential.getJSONObject("fido2Extensions")
                val seeds = out.getJSONObject("hmacCredentials")
                val originalSeeds = JSONObject(PrfMigrationFixture.material)
                assertEquals(3, seeds.length())
                originalSeeds.keys().forEach { name -> assertEquals(originalSeeds.getString(name), seeds.getString(name)) }
                assertEquals("AP_-", out.getString("credBlob"))
                assertEquals(5, out.getJSONObject("largeBlob").getInt("uncompressedSize"))
                assertEquals("y0jNyckHAA", out.getJSONObject("largeBlob").getString("data"))
            }
        } } finally { fixture.close() }
    }
}
