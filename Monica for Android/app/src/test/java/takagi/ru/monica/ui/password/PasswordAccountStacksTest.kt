package takagi.ru.monica.ui.password

import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.PasswordGroupingConfig
import takagi.ru.monica.ui.accountStackKeys

class PasswordAccountStacksTest {
    private val config = PasswordGroupingConfig(false, StackCardMode.AUTO, "account", "strict", emptySet(), emptyMap(), "")
    private fun entry(id: Long, username: String = "") = PasswordEntry(
        id = id, title = "Site", website = "example.org", username = username, password = ""
    )

    @Test fun loginMatchesWinWithoutChainingOrDependingOnListOrder() {
        val entries = listOf(
            entry(1, "Alice@Example.org").copy(phone = "138 0000 0000"),
            entry(2, "alice@example.org"),
            entry(3, "13800000000"),
            entry(4).copy(phone = "13900000000|138-0000-0000")
        )
        val expected = mapOf(1L to "account:1", 2L to "account:1", 3L to "account:3", 4L to "account:3")
        assertEquals(expected, config.accountStackKeys(entries))
        assertEquals(expected, config.accountStackKeys(entries.reversed()))
    }

    @Test fun emptyOrUnrecognizedValuesStaySeparateEvenOnTheSameWebsite() {
        for (value in listOf("", "  ", "alice", "1234", "abc123456789", "alice@", "a@@a.org", "1234567890123456")) {
            val row = entry(1, value).copy(email = "|$value|", phone = "|$value|")
            assertEquals(emptyMap<Long, String>(), config.accountStackKeys(listOf(row, row.copy(id = 2))))
        }
    }
}
