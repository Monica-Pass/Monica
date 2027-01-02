package takagi.ru.monica.security.lock

import takagi.ru.monica.ui.base.enableMonicaEdgeToEdge
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.launchWithSecureStorage
import takagi.ru.monica.ui.components.PasswordVerificationContent
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.StartupLanguageCache

/** Opaque, non-exported handoff. The vault stays behind this Activity until normal identity verification. */
class DocumentPickerActivity : FragmentActivity() {
    private val screenOff = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, event: Intent) {
            if (event.action == Intent.ACTION_SCREEN_OFF) {
                DocumentPickerReturn.active?.takeIf { it.id == intent.getStringExtra(DocumentPickerReturn.TOKEN) }?.close()
                finish()
            }
        }
    }

    private val ticket get() = DocumentPickerReturn.active?.takeIf {
        it.id == intent.getStringExtra(DocumentPickerReturn.TOKEN) && it.current(this)
    }

    private var launched = false
    private var verifying = false

    override fun onPostResume() {
        super.onPostResume()
        val request = ticket ?: return finish()
        if (!launched) {
            val target = request.picker ?: return finish()
            request.picker = null
            launched = true
            // The framework delivers both the result and its original URI grant straight to
            // MainActivity. This screen stays immediately below the picker to verify its return.
            try { startActivity(target.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT)) }
            catch (_: android.content.ActivityNotFoundException) { finish() }
            catch (_: SecurityException) { finish() }
            return
        }
        if (verifying) return
        verifying = true
        launchWithSecureStorage {
            val manager = SecurityManager(applicationContext)
            lifecycleScope.launch {
                val settings = SettingsManager(applicationContext).settingsFlow.first()
                if (ticket !== request || !manager.isPreparedStoreCurrent()) { finish(); return@launch }
                setContent {
                    val lock = takagi.ru.monica.security.SessionManager.lockGeneration.collectAsState().value
                    val store = SecurityManager.dataReadGeneration.collectAsState().value
                    if (ticket !== request) {
                        LaunchedEffect(lock, store) { finish() }
                        return@setContent
                    }
                    MonicaTheme {
                        Surface(Modifier.fillMaxSize()) {
                            PasswordVerificationContent(
                                modifier = Modifier.fillMaxSize(),
                                biometricEnabled = settings.biometricEnabled,
                                persistVaultUnlockToSession = false,
                                passwordSecurityManager = manager,
                                onVerifyPassword = { false }, // The managed verifier checks the password off-thread.
                                onSuccess = {
                                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                                        ticket === request && manager.isPreparedStoreCurrent() && request.approve(this@DocumentPickerActivity)) {
                                        finish()
                                    } else {
                                        request.close()
                                        finish()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        super.onDestroy()
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.setLocale(base, StartupLanguageCache.read(base)))
    }

    override fun onCreate(state: Bundle?) {
        enableMonicaEdgeToEdge()
        super.onCreate(state)
        androidx.core.content.ContextCompat.registerReceiver(this, screenOff,
            android.content.IntentFilter(Intent.ACTION_SCREEN_OFF), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        if (state != null || ticket == null) finish()
    }
}
