package takagi.ru.monica.bitwarden.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import takagi.ru.monica.data.bitwarden.BitwardenVault

/** A device-local proof of enrollment. The password and account keys stay in the existing
 * vault storage. A fresh authenticated Keystore operation must verify this record on every use.
 * Token refresh and ordinary sync may change the row without changing its credentials. */
internal class BitwardenBiometrics(context: Context) {
    private val directory = File(context.noBackupFilesDir, "bitwarden-biometric-v1")
    private fun file(id: Long) = AtomicFile(File(directory, "$id.bin"))
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun alias(id: Long, nonce: UUID) = "monica.bitwarden.biometric.v1.$id.$nonce"

    fun enabled(id: Long) = file(id).baseFile.isFile
    fun anyEnabled() = directory.list()?.any { it.endsWith(".bin") } == true

    private fun generate(alias: String): SecretKey {
        val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(builder.build())
            generateKey()
        }
    }

    // Only the random alias, IV and sealed version byte are persisted. No secret is duplicated.
    suspend fun enroll(vault: BitwardenVault, authenticate: suspend (Cipher) -> Unit,
        commit: suspend (() -> Unit) -> Unit) {
        val nonce = UUID.randomUUID()
        val name = alias(vault.id, nonce)
        val key = generate(name)
        var saved = false
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            authenticate(cipher)
            cipher.updateAAD(binding(vault))
            val tag = cipher.doFinal(byteArrayOf(1))
            check(cipher.iv.size == 12 && tag.size == 17)
            val record = ByteBuffer.allocate(45).putLong(nonce.mostSignificantBits)
                .putLong(nonce.leastSignificantBits).put(cipher.iv).put(tag).array()
            commit {
                check(!enabled(vault.id))
                val target = file(vault.id)
                val output = target.startWrite()
                try {
                    output.write(record)
                } catch (error: Throwable) {
                    target.failWrite(output)
                    throw error
                }
                target.finishWrite(output)
                check(target.readFully().contentEquals(record))
                saved = true
            }
        } finally {
            if (!saved) runCatching { store().deleteEntry(name) }
        }
    }

    suspend fun verify(vault: BitwardenVault, authenticate: suspend (Cipher) -> Unit) {
        val record = file(vault.id).readFully()
        check(record.size == 45)
        val bytes = ByteBuffer.wrap(record)
        val name = alias(vault.id, UUID(bytes.long, bytes.long))
        val key = store().getKey(name, null) as SecretKey
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, record, 16, 12))
        authenticate(cipher)
        cipher.updateAAD(binding(vault))
        check(cipher.doFinal(record, 28, 17).contentEquals(byteArrayOf(1)))
    }

    fun disable(id: Long) {
        val target = file(id)
        if (!enabled(id)) return
        val name = runCatching {
            val bytes = ByteBuffer.wrap(target.readFully())
            alias(id, UUID(bytes.long, bytes.long))
        }.getOrNull()
        target.delete()
        check(!enabled(id))
        if (name != null) runCatching { store().deleteEntry(name) }
    }

    companion object {
        internal fun binding(vault: BitwardenVault): ByteArray {
            val digest = MessageDigest.getInstance("SHA-256")
            listOf("bitwarden.biometric.v1", vault.id.toString(), vault.accountKey, vault.serverUrl,
                vault.email, vault.userId, vault.canonicalEmail, vault.kdfType.toString(), vault.kdfIterations.toString(),
                vault.kdfMemory?.toString(), vault.kdfParallelism?.toString(), requireNotNull(vault.encryptedMasterKey),
                requireNotNull(vault.encryptedEncKey), requireNotNull(vault.encryptedMacKey)).forEach { value ->
                val bytes = value?.toByteArray()
                digest.update(ByteBuffer.allocate(4).putInt(bytes?.size ?: -1).array())
                if (bytes != null) digest.update(bytes)
            }
            return digest.digest()
        }
    }
}
