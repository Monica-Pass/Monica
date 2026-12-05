package takagi.ru.monica.ui.password

import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.LoginType

/** Display policy only: retained compatibility fields must still round-trip through storage/export. */
internal object PasswordDetailFieldVisibility {
    fun visibleFields(fields: List<CustomField>): List<CustomField> = fields.filterNot { field ->
        when (field.title) {
            "MonicaId", "MonicaLocalId" -> field.value.toLongOrNull()?.let { it >= 0 } == true
            "LoginType", "MonicaLoginType" -> LoginType.entries.any { it.name == field.value }
            else -> false
        }
    }
}
