package takagi.ru.monica.passkey

import org.bouncycastle.asn1.nist.NISTObjectIdentifiers
import org.bouncycastle.jce.provider.BouncyCastleProvider
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_ES256
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_ES384
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_ESP384
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_ML_DSA_44
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_ML_DSA_65
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_ML_DSA_87
import takagi.ru.monica.data.PasskeyEntry.Companion.ALGORITHM_RS256
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

internal object PasskeyAlgorithms {
    // Use the bundled implementation explicitly; Android also has a provider called "BC".
    val provider by lazy { BouncyCastleProvider() }
    val mlDsaNames = mapOf(ALGORITHM_ML_DSA_44 to "ML-DSA-44", ALGORITHM_ML_DSA_65 to "ML-DSA-65",
        ALGORITHM_ML_DSA_87 to "ML-DSA-87")
    val mlDsaOids = mapOf(NISTObjectIdentifiers.id_ml_dsa_44 to ALGORITHM_ML_DSA_44,
        NISTObjectIdentifiers.id_ml_dsa_65 to ALGORITHM_ML_DSA_65, NISTObjectIdentifiers.id_ml_dsa_87 to ALGORITHM_ML_DSA_87)
    val bitwardenCurves = mapOf(ALGORITHM_ES256 to "P-256", ALGORITHM_ES384 to "P-384")
    val portable = bitwardenCurves.keys + ALGORITHM_ESP384 + mlDsaNames.keys

    fun bitwardenAlgorithm(name: String?, curve: String?, fallback: Int = ALGORITHM_ES256): Int {
        val algorithm = when (name?.trim()?.lowercase()) {
            null, "" -> if (curve == "P-384") ALGORITHM_ES384 else fallback
            "ecdsa" -> if (curve == "P-384") ALGORITHM_ES384 else ALGORITHM_ES256
            "es256" -> ALGORITHM_ES256
            "es384" -> ALGORITHM_ES384
            "rsa", "rs256" -> ALGORITHM_RS256
            "ps256" -> -37
            "eddsa", "ed25519" -> -8
            else -> name.trim().toIntOrNull() ?: error("Unsupported Bitwarden algorithm")
        }
        if (algorithm in bitwardenCurves && !curve.isNullOrBlank()) {
            require(bitwardenCurves[algorithm] == curve) { "Bitwarden Passkey curve mismatch" }
        }
        return algorithm
    }

    fun select(offered: List<Int>, bitwarden: Boolean): Int? = offered.firstOrNull {
        if (bitwarden) it in bitwardenCurves else it in portable || it == ALGORITHM_RS256
    }

    fun generate(algorithm: Int): KeyPair = when (algorithm) {
        ALGORITHM_ES256, ALGORITHM_ES384, ALGORITHM_ESP384 -> KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec(if (algorithm == ALGORITHM_ES256) "secp256r1" else "secp384r1"))
        }
        ALGORITHM_RS256 -> KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        else -> KeyPairGenerator.getInstance(mlDsaNames.getValue(algorithm), provider)
    }.generateKeyPair()

    // Zero is a permanent opt-out. An existing positive history must never wrap or reset.
    fun nextCounter(previous: Long): Long {
        require(previous in 0L until 0xffffffffL) { "Invalid or exhausted WebAuthn counter" }
        return if (previous == 0L) 0L else previous + 1L
    }
}
