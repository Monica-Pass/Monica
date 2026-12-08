package takagi.ru.monica.bitwarden.crypto

import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

/** Encoded keys retain their independently authenticated type and key ID across unwrap and storage. */
object BitwardenKeyCodec {
    /** AES-GCM keys belong only to one sealed document, never an account, organization or item. */
    fun requireGeneralPurpose(key: SymmetricCryptoKey): SymmetricCryptoKey {
        if (key.algorithm == BitwardenCose.AES_GCM) { key.clear(); error("Invalid general-purpose key type") }
        return key
    }
    fun identifier(key: SymmetricCryptoKey): ByteArray {
        if (!key.isLegacy) return key.keyId.copyOf()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(byteArrayOf(0xa2.toByte(), 1, 4, 0x20, 0x58, 0x40))
        digest.update(key.encKey); digest.update(key.macKey)
        val hash = digest.digest()
        return try { hash.copyOf(16) } finally { hash.fill(0) }
    }

    fun decode(bytes: ByteArray): SymmetricCryptoKey {
        require(bytes.size in 64..4096) { "Unsupported symmetric key length" }
        if (bytes.size == 64) return SymmetricCryptoKey(bytes.copyOfRange(0, 32), bytes.copyOfRange(32, 64))
        val unpadded = BitwardenCose.unpad(bytes)
        return try { decodeCose(unpadded) } finally { unpadded.fill(0) }
    }

    internal fun decodeCose(bytes: ByteArray): SymmetricCryptoKey {
        require(bytes.size <= 4096)
        val decoded = BitwardenCbor.decode(bytes)
        try {
            val key = decoded as? Map<*, *> ?: error("Invalid COSE key")
            require(key.keys == setOf(1L, 2L, 3L, 4L, -1L) && key[1L] == 4L) { "Unsupported COSE key parameters" }
            val algorithm = key[3L] as? Long ?: error("Missing key algorithm")
            val id = key[2L] as? ByteArray ?: error("Missing key identifier")
            val material = key[-1L] as? ByteArray ?: error("Missing key material")
            val operations = key[4L] as? List<*> ?: error("Missing key operations")
            require(operations.isNotEmpty() && operations.all { it is Long && it in 3L..6L } && operations.distinct().size == operations.size)
            require(algorithm in setOf(BitwardenCose.XCHACHA, BitwardenCose.XAES, BitwardenCose.AES_GCM) && id.size == 16 && material.size == 32)
            return SymmetricCryptoKey(material.copyOf(), byteArrayOf(), algorithm, id.copyOf(), operations.filterIsInstance<Long>().toSet())
        } finally { BitwardenCbor.wipe(decoded) }
    }

    fun encode(key: SymmetricCryptoKey): ByteArray {
        if (key.isLegacy) return key.encKey + key.macKey
        val raw = encodeCose(key)
        return try { BitwardenCose.pad(raw, 65) } finally { raw.fill(0) }
    }

    internal fun encodeCose(key: SymmetricCryptoKey): ByteArray {
        require(!key.isLegacy)
        return BitwardenCbor.encode(linkedMapOf(1L to 4L, 2L to key.keyId, 3L to key.algorithm,
            4L to key.operations.toList(), -1L to key.encKey))
    }

    /** Existing two encrypted storage columns: legacy halves remain unchanged. Modern keys use
     * the complete official encoding in the first column and an empty second column. */
    fun fromStorageParts(enc: ByteArray, mac: ByteArray): SymmetricCryptoKey =
        if (mac.isEmpty()) decode(enc) else {
            require(enc.size == 32 && mac.size == 32) { "Invalid stored symmetric key" }
            SymmetricCryptoKey(enc.copyOf(), mac.copyOf())
        }

    fun storageEncryptionPart(key: SymmetricCryptoKey): ByteArray = if (key.isLegacy) key.encKey.copyOf() else encode(key)

    fun storageEncryptionBase64(key: SymmetricCryptoKey): String {
        val bytes = storageEncryptionPart(key)
        return try { java.util.Base64.getEncoder().encodeToString(bytes) } finally { bytes.fill(0) }
    }

    fun fromStorageBase64(enc: String, mac: String): SymmetricCryptoKey {
        val encBytes = java.util.Base64.getDecoder().decode(enc)
        var macBytes: ByteArray? = null
        return try {
            macBytes = java.util.Base64.getDecoder().decode(mac)
            requireGeneralPurpose(fromStorageParts(encBytes, macBytes))
        } finally { encBytes.fill(0); macBytes?.fill(0) }
    }
}
