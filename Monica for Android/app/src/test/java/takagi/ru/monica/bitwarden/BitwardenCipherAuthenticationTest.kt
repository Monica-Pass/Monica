package takagi.ru.monica.bitwarden

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenCipherAuthenticationTest {
    private fun key() = Crypto.SymmetricCryptoKey(ByteArray(32) { it.toByte() }, ByteArray(32) { (it + 32).toByte() })

    @Test fun independentParentItemEnvelopeAndFieldsAuthenticateWithOnlyTheirIntendedKeys() {
        val parent = key()
        val item = Crypto.decryptSymmetricKey("2.CQoLDA0ODxAREhMUFRYXGA==|cjo+YjiBespptpFklwDsTHZ3s6tSC6WpqX8REAfQeLRxjd9roQGFfYCQyUiXBfdvZQNutrZTsHEQ92me8Gd7AScm/Wa+ifx7Yy+/dC0XYWA=|FfoaK6RL+vmpZBf3st3ulpe3I69wYT8gcQ8naxyrRyM=", parent)
        try {
            assertArrayEquals(ByteArray(32) { (it + 71).toByte() }, item.encKey)
            assertArrayEquals(ByteArray(32) { (it + 103).toByte() }, item.macKey)
            assertEquals("Independent per-item 密码", Crypto.decryptToString("2.ExQVFhcYGRobHB0eHyAhIg==|N7E5xGm2P8pNw22pO2a0EhDSBxftAdyQnKT4pti0QVA=|Z25H6YMSAWG7yN9zcgUo1qh0/S+eUwuYSVUF1l1uw9c=", item))
            assertEquals("", Crypto.decryptToString("2.HR4fICEiIyQlJicoKSorLA==|RFbS/ox5aOTyiGvXohyFLg==|AXfSCK13uBKev2Rg1au73RyHXbQskHFZcTs8lC4r4QQ=", item))
            assertThrows(SecurityException::class.java) { Crypto.decryptToString("2.ExQVFhcYGRobHB0eHyAhIg==|N7E5xGm2P8pNw22pO2a0EhDSBxftAdyQnKT4pti0QVA=|Z25H6YMSAWG7yN9zcgUo1qh0/S+eUwuYSVUF1l1uw9c=", parent) }
        } finally { parent.clear(); item.clear() }
    }

    @Test fun authenticatedUnicodeAndEmptyValuesStillRoundTrip() {
        val key = key()
        try {
            for (value in listOf("", "中文🔐\u0000é", "password")) {
                assertEquals(value, Crypto.decryptToString(Crypto.encryptString(value, key), key))
            }
        } finally { key.clear() }
    }

    @Test fun officialSdkDowngradeVectorIsRejected() {
        // SDK f946b437c9c99f1f598d5a22d0596a704538ffc4, symmetric.rs,
        // test_decrypt_downgrade_encstring_prevention. Public synthetic vector only.
        val bytes = Base64.getDecoder().decode("hvBMMb1t79YssFZkpetYsM3deyVuQv4r88Uj9gvYe0+G8EwxvW3v1iywVmSl61iwzd17JW5C/ivzxSP2C9h7Tw==")
        val key = Crypto.SymmetricCryptoKey(bytes.copyOfRange(0, 32), bytes.copyOfRange(32, 64))
        try {
            assertThrows(IllegalArgumentException::class.java) {
                Crypto.decryptToString("0.NQfjHLr6za7VQVAbrpL81w==|wfrjmyJ0bfwkQlySrhw8dA==", key)
            }
        } finally { key.clear(); bytes.fill(0) }
    }

    @Test fun parsedValuesCannotBypassAuthentication() {
        val key = key()
        try {
            val valid = Crypto.parseCipherString(Crypto.encryptString("value", key))
            for (invalid in listOf(valid.copy(mac = null), valid.copy(type = 0),
                    valid.copy(mac = ByteArray(31)), valid.copy(iv = ByteArray(15)), valid.copy(data = ByteArray(17)))) {
                assertThrows(IllegalArgumentException::class.java) { Crypto.decrypt(invalid, key) }
            }
        } finally { key.clear() }
    }

    @Test fun extraSegmentsAndUnknownFormatsAreRejected() {
        val key = key()
        try {
            val valid = Crypto.encryptString("value", key)
            for (invalid in listOf(valid + "|ignored", valid + "|", "7.ABC", valid.substringAfter('.').substringBeforeLast('|'))) {
                assertThrows(IllegalArgumentException::class.java) { Crypto.decryptToString(invalid, key) }
            }
        } finally { key.clear() }
    }

    @Test fun invalidUtf8CannotSilentlyChangeAuthenticatedText() {
        val key = key()
        try {
            val invalid = Crypto.encrypt(byteArrayOf(0xc3.toByte(), 0x28), key)
            assertArrayEquals(byteArrayOf(0xc3.toByte(), 0x28), Crypto.decrypt(invalid, key))
            assertThrows(java.nio.charset.CharacterCodingException::class.java) { Crypto.decryptToString(invalid, key) }
        } finally { key.clear() }
    }

    @Test fun wrongKeysAndTamperedMacStillFail() {
        val key = key(); val wrong = Crypto.SymmetricCryptoKey(ByteArray(32) { 1 }, ByteArray(32) { 2 })
        try {
            val value = Crypto.encryptString("value", key)
            assertThrows(SecurityException::class.java) { Crypto.decryptToString(value, wrong) }
            val parsed = Crypto.parseCipherString(value)
            parsed.mac!![0] = (parsed.mac[0].toInt() xor 1).toByte()
            assertThrows(SecurityException::class.java) { Crypto.decrypt(parsed, key) }
        } finally { key.clear(); wrong.clear() }
    }
}
