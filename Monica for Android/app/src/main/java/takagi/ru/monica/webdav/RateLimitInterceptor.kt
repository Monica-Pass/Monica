package takagi.ru.monica.webdav

import okhttp3.Interceptor
import okhttp3.Response
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Independent accounts share a deadline only for the same origin and username. */
class RateLimitInterceptor(
    private val username: String = "",
    private val clock: () -> Long = { System.currentTimeMillis() },
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val scope = WebDavGateway.retryScope(request.url, username)
        val wait = WebDavBackoffState.suggestedWaitMillis(scope, clock())
        if (wait > 0) throw RateLimitedIOException("WebDAV Retry-After", wait)
        val response = chain.proceed(request)
        if (response.code == 429 || response.code == 503) {
            val now = clock()
            val retryAfter = parseRetryAfterMillis(response.header(HEADER_RETRY_AFTER), now)
            WebDavBackoffState.recordRateLimit(scope, retryAfter, now)
        }
        return response
    }

    companion object {
        internal const val HEADER_RETRY_AFTER = "Retry-After"

        internal fun parseRetryAfterMillis(headerValue: String?, now: Long): Long? {
            if (headerValue.isNullOrBlank()) return null
            val trimmed = headerValue.trim()
            trimmed.toLongOrNull()?.let { seconds ->
                if (seconds <= 0L) return null
                return seconds.coerceAtMost(Long.MAX_VALUE / 1000L) * 1000L
            }
            // HTTP-date formats permitted by RFC 7231 §7.1.1.1
            for (pattern in HTTP_DATE_FORMATS) {
                try {
                    val format = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("GMT")
                        isLenient = false
                    }
                    val parsed: Date = format.parse(trimmed) ?: continue
                    val delta = parsed.time - now
                    if (delta > 0L) return delta
                } catch (_: ParseException) {
                    // try next
                }
            }
            return null
        }

        private val HTTP_DATE_FORMATS = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy",
        )
    }
}
