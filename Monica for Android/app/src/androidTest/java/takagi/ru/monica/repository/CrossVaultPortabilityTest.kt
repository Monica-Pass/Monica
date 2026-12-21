package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import app.keemobile.kotpass.models.EntryValue
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenSyncService
import takagi.ru.monica.bitwarden.service.SyncResult
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.credentialexchange.ImportDestinationKind.*
import takagi.ru.monica.data.*
import takagi.ru.monica.keepass.KeePassFieldChange
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import uniffi.mdbx_ffi.openVault

/** Each origin is authored in its own storage format. Check each physical destination,
 * including the fake server's authenticated wire fields, separately from the transfer reader. */
class CrossVaultPortabilityTest {
    private fun asset(name: String) = InstrumentationRegistry.getInstrumentation().context.assets
        .open("cross-vault/$name.json").bufferedReader().use { it.readText() }
    private val data = JSONObject(asset("portability"))
    private data class Field(val name: String, val value: String, val hidden: Boolean)
    private fun JSONArray.rows() = (0 until length()).map(::getJSONObject)
    private val login = data.getJSONObject("login")
    private val fields = login.getJSONArray("fields").rows().map { Field(it.getString("name"), it.getString("value"), it.getBoolean("hidden")) }
    private val username = login.getString("username")
    private val secret = login.getString("password")
    private val notes = login.getString("notes")

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @Test fun fixturesNameEverySerializedWalletProperty() {
        val schemas = mapOf(
            ItemType.NOTE to takagi.ru.monica.data.model.NoteData.serializer().descriptor,
            ItemType.TOTP to takagi.ru.monica.data.model.TotpData.serializer().descriptor,
            ItemType.BANK_CARD to takagi.ru.monica.data.model.BankCardData.serializer().descriptor,
            ItemType.DOCUMENT to takagi.ru.monica.data.model.DocumentData.serializer().descriptor,
            ItemType.BILLING_ADDRESS to takagi.ru.monica.data.model.BillingAddressData.serializer().descriptor,
            ItemType.PAYMENT_ACCOUNT to takagi.ru.monica.data.model.PaymentAccountData.serializer().descriptor)
        val variants = JSONArray(asset("wallet-variants")).rows()
        assertEquals(ItemType.entries.toSet() - ItemType.PASSWORD, schemas.keys)
        for ((type, schema) in schemas) {
            val keys = data.getJSONObject("wallet").getJSONObject(type.name).keys().asSequence().toMutableSet()
            variants.filter { it.getString("type") == type.name }.forEach { v ->
                keys.addAll(v.getJSONObject("fields").keys().asSequence())
            }
            assertEquals(type.name, (0 until schema.elementsCount).map(schema::getElementName).toSet(), keys)
        }
    }

    private suspend fun TransferFixture.dest(kind: ImportDestinationKind) = when (kind) {
        LOCAL -> ImportDestination.Local; KEEPASS -> keepass(); MDBX -> mdbx(); BITWARDEN -> bitwarden()
    }
    private fun scenario(block: suspend TransferFixture.(DatabaseManagerRepository) -> Unit) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = takagi.ru.monica.security.SecurityManager(context)
        val master = InstrumentationRegistry.getArguments().getString("testMasterPassword") ?: "Synthetic Bitwarden settings fixture 325!"
        check(if (security.isMasterPasswordSet()) security.unlockVaultWithPassword(master) else security.setMasterPassword(master))
        val f = TransferFixture()
        try { f.block(DatabaseManagerRepository(context)) } finally { f.close() }
    }

    private suspend fun TransferFixture.seed(d: ImportDestination, title: String, r: DatabaseManagerRepository) {
        when (d.kind) {
            LOCAL -> {
                val id = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = title, username = username,
                    website = "", password = security.encryptData(secret), notes = notes))
                fields.forEachIndexed { i, f -> db.customFieldDao().insert(CustomField(entryId=id, title=f.name,
                    value=f.value, isProtected=f.hidden, sortOrder=i)) }
            }
            KEEPASS -> {
                val native = r.keepass.openNativeBrowser(d.databaseId).getOrThrow()
                r.keepass.createNativeEntry(d.databaseId, native.rootGroup.identity.groupUuid, listOf(
                    KeePassFieldChange("Title", title), KeePassFieldChange("UserName",username), KeePassFieldChange("Password",secret,true),
                    KeePassFieldChange("Notes",notes)) + fields.map { KeePassFieldChange(it.name,it.value,it.hidden) },
                    native.sourceRevision.sha256).getOrThrow()
            }
            MDBX -> {
                val path = requireNotNull(db.localMdbxDatabaseDao().getDatabaseById(d.databaseId)).filePath
                val json = JSONObject().put("kind","password").put("monica_entry_id",UUID.randomUUID().toString())
                    .put("username",username).put("password_plain",secret).put("notes",notes).put("custom_fields",
                        JSONArray(fields.map { JSONObject().put("title",it.name).put("value",it.value).put("is_protected",it.hidden) }))
                openVault(path, "Synthetic transfer fixture password", "portability-fixture").use { vault ->
                    vault.createObject(Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId),"login",title,json.toString(),1u)
                }
                Mdbx2NativeReadSessions.clear()
            }
            BITWARDEN -> {
                fun enc(s:String) = BitwardenCrypto.encryptString(s,vaultKey)
                val wire = JSONObject().put("id",UUID.randomUUID().toString()).put("type",1).put("name",enc(title)).put("notes",enc(notes))
                    .put("revisionDate","2026-09-16T00:00:00Z").put("login",JSONObject().put("username",enc(username)).put("password",enc(secret)))
                    .put("fields",JSONArray(fields.map { JSONObject().put("name",enc(it.name)).put("value",enc(it.value)).put("type",if(it.hidden) 1 else 0) }))
                synchronized(remote.created) { remote.created += wire }
                val vault = requireNotNull(db.bitwardenVaultDao().getVaultById(d.databaseId))
                assertTrue(BitwardenSyncService(context).fullSync(vault,accessToken,vaultKey) is SyncResult.Success)
            }
        }
    }
    private suspend fun TransferFixture.verify(d: ImportDestination,title:String,r:DatabaseManagerRepository) {
        val actual = when(d.kind) {
            LOCAL -> {
                val row = importedPasswords(d).single { it.title==title && !it.isDeleted }
                assertEquals(username,row.username); assertEquals(secret,security.decryptData(row.password)); assertEquals(notes,row.notes)
                db.customFieldDao().getFieldsByEntryIdSync(row.id).map { Field(it.title,it.value,it.isProtected) }
            }
            KEEPASS -> {
                val file = keepassEntries(d.databaseId).single { it.fields["Title"]?.content==title }
                assertEquals(username,file.fields["UserName"]?.content); assertEquals(secret,file.fields["Password"]?.content)
                assertEquals(notes,file.fields["Notes"]?.content)
                file.fields.filterKeys { n -> fields.any { it.name==n } }.map { (n,v) -> Field(n,v.content,v is EntryValue.Encrypted) }
            }
            MDBX -> {
                Mdbx2NativeReadSessions.clear()
                val obj = r.mdbx.nativeBrowser(d.databaseId).objects.values.single { it.title==title }
                val physical = JSONObject(r.mdbx.nativeObject(d.databaseId,obj.id).payload)
                assertEquals(username,physical.getString("username")); assertEquals(secret,physical.getString("password_plain")); assertEquals(notes,physical.getString("notes"))
                physical.getJSONArray("custom_fields").rows().map { Field(it.getString("title"),it.getString("value"),it.getBoolean("is_protected")) }
            }
            BITWARDEN -> {
                fun dec(s:String) = BitwardenCrypto.decryptToString(s,vaultKey)
                val wire = remote.created.single { !it.has("deletedDate") && dec(it.getString("name"))==title }
                assertEquals(secret,dec(wire.getJSONObject("login").getString("password")))
                assertEquals(username,dec(wire.getJSONObject("login").getString("username")));assertEquals(notes,dec(wire.getString("notes")))
                wire.getJSONArray("fields").rows().map { Field(dec(it.getString("name")),dec(it.getString("value")),it.getInt("type")==1) }
            }
        }
        // Native clients may also store typed URI metadata separately from these user fields.
        assertEquals(fields,actual.filter { value -> fields.any { it.name==value.name } })
    }
    private fun route(from:ImportDestinationKind,to:ImportDestinationKind) = scenario { r ->
        val origin=dest(from); val destination=dest(to)
        for(copy in listOf(true,false)) {
            val title="$prefix-$from-$to-${if(copy) "copy" else "move"}"
            seed(origin,title,r)
            val source=DatabaseManagerLocation(origin); val target=DatabaseManagerLocation(destination)
            val id=r.browse(source).nodes.single { it.name==title }.id
            val result=r.transfer(source,target,setOf(id),copy)
            assertEquals("$from -> $to copy=$copy: ${result.failures}",1,result.completed)
            val account = if(to==BITWARDEN) destination else if(from==BITWARDEN && !copy) origin else null
            if(account!=null) assertTrue(BitwardenRepository.getInstance(context).sync(account.databaseId) is BitwardenRepository.SyncResult.Success)
            verify(destination,title,r)
            if(copy) verify(origin,title,r) else {
                if(from==BITWARDEN) assertTrue(remote.created.single { BitwardenCrypto.decryptToString(it.getString("name"),vaultKey)==title }.has("deletedDate"))
                else if (from == KEEPASS) assertTrue(r.keepass.openNativeBrowser(origin.databaseId).getOrThrow()
                    .entries.single { it.identity.entryUuid.toString() == id }.isInRecycleBin)
                else assertFalse(r.browse(source).nodes.any { it.id==id })
            }
        }
    }
    @Test fun localToKeePass() = route(LOCAL,KEEPASS)
    @Test fun localToMdbx() = route(LOCAL,MDBX)
    @Test fun localToBitwarden() = route(LOCAL,BITWARDEN)
    @Test fun keePassToLocal() = route(KEEPASS,LOCAL)
    @Test fun keePassToMdbx() = route(KEEPASS,MDBX)
    @Test fun keePassToBitwarden() = route(KEEPASS,BITWARDEN)
    @Test fun mdbxToLocal() = route(MDBX,LOCAL)
    @Test fun mdbxToKeePass() = route(MDBX,KEEPASS)
    @Test fun mdbxToBitwarden() = route(MDBX,BITWARDEN)
    @Test fun bitwardenToLocal() = route(BITWARDEN,LOCAL)
    @Test fun bitwardenToKeePass() = route(BITWARDEN,KEEPASS)
    @Test fun bitwardenToMdbx() = route(BITWARDEN,MDBX)

    private fun walletRoundTrip(via: ImportDestinationKind) = scenario { r ->
        val native = dest(via)
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val other = DatabaseManagerLocation(native)
        val wallet = data.getJSONObject("wallet")
        for (type in ItemType.entries.filterNot { it==ItemType.PASSWORD }) {
            val payload = wallet.getJSONObject(type.name)
            val title = "$prefix-${type.name}"
            val id = db.secureItemDao().insertItem(SecureItem(title=title,itemType=type,
                itemData=security.encryptData(payload.toString()),isFavorite=true))
            val out = r.transfer(local,other,setOf("item:$id"),true)
            assertEquals("$via $type outward: ${out.failures}",1,out.completed)
            val row = r.browse(other).nodes.single { it.name==title }
            if (via==KEEPASS) {
                val entry = keepassEntries(native.databaseId).single { it.fields["Title"]?.content==title }
                assertEquals(type.name,entry.fields["MonicaItemType"]?.content)
                if (type==ItemType.BANK_CARD) {
                    assertTrue(entry.fields.values.any { it is EntryValue.Encrypted && it.content==payload.getString("cardNumber") })
                } else assertTrue(entry.fields["MonicaItemData"] is EntryValue.Encrypted)
            } else {
                Mdbx2NativeReadSessions.clear()
                val stored = JSONObject(r.mdbx.nativeObject(native.databaseId,row.id).payload)
                assertTrue(stored.getBoolean("is_favorite"))
                val body = JSONObject(stored.getString("item_data"))
                for(key in payload.keys()) assertEquals("$type.$key", payload.get(key).toString(),body.get(key).toString())
            }
            val back = r.transfer(other,local,setOf(row.id),false)
            assertEquals("$via $type return: ${back.failures}",1,back.completed)
            val restored = db.secureItemDao().getAllItemsIncludingArchived().first().single { it.id!=id && it.title==title && ImportDestination.Local.contains(it) }
            assertEquals(type,restored.itemType); assertTrue(restored.isFavorite)
            val body = JSONObject(security.decryptDataIfMonicaCiphertext(restored.itemData))
            for (key in payload.keys()) assertEquals("$type.$key",payload.get(key).toString(),body.get(key).toString())
            if (via == KEEPASS) assertTrue(r.keepass.openNativeBrowser(native.databaseId).getOrThrow()
                .entries.single { it.identity.entryUuid.toString() == row.id }.isInRecycleBin)
            else assertFalse(r.browse(other).nodes.any { it.id==row.id })
        }
    }
    @Test fun allWalletTypesThroughKeePassFile() = walletRoundTrip(KEEPASS)
    @Test fun allWalletTypesThroughMdbxFile() = walletRoundTrip(MDBX)

    /** Transfer directly between the two native formats, then from each into Bitwarden.
     * Read the destination after a MOVE; the original Local seed is only the expectation. */
    private fun fileWalletRoutes(from: ImportDestinationKind) = scenario { r ->
        val source = DatabaseManagerLocation(dest(from))
        val file = DatabaseManagerLocation(dest(if (from == KEEPASS) MDBX else KEEPASS))
        val cloud = DatabaseManagerLocation(bitwarden())
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val ids = mutableSetOf<String>()
        for (type in ItemType.entries.filterNot { it == ItemType.PASSWORD }) {
            val expected = data.getJSONObject("wallet").getJSONObject(type.name)
            val id = db.secureItemDao().insertItem(SecureItem(title = "$prefix-$type", itemType = type,
                itemData = security.encryptData(expected.toString()), isFavorite = true))
            ids += "item:$id"
        }
        val seeded = r.transfer(local, source, ids, true)
        assertEquals(seeded.failures.toString(), ids.size, seeded.completed)
        for (type in ItemType.entries.filterNot { it == ItemType.PASSWORD }) {
            val title = "$prefix-$type"
            val expected = data.getJSONObject("wallet").getJSONObject(type.name)
            val key = r.browse(source).nodes.single { it.name == title }.id
            if (cloud.database.supportsWalletItem(type)) {
                val sent = r.transfer(source, cloud, setOf(key), true)
                assertEquals("$from -> BITWARDEN $type: " + sent.failures, 1, sent.completed)
                assertTrue(BitwardenRepository.getInstance(context).sync(cloud.database.databaseId) is BitwardenRepository.SyncResult.Success)
                assertTrue(remote.created.any { BitwardenCrypto.decryptToString(it.getString("name"), vaultKey) == title })
            } else {
                val denied = r.transfer(source, cloud, setOf(key), false)
                assertEquals(0, denied.completed); assertEquals(1, denied.failures.size)
                assertFalse(remote.created.any { BitwardenCrypto.decryptToString(it.getString("name"), vaultKey) == title })
            }
            val moved = r.transfer(source, file, setOf(key), false)
            assertEquals("$from -> " + file.database.kind + " $type: " + moved.failures, 1, moved.completed)
            val raw = if (file.database.kind == KEEPASS) {
                val native = keepassEntries(file.database.databaseId).single { it.fields["Title"]?.content == title }
                assertEquals(type.name, native.fields.getValue("MonicaItemType").content)
                val saved = r.kdbx.loadWorkspace(file.database.databaseId).getOrThrow().secureItems.single { it.item.title == title }
                security.decryptDataIfMonicaCiphertext(saved.item.itemData)
            } else {
                Mdbx2NativeReadSessions.clear()
                val saved = r.mdbx.nativeBrowser(file.database.databaseId).objects.values.single { it.title == title }
                JSONObject(r.mdbx.nativeObject(file.database.databaseId, saved.id).payload).getString("item_data")
            }
            assertPayload(type, expected, raw)
            if (from == KEEPASS) assertTrue(r.keepass.openNativeBrowser(source.database.databaseId).getOrThrow()
                .entries.single { it.identity.entryUuid.toString() == key }.isInRecycleBin)
            else assertFalse(r.browse(source).nodes.any { it.id == key })
        }
    }

    @Test fun keePassWalletsDirectlyToMdbxAndBitwarden() = fileWalletRoutes(KEEPASS)
    @Test fun mdbxWalletsDirectlyToKeePassAndBitwarden() = fileWalletRoutes(MDBX)

    private fun assertPayload(type: ItemType, expected: JSONObject, raw: String) {
        val actual = Json.parseToJsonElement(raw).jsonObject
        Json.parseToJsonElement(expected.toString()).jsonObject.forEach { (name, value) ->
            assertEquals("$type.$name", value, actual[name])
        }
    }

    /** Re-import the server response as a separate cipher so a surviving local mirror cannot
     * disguise dropped fields. Then send that fresh record on to the two file formats. */
    private fun walletThroughBitwarden(type: ItemType) = scenario { r ->
        val expected = data.getJSONObject("wallet").getJSONObject(type.name)
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val cloud = bitwarden()
        val target = DatabaseManagerLocation(cloud)
        val title = "$prefix-$type"
        val original = SecureItem(title = title, itemType = type, notes = "independent notes",
            isFavorite = true, itemData = security.encryptData(expected.toString()))
        val id = db.secureItemDao().insertItem(original)
        val moved = r.transfer(local, target, setOf("item:$id"), false)
        assertEquals(moved.failures.toString(), 1, moved.completed)
        val wire = remote.created.single()
        fun decrypt(value: String) = BitwardenCrypto.decryptToString(value, vaultKey)
        assertEquals(title, decrypt(wire.getString("name")))
        assertTrue(wire.getBoolean("favorite"))
        when (type) {
            ItemType.TOTP -> { assertEquals(1, wire.getInt("type"))
                assertTrue(decrypt(wire.getJSONObject("login").getString("totp")).contains(expected.getString("secret"))) }
            ItemType.NOTE -> { assertEquals(2, wire.getInt("type")); assertEquals(expected.getString("content"), decrypt(wire.getString("notes"))) }
            ItemType.BANK_CARD -> { assertEquals(3, wire.getInt("type")); assertEquals(expected.getString("cardNumber"), decrypt(wire.getJSONObject("card").getString("number"))) }
            ItemType.DOCUMENT -> { assertEquals(4, wire.getInt("type")); assertEquals(expected.getString("passportNumber"), decrypt(wire.getJSONObject("identity").getString("passportNumber"))) }
            else -> error("Unexpected wire type")
        }
        assertTrue(requireNotNull(db.secureItemDao().getItemById(id)).isDeleted)
        val peerTitle = "$title-peer"
        val peer = JSONObject(wire.toString()).put("id", UUID.randomUUID().toString())
            .put("name", BitwardenCrypto.encryptString(peerTitle, vaultKey))
        synchronized(remote.created) { remote.created += peer }
        assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),
            accessToken, vaultKey) is SyncResult.Success)
        val cold = db.secureItemDao().getAllItemsIncludingArchived().first().single { cloud.contains(it) && it.title == peerTitle }
        assertPayload(type, expected, security.decryptDataIfMonicaCiphertext(cold.itemData))
        assertEquals(original.notes, cold.notes)
        val sourceKey = "item:" + cold.id
        for (file in listOf(keepass(), mdbx())) {
            val copy = r.transfer(target, DatabaseManagerLocation(file), setOf(sourceKey), true)
            assertEquals("$type -> " + file.kind + ": " + copy.failures, 1, copy.completed)
            val raw = if (file.kind == KEEPASS) {
                val native = keepassEntries(file.databaseId).single { it.fields["Title"]?.content == peerTitle }
                assertEquals(type.name, native.fields.getValue("MonicaItemType").content)
                val workspace = r.kdbx.loadWorkspace(file.databaseId).getOrThrow()
                security.decryptDataIfMonicaCiphertext(workspace.secureItems.single { it.item.title == peerTitle }.item.itemData)
            } else {
                Mdbx2NativeReadSessions.clear()
                val row = r.mdbx.nativeBrowser(file.databaseId).objects.values.single { it.title == peerTitle }
                JSONObject(r.mdbx.nativeObject(file.databaseId, row.id).payload).getString("item_data")
            }
            assertPayload(type, expected, raw)
        }
        val back = r.transfer(target, local, setOf(sourceKey), false)
        assertEquals(back.failures.toString(), 1, back.completed)
        val restored = db.secureItemDao().getAllItemsIncludingArchived().first().single { ImportDestination.Local.contains(it) && it.title == peerTitle }
        assertPayload(type, expected, security.decryptDataIfMonicaCiphertext(restored.itemData))
        assertTrue(BitwardenRepository.getInstance(context).sync(cloud.databaseId) is BitwardenRepository.SyncResult.Success)
        assertTrue(peer.has("deletedDate"))
    }
    @Test fun totpThroughBitwardenWireAndBothFileFormats() = walletThroughBitwarden(ItemType.TOTP)
    @Test fun noteThroughBitwardenWireAndBothFileFormats() = walletThroughBitwarden(ItemType.NOTE)
    @Test fun cardThroughBitwardenWireAndBothFileFormats() = walletThroughBitwarden(ItemType.BANK_CARD)
    @Test fun identityThroughBitwardenWireAndBothFileFormats() = walletThroughBitwarden(ItemType.DOCUMENT)

    private fun TransferFixture.specializedWire(kind: String, title: String): JSONObject {
        val spec = JSONObject(asset("special-logins")).getJSONObject(kind)
        fun enc(s: String) = BitwardenCrypto.encryptString(s, vaultKey)
        val wire = JSONObject().put("id", UUID.randomUUID().toString()).put("name", enc(title))
            .put("revisionDate", "2026-12-07T10:00:00Z")
        val expected = spec.optJSONObject("fields") ?: JSONObject()
        if (kind == "SSH_KEY") {
            val ssh = spec.getJSONObject("sshKey")
            wire.put("type", 5).put("sshKey", JSONObject().apply { ssh.keys().forEach { put(it, enc(ssh.getString(it))) } })
                .put("fields", JSONArray().put(JSONObject().put("name", enc("monica_ssh_metadata"))
                    .put("type", 1).put("value", enc(spec.getJSONObject("metadata").toString()))))
        } else {
            wire.put("type", 1).put("login", JSONObject().put("password", enc(spec.optString("password", secret))))
                .put("fields", JSONArray(expected.keys().asSequence().map { name ->
                    JSONObject().put("name", enc(name)).put("value", enc(expected.getString(name)))
                        .put("type", if (name == "monica_wifi_data") 1 else 0)
                }.toList()))
        }
        return wire
    }

    private fun specializedWireLogin(kind: String) = scenario { r ->
        val cloud = bitwarden()
        val source = DatabaseManagerLocation(cloud)
        val title = "$prefix-$kind"
        val wire = specializedWire(kind, title)
        val spec = JSONObject(asset("special-logins")).getJSONObject(kind)
        val expected = spec.optJSONObject("fields") ?: JSONObject()
        synchronized(remote.created) { remote.created += wire }
        assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),
            accessToken, vaultKey) is SyncResult.Success)
        val row = importedPasswords(cloud).single { it.title == title }
        assertEquals(kind, row.loginType)
        for (target in listOf(ImportDestination.Local, keepass(), mdbx())) {
            val copy = r.transfer(source, DatabaseManagerLocation(target), setOf("password:" + row.id), true)
            assertEquals("$kind -> " + target.kind + ": " + copy.failures, 1, copy.completed)
            val snapshot = takagi.ru.monica.transfer.DatabaseExportSnapshotLoader(context)
                .forManager(target, takagi.ru.monica.data.BackupPreferences())
            val saved = snapshot.passwords.single { it.title == title }
            assertEquals(kind, saved.loginType)
            if (kind != "SSH_KEY") assertEquals(spec.optString("password", secret), security.decryptDataIfMonicaCiphertext(saved.password))
            when (kind) {
                "BARCODE" -> Unit // The native type and the exact payload (including its leading zero) are checked above.
                "WIFI" -> assertEquals(expected.getString("monica_wifi_data"), saved.wifiMetadata)
                "SSO" -> assertEquals(expected.getString("monica_sso_provider"), saved.ssoProvider)
                "SSH_KEY" -> {
                    val ssh = requireNotNull(takagi.ru.monica.data.model.SshKeyDataCodec.decode(saved.sshKeyData))
                    val expectedKey = spec.getJSONObject("sshKey")
                    assertEquals(expectedKey.getString("privateKey"), ssh.privateKeyOpenSsh)
                    assertEquals(expectedKey.getString("publicKey"), ssh.publicKeyOpenSsh)
                    assertEquals(expectedKey.getString("keyFingerprint"), ssh.fingerprintSha256)
                    assertEquals(Json.parseToJsonElement(spec.getJSONObject("metadata").toString()),
                        takagi.ru.monica.bitwarden.mapper.BitwardenSshKeyMapper.metadata(ssh))
                }
                else -> expected.keys().forEach { key ->
                    assertEquals(expected.getString(key), snapshot.fields.getValue(saved.id).single { it.title == key }.value)
                }
            }
            val location = DatabaseManagerLocation(target)
            val node = r.browse(location).nodes.single { it.name == title }
            val priorIds = remote.created.map { it.getString("id") }.toSet()
            val back = r.transfer(location, source, setOf(node.id), false)
            assertEquals("$kind return from " + target.kind + ": " + back.failures, 1, back.completed)
            val returned = remote.created.single { it.getString("id") !in priorIds }
            fun dec(value: String) = BitwardenCrypto.decryptToString(value, vaultKey)
            if (kind == "SSH_KEY" && returned.getInt("type") == 5) {
                spec.getJSONObject("sshKey").keys().forEach { name ->
                    assertEquals(spec.getJSONObject("sshKey").getString(name), dec(returned.getJSONObject("sshKey").getString(name)))
                }
                val meta = returned.getJSONArray("fields").rows().single { dec(it.getString("name")) == "monica_ssh_metadata" }
                assertEquals(1, meta.getInt("type"))
                assertEquals(Json.parseToJsonElement(spec.getJSONObject("metadata").toString()),
                    Json.parseToJsonElement(dec(meta.getString("value"))))
            } else {
                val properties = returned.getJSONArray("fields").rows().associate { dec(it.getString("name")) to dec(it.getString("value")) }
                if (kind == "SSH_KEY") {
                    val ssh = spec.getJSONObject("sshKey")
                    assertEquals(ssh.getString("publicKey"), properties["monica_ssh_public_key"])
                    assertEquals(ssh.getString("privateKey"), properties["monica_ssh_private_key"])
                    assertEquals(ssh.getString("keyFingerprint"), properties["monica_ssh_fingerprint"])
                    val meta = spec.getJSONObject("metadata")
                    for ((wireName, attribute) in listOf("algorithm" to "algorithm", "key_size" to "keySize",
                            "comment" to "comment", "format" to "format")) {
                        assertEquals(meta.get(attribute).toString(), properties["monica_ssh_" + wireName])
                    }
                } else {
                    expected.keys().forEach { assertEquals(expected.getString(it), properties[it]) }
                    assertEquals(spec.optString("password", secret), dec(returned.getJSONObject("login").getString("password")))
                }
            }
        }
        assertFalse(wire.has("deletedDate"))
    }
    @Test fun nativeWifiKeepsItsTypeAndConfiguration() = specializedWireLogin("WIFI")
    @Test fun nativeSsoKeepsItsTypeAndProvider() = specializedWireLogin("SSO")
    @Test fun nativeApiKeyKeepsEndpointAndKey() = specializedWireLogin("API_KEY")
    @Test fun nativeGpgKeepsPublicChunksFingerprintAndSecret() = specializedWireLogin("GPG_KEY")
    @Test fun nativeSshKeepsBothKeysAndFingerprint() = specializedWireLogin("SSH_KEY")
    @Test fun barcodeKeepsItsTypeAndLeadingZeroes() = specializedWireLogin("BARCODE")
    @Test fun anIncompleteSteamMaFileCannotHideOrRetireOtherLogins() = scenario { r ->
        val cloud = bitwarden()
        val badTitle = "$prefix-missing-mafile"
        val bad = specializedWire("STEAM_MAFILE", badTitle)
        synchronized(remote.created) { remote.created += bad }
        seed(cloud, prefix, r)
        val before = bad.toString()
        val incomplete = importedPasswords(cloud).single { it.title == badTitle }
        assertEquals("STEAM_MAFILE", incomplete.loginType)
        val bw = DatabaseManagerLocation(cloud)
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val key = r.browse(bw).nodes.single { it.name == prefix }.id
        assertEquals(1, r.transfer(bw, local, setOf(key), false).completed)
        verify(local.database, prefix, r)
        val denied = r.transfer(bw, local, setOf("password:" + incomplete.id), false)
        assertEquals(0, denied.completed); assertEquals(1, denied.failures.size)
        assertTrue(BitwardenRepository.getInstance(context).sync(cloud.databaseId) is BitwardenRepository.SyncResult.Success)
        assertEquals(before, bad.toString())
        assertFalse(db.bitwardenPendingOperationDao().hasActiveDeleteByCipher(cloud.databaseId, bad.getString("id")))
    }

    @Test fun foreignWireFieldTypesAreNeverDeletedFromAPartialLogin() = scenario { r ->
        val cloud = bitwarden()
        val source = DatabaseManagerLocation(cloud)
        val target = DatabaseManagerLocation(keepass())
        val cases = JSONObject(asset("native-fields")).getJSONArray("bitwarden").rows()
        for (case in cases) {
            val title = prefix + "-" + case.getString("case")
            seed(cloud, title, r)
            val wire = remote.created.last()
            val field = JSONObject().put("name", BitwardenCrypto.encryptString(case.getString("name"), vaultKey))
                .put("type", case.getInt("type"))
            if (case.has("value")) field.put("value", BitwardenCrypto.encryptString(case.getString("value"), vaultKey))
            if (case.has("linkedId")) field.put("linkedId", case.getInt("linkedId"))
            if (case.has("extension")) field.put("vendor", case.getJSONObject("extension"))
            synchronized(remote.created) {
                wire.getJSONArray("fields").put(field)
                wire.put("revisionDate", "2026-10-12T00:00:00Z")
            }
            assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),
                accessToken, vaultKey) is SyncResult.Success)
            val before = wire.toString()
            val key = r.browse(source).nodes.single { it.name == title }.id
            for (copy in listOf(true, false)) {
                val result = r.transfer(source, target, setOf(key), copy)
                assertEquals(case.getString("case"), 0, result.completed)
                assertEquals(1, result.failures.size)
                assertTrue(keepassEntries(target.database.databaseId).isEmpty())
                assertEquals(before, wire.toString())
                assertFalse(db.bitwardenPendingOperationDao().hasActiveDeleteByCipher(cloud.databaseId, wire.getString("id")))
            }
        }
    }

    @Test fun createReopenAndCheckInteroperabilityFiles() = scenario { r ->
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val k = keepass()
        val m = mdbx()
        val files = listOf(k, m)
        val vendor = JSONArray(asset("vendor-fields")).rows()
        val id = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "$prefix-vendor-fields", username = username,
            website = "", password = security.encryptData(secret)))
        val attachmentOwner = takagi.ru.monica.attachments.model.AttachmentOwner.password(id)
        val attachments = takagi.ru.monica.attachments.AttachmentContainer.facade(context)
        val binary = byteArrayOf(0, 1, 2, 9, 10, 13, 0x7f, -128, -1)
        try {
            attachments.addInlineAttachment(takagi.ru.monica.attachments.facade.AttachmentFacade.InlineUploadRequest(
                attachmentOwner, takagi.ru.monica.attachments.model.AttachmentSource.LOCAL, "sample.bin",
                "application/octet-stream", binary, true))
            db.customFieldDao().insertAll(vendor.mapIndexed { index, field ->
                CustomField(entryId = id, title = field.getString("name"), value = field.getString("value"),
                    isProtected = field.getBoolean("hidden"), sortOrder = index)
            })
            val ids = mutableSetOf("password:$id")
            for (type in ItemType.entries.filterNot { it == ItemType.PASSWORD }) {
                val title = "$prefix-$type"
                val payload = data.getJSONObject("wallet").getJSONObject(type.name)
                ids += "item:" + db.secureItemDao().insertItem(SecureItem(title = title, itemType = type,
                    itemData = security.encryptData(payload.toString()), isFavorite = true))
            }
            val variants = JSONArray(asset("wallet-variants")).rows().filterNot { it.optBoolean("unresolved") }
                .associate { variant ->
                    val type = ItemType.valueOf(variant.getString("type"))
                    val payload = JSONObject(data.getJSONObject("wallet").getJSONObject(type.name).toString())
                    val extra = variant.getJSONObject("fields")
                    extra.keys().forEach { payload.put(it, extra.get(it)) }
                    val title = "$prefix-variant-" + variant.getString("case")
                    ids += "item:" + db.secureItemDao().insertItem(SecureItem(title = title, itemType = type,
                        itemData = security.encryptData(payload.toString()), isFavorite = true))
                    title to (type to payload)
                }
            for (file in files) {
                val result = r.transfer(local, DatabaseManagerLocation(file), ids, true)
                assertEquals(file.kind.toString() + ": " + result.failures, ids.size, result.completed)
                val reopened = takagi.ru.monica.transfer.DatabaseExportSnapshotLoader(context).forManager(file, BackupPreferences())
                val attachment = reopened.attachments.single { it.fileName == "sample.bin" }
                assertEquals("application/octet-stream", attachment.mimeType)
                assertArrayEquals(binary, attachment.read())
                variants.forEach { (title, expected) ->
                    val item = reopened.secureItems.single { it.title == title }
                    assertEquals(expected.first, item.itemType)
                    val raw = security.decryptDataIfMonicaCiphertext(item.itemData)
                    if (expected.first == ItemType.TOTP) {
                        // The KDBX OTP reader omits properties equal to the serializer default.
                        val schema = takagi.ru.monica.data.model.TotpData.serializer()
                        assertEquals(title, Json.decodeFromString(schema, expected.second.toString()), Json.decodeFromString(schema, raw))
                    } else assertPayload(expected.first, expected.second, raw)
                }
            }
            val cloud = bitwarden()
            val kinds = JSONObject(asset("special-logins")).keys().asSequence().filterNot { it == "STEAM_MAFILE" }.toList()
            kinds.forEach { kind -> synchronized(remote.created) { remote.created += specializedWire(kind, "$prefix-$kind") } }
            assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),
                accessToken, vaultKey) is SyncResult.Success)
            val cloudSource = DatabaseManagerLocation(cloud)
            val typed = r.browse(cloudSource).nodes.filter { node -> kinds.any { node.name == "$prefix-$it" } }.map { it.id }.toSet()
            assertEquals(kinds.size, typed.size)
            for (file in files) {
                val result = r.transfer(cloudSource, DatabaseManagerLocation(file), typed, true)
                assertEquals(result.failures.toString(), kinds.size, result.completed)
            }
            // Steam uses a marker and an attachment in KDBX, but a native steam_mafile
            // object in MDBX. Exercise those stores rather than inventing a password row.
            val rawMaFile = asset("synthetic-mafile")
            val steamPayload = takagi.ru.monica.steam.importer.SteamMaFileParser().parse(rawMaFile, "fixture.maFile")
            val kSteam = takagi.ru.monica.steam.data.SteamKeePassAccountStore(r.kdbx)
            val mSteam = takagi.ru.monica.steam.data.SteamMdbxAccountStore(r.mdbx)
            val kRecord = kSteam.upsertPayload(k.databaseId, steamPayload)
            val maAttachment = r.kdbx.readEntryAttachments(k.databaseId, kRecord.entryUuid).getOrThrow().single()
            assertTrue(maAttachment.fileName.endsWith(".maFile", true))
            takagi.ru.monica.utils.KeePassKdbxService.invalidateProcessCache(k.databaseId)
            val fromKdbx = kSteam.loadAccounts(k.databaseId).single().account
            mSteam.upsertAccount(m.databaseId, null, fromKdbx)
            Mdbx2NativeReadSessions.clear()
            val fromMdbx = mSteam.loadAccounts(m.databaseId).single().account
            for (account in listOf(fromKdbx, fromMdbx)) {
                val decoded = Json.parseToJsonElement(account.rawSteamGuardJson).jsonObject
                Json.parseToJsonElement(rawMaFile).jsonObject.forEach { (name, value) -> assertEquals(name, value, decoded[name]) }
                assertEquals(steamPayload.steamId, account.steamId); assertEquals(steamPayload.sharedSecret, account.sharedSecret)
            }
            // Include a usable software signing key and its PRF material in the two reusable files.
            val sample = decoded().items.single()
            val key = sample.passkeys.single().copy(blobs = takagi.ru.monica.passkey.PasskeyBlobs.parse(PrfMigrationFixture.prfOnly))
            val exchange = CxfCredentialCodec.decode(CxfCredentialCodec.encode(
                listOf(sample.copy(logins = emptyList(), passkeys = listOf(key))), "Fixture", setOf("passkey")))
            for (file in files) {
                assertEquals(1, importer.importExchange(exchange, file).imported)
                file.keepassId?.let(takagi.ru.monica.utils.KeePassKdbxService::invalidateProcessCache)
                Mdbx2NativeReadSessions.clear()
                val exported = CredentialExchangeExporter(context).prepare(file, setOf("passkey"))
                val found = CxfCredentialCodec.decode(exported.json).items.flatMap { it.passkeys }.single()
                assertEquals(key.credentialId, found.credentialId)
                assertEquals(key.publicKey, found.publicKey)
                assertEquals(PrfMigrationFixture.prfOnly, found.blobs!!.fields)
            }
            val spec = JSONObject(asset("native-fields"))
            val kp = spec.getJSONObject("keepass")
            val tree = r.keepass.openNativeBrowser(k.databaseId).getOrThrow()
            val plugin = r.keepass.createNativeEntry(k.databaseId, tree.rootGroup.identity.groupUuid,
                listOf(KeePassFieldChange("Title", "Synthetic native plug-in"), KeePassFieldChange("Password", "sample", true),
                    KeePassFieldChange(kp.getString("pluginName"), kp.getString("pluginValue"), true),
                    KeePassFieldChange("Vendor field", "sample"), KeePassFieldChange("Reference", kp.getString("reference"))),
                tree.sourceRevision.sha256).getOrThrow()
            val next = r.keepass.openNativeBrowser(k.databaseId).getOrThrow()
            val aliases = r.keepass.createNativeEntry(k.databaseId, next.rootGroup.identity.groupUuid,
                listOf(KeePassFieldChange("Title", "Synthetic native aliases"), KeePassFieldChange("Password", "primary", true),
                    KeePassFieldChange(kp.getString("secondPasswordAlias"), "independent secondary secret", true)),
                next.sourceRevision.sha256).getOrThrow()
            val mFile = java.io.File(requireNotNull(db.localMdbxDatabaseDao().getDatabaseById(m.databaseId)).filePath)
            val foreignId = openVault(mFile.path, "Synthetic transfer fixture password", "cross-vault-fixture").use { vault ->
                val payload = spec.getJSONObject("mdbx").put("kind", "password").put("monica_entry_id", UUID.randomUUID().toString())
                    .put("username", username).put("password_plain", secret)
                vault.createObject(Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId),
                    "login", "Synthetic native MDBX extension", payload.toString(), 1u).objectId
            }
            Mdbx2NativeReadSessions.clear()
            for ((source, key) in listOf(k to plugin.identity.entryUuid.toString(), k to aliases.identity.entryUuid.toString(), m to foreignId)) {
                val sourceFile = if (source == k) keepassFile(k.databaseId) else mFile
                val before = sourceFile.readBytes()
                val denied = r.transfer(DatabaseManagerLocation(source), local, setOf(key), false)
                assertEquals(0, denied.completed); assertEquals(1, denied.failures.size)
                assertArrayEquals(before, sourceFile.readBytes())
            }
            assertEquals(11 + kinds.size + variants.size, keepassEntries(k.databaseId).size)
            assertEquals(10 + kinds.size + variants.size, r.mdbx.nativeBrowser(m.databaseId).objects.size)
            retainPortabilityFixture("cross-vault.kdbx", keepassFile(k.databaseId))
            // An active MDBX can reference ciphertext outside the database file. Use the
            // same complete-backup operation as the UI and open an independent restore.
            val archive = java.io.File.createTempFile("cross-vault-", ".mdbx.zip", context.cacheDir)
            try {
                archive.outputStream().use { r.mdbx.exportCompleteBackup(m.databaseId, it) }
                val restored = archive.inputStream().use {
                    r.mdbx.restoreCompleteBackup(it, MdbxVaultCredential(MdbxUnlockMethod.MASTER_PASSWORD,
                        "Synthetic transfer fixture password"))
                }
                try {
                    openVault(restored.path, "Synthetic transfer fixture password", "independent-backup-read").use { vault ->
                        val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                        val a = vault.listAttachments(root, null).single { it.fileName == "sample.bin" }
                        assertEquals("application/octet-stream", a.mediaType)
                        assertArrayEquals(binary, vault.readAttachmentContent(a.attachmentId, binary.size.toULong()))
                    }
                    retainPortabilityFixture("cross-vault.mdbx.zip", archive)
                } finally { r.mdbx.deleteOwnedVaultFile(restored) }
            } finally { archive.delete() }
        } finally {
            attachments.list(attachmentOwner).forEach { attachments.deleteAttachment(it.id) }
            db.customFieldDao().deleteByEntryId(id)
            db.passwordEntryDao().deletePasswordEntryById(id)
        }
    }

    @Test fun unsupportedWalletTypesLeaveNoBitwardenDraftAndKeepTheOriginal() = scenario { r ->
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val cloud = bitwarden()
        for (type in listOf(ItemType.PAYMENT_ACCOUNT, ItemType.BILLING_ADDRESS)) {
            val row = SecureItem(title = "$prefix-$type", itemType = type,
                itemData = security.encryptData(data.getJSONObject("wallet").getJSONObject(type.name).toString()))
            val id = db.secureItemDao().insertItem(row)
            for (copy in listOf(true, false)) {
                val result = r.transfer(local, DatabaseManagerLocation(cloud), setOf("item:$id"), copy)
                assertEquals(0, result.completed); assertEquals(1, result.failures.size)
                assertEquals(row.copy(id = id), db.secureItemDao().getItemById(id))
                assertTrue(db.secureItemDao().getAllItemsIncludingArchived().first().none { cloud.contains(it) })
                assertTrue(remote.created.isEmpty())
            }
        }
    }

    @Test fun conflictingReservedFieldsCannotBeRetiredFromAFlattenedWireProjection() = scenario { r ->
        val cloud = bitwarden()
        val file = keepass()
        fun enc(value: String) = BitwardenCrypto.encryptString(value, vaultKey)
        for (spec in JSONObject(asset("native-fields")).getJSONArray("collisions").rows()) {
            val type = spec.getInt("type")
            val title = "$prefix-collision-$type"
            val cipher = JSONObject().put("id", UUID.randomUUID().toString()).put("name", enc(title))
                .put("revisionDate", "2026-12-07T00:00:00Z").put("type", type)
                .put("fields", JSONArray().put(JSONObject().put("name", enc(spec.getString("first"))).put("value", enc("visible value")).put("type", 0))
                    .put(JSONObject().put("name", enc(spec.getString("second"))).put("value", enc("separate hidden value")).put("type", 1)))
            if (type == 1) cipher.put("login", JSONObject().put("password", enc(secret)))
            else cipher.put("card", JSONObject().put("number", enc("4111111111111111")))
            synchronized(remote.created) { remote.created += cipher }
            assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),
                accessToken, vaultKey) is SyncResult.Success)
            val before = cipher.toString()
            val location = DatabaseManagerLocation(cloud)
            val key = r.browse(location).nodes.single { it.name == title }.id
            for (copy in listOf(true, false)) {
                val result = r.transfer(location, DatabaseManagerLocation(file), setOf(key), copy)
                assertEquals(0, result.completed); assertEquals(1, result.failures.size)
                assertTrue(keepassEntries(file.databaseId).isEmpty())
                assertFalse(db.bitwardenPendingOperationDao().hasActiveDeleteByCipher(cloud.databaseId, cipher.getString("id")))
                assertEquals(before, cipher.toString())
            }
        }
    }

    @Test fun bitwardenVendorLoginMovesToKeePassAndBackWithoutReinterpretingUserFields() = scenario { r ->
        val cloud = bitwarden()
        val file = keepass()
        val fields = JSONArray(asset("vendor-fields")).rows().filter { it.getString("name").isNotBlank() }
            .map { Field(it.getString("name"), it.getString("value"), it.getBoolean("hidden")) }
        fun enc(value: String) = BitwardenCrypto.encryptString(value, vaultKey)
        fun dec(value: String) = BitwardenCrypto.decryptToString(value, vaultKey)
        val original = JSONObject().put("id", UUID.randomUUID().toString()).put("name", enc(prefix)).put("type", 1)
            .put("revisionDate", "2026-12-01T00:00:00Z").put("login", JSONObject().put("username", enc(username)).put("password", enc(secret)))
            .put("fields", JSONArray(fields.map {
                JSONObject().put("name", enc(it.name)).put("value", enc(it.value)).put("type", if (it.hidden) 1 else 0)
            }))
        synchronized(remote.created) { remote.created += original }
        val vault = requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId))
        assertTrue(BitwardenSyncService(context).fullSync(vault, accessToken, vaultKey) is SyncResult.Success)
        val bw = DatabaseManagerLocation(cloud)
        val kdbx = DatabaseManagerLocation(file)
        val out = r.transfer(bw, kdbx, setOf(r.browse(bw).nodes.single { it.name == prefix }.id), false)
        assertEquals(out.failures.toString(), 1, out.completed)
        assertTrue(BitwardenRepository.getInstance(context).sync(cloud.databaseId) is BitwardenRepository.SyncResult.Success)
        assertTrue(original.has("deletedDate"))
        val written = keepassEntries(file.databaseId).single()
        assertEquals(secret, written.fields.getValue("Password").content)
        assertNull(written.fields["_etm_plugin"])
        val reopened = r.kdbx.loadWorkspace(file.databaseId).getOrThrow().passwords.single()
        val uriFields = reopened.customFields.filter { it.title == takagi.ru.monica.data.model.PasswordUrlRules.FIELD }
        assertEquals(1, uriFields.size)
        assertFalse(uriFields.single().isProtected)
        assertEquals(emptyList<takagi.ru.monica.data.model.PasswordUrlRules.Rule>(),
            takagi.ru.monica.data.model.PasswordUrlRules.decode(uriFields.single().value))
        assertEquals(fields, (reopened.customFields - uriFields.toSet()).map { Field(it.title, it.value, it.isProtected) })
        val back = r.transfer(kdbx, bw, setOf(written.uuid.toString()), false)
        assertEquals(back.failures.toString(), 1, back.completed)
        val result = remote.created.single { !it.has("deletedDate") }
        assertNotEquals(original.getString("id"), result.getString("id"))
        assertEquals(secret, dec(result.getJSONObject("login").getString("password")))
        val uriRule = uriFields.single()
        assertEquals(fields + Field(uriRule.title, uriRule.value, false), result.getJSONArray("fields").rows().map {
            Field(dec(it.getString("name")), dec(it.getString("value")), it.getInt("type") == 1)
        })
        assertEquals(0, result.getJSONObject("login").optJSONArray("uris")?.length() ?: 0)
        assertTrue(r.keepass.openNativeBrowser(file.databaseId).getOrThrow().entries.single { it.identity.entryUuid == written.uuid }.isInRecycleBin)
    }

    @Test fun vendorFieldsSurviveActualLocalToKeePassMoveAndMoveBack() = scenario { r ->
        val vendor = InstrumentationRegistry.getInstrumentation().context.assets.open("cross-vault/vendor-fields.json")
            .bufferedReader().use { JSONArray(it.readText()).rows().map { v -> Field(v.getString("name"),v.getString("value"),v.getBoolean("hidden")) } }
        val id = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title=prefix,username=username,
            website="",password=security.encryptData(secret)))
        db.customFieldDao().insertAll(vendor.mapIndexed { i,f -> CustomField(entryId=id,title=f.name,value=f.value,isProtected=f.hidden,sortOrder=i) })
        val k = keepass(); val native=DatabaseManagerLocation(k); val local=DatabaseManagerLocation(ImportDestination.Local)
        val copy=r.transfer(local,native,setOf("password:$id"),false)
        assertEquals(copy.failures.toString(),1,copy.completed)
        assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(id)).isDeleted)
        val file=keepassEntries(k.databaseId).single()
        assertEquals(secret,file.fields.getValue("Password").content)
        assertNull(file.fields["_etm_plugin"])
        val reopened=r.kdbx.loadWorkspace(k.databaseId).getOrThrow().passwords.single()
        assertEquals(vendor,reopened.customFields.map { Field(it.title,it.value,it.isProtected) })
        val back=r.transfer(native,local,setOf(file.uuid.toString()),false)
        assertEquals(back.failures.toString(),1,back.completed)
        val row=importedPasswords(ImportDestination.Local).single { !it.isDeleted }
        assertEquals(secret,security.decryptData(row.password))
        assertEquals(vendor,db.customFieldDao().getFieldsByEntryIdSync(row.id).map { Field(it.title,it.value,it.isProtected) })
    }

    @Test fun opaqueWireItemDoesNotBlockItsNeighborAndCannotBeRetiredFromItsProjection() = scenario { r ->
        val cloud=bitwarden(); val location=DatabaseManagerLocation(cloud)
        val dest=DatabaseManagerLocation(keepass()); seed(cloud,"$prefix-good",r)
        val opaque=JSONObject(remote.created.single().toString()).put("id",UUID.randomUUID().toString())
            .put("name",BitwardenCrypto.encryptString("$prefix-opaque",vaultKey)).put("futureWireMetadata",JSONObject().put("v",3))
        synchronized(remote.created) { remote.created += opaque }
        assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),accessToken,vaultKey) is SyncResult.Success)
        val before=opaque.toString()
        val nodes=r.browse(location).nodes
        val rejected=r.transfer(location,dest,setOf(nodes.single { it.name=="$prefix-opaque" }.id),false)
        assertEquals(0,rejected.completed); assertEquals(1,rejected.failures.size)
        assertTrue(keepassEntries(dest.database.databaseId).isEmpty()); assertEquals(before,opaque.toString())
        val copied=r.transfer(location,dest,setOf(nodes.single { it.name=="$prefix-good" }.id),true)
        assertEquals(copied.failures.toString(),1,copied.completed)
        verify(dest.database,"$prefix-good",r)
        assertEquals(before,opaque.toString())
    }

    @Test fun keepassNoteWithIndependentProtectedFieldIsNotRetiredFromItsBodyAlone() = scenario { r ->
        val file = keepass()
        val native = r.keepass.openNativeBrowser(file.databaseId).getOrThrow()
        val extra = JSONObject(asset("native-fields")).getJSONObject("keepass").getJSONObject("walletExtra")
        val created = r.keepass.createNativeEntry(file.databaseId, native.rootGroup.identity.groupUuid, listOf(
            KeePassFieldChange("Title", prefix), KeePassFieldChange("Notes", "fixture body"),
            KeePassFieldChange("MonicaItemType", "NOTE"),
            KeePassFieldChange("MonicaItemData", JSONObject().put("content", "fixture body").toString(), true),
            KeePassFieldChange(extra.getString("name"), extra.getString("value"), true)
        ), native.sourceRevision.sha256).getOrThrow()
        val source = DatabaseManagerLocation(file)
        val before = keepassFile(file.databaseId).readBytes()
        for (copy in listOf(true, false)) {
            val result = r.transfer(source, DatabaseManagerLocation(ImportDestination.Local),
                setOf(created.identity.entryUuid.toString()), copy)
            assertEquals(result.failures.toString(), 0, result.completed)
            assertEquals(1, result.failures.size)
            assertArrayEquals(before, keepassFile(file.databaseId).readBytes())
            assertTrue(db.secureItemDao().getAllItemsIncludingArchived().first().none { it.title == prefix })
        }
    }

    @Test fun oldKeePassSha2MirrorsCanMoveOnlyWhenTheyAgreeWithTheProtectedUri() = scenario { r ->
        val file = keepass()
        val source = DatabaseManagerLocation(file)
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val expected = data.getJSONObject("wallet").getJSONObject("TOTP")
        for (conflict in listOf(true, false)) {
            val title = "$prefix-sha2-$conflict"
            val item = SecureItem(itemType = ItemType.TOTP, title = title, itemData = expected.toString())
            val fields = r.kdbx.buildSecureItemEntry(item).fields.entries.associate { (name, value) ->
                name to KeePassFieldChange(name, value.content, value is EntryValue.Encrypted)
            }.toMutableMap()
            // Reproduce the five redundant fields written by older Monica clients.
            listOf("TOTP Seed" to (if (conflict) "GEZDGNBVGY3TQOJQ" else expected.getString("secret")),
                "TOTP Settings" to "45;8", "TOTP Period" to "45", "TOTP Digits" to "8", "TOTP Algorithm" to "SHA256"
            ).forEach { (name, value) -> fields[name] = KeePassFieldChange(name, value, name == "TOTP Seed") }
            val tree = r.keepass.openNativeBrowser(file.databaseId).getOrThrow()
            val stored = r.keepass.createNativeEntry(file.databaseId, tree.rootGroup.identity.groupUuid,
                fields.values.toList(), tree.sourceRevision.sha256).getOrThrow()
            val before = keepassFile(file.databaseId).readBytes()
            val result = r.transfer(source, local, setOf(stored.identity.entryUuid.toString()), false)
            val copies = db.secureItemDao().getAllItemsIncludingArchived().first().filter { local.database.contains(it) && it.title == title }
            if (conflict) {
                assertEquals(0, result.completed); assertEquals(1, result.failures.size)
                assertArrayEquals(before, keepassFile(file.databaseId).readBytes())
                assertTrue(copies.isEmpty())
            } else {
                assertEquals(result.failures.toString(), 1, result.completed)
                assertPayload(ItemType.TOTP, expected, security.decryptDataIfMonicaCiphertext(copies.single().itemData))
                assertTrue(r.keepass.openNativeBrowser(file.databaseId).getOrThrow()
                    .entries.single { it.identity == stored.identity }.isInRecycleBin)
            }
        }
    }

    @Test fun bitwardenCardWithAnUnrecognizedNativeEnumKeepsItsEncryptedOriginal() = scenario { r ->
        val cloud = bitwarden()
        val file = keepass()
        val extra = JSONObject(asset("native-fields")).getJSONObject("cardTypeExtension")
        fun enc(s: String) = BitwardenCrypto.encryptString(s, vaultKey)
        val wire = JSONObject().put("id", UUID.randomUUID().toString()).put("type", 3).put("name", enc(prefix))
            .put("revisionDate", "2026-12-07T10:00:00Z").put("card", JSONObject().put("number", enc("4111111111111111")))
            .put("fields", JSONArray().put(JSONObject().put("name", enc(extra.getString("name")))
                .put("value", enc(extra.getString("value"))).put("type", 0)))
        synchronized(remote.created) { remote.created += wire }
        assertTrue(BitwardenSyncService(context).fullSync(requireNotNull(db.bitwardenVaultDao().getVaultById(cloud.databaseId)),
            accessToken, vaultKey) is SyncResult.Success)
        val source = DatabaseManagerLocation(cloud)
        val key = r.browse(source).nodes.single { it.name == prefix }.id
        val before = wire.toString()
        for (copy in listOf(true, false)) {
            val result = r.transfer(source, DatabaseManagerLocation(file), setOf(key), copy)
            assertEquals(result.failures.toString(), 0, result.completed)
            assertEquals(1, result.failures.size)
            assertTrue(keepassEntries(file.databaseId).isEmpty())
            assertFalse(db.bitwardenPendingOperationDao().hasActiveDeleteByCipher(cloud.databaseId, wire.getString("id")))
            assertEquals(before, wire.toString())
        }
    }

    @Test fun walletWithUnknownNestedDataDoesNotCreateAPartialBitwardenDraft() = scenario { r ->
        val cloud = bitwarden()
        val original = SecureItem(title = prefix, itemType = ItemType.NOTE,
            itemData = security.encryptData(JSONObject().put("content", "fixture note")
                .put("future", JSONObject().put("nested", JSONArray().put("keep"))).toString()))
        val id = db.secureItemDao().insertItem(original)
        for (copy in listOf(true, false)) {
            val result = r.transfer(DatabaseManagerLocation(ImportDestination.Local), DatabaseManagerLocation(cloud),
                setOf("item:" + id), copy)
            assertEquals(0, result.completed)
            assertEquals(1, result.failures.size)
            assertEquals(original.copy(id = id), db.secureItemDao().getItemById(id))
            assertTrue(db.secureItemDao().getAllItemsIncludingArchived().first().none { cloud.contains(it) })
            assertTrue(remote.created.isEmpty())
        }
    }

    @Test fun extendedWalletPayloadsSurviveAnMdbxFileAndMoveBack() = scenario { r ->
        val local = DatabaseManagerLocation(ImportDestination.Local)
        val file = DatabaseManagerLocation(mdbx())
        for (variant in JSONArray(asset("wallet-variants")).rows().filterNot { it.optBoolean("unresolved") }) {
            val type = ItemType.valueOf(variant.getString("type"))
            val expected = data.getJSONObject("wallet").getJSONObject(type.name).let { JSONObject(it.toString()) }
            val extra = variant.getJSONObject("fields")
            extra.keys().forEach { expected.put(it, extra.get(it)) }
            val title = prefix + "-" + variant.getString("case")
            val original = SecureItem(title = title, itemType = type, itemData = security.encryptData(expected.toString()))
            val id = db.secureItemDao().insertItem(original)
            val out = r.transfer(local, file, setOf("item:" + id), true)
            assertEquals(title + ": " + out.failures, 1, out.completed)
            assertEquals(original.copy(id = id), db.secureItemDao().getItemById(id))
            Mdbx2NativeReadSessions.clear()
            val native = r.mdbx.nativeBrowser(file.database.databaseId).objects.values.single { it.title == title }
            val raw = JSONObject(r.mdbx.nativeObject(file.database.databaseId, native.id).payload).getString("item_data")
            assertPayload(type, expected, raw)
            val back = r.transfer(file, local, setOf(native.id), false)
            assertEquals(title + ": " + back.failures, 1, back.completed)
            val restored = db.secureItemDao().getAllItemsIncludingArchived().first().single {
                it.title == title && it.id != id && local.database.contains(it)
            }
            assertPayload(type, expected, security.decryptDataIfMonicaCiphertext(restored.itemData))
            assertFalse(r.browse(file).nodes.any { it.id == native.id })
        }
    }

    @Test fun unresolvedWalletAttachmentsAndBindingsCannotBeRetiredIntoAnotherVault() = scenario { r ->
        val targets = listOf(keepass(), mdbx(), bitwarden()).map { DatabaseManagerLocation(it) }
        for (variant in JSONArray(asset("wallet-variants")).rows().filter { it.optBoolean("unresolved") }) {
            val type = ItemType.valueOf(variant.getString("type"))
            val payload = JSONObject(data.getJSONObject("wallet").getJSONObject(type.name).toString())
            val extra = variant.getJSONObject("fields")
            extra.keys().forEach { payload.put(it, extra.get(it)) }
            val row = SecureItem(title = prefix + "-" + variant.getString("case"), itemType = type,
                itemData = security.encryptData(payload.toString()))
            val id = db.secureItemDao().insertItem(row)
            for (target in targets) {
                val result = r.transfer(DatabaseManagerLocation(ImportDestination.Local), target, setOf("item:" + id), false)
                assertEquals(row.title + " -> " + target.database.kind, 0, result.completed)
                assertEquals(1, result.failures.size)
                assertEquals(row.copy(id = id), db.secureItemDao().getItemById(id))
                assertFalse(r.browse(target).nodes.any { it.name == row.title })
            }
        }
        assertTrue(remote.created.isEmpty())
    }

    @Test fun aCardFaceAndItsImageStayTogetherInAnActualMdbxFile() = moveCardFace(MDBX)
    @Test fun aCardFaceAndItsImageStayTogetherInAnActualKeePassFile() = moveCardFace(KEEPASS)
    @Test fun externalCardFaceSurvivesMdbxTransfer() = moveCardFace(MDBX, "external-front.jpg")
    @Test fun externalCardFaceSurvivesKeePassTransfer() = moveCardFace(KEEPASS, "external-front.jpg")
    private fun moveCardFace(kind: ImportDestinationKind, externalName: String? = null) = scenario { r ->
        val face = JSONArray(asset("wallet-variants")).rows().single { it.getString("case") == "missing-bank-face" }
            .getJSONObject("fields").getJSONObject("cardFace")
        if (externalName != null) face.put("imageAttachmentName", externalName)
        val name = face.getString("imageAttachmentName")
        val payload = JSONObject(data.getJSONObject("wallet").getJSONObject("BANK_CARD").toString()).put("cardFace", face)
        val id = db.secureItemDao().insertItem(SecureItem(title = prefix, itemType = ItemType.BANK_CARD,
            itemData = security.encryptData(payload.toString())))
        val bitmap = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        val jpeg = java.io.ByteArrayOutputStream().use { out ->
            try { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)); out.toByteArray() }
            finally { bitmap.recycle() }
        }
        val owner = takagi.ru.monica.attachments.model.AttachmentOwner.secureItem(id)
        val facade = takagi.ru.monica.attachments.AttachmentContainer.facade(context)
        facade.addInlineAttachment(takagi.ru.monica.attachments.facade.AttachmentFacade.InlineUploadRequest(
            owner, takagi.ru.monica.attachments.model.AttachmentSource.LOCAL, name, "image/jpeg", jpeg, true))
        val file = dest(kind)
        val moved = r.transfer(DatabaseManagerLocation(ImportDestination.Local), DatabaseManagerLocation(file), setOf("item:" + id), false)
        assertEquals(moved.failures.toString(), 1, moved.completed)
        assertTrue(requireNotNull(db.secureItemDao().getItemById(id)).isDeleted)
        Mdbx2NativeReadSessions.clear()
        val saved = takagi.ru.monica.transfer.DatabaseExportSnapshotLoader(context).forManager(file, BackupPreferences())
        val row = saved.secureItems.single { it.title == prefix }
        assertPayload(ItemType.BANK_CARD, payload, security.decryptDataIfMonicaCiphertext(row.itemData))
        val image = saved.attachments.single { it.owner == takagi.ru.monica.attachments.model.AttachmentOwner.secureItem(row.id) }
        assertEquals(name, image.fileName)
        assertArrayEquals(jpeg, image.read())
    }

    @Test fun delayedBitwardenTrashRetainsAnEditOnTheServer() = scenario { r ->
        val cloud = bitwarden()
        seed(cloud, prefix, r)
        val source = DatabaseManagerLocation(cloud)
        val key = r.browse(source).nodes.single { it.name == prefix }.id
        val result = r.transfer(source, DatabaseManagerLocation(ImportDestination.Local), setOf(key), false)
        assertEquals(result.failures.toString(), 1, result.completed)
        verify(ImportDestination.Local, prefix, r)
        val wire = remote.created.single()
        assertFalse(wire.has("deletedDate"))
        synchronized(remote.created) {
            wire.put("revisionDate", "2026-12-12T12:00:00Z")
            wire.put("notes", BitwardenCrypto.encryptString("Edited on second client", vaultKey))
        }
        val afterEdit = wire.toString()
        val reads = remote.cipherReads.get()
        BitwardenRepository.getInstance(context).sync(cloud.databaseId)
        assertEquals(afterEdit, wire.toString())
        assertTrue(remote.cipherReads.get() > reads)
        assertEquals(0, remote.trashRequests.get())
        verify(ImportDestination.Local, prefix, r)
    }

    @Test fun passwordHistoryRowsSurviveTheWireAndCannotBeDroppedByAFileMove() = scenario { r ->
        val local = DatabaseManagerLocation(ImportDestination.Local)
        seed(local.database, prefix, r)
        val original = importedPasswords(local.database).single()
        val dao = db.passwordHistoryDao()
        val old = listOf("older secret" to 1700000000000L, "oldest secret" to 1690000000000L)
        old.forEach { (value, time) -> dao.insert(PasswordHistoryEntry(entryId = original.id,
            password = security.encryptData(value), lastUsedAt = java.util.Date(time))) }
        val cloud = bitwarden()
        val target = DatabaseManagerLocation(cloud)
        val moved = r.transfer(local, target, setOf("password:" + original.id), false)
        assertEquals(moved.failures.toString(), 1, moved.completed)
        val history = remote.created.single().getJSONArray("passwordHistory").rows().map {
            BitwardenCrypto.decryptToString(it.getString("password"), vaultKey) to
                java.time.Instant.parse(it.getString("lastUsedDate")).toEpochMilli()
        }
        // Bitwarden appends new history at the end; Monica presents the newest first.
        assertEquals(old.asReversed(), history)
        val key = r.browse(target).nodes.single { it.name == prefix }.id
        val file = keepass()
        val refused = r.transfer(target, DatabaseManagerLocation(file), setOf(key), false)
        assertEquals(0, refused.completed); assertTrue(keepassEntries(file.databaseId).isEmpty())
        assertFalse(remote.created.single().has("deletedDate"))
        val back = r.transfer(target, local, setOf(key), false)
        assertEquals(back.failures.toString(), 1, back.completed)
        val restored = importedPasswords(local.database).single { !it.isDeleted }
        assertEquals(old, dao.getHistoryByEntryIdSync(restored.id).map { security.decryptData(it.password) to it.lastUsedAt.time })
    }
}
