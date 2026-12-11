package takagi.ru.monica.bitwarden

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale

/** Bitwarden wire timestamps have seconds and an explicit offset. Compare before rounding for display. */
internal object BitwardenWireTime {
    // Android 8–13 ISO_INSTANT expects a literal Z even for a valid numeric offset.
    private val timestamp = DateTimeFormatterBuilder().parseCaseInsensitive()
        .appendPattern("uuuu-MM-dd'T'HH:mm:ss")
        .optionalStart().appendFraction(ChronoField.NANO_OF_SECOND, 1, 9, true).optionalEnd()
        .appendOffset("+HH:MM", "Z")
        .toFormatter(Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

    fun parse(value: String): Instant = OffsetDateTime.parse(value, timestamp).toInstant()
}
