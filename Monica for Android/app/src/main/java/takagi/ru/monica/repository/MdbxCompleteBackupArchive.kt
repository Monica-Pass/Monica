package takagi.ru.monica.repository

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Transport envelope only: the native manifest authenticates the database and encrypted blobs. */
internal object MdbxCompleteBackupArchive {
    private const val DATABASE = "vault.mdbx"
    private const val MANIFEST = "vault.mdbx.backup.json"
    private val blob = Regex("vault\\.mdbx\\.blobs/[0-9a-f]{2}/[0-9a-f]{2}/[0-9a-f]{64}")
    private fun permitted(name: String) = name == DATABASE || name == MANIFEST || blob.matches(name)

    fun write(directory: File, output: OutputStream, authorize: () -> Unit) {
        require(File(directory, DATABASE).isFile && File(directory, MANIFEST).isFile)
        ZipOutputStream(output).use { zip ->
            // Ciphertext does not compress; use streaming with no compression work.
            zip.setLevel(0)
            directory.walkTopDown().filter { it.isFile }.forEach { file ->
                val name = file.relativeTo(directory).invariantSeparatorsPath
                if (permitted(name)) {
                    authorize()
                    require(file.canonicalPath.startsWith(directory.canonicalPath + File.separator))
                    zip.putNextEntry(ZipEntry(name))
                    file.inputStream().use { copy(it, zip, authorize) }
                    zip.closeEntry()
                }
            }
            authorize()
        }
    }

    fun read(input: InputStream, directory: File, authorize: () -> Unit): File {
        require(directory.isDirectory && directory.listFiles().orEmpty().isEmpty())
        val names = HashSet<String>()
        // Bound extraction by actual available storage, reserving room for the independent restore.
        var remaining = ((directory.usableSpace - 64L * 1024 * 1024) / 2).coerceAtLeast(0)
        ZipInputStream(input).use { zip ->
            while (true) {
                authorize()
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && permitted(entry.name) && names.add(entry.name) && names.size <= 1_000_002) {
                    "Invalid complete MDBX backup archive"
                }
                val target = File(directory, entry.name)
                require(target.canonicalPath.startsWith(directory.canonicalPath + File.separator))
                check(target.parentFile!!.mkdirs() || target.parentFile!!.isDirectory)
                check(target.createNewFile())
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        authorize()
                        val count = zip.read(buffer)
                        if (count < 0) break
                        require(count <= remaining) { "Not enough space to restore this backup" }
                        remaining -= count
                        output.write(buffer, 0, count)
                    }
                }
                zip.closeEntry()
            }
        }
        require(DATABASE in names && MANIFEST in names) { "Complete MDBX backup files are missing" }
        authorize()
        return File(directory, DATABASE)
    }

    private fun copy(input: InputStream, output: OutputStream, authorize: () -> Unit) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            authorize()
            val count = input.read(buffer)
            if (count < 0) return
            output.write(buffer, 0, count)
        }
    }
}
