package takagi.ru.monica.cloud.crypto

/**
 * Raised when Monica Cloud protocol v1 inputs, ciphertexts, or endpoints violate the contract.
 */
class MonicaCloudProtocolException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
