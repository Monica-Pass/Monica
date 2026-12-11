package takagi.ru.monica.keepass

import org.junit.Assert.*
import org.junit.Test

class KeePassFolderReadPathsTest {
    @Test fun slashAndLiteralPercentCollisionsAreUnresolvedInEitherOrder() {
        val groups = listOf("A/B", "A%2FB", "A%252FB", "A+B%20C", "%E4%B8%AA%E4%BA%BA", "Work", "Work")
        for (order in listOf(groups, groups.reversed())) {
            val paths = uniqueKeePassFolderReadPaths(order) { it }
            assertNull(paths["A/B"])
            assertNull(paths["A%2FB"])
            assertNull(paths["Work"])
            assertEquals("A%252FB", paths["A%252FB"])
            assertEquals("A+B%20C", paths["A+B C"])
            assertEquals("%E4%B8%AA%E4%BA%BA", paths["个人"])
        }
    }
}
