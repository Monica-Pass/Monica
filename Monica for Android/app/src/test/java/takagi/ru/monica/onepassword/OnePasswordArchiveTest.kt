package takagi.ru.monica.onepassword

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OnePasswordArchiveTest {
    @get:Rule val cache = TemporaryFolder()

    private fun archive(
        id: String = "a", size: Int = 3, path: String = "files/a___note.txt", version: Int = 3,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes.toByteArray())
                zip.closeEntry()
            }
            put(path, "one")
            put("export.attributes", """{"version":$version}""")
            put("export.data", """
                {"accounts":[{"vaults":[{"items":[{"uuid":"1","favIndex":1,"createdAt":23,
                "overview":{"title":"Example","url":"https://a.test","urls":[{"url":"https://b.test"}]},
                "details":{"notesPlain":"hello","loginFields":[{"designation":"password","value":"secret"},
                {"designation":"username","value":"demo"}],"passwordHistory":[{"value":"old","time":11}],
                "sections":[{"title":"Info","fields":[
                    {"title":"Code","value":{"string":"A"}},
                    {"title":"Code","value":{"concealed":"B"},"guarded":false},
                    {"title":"OTP","value":{"totp":"otpauth://totp/Test?period=60"}},
                    {"title":"Extra","value":{"future":{"test":2}}},
                    {"title":"Document","value":{"file":{"documentId":"$id","fileName":"note.txt","decryptedSize":$size}}}
                ]}]}}],"attrs":{"name":"First"}},
                {"attrs":{"name":"Second"},"items":[{"uuid":"2","categoryUuid":"006","state":"archived",
                "overview":{"title":"Example"},"details":{"documentAttributes":{
                "documentId":"b","fileName":"note.txt","decryptedSize":3}}}]}]}]}
            """.trimIndent())
            put("files/b___note.txt", "two")
        }
        return out.toByteArray()
    }

    @Test fun preservesOwnershipFieldsAndHistory() = runBlocking {
        OnePasswordArchive.read(archive().inputStream(), cache.root, {}) { content ->
            val row = content.passwords.first()
            assertEquals(2, content.passwords.size)
            assertFalse(row.isArchived)
            assertTrue(content.passwords.last().isArchived)
            assertEquals("https://a.test, https://b.test", row.website)
            assertEquals("demo", row.username)
            assertEquals("secret", row.password)
            assertEquals("hello", row.notes)
            assertTrue(row.isFavorite)
            assertEquals(23000L, row.createdAt.time)
            assertEquals("otpauth://totp/Test?period=60", row.authenticatorKey)
            val fields = content.customFieldsMap.getValue(row.id)
            assertEquals(listOf("A", "B"), fields.filter { it.title == "Info · Code" }.map { it.value })
            assertEquals(listOf(false, true, true, true), fields.take(4).map { it.isProtected })
            assertEquals("First", fields.last().value)
            assertEquals("Second", content.customFieldsMap.getValue(2L).last().value)
            assertEquals(11000L, content.passwordHistory.single().lastUsedAt)
            val plan = content.portableAttachments
            assertEquals(mapOf(1L to "one", 2L to "two"), plan.entries.associate {
                it.parentPasswordId to plan.payloads.getValue(it.payloadPath).readText()
            })
        }
        assertTrue(cache.root.listFiles()!!.isEmpty())
    }

    @Test fun invalidArchiveNeverReachesWriter() = runBlocking {
        for (bytes in listOf(archive(id = "missing"), archive(size = 4), archive(path = "files/../bad"), archive(version = 99))) {
            val error = runCatching {
                OnePasswordArchive.read(bytes.inputStream(), cache.root, {}) { fail("unexpected write") }
            }.exceptionOrNull()
            assertTrue(error is Exception)
            assertTrue(cache.root.listFiles()!!.isEmpty())
        }
    }

    @Test fun cleansUpOnCancellation() = runBlocking {
        val error = runCatching {
            OnePasswordArchive.read(archive().inputStream(), cache.root, {}) { throw CancellationException() }
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertTrue(cache.root.listFiles()!!.isEmpty())
    }
}
