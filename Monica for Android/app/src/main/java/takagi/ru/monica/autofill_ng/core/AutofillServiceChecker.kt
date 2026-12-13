package takagi.ru.monica.autofill_ng.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.autofill.AutofillManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences
import takagi.ru.monica.autofill_ng.MonicaAutofillServiceNg

/**
 * 自动填充服务状态检查器
 * 
 * 检查服务是否正确配置和启用，并提供诊断信息和修复建议
 * 
 * 功能:
 * - 检查服务是否在 Manifest 中声明
 * - 检查系统是否启用了自动填充服务
 * - 检查应用内是否启用了自动填充
 * - 生成修复建议
 * 
 * @author Monica Team
 * @since 2.0
 */
class AutofillServiceChecker(private val context: Context) {
    private val strings = takagi.ru.monica.utils.AppLocaleStringResolver(context)
    
    companion object {
        private const val TAG = "AutofillServiceChecker"
    }

    private val serviceComponent = ComponentName(context, MonicaAutofillServiceNg::class.java)
    
    /**
     * 服务状态数据模型
     */
    data class ServiceStatus(
        val isServiceDeclared: Boolean,
        val isSystemEnabled: Boolean,
        val isAppEnabled: Boolean,
        val recommendations: List<String>
    ) {
        val isEnabled: Boolean get() = isServiceDeclared && isSystemEnabled && isAppEnabled

        fun getSummary(context: Context): String = context.getString(
            when {
                !isServiceDeclared -> R.string.autofill_status_summary_not_declared
                !isSystemEnabled -> R.string.autofill_check_enable_system
                !isAppEnabled -> R.string.autofill_status_summary_app_disabled
                else -> R.string.autofill_status_enabled_desc
            }
        )
    }
    
    /**
     * 检查服务状态
     * 
     * @return 完整的服务状态信息
     */
    fun checkServiceStatus(): ServiceStatus {
        AutofillLogger.i(TAG, "Starting service status check")
        
        val isServiceDeclared = checkServiceDeclared()
        val isSystemEnabled = checkSystemEnabled()
        val isAppEnabled = checkAppEnabled()
        val status = ServiceStatus(
            isServiceDeclared = isServiceDeclared,
            isSystemEnabled = isSystemEnabled,
            isAppEnabled = isAppEnabled,
            recommendations = buildList {
                if (!isServiceDeclared) {
                    add(strings.get(R.string.autofill_check_manifest))
                    add(strings.get(R.string.autofill_check_permission_manifest))
                }
                if (!isAppEnabled) add(strings.get(R.string.autofill_check_enable_app))
            }
        )
        
        AutofillLogger.i(TAG, "Service status check completed: ${status.getSummary(context)}")
        
        return status
    }
    
    /**
     * 检查服务是否在 Manifest 中声明
     */
    private fun checkServiceDeclared(): Boolean {
        return try {
            val service = context.packageManager.getServiceInfo(serviceComponent, PackageManager.GET_META_DATA)
            service.permission == android.Manifest.permission.BIND_AUTOFILL_SERVICE
        } catch (e: Exception) {
            AutofillLogger.e(TAG, "Error checking service declaration", e)
            false
        }
    }
    
    /**
     * 检查系统是否启用了自动填充服务
     */
    private fun checkSystemEnabled(): Boolean {
        val selected = try {
            val manager = context.getSystemService(AutofillManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager?.autofillServiceComponentName == serviceComponent
            } else {
                manager?.hasEnabledAutofillServices() == true
            }
        } catch (e: Exception) {
            AutofillLogger.w(TAG, "Could not query the system autofill manager", e)
            false
        }
        if (selected) return true

        return try {
            Settings.Secure.getString(context.contentResolver, "autofill_service")
                ?.let(ComponentName::unflattenFromString) == serviceComponent
        } catch (e: Exception) {
            AutofillLogger.e(TAG, "Error checking system enabled status", e)
            false
        }
    }
    
    /**
     * 检查应用内是否启用了自动填充
     */
    private fun checkAppEnabled(): Boolean {
        return try {
            val isEnabled = runBlocking {
                AutofillPreferences(context).isAutofillEnabled.first()
            }

            AutofillLogger.d(TAG, "App-level autofill enabled: $isEnabled")
            isEnabled
        } catch (e: Exception) {
            AutofillLogger.e(TAG, "Error checking app-level settings", e)
            true // 默认假设启用
        }
    }
    
    /**
     * 快速检查服务是否可用
     * 
     * @return true 如果服务已启用且可用
     */
    fun isServiceAvailable(): Boolean {
        return checkSystemEnabled() && checkAppEnabled()
    }
    
    /**
     * 获取自动填充设置的 Intent
     * 用于跳转到系统设置页面
     */
    fun getAutofillSettingsIntent(): android.content.Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                android.content.Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
            } catch (e: Exception) {
                AutofillLogger.e(TAG, "Error creating autofill settings intent", e)
                null
            }
        } else {
            null
        }
    }
}


