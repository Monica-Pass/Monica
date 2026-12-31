package takagi.ru.monica.passkey.hardware

/**
 * Why a Credential Provider request was rejected before any security key was touched.
 *
 * Every value maps to a distinct user-facing message instead of the single
 * "request could not be verified" text: a missing or ambiguous framework request, an
 * untrusted browser, an origin/domain mismatch, a failed app-association check, or request
 * options this authenticator path cannot honour (extensions, enterprise attestation).
 */
enum class HardwareRequestFailure {
    MISSING_REQUEST,
    AMBIGUOUS_REQUEST,
    INVALID_REQUEST,
    BROWSER_NOT_TRUSTED,
    ORIGIN_MISMATCH,
    APP_NOT_ASSOCIATED,
    UNSUPPORTED_OPTION,
}

class HardwareRequestException(
    val failure: HardwareRequestFailure,
    val unsupportedOption: String? = null,
) : Exception(failure.name)
