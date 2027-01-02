package takagi.ru.monica.autofill_ng

import takagi.ru.monica.ui.base.enableMonicaEdgeToEdge
import android.content.Context
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.StartupLanguageCache
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.autofill.AutofillManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import takagi.ru.monica.autofill_ng.builder.AutofillDropdownPosition
import takagi.ru.monica.autofill_ng.builder.AutofillDropdownPresentation
import takagi.ru.monica.autofill_ng.core.AutofillLogger
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordHistoryManager

/**
 * 密码建议对话框 Activity
 * 当用户在注册/修改密码时,Monica 检测到没有匹配的密码时显示此对话框
 * 提供智能生成的强密码建议
 */
class PasswordSuggestionActivity : ComponentActivity() {
    
    companion object {
        const val EXTRA_USERNAME = "extra_username"
        const val EXTRA_GENERATED_PASSWORD = "extra_generated_password"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_WEB_DOMAIN = "extra_web_domain"
        const val EXTRA_PASSWORD_FIELD_IDS = "extra_password_field_ids"
    }
    
    private var username: String = ""
    private var generatedPassword: String = ""
    private var packageName: String = ""
    private var webDomain: String? = null
    private var passwordFieldIds: ArrayList<android.view.autofill.AutofillId>? = null
    
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.setLocale(newBase, StartupLanguageCache.read(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableMonicaEdgeToEdge()
        super.onCreate(savedInstanceState)
        
        // 配置窗口以保持在当前应用上方，不切换任务
        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        )
        
        // 获取传递的参数
        username = intent.getStringExtra(EXTRA_USERNAME) ?: ""
        generatedPassword = intent.getStringExtra(EXTRA_GENERATED_PASSWORD) ?: ""
        packageName = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        webDomain = intent.getStringExtra(EXTRA_WEB_DOMAIN)
        // getParcelableArrayListExtra(String, Class) 需要 API 33+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            passwordFieldIds = intent.getParcelableArrayListExtra(EXTRA_PASSWORD_FIELD_IDS, android.view.autofill.AutofillId::class.java)
        } else {
            @Suppress("DEPRECATION")
            passwordFieldIds = intent.getParcelableArrayListExtra(EXTRA_PASSWORD_FIELD_IDS)
        }
        
        AutofillLogger.i("SUGGESTION", "Password suggestion opened")
        AutofillLogger.i("SUGGESTION", "Package: $packageName, Domain: $webDomain")
        AutofillLogger.i("SUGGESTION", "Generated password length: ${generatedPassword.length}")
        
        setContent {
            MonicaTheme {
                PasswordSuggestionDialog(
                    username = username,
                    generatedPassword = generatedPassword,
                    packageName = packageName,
                    webDomain = webDomain,
                    onCopied = { password ->
                        lifecycleScope.launch { saveUsedPassword(password) }
                    },
                    onAccept = { password ->
                        acceptSuggestion(password)
                    },
                    onDismiss = {
                        dismissSuggestion()
                    }
                )
            }
        }
    }
    
    private suspend fun saveUsedPassword(password: String): Boolean = try {
        PasswordHistoryManager(applicationContext).addHistory(password, packageName, webDomain.orEmpty(), username)
        true
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        android.widget.Toast.makeText(this, R.string.save_failed, android.widget.Toast.LENGTH_SHORT).show()
        false
    }

    /**
     * 用户接受密码建议
     */
    private fun acceptSuggestion(password: String) {
        AutofillLogger.i("SUGGESTION", "User accepted password suggestion")
        AutofillLogger.i("SUGGESTION", "Password length: ${password.length}")
        AutofillLogger.i("SUGGESTION", "Password field IDs count: ${passwordFieldIds?.size ?: 0}")
        
        lifecycleScope.launch {
            try {
                val ids = passwordFieldIds.orEmpty()
                val prepared = AutofillTextRule.prepare(ids, ids.map { "new-password" }, intent.getIntegerArrayListExtra("text_rules"),
                    ids.associateWith { password }, AutofillTypedValues.fromIntent(intent))
                if (prepared.isEmpty()) { setResult(Activity.RESULT_CANCELED); return@launch }
                if (!saveUsedPassword(password)) return@launch

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && passwordFieldIds != null && passwordFieldIds!!.isNotEmpty()) {
                    // 🔐 构建包含建议密码的 Dataset
                    val datasetBuilder = android.service.autofill.Dataset.Builder()
                    
                    // 创建简单的 presentation (不会显示,仅用于满足 API 要求)
                    val presentation = AutofillDropdownPresentation.suggestion(
                        this@PasswordSuggestionActivity, AutofillDropdownPosition.SINGLE,
                    )
                    
                    // 为每个密码字段设置生成的密码值
                    passwordFieldIds!!.forEach { autofillId ->
                        try {
                            datasetBuilder.setValue(
                                autofillId,
                                android.view.autofill.AutofillValue.forText(password),
                                presentation
                            )
                            
                            AutofillLogger.d("SUGGESTION", "✓ Set password for autofillId: $autofillId")
                        } catch (e: Exception) {
                            AutofillLogger.e("SUGGESTION", "Failed to set value for autofill ID: $autofillId", e)
                        }
                    }
                    
                    // 构建 Dataset
                    val dataset = datasetBuilder.build()
                    
                    // 🎯 将 Dataset 作为认证结果返回
                    val replyIntent = Intent()
                    replyIntent.putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
                    
                    setResult(Activity.RESULT_OK, replyIntent)
                    
                    AutofillLogger.i("SUGGESTION", "✅ Password suggestion accepted and dataset returned")
                } else {
                    AutofillLogger.w("SUGGESTION", "⚠️ No autofill IDs available or Android version < O")
                    setResult(Activity.RESULT_CANCELED)
                }
                
            } catch (e: Exception) {
                AutofillLogger.e("SUGGESTION", "❌ Error accepting suggestion", e)
                setResult(Activity.RESULT_CANCELED)
            } finally {
                finish()
            }
        }
    }
    
    /**
     * 用户拒绝密码建议
     */
    private fun dismissSuggestion() {
        AutofillLogger.i("SUGGESTION", "User dismissed password suggestion")
        setResult(Activity.RESULT_CANCELED)
        finish()
    }
}
