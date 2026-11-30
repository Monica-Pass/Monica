package takagi.ru.monica.passkey

import takagi.ru.monica.credentialexchange.CxfPasskeyMaterial
import takagi.ru.monica.data.PasskeyEntry
import java.util.Base64

/** Transfer is a key export boundary, not a metadata edit. Never substitute or generate a key. */
internal object PasskeyTransferMaterial {
    fun requirePortable(entry: PasskeyEntry, material: String?): String {
        require(entry.boundPasswordId == null && entry.syncStatus != "REFERENCE") {
            "Transfer the complete bound entry; a reference alone cannot be transferred"
        }
        val bundle = PasskeyBlobMaterial.unpack(material)
        val decoded = requireNotNull(PasskeyPrivateKeySupport.decodeFlexiblePrivateKey(bundle?.key ?: material)) {
            "The Passkey private key is unavailable or cannot leave this device"
        }
        try {
            require(entry.signCount >= 0 && PasskeyPortability.classify(entry, true, true) == PasskeyPortability.PORTABLE) {
                "This Passkey's backup flags, signature history or algorithm restrict transfer"
            }
            val key = requireNotNull(CxfPasskeyMaterial.decode(decoded.pkcs8Bytes, entry.publicKeyAlgorithm))
            require(key.algorithm == entry.publicKeyAlgorithm &&
                CxfPasskeyMaterial.matchesPublicKey(key, Base64.getDecoder().decode(entry.publicKey))) {
                "The Passkey private key does not match its declared public key"
            }
            val pkcs8 = Base64.getEncoder().encodeToString(decoded.pkcs8Bytes)
            return bundle?.let { PasskeyBlobMaterial.pack(pkcs8, it.blobs) } ?: pkcs8
        } finally { decoded.pkcs8Bytes.fill(0) }
    }
}
