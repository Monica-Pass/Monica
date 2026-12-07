package takagi.ru.monica.util

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.TotpData

/** Descriptive text is not an OTP algorithm identifier (issue #199). */
class OtpTypeAuthorityTest {
    private val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
    private val ordinary = TotpData(secret = secret, period = 60, digits = 8, algorithm = "SHA256")

    @Test fun descriptiveFieldsCannotOverrideExplicitTotp() {
        listOf(
            ordinary.copy(issuer = "Steam"),
            ordinary.copy(issuer = "Steampunk"),
            ordinary.copy(accountName = "steam@example.invalid"),
            ordinary.copy(associatedApp = "com.example.steam"),
            ordinary.copy(link = "https://example.invalid/steamcommunity")
        ).forEach { assertEquals(it, TotpDataResolver.normalizeTotpData(it)) }
    }

    @Test fun storedJsonKeepsTypeParametersAndSecret() {
        val data = ordinary.copy(issuer = "Steam", accountName = "steam@example.invalid")
        assertEquals(data, TotpDataResolver.parseStoredItemData(Json.encodeToString(data)))
    }

    @Test fun rawKeyFallbackLabelsCannotChangeAlgorithm() {
        val parsed = requireNotNull(TotpDataResolver.fromAuthenticatorKey(secret, "Steam", "steam@example.invalid"))
        assertEquals(OtpType.TOTP, parsed.otpType)
        assertEquals(6, parsed.digits)
        // RFC 6238 SHA1, t=59; numeric six-digit truncation of 94287082.
        assertEquals("287082", TotpGenerator.generateOtp(parsed, currentSeconds = 59))
    }

    @Test fun ordinaryUriLabelsKeepExplicitParameters() {
        for (issuer in listOf("Steam", "Steampunk", "Yandex", "MyYandexAccount")) {
            val parsed = requireNotNull(TotpDataResolver.fromAuthenticatorKey(
                "otpauth://totp/$issuer:account?secret=$secret&issuer=$issuer&digits=8&period=60&algorithm=SHA256"))
            assertEquals(OtpType.TOTP, parsed.otpType)
            assertEquals(8, parsed.digits)
            assertEquals(60, parsed.period)
            assertEquals("SHA256", parsed.algorithm)
        }
    }

    @Test fun correctingSteamToTotpSurvivesRepeatedSaveRead() {
        val steam = ordinary.copy(issuer = "Steam", otpType = OtpType.STEAM, digits = 5,
            steamSharedSecretBase64 = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=")
        val draft = OtpParametersDraft.from(steam).selectType(OtpType.TOTP)
        var edited = steam.copy(otpType = OtpType.TOTP, digits = draft.digits.toInt())
        repeat(3) {
            edited = requireNotNull(TotpDataResolver.parseStoredItemData(Json.encodeToString(edited)))
            assertEquals(OtpType.TOTP, edited.otpType)
            assertEquals(6, edited.digits)
            assertEquals(60, edited.period)
            assertEquals("SHA256", edited.algorithm)
            assertEquals(secret, edited.secret)
            assertEquals(steam.steamSharedSecretBase64, edited.steamSharedSecretBase64)
        }
    }

    @Test fun defaultTotpExportDoesNotBecomeSteamPayload() {
        val data = TotpData(secret = secret, issuer = "Steam",
            steamSharedSecretBase64 = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=")
        assertEquals(secret, TotpDataResolver.toBitwardenPayload("Steam", data))
    }

    @Test fun explicitSteamMarkersRemainAuthoritative() {
        for (uri in listOf("steam://MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=",
            "otpauth://totp/Example:account?secret=$secret&issuer=Example&encoder=steam",
            "otpauth://totp/Yandex:account?secret=$secret&issuer=Yandex&encoder=steam")) {
            val data = requireNotNull(TotpDataResolver.fromAuthenticatorKey(uri))
            assertEquals(OtpType.STEAM, data.otpType)
            assertEquals(5, data.digits)
            assertEquals(30, data.period)
            val code = TotpGenerator.generateOtp(data, currentSeconds = 59)
            assertEquals(5, code.length)
            assertTrue(code.all { it in "23456789BCDFGHJKMNPQRTVWXY" })
        }
    }

    @Test fun explicitYandexAuthorityIsPreserved() {
        assertEquals(OtpType.YANDEX, TotpDataResolver.fromAuthenticatorKey(
            "otpauth://yaotp/Example:account?secret=$secret&issuer=Example")!!.otpType)
    }

    @Test fun explicitHotpAndSteamRecordsAreNotReinterpreted() {
        val hotp = ordinary.copy(issuer = "Steam", otpType = OtpType.HOTP, counter = 10)
        assertEquals(hotp, TotpDataResolver.normalizeTotpData(hotp))
        val steam = ordinary.copy(otpType = OtpType.STEAM, digits = 5, period = 30, algorithm = "SHA1")
        assertEquals(steam, TotpDataResolver.normalizeTotpData(steam))
    }
}
