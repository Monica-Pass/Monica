package takagi.ru.monica

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.AccountOrder
import takagi.ru.monica.autofill_ng.AutofillInteractionContextResolver
import takagi.ru.monica.credentialexchange.summary
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.PasskeyPortability
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.ui.securitycenter.*
import takagi.ru.monica.utils.*

class P1RecoveryAndSelectionTest {
    private fun row(id: Long) = PasswordEntry(id = id, title = "demo", username = "example", password = "", website = "https://example.test")
    private val web = requireNotNull(AccountOrder.target("app", "a.example.test", "https"))
    private fun rank(data: String, ids: List<Long>) = AccountOrder.rank(data, web, ids.map(::row), "app", "a.example.test", "https", 1000).map { it.id }

    @Test fun explicitChoiceRecentUseAndFrequencyOnlyReorderMatches() {
        var data = AccountOrder.update("", web, 4, 100, true)
        for (id in listOf(3L, 3L, 2L)) data = AccountOrder.update(data, web, id, 200 + id * -1)
        assertEquals(listOf(4L, 2L, 3L, 1L), rank(data, listOf(1, 2, 3, 4)))
        assertEquals(listOf(3L, 1L), rank(data, listOf(1, 3)))
        data = AccountOrder.update(data, web, 4, 900, false)
        assertEquals(listOf(2L, 3L, 1L, 4L), rank(data, listOf(1, 2, 3, 4)))
        assertFalse(data.contains("example"))
        assertEquals(listOf(row(1).id), AutofillInteractionContextResolver.prioritizeLastFilled(listOf(row(1)), row(7)).map { it.id })
    }

    @Test fun usageDoesNotCrossOriginsAndExpires() {
        val targets = listOf(AccountOrder.target("app", null, null), AccountOrder.target("app", "example.test", "https"),
            AccountOrder.target("app", "a.example.test", "http"), AccountOrder.target("app", "a.example.test:8443", "https"))
        assertTrue(targets.all { it != null && it != web })
        val used = AccountOrder.update("", web, 2L, 100)
        val entries = listOf(row(1), row(2))
        assertEquals(entries, AccountOrder.rank(used, web, entries, null, "a.example.test", "https", 91L * 86400000))
        assertEquals(entries, AccountOrder.rank(used, targets.first()!!, entries, "app", null, null, 101))
    }

    @Test fun reportsSkippedFailedAndPendingSeparately() {
        val stats = RestoreApplyStats(1, 1, 0, 0, 0, 0, 0, 0, 0, emptyList(), emptyList(), fieldsWritten = 1)
        val field = CustomFieldBackupEntry(title = "name", value = "", isProtected = true)
        val result = stats.summary(BackupContent(listOf(row(1), row(2)), emptyList(), customFieldsMap = mapOf(1L to listOf(field, field))),
            skippedBeforeWrite = 3, parseFailures = 1, queued = true)
        assertEquals(1, result.imported); assertEquals(4, result.skipped); assertEquals(1, result.failed)
        assertTrue(result.queuedToBitwarden)
        assertEquals(listOf(2 to 1, 2 to null), result.breakdown.map { it.decoded to it.written })
    }

    @Test fun inventoryDoesNotCountReferencesAsPortableOrTreatEs256AsUnsafe() = runBlocking {
        val local = PasskeyEntry(credentialId = "AQ", rpId = "example.test", rpName = "Test", userId = "AQ", userName = "a",
            userDisplayName = "A", publicKey = "", privateKeyAlias = "")
        val vault = local.copy(mdbxDatabaseId = 1L, id = 2L)
        assertFalse(SecurityAnalysisScopeOption.local().includesKey(vault))
        val counts = keyInventory(listOf(local, vault, local.copy(id = 3L, publicKeyAlgorithm = 1234))) {
            when (it.id) { 2L -> PasskeyPortability.WithPrf(PasskeyPortability.PORTABLE)
                3L -> PasskeyPortability.UNKNOWN; else -> PasskeyPortability.PORTABLE }
        }
        assertEquals(1, counts.prf); assertEquals(1, counts.restricted); assertEquals(1, counts.unknown)
        assertEquals(1 to 1, counts.sources["MDBX"]); assertEquals(2, counts.algorithms[local.getAlgorithmName()])
    }

    @Test fun multipleAccountsAndProtectedCustomFieldRoundTrip() {
        val form = RecoveryForm("form", "body", true, listOf(RecoveryField(CustomFieldDraft(id = -5, title = "tag", value = "example", isProtected = true))),
            users = listOf("one", "two"), passwords = listOf("first", "second"))
        val restored = Json.decodeFromString<RecoveryEnvelope>(Json.encodeToString(RecoveryEnvelope("test", "v1", 123, form)))
        assertEquals("second", restored.form.passwords[restored.form.users.indexOf("two")])
        assertTrue(restored.form.fields.single().decode().isProtected)
        assertFalse(restored.form.toString().contains("second"))
    }
}
