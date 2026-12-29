package takagi.ru.monica.ui.components

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.repository.MdbxStoredFolderEntry

class StoragePickerFolderDisplayTest {
    @Test fun searchMatchesFullPathsWithoutChangingFolderNames() {
        for (query in listOf("Home > Shared", "Home/Shared", "home / shared", "me > Sha")) {
            assertTrue(query, matchesStoragePickerFolderQuery("Shared", "Home", query))
        }
        assertTrue(matchesStoragePickerFolderQuery("Archive", "Root / Work", "Root/Work/Archive"))
        assertTrue(matchesStoragePickerFolderQuery("CI/CD", "Work", "Work/CI/CD"))
        assertTrue(matchesStoragePickerFolderQuery("Inbox", null, "  "))
        assertFalse(matchesStoragePickerFolderQuery("Inbox", null, "/"))
        assertFalse(matchesStoragePickerFolderQuery("Shared", "Home", "Work/Shared"))
    }

    @Test fun malformedMdbxHierarchyKeepsTargetsWithoutRepeatingAncestors() {
        fun folder(id: String, parent: String?, name: String) =
            MdbxStoredFolderEntry(id, parent, name, name, 0)
        val nodes = buildMdbxFolderDisplayNodes(listOf(
            folder("root-folder", null, "Work"),
            folder("child", "root-folder", "Archive"),
            folder("self", "self", "SelfCycle"),
            folder("a", "b", "Cycle A"),
            folder("b", "a", "Cycle B"),
            folder("lasso", "a", "Lasso"),
            folder("orphan", "missing", "Orphan"),
        )).associateBy { it.folder.folderId }
        assertEquals(7, nodes.size)
        assertEquals("Work", nodes.getValue("child").display.parentPathLabel)
        assertNull(nodes.getValue("self").display.parentPathLabel)
        assertEquals("Cycle B", nodes.getValue("a").display.parentPathLabel)
        assertEquals("Cycle A", nodes.getValue("b").display.parentPathLabel)
        assertEquals("Cycle B / Cycle A", nodes.getValue("lasso").display.parentPathLabel)
        assertNull(nodes.getValue("orphan").display.parentPathLabel)
    }
}
