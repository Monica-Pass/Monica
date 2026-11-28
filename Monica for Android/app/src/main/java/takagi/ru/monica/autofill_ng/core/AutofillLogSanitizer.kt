package takagi.ru.monica.autofill_ng.core

/** Defense in depth only: callers must never send credential values as free-form messages. */
internal object AutofillLogSanitizer {
    private const val REDACTED = "[REDACTED]"
    private val secretKey = Regex("password|passwd|pwd|passphrase|secret|token|credential|otp|pin|fieldvalue|fieldtext|username|email|title|authorization|cookie|privatekey", RegexOption.IGNORE_CASE)
    private val sensitiveLabel = Regex(
        "(?:[\\w.-]*(?:password|passwd|pwd|passphrase|secret|token|credential|otp|pin|fieldvalue|fieldtext|authorization|cookie)[\\w.-]*|密码|密碼|口令|验证码)[\"']?\\s*[:=：]",
        RegexOption.IGNORE_CASE
    )

    fun text(value: String): String {
        // Redact the entire suffix: arbitrary generated secrets may contain quotes, commas,
        // braces and newlines. A delimiter-based replacement cannot find their safe end.
        val match = sensitiveLabel.find(value)
        val safe = if (match == null) value else value.take(match.range.first) + REDACTED
        return safe
            .replace(Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"), "***@***")
            .replace(Regex("\\b1[3-9]\\d{9}\\b"), "[PHONE]")
            .replace(Regex("\\b\\d{17}[0-9Xx]\\b"), "[ID]")
            .replace(Regex("\\b[A-Za-z0-9]{20,}\\b"), "[TOKEN]")
    }

    fun metadata(values: Map<String, Any>): Map<String, String> = values.mapValues { (key, value) ->
        val normalized = key.filter(Char::isLetterOrDigit).lowercase(java.util.Locale.ROOT)
        val safeMetric = value is Number && (normalized.endsWith("length") || normalized.endsWith("count") || normalized.endsWith("size"))
        when {
            value is Throwable -> value.javaClass.simpleName
            normalized in setOf("error", "errors", "exception", "stacktrace") -> REDACTED
            secretKey.containsMatchIn(normalized) && value !is Boolean && !safeMetric -> REDACTED
            value is Map<*, *> || value is Iterable<*> || value is Array<*> -> REDACTED
            else -> text(value.toString())
        }
    }

    // Exception messages (including cause messages) may be arbitrary credentials. Do not
    // stringify the Throwable, even if the usual password-label regex would pass it.
    fun errorMetadata(error: Throwable): Map<String, Any> = mapOf("errorType" to error)
}
