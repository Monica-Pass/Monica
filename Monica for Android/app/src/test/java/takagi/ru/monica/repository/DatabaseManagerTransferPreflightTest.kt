package takagi.ru.monica.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseManagerTransferPreflightTest {
    @Test
    fun `inbound binding index merges password sourced edges`() {
        val inbound = managerInboundReferenceIndex(
            mapOf("totp" to setOf("password")),
            mapOf("passkey" to setOf("password")),
            mapOf("sso-source" to setOf("password"), "password" to setOf("passkey")),
        )
        assertEquals(setOf("totp", "passkey", "sso-source"), inbound["password"])
        assertEquals(setOf("password"), inbound["passkey"])
    }

    @Test
    fun `native same format preflight avoids portable decode and checks every leaf`() {
        val manager = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerRepository.kt"
        ).readText().replace("\r\n", "\n")
        val portable = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerPortable.kt"
        ).readText().replace("\r\n", "\n")

        val preflight = manager.substringAfter("internal suspend fun preflightTransfer(")
            .substringBefore("suspend fun transfer(")
        val nativeBranch = preflight.substringAfter("if (nativeSameFormat)").substringBefore("} else {")
        val portableBranch = preflight.substringAfter("} else {").substringBefore("DatabaseManagerReport")
        assertTrue(nativeBranch.contains("leaves.forEach { managerPreflightNativeTransfer"))
        assertTrue(nativeBranch.contains("managerPreflightNativeTransferBindings"))
        assertFalse(nativeBranch.contains("DatabaseExportSnapshotLoader"))
        assertTrue(portableBranch.contains("DatabaseExportSnapshotLoader"))

        val nativeLeaf = portable.substringAfter("internal suspend fun managerPreflightNativeTransfer(")
            .substringBefore("internal suspend fun managerPreflightNativeTransferBindings(")
        assertTrue(nativeLeaf.contains("managerCapture"))
        assertTrue(nativeLeaf.contains("entry.history.none"))

        val nativeBindings = portable.substringAfter("internal suspend fun managerPreflightNativeTransferBindings(")
            .substringBefore("internal suspend fun managerPreflightTransferBindings(")
        assertTrue(nativeBindings.contains("readStoredEntries"))
        assertTrue(nativeBindings.contains("openNativeBrowser"))
        assertFalse(nativeBindings.contains("DatabaseExportSnapshotLoader"))
        assertFalse(nativeBindings.contains("MdbxConversionLogin"))
    }

    @Test
    fun `binding closure only preserves identities for same database moves`() {
        val portable = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerPortable.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(portable.contains("!copy && !crossFormat && source.database == target.database"))
        assertTrue(portable.contains("passwordBindingReferences"))
        assertTrue(portable.contains("itemReferences, passkeyReferences, passwordBindingReferences"))
    }

    private fun projectFile(relativePath: String): File {
        val candidates = mutableListOf<File>()
        var directory: File? = File(System.getProperty("user.dir") ?: ".")
        while (directory != null) {
            candidates += File(directory, relativePath)
            directory = directory.parentFile
        }
        return candidates.firstOrNull(File::isFile)
            ?: error("Unable to find project file: $relativePath")
    }
}
