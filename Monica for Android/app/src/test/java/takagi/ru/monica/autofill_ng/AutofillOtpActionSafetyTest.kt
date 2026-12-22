package takagi.ru.monica.autofill_ng

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import takagi.ru.monica.autofill_ng.service.AutofillOtpNotificationService
import takagi.ru.monica.util.TotpGenerator
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.data.PasswordEntry
import kotlinx.coroutines.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class AutofillOtpActionSafetyTest {
    @Test fun coldBindingTimeoutStillChecksOtpAfterSelection() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val preferences = AutofillPreferences(context)
        preferences.setOtpNotificationEnabled(true)
        preferences.setAutoCopyOtpEnabled(false)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val gate = CompletableDeferred<Set<Long>>()
            val cache = AutofillOtpBindingCache(scope)
            cache.getOrLoad { gate.await() }
            val passwords = listOf(7L, 8L).map {
                PasswordEntry(id = it, title = "Synthetic", website = "", username = "", password = "")
            }
            val actions = AutofillOtpActions(context, cache)
            assertEquals(setOf(7L, 8L), withTimeout(3000) { actions.eligiblePasswordIds(passwords) })
            gate.complete(setOf(7L))
            cache.getOrLoad { error("Must reuse the scan") }.await()
            assertEquals(setOf(7L), actions.eligiblePasswordIds(passwords))
        } finally { scope.cancel(); preferences.setOtpNotificationEnabled(false) }
    }

    @Test fun disabledOtpDoesNotAddCallbacksEvenWhenTheBindingIndexIsCold() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val preferences = AutofillPreferences(context)
        preferences.setOtpNotificationEnabled(false)
        preferences.setAutoCopyOtpEnabled(false)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val cache = AutofillOtpBindingCache(scope)
            cache.getOrLoad { awaitCancellation() }
            assertTrue(AutofillOtpActions(context, cache).eligiblePasswordIds(listOf(
                PasswordEntry(id = 7, title = "Synthetic", website = "", username = "", password = "")
            )).isEmpty())
        } finally { scope.cancel() }
    }

    @Test fun invalidAndUndecryptableSecretsAreNeverOfferedAsCodes() {
        listOf("", "!!!", "MDK|ciphertext", "V2|ciphertext", "C2|ciphertext", "A").forEach {
            assertFalse(AutofillOtpActions.hasUsableSecret(TotpData(secret = it)))
        }
        for (type in listOf(OtpType.TOTP, OtpType.HOTP, OtpType.STEAM, OtpType.YANDEX)) {
            assertTrue(AutofillOtpActions.hasUsableSecret(TotpData(secret = "JBSWY3DPEHPK3PXP", otpType = type)))
        }
        assertTrue(AutofillOtpActions.hasUsableSecret(TotpData(secret = "0123456789abcdef", otpType = OtpType.MOTP)))
    }

    @Test fun steamAutofillKeepsTheFiveCharacterGuardCode() {
        val data = requireNotNull(AutofillOtpActions.nativeCodeData("steam://74AQEAYEAUDAOCAJBIFQYDIOB4IBCEQT"))
        assertEquals(OtpType.STEAM, data.otpType)
        assertEquals("PMRRM", TotpGenerator.generateOtp(data, currentSeconds = 1_700_000_000L))
    }

    @Test fun nativeAutoCopyReadsOnlyTimeBasedUsableSecrets() {
        val seed = "JBSWY3DPEHPK3PXP"
        assertEquals(seed, AutofillOtpActions.nativeCodeData("otpauth://totp/Synthetic?secret=$seed")?.secret)
        assertNull(AutofillOtpActions.nativeCodeData("otpauth://hotp/Synthetic?secret=$seed&counter=1"))
        assertNull(AutofillOtpActions.nativeCodeData("MDK|ciphertext"))
        assertNull(AutofillOtpActions.nativeCodeData(""))
    }

    @Test fun deniedNotificationsNeverStartForegroundService() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(AutofillOtpNotificationService.canShowNotification(context))
        AutofillOtpNotificationService.start(context, TotpData(secret = "JBSWY3DPEHPK3PXP"), "Fixture", 30)
        assertNull(shadowOf(context as Application).nextStartedService)
    }

    @Test fun disabledChannelIsRespectedAndNeverReplaced() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("autofill_otp", "Fixture", NotificationManager.IMPORTANCE_NONE))
        AutofillOtpNotificationService.start(context, TotpData(secret = "JBSWY3DPEHPK3PXP"), "Fixture", 30)
        assertFalse(AutofillOtpNotificationService.canShowNotification(context))
        assertEquals(NotificationManager.IMPORTANCE_NONE, manager.getNotificationChannel("autofill_otp").importance)
        assertNull(shadowOf(context as Application).nextStartedService)
    }
}
