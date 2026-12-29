package takagi.ru.monica.utils

import android.content.Context
import android.util.AtomicFile
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.keepass.KeePassChangeSet
import takagi.ru.monica.security.SecurityManager

/** One file per vault, guarded by the same mutation mutex as its working KDBX. */
internal class KeePassWorkingCopyJournal(private val context: Context, private val security: SecurityManager) {
    @Serializable
    data class Save(
        val databaseId: Long,
        val binding: String,
        val previousHash: String,
        val targetHash: String,
        val changes: List<KeePassChangeSet>,
    ) {
        init {
            require(previousHash != targetHash && changes.isNotEmpty())
            require(changes.all { it.databaseId == databaseId })
        }
    }

    fun prepare(save: Save) {
        check(!exists(context, save.databaseId))
        val file = atomic(context, save.databaseId)
        val directory = requireNotNull(file.baseFile.parentFile)
        check(directory.isDirectory || directory.mkdirs() || directory.isDirectory)
        val bytes = security.encryptData(Json.encodeToString(save)).toByteArray()
        val output = file.startWrite()
        try {
            output.write(bytes)
            file.finishWrite(output)
        } catch (error: Throwable) {
            file.failWrite(output)
            throw error
        }
        // AtomicFile can report a failed rename only through logcat.
        check(file.readFully().contentEquals(bytes))
    }

    fun read(databaseId: Long): Save? {
        if (!exists(context, databaseId)) return null
        val ciphertext = atomic(context, databaseId).readFully().decodeToString()
        check(security.looksLikeMonicaCiphertext(ciphertext))
        return Json.decodeFromString<Save>(security.decryptData(ciphertext)).also {
            check(it.databaseId == databaseId)
        }
    }

    fun complete(databaseId: Long) = atomic(context, databaseId).delete()

    companion object {
        private fun atomic(context: Context, id: Long) =
            AtomicFile(File(context.noBackupFilesDir, "keepass-working-copy/$id.enc"))

        fun exists(context: Context, id: Long): Boolean {
            val file = atomic(context, id).baseFile
            return file.exists() || File(file.path + ".bak").exists()
        }
    }
}
