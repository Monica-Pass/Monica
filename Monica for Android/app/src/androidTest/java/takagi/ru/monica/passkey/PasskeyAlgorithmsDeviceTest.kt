package takagi.ru.monica.passkey

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.CxfPasskeyMaterial
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import java.security.Signature
import java.util.Base64

class PasskeyAlgorithmsDeviceTest {
    @Test fun registrationMaterialSurvivesProtectedStorageAndNativeReopen() = runBlocking {
        val f = TransferFixture()
        try {
            val db = f.mdbx()
            for (algorithm in listOf(-48, -49, -50, -35, -51)) {
                val pair = PasskeyAlgorithms.generate(algorithm)
                val b64 = Base64.getEncoder()
                val id = Base64.getUrlEncoder().withoutPadding().encodeToString((f.credentialId + algorithm).toByteArray())
                val alias = PasskeyPrivateKeyStore.protectForStorage(f.context, id, f.rpId, f.userHandle,
                    b64.encodeToString(pair.private.encoded))
                val entry = PasskeyEntry(credentialId = id, rpId = f.rpId, rpName = f.prefix,
                    userId = f.userHandle, userName = "Alice", userDisplayName = "Alice",
                    publicKeyAlgorithm = algorithm, publicKey = b64.encodeToString(pair.public.encoded),
                    privateKeyAlias = alias, backupEligible = true, backupState = false, mdbxDatabaseId = db.databaseId)
                f.passkeys.saveCredentialRequest(entry) { true }
                Mdbx2NativeReadSessions.clear()
                val row = f.db.passkeyDao().getAllPasskeysSync().single { it.credentialId == id }
                val stored = f.passkeys.loadCredentialRequest(row) { true }
                assertEquals(algorithm, stored.publicKeyAlgorithm)
                assertEquals(0L, stored.signCount)
                assertEquals(false, stored.backupState)
                val material = PasskeyPrivateKeyStore.resolve(f.context, stored.privateKeyAlias)
                val decoded = requireNotNull(PasskeyPrivateKeySupport.decodeFlexiblePrivateKey(material))
                val derived = requireNotNull(CxfPasskeyMaterial.decode(decoded.pkcs8Bytes, algorithm))
                assertTrue(CxfPasskeyMaterial.matchesPublicKey(derived, pair.public.encoded))
                val assertion = ByteArray(69) { it.toByte() }
                val signature = PasskeyPrivateKeySupport.createSignature(decoded.privateKey, algorithm).run {
                    update(assertion)
                    sign()
                }
                val name = PasskeyAlgorithms.mlDsaNames[algorithm] ?: "SHA384withECDSA"
                assertTrue(Signature.getInstance(name, PasskeyAlgorithms.provider).run {
                    initVerify(pair.public)
                    update(assertion)
                    verify(signature)
                })
                f.passkeys.saveCredentialUsage(stored, PasskeyAlgorithms.nextCounter(stored.signCount)) { true }
                Mdbx2NativeReadSessions.clear()
                val updated = f.db.passkeyDao().getAllPasskeysSync().single { it.credentialId == id }
                val reopened = f.passkeys.loadCredentialRequest(updated) { true }
                assertEquals(0L, reopened.signCount)
                assertEquals(1, reopened.useCount)
                assertTrue(runCatching { f.passkeys.loadCredentialRequest(updated) { false } }.isFailure)
            }
        } finally { f.close() }
    }
}
