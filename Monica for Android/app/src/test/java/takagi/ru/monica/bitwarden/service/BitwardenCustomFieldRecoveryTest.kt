package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.*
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
class BitwardenCustomFieldRecoveryTest {
    private val key = SymmetricCryptoKey(ByteArray(32) { 7 }, ByteArray(32) { 11 })
    private val otherKey = SymmetricCryptoKey(ByteArray(32) { 19 }, ByteArray(32) { 23 })
    private fun seal(value: String) = BitwardenCrypto.encryptString(value, key)
    private fun damaged(value: String) = BitwardenCrypto.encryptString(value, otherKey)

    @Test fun damagedNamesAndValuesAreExcludedAsWholePairsWithoutChangingTheSource() {
        val good = CipherFieldApiData(seal("readable"), seal("value"), 1)
        val fields = listOf(
            CipherFieldApiData(damaged("opaque-name"), damaged("opaque-value")),
            good, CipherFieldApiData(seal("readable-name"), damaged("opaque-value"), 1)
        )
        val original = fields.toList()
        val projection = BitwardenCustomFieldRecovery.inspect(fields, key)
        assertEquals(setOf(0, 2), projection.unreadableIndexes)
        assertEquals(listOf(good), projection.readableFields)
        assertEquals(original, fields)
        assertEquals("value", BitwardenCrypto.decryptToString(projection.readableFields.single().value!!, key))
    }

    @Test fun readableEncryptedEmptyValuesPlaintextAndLinkedFieldsKeepTheirSemantics() {
        val fields = listOf(CipherFieldApiData(seal("empty"), seal("")),
            CipherFieldApiData("monica_passkey_bindings", "[]"),
            CipherFieldApiData(seal("linked"), null, 3, 100),
            CipherFieldApiData(null, null))
        val projection = BitwardenCustomFieldRecovery.inspect(fields, key)
        assertTrue(projection.unreadableIndexes.isEmpty())
        assertEquals(fields, projection.readableFields)
        BitwardenCustomFieldRecovery.requireReadableForUpdate(fields, key)
    }

    @Test fun malformedRecognizableCiphertextIsOpaqueInsteadOfBecomingAnEmptyValue() {
        val field = CipherFieldApiData(seal("name"), "2.not-a-valid-cipherstring")
        assertTrue(BitwardenCustomFieldRecovery.inspect(listOf(field), key).readableFields.isEmpty())
        assertThrows(IllegalStateException::class.java) {
            BitwardenCustomFieldRecovery.requireReadableForUpdate(listOf(field), key)
        }
    }

    @Test fun readableCredentialNamesRemainRecognizableWhenTheirValuesAreOpaque() {
        for (name in listOf("monica_login_type", "monica_ssh_private_key", "monica_api_key_type",
                "monica_gpg_public_0000", "Monica.Type")) {
            val projection = BitwardenCustomFieldRecovery.inspect(
                listOf(CipherFieldApiData(seal(name), damaged("opaque"))), key)
            assertTrue(name, projection.hasSpecializedMetadata)
            assertTrue(projection.readableFields.isEmpty())
        }
        assertFalse(BitwardenCustomFieldRecovery.inspect(
            listOf(CipherFieldApiData(seal("ordinary custom field"), damaged("opaque"))), key).hasSpecializedMetadata)
    }

    @Test fun compoundContentAndAutofillRulesCannotBecomeAnOrdinaryPartialLogin() {
        for (name in listOf("monica.content.credential", "monica.content.order",
                "monica.content.block.synthetic.0", "monica.content.wallet.synthetic",
                "monica.autofill.url_rules", "monica_passkey_bindings")) {
            val projection = BitwardenCustomFieldRecovery.inspect(
                listOf(CipherFieldApiData(seal(name), damaged("opaque"))), key)
            assertTrue(name, projection.hasSpecializedMetadata)
            assertTrue(projection.readableFields.isEmpty())
        }
    }

    @Test fun unsupportedOrUnauthenticatedFormatsAreNotOrdinaryDamagedFields() {
        for (value in listOf("7.ABC", "8.ABC", "0.iv|cipher", "1.iv|cipher|mac")) {
            val error = assertThrows(IllegalArgumentException::class.java) {
                BitwardenCustomFieldRecovery.inspect(listOf(CipherFieldApiData(seal("name"), value)), key)
            }
            assertEquals(SyncIssueReason.UNSUPPORTED, SyncIssueReason.from(error.message))
            assertFalse(error.toString().contains(value))
        }
    }

    @Test fun incompleteNewRevisionPreservesLocalOccurrencesAndDoesNotScheduleAnUpload() {
        val local = MonicaPlainCustomField("old readable field", "secret", true)
        val remote = MonicaPlainCustomField("remote field", "value", false)
        for (sameRevision in listOf(true, false)) {
            val merged = BitwardenPasswordCustomFieldAdapter.mergeIncoming(
                listOf(local, local), listOf(remote, local), sameRevision, remoteIncomplete = true)
            assertEquals(listOf(remote, local, local), merged.fields)
            assertFalse(merged.needsUpload)
        }
        val complete = BitwardenPasswordCustomFieldAdapter.mergeIncoming(listOf(local), listOf(remote), false)
        assertEquals(listOf(remote), complete.fields)
    }

    @Test fun updateRejectsPartialProjectionAndLeavesOpaqueUnknownMetadataUntouched() {
        val fields = listOf(CipherFieldApiData(seal("custom"), damaged("secret")))
        val source = source(fields)
        val bytes = source.toString()
        val request = CipherUpdateRequest(type = 1, name = seal("new title"),
            fields = emptyList(), login = CipherLoginApiData(), lastKnownRevisionDate = revision)
        val error = assertThrows(IllegalStateException::class.java) {
            BitwardenCipherDocument.update(source, request, key)
        }
        assertEquals(SyncIssueReason.UNREADABLE_CUSTOM_FIELDS, SyncIssueReason.from(error.message))
        assertEquals(bytes, source.toString())
        assertEquals(fields, BitwardenCipherDocument.decode(source).fields)
    }

    @Test fun repairedFieldsAllowUpdateButStillRequireTheExactServerRevision() {
        val source = source(listOf(CipherFieldApiData(seal("field"), seal("recovered"))))
        val request = CipherUpdateRequest(type = 1, name = seal("new"),
            lastKnownRevisionDate = revision, login = CipherLoginApiData())
        assertThrows(IllegalArgumentException::class.java) {
            BitwardenCipherDocument.update(source, request.copy(lastKnownRevisionDate = "stale"), key)
        }
        val updated = BitwardenCipherDocument.update(source, request, key)
        assertEquals(source["futureEnvelope"], updated["futureEnvelope"])
    }

    @Test fun warningsAreRevokedWhenTheAccountLocksOrTheAttemptIsCancelled() {
        val reports = BitwardenSyncIssues()
        var current = true
        val session = reports.begin(1, isCurrent = { current })
        session.record("item", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.PARTIAL_CUSTOM_FIELDS, "Synthetic")
        current = false
        reports.clear(1)
        session.record("late", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.PARTIAL_CUSTOM_FIELDS)
        session.finish()
        assertTrue(reports.reports.value.isEmpty())
    }

    @Test fun onlyOrdinaryPasswordsAllowPartialCustomFieldProjection() {
        BitwardenCustomFieldRecovery.requireOrdinaryLogin(null, "PASSWORD")
        BitwardenCustomFieldRecovery.requireOrdinaryLogin("PASSWORD", "PASSWORD")
        for (type in listOf("SSH_KEY", "API_KEY", "GPG_KEY", "STEAM_MAFILE", "future_type")) {
            assertThrows(IllegalStateException::class.java) { BitwardenCustomFieldRecovery.requireOrdinaryLogin(type, "PASSWORD") }
            assertThrows(IllegalStateException::class.java) { BitwardenCustomFieldRecovery.requireOrdinaryLogin("PASSWORD", type) }
        }
    }

    private val revision = "2026-12-05T00:00:00Z"
    private fun source(fields: List<CipherFieldApiData>) = buildJsonObject {
        put("id", "synthetic-cipher"); put("type", 1); put("name", seal("title"))
        put("revisionDate", revision); put("login", buildJsonObject {})
        put("fields", Json.encodeToJsonElement(ListSerializer(CipherFieldApiData.serializer()), fields))
        put("futureEnvelope", buildJsonObject { put("mustKeep", true) })
    }
}
