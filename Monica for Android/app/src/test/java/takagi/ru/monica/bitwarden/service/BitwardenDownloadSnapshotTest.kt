package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class BitwardenDownloadSnapshotTest {
    private fun sync(rows: String, extra: String = "") = BitwardenWireJson.parseObject(
        """{"Profile":{"Id":"account"},"Ciphers":[$rows]$extra}""")

    @Test fun knownIdentitySurvivesRowDecodeFailureButNotAsAValidExportOrCreateLookup() {
        val doc = sync("""{"id":"ok","type":1},{"Id":"bad","type":1,"login":[] }""",
            ""","Folders":[{"Id":"folder","Name":{}}],"Sends":[{"id":"send","type":{}}]""")
        val download = BitwardenDownloadSnapshot.decode(doc)
        assertEquals(setOf("ok", "bad"), download.cipherIds)
        assertEquals(listOf("ok"), download.response.ciphers.map { it.id })
        assertEquals(setOf(SyncIssueKind.CIPHER to "bad", SyncIssueKind.FOLDER to "folder", SyncIssueKind.SEND to "send"),
            download.unreadable.toSet())
        assertEquals(setOf("folder"), download.folderIds)
        assertEquals(setOf("send"), download.sendIds)
        assertThrows(Exception::class.java) { BitwardenCipherDocument.decodeSync(doc) }
    }

    @Test fun absentCollectionsCannotBecomeDeletionLists() {
        for (extra in listOf("", ""","folders":null,"sends":null""")) {
            val doc = sync("", extra)
            val d = BitwardenDownloadSnapshot.decode(doc)
            assertNull(d.folderIds)
            assertNull(d.sendIds)
            assertThrows(Exception::class.java) { BitwardenCipherDocument.decodeSync(doc, requireFolders = true) }
        }
        val d = BitwardenDownloadSnapshot.decode(sync("", ""","folders":[],"sends":[]"""))
        assertEquals(emptySet<String>(), d.folderIds)
        assertEquals(emptySet<String>(), d.sendIds)
    }

    @Test fun ambiguousIdentitiesPermissionsAndSectionTypesRejectTheSnapshot() {
        val invalid = listOf(
            sync("""{"type":1}"""), sync("""{"id":"x","Id":"other","type":1}"""),
            sync("""{"id":"x","login":[]},{"Id":"x","type":1}"""), sync("null"),
            sync("""{"id":"x","organizationId":{},"type":1}"""),
            sync("""{"id":"x","organizationId":"org","viewPassword":"false","type":1}"""),
            sync("", ""","Folders":[{"id":"x"},{"Id":"x"}]"""), sync("", ""","sends":{"id":"x"}"""),
            BitwardenWireJson.parseObject("""{"profile":{"id":"x"},"ciphers":null}"""),
            BitwardenWireJson.parseObject("""{"profile":null,"ciphers":[]}""")
        )
        invalid.forEach { doc -> assertThrows(Exception::class.java) { BitwardenDownloadSnapshot.decode(doc) } }
    }
}
