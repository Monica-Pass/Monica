package takagi.ru.monica.passkey

import takagi.ru.monica.ui.base.enableMonicaEdgeToEdge
import android.content.Context
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.StartupLanguageCache
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import takagi.ru.monica.ui.screens.PasskeySettingsScreen
import takagi.ru.monica.ui.theme.MonicaTheme

/**
 * Passkey 设置入口 Activity
 * 用于系统设置中的 Credential Provider 页面跳转
 */
class PasskeySettingsActivity : FragmentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.setLocale(newBase, StartupLanguageCache.read(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableMonicaEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            MonicaTheme {
                PasskeySettingsScreen(
                    onNavigateBack = { finish() }
                )
            }
        }
    }
}
