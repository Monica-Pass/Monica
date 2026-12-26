package takagi.ru.monica.cloud.crypto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.charset.StandardCharsets

class MonicaCloudCryptoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun loadVectors() = json.parseToJsonElement(
        requireNotNull(javaClass.classLoader?.getResourceAsStream("monica-cloud-test-vectors.json")) {
            "Missing monica-cloud-test-vectors.json test resource"
        }.use { String(it.readBytes(), StandardCharsets.UTF_8) }
    ).jsonObject

    @Test
    fun sharedProtocolVectorsMatchExactly() {
        val root = loadVectors()

        // KDF
        val kdf = root.getValue("kdf").jsonObject
        val email = kdf.getValue("email").jsonPrimitive.content
        val password = kdf.getValue("password").jsonPrimitive.content
        val iterations = kdf.getValue("iterations").jsonPrimitive.int
        val expectedMasterKey = hexToBytes(kdf.getValue("masterKey").jsonPrimitive.content)
        val expectedAuthHash = kdf.getValue("authHash").jsonPrimitive.content
        val expectedWrapKey = hexToBytes(kdf.getValue("wrapKey").jsonPrimitive.content)

        MonicaCloudCrypto.deriveMasterKeys(
            email = email,
            masterPassword = password,
            kdf = MonicaCloudKdfParameters(MonicaCloudKdfType.PBKDF2_SHA256, iterations),
        ).use { keys ->
            assertArrayEquals(expectedMasterKey, keys.masterKey)
            assertEquals(expectedAuthHash, keys.authHash)
            assertArrayEquals(expectedWrapKey, keys.wrapKey)

            // User key
            val userKeyVec = root.getValue("userKey").jsonObject
            val expectedUserKey = hexToBytes(userKeyVec.getValue("raw").jsonPrimitive.content)
            val protectedUserKey = userKeyVec.getValue("protectedUserKey").jsonPrimitive.content
            assertArrayEquals(expectedUserKey, MonicaCloudCrypto.unwrapUserKey(keys.wrapKey, protectedUserKey))
            assertEquals(
                protectedUserKey,
                MonicaCloudCrypto.wrapUserKey(keys.wrapKey, expectedUserKey, ByteArray(12) { 0x01 }),
            )

            // Item
            val itemVec = root.getValue("item").jsonObject
            val expectedItemKey = hexToBytes(itemVec.getValue("itemKey").jsonPrimitive.content)
            val encItemKey = itemVec.getValue("key").jsonPrimitive.content
            val encItemData = itemVec.getValue("data").jsonPrimitive.content
            val expectedPayload = itemVec.getValue("payload").jsonObject

            MonicaCloudCrypto.decryptItemPayload(expectedUserKey, encItemKey, encItemData).use { decrypted ->
                assertArrayEquals(expectedItemKey, decrypted.itemKey)
                val actualPayload = json.parseToJsonElement(decrypted.payloadJson).jsonObject
                assertEquals(
                    expectedPayload.getValue("name").jsonPrimitive.content,
                    actualPayload.getValue("name").jsonPrimitive.content,
                )
                assertEquals(
                    expectedPayload.getValue("login").jsonObject.getValue("password").jsonPrimitive.content,
                    actualPayload.getValue("login").jsonObject.getValue("password").jsonPrimitive.content,
                )

                val reencrypted = MonicaCloudCrypto.encryptItemPayload(
                    userKey = expectedUserKey,
                    payloadJson = decrypted.payloadJson,
                    itemKeyOverride = expectedItemKey,
                    keyNonceOverride = ByteArray(12) { 0x02 },
                    dataNonceOverride = ByteArray(12) { 0x03 },
                )
                assertEquals(encItemKey, reencrypted.key)
                assertEquals(encItemData, reencrypted.data)
            }
        }

        // Chunked blob (MCB1)
        val blobVec = root.getValue("blob").jsonObject
        val blobKey = hexToBytes(blobVec.getValue("key").jsonPrimitive.content)
        val chunkSize = blobVec.getValue("chunkSize").jsonPrimitive.int
        val plaintext = hexToBytes(blobVec.getValue("plaintext").jsonPrimitive.content)
        val ciphertext = hexToBytes(blobVec.getValue("ciphertext").jsonPrimitive.content)

        assertEquals(
            ciphertext.size.toLong(),
            MonicaCloudCrypto.calculateEncryptedBlobSize(plaintext.size.toLong(), chunkSize),
        )
        assertArrayEquals(plaintext, MonicaCloudCrypto.decryptBlob(blobKey, ciphertext))
        assertArrayEquals(
            ciphertext,
            MonicaCloudCrypto.encryptBlob(
                key = blobKey,
                plaintext = plaintext,
                chunkSize = chunkSize,
                nonceFactory = { index -> ByteArray(12) { (0x40 + index).toByte() } },
            ),
        )

        // Send
        val sendVec = root.getValue("send").jsonObject
        val expectedSendKey = hexToBytes(sendVec.getValue("sendKey").jsonPrimitive.content)
        val expectedSendKeyUrl = sendVec.getValue("sendKeyUrl").jsonPrimitive.content
        val expectedContentKey = hexToBytes(sendVec.getValue("contentKey").jsonPrimitive.content)
        val expectedText = sendVec.getValue("text").jsonPrimitive.content
        val encryptedText = sendVec.getValue("encryptedText").jsonPrimitive.content
        val sendPassword = sendVec.getValue("password").jsonPrimitive.content
        val expectedPasswordHash = sendVec.getValue("passwordHash").jsonPrimitive.content

        MonicaCloudCrypto.deriveSendKeys(expectedSendKey).use { sendKeys ->
            assertEquals(expectedSendKeyUrl, sendKeys.sendKeyUrl)
            assertArrayEquals(expectedSendKey, MonicaCloudCrypto.decodeSendKeyUrl(expectedSendKeyUrl))
            assertArrayEquals(expectedContentKey, sendKeys.contentKey)
            assertEquals(expectedText, MonicaCloudCrypto.decryptString(sendKeys.contentKey, encryptedText))
            assertEquals(
                encryptedText,
                MonicaCloudCrypto.encryptString(sendKeys.contentKey, expectedText, ByteArray(12) { 0x04 }),
            )
            assertEquals(expectedPasswordHash, MonicaCloudCrypto.deriveSendPasswordHash(sendPassword, expectedSendKey))
        }
    }

    @Test
    fun masterKeyNormalizesEmailAndUnicodePassword() {
        val kdf = MonicaCloudKdfParameters(MonicaCloudKdfType.PBKDF2_SHA256, 100_000)
        MonicaCloudCrypto.deriveMasterKeys(" User@Example.com ", "cafe\u0301-pass", kdf).use { a ->
            MonicaCloudCrypto.deriveMasterKeys("user@example.com", "caf\u00e9-pass", kdf).use { b ->
                assertArrayEquals(a.masterKey, b.masterKey)
                assertEquals(a.authHash, b.authHash)
                assertArrayEquals(a.wrapKey, b.wrapKey)
            }
        }
    }

    @Test
    fun argon2idDerivesDeterministicKeyWithRawEmailSalt() {
        val kdf = MonicaCloudKdfParameters(
            type = MonicaCloudKdfType.ARGON2ID,
            iterations = 1,
            memoryKib = 65_536,
            parallelism = 4,
        )
        MonicaCloudCrypto.deriveMasterKeys(" Argon@Example.com ", "secret-pass", kdf).use { a ->
            MonicaCloudCrypto.deriveMasterKeys("argon@example.com", "secret-pass", kdf).use { b ->
                assertEquals(32, a.masterKey.size)
                assertArrayEquals(a.masterKey, b.masterKey)
                assertEquals(a.authHash, b.authHash)
                assertArrayEquals(a.wrapKey, b.wrapKey)
            }
        }
    }

    @Test
    fun encStringRejectsUnsupportedVersionAndTampering() {
        val key = MonicaCloudCrypto.generateKey()
        val valid = MonicaCloudCrypto.encryptString(key, "hello")
        assertEquals("hello", MonicaCloudCrypto.decryptString(key, valid))

        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudCrypto.decryptString(key, "2." + valid.substring(2))
        }
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudCrypto.decryptString(key, "1.bad")
        }

        val parts = valid.split('.')
        val raw = java.util.Base64.getDecoder().decode(parts[2])
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0x01).toByte()
        val tampered = "${parts[0]}.${parts[1]}.${java.util.Base64.getEncoder().encodeToString(raw)}"
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudCrypto.decryptString(key, tampered)
        }
    }

    @Test
    fun blobRoundTripsBoundarySizesAndRejectsTamperTruncationAndReorder() {
        val key = MonicaCloudCrypto.generateKey()
        val sizes = listOf(0, 1, 1024, 1025, 2048)
        for (length in sizes) {
            val plain = ByteArray(length) { (it and 0xFF).toByte() }
            val cipher = MonicaCloudCrypto.encryptBlob(key, plain, chunkSize = 1024)

            assertEquals(
                MonicaCloudCrypto.calculateEncryptedBlobSize(length.toLong(), 1024),
                cipher.size.toLong(),
            )
            assertArrayEquals(plain, MonicaCloudCrypto.decryptBlob(key, cipher))

            // Truncated
            assertThrows(MonicaCloudProtocolException::class.java) {
                MonicaCloudCrypto.decryptBlob(key, cipher.copyOf(cipher.size - 1))
            }

            // Trailing byte
            assertThrows(MonicaCloudProtocolException::class.java) {
                MonicaCloudCrypto.decryptBlob(key, cipher + byteArrayOf(0x00))
            }

            // Bit flip
            val tampered = cipher.copyOf()
            tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0x01).toByte()
            assertThrows(MonicaCloudProtocolException::class.java) {
                MonicaCloudCrypto.decryptBlob(key, tampered)
            }

            // Reordered chunks
            if (length > 1024) {
                val chunk0Len = 12 + 1024 + 16
                val reordered = ByteArray(cipher.size)
                System.arraycopy(cipher, 0, reordered, 0, 8)
                val restLen = cipher.size - (8 + chunk0Len)
                System.arraycopy(cipher, 8 + chunk0Len, reordered, 8, restLen)
                System.arraycopy(cipher, 8, reordered, 8 + restLen, chunk0Len)
                assertThrows(MonicaCloudProtocolException::class.java) {
                    MonicaCloudCrypto.decryptBlob(key, reordered)
                }
            }
        }
    }

    @Test
    fun kdfAndEndpointPoliciesRejectInvalidInputs() {
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudKdfPolicy.validate(MonicaCloudKdfParameters(MonicaCloudKdfType.PBKDF2_SHA256, 99_999))
        }
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudKdfPolicy.validate(
                MonicaCloudKdfParameters(MonicaCloudKdfType.PBKDF2_SHA256, 600_000, 65_536, 4)
            )
        }
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudKdfPolicy.validate(
                MonicaCloudKdfParameters(MonicaCloudKdfType.ARGON2ID, 3, 32_768, 4)
            )
        }
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudKdfType.fromValue(99)
        }

        assertEquals("https://cloud.example.com", MonicaCloudEndpointPolicy.validateBaseUrl("https://cloud.example.com/"))
        assertEquals("http://127.0.0.1:8000", MonicaCloudEndpointPolicy.validateBaseUrl("http://127.0.0.1:8000"))
        assertEquals("http://localhost:8000", MonicaCloudEndpointPolicy.validateBaseUrl("http://localhost:8000/"))
        assertEquals("http://[::1]:8000", MonicaCloudEndpointPolicy.validateBaseUrl("http://[::1]:8000"))
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudEndpointPolicy.validateBaseUrl("http://cloud.example.com")
        }
        val credentialedUrl = "https://" + "demoUser" + ":" + "demoPass" + "@cloud.example.com"
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudEndpointPolicy.validateBaseUrl(credentialedUrl)
        }
        assertThrows(MonicaCloudProtocolException::class.java) {
            MonicaCloudEndpointPolicy.validateBaseUrl("https://cloud.example.com?token=abc")
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Hex string must have even length." }
        return ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
