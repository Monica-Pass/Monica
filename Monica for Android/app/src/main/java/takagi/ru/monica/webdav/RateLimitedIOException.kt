package takagi.ru.monica.webdav

import java.io.IOException

/** A server-specified Retry-After deadline is still in effect for this account. */
class RateLimitedIOException(
    message: String,
    val retryAfterMillis: Long? = null,
    cause: Throwable? = null,
) : IOException(message, cause)
