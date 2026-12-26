package takagi.ru.monica.util

import android.net.Uri
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.decode
import app.keemobile.kotpass.database.modifiers.modifyParentGroup
import app.keemobile.kotpass.models.EntryFields
import app.keemobile.kotpass.models.EntryValue
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.system.measureNanoTime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.keepass.KeePassDeleteInvestigationTest
import takagi.ru.monica.rustcore.RustPasswordListCore
import takagi.ru.monica.security.analysisPasswordHash
import takagi.ru.monica.utils.CustomFieldBackupEntry
import takagi.ru.monica.utils.KeePassFieldReferenceResolver as Resolver
import takagi.ru.monica.utils.PasskeySupportCatalog
import takagi.ru.monica.utils.WebDavHelper

class LargeVaultPipelineTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun decodeAndResolveLargeKdbx() = runBlocking {
        KeePassDeleteInvestigationTest().scenario(databaseTransform = { db ->
            db.modifyParentGroup {
                copy(entries = entries + List(1700) { entries[it % entries.size].copy(uuid = UUID.randomUUID()) })
            }
        }) { _, service, id, _, uri ->
            val credentials = Credentials.from(EncryptedValue.fromString("Synthetic KDBX deletion test"))
            val start = System.nanoTime()
            val entries = context.contentResolver.openInputStream(uri)!!.use {
                KeePassDatabase.decode(it, credentials).content.group.entries
            }
            val decode = System.nanoTime() - start
            assertEquals(2000, entries.size)
            val serviceStart = System.nanoTime()
            val converted = service.readPasswordEntries(id).getOrThrow()
            val serviceRead = System.nanoTime() - serviceStart
            assertEquals(2000, converted.size)
            for (item in converted) {
                val index = item.title.removePrefix("Synthetic ").toInt()
                check(item.username == "user-$index" && item.password == "secret-$index")
                check(item.customFields.isEmpty())
            }
            val rows = entries.mapIndexed { index, entry ->
                entry.copy(fields = EntryFields.of(
                    "Title" to EntryValue.Plain("Synthetic-$index-site"),
                    "UserName" to EntryValue.Plain("user-$index")))
            }
            val queries = (1960 until 2000).map { "-$it-SITE" }
            val control = measureNanoTime {
                for ((i, query) in queries.withIndex()) {
                    val match = rows.first { Resolver.getFieldValue(it, "Title").contains(query, true) }
                    check(Resolver.getFieldValue(match, "UserName") == "user-" + (1960 + i))
                }
            }
            val indexed = Resolver.buildContext(rows)
            val pack = measureNanoTime { assertNotNull(indexed.titleSearch) }
            assertNotNull(RustPasswordListCore.filterNormalized(indexed.titleSearch!!, "-1999-site"))
            val search = measureNanoTime {
                for ((i, query) in queries.withIndex()) {
                    assertEquals("user-" + (1960 + i), Resolver.resolveValue("{REF:U@T:$query}", rows.first(), indexed))
                }
            }
            val duplicates = Resolver.buildContext(entries)
            assertEquals("user-2", Resolver.resolveValue("{REF:U@T:SYNTHETIC 2}", entries.first(), duplicates))
            assertEquals("{REF:U@T:missing}", Resolver.resolveValue("{REF:U@T:missing}", entries.first(), duplicates))
            Log.i("MonicaBatch", "kdbx2000 decodeNs=$decode serviceNs=$serviceRead linearNs=$control packNs=$pack lookupNs=$search")
        }
    }

    @Test fun securityIndexAndLongestSigninSuffixAgree() = runBlocking {
        val passwords = List(1000) { "synthetic-中文-" + (it % 900) }
        val old = ArrayList<String>()
        val control = measureNanoTime {
            for (text in passwords) old.add(MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
                .joinToString("") { "%02x".format(it) })
        }
        val keys = ArrayList<String>()
        val optimized = measureNanoTime { passwords.mapTo(keys, ::analysisPasswordHash) }
        check(keys == old && keys.toSet().size == 900)
        val catalog = PasskeySupportCatalog(context)
        val list = catalog.getSigninDomains()
        check(list.isNotEmpty())
        val hosts = List(1000) { if (it % 2 == 0) "login." + list[it % list.size] else "a$it.invalid" }
        for (host in listOf("", "www.", "例子.测试", "a.b.test:443", "A.B.TEST.", "ab.test")) {
            val domains = listOf("例子.测试", "b.test", "test")
            assertEquals(catalog.findMatchingDomain(host, domains), catalog.findMatchingDomain(host, domains.toSet()))
        }
        val expected = ArrayList<String?>()
        val linear = measureNanoTime { hosts.mapTo(expected) { catalog.findMatchingDomain(it, list) } }
        val suffix = measureNanoTime {
            val set = list.toHashSet()
            check(hosts.map { catalog.findMatchingDomain(it, set) } == expected)
        }
        assertEquals("b.test", catalog.findMatchingDomain("A.B.TEST.", setOf("test", "b.test")))
        assertNull(catalog.findMatchingDomain("ab.test", setOf("b.test")))
        Log.i("MonicaBatch", "health1000 oldNs=$control hexNs=$optimized linearNs=$linear suffixNs=$suffix")
        Unit
    }

    @Test fun legacyPasswordCsvMustParseBeforeMixedBackupCanReplaceLocalData() = runBlocking {
        val helper = WebDavHelper(context)
        val archive = File.createTempFile("mixed-passwords-", ".zip", context.cacheDir)
        suspend fun parse(passwordField: String, overwrite: Boolean) = try {
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("passwords.csv"))
                zip.write(("name,url,username,password,note\r\n" +
                    "First,https://a.invalid,u,first,ok\r\n" +
                    "Second,https://b.invalid,u,$passwordField,ok\r\n").toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("notes/one.json"))
                zip.write("""{"id":1,"title":"Note","itemData":"text"}""".toByteArray())
                zip.closeEntry()
            }
            helper.restoreFromBackupFile(archive, overwrite = overwrite, restoreMonicaConfig = false)
        } finally {
            archive.delete()
        }

        val valid = parse("\" second \" ", overwrite = true).getOrThrow()
        valid.content.portableAttachments.use {
            assertEquals(listOf("first", " second "), valid.content.passwords.map { it.password })
            assertEquals(1, valid.content.secureItems.size)
        }
        for (broken in listOf("\"second\" junk", "\"unfinished")) {
            val replacement = parse(broken, overwrite = true)
            replacement.getOrNull()?.content?.portableAttachments?.close()
            assertTrue(replacement.isFailure)
            val merge = parse(broken, overwrite = false).getOrThrow()
            merge.content.portableAttachments.use {
                assertTrue(merge.report.warnings.isNotEmpty())
                assertEquals(1, merge.content.secureItems.size)
            }
        }
    }

    @Test fun csvStreamRoundTripsTenThousandRowsAndImportsThroughManager() = runBlocking {
        val fields = arrayOf("Site", "https://example.invalid", "用户", " fixture,\"🔑\" ", "one\r\ntwo\n")
        val header = "name,url,username,password,note\n"
        val reference = StringWriter()
        val oldWrite = measureNanoTime {
            reference.buffered().use { out ->
                out.write(header)
                repeat(10_000) {
                    out.write(fields.joinToString(",") { field ->
                        if (',' in field || '"' in field || '\n' in field) "\"" + field.replace("\"", "\"\"") + "\"" else field
                    })
                    out.newLine()
                }
            }
        }
        val out = StringWriter()
        val write = measureNanoTime {
            out.buffered().use { writer ->
                writer.write(header)
                repeat(10_000) { CsvRecords.writeRow(writer, *fields) }
            }
        }
        val csv = out.toString()
        check(csv == reference.toString())
        val oldRead = measureNanoTime {
            StringReader(csv).buffered().use { input ->
                check(CsvRecords.read(input) == header.trimEnd())
                repeat(10_000) { check(CsvRecords.fields(CsvRecords.read(input)!!) == fields.asList()) }
                assertNull(CsvRecords.read(input))
            }
        }
        val read = measureNanoTime {
            CsvRecordStream(StringReader(csv).buffered()).use { input ->
                check(input.read() == header.trimEnd())
                repeat(10_000) { check(CsvRecords.fields(input.read()!!) == fields.asList()) }
                assertNull(input.read())
            }
        }
        val file = File.createTempFile("csv-synthetic", ".csv", context.cacheDir)
        try {
            file.writeText(csv)
            val importStart = System.nanoTime()
            val report = DataExportImportManager(context).importDataWithReport(Uri.fromFile(file),
                DataExportImportManager.CsvFormat.CHROME_PASSWORD).getOrThrow()
            val importTime = System.nanoTime() - importStart
            assertEquals(10_000, report.items.size)
            assertEquals(0, report.rejectedCount)
            check(report.items.all { it.notes == fields[4] && CsvPasswordData.decode(it.itemData)["password"] == fields[3] })
            val entry = PasswordEntry(id = 1L, title = fields[0], website = fields[1], username = fields[2],
                password = fields[3], notes = fields[4], email = "a@b.invalid", phone = "1\r2")
            val custom = listOf(CustomFieldBackupEntry("label", "a,\"b\"", true))
            val exporter = WebDavHelper(context)
            val export = WebDavHelper::class.java.getDeclaredMethod("exportPasswordsToCSV",
                List::class.java, File::class.java, Map::class.java).apply { isAccessible = true }
            val items = List(10_000) { entry.copy(id = it.toLong()) }
            val exportTime = measureNanoTime { export.invoke(exporter, items, file, mapOf(1L to custom)) }
            CsvRecordStream(file.bufferedReader()).use { input ->
                check(input.read()!!.endsWith(",email,phone,custom_fields"))
                repeat(items.size) { index ->
                    val row = CsvRecords.fields(input.read()!!)
                    check(row.size == 8 && row.take(4) == fields.take(4))
                    check(row[4].startsWith(fields[4]) && row[5] == entry.email && row[6] == entry.phone)
                    if (index == 1) assertEquals(custom, Json.decodeFromString<List<CustomFieldBackupEntry>>(row[7]))
                    else check(row[7].isEmpty())
                }
                assertNull(input.read())
            }
            val restoreStart = System.nanoTime()
            val imported = exporter.importPasswordsFromCSV(file)
            val restored = imported.passwords
            assertEquals(mapOf(restored[1].id to custom), imported.customFields)
            val restoreTime = System.nanoTime() - restoreStart
            assertEquals(items.size, restored.size)
            for (item in restored) {
                check(item.title == entry.title && item.website == entry.website)
                check(item.username == entry.username && item.password == entry.password && item.notes == entry.notes)
                check(item.phone == entry.phone && item.email == entry.email && item.updatedAt == entry.updatedAt)
            }
            file.writeText("\uFEFF\"Site\",https://example.invalid, user ,  ,\"[MonicaMeta] text\"\r\n")
            val first = exporter.importPasswordsFromCSV(file).passwords.single()
            check(first.username == " user " && first.password == "  " && first.notes == "[MonicaMeta] text")
            Log.i("MonicaBatch", "files10000 importNs=$importTime exportNs=$exportTime restoreNs=$restoreTime")
        } finally {
            check(file.delete())
        }
        Log.i("MonicaBatch", "csv10000 oldWriteNs=$oldWrite writeNs=$write oldReadNs=$oldRead readNs=$read")
        Unit
    }
}
