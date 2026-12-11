package takagi.ru.monica.bitwarden.service

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenCipherFieldValidatorTest {
    private val key = SymmetricCryptoKey(ByteArray(32) { 1 }, ByteArray(32) { 2 })
    private val wrong = SymmetricCryptoKey(ByteArray(32) { 3 }, ByteArray(32) { 4 })
    private val secret = "private-fixture-field-name-and-value"
    @After fun clear() { key.clear(); wrong.clear() }
    private fun enc(value: String = secret) = BitwardenCrypto.encryptString(value, key)
    private fun source() = CipherApiResponse(id = "private-fixture-id", type = 1, name = enc(),
        login = CipherLoginApiData(username = enc(), password = enc()), revisionDate = "2026-12-05T00:00:00Z")
    private fun failure(path: String, block: () -> Unit): BitwardenCipherFieldException {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected safe field failure, got ${error?.javaClass?.simpleName}", error is BitwardenCipherFieldException)
        error as BitwardenCipherFieldException
        assertEquals(path, error.fieldPath)
        assertEquals(SyncIssueReason.DECRYPTION, SyncIssueReason.from(error.message))
        assertFalse(error.toString().contains(secret))
        assertFalse(error.toString().contains("private-fixture-id"))
        assertNull("Untrusted provider messages cannot escape through nested causes", error.cause)
        return error
    }

    @Test fun customFieldNamesAndValuesReportTheirOwnIndexWithoutContent() {
        val bad = BitwardenCrypto.encryptString(secret, wrong)
        for (part in listOf("name", "value")) {
            val field = CipherFieldApiData(name = if (part == "name") bad else enc(), value = if (part == "value") bad else enc(), type = 0)
            val cipher = source().copy(fields = listOf(CipherFieldApiData(enc(), enc(), 0), field))
            assertEquals("MAC", failure("fields[1].$part") { BitwardenCipherFieldValidator.validate(cipher, key) }.category)
        }
    }

    @Test fun uriChecksumAndHistoryFailuresHaveDistinctNestedPaths() {
        val bad = BitwardenCrypto.encryptString(secret, wrong)
        failure("login.uris[0].uriChecksum") {
            BitwardenCipherFieldValidator.validate(source().copy(login = source().login!!.copy(uris = listOf(CipherUriApiData(enc(), uriChecksum = bad)))), key)
        }
        val history = JsonArray(listOf(buildJsonObject { put("Password", bad); put("LastUsedDate", "2026-12-05T00:00:00Z") }))
        failure("passwordHistory[0].password") { BitwardenCipherFieldValidator.validate(source().copy(passwordHistory = history), key) }
        val badDate = failure("passwordHistory[0].lastUsedDate") {
            BitwardenCipherFieldValidator.validate(source().copy(passwordHistory = JsonArray(listOf(buildJsonObject {
                put("password", enc()); put("lastUsedDate", secret)
            }))), key)
        }
        assertEquals("FORMAT", badDate.category)
    }

    @Test fun itemKeyEnvelopeFailureIsSeparateFromEntryContent() {
        val envelope = BitwardenCrypto.encrypt(wrong.encKey + wrong.macKey, key)
        val cipher = source().copy(key = envelope)
        failure("key") { BitwardenCipherKeyResolver.resolveCipherKey(cipher, wrong, "test") }
        val resolved = BitwardenCipherKeyResolver.resolveCipherKey(cipher, key, "test")
        try { assertEquals(wrong, resolved) } finally { resolved.clear() }
        assertTrue(key.encKey.any { it.toInt() != 0 })
    }

    @Test fun compatibleLegacyMetadataStillAcceptsPlaintextAndAuthenticatedCiphertext() {
        BitwardenCipherFieldValidator.validate(source().copy(fields = listOf(
            CipherFieldApiData("monica_app_package", "synthetic.app", 0), CipherFieldApiData(enc(), enc(), 1),
            CipherFieldApiData(null, null, 2)
        )), key)
        failure("fields[0].value") {
            BitwardenCipherFieldValidator.validate(source().copy(fields = listOf(CipherFieldApiData("legacy", "2.invalid", 0))), key)
        }
    }

    @Test fun cancellationPropagatesAndProviderMessagesAreNotRetained() {
        val cancelled = CancellationException(secret)
        assertSame(cancelled, runCatching { BitwardenCipherFieldValidator.at("fields[0].value") { throw cancelled } }.exceptionOrNull())
        failure("fields[0].value") { BitwardenCipherFieldValidator.at("fields[0].value") { error(secret) } }
    }
}
