package takagi.ru.monica.utils

import java.util.concurrent.CancellationException

internal class PortableSecretExportException(
    val entryTitle: String,
    cause: Throwable,
    val recordType: Int? = null,
    val field: Int? = null,
) : IllegalStateException("Sensitive data could not be read for backup", cause)

/** Backups must contain portable values, never ciphertext bound to the current installation. */
internal object PortableSecretExportPolicy {
    fun resolve(
        storedValue: String,
        entryTitle: String,
        decryptIfNeeded: (String) -> String
    ): String = resolve(storedValue, entryTitle, null, null, decryptIfNeeded)

    fun resolve(
        storedValue: String,
        entryTitle: String,
        recordType: Int?,
        field: Int?,
        decryptIfNeeded: (String) -> String,
    ): String {
        if (storedValue.isEmpty()) return ""
        return try {
            decryptIfNeeded(storedValue)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw PortableSecretExportException(entryTitle, error, recordType, field)
        }
    }
}
