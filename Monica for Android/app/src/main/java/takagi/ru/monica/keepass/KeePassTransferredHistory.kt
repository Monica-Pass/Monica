package takagi.ru.monica.keepass

import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.models.Entry
import app.keemobile.kotpass.models.EntryValue
import app.keemobile.kotpass.models.TimeData
import java.time.Instant

/** A local password-history row knows the password and exact time, not historical values of other fields. */
internal object KeePassTransferredHistory {
    private const val MILLIS_V1 = "Monica.PasswordHistory.v1.LastUsedMillis"

    fun version(entry: Entry, password: String, millis: Long): Entry {
        val time = Instant.ofEpochSecond(Math.floorDiv(millis, 1000L))
        // Native history restores through KeePass's existing UI. The protected extension retains
        // milliseconds which the KDBX timestamp encoding would otherwise round down to seconds.
        return entry.copy(
            times = TimeData(time, time, time, time, null),
            fields = entry.fields + listOf(
                "Password" to EntryValue.Encrypted(EncryptedValue.fromString(password)),
                MILLIS_V1 to EntryValue.Encrypted(EncryptedValue.fromString(millis.toString())),
            ),
            history = emptyList(),
        )
    }

    fun millis(entry: Entry): Long? =
        (entry.fields[MILLIS_V1] as? EntryValue.Encrypted)?.content?.toLongOrNull()
            ?.takeIf { entry.times?.lastModificationTime?.epochSecond == Math.floorDiv(it, 1000L) }
            ?: entry.times?.lastModificationTime?.toEpochMilli()
}
