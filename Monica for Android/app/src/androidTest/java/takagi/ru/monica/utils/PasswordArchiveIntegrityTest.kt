package takagi.ru.monica.utils

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository

class PasswordArchiveIntegrityTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    private val helper by lazy { WebDavHelper(context) }
    private val dao get() = database.passwordEntryDao()
    private val fields get() = database.customFieldDao()
    private val archives = mutableListOf<File>()
    private var prepared = false
    private val secret = "  synthetic,密码\"\r\n  "
    private val note = "before\r\n[MonicaMeta] a=b\n"
    private val title = "Archive-Integrity-Fixture"
    private val header = "name,url,username,password,note"

    @Before fun requireDisposablePackage() {
        check(context.packageName.matches(Regex("takagi[.]ru[.]monica[.]rustlab[0-9]+[.]pickertest")))
        check(InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
        prepared = true
    }

    @After fun removeFixture() = runBlocking<Unit> {
        archives.forEach { it.delete() }
        if (prepared) {
            dao.getAllPasswordEntriesSync().filter { it.title == title }.forEach { dao.deletePasswordEntry(it) }
        }
    }

    private suspend fun seed(): List<PasswordEntry> = List(2) { index ->
        // Identical scalar fields must not coalesce these two owners during replacement.
        val entry = PasswordEntry(title = title, website = "https://a.invalid", username = " u ",
            password = security.encryptData(secret), notes = note)
        val id = dao.insertPasswordEntry(entry)
        fields.insert(CustomField(entryId = id, title = "custom", value = "unicode,汉字\"\n$index", isProtected = true))
        entry.copy(id = id)
    }

    private suspend fun export(rows: List<PasswordEntry>): File {
        val backup = helper.createBackupZip(rows, emptyList(),
            BackupPreferences(includePasskeys = false, includeImages = false, includeTrashAndHistory = false),
            allowBackupEncryption = false).getOrThrow().first
        archives += backup
        return backup
    }

    private fun zip(entries: Map<String, ByteArray>): File {
        val file = File.createTempFile("archive-integrity-", ".zip", context.cacheDir)
        archives += file
        ZipOutputStream(file.outputStream()).use { output ->
            entries.forEach { (name, bytes) ->
                output.putNextEntry(ZipEntry(name))
                output.write(bytes)
                output.closeEntry()
            }
        }
        return file
    }

    private fun contents(file: File) = ZipFile(file).use { archive ->
        archive.entries().asSequence().filterNot { it.isDirectory }.associate { entry ->
            entry.name to archive.getInputStream(entry).use { it.readBytes() }
        }
    }

    private suspend fun assertOriginals(rows: List<PasswordEntry>) {
        check(dao.getAllPasswordEntriesSync().size == rows.size)
        rows.forEachIndexed { index, row ->
            check(dao.getPasswordEntryById(row.id)?.password == row.password)
            val field = fields.getFieldsByEntryIdSync(row.id).single()
            check(field.isProtected && field.value == "unicode,汉字\"\n$index")
        }
    }

    private suspend fun reject(file: File, rows: List<PasswordEntry>) {
        val result = helper.restoreFromBackupFile(file, overwrite = true, restoreMonicaConfig = false)
        result.getOrNull()?.content?.portableAttachments?.close()
        check(result.isFailure)
        assertOriginals(rows)
    }

    private suspend fun roundTrip(csvOnly: Boolean) {
        val backup = export(seed())
        val file = if (csvOnly) {
            val csv = contents(backup).entries.single { it.key.endsWith("_password.csv") }
            zip(mapOf("passwords.csv" to csv.value))
        } else backup
        val result = helper.restoreFromBackupFile(file, overwrite = true, restoreMonicaConfig = false).getOrThrow()
        check(result.content.customFieldsMap.size == 2)
        val stats = BackupRestoreApplier.applyRestoreResult(context, result, PasswordRepository(dao),
            SecureItemRepository(database.secureItemDao()), true, "ArchiveIntegrity")
        check(stats.passwordImported == 2 && stats.passwordFailed == 0)
        val restored = dao.getAllPasswordEntriesSync()
        check(restored.size == 2)
        val values = restored.map { row ->
            check(row.username == " u " && row.notes == note && security.decryptData(row.password) == secret)
            val field = fields.getFieldsByEntryIdSync(row.id).single()
            check(field.title == "custom" && field.isProtected)
            field.value
        }
        check(values.toSet() == setOf("unicode,汉字\"\n0", "unicode,汉字\"\n1"))
    }

    @Test fun fullZipPreservesFieldOwners() = runBlocking { roundTrip(false) }

    @Test fun csvOnlyPreservesFieldOwners() = runBlocking { roundTrip(true) }

    @Test fun repeatedCsvMergeRespectsFieldValuesAndProtection() = runBlocking {
        val rows = seed()
        val csv = contents(export(rows)).entries.single { it.key.endsWith("_password.csv") }
        val file = zip(mapOf("passwords.csv" to csv.value))
        dao.deletePasswordEntry(rows.last())
        repeat(2) { attempt ->
            val result = helper.restoreFromBackupFile(file, overwrite = false, restoreMonicaConfig = false).getOrThrow()
            val stats = BackupRestoreApplier.applyRestoreResult(context, result, PasswordRepository(dao),
                SecureItemRepository(database.secureItemDao()), true, "ArchiveIntegrity")
            check(stats.passwordImported == 1 - attempt && stats.passwordFailed == 0)
            val owners = dao.getAllPasswordEntriesSync()
            check(owners.size == 2)
            val values = owners.map { owner ->
                val field = fields.getFieldsByEntryIdSync(owner.id).single()
                check(field.isProtected)
                field.value
            }
            check(values.toSet() == setOf("unicode,汉字\"\n0", "unicode,汉字\"\n1"))
        }
    }

    @Test fun missingMembersAndDuplicateOwnersBlockReplacement() = runBlocking {
        val rows = seed()
        val all = contents(export(rows))
        val keys = all.keys.filter { "/passwords/" in it && it.endsWith(".json") }
        check(keys.size == 2 && "monica_passwords.json" in all)
        val missing = all - keys.last()
        reject(zip(missing), rows)
        reject(zip(missing - "monica_passwords.json"), rows)
        reject(zip(all - keys.toSet()), rows)
        reject(zip(all + (keys.last() to all.getValue(keys.first()))), rows)
        reject(zip(all + (keys.last() to "{".toByteArray())), rows)
        val dbManifest = """{"version":1,"passwordCount":2,"nativeTokenCount":0}"""
        reject(zip(mapOf("database_export.json" to dbManifest.toByteArray(),
            "passwords/entry.json" to all.getValue(keys.first()))), rows)
        val legacy = helper.restoreFromBackupFile(zip(all - "monica_passwords.json"),
            overwrite = true, restoreMonicaConfig = false).getOrThrow()
        legacy.content.portableAttachments.use { check(legacy.content.passwords.size == 2) }
    }

    @Test fun malformedRowsNeverAuthorizeMixedReplacement() = runBlocking {
        val rows = seed()
        val valid = "$header\r\nFirst,a,u,p,ok\r\n"
        val invalid = listOf(
            (valid + "Broken,b,u").toByteArray(),
            (valid + "Broken,b,u,p").toByteArray(),
            (valid + "Broken,b,u,p,").toByteArray() + byteArrayOf(0xC3.toByte()),
            "$header,custom_fields\r\nBroken,b,u,p,n,{".toByteArray(),
            "$header,custom_fields\r\nBroken,b,u,p,n".toByteArray(),
            "name,url,username,note\r\nBroken,b,u,n".toByteArray(),
            "$header\r\n,,,,".toByteArray(),
            header.toByteArray(),
        )
        val noteJson = """{"id":1,"title":"Fixture-Note","itemData":"text"}""".toByteArray()
        invalid.forEach { reject(zip(mapOf("passwords.csv" to it, "notes/one.json" to noteJson)), rows) }
        reject(zip(mapOf("passwords.csv" to valid.toByteArray(), "Monica_a_password.csv" to valid.toByteArray())), rows)
    }

    @Test fun incompleteLegacyMergeCannotBeReusedForReplacement() = runBlocking {
        val originals = seed()
        val csv = "ID,Type,Title,Data,Notes,IsFavorite,ImagePaths,CreatedAt,UpdatedAt\n" +
            "1,NOTE,Readable,synthetic,,false,,1,1\n2,NOTE,truncated"
        val file = zip(mapOf("Monica_old_notes.csv" to csv.toByteArray()))
        reject(file, originals)
        val items = database.secureItemDao()
        val repository = SecureItemRepository(items)
        suspend fun apply(overwrite: Boolean): RestoreApplyStats {
            val parsed = helper.restoreFromBackupFile(file, overwrite = false, restoreMonicaConfig = false).getOrThrow()
            return BackupRestoreApplier.applyRestoreResult(context, parsed.copy(overwriteLocal = overwrite),
                PasswordRepository(dao), repository, true, "ArchiveIntegrity")
        }
        try {
            val rejected = runCatching { apply(true) }.exceptionOrNull()
            check(rejected is IllegalArgumentException && rejected.message == "Incomplete backup cannot replace local data")
            assertOriginals(originals)
            check(items.getActiveLocalItemsByTypeSync(ItemType.NOTE).isEmpty())
            check(apply(false).secureItemImported == 1)
            check(items.getActiveLocalItemsByTypeSync(ItemType.NOTE).single().title == "Readable")
            assertOriginals(originals)
        } finally {
            items.getActiveLocalItemsByTypeSync(ItemType.NOTE).filter { it.title == "Readable" }
                .forEach { items.deleteItem(it) }
        }
    }

    @Test fun replacementChecksPasswordsBeforeApplyingCategoriesAndFiles() = runBlocking {
        val rows = seed()
        val categoryDao = database.categoryDao()
        val name = "archive-" + java.util.UUID.randomUUID()
        val files = mapOf(
            "password_icons/$name.png" to File(context.filesDir, "password_icons/$name.png"),
            "attachments/$name.enc" to File(context.filesDir, "secure_attachments/$name.enc"),
            "folders/images/$name.enc" to File(context.filesDir, "secure_images/$name.enc"),
        )
        val category = """[{"name":"$name"}]""".toByteArray()
        val payloads = files.keys.associateWith { "replacement".toByteArray() } + ("categories.json" to category)
        check(categoryDao.findByNameForRestore(name).isEmpty() && files.values.none { it.exists() })
        try {
            files.values.forEach {
                it.parentFile!!.mkdirs()
                it.writeText("original")
            }
            reject(zip(payloads + ("passwords.csv" to "$header\ntruncated,row".toByteArray())), rows)
            reject(zip(payloads), rows)
            reject(zip(payloads + ("notes/invalid.json" to "{".toByteArray())), rows)
            val brokenCsv = "1,NOTE,First,text,,false,,1,1\n2,NOTE,truncated".toByteArray()
            val validJson = """{"id":1,"title":"First","itemData":"text"}""".toByteArray()
            reject(zip(payloads + mapOf("notes/one.json" to validJson, "Monica_old_notes.csv" to brokenCsv)), rows)
            val changed = files.filterValues { it.readText() != "original" }.keys
            val inserted = categoryDao.findByNameForRestore(name).isNotEmpty()
            check(!inserted && changed.isEmpty()) { "Rejected archive inserted category=$inserted, changed $changed" }

            val valid = zip(payloads + ("passwords.csv" to "$header\nSite,a,u,p,notes".toByteArray()))
            val result = helper.restoreFromBackupFile(valid, overwrite = true, restoreMonicaConfig = false).getOrThrow()
            result.content.portableAttachments.use {
                check(categoryDao.findByNameForRestore(name).size == 1)
                check(files.values.all { it.readText() == "replacement" })
            }
        } finally {
            files.values.forEach { it.delete() }
            categoryDao.findByNameForRestore(name).forEach { categoryDao.delete(it) }
        }
    }

    @Test fun incompleteHeadersCannotBecomePasswordRows() = runBlocking {
        val rows = seed()
        for (csv in listOf(
            "username,name,url,note\nu,Site,https://a.invalid,hello",
            "name,url,password,note\nSite,https://a.invalid,secret,hello",
            "name,url,username,passwrod,notes\nSite,https://a.invalid,u,secret,hello",
        )) reject(zip(mapOf("passwords.csv" to csv.toByteArray())), rows)
    }

    @Test fun emptyPasswordObjectsCannotSatisfyTheManifestCount() = runBlocking {
        val rows = seed()
        val all = contents(export(rows))
        val key = all.keys.first { "/passwords/" in it }
        val empty = all + (key to "{}".toByteArray())
        reject(zip(empty.filterKeys { !it.endsWith(".csv") }), rows)
        reject(zip(empty), rows)
    }

    @Test fun conflictingPasswordCopiesBlockReplacementEvenWithMatchingCounts() = runBlocking {
        val rows = seed()
        val all = contents(export(rows))
        val key = all.keys.first { "/passwords/" in it }
        for (name in listOf("password", "customFields", "notes")) {
            val changed = org.json.JSONObject(all.getValue(key).decodeToString()).apply { remove(name) }
            val damaged = all + (key to changed.toString().toByteArray())
            reject(zip(damaged), rows)
            reject(zip(damaged - "monica_passwords.json"), rows)
        }
    }

    @Test fun legacyRowsAndPasswordlessLoginsRemainReadable() = runBlocking {
        val csv = "Site,https://a.invalid,user,,notes here\nSecond,https://b.invalid,user,secret,other"
        val result = helper.restoreFromBackupFile(zip(mapOf("passwords.csv" to csv.toByteArray())),
            overwrite = true, restoreMonicaConfig = false).getOrThrow()
        result.content.portableAttachments.use {
            check(result.content.passwords.map { it.password } == listOf("", "secret"))
        }
        val row = """{"id":12,"title":"Passwordless","username":"user"}"""
        val json = helper.restoreFromBackupFile(zip(mapOf("passwords/a.json" to row.toByteArray())),
            overwrite = true, restoreMonicaConfig = false).getOrThrow()
        json.content.portableAttachments.use { check(json.content.passwords.single().password.isEmpty()) }
    }

    @Test fun ordinaryTextAndNonstandardColumnOrderSurvive() = runBlocking {
        val notes = listOf("user text [MonicaMeta] test=value", "user\r\n\r\n[MonicaMeta]test=value",
            "user\n\n[MonicaMeta]isFavorite=no|createdAt=1|updatedAt=1|sortOrder=0|isGroupCover=true")
        val csv = "\uFEFFname,url,password,username,note\r\n" +
            notes.joinToString("\r\n") { "Site,a,\" \" , u ,\"$it\"" }
        val result = helper.restoreFromBackupFile(zip(mapOf("passwords.csv" to csv.toByteArray())),
            overwrite = true, restoreMonicaConfig = false).getOrThrow()
        result.content.portableAttachments.use {
            check(result.content.passwords.map { it.notes } == notes)
            check(result.content.passwords.all { it.password == " " && it.username == " u " })
        }
    }
}
