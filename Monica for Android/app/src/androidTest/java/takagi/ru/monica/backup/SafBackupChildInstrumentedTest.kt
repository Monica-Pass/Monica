package takagi.ru.monica.backup

import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

/** Uses only the instrumentation APK's private SAF provider and synthetic bytes. */
class SafBackupChildInstrumentedTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext
    private val authority = inst.context.packageName + ".folder-backups"
    private val provider = Uri.parse("content://$authority")
    private val tree = DocumentsContract.buildTreeDocumentUri(authority, "folder332")
    private val dest get() = SafBackupDestination(app, tree)
    private var acquired = false
    private var owned = false

    private fun fixture(fault: String = "", reset: Boolean = false, grant: Boolean = false) {
        if (grant) app.contentResolver.call(Uri.parse("content://$authority-grant"), "grant", null, null)
        app.contentResolver.call(provider, "fixture", null, Bundle().apply {
            putString("fault", fault)
            putBoolean("reset", reset)
        })
    }

    @Before fun setup() {
        val pkg = app.packageName
        check(inst.context.packageName == "$pkg.test" &&
            (pkg.contains("folderbackup") || (pkg in setOf("takagi.ru.monica.pr201review", "takagi.ru.monica.modernformatfd") &&
                InstrumentationRegistry.getArguments().getString("isolatedPackage") == pkg))) { "Isolated test app required" }
        owned = true
        val alreadyGranted = app.contentResolver.persistedUriPermissions.any { it.uri == tree }
        fixture(reset = true, grant = true)
        app.contentResolver.takePersistableUriPermission(tree, SafBackupDestination.GRANTS)
        acquired = !alreadyGranted
    }

    @After fun cleanup() {
        if (owned) fixture(reset = true)
        if (acquired) app.contentResolver.releasePersistableUriPermission(tree, SafBackupDestination.GRANTS)
    }

    @Test fun grantedDirectChildCanBeWrittenAndVerified() {
        val file = File.createTempFile("child-archive-", ".zip", app.cacheDir)
        try {
            val contents = "Synthetic archive bytes".toByteArray()
            file.writeBytes(contents)
            val (uri, name) = dest.create(false, dest.list().map { it.uri }.toSet())
            dest.write(uri, file) {}
            val row = dest.list().single()
            assertEquals(uri.toString(), row.uri)
            assertEquals(name, row.name)
            val digest = file.inputStream().use { FolderBackupPolicy.digest(it, file.length()) {} }
            dest.verify(FolderBackupRecord(row.uri, tree.toString(), name, file.length(), digest, 1, "fixture", false)) {}
            assertArrayEquals(contents, app.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        } finally { file.delete() }
    }

    @Test fun uncheckedTargetsAreRejectedBeforeAnyBytesAreWritten() {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val previous = DocumentsContract.createDocument(app.contentResolver, parent, "application/zip", "previous.enc.zip")!!
        val original = "Already-backed-up bytes".toByteArray()
        app.contentResolver.openOutputStream(previous)!!.use { it.write(original) }
        val file = File.createTempFile("child-refusal-", ".zip", app.cacheDir)
        try {
            file.writeBytes("Different synthetic data".toByteArray())
            for (fault in listOf("existing-document", "tree-root", "unlisted-child", "duplicate-child", "loading-after-create")) {
                fixture(fault)
                val existing = dest.list().map { it.uri }.toSet()
                val error = runCatching {
                    val (created, _) = dest.create(false, existing)
                    dest.write(created, file) {}
                }.exceptionOrNull()
                assertTrue("$fault must reject the target", error is IOException || error is SecurityException)
                assertEquals(fault, 0, app.contentResolver.call(provider, "writeCount", null, null)!!.getInt("count", -1))
                assertArrayEquals(fault, original, app.contentResolver.openInputStream(previous)!!.use { it.readBytes() })
            }
        } finally { file.delete() }
    }
}
