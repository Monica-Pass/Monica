package takagi.ru.monica.autofill_ng

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.*
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.suggestions.CommonInfoTestActivity
import takagi.ru.monica.util.TotpGenerator

internal suspend fun assertNativeOtpCopied(
    context: Context, preferences: AutofillPreferences, source: AutofillPasswordSource, entry: PasswordEntry,
) {
    val selected = requireNotNull(source.selection(entry))
    check(entry.authenticatorKey.isNotBlank())
    source.clear()
    preferences.setAutoCopyOtpEnabled(true)
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    ActivityScenario.launch<CommonInfoTestActivity>(Intent(context, CommonInfoTestActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)).use {
        val old = withContext(Dispatchers.Main) { clipboard.primaryClip }
        try {
            val start = System.currentTimeMillis() / 1000
            AutofillOtpActions.launchAfterFill(context, entry.id, selected)
            withTimeout(8_000) {
                while (true) {
                    val clip = withContext(Dispatchers.Main) { clipboard.primaryClip }
                    if (clip?.description?.label == "OTP Code") {
                        val code = clip.getItemAt(0).text.toString()
                        val data = TotpData(secret = "JBSWY3DPEHPK3PXP")
                        check((start..System.currentTimeMillis() / 1000).any { second ->
                            TotpGenerator.generateOtp(data, currentSeconds = second) == code
                        })
                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                            check(clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true)
                        }
                        break
                    }
                    delay(40)
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                if (old != null) clipboard.setPrimaryClip(old)
                else if (android.os.Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip()
            }
        }
    }
}
