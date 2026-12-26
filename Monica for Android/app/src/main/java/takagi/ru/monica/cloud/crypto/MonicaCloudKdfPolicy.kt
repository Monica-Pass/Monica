package takagi.ru.monica.cloud.crypto

enum class MonicaCloudKdfType(val value: Int) {
    PBKDF2_SHA256(0),
    ARGON2ID(1);

    companion object {
        fun fromValue(value: Int): MonicaCloudKdfType =
            entries.firstOrNull { it.value == value }
                ?: throw MonicaCloudProtocolException(
                    "Unsupported Monica Cloud KDF type $value; protocol v1 supports PBKDF2-SHA256 (0) and Argon2id (1)."
                )
    }
}

data class MonicaCloudKdfParameters(
    val type: MonicaCloudKdfType,
    val iterations: Int,
    val memoryKib: Int? = null,
    val parallelism: Int? = null,
) {
    companion object {
        val pbkdf2Default = MonicaCloudKdfParameters(
            type = MonicaCloudKdfType.PBKDF2_SHA256,
            iterations = MonicaCloudKdfPolicy.DEFAULT_PBKDF2_ITERATIONS,
        )

        val argon2idRecommended = MonicaCloudKdfParameters(
            type = MonicaCloudKdfType.ARGON2ID,
            iterations = MonicaCloudKdfPolicy.RECOMMENDED_ARGON2ID_ITERATIONS,
            memoryKib = MonicaCloudKdfPolicy.RECOMMENDED_ARGON2ID_MEMORY_KIB,
            parallelism = MonicaCloudKdfPolicy.RECOMMENDED_ARGON2ID_PARALLELISM,
        )
    }
}

object MonicaCloudKdfPolicy {
    const val DEFAULT_PBKDF2_ITERATIONS = 600_000
    const val MIN_PBKDF2_ITERATIONS = 100_000
    const val MAX_PBKDF2_ITERATIONS = 2_000_000

    const val RECOMMENDED_ARGON2ID_ITERATIONS = 3
    const val MIN_ARGON2ID_ITERATIONS = 1
    const val MAX_ARGON2ID_ITERATIONS = 10

    const val RECOMMENDED_ARGON2ID_MEMORY_KIB = 65_536
    const val MIN_ARGON2ID_MEMORY_KIB = 65_536
    const val MAX_ARGON2ID_MEMORY_KIB = 1_048_576

    const val RECOMMENDED_ARGON2ID_PARALLELISM = 4
    const val MIN_ARGON2ID_PARALLELISM = 1
    const val MAX_ARGON2ID_PARALLELISM = 16

    fun validate(parameters: MonicaCloudKdfParameters): MonicaCloudKdfParameters {
        when (parameters.type) {
            MonicaCloudKdfType.PBKDF2_SHA256 -> {
                if (parameters.iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
                    throw MonicaCloudProtocolException(
                        "PBKDF2 iterations must be between $MIN_PBKDF2_ITERATIONS and $MAX_PBKDF2_ITERATIONS."
                    )
                }
                if (parameters.memoryKib != null || parameters.parallelism != null) {
                    throw MonicaCloudProtocolException(
                        "PBKDF2 parameters must not include memory or parallelism values."
                    )
                }
            }

            MonicaCloudKdfType.ARGON2ID -> {
                if (parameters.iterations !in MIN_ARGON2ID_ITERATIONS..MAX_ARGON2ID_ITERATIONS) {
                    throw MonicaCloudProtocolException(
                        "Argon2id passes must be between $MIN_ARGON2ID_ITERATIONS and $MAX_ARGON2ID_ITERATIONS."
                    )
                }
                val memoryKib = parameters.memoryKib
                if (memoryKib == null || memoryKib !in MIN_ARGON2ID_MEMORY_KIB..MAX_ARGON2ID_MEMORY_KIB) {
                    throw MonicaCloudProtocolException(
                        "Argon2id memory must be between $MIN_ARGON2ID_MEMORY_KIB and $MAX_ARGON2ID_MEMORY_KIB KiB."
                    )
                }
                val parallelism = parameters.parallelism
                if (parallelism == null || parallelism !in MIN_ARGON2ID_PARALLELISM..MAX_ARGON2ID_PARALLELISM) {
                    throw MonicaCloudProtocolException(
                        "Argon2id parallelism must be between $MIN_ARGON2ID_PARALLELISM and $MAX_ARGON2ID_PARALLELISM."
                    )
                }
            }
        }
        return parameters
    }
}
