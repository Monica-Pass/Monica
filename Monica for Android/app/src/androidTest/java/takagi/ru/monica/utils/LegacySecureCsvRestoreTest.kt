package takagi.ru.monica.utils

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.R

class LegacySecureCsvRestoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val helper = WebDavHelper(context)
    private val header = "ID,Type,Title,Data,Notes,IsFavorite,ImagePaths,CreatedAt,UpdatedAt\n"
    private val note = "1,NOTE,First,text,,false,,1,1\n"

    private suspend fun read(overwrite: Boolean, vararg entries: Pair<String, String>): Result<RestoreResult> {
        val archive = File.createTempFile("legacy-secure-", ".zip", context.cacheDir)
        try {
            ZipOutputStream(archive.outputStream()).use { zip ->
                for ((name, data) in entries) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(data.toByteArray())
                    zip.closeEntry()
                }
            }
            return helper.restoreFromBackupFile(archive, overwrite = overwrite, restoreMonicaConfig = false)
        } finally {
            archive.delete()
        }
    }

    @Test fun brokenCsvBlocksReplacementBeforePendingFilesAreWritten() = runBlocking {
        val directory = File(context.filesDir, "password_icons").apply { mkdirs() }
        val icon = File.createTempFile("legacy-test-", ".png", directory)
        try {
            icon.writeText("original")
            val pending = "password_icons/${icon.name}" to "replacement"
            val valid = "passwords.csv" to "name,url,username,password,note\nSite,https://example.invalid,u,p,\n"
            for (damaged in listOf(
                "Monica_old_notes.csv" to header + note + "2,NOTE,truncated",
                "Monica_old_totp.csv" to header + "2,TOTP,short",
                "Monica_old_cards_docs.csv" to header + "2,UNKNOWN,bad,{},,false,,1,1",
                "secure_items.csv" to header + note + "2,NOTE,bad,text,,false,,1,1,\"unfinished",
                "backup.csv" to "",
                "Monica_old_other.csv" to header + "2,UNKNOWN,bad,{},,false,,1,1",
            )) {
                val result = read(true, pending, valid, damaged)
                result.getOrNull()?.content?.portableAttachments?.close()
                assertEquals(damaged.first, "original", icon.readText())
                assertEquals(damaged.first, context.getString(R.string.backup_parse_replace_blocked),
                    result.exceptionOrNull()?.message)
            }
            val complete = read(true, pending, valid, "Monica_old_notes.csv" to header + note).getOrThrow()
            complete.content.portableAttachments.use {
                assertTrue(complete.report.success)
                assertEquals("replacement", icon.readText())
                assertEquals("First", complete.content.secureItems.single().title)
                assertEquals(1, complete.report.restoredSuccessfully.notes)
            }
        } finally {
            icon.delete()
        }
    }

    @Test fun mergeKeepsReadableRowsAndReportsTheSkippedRecord() = runBlocking {
        val csv = header + note + "2,NOTE,short\n3,NOTE,Last,text,,false,,3,3"
        val merged = read(false, "Monica_old_notes.csv" to csv).getOrThrow()
        merged.content.portableAttachments.use {
            assertEquals(listOf("First", "Last"), merged.content.secureItems.map { it.title })
            assertFalse(merged.report.success)
            assertEquals(1, merged.report.failedItems.size)
            assertEquals(2, merged.report.restoredSuccessfully.notes)
            assertEquals(3, merged.report.backupContains.notes)
        }
    }
}
