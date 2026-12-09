package takagi.ru.monica.security

import takagi.ru.monica.rustcore.RustBitwardenKdfCore
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Only reviewed, bounded profiles are accepted. Missing metadata means the historical 100k format. */
internal object PasswordKdf {
    const val METADATA_KEY = "local_password_kdf_v1"

    data class Profile internal constructor(
        val encoded: String?,
        val iterations: Int,
    )

    val LEGACY = Profile(null, 100_000)
    val PBKDF2_600K = Profile("1|pbkdf2-sha256|600000", 600_000)

    fun fromMetadata(value: String?): Profile = when (value) {
        null -> LEGACY
        PBKDF2_600K.encoded -> PBKDF2_600K
        else -> throw IllegalArgumentException("Unsupported local password protection")
    }

    fun fromValues(values: Map<String, *>): Profile {
        val value = values[METADATA_KEY]
        require(value == null || value is String) { "Invalid local password protection" }
        require(!values.containsKey(METADATA_KEY) || value != null) { "Missing local password profile" }
        return fromMetadata(value as String?)
    }

    fun mdkAad(profile: Profile): ByteArray? = profile.encoded?.let {
        "monica-local-mdk:$it".toByteArray(Charsets.UTF_8)
    }

    fun derive(password: String, salt: ByteArray, profile: Profile): ByteArray {
        require(profile == fromMetadata(profile.encoded)) { "Unsupported local password parameters" }
        require(salt.size in 16..32) { "Invalid password salt" }
        // The existing JNI primitive computes the same PBKDF2 bytes with the same cost.
        // Preserve Java's historical behavior for malformed UTF-16 instead of silently
        // substituting a different password during conversion to native UTF-8 bytes.
        if (wellFormed(password)) {
            val bytes = password.toByteArray(Charsets.UTF_8)
            try {
                val native = RustBitwardenKdfCore.derivePbkdf2Sha256(bytes, salt, profile.iterations)
                if (native != null) {
                    if (native.size == 32) return native
                    native.fill(0)
                    error("Invalid PBKDF2 result")
                }
            } finally { bytes.fill(0) }
        }
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, profile.iterations, 256)
        chars.fill('\u0000')
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun wellFormed(value: String): Boolean {
        var index = 0
        while (index < value.length) {
            val char = value[index++]
            if (Character.isHighSurrogate(char)) {
                if (index == value.length || !Character.isLowSurrogate(value[index++])) return false
            } else if (Character.isLowSurrogate(char)) return false
        }
        return true
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun unhex(value: String, bytes: Int): ByteArray {
        require(value.length == bytes * 2 && value.all { it in "0123456789abcdefABCDEF" }) {
            "Invalid password material"
        }
        return ByteArray(bytes) { value.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}
