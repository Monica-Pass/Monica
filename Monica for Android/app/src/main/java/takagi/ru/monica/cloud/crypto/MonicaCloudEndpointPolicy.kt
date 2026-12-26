package takagi.ru.monica.cloud.crypto

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * Validates user-supplied Monica Cloud server URLs.
 *
 * HTTPS is required except for explicit loopback hosts during local development/testing.
 * Credentials, queries, and fragments are rejected so tokens and secrets never leak into URLs.
 */
object MonicaCloudEndpointPolicy {
    const val MAXIMUM_ENDPOINT_LENGTH = 2048

    fun validateBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            throw MonicaCloudProtocolException("Monica Cloud server URL must not be empty.")
        }
        if (trimmed.length > MAXIMUM_ENDPOINT_LENGTH) {
            throw MonicaCloudProtocolException(
                "Monica Cloud server URL exceeds maximum length of $MAXIMUM_ENDPOINT_LENGTH characters."
            )
        }

        val uri = try {
            URI(trimmed)
        } catch (ex: URISyntaxException) {
            throw MonicaCloudProtocolException("Invalid Monica Cloud server URL.", ex)
        }

        if (!uri.isAbsolute || uri.rawAuthority.isNullOrBlank()) {
            throw MonicaCloudProtocolException("Monica Cloud server URL must be an absolute URL with a host.")
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https" && scheme != "http") {
            throw MonicaCloudProtocolException("Monica Cloud server URL must use https:// (or http:// on loopback).")
        }

        if (uri.rawUserInfo != null) {
            throw MonicaCloudProtocolException("Monica Cloud server URL must not contain credentials.")
        }
        if (uri.rawQuery != null) {
            throw MonicaCloudProtocolException("Monica Cloud server URL must not contain a query string.")
        }
        if (uri.rawFragment != null) {
            throw MonicaCloudProtocolException("Monica Cloud server URL must not contain a fragment.")
        }

        val host = uri.host?.takeIf { it.isNotBlank() }
            ?: throw MonicaCloudProtocolException("Monica Cloud server URL must specify a valid host.")

        if (scheme == "http" && !isLoopbackHost(host)) {
            throw MonicaCloudProtocolException("Monica Cloud requires HTTPS for non-loopback server URLs.")
        }

        val path = uri.rawPath.orEmpty().trimEnd('/')
        val portSuffix = if (uri.port != -1) ":${uri.port}" else ""
        return "$scheme://$host$portSuffix$path"
    }

    fun isLoopbackHost(host: String): Boolean {
        val normalized = host.trim().lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]")
        if (normalized == "localhost" || normalized == "::1") {
            return true
        }
        val octets = normalized.split('.')
        if (octets.size == 4) {
            val parsed = octets.map { part ->
                if (part.isEmpty() || !part.all { it in '0'..'9' }) return false
                part.toIntOrNull()?.takeIf { it in 0..255 } ?: return false
            }
            return parsed[0] == 127
        }
        return false
    }
}
