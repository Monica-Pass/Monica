package takagi.ru.monica.bitwarden

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.bitwarden.BitwardenVault
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BitwardenVaultLabelsTest {
    private val vault = BitwardenVault(1, "same@example.invalid", serverUrl = "https://one.example.invalid", userId = "user-a", displayName = "Shared name")

    @Test fun remarkThenNameThenEmailWithWhitespaceFallback() {
        val key = BitwardenVaultLabels.accountKey(vault)
        assertEquals("Personal", vault.displayLabel(mapOf(key to "  Personal  ")))
        assertEquals("Shared name", vault.displayLabel(mapOf(key to " \n ")))
        assertEquals(vault.email, vault.copy(displayName = "  ").displayLabel())
        assertEquals(vault.email, vault.copy(displayName = null).displayLabel())
    }

    @Test fun serverAndUserIdentityPreventRemarkLeakage() {
        val remarks = mapOf(BitwardenVaultLabels.accountKey(vault) to "Private")
        assertEquals("Shared name", vault.copy(serverUrl = "https://two.example.invalid").displayLabel(remarks))
        assertEquals("Shared name", vault.copy(userId = "user-b").displayLabel(remarks))
        assertEquals("Private", vault.copy(id = 99, displayName = "Updated", email = "new@example.invalid").displayLabel(remarks))
    }

    @Test fun legacyEmailIdentityNormalizesEmailAndServer() {
        val a = vault.copy(userId = null, email = " SAME@example.invalid ", canonicalEmail = "")
        val b = a.copy(id = 2, email = "same@example.invalid", serverUrl = a.serverUrl + "/")
        assertEquals(BitwardenVaultLabels.accountKey(a), BitwardenVaultLabels.accountKey(b))
    }

    @Test fun serializerPreservesUnicodeAndMultipleAccounts() = runBlocking {
        val values = mapOf("server|one" to "公司 / 工作", "server|two" to "Famille \"A\"")
        val bytes = ByteArrayOutputStream().also { BitwardenVaultLabelSerializer.writeTo(values, it) }.toByteArray()
        assertEquals(values, BitwardenVaultLabelSerializer.readFrom(ByteArrayInputStream(bytes)))
    }

    @Test fun damagedPreferencesAreNotSilentlyReplaced() = runBlocking {
        for (bytes in listOf("broken".toByteArray(), byteArrayOf(0xc3.toByte(), 0x28))) {
            try {
                BitwardenVaultLabelSerializer.readFrom(ByteArrayInputStream(bytes))
                fail("Corrupt preferences must remain a read error")
            } catch (_: CorruptionException) { }
        }
    }
}
