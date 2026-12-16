package takagi.ru.monica.util

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.mapper.TotpMapper
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.repository.walletTransferContentMatches

class TotpDataResolverTest {

    @Test
    fun transferAcceptsExplicitDefaultsButRejectsLostFieldsAndRewrittenParameters() {
        val source = """{"secret":"ABC","counter":7}"""
        fun matches(target: String) = walletTransferContentMatches(ItemType.TOTP, source, target)
        assertTrue(matches("""{"counter":7,"digits":6,"secret":"ABC"}"""))
        assertFalse(matches("""{"secret":"ABC"}"""))
        assertFalse(matches("""{"secret":"ABC","counter":7,"future":true}"""))
        assertFalse(matches("""{"secret":"abc","counter":7}"""))
        assertFalse(matches("""{"secret":"ABC","counter":7,"period":0}"""))
    }

    @Test
    fun nativeWriteDistinguishesUnboundFromMalformedStoredProjects() {
        assertEquals(19L, TotpDataResolver.storedProjectBinding("""{"secret":"A","boundPasswordId":19,"future":true}"""))
        org.junit.Assert.assertNull(TotpDataResolver.storedProjectBinding("""{"secret":"A"}"""))
        org.junit.Assert.assertNull(TotpDataResolver.storedProjectBinding("""{"secret":"A","boundPasswordId":null}"""))
        for (damaged in listOf("not JSON", """{"boundPasswordId":19}""", """{"secret":"A","boundPasswordId":{}}""")) {
            org.junit.Assert.assertThrows(kotlinx.serialization.SerializationException::class.java) {
                TotpDataResolver.storedProjectBinding(damaged)
            }
        }
    }

    @Test
    fun bitwardenSteamUriIsParsedAsSteamGuardToken() {
        val rawSteamSharedSecret = "QUJDREVGR0hJSktMTU5PUFFSU1Q="

        val parsed = TotpDataResolver.fromAuthenticatorKey(
            rawKey = "steam://$rawSteamSharedSecret",
            fallbackIssuer = "Steam",
            fallbackAccountName = "account"
        )

        requireNotNull(parsed)
        assertEquals(OtpType.STEAM, parsed.otpType)
        assertEquals(5, parsed.digits)
        assertEquals(30, parsed.period)
        assertEquals("SHA1", parsed.algorithm)
        assertEquals("IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U", parsed.secret)
        assertEquals(rawSteamSharedSecret, parsed.steamSharedSecretBase64)

        val generated = TotpGenerator.generateOtp(parsed, currentSeconds = 1_700_000_000L)
        assertEquals(5, generated.length)
        assertTrue(generated.all { it in "23456789BCDFGHJKMNPQRTVWXY" })
    }

    @Test
    fun yandexOtpPreservesEightDigitConfiguration() {
        val generated = TotpGenerator.generateOtp(
            TotpData(
                secret = "JBSWY3DPEHPK3PXP",
                issuer = "Yandex",
                otpType = OtpType.YANDEX,
                digits = 8
            ),
            currentSeconds = 1_700_000_000L
        )

        assertEquals(8, generated.length)
        assertTrue(generated.all { it.isDigit() })
    }

    @Test
    fun steamGuardDataSyncsBackToBitwardenSteamUri() {
        val rawSteamSharedSecret = "QUJDREVGR0hJSktMTU5PUFFSU1Q="

        val payload = TotpDataResolver.toBitwardenPayload(
            title = "Steam",
            data = TotpData(
                secret = "IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U",
                issuer = "Steam",
                otpType = OtpType.STEAM,
                digits = 5,
                steamSharedSecretBase64 = rawSteamSharedSecret
            )
        )

        assertEquals("steam://IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U", payload)
    }

    @Test
    fun bitwardenSteamUriPreservesPlusInBase64Secret() {
        val rawSteamSharedSecret = "ABCDEFGHIJKLMNOPQRS+"

        val parsed = TotpDataResolver.fromAuthenticatorKey(
            rawKey = "steam://$rawSteamSharedSecret",
            fallbackIssuer = "Steam"
        )

        requireNotNull(parsed)
        assertEquals(OtpType.STEAM, parsed.otpType)
        assertEquals("AAIIGECRQ4QJFCZQ2OHUCFF6", parsed.secret)
        assertEquals(rawSteamSharedSecret, parsed.steamSharedSecretBase64)
    }

    @Test
    fun normalizeTotpDataRepairsCorruptedSteamSecret() {
        // 模拟旧版本 bug：steam:// URI 整个被误存为 secret
        val corrupted = TotpData(
            secret = "steam://QUJDREVGR0hJSktMTU5PUFFSU1Q=",
            issuer = "Steam",
            otpType = OtpType.TOTP,
            digits = 6
        )

        val repaired = TotpDataResolver.normalizeTotpData(corrupted)

        assertEquals(OtpType.STEAM, repaired.otpType)
        assertEquals(5, repaired.digits)
        assertEquals("SHA1", repaired.algorithm)
        assertEquals("IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U", repaired.secret)
        assertEquals("QUJDREVGR0hJSktMTU5PUFFSU1Q=", repaired.steamSharedSecretBase64)

        val generated = TotpGenerator.generateOtp(repaired, currentSeconds = 1_700_000_000L)
        assertEquals(5, generated.length)
        assertTrue(generated.all { it in "23456789BCDFGHJKMNPQRTVWXY" })
    }

    @Test
    fun normalizeTotpDataRepairsCorruptedOtpAuthSecret() {
        // 模拟 otpauth URI 被误存为 secret 的情况
        val corrupted = TotpData(
            secret = "otpauth://totp/Steam:user?secret=IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U&issuer=Steam&encoder=steam",
            issuer = "Steam",
            otpType = OtpType.TOTP,
            digits = 6
        )

        val repaired = TotpDataResolver.normalizeTotpData(corrupted)

        assertEquals(OtpType.STEAM, repaired.otpType)
        assertEquals(5, repaired.digits)
        assertEquals("IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U", repaired.secret)
    }

    @Test
    fun normalizeTotpDataDoesNotModifyCleanData() {
        // 正常数据不应被修改
        val clean = TotpData(
            secret = "IFBEGRCFIZDUQSKKJNGE2TSPKBIVEU2U",
            issuer = "Steam",
            otpType = OtpType.STEAM,
            digits = 5,
            period = 30,
            algorithm = "SHA1"
        )

        val result = TotpDataResolver.normalizeTotpData(clean)

        assertEquals(clean.secret, result.secret)
        assertEquals(clean.otpType, result.otpType)
        assertEquals(clean.digits, result.digits)
    }

    @Test
    fun manuallyEnteredSteamMatchesBitwardenSdkVectorAndLegacyUri() {
        // Bitwarden SDK, bitwarden-vault/src/totp.rs, test_generate_totp (2023-01-01 UTC).
        val secret = "HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ"
        val legacy = "otpauth://totp/Example%3Aalice?secret=$secret&issuer=Example&digits=5&encoder=steam"
        val manual = TotpData(secret = "hxdm vjec-jjwsrb3hwizr4ifugftmxboz", issuer = "Example",
            accountName = "alice", otpType = OtpType.STEAM)
        for (source in listOf(manual, requireNotNull(TotpDataResolver.fromAuthenticatorKey(legacy)))) {
            val payload = TotpDataResolver.toBitwardenPayload("Example", source)
            assertEquals("steam://$secret", payload)
            val restored = requireNotNull(TotpDataResolver.fromAuthenticatorKey(payload))
            assertEquals(OtpType.STEAM, restored.otpType)
            assertEquals("7W6CJ", TotpGenerator.generateOtp(restored, currentSeconds = 1_672_531_200L))
            assertEquals(payload, TotpDataResolver.toBitwardenPayload("Example", restored))
        }
    }

    @Test
    fun standaloneSteamRoundTripPreservesIssuerAccountAndNotes() {
        val data = TotpData(secret = "JBSWY3DPEHPK3PXP", issuer = "Game Club", accountName = "alice",
            otpType = OtpType.STEAM, digits = 5)
        val item = SecureItem(itemType = ItemType.TOTP, title = "Personal", notes = "Note",
            itemData = Json.encodeToString(TotpData.serializer(), data))
        val mapper = TotpMapper()
        val request = mapper.toCreateRequest(item, null)
        assertEquals("steam://${data.secret}", request.login?.totp)
        val cipher = CipherApiResponse(id = "test", type = 1, name = request.name,
            notes = request.notes, login = request.login)
        assertFalse(mapper.hasDifference(item, cipher))
    }
}
