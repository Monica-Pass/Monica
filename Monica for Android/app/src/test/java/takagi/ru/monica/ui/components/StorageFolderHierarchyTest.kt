package takagi.ru.monica.ui.components

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.repository.MdbxStoredFolderEntry

class StorageFolderHierarchyTest {
    private val expansion = mutableMapOf<String, Boolean>()
    private val nodes = listOf("Work/Design/Email", "Home", "Work", "Home/Email", "Work/Design").map { pathAddress(it) }

    private fun rows(entries: List<FolderAddress> = nodes, query: String = "", selected: String = "") =
        visibleFolders(entries, { it.path }, { it }, { it.id == selected }, expansion, query)

    @Test fun selectionOpensAncestorsAndUserCollapseSurvivesSearch() {
        val selected = "Work/Design/Email"
        val expanded = rows(selected = selected)
        assertEquals(listOf("Home", "Work", "Design", "Email"), expanded.map { it.address.title })
        assertEquals(listOf(false, false), expanded.last().rails)
        expanded[1].toggle()
        assertEquals(2, rows(selected = selected).size)
        assertEquals("Work / Design", rows(query = "work / Design/EMAIL").single().subtitle)
        assertEquals("Home / Email", rows(query = "Home > Email").single().address.path)
        assertEquals(2, rows(selected = selected).size)
    }

    @Test fun missingParentsAndDuplicatePathsRemainReachable() {
        val entries = listOf("A/B", "X", "X", "X/Y").map { pathAddress(it) }
        val visible = rows(entries)
        assertEquals(4, visible.map { it.key }.distinct().size)
        assertEquals("A", visible.first().subtitle)
        assertEquals("X", visible.last().subtitle)
    }

    @Test fun mdbxUsesNativeIdsAndPreservesSameNamedSiblings() {
        val entries = mdbxAddresses(listOf(
            MdbxStoredFolderEntry("1", null, "Work", "", 0),
            MdbxStoredFolderEntry("2", "1", "Email", "", 0),
            MdbxStoredFolderEntry("3", "1", "Email", "", 0),
        ))
        val result = rows(entries.map { it.second }, query = "Work/Email")
        assertEquals(listOf("2", "3"), result.map { it.address.id })
        assertEquals(2, result.map { it.key }.distinct().size)
    }

    @Test fun cyclesAndOrphansStaySelectableWithoutRepeatingPathSegments() {
        val entries = mdbxAddresses(listOf(
            MdbxStoredFolderEntry("a", "b", "Alpha", "", 0),
            MdbxStoredFolderEntry("b", "a", "Beta", "", 0),
            MdbxStoredFolderEntry("c", "missing", "Orphan", "", 0),
        )).map { it.second }
        assertEquals(3, rows(entries).size)
        assertEquals("b", rows(entries, query = "Alpha/Beta").single().address.id)
        assertTrue(entries.all { it.parentNames.size <= 1 })
    }
}
