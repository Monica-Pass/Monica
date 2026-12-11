package takagi.ru.monica.data.model

import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class WalletExpiryStatus { VALID, DUE_SOON, DUE_TODAY, EXPIRED }

/** Last usable local calendar date. Reading an item never normalizes or rewrites its stored text. */
object WalletExpiry {
    const val WARNING_DAYS = 30
    private val numericDate = Regex("""([0-9]{4})([-/.])([0-9]{1,2})\2([0-9]{1,2})""")
    private val chineseDate = Regex("""([0-9]{4})年([0-9]{1,2})月([0-9]{1,2})日""")

    fun bankCard(month: String, year: String): LocalDate? {
        val m = month.trim()
        val y = year.trim()
        if (m.length !in 1..2 || y.length !in setOf(2, 4) ||
            !m.all { it in '0'..'9' } || !y.all { it in '0'..'9' }) return null
        val fullYear = if (y.length == 2) 2000 + y.toInt() else y.toInt()
        if (fullYear == 0 || m.toInt() !in 1..12) return null
        return YearMonth.of(fullYear, m.toInt()).atEndOfMonth()
    }

    fun document(data: DocumentData): LocalDate? {
        // Templates also have a dedicated expiryDate. Departure, issue and points dates are distinct.
        val raw = data.expiryDate.trim()
        val parts = numericDate.matchEntire(raw)?.groupValues?.let { listOf(it[1], it[3], it[4]) }
            ?: chineseDate.matchEntire(raw)?.groupValues?.drop(1) ?: return null
        val (year, month, day) = parts.map(String::toInt)
        if (year == 0) return null
        return try { LocalDate.of(year, month, day) } catch (_: DateTimeException) { null }
    }

    fun status(expiry: LocalDate, today: LocalDate): WalletExpiryStatus =
        when (ChronoUnit.DAYS.between(today, expiry)) {
            in Long.MIN_VALUE until 0L -> WalletExpiryStatus.EXPIRED
            0L -> WalletExpiryStatus.DUE_TODAY
            in 1L..WARNING_DAYS.toLong() -> WalletExpiryStatus.DUE_SOON
            else -> WalletExpiryStatus.VALID
        }
}
