package takagi.ru.monica.ui.password

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.CustomField

class PasswordDetailFieldVisibilityTest {
    private fun field(title: String, value: String, id: Long = 1, protected: Boolean = false) =
        CustomField(id = id, entryId = 75, title = title, value = value, isProtected = protected)

    @Test fun repeatedLegacyMetadataDoesNotLeaveAnEmptySection() {
        val fields = listOf(field("MonicaId", "75"), field("LoginType", "PASSWORD"),
            field("MonicaLocalId", "0"), field("MonicaLoginType", "SSO"))
        assertTrue(PasswordDetailFieldVisibility.visibleFields(fields + fields).isEmpty())
        assertEquals(4, fields.size)
    }

    @Test fun userDuplicatesKeepIdentityOrderAndProtection() {
        val fields = listOf(field("Custom", "first", 1), field("Custom", "second", 2),
            field("Custom", "second", 3), field("Custom", "second", 4, protected = true))
        val visible = PasswordDetailFieldVisibility.visibleFields(fields)
        assertEquals(fields, visible)
        fields.zip(visible).forEach { (before, after) -> assertSame(before, after) }
    }

    @Test fun unknownNamesValuesAndCaseAreNotGuessedToBeMetadata() {
        val fields = listOf(field("MonicaFutureExtension", "75"), field("MonicaId", "user-defined-value"),
            field("LoginType", "future-type"), field("LoginType", "password"),
            field("monicaid", "75"), field("MonicaId ", "75"), field("MonicaId", "-1"))
        assertEquals(fields, PasswordDetailFieldVisibility.visibleFields(fields))
    }
}
