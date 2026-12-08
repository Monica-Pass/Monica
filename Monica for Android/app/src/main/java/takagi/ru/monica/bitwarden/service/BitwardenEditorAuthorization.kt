package takagi.ru.monica.bitwarden.service

import android.content.Context
import android.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

/** Request-owned, local editing only. Never publishes app unlock state, tokens or cached keys. */
internal class BitwardenEditorAuthorization(
    context: Context,
    private val security: SecurityManager,
    private val requestIsCurrent: () -> Boolean,
) : AutoCloseable {
    private val repository = BitwardenRepository.getInstance(context)
    private val dao = PasswordDatabase.getDatabase(context).bitwardenVaultDao()
    private val appGeneration = SessionManager.lockGeneration.value
    private val dataGeneration = SecurityManager.dataReadGeneration.value
    private data class Grant(val vault: BitwardenVault, val generation: Long, val restored: Boolean)
    private val grants = ConcurrentHashMap<Long, Grant>()
    @Volatile private var active = true

    fun isCurrent(): Boolean = active && SessionManager.lockGeneration.value == appGeneration &&
        security.isDataReadCurrent(dataGeneration) && requestIsCurrent()

    /** Called on IO before capture, or inside the existing Room save transaction. */
    suspend fun prepare(vaultId: Long) {
        currentCoroutineContext().ensureActive()
        check(isCurrent()) { "Autofill editor authorization expired" }
        if (grants.containsKey(vaultId)) {
            verifyStored(vaultId)
            return
        }
        val generation = repository.getVaultSessionGeneration(vaultId)
        val vault = requireNotNull(dao.getVaultById(vaultId)) { "Bitwarden account missing" }
        val restored = !repository.isVaultUnlocked(vaultId)
        check(!vault.isLocked && !repository.isAccountMutationBlocked(vaultId) &&
            (!restored || repository.isNeverLockEnabled)) { "Bitwarden vault is locked" }
        check(vault.encryptedEncKey != null && vault.encryptedMacKey != null) { "Bitwarden keys unavailable" }
        currentCoroutineContext().ensureActive()
        check(isCurrent() && repository.getVaultSessionGeneration(vaultId) == generation) {
            "Bitwarden editor session changed"
        }
        grants.putIfAbsent(vaultId, Grant(vault, generation, restored))
        verifyStored(vaultId)
    }

    fun isVaultCurrent(vaultId: Long): Boolean = grants[vaultId]?.let { grant ->
        isCurrent() && repository.getVaultSessionGeneration(vaultId) == grant.generation &&
            !repository.isAccountMutationBlocked(vaultId) &&
            (if (grant.restored) repository.isNeverLockEnabled else repository.isVaultUnlocked(vaultId))
    } == true

    /** Recheck durable account/lock/key state in the same transaction as the rows. */
    fun verifyStored(vaultId: Long) {
        check(isVaultCurrent(vaultId) && dao.getVaultForTransportPublication(vaultId) == grants[vaultId]?.vault) {
            "Bitwarden editor account changed"
        }
    }

    fun copyKey(vaultId: Long): SymmetricCryptoKey {
        check(isVaultCurrent(vaultId)) { "Bitwarden editor session changed" }
        val vault = requireNotNull(grants[vaultId]).vault
        fun decode(value: String): ByteArray = Base64.decode(
            String(Base64.decode(value, Base64.NO_WRAP), Charsets.UTF_8), Base64.NO_WRAP)
        val enc = decode(requireNotNull(vault.encryptedEncKey))
        var mac: ByteArray? = null
        try {
            mac = decode(requireNotNull(vault.encryptedMacKey))
            check(isVaultCurrent(vaultId)) { "Bitwarden keys unavailable" }
            return takagi.ru.monica.bitwarden.crypto.BitwardenKeyCodec.requireGeneralPurpose(
                takagi.ru.monica.bitwarden.crypto.BitwardenKeyCodec.fromStorageParts(enc, mac))
        } finally { enc.fill(0); mac?.fill(0) }
    }

    override fun close() { active = false; grants.clear() }
}
