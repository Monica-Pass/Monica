package takagi.ru.monica.credentialexchange

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyFactory
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

class CxfCredentialCodecTest {
    private val types = setOf("basic-auth", "passkey")

    @Test fun passwordFieldsAndUnicodeSurviveTheOfficialEditableFieldShape() {
        val source = CxfCredentialCodec.Item("1", "Zażółć · 華夏", urls = listOf("https://example.com/path?q=1&n=2"),
            logins = listOf(CxfCredentialCodec.Login("  alice\n@example.com  ", " \"'<&>\\\n🔑  ")),
            createdAt = 1_700_000_000_000, modifiedAt = 1_700_000_001_000)
        val encoded = CxfCredentialCodec.encode(listOf(source), "test", types, nowMillis = 1_750_000_000_000)
        val decoded = CxfCredentialCodec.decode(encoded)
        assertEquals(1, decoded.passwordCount)
        assertEquals(source.logins, decoded.items.single().logins)
        assertEquals(source.urls, decoded.items.single().urls)
        assertEquals(source.title, decoded.items.single().title)
        assertEquals(source.createdAt, decoded.items.single().createdAt)
        assertEquals(source.modifiedAt, decoded.items.single().modifiedAt)
        assertEquals(1_750_000_000, Json.parseToJsonElement(encoded).jsonObject["timestamp"]!!.jsonPrimitive.long)
        assertFalse(source.toString().contains("alice"))
        assertFalse(source.logins.single().toString().contains("alice"))
    }

    @Test fun requiredRootShapeErrorsAreRejectedConsistently() {
        val invalid = listOf("not json", "[]", "{}",
            """{"version":{"major":[],"minor":0},"accounts":[]}""",
            """{"version":{"major":2,"minor":0},"accounts":[]}""",
            """{"version":{"major":1,"minor":0},"exporterRpId":"test","exporterDisplayName":"test","timestamp":{},"accounts":[]}""")
        invalid.forEach { document ->
            assertTrue(runCatching { CxfCredentialCodec.decode(document) }.exceptionOrNull() is CxfCredentialCodec.InvalidDocument)
        }
    }

    @Test fun unknownOptionalFieldsAndMinorVersionsDoNotBlockTheImport() {
        val encoded = CxfCredentialCodec.encode(listOf(loginItem()), "test", types)
        val source = Json.parseToJsonElement(encoded).jsonObject.toMutableMap()
        source["version"] = buildJsonObject { put("major", 1); put("minor", 7) }
        source["future-optional-field"] = JsonArray(listOf(JsonPrimitive("anything")))
        assertEquals(1, CxfCredentialCodec.decode(JsonObject(source).toString()).passwordCount)
    }

    @Test fun unsupportedCredentialIsCountedWithoutDroppingAValidPassword() {
        val result = decodeCredentials("""{"type":"future-credential","secret":"not logged"},
            {"type":"basic-auth","username":{"fieldType":"string","value":"Alice"},"password":{"fieldType":"concealed-string","value":"secret"}}""")
        assertEquals(1, result.passwordCount)
        assertEquals(1, result.skipped[CxfCredentialCodec.SkipReason.UNSUPPORTED_CREDENTIAL])
    }

    @Test fun corruptPrivateKeyIsSkippedWithoutReplacingIt() {
        val key = keyCredential(ecKey()).toMutableMap()
        key["key"] = JsonPrimitive(CxfCredentialCodec.base64Url(ByteArray(32)))
        val result = decodeCredentials(JsonObject(key).toString())
        assertEquals(0, result.passkeyCount)
        assertEquals(1, result.skippedCount)
    }

    @Test fun malformedOptionalPasswordDoesNotImportAPartialLogin() {
        for (password in listOf("null", "[]", "{}", "123", "\"secret\"", """{"fieldType":"concealed-string","value":123}""")) {
            val decoded = decodeCredentials("""{"type":"basic-auth","username":{"fieldType":"string","value":"Alice"},"password":$password}""")
            assertEquals(0, decoded.passwordCount)
            assertEquals(1, decoded.skippedCount)
        }
        assertEquals(1, decodeCredentials("""{"type":"basic-auth","username":{"fieldType":"string","value":"Alice"}}""").passwordCount)
    }

    @Test fun requiredNumericFieldsDoNotAcceptNumericStrings() {
        val good = Json.parseToJsonElement(CxfCredentialCodec.encode(listOf(loginItem()), "test", types)).jsonObject
        val invalid = listOf(good + ("version" to buildJsonObject { put("major", "1"); put("minor", 0) }),
            good + ("timestamp" to JsonPrimitive("1700000000")))
        invalid.forEach { assertTrue(runCatching { CxfCredentialCodec.decode(JsonObject(it).toString()) }.isFailure) }
    }

    @Test fun absentExtensionDataAndDisabledPaymentsKeepTheOriginalPasskey() {
        val pair = ecKey()
        val original = keyCredential(pair)
        for (extensions in listOf("{}", "null", """{"payments":false}""",
            """{"payments":null,"hmacCredentials":null,"credBlob":null,"largeBlob":null}""")) {
            val input = JsonObject(original + ("fido2Extensions" to Json.parseToJsonElement(extensions)))
            val decoded = decodeCredentials(input.toString())
            assertEquals(extensions, 1, decoded.passkeyCount)
            assertEquals(extensions, 0, decoded.skippedCount)
            val restored = decoded.items.single().passkeys.single()
            assertEquals(original["credentialId"]!!.jsonPrimitive.content, restored.credentialId)
            assertArrayEquals(pair.private.encoded, Base64.getUrlDecoder().decode(restored.key))
            val roundTrip = CxfCredentialCodec.decode(CxfCredentialCodec.encode(decoded.items, "test", types))
            assertEquals(restored, roundTrip.items.single().passkeys.single())
        }
    }

    @Test fun invalidPrfAndUnimplementedExtensionsNeverLoseTheirStateSilently() {
        val reasons = mapOf(
            """{"hmacCredentials":{"algorithm":"hmac-sha256","credWithUV":"AQID"}}""" to CxfCredentialCodec.SkipReason.PRF_UV_SIZE,
            """{"largeBlob":"AQID","payments":false}""" to CxfCredentialCodec.SkipReason.LARGE_OBJECT,
            """{"payments":true}""" to CxfCredentialCodec.SkipReason.PASSKEY_PAYMENT,
            """{"payments":"false"}""" to CxfCredentialCodec.SkipReason.PAYMENT_BOOLEAN,
            """{"payments":0}""" to CxfCredentialCodec.SkipReason.PAYMENT_BOOLEAN,
            """{"future":null}""" to CxfCredentialCodec.SkipReason.EXT_UNKNOWN_FIELD,
            "[]" to CxfCredentialCodec.SkipReason.EXT_OBJECT,
        )
        for ((extensions, reason) in reasons) {
            val key = keyCredential(ecKey()).toMutableMap()
            key["fido2Extensions"] = Json.parseToJsonElement(extensions)
            val decoded = decodeCredentials(JsonObject(key).toString())
            assertEquals(extensions, 0, decoded.passkeyCount)
            assertEquals(extensions, mapOf(reason to 1), decoded.skipped)
        }
    }

    @Test fun completePrfImportsAlongsideOrdinaryKeysAndInvalidMaterialSkipsOnlyItsCredential() {
        val seed = CxfCredentialCodec.base64Url(ByteArray(32) { it.toByte() })
        val other = CxfCredentialCodec.base64Url(ByteArray(32) { (it + 32).toByte() })
        val valid = buildJsonObject { put("algorithm", "hmac-sha256"); put("credWithUV", seed); put("credWithoutUV", other) }
        val key = keyCredential(ecKey())
        fun wrapped(hmac: JsonElement) = JsonObject(key + ("fido2Extensions" to buildJsonObject { put("hmacCredentials", hmac) }))
        val bad = listOf(JsonObject(valid - "credWithoutUV"), JsonObject(valid - "credWithUV"),
            JsonObject(valid + ("algorithm" to JsonPrimitive("hmac-sha512"))), JsonObject(valid + ("future" to JsonPrimitive(true))),
            JsonObject(valid + ("credWithoutUV" to JsonPrimitive("AA"))), JsonObject(valid + ("credWithUV" to JsonPrimitive("!".repeat(43)))),
            JsonObject(valid + ("credWithUV" to JsonPrimitive("A".repeat(42) + "B"))))
        val mixed = decodeCredentials((listOf(key, wrapped(valid)) + bad.map(::wrapped)).joinToString(","))
        assertEquals(2, mixed.passkeyCount)
        assertEquals(listOf("PRF_NO_UV_MISSING", "PRF_UV_MISSING", "PRF_ALGORITHM", "PRF_UNKNOWN_FIELD",
            "PRF_NO_UV_SIZE", "PRF_UV_ENCODING", "PRF_UV_ENCODING").groupingBy { CxfCredentialCodec.SkipReason.valueOf(it) }.eachCount(), mixed.skipped)
        assertEquals(valid, mixed.items.single().passkeys.last().blobs!!.fields["hmacCredentials"])
    }

    @Test fun mixedCredentialReasonsDoNotDropValidCredentialsOrCountThemAsPasskeys() {
        val good = keyCredential(ecKey())
        val blocked = JsonObject(good + ("fido2Extensions" to buildJsonObject { put("largeBlob", "AQID") }))
        val decoded = decodeCredentials("$good,$blocked,{\"type\":\"totp\"},{\"type\":\"credit-card\"}," +
            """{"type":"basic-auth","username":{"fieldType":"string","value":"Alice"}}""")
        assertEquals(1, decoded.passwordCount)
        assertEquals(1, decoded.passkeyCount)
        assertEquals(3, decoded.skippedCount)
        assertEquals(mapOf(CxfCredentialCodec.SkipReason.LARGE_OBJECT to 1,
            CxfCredentialCodec.SkipReason.UNSUPPORTED_TOTP to 1,
            CxfCredentialCodec.SkipReason.UNSUPPORTED_CREDENTIAL to 1), decoded.skipped)
    }

    @Test fun blobsPreserveTheirWireBytesAndCannotMaskUnsupportedExtensions() {
        val key = keyCredential(ecKey())
        val fixtures = listOf(
            """{"credBlob":""}""", """{"credBlob":"AP_-"}""",
            """{"largeBlob":{"uncompressedSize":0,"data":"AwA"}}""",
            """{"credBlob":"AQID","largeBlob":{"uncompressedSize":5,"data":"y0jNyckHAA"}}""")
        for (wire in fixtures) {
            val ext = Json.parseToJsonElement(wire).jsonObject
            val source = decodeCredentials(JsonObject(key + ("fido2Extensions" to ext)).toString())
            assertEquals(1, source.passkeyCount)
            val output = Json.parseToJsonElement(CxfCredentialCodec.encode(source.items, "test", setOf("passkey")))
                .jsonObject.getValue("accounts").jsonArray.single().jsonObject.getValue("items").jsonArray.single()
                .jsonObject.getValue("credentials").jsonArray.single().jsonObject
            assertEquals(ext, output["fido2Extensions"])
            assertEquals(key["credentialId"], output["credentialId"])
            assertEquals(key["key"], output["key"])
        }
        for (bad in listOf("""{"largeBlob":{"uncompressedSize":4,"data":"y0jNyckHAA"}}""",
            """{"largeBlob":{"uncompressedSize":5,"data":"y0jNyckHAAA"}}""",
            """{"largeBlob":{"uncompressedSize":5,"data":"y0jN"}}""",
            """{"largeBlob":{"uncompressedSize":65537,"data":"AwA"}}""",
            """{"largeBlob":{"uncompressedSize":"00","data":"AwA"}}""",
            """{"credBlob":false}""", """{"credBlob":"!"}""",
            """{"credBlob":"AQID","hmacCredentials":{}}""", """{"credBlob":"","future":{}}""",
            """{"credBlob":"","payments":true}""")) {
            val result = decodeCredentials(JsonObject(key + ("fido2Extensions" to Json.parseToJsonElement(bad))).toString())
            assertEquals(bad, 0, result.passkeyCount)
            assertEquals(bad, 1, result.skippedCount)
        }
    }

    @Test fun mixedInvalidBlobFieldsReportTheObservedFailureOncePerCredential() {
        val key = keyCredential(ecKey())
        val cases = listOf(
            """{"credBlob":false}""" to "CRED_TYPE",
            """{"credBlob":"A/+_"}""" to "CRED_ENCODING",
            """{"largeBlob":"AQID"}""" to "LARGE_OBJECT",
            """{"largeBlob":{"uncompressedSize":5}}""" to "LARGE_DATA_MISSING",
            """{"largeBlob":{"data":"AA"}}""" to "LARGE_SIZE_MISSING",
            """{"largeBlob":{"data":false,"uncompressedSize":1}}""" to "LARGE_DATA_TYPE",
            """{"largeBlob":{"data":"*","uncompressedSize":1}}""" to "LARGE_DATA_ENCODING",
            """{"largeBlob":{"data":"","uncompressedSize":1}}""" to "LARGE_TRUNCATED",
            """{"largeBlob":{"data":"AwA","uncompressedSize":65537}}""" to "LARGE_SIZE_LIMIT",
            """{"largeBlob":{"data":"AwA","uncompressedSize":-1}}""" to "LARGE_SIZE_INVALID",
            """{"largeBlob":{"data":"AwA","uncompressedSize":0,"future":1}}""" to "LARGE_UNKNOWN_FIELD",
            """{"largeBlob":{"data":"y0jNyckHAA","uncompressedSize":4}}""" to "LARGE_SIZE_MISMATCH",
            """{"largeBlob":{"data":"y0jNyckHAAA","uncompressedSize":5}}""" to "LARGE_TRAILING",
            """{"largeBlob":{"data":"y0jN","uncompressedSize":5}}""" to "LARGE_TRUNCATED",
            """{"largeBlob":{"data":"eJzLSM3JyQcABiwCFA","uncompressedSize":"5"}}""" to "LARGE_CORRUPT",
            """{"largeBlob":{"data":"eJzLSM3JyQcABiwCFQA","uncompressedSize":5}}""" to "LARGE_TRAILING")
        val credentials = cases.map { (ext, _) -> JsonObject(key + ("fido2Extensions" to Json.parseToJsonElement(ext))) }
        val decoded = decodeCredentials((credentials + key).joinToString(","))
        assertEquals(1, decoded.passkeyCount)
        assertEquals(cases.groupingBy { CxfCredentialCodec.SkipReason.valueOf(it.second) }.eachCount(), decoded.skipped)
    }

    @Test fun losslessAlternateBlobEncodingsAreReadableAndRetainOriginalFields() {
        val key = keyCredential(ecKey())
        for ((wire, plain) in listOf(
            """{"credBlob":"AP/+"}""" to byteArrayOf(0, -1, -2),
            """{"largeBlob":{"uncompressedSize":5,"data":"eJzLSM3JyQcABiwCFQ=="}}""" to "hello".toByteArray(),
            """{"largeBlob":{"uncompressedSize":"5","data":"y0jNyckHAA"}}""" to "hello".toByteArray()
        )) {
            val fields = Json.parseToJsonElement(wire).jsonObject
            val decoded = decodeCredentials(JsonObject(key + ("fido2Extensions" to fields)).toString())
            assertEquals(wire, emptyMap<Any, Int>(), decoded.skipped)
            val blobs = decoded.items.single().passkeys.single().blobs!!
            assertArrayEquals(plain, blobs.credentialBytes() ?: blobs.largeBytes())
            assertEquals(fields, blobs.fields)
        }
    }

    @Test fun rpIdAndOpaqueIdsAreNotReplacedByTitlesOrUrls() {
        val key = keyCredential(ecKey())
        val decoded = decodeCredentials(key.toString()).items.single().passkeys.single()
        assertEquals("login.example.com", decoded.rpId)
        assertEquals("AAEC_w", decoded.credentialId)
        assertEquals("__79AQ", decoded.userHandle)
        assertEquals(0L, decoded.signCount)
    }

    @Test fun bitwardenPreviewMatchesTheWriterAndKeepsTheOriginalKeysForOtherDestinations() {
        val key = keyCredential(ecKey())
        val encoded = JsonObject(key + ("fido2Extensions" to Json.parseToJsonElement("""{"credBlob":"AQ"}""")))
        val rsa = keyCredential(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair())
        val ed = keyCredential(KeyPairGenerator.getInstance("Ed25519").generateKeyPair())
        val source = decodeCredentials(listOf(key, encoded, rsa, ed).joinToString(","))
        val bitwarden = ImportDestination(ImportDestinationKind.BITWARDEN, 1).eligibleExchange(source)
        assertEquals(1, bitwarden.passkeyCount)
        assertEquals(mapOf(CxfCredentialCodec.SkipReason.BW_CRED to 1, CxfCredentialCodec.SkipReason.BW_RS256 to 1,
            CxfCredentialCodec.SkipReason.BW_EDDSA to 1), bitwarden.skipped)
        assertEquals(4, ImportDestination(ImportDestinationKind.MDBX, 1).eligibleExchange(source).passkeyCount)
    }

    @Test fun explicitEmptyBufferIsDistinctFromMissingAndReexportsAsAValidEmptyStream() {
        val key = keyCredential(ecKey())
        for ((wire, expected) in listOf("""{"largeBlob":{"data":"","uncompressedSize":0}}""" to "",
            """{"largeBlob":{"data":"AwA","uncompressedSize":0}}""" to "AwA")) {
            val raw = Json.parseToJsonElement(wire).jsonObject
            val source = decodeCredentials(JsonObject(key + ("fido2Extensions" to raw)).toString())
            val blob = source.items.single().passkeys.single().blobs!!
            assertArrayEquals(byteArrayOf(), blob.largeBytes())
            assertEquals(expected, blob.fields.getValue("largeBlob").jsonObject.getValue("data").jsonPrimitive.content)
            assertEquals(Json.parseToJsonElement("""{"largeBlob":{"data":"AwA","uncompressedSize":0}}"""), blob.exchangeFields())
        }
        assertNull(decodeCredentials(key.toString()).items.single().passkeys.single().blobs)
    }

    @Test fun requiredPasskeyFieldsAndLegacyExtensionsHaveDistinctReasons() {
        val key = keyCredential(ecKey())
        val cases = listOf(
            JsonObject(key - "rpId") to "RP_MISSING",
            JsonObject(key + ("rpId" to JsonPrimitive("https://example.invalid"))) to "RP_INVALID",
            JsonObject(key + ("userHandle" to JsonPrimitive(""))) to "HANDLE_EMPTY",
            JsonObject(key + ("credentialId" to JsonPrimitive("!"))) to "ID_ENCODING",
            JsonObject(key + ("userDisplayName" to JsonNull)) to "DISPLAY_TYPE",
            JsonObject(key + ("key" to JsonPrimitive("!"))) to "KEY_ENCODING",
            JsonObject(key + ("fido2Extensions" to Json.parseToJsonElement("""{"hmacSecret":{"algorithm":"HS256","secret":"AQ"}}"""))) to "LEGACY_HMAC_SECRET")
        val decoded = decodeCredentials(cases.joinToString(",") { it.first.toString() })
        assertEquals(0, decoded.passkeyCount)
        assertEquals(cases.groupingBy { CxfCredentialCodec.SkipReason.valueOf(it.second) }.eachCount(), decoded.skipped)
    }

    @Test fun invalidRpAndOversizedHandleAreSkipped() {
        val original = keyCredential(ecKey())
        for ((field, value) in listOf("rpId" to "https://example.com", "userHandle" to "", "credentialId" to "!@#",
            "userHandle" to CxfCredentialCodec.base64Url(ByteArray(65)))) {
            val decoded = decodeCredentials(JsonObject(original + (field to JsonPrimitive(value))).toString())
            assertEquals(0, decoded.passkeyCount)
            assertEquals(1, decoded.skippedCount)
        }
    }

    @Test fun nonzeroCountersAreExcludedWithoutChangingTheOriginalEntry() {
        val imported = decodeCredentials(keyCredential(ecKey()).toString()).items.single()
        val nonzero = imported.passkeys.single().copy(signCount = 5)
        val source = imported.copy(passkeys = listOf(nonzero), logins = loginItem().logins)
        val result = CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(source), "test", types))
        assertEquals(1, result.passwordCount)
        assertEquals(0, result.passkeyCount)
        assertEquals(5L, nonzero.signCount)
        assertEquals(0, CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(imported.copy(passkeys = listOf(nonzero))), "test", types)).items.size)
    }

    @Test fun exporterRespectsRequestedCredentialTypes() {
        val imported = decodeCredentials(keyCredential(ecKey()).toString()).items.single().copy(logins = loginItem().logins)
        val passwordsOnly = CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(imported), "test", setOf("basic-auth")))
        assertEquals(1, passwordsOnly.passwordCount)
        assertEquals(0, passwordsOnly.passkeyCount)
        val keysOnly = CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(imported), "test", setOf("passkey")))
        assertEquals(0, keysOnly.passwordCount)
        assertEquals(1, keysOnly.passkeyCount)
    }

    @Test fun p256PrivateKeySurvivesExchangeAndSignsForTheOriginalPublicKey() = checkSignature(ecKey(), "EC", "SHA256withECDSA", -7)
    @Test fun rsaPrivateKeySurvivesExchangeAndSignsForTheOriginalPublicKey() = checkSignature(
        KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair(), "RSA", "SHA256withRSA", -257)
    @Test fun ed25519PrivateKeySurvivesExchangeAndSignsForTheOriginalPublicKey() = checkSignature(
        KeyPairGenerator.getInstance("Ed25519").generateKeyPair(), "Ed25519", "Ed25519", -8)

    @Test fun p384PrivateKeySurvivesExchangeAndSignsForTheOriginalPublicKey() = checkSignature(
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp384r1")) }.generateKeyPair(),
        "EC", "SHA384withECDSA", -35)

    @Test fun unsupportedCurvesAndWeakRsaKeysAreRejected() {
        val p521 = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp521r1")) }.generateKeyPair()
        val rsa1024 = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
        assertNull(CxfPasskeyMaterial.decode(p521.private.encoded))
        assertNull(CxfPasskeyMaterial.decode(rsa1024.private.encoded))
    }

    private fun checkSignature(pair: KeyPair, keyType: String, signatureType: String, algorithm: Int) {
        val item = decodeCredentials(keyCredential(pair).toString()).items.single()
        val encoded = CxfCredentialCodec.encode(listOf(item), "test", types)
        val key = CxfCredentialCodec.decode(encoded).items.single().passkeys.single()
        val encodedKey = Base64.getUrlDecoder().decode(key.key)
        assertArrayEquals(pair.private.encoded, encodedKey)
        assertEquals(algorithm, key.algorithm)
        val challenge = "webauthn authenticatorData + clientDataHash; synthetic test".toByteArray()
        val restored = KeyFactory.getInstance(keyType).generatePrivate(PKCS8EncodedKeySpec(encodedKey))
        val signature = Signature.getInstance(signatureType).apply { initSign(restored); update(challenge) }.sign()
        assertTrue(Signature.getInstance(signatureType).apply { initVerify(pair.public); update(challenge) }.verify(signature))
        // Inspect derived COSE coordinates with an independent decoder.
        val cose = readCose(Base64.getDecoder().decode(key.publicKey))
        assertEquals(algorithm, cose[3])
        when (val publicKey = pair.public) {
            is ECPublicKey -> {
                assertEquals(publicKey.w.affineX, java.math.BigInteger(1, cose[-2] as ByteArray))
                assertEquals(publicKey.w.affineY, java.math.BigInteger(1, cose[-3] as ByteArray))
            }
            is RSAPublicKey -> {
                assertEquals(publicKey.modulus, java.math.BigInteger(1, cose[-1] as ByteArray))
                assertEquals(publicKey.publicExponent, java.math.BigInteger(1, cose[-2] as ByteArray))
            }
            else -> assertArrayEquals(pair.public.encoded.takeLast(32).toByteArray(), cose[-2] as ByteArray)
        }
    }

    private fun readCose(bytes: ByteArray): Map<Int, Any> {
        val input = bytes.inputStream()
        fun value(): Any {
            val header = input.read()
            val major = header ushr 5
            val length = when (val ai = header and 31) {
                24 -> input.read()
                25 -> (input.read() shl 8) or input.read()
                else -> ai
            }
            return when (major) { 0 -> length; 1 -> -1 - length; 2 -> input.readNBytes(length); else -> error("Unexpected CBOR type") }
        }
        val count = input.read() and 31
        return buildMap { repeat(count) { put(value() as Int, value()) }; assertEquals(-1, input.read()) }
    }

    private fun ecKey() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun loginItem() = CxfCredentialCodec.Item("1", "test", logins = listOf(CxfCredentialCodec.Login("alice", "secret")), createdAt = 1_700_000_000_000)
    private fun keyCredential(pair: KeyPair) = buildJsonObject {
        put("type", "passkey"); put("credentialId", "AAEC_w"); put("rpId", "login.example.com")
        put("username", "alice"); put("userDisplayName", "Alice"); put("userHandle", "__79AQ")
        put("key", CxfCredentialCodec.base64Url(pair.private.encoded))
    }
    private fun decodeCredentials(credentials: String) = CxfCredentialCodec.decode("""{
        "version":{"major":1,"minor":0},"exporterRpId":"test.example.com","exporterDisplayName":"Test","timestamp":1700000000,
        "accounts":[{"id":"AQ","username":"Alice","email":"a@example.com","collections":[],"items":[{
        "id":"Ag","title":"A misleading title","scope":{"urls":["https://unrelated.example.com"],"androidApps":[]},
        "credentials":[$credentials]}]}]}""")
}
