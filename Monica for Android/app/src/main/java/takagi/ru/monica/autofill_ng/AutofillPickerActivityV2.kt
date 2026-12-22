package takagi.ru.monica.autofill_ng

import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.ui.components.MonicaSlider as Slider
import takagi.ru.monica.ui.haptic.switchClick

import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch

import takagi.ru.monica.security.launchWithSecureStorage
import takagi.ru.monica.security.showSecureStorageBlocked

import takagi.ru.monica.utils.AppLocaleStringResolver

import takagi.ru.monica.data.passwordProjectKey
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import takagi.ru.monica.ui.animation.AnimationUtils
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import androidx.compose.ui.unit.dp
import kotlinx.parcelize.Parcelize
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.builder.AutofillDatasetBuilder
import takagi.ru.monica.autofill_ng.core.AutofillLogger
import takagi.ru.monica.autofill_ng.ui.*
import takagi.ru.monica.autofill_ng.utils.SmartCopyNotificationHelper
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.GeneratorPreferences
import takagi.ru.monica.data.toSymbolPasswordGeneratorOptions
import takagi.ru.monica.data.GeneratorPreferencesManager
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.isLocalPasswordOwnership
import takagi.ru.monica.data.isLocalOnlyItem
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.addOrReplaceLinkedAppBinding
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.MdbxRepositoryFactory
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.DeveloperVerificationPolicy
import takagi.ru.monica.service.MonicaAccessibilityService
import takagi.ru.monica.ui.theme.MonicaTheme
import androidx.compose.foundation.isSystemInDarkTheme
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.BillingAddressData
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.displayFullName
import takagi.ru.monica.data.model.formatForDisplay
import takagi.ru.monica.data.ThemeMode
import takagi.ru.monica.ui.PasswordListInitialLoadingIndicator
import takagi.ru.monica.ui.base.BaseMonicaActivity
import takagi.ru.monica.ui.screens.AddEditBankCardScreen
import takagi.ru.monica.ui.screens.AddEditBillingAddressScreen
import takagi.ru.monica.ui.screens.AddEditDocumentScreen
import takagi.ru.monica.ui.screens.AddEditPasswordInitialDraft
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.autofill_ng.auth.AutofillGrantContext
import takagi.ru.monica.autofill_ng.auth.AutofillSessionGrants
import takagi.ru.monica.util.TotpGenerator
import takagi.ru.monica.util.PasswordGenerator
import takagi.ru.monica.utils.AppLauncherIconManager
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.utils.decodeKeePassPathForDisplay
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.BillingAddressViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keyguard 风格的全屏自动填充选择器
 * 
 * 特点:
 * - 全屏界面（非 BottomSheet）
 * - 顶部显示捕获的表单数据
 * - 支持搜索和筛选
 * - 支持新建密码
 * - Dropdown 菜单选择操作
 */
class AutofillPickerActivityV2 : BaseMonicaActivity() {
    private val passwordAutofillInFlight = AtomicBoolean(false)
    
    companion object {
        private const val EXTRA_ARGS = "extra_args"
        internal const val EXTRA_EDITOR_INDEX = "monica_editor_index"
        private const val EXTRA_ARGS_BUNDLE = "extra_args_bundle"
        const val EXTRA_MANUAL_MODE = "extra_manual_mode"
        const val EXTRA_MANUAL_TARGET_PACKAGE = "extra_manual_target_package"
        const val EXTRA_IME_MODE = "extra_ime_mode"
        private const val DUPLICATE_LAUNCH_WINDOW_MS = 1500L
        private const val MANUAL_ACCESSIBILITY_RETRY_DELAY_MS = 250L
        private const val MANUAL_ACCESSIBILITY_MAX_ATTEMPTS = 8
        @Volatile
        private var lastLaunchSignature: String? = null
        @Volatile
        private var lastLaunchAtMs: Long = 0L
        
        /**
         * Only framework types cross the PendingIntent boundary. Android 12 may
         * eagerly unpack extras in system_server and discard custom Parcelables.
         */
        fun getIntent(context: Context, args: Args): Intent {
            return Intent(context, AutofillPickerActivityV2::class.java).apply {
                putExtra(EXTRA_ARGS_BUNDLE, Bundle().apply {
                    putString("application_id", args.applicationId)
                    putString("web_domain", args.webDomain)
                    putString("web_scheme", args.webScheme)
                    putBoolean("web_view", args.isWebView)
                    putBoolean("refresh_login_suggestions", args.refreshLoginSuggestions)
                    putString("interaction_id", args.interactionIdentifier)
                    putStringArrayList("aliases", args.interactionIdentifierAliases)
                    putString("captured_username", args.capturedUsername)
                    putString("captured_password", args.capturedPassword)
                    putParcelableArrayList("autofill_ids", args.autofillIds)
                    putStringArrayList("autofill_hints", args.autofillHints)
                    putIntegerArrayList("text_rules", args.textRules)
                    putLongArray("suggested_ids", args.suggestedPasswordIds)
                    putBoolean("save_mode", args.isSaveMode)
                    putString("signature", args.fieldSignatureKey)
                    putBoolean("response_auth", args.responseAuthMode)
                    putBoolean("save_enabled", args.saveEnabled)
                    putBoolean("save_compat", args.saveCompatMode)
                    putBoolean("remember", args.rememberLastFilled)
                })
            }
        }

        internal fun readArgs(intent: Intent): Args? {
            intent.setExtrasClassLoader(Args::class.java.classLoader)
            intent.getBundleExtra(EXTRA_ARGS_BUNDLE)?.let { bundle ->
                @Suppress("DEPRECATION")
                return Args(
                    applicationId = bundle.getString("application_id"),
                    webDomain = bundle.getString("web_domain"),
                    webScheme = bundle.getString("web_scheme"),
                    isWebView = bundle.getBoolean("web_view", false),
                    refreshLoginSuggestions = bundle.getBoolean("refresh_login_suggestions", false),
                    interactionIdentifier = bundle.getString("interaction_id"),
                    interactionIdentifierAliases = bundle.getStringArrayList("aliases"),
                    capturedUsername = bundle.getString("captured_username"),
                    capturedPassword = bundle.getString("captured_password"),
                    autofillIds = bundle.getParcelableArrayList("autofill_ids"),
                    autofillHints = bundle.getStringArrayList("autofill_hints"),
                    textRules = bundle.getIntegerArrayList("text_rules"),
                    suggestedPasswordIds = bundle.getLongArray("suggested_ids"),
                    isSaveMode = bundle.getBoolean("save_mode", false),
                    fieldSignatureKey = bundle.getString("signature"),
                    responseAuthMode = bundle.getBoolean("response_auth", false),
                    saveEnabled = bundle.getBoolean("save_enabled", false),
                    saveCompatMode = bundle.getBoolean("save_compat", false),
                    rememberLastFilled = bundle.getBoolean("remember", true),
                )
            }
            // Accept already-issued intents from the previous contract.
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(EXTRA_ARGS, Args::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(EXTRA_ARGS)
            }
        }
        
        /**
         * 创建测试 Intent（用于开发者调试入口）
         */
        fun getTestIntent(context: Context): Intent {
            val testArgs = Args(
                applicationId = "com.test.autofill",
                webDomain = "example.com",
                capturedUsername = "test_user",
                capturedPassword = null,
                isSaveMode = false
            )
            return getIntent(context, testArgs)
        }

        private fun buildLaunchSignature(args: Args): String {
            val idCount = args.autofillIds?.size ?: 0
            val hintCount = args.autofillHints?.size ?: 0
            val suggestedCount = args.suggestedPasswordIds?.size ?: 0
            return buildString {
                append(args.applicationId.orEmpty())
                append('|')
                append(args.webDomain.orEmpty())
                append('|')
                append(args.interactionIdentifier.orEmpty())
                append('|')
                append(args.fieldSignatureKey.orEmpty())
                append('|')
                append(idCount)
                append('|')
                append(hintCount)
                append('|')
                append(suggestedCount)
                append('|')
                append(args.responseAuthMode)
                append('|')
                append(args.isSaveMode)
            }
        }

        @Synchronized
        private fun shouldSuppressDuplicateLaunch(args: Args): Boolean {
            val now = System.currentTimeMillis()
            val signature = buildLaunchSignature(args)
            val isDuplicate = lastLaunchSignature == signature &&
                now - lastLaunchAtMs <= DUPLICATE_LAUNCH_WINDOW_MS
            lastLaunchSignature = signature
            lastLaunchAtMs = now
            return isDuplicate
        }
    }
    
    @Parcelize
    data class Args(
        val applicationId: String? = null,
        val webDomain: String? = null,
        val webScheme: String? = null,
        val interactionIdentifier: String? = null,
        val interactionIdentifierAliases: ArrayList<String>? = null,
        val capturedUsername: String? = null,
        val capturedPassword: String? = null,
        val autofillIds: ArrayList<AutofillId>? = null,
        val autofillHints: ArrayList<String>? = null,
        val suggestedPasswordIds: LongArray? = null,
        val isSaveMode: Boolean = false,
        val fieldSignatureKey: String? = null,
        val responseAuthMode: Boolean = false,
        val saveEnabled: Boolean = false,
        val saveCompatMode: Boolean = false,
        val rememberLastFilled: Boolean = true,
        val isWebView: Boolean = false,
        val refreshLoginSuggestions: Boolean = false,
        val textRules: ArrayList<Int>? = null,
    ) : Parcelable {
        internal fun isSameRequestAs(other: Args): Boolean =
            applicationId == other.applicationId && webDomain == other.webDomain && webScheme == other.webScheme &&
                interactionIdentifier == other.interactionIdentifier && interactionIdentifierAliases == other.interactionIdentifierAliases &&
                capturedUsername == other.capturedUsername && capturedPassword == other.capturedPassword &&
                autofillIds == other.autofillIds && autofillHints == other.autofillHints && textRules == other.textRules &&
                suggestedPasswordIds.contentEquals(other.suggestedPasswordIds) &&
                fieldSignatureKey == other.fieldSignatureKey && responseAuthMode == other.responseAuthMode &&
                isSaveMode == other.isSaveMode && saveEnabled == other.saveEnabled &&
                saveCompatMode == other.saveCompatMode && rememberLastFilled == other.rememberLastFilled &&
                isWebView == other.isWebView && refreshLoginSuggestions == other.refreshLoginSuggestions

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as Args
            return applicationId == other.applicationId &&
                   webDomain == other.webDomain &&
                   isSaveMode == other.isSaveMode
        }
        override fun hashCode(): Int {
            var result = applicationId?.hashCode() ?: 0
            result = 31 * result + (webDomain?.hashCode() ?: 0)
            result = 31 * result + isSaveMode.hashCode()
            return result
        }
    }

    private sealed class PasswordAutofillPreparation {
        data class Manual(
            val accountValue: String,
            val passwordValue: String
        ) : PasswordAutofillPreparation()

        data class Fill(
            val accountValue: String,
            val filledValues: Map<AutofillId, String>,
            val filledCount: Int,
            val strictFilledCount: Int,
            val fallbackFilledCount: Int,
            val hasOtpHint: Boolean,
            val otpResolved: Boolean,
            val allowAccountInEmailField: Boolean,
            val unmatchedHintPreview: List<String>,
            val usedFallback: Boolean
        ) : PasswordAutofillPreparation()

        data class Cancel(val logMessage: String) : PasswordAutofillPreparation()
    }
    
    private val liveNotificationMode by lazy { intent.getBooleanExtra(LiveFillNotification.EXTRA, false) }
    private val liveNotificationToken by lazy { intent.data.takeIf { liveNotificationMode } }
    private var liveNotificationArgs: Args? = null

    private val args by lazy {
        if (liveNotificationMode) return@lazy liveNotificationArgs ?: Args()
        val supplied = readArgs(intent) ?: Args()
        // Framework requests already carry a scoped result, even when it is empty.
        if (supplied.suggestedPasswordIds != null) supplied else {
            val targetPackage = supplied.applicationId
                ?: intent.getStringExtra(EXTRA_MANUAL_TARGET_PACKAGE)?.trim()?.takeIf { it.isNotEmpty() }
            supplied.copy(applicationId = targetPackage,
                webDomain = supplied.webDomain ?: targetPackage?.takeUnless(AutofillRequestContextPolicy::isKnownBrowser)?.let {
                    takagi.ru.monica.service.BrowserAutofillContextStore.getRecentDomain(it)
                })
        }
    }
    
    private val explicitManualMode by lazy {
        intent.getBooleanExtra(EXTRA_MANUAL_MODE, false)
    }

    private val manualTargetPackage by lazy {
        intent.getStringExtra(EXTRA_MANUAL_TARGET_PACKAGE)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private val imeMode by lazy {
        intent.getBooleanExtra(EXTRA_IME_MODE, false)
    }

    private val manualModeReason by lazy {
        when {
            manualTargetPackage != null -> "active_fill_notification"
            explicitManualMode -> "explicit_manual_extra"
            !args.fieldSignatureKey.isNullOrBlank() -> "framework_context_field_signature"
            !args.applicationId.isNullOrBlank() -> "framework_context_application_id"
            !args.webDomain.isNullOrBlank() -> "framework_context_web_domain"
            args.responseAuthMode -> "framework_context_response_auth"
            args.isSaveMode -> "framework_context_save_mode"
            args.autofillIds.isNullOrEmpty() -> "no_framework_context_and_no_ids"
            else -> "autofill_ids_present"
        }
    }

    // 手动模式：仅在明确的手动入口中启用。
    // 某些系统/应用链路会丢失 AutofillId，但仍然属于真实的自动填充请求，
    // 这类场景不能退化成手动模式，否则会导致来源显示错误且无法标记非自动填充。
    private val isManualMode by lazy {
        if (explicitManualMode) {
            true
        } else {
            val hasFrameworkAutofillContext =
                !args.fieldSignatureKey.isNullOrBlank() ||
                    !args.applicationId.isNullOrBlank() ||
                    !args.webDomain.isNullOrBlank() ||
                    args.responseAuthMode ||
                    args.isSaveMode
            !hasFrameworkAutofillContext && args.autofillIds.isNullOrEmpty()
        }
    }
    

    
    // attachBaseContext 已由 BaseMonicaActivity 统一处理
    
    private var identityEnhancementEnabled by mutableStateOf(false)
    private var identityResultDelivered = false
    private val identityScope by lazy { IdentityAutofillContinuation.scope(intent, args) }
    private val identityClientState by lazy { intent.getBundleExtra(AutofillManager.EXTRA_CLIENT_STATE) }

    private fun isIdentityContinuation(item: SecureItem): Boolean = identityEnhancementEnabled &&
        !liveNotificationMode && !isManualMode && canPublishCredentials() &&
        IdentityAutofillContinuation.matches(identityClientState, identityScope, item)

    private fun attachIdentityContinuation(result: Intent, item: SecureItem) {
        if (identityEnhancementEnabled && !liveNotificationMode && !isManualMode && canPublishCredentials()) {
            IdentityAutofillContinuation.remember(identityScope, item)?.let {
                result.putExtra(AutofillManager.EXTRA_CLIENT_STATE, it)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState) // BaseMonicaActivity 已调用 enableEdgeToEdge()
        if (liveNotificationMode) {
            liveNotificationArgs = LiveFillNotification.claim(this, liveNotificationToken, savedInstanceState != null)
            if (liveNotificationArgs == null) {
                android.widget.Toast.makeText(this, R.string.autofill_active_fill_target_unavailable,
                    android.widget.Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }
        if (liveNotificationMode) lifecycleScope.launch {
            while (LiveFillNotification.isCurrent(this@AutofillPickerActivityV2, liveNotificationToken)) delay(1_000)
            if (!fillContinuationIssued && !isFinishing) finish()
        }
        entrySettings = takagi.ru.monica.security.ForegroundEntrySettings(lifecycle)
        launchWithSecureStorage { onSecureCreate(savedInstanceState) }
    }

    private lateinit var entrySettings: takagi.ru.monica.security.ForegroundEntrySettings

    private fun onSecureCreate(savedInstanceState: Bundle?) {
        AutofillLogger.initialize(applicationContext)
        val launchedFromAutofillFramework = !args.autofillIds.isNullOrEmpty()
        // Restoring this Activity continues its request; only a new launch is a duplicate.
        // Authentication is still recomputed below from the current target grant.
        if (savedInstanceState == null && !launchedFromAutofillFramework && shouldSuppressDuplicateLaunch(args)) {
            suppressedDuplicatePicker = true
            AutofillLogger.w("PICKER", "Suppress duplicate picker launch within ${DUPLICATE_LAUNCH_WINDOW_MS}ms")
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
        // Opening another explicit picker replaces any earlier delayed fill.
        ManualFillContinuation.revokeAll()
        NativeAutofillAction.revokeAll()
        val idCount = args.autofillIds?.size ?: 0
        val hintCount = args.autofillHints?.size ?: 0
        val suggestedCount = args.suggestedPasswordIds?.size ?: 0
        AutofillLogger.i(
            "PICKER",
            "Picker opened: saveMode=${args.isSaveMode}, responseAuth=${args.responseAuthMode}, ids=$idCount, hints=$hintCount",
            metadata = mapOf(
                "sdk" to Build.VERSION.SDK_INT,
                "device" to "${Build.MANUFACTURER}/${Build.MODEL}",
                "manualMode" to isManualMode,
                "manualReason" to manualModeReason,
                "manualExtra" to explicitManualMode,
                "launchedFromFramework" to launchedFromAutofillFramework,
                "idCount" to idCount,
                "hintCount" to hintCount,
                "suggestedCount" to suggestedCount,
                "hintPreview" to (args.autofillHints?.take(6)?.joinToString(",") ?: "none"),
                "applicationId" to (args.applicationId ?: "none"),
                "webDomain" to (args.webDomain ?: "none"),
                "responseAuth" to args.responseAuthMode,
                "saveMode" to args.isSaveMode,
                "interactionIdPresent" to !args.interactionIdentifier.isNullOrBlank(),
                "fieldSignaturePresent" to !args.fieldSignatureKey.isNullOrBlank()
            )
        )
        if (!explicitManualMode && idCount == 0) {
            AutofillLogger.w(
                "PICKER",
                "Opened without AutofillId in non-manual entry path",
                metadata = mapOf(
                    "hintCount" to hintCount,
                    "responseAuth" to args.responseAuthMode,
                    "applicationId" to (args.applicationId ?: "none"),
                    "webDomain" to (args.webDomain ?: "none"),
                    "fieldSignaturePresent" to !args.fieldSignatureKey.isNullOrBlank(),
                    "manualReason" to manualModeReason,
                )
            )
        }
        if (hintCount > 0 && idCount != hintCount) {
            AutofillLogger.w(
                "PICKER",
                "Autofill IDs and hints size mismatch",
                metadata = mapOf("idCount" to idCount, "hintCount" to hintCount)
            )
        }
        
        lifecycleScope.launch {
            AutofillPreferences(applicationContext).isIdentityEnhancementEnabled.collect {
                identityEnhancementEnabled = it
            }
        }
        val entryGeneration = SecurityManager.dataReadGeneration.value
        lifecycleScope.launch {
            if (!isManualMode && !args.isSaveMode &&
                isAutofillRequestBlocked(applicationContext, args.fieldSignatureKey)
            ) {
                finishBlockedAutofillRequest(args.autofillIds.orEmpty())
                return@launch
            }
            try {
                val delivered = entrySettings.deliver(settingsManager.settingsFlow,
                    isCurrent = { !requestRevoked && !isFinishing && !isDestroyed &&
                        SecurityManager.dataReadGeneration.value == entryGeneration },
                    onReady = ::showPickerContent)
                if (!delivered && !isChangingConfigurations && !isDestroyed) {
                    setResult(Activity.RESULT_CANCELED)
                    finish()
                }
            } catch (failure: takagi.ru.monica.security.SecureStorageUnavailableException) {
                showSecureStorageBlocked(takagi.ru.monica.security.SecureStartupResult.Blocked(failure))
            }
        }
    }

    private fun showPickerContent(startupSettings: takagi.ru.monica.data.AppSettings) {
        val database = PasswordDatabase.getDatabase(applicationContext)
        val securityManager = SecurityManager(applicationContext)
        val repository = PasswordRepository(
            passwordEntryDao = database.passwordEntryDao(),
            categoryDao = database.categoryDao(),
            mdbxRepository = MdbxRepositoryFactory.create(applicationContext, database, securityManager),
        )
        val localKeePassDao = database.localKeePassDatabaseDao()
        // settingsManager 已由 BaseMonicaActivity 初始化
        val localSettingsManager = settingsManager
        val generatorPreferencesManager = GeneratorPreferencesManager(applicationContext)

        SessionManager.updateAutoLockTimeout(startupSettings.autoLockMinutes)
        
        // Reuse only this target's autofill grant; do not write the main app session.
        val developerBypass = DeveloperVerificationPolicy.bypassesIdentityVerification(startupSettings)
        if (developerBypass) {
            securityManager.unlockVaultForDeveloperBypass(startupSettings.autoLockMinutes)
        }
        val grantContext = AutofillGrantContext(
            args.applicationId.orEmpty(), args.webDomain, args.interactionIdentifier, args.fieldSignatureKey,
        )
        val initialReadGeneration = SecurityManager.dataReadGeneration.value
        val grantActive = startupSettings.autofillKeepUnlocked && AutofillSessionGrants.isGranted(grantContext)
        val canOpenPicker = developerBypass || grantActive
        
        setContent {
            val generatorPreferences by produceState<GeneratorPreferences?>(initialValue = null) {
                value = withContext(Dispatchers.IO) { generatorPreferencesManager.load() }
            }
            // 读取截图保护设置（截图保护已由 BaseMonicaActivity 统一处理）
            val settings by localSettingsManager.settingsFlow.collectAsState(
                initial = startupSettings
            )
            
            // 获取 KeePass 数据库列表
            val keepassDatabases by localKeePassDao.getAllDatabases().collectAsState(initial = emptyList())
            
            val isSystemInDarkTheme = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            MonicaTheme(
                darkTheme = darkTheme,
                oledPureBlackEnabled = settings.oledPureBlackEnabled,
                colorScheme = settings.colorScheme,
                customPrimaryColor = settings.customPrimaryColor,
                customSecondaryColor = settings.customSecondaryColor,
                customTertiaryColor = settings.customTertiaryColor,
                customNeutralColor = settings.customNeutralColor,
                customNeutralVariantColor = settings.customNeutralVariantColor
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    takagi.ru.monica.ui.LocalHapticFeedbackStrength provides settings.hapticFeedbackStrength,
                    takagi.ru.monica.ui.LocalHapticFeedbackEnabled provides settings.hapticFeedbackEnabled,
                    takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides !settings.reduceAnimations,
                ) {
                AutofillPickerContent(
                    args = args,
                    isIdentityContinuation = ::isIdentityContinuation,
                    repository = repository,
                    securityManager = securityManager,
                    keepassDatabases = keepassDatabases,
                    generatorPreferences = generatorPreferences,
                    canSkipVerification = canOpenPicker,
                    initialReadGeneration = initialReadGeneration,
                    // Opening the vault picker always verifies identity, including
                    // when quick suggestion verification is disabled in settings.
                    requireAuthentication = DeveloperVerificationPolicy.requiresIdentityVerification(settings) && !grantActive,
                    iconCardsEnabled = settings.iconCardsEnabled,
                    isManualMode = isManualMode,
                    liveNotificationMode = liveNotificationMode,
                    notificationEntry = liveNotificationMode || manualTargetPackage != null,
                    showTargetContextInManualMode = imeMode,
                    manualModeReason = manualModeReason,
                    onAutofillRequested = ::handleAutofill,
                    onAccessibilityFillRequested = ::handleAccessibilityFill,
                    onAutofillBankCard = ::handleBankCardAutofill,
                    onAutofillDocument = ::handleDocumentAutofill,
                    onAutofillBillingAddress = ::handleBillingAddressAutofill,
                    onFillGeneratedPassword = ::handleGeneratedPasswordFill,
                    onCopyGeneratedPassword = { value -> rememberGeneratedPassword(value) { copyToClipboard(getString(R.string.autofill_password), value, true) } },
                    onCopy = ::copyToClipboard,
                    canPublishCredentials = ::canPublishCredentials,
                    passwordSourceFor = ::authorizedPasswordSource,
                    onClose = close@ {
                        // Finishing invalidates the UI source too. Its final recomposition
                        // must not cancel the already-issued return to the selected app.
                        // The continuation independently rechecks lock/request generations.
                        if (fillContinuationIssued && isFinishing) return@close
                        ManualFillContinuation.revokeAll()
                        NativeAutofillAction.revokeAll()
                        if (isChangingConfigurations) {
                            // The old password UI cancels its work on ON_STOP. Finishing here
                            // would also finish the replacement Activity's shared result target.
                            AutofillLogger.d("PICKER", "Verification cancelled during recreation; keeping replacement request")
                        } else {
                            setResult(Activity.RESULT_CANCELED)
                            finish()
                        }
                    },
                    onMarkAsNonAutofill = { markCurrentFieldAsNonAutofill() },
                    onSmartCopy = { password, usernameFirst, generation ->
                        handleSmartCopy(password, usernameFirst, generation, securityManager)
                    },
                )
                }
            }
        }
    }

    override fun shouldEnforceSharedSessionLock(): Boolean {
        return false
    }

    private fun markCurrentFieldAsNonAutofill() {
        val editor = intent.getIntExtra(EXTRA_EDITOR_INDEX, -1)
        val editorId = args.autofillIds?.getOrNull(editor)
        val signatureKey = args.fieldSignatureKey?.trim()?.lowercase().orEmpty()
        if (signatureKey.isBlank()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
        lifecycleScope.launch {
            val marked = runCatching {
                AutofillPreferences(applicationContext).markFieldSignatureBlocked(
                    signatureKey = signatureKey,
                    packageName = args.applicationId,
                    webDomain = args.webDomain,
                    hints = args.autofillHints?.getOrNull(editor)?.let(::listOf) ?: args.autofillHints.orEmpty(),
                )
            }.onFailure { error ->
                AutofillLogger.e("PICKER", "Failed to block field signature", error)
            }
            if (marked.isSuccess) {
                LiveFillNotification.clearForField(applicationContext, signatureKey)
                finishBlockedAutofillRequest(editorId?.let(::listOf) ?: args.autofillIds.orEmpty())
            } else {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }
    }

    private var requestRevoked = false
    private var fillContinuationIssued = false
    private var suppressedDuplicatePicker = false
    private var nativePasswordSource: AutofillPasswordSource? = null
    private var nativeSourceGeneration = Long.MIN_VALUE
    private var nativeSourceFreshVerification = false
    private var nativeSourceScope: AutofillScope = AutofillScope.All
    private var nativeSourceScopeRevision = Int.MIN_VALUE

    // Called only after this picker request passes its existing verification gate.
    private fun authorizedPasswordSource(generation: Long, freshVerification: Boolean, scope: AutofillScope, scopeRevision: Int): AutofillPasswordSource {
        if (nativePasswordSource == null || nativeSourceGeneration != generation ||
            nativeSourceFreshVerification != freshVerification || nativeSourceScope != scope ||
            nativeSourceScopeRevision != scopeRevision) {
            nativePasswordSource?.clear()
            nativeSourceGeneration = generation
            nativeSourceFreshVerification = freshVerification
            nativeSourceScope = scope
            nativeSourceScopeRevision = scopeRevision
            nativePasswordSource = AutofillPasswordSource(applicationContext,
                SecurityManager(applicationContext), generation, ::canPublishCredentials,
                allowLockedDatabases = freshVerification)
        }
        return requireNotNull(nativePasswordSource)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !fillContinuationIssued) LiveFillNotification.close(this, liveNotificationToken)
        if (!isChangingConfigurations && !fillContinuationIssued && !suppressedDuplicatePicker) {
            ManualFillContinuation.revokeAll()
            NativeAutofillAction.revokeAll()
        }
        if (nativePasswordSource != null && !isChangingConfigurations) {
            requestRevoked = true
            nativePasswordSource?.clear()
            if (!isFinishing) {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations && !identityResultDelivered) IdentityAutofillContinuation.clear()
        if (!isChangingConfigurations && !fillContinuationIssued) LiveFillNotification.close(this, liveNotificationToken)
        nativePasswordSource?.clear()
        nativePasswordSource = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val newArgs = readArgs(intent)
        val sameTarget = liveNotificationToken == intent.data.takeIf { intent.getBooleanExtra(LiveFillNotification.EXTRA, false) } &&
            newArgs != null && args.isSameRequestAs(newArgs) &&
            explicitManualMode == intent.getBooleanExtra(EXTRA_MANUAL_MODE, false) &&
            manualTargetPackage == intent.getStringExtra(EXTRA_MANUAL_TARGET_PACKAGE) &&
            imeMode == intent.getBooleanExtra(EXTRA_IME_MODE, false)
        setIntent(intent)
        if (!sameTarget) {
            ManualFillContinuation.revokeAll()
            NativeAutofillAction.revokeAll()
            requestRevoked = true
            // Lazy args and prewarmed fill maps belong to the old field IDs. A new
            // request must get a fresh UI and fresh authentication/selection state.
            lifecycleScope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.cancel() }
            lastLaunchSignature = null
            recreate()
            return
        }
        AutofillLogger.w(
            "PICKER",
            "onNewIntent received while picker is active; reusing current instance",
            metadata = mapOf(
                "newIdCount" to (newArgs?.autofillIds?.size ?: 0),
                "newHintCount" to (newArgs?.autofillHints?.size ?: 0),
                "newSuggestedCount" to (newArgs?.suggestedPasswordIds?.size ?: 0),
                "newSaveMode" to (newArgs?.isSaveMode ?: false),
                "newResponseAuth" to (newArgs?.responseAuthMode ?: false)
            )
        )
    }
    
    private suspend fun handleSmartCopy(selected: PasswordEntry, usernameFirst: Boolean, generation: Long, securityManager: SecurityManager) {
        val source = nativePasswordSource ?: return
        val password = source.resolve(selected) ?: return
        val values = takagi.ru.monica.security.BoundedSecureDataRead.read(securityManager, generation) {
            val account = AccountFillPolicy.resolveAccountIdentifier(password, securityManager)
            ensureActive()
            account to AutofillSecretResolver.resolvePasswordOrNull(
            securityManager = securityManager,
            entry = password,
            logTag = "AutofillPickerV2",
        )
        } ?: return
        if (!securityManager.isDataReadCurrent(generation) || !canPublishCredentials() || !source.isCurrent(password)) return
        val (accountValue, decryptedPassword) = values
        if (decryptedPassword.isNullOrBlank()) {
            android.util.Log.w("AutofillPickerV2", "Smart copy skipped: password decryption unavailable")
            android.widget.Toast.makeText(
                this,
                R.string.autofill_copy_password_unavailable,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (usernameFirst && accountValue.isBlank()) {
            android.util.Log.w("AutofillPickerV2", "Smart copy skipped: account identifier unavailable")
            android.widget.Toast.makeText(
                this,
                R.string.autofill_copy_account_unavailable,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (!usernameFirst && accountValue.isBlank()) {
            copyToClipboard(getString(R.string.autofill_password), decryptedPassword, true)
            android.widget.Toast.makeText(
                this,
                R.string.autofill_copy_account_unavailable,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        
        if (AutofillPasswordSource.isNative(password)) {
            val selection = source.selection(password) ?: return
            val action = NativeAutofillAction.create(selection, manualTargetPackage ?: args.applicationId, args.webDomain)
            val queued = SmartCopyNotificationHelper.copyAndQueueNative(this, action, usernameFirst) {
                canPublishCredentials() && source.isCurrent(password)
            }
            if (queued) {
                fillContinuationIssued = true
                android.widget.Toast.makeText(this, if (usernameFirst) R.string.username_copied
                    else R.string.password_copied, android.widget.Toast.LENGTH_SHORT).show()
                setResult(Activity.RESULT_CANCELED)
                finish()
            } else android.widget.Toast.makeText(this, R.string.smart_copy_notification_unavailable,
                android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val queued = if (usernameFirst) {
            // Copy username first, queue password for notification
            val result = SmartCopyNotificationHelper.copyAndQueueNext(
                context = this,
                firstValue = accountValue,
                firstLabel = getString(R.string.autofill_username),
                secondValue = decryptedPassword,
                secondLabel = getString(R.string.autofill_password)
            )
            android.widget.Toast.makeText(this, R.string.username_copied, android.widget.Toast.LENGTH_SHORT).show()
            result
        } else {
            // Copy password first, queue username for notification
            val result = SmartCopyNotificationHelper.copyAndQueueNext(
                context = this,
                firstValue = decryptedPassword.orEmpty(),
                firstLabel = getString(R.string.autofill_password),
                secondValue = accountValue,
                secondLabel = getString(R.string.autofill_username)
            )
            android.widget.Toast.makeText(this, R.string.password_copied, android.widget.Toast.LENGTH_SHORT).show()
            result
        }
        
        if (queued) {
            // Close the picker only when queued action is available.
            setResult(Activity.RESULT_CANCELED)
            finish()
        } else {
            android.widget.Toast.makeText(
                this,
                R.string.smart_copy_notification_unavailable,
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
        

    
    private fun handleAccessibilityFill(selected: PasswordEntry, generation: Long) {
        if (liveNotificationMode) { handleAutofill(selected, false, generation); return }
        if (!MonicaAccessibilityService.isCredentialFillAvailable(applicationContext)) {
            android.widget.Toast.makeText(this, R.string.autofill_accessibility_setup_message,
                android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (!passwordAutofillInFlight.compareAndSet(false, true)) return
        lifecycleScope.launch {
            try {
                // This explicit action is independent of framework IDs and manual-mode routing.
                val manager = SecurityManager(applicationContext)
                val source = nativePasswordSource ?: return@launch
                val password = source.resolve(selected) ?: return@launch
                val credentials = takagi.ru.monica.security.BoundedSecureDataRead.read(manager, generation) {
                    val account = AccountFillPolicy.resolveAccountIdentifier(password, manager)
                    ensureActive()
                    account to AutofillSecretResolver.resolvePasswordOrNull(manager, password, "AutofillPickerV2")
                } ?: return@launch
                if (!manager.isDataReadCurrent(generation) || !canPublishCredentials() || !source.isCurrent(password)) return@launch
                if (credentials.second.isNullOrBlank()) {
                    android.widget.Toast.makeText(this@AutofillPickerActivityV2,
                        R.string.autofill_copy_password_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (scheduleManualAccessibilityFill(credentials.first, credentials.second.orEmpty(),
                        expectedTargetPackage = manualTargetPackage ?: args.applicationId,
                        allowClipboardFallback = false,
                        credentialWebsite = password.website,
                        nativeSelection = source.selection(password),
                        nativeCredential = AutofillPasswordSource.isNative(password))) {
                    finish()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AutofillLogger.e("PICKER", "Accessibility fill failed", e)
                android.widget.Toast.makeText(this@AutofillPickerActivityV2,
                    R.string.autofill_active_fill_target_unavailable, android.widget.Toast.LENGTH_LONG).show()
            } finally {
                if (!isFinishing) passwordAutofillInFlight.set(false)
            }
        }
    }

    private fun handleAutofill(selected: PasswordEntry, forceAddUri: Boolean, generation: Long) {
        if (!passwordAutofillInFlight.compareAndSet(false, true)) {
            AutofillLogger.d("PICKER", "Ignore duplicate password autofill tap while result is in flight")
            return
        }

        lifecycleScope.launch {
            try {
                val source = nativePasswordSource ?: return@launch
                var password = source.resolve(selected) ?: run {
                    android.widget.Toast.makeText(this@AutofillPickerActivityV2,
                        R.string.keepass_native_load_failed, android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (!args.autofillIds.isNullOrEmpty() && !AutofillHostPolicy.allowsBrowserSuggestion(
                        args.applicationId.orEmpty(), args.webDomain, args.webScheme, password.website)) {
                    android.widget.Toast.makeText(this@AutofillPickerActivityV2,
                        R.string.autofill_active_fill_target_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val preparation = preparePasswordAutofill(password, generation)
                if (preparation !is PasswordAutofillPreparation.Cancel && forceAddUri &&
                    !source.saveUriBinding(password, args.applicationId, args.webDomain)) {
                    android.widget.Toast.makeText(this@AutofillPickerActivityV2,
                        R.string.save_failed, android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (preparation !is PasswordAutofillPreparation.Cancel && forceAddUri && AutofillPasswordSource.isNative(password)) {
                    // Our URI patch changes the file revision. Only that patch's fields may differ
                    // when issuing a delayed action; any other change requires another selection.
                    val refreshed = source.load().firstOrNull { it.id == password.id } ?: return@launch
                    if (refreshed.copy(website = password.website, appPackageName = password.appPackageName,
                            appName = password.appName, updatedAt = password.updatedAt) != password) return@launch
                    password = refreshed
                }
                if (!source.isCurrent(password)) return@launch
                if (!SecurityManager(applicationContext).isDataReadCurrent(generation) || !canPublishCredentials()) return@launch
                when (preparation) {
                    is PasswordAutofillPreparation.Cancel -> {
                        android.util.Log.w("AutofillPickerV2", preparation.logMessage)
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    }
                    is PasswordAutofillPreparation.Manual -> {
                        if (scheduleManualAccessibilityFill(preparation.accountValue, preparation.passwordValue,
                                credentialWebsite = password.website,
                                nativeSelection = source.selection(password),
                                nativeCredential = AutofillPasswordSource.isNative(password))) {
                            finish()
                            return@launch
                        }
                        if (AutofillPasswordSource.isNative(password)) {
                            val selection = source.selection(password) ?: return@launch
                            val action = NativeAutofillAction.create(selection, manualTargetPackage ?: args.applicationId, args.webDomain)
                            val queued = SmartCopyNotificationHelper.copyAndQueueNative(this@AutofillPickerActivityV2,
                                action, usernameFirst = false) { canPublishCredentials() && source.isCurrent(password) }
                            fillContinuationIssued = queued
                            if (!queued) android.widget.Toast.makeText(this@AutofillPickerActivityV2,
                                R.string.smart_copy_notification_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                            finish()
                        } else copyManualCredentialFallback(preparation.accountValue, preparation.passwordValue)
                    }
                    is PasswordAutofillPreparation.Fill -> {
                        val autofillIds = args.autofillIds.orEmpty()
                        val hints = args.autofillHints
                        AutofillLogger.i(
                            "PICKER",
                            "Auth strict mapping diagnostics",
                            metadata = mapOf(
                                "idCount" to autofillIds.size,
                                "hintCount" to (hints?.size ?: 0),
                                "strictFilledCount" to preparation.strictFilledCount,
                                "hasOtpHint" to preparation.hasOtpHint,
                                "otpResolved" to preparation.otpResolved,
                                "allowAccountInEmailField" to preparation.allowAccountInEmailField,
                                "unmatchedHintPreview" to if (preparation.unmatchedHintPreview.isEmpty()) {
                                    "none"
                                } else {
                                    preparation.unmatchedHintPreview.joinToString(",")
                                },
                            )
                        )

                        if (preparation.usedFallback) {
                            AutofillLogger.i(
                                "PICKER",
                                "Auth fallback mapping diagnostics",
                                metadata = mapOf(
                                    "idCount" to autofillIds.size,
                                    "hintCount" to (hints?.size ?: 0),
                                    "fallbackFilledCount" to preparation.fallbackFilledCount,
                                    "strictFilledCount" to preparation.strictFilledCount,
                                )
                            )
                        }

                        android.util.Log.i(
                            "AutofillPickerV2",
                            "Autofill auth result prepared: filledCount=${preparation.filledCount}, ids=${autofillIds.size}, " +
                                "hints=${hints?.joinToString(",") ?: "none"}, passwordId=${password.id}"
                        )
                        AutofillLogger.i(
                            "PICKER",
                            "Auth result prepared: filled=${preparation.filledCount}, ids=${autofillIds.size}, passwordId=${password.id}, hints=${hints?.joinToString(",") ?: "none"}"
                        )

                        val prepared = buildResultDataset(
                            title = password.title.ifBlank { getString(R.string.autofill_manual_entry_title) },
                            subtitle = preparation.accountValue.ifBlank {
                                args.webDomain
                                    ?: args.applicationId
                                    ?: getString(R.string.app_name)
                            },
                            filledValues = preparation.filledValues,
                        ) ?: run { setResult(Activity.RESULT_CANCELED); finish(); return@launch }
                        val authResult: Parcelable = if (args.responseAuthMode) {
                            buildPickerResponse(prepared.dataset)
                        } else {
                            prepared.dataset
                        }
                        val resultIntent = Intent().apply {
                            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, authResult)
                        }

                        android.util.Log.i(
                            "AutofillPickerV2",
                            "Returning authentication result to framework: mode=${if (args.responseAuthMode) "fill_response" else "dataset"}"
                        )
                        AutofillLogger.i(
                            "PICKER",
                            "Returning auth result: mode=${if (args.responseAuthMode) "fill_response" else "dataset"}, passwordId=${password.id}"
                        )
                        val selected = source.selection(password)
                        val filledPassword = hints.orEmpty().withIndex().any { (i, hint) ->
                            hint.equals("password", true) && autofillIds.getOrNull(i) in prepared.values
                        }
                        if (!deliverAutofillResult(resultIntent, prepared.values, selected,
                                expectedEntry = password, onFilled = {
                                    launchPasswordAutofillSideEffects(password)
                                    if (filledPassword && !preparation.hasOtpHint) {
                                        AutofillOtpActions.launchAfterFill(applicationContext, password.id, selected, generation)
                                    }
                                })) return@launch
                        finish()
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AutofillLogger.e("PICKER", "Password autofill failed", e)
                setResult(Activity.RESULT_CANCELED)
                finish()
            } finally {
                if (!isFinishing) {
                    passwordAutofillInFlight.set(false)
                }
            }
        }
    }

    private suspend fun preparePasswordAutofill(
        password: PasswordEntry,
        generation: Long,
    ): PasswordAutofillPreparation {
        val securityManager = SecurityManager(applicationContext)
        return takagi.ru.monica.security.BoundedSecureDataRead.read<PasswordAutofillPreparation>(securityManager, generation) {
        val accountValue = AccountFillPolicy.resolveAccountIdentifier(password, securityManager)
        val fillEmailWithAccount = AccountFillPolicy.shouldFillEmailWithAccount(applicationContext)
        ensureActive()
        val hints = args.autofillHints
        val hasPasswordTarget = hints?.any(AutofillPasswordRolePolicy::isStoredPasswordHint) == true
        val decryptedPassword = if (isManualMode || hasPasswordTarget) AutofillSecretResolver.resolvePasswordOrNull(
            securityManager = securityManager, entry = password, logTag = "AutofillPickerV2",
        ) else null
        if ((isManualMode || hasPasswordTarget) && decryptedPassword.isNullOrBlank()) {
            return@read PasswordAutofillPreparation.Cancel(
                logMessage = "Autofill canceled: password decryption unavailable"
            )
        }

        if (isManualMode) {
            return@read PasswordAutofillPreparation.Manual(
                accountValue = accountValue,
                passwordValue = decryptedPassword.orEmpty()
            )
        }

        val autofillIds = args.autofillIds
        if (autofillIds.isNullOrEmpty()) {
            return@read PasswordAutofillPreparation.Cancel(
                logMessage = "Autofill canceled: no AutofillId target"
            )
        }

        val filledValues = linkedMapOf<AutofillId, String>()
        val normalizedHints = hints.orEmpty().map { it.trim().lowercase() }
        val hasOtpHint = normalizedHints.any { isOtpHint(it) }
        val selectedOtpCode = if (hasOtpHint) {
            // This bridge runs only on the dedicated bounded worker. It retains the slot
            // while the existing suspend DAO/OTP path completes, including native key reads.
            runBlocking { generateOtpCodeForPassword(password) }
        } else {
            null
        }
        val hasUsernameHint = normalizedHints.any {
            it == EnhancedAutofillStructureParserV2.FieldHint.USERNAME.name.lowercase() || it.contains("username")
        }
        val hasPhoneHint = normalizedHints.any {
            it == EnhancedAutofillStructureParserV2.FieldHint.PHONE_NUMBER.name.lowercase() ||
                it.contains("phone") ||
                it.contains("mobile") ||
                it.contains("tel")
        }
        val hasEmailHint = normalizedHints.any {
            it == EnhancedAutofillStructureParserV2.FieldHint.EMAIL_ADDRESS.name.lowercase() || it.contains("email")
        }
        val hasAccountHint = hasUsernameHint || hasPhoneHint
        val allowAccountInEmailField =
            fillEmailWithAccount || accountValue.contains("@") || (!hasAccountHint && hasEmailHint)
        var filledCount = 0
        var strictFilledCount = 0
        var fallbackFilledCount = 0
        val unmatchedHintPreview = mutableListOf<String>()
        autofillIds.forEachIndexed { index, autofillId ->
            val normalizedHint = hints?.getOrNull(index)?.trim()?.lowercase().orEmpty()
            val value = when {
                AutofillPasswordRolePolicy.isNewPasswordHint(normalizedHint) -> null
                isOtpHint(normalizedHint) -> selectedOtpCode
                AutofillPasswordRolePolicy.isStoredPasswordHint(normalizedHint) -> decryptedPassword
                else -> AutofillAccountValues.resolve(normalizedHint, accountValue, allowAccountInEmailField)
            }
            if (value != null) {
                filledValues[autofillId] = value
                filledCount++
                strictFilledCount++
            } else if (unmatchedHintPreview.size < 6) {
                unmatchedHintPreview += if (normalizedHint.isBlank()) "(blank)" else normalizedHint
            }
        }

        var usedFallback = false
        if (filledCount == 0 && autofillIds.size == 1 && hints?.singleOrNull().isNullOrBlank() && accountValue.isNotBlank()) {
            filledValues[autofillIds.first()] = accountValue
            filledCount = 1
            fallbackFilledCount = 1
            usedFallback = true
        }

        if (filledCount == 0) {
            return@read PasswordAutofillPreparation.Cancel(
                logMessage = "No credential value resolved after controlled fallback"
            )
        }

        PasswordAutofillPreparation.Fill(
            accountValue = accountValue,
            filledValues = filledValues,
            filledCount = filledCount,
            strictFilledCount = strictFilledCount,
            fallbackFilledCount = fallbackFilledCount,
            hasOtpHint = hasOtpHint,
            otpResolved = !selectedOtpCode.isNullOrBlank(),
            allowAccountInEmailField = allowAccountInEmailField,
            unmatchedHintPreview = unmatchedHintPreview,
            usedFallback = usedFallback
        )
        } ?: PasswordAutofillPreparation.Cancel("Credential read unavailable")
    }

    private fun rememberGeneratedPassword(password: String, afterSave: (() -> Unit)? = null) {
        if (password.isBlank() || !canPublishCredentials()) return
        val generation = SecurityManager.dataReadGeneration.value
        lifecycleScope.launch {
            try {
                takagi.ru.monica.data.PasswordHistoryManager(applicationContext).addHistory(
                    password, args.applicationId.orEmpty(), args.webDomain.orEmpty())
                if (canPublishCredentials() && SecurityManager.dataReadGeneration.value == generation) afterSave?.invoke()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.widget.Toast.makeText(this@AutofillPickerActivityV2, R.string.save_failed,
                    android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleGeneratedPasswordFill(password: String) {
        rememberGeneratedPassword(password) { returnGeneratedPasswordFill(password) }
    }

    private fun returnGeneratedPasswordFill(generatedPassword: String) {
        val password = generatedPassword
        if (password.isBlank()) return

        if (isManualMode) {
            if (scheduleManualAccessibilityFill("", password, preferPasswordField = true)) {
                finish()
                return
            }
            copyToClipboard(getString(R.string.autofill_password), password, true)
            finish()
            return
        }

        val autofillIds = args.autofillIds
        if (autofillIds.isNullOrEmpty()) {
            if (scheduleManualAccessibilityFill("", password, preferPasswordField = true)) {
                finish()
            } else {
                copyToClipboard(getString(R.string.autofill_password), password, true)
                finish()
            }
            return
        }

        val filledValues = buildGeneratedPasswordFillValues(
            autofillIds = autofillIds,
            hints = args.autofillHints,
            password = password
        )
        if (filledValues.isEmpty()) {
            copyToClipboard(getString(R.string.autofill_password), password, true)
            android.widget.Toast.makeText(
                this,
                R.string.password_copied,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        val prepared = buildResultDataset(
            title = getString(R.string.autofill_generated_password_title),
            subtitle = args.webDomain
                ?: args.applicationId
                ?: getString(R.string.app_name),
            filledValues = filledValues
        ) ?: run { setResult(Activity.RESULT_CANCELED); finish(); return }
        val authResult: Parcelable = if (args.responseAuthMode) {
            buildPickerResponse(prepared.dataset)
        } else {
            prepared.dataset
        }
        val resultIntent = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, authResult)
        }
        AutofillLogger.i(
            "PICKER",
            "Returning generated password autofill: filled=${filledValues.size}, ids=${autofillIds.size}"
        )
        if (deliverAutofillResult(resultIntent, prepared.values)) finish()
    }

    private fun deliverAutofillResult(result: Intent, values: Map<AutofillId, String>,
        selection: NativeAutofillSelection? = null, expectedEntry: PasswordEntry? = null,
        walletValidation: LiveFillValidation? = null, onFilled: () -> Unit = {}): Boolean {
        if (!liveNotificationMode) { setResult(Activity.RESULT_OK, result); onFilled(); return true }
        if (!canPublishCredentials()) return false
        val app = applicationContext
        val action = selection?.let { NativeAutofillAction.create(it, args.applicationId, args.webDomain, ttlMillis = 10_000) }
        val lockVersions = takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.value.toMap()
        val queued = LiveFillNotification.enqueue(app, liveNotificationToken, values, onFilled) { authorized ->
            val current = { authorized() && lockVersions == takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.value }
            if (!current()) false
            else if (walletValidation != null) walletValidation.validate(current) && current()
            else if (action != null) action.resolve(app)?.let {
                it.username == expectedEntry?.username && it.password == expectedEntry?.password && current()
            } == true
            else if (expectedEntry != null) withContext(Dispatchers.IO) {
                val db = PasswordDatabase.getDatabase(app)
                val nativeOwner = expectedEntry.keepassDatabaseId?.let { db.localKeePassDatabaseDao().getDatabaseById(it) }
                nativeOwner == null && expectedEntry.mdbxDatabaseId == null &&
                    db.passwordEntryDao().getPasswordEntryById(expectedEntry.id) == expectedEntry && current()
            }
            else current() // Explicitly generated password has no persisted source.
        }
        if (queued) {
            fillContinuationIssued = true
            moveTaskToBack(true)
        } else android.widget.Toast.makeText(this,
            if (MonicaAccessibilityService.isCredentialFillAvailable(this)) R.string.autofill_active_fill_target_unavailable
            else R.string.autofill_accessibility_setup_message, android.widget.Toast.LENGTH_LONG).show()
        return queued
    }

    private fun buildPickerResponse(dataset: Dataset): FillResponse {
        val fields = args.autofillIds.orEmpty().mapIndexedNotNull { index, id ->
            val hint = args.autofillHints?.getOrNull(index)?.let { name ->
                runCatching { EnhancedAutofillStructureParserV2.FieldHint.valueOf(name) }.getOrNull()
            }
            hint?.let { id to it }
        }
        return FillResponse.Builder().addDataset(dataset).apply {
            AutofillSaveInfoPolicy.build(fields, args.saveEnabled, args.saveCompatMode,
                saveOnAllViewsInvisible = !args.webDomain.isNullOrBlank())?.let(::setSaveInfo)
        }.build()
    }

    private fun buildGeneratedPasswordFillValues(
        autofillIds: List<AutofillId>,
        hints: List<String>?,
        password: String,
    ): Map<AutofillId, String> {
        val filledValues = linkedMapOf<AutofillId, String>()
        val hasNewPassword = hints.orEmpty().any(AutofillPasswordRolePolicy::isNewPasswordHint)
        autofillIds.forEachIndexed { index, autofillId ->
            val normalizedHint = hints?.getOrNull(index)?.trim()?.lowercase().orEmpty()
            if (hasNewPassword && !AutofillPasswordRolePolicy.isNewPasswordHint(normalizedHint)) return@forEachIndexed
            val isPasswordTarget = AutofillPasswordRolePolicy.isStoredPasswordHint(normalizedHint) ||
                AutofillPasswordRolePolicy.isNewPasswordHint(normalizedHint)
            if (isPasswordTarget) {
                filledValues[autofillId] = password
            }
        }
        if (filledValues.isEmpty() && autofillIds.size == 1 && hints?.singleOrNull().isNullOrBlank()) {
            filledValues[autofillIds.first()] = password
        }
        return filledValues
    }

    private fun scheduleManualAccessibilityFill(
        username: String,
        password: String,
        preferPasswordField: Boolean = false,
        credentialWebsite: String? = null,
        expectedTargetPackage: String? = manualTargetPackage ?: args.applicationId,
        allowClipboardFallback: Boolean = true,
        nativeSelection: NativeAutofillSelection? = null,
        nativeCredential: Boolean = false,
    ): Boolean {
        if (nativeCredential && nativeSelection == null) return false
        if (!MonicaAccessibilityService.isCredentialFillAvailable(applicationContext)) {
            AutofillLogger.i("PICKER", "Manual accessibility fill unavailable; service is not active")
            return false
        }

        val appContext = applicationContext
        val packageNameToSkip = packageName
        val expectedDomain = args.webDomain?.takeIf(String::isNotBlank)?.let(AutofillHostPolicy::host)
        if (!args.webDomain.isNullOrBlank() && expectedDomain == null) return false
        val nativeAction = nativeSelection?.let {
            NativeAutofillAction.create(it, expectedTargetPackage ?: args.applicationId, args.webDomain, ttlMillis = 10_000)
        }
        // A delayed native write must have an exact originating app. Never select the next foreground app.
        if (nativeAction != null && (nativeAction.targetPackage == null || !nativeAction.isCurrent(appContext))) return false
        val queuedUsername = if (nativeAction == null) username else ""
        val queuedPassword = if (nativeAction == null) password else ""
        // This bounded task must survive closing the picker and returning to
        // the target app; lifecycleScope is cancelled when the picker finishes.
        CoroutineScope(Dispatchers.Main.immediate).launch {
            requestManualAccessibilityFillWithRetry(
                appContext = appContext,
                packageNameToSkip = packageNameToSkip,
                expectedTargetPackage = nativeAction?.targetPackage ?: expectedTargetPackage,
                username = queuedUsername,
                password = queuedPassword,
                preferPasswordField = preferPasswordField,
                attempt = 1,
                allowClipboardFallback = allowClipboardFallback,
                nativeAction = nativeAction,
                expectedWebDomain = expectedDomain,
                credentialWebsite = credentialWebsite,
            )
        }

        fillContinuationIssued = true
        if (!args.autofillIds.isNullOrEmpty()) {
            // Choosing accessibility completes this framework interaction. A cancelled
            // result reopens the old system dropdown above the target and keeps its
            // accessibility root active. Clear only this response; do not block the app.
            setResult(Activity.RESULT_OK, Intent().apply {
                blockedAutofillResponse(args.autofillIds.orEmpty())?.let {
                    putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, it)
                }
            })
        } else setResult(Activity.RESULT_CANCELED)
        // Framework authentication shares the caller's task. Only manual/IME
        // entry owns a separate picker task that needs moving to the back.
        if (isManualMode) moveTaskToBack(true)
        AutofillLogger.i("PICKER", "Manual accessibility fill scheduled")
        return true
    }

    private suspend fun requestManualAccessibilityFillWithRetry(
        appContext: Context,
        packageNameToSkip: String,
        expectedTargetPackage: String?,
        username: String,
        password: String,
        preferPasswordField: Boolean,
        attempt: Int,
        allowClipboardFallback: Boolean = true,
        nativeAction: NativeAutofillAction? = null,
        expectedWebDomain: String? = null,
        credentialWebsite: String? = null,
    ) {
        // Rotation and task transitions can expose our own or a system window for
        // several seconds. These are not failed writes and must not spend the eight
        // form retries. Resolve native secrets only after the exact app is ready.
        val timeout = if (expectedTargetPackage.isNullOrBlank()) 2_200L else ManualFillContinuation.RETURN_TIMEOUT_MS
        val continuation = ManualFillContinuation.create(timeout)
        fun isCurrent() = continuation.isCurrent(appContext) && nativeAction?.isCurrent(appContext) != false
        try {
            var browserTarget = false
            val filled = withTimeoutOrNull(timeout) {
                var fillAttempt = attempt
                while (isCurrent()) {
                    val activePackage = MonicaAccessibilityService.getActiveWindowPackageName().orEmpty()
                    val target = resolveManualFillTargetPackage(activePackage, packageNameToSkip, expectedTargetPackage)
                    if (target == null) {
                        delay(100)
                        continue
                    }
                    val nativeEntry = nativeAction?.resolve(appContext)
                    if (nativeAction != null && nativeEntry == null) return@withTimeoutOrNull false
                    if (!isCurrent()) return@withTimeoutOrNull false
                    val currentUsername = nativeEntry?.username ?: username
                    val currentPassword = nativeEntry?.password ?: password
                    browserTarget = AutofillRequestContextPolicy.isKnownBrowser(target)
                    val accepted = MonicaAccessibilityService.requestCredentialFill(
                        credentialWebsite = nativeEntry?.website ?: credentialWebsite,
                        targetPackageName = target,
                        username = currentUsername,
                        password = currentPassword,
                        preferPasswordField = preferPasswordField,
                        beforeWrite = {
                            isCurrent() && (nativeAction == null || nativeAction.resolve(appContext)?.let {
                                it.username == currentUsername && it.password == currentPassword
                            } == true) && isCurrent()
                        },
                        isAuthorizationCurrent = ::isCurrent,
                        expectedWebDomain = nativeAction?.webDomain ?: expectedWebDomain,
                    )
                    AutofillLogger.i("PICKER",
                        "Manual accessibility fill attempt: attempt=$fillAttempt, filled=$accepted, " +
                            "activePackage=$activePackage, expectedPackage=${expectedTargetPackage.orEmpty().ifBlank { "any" }}")
                    // A retry must never pick a different browser form after a partial write.
                    if (accepted || browserTarget) return@withTimeoutOrNull accepted
                    if (fillAttempt++ >= MANUAL_ACCESSIBILITY_MAX_ATTEMPTS) return@withTimeoutOrNull false
                    delay(MANUAL_ACCESSIBILITY_RETRY_DELAY_MS)
                }
                false
            } == true
            if (filled || !continuation.isAuthorized(appContext)) return
            if (browserTarget || nativeAction != null || !allowClipboardFallback || !expectedTargetPackage.isNullOrBlank()) {
                android.widget.Toast.makeText(appContext, R.string.autofill_active_fill_target_unavailable,
                    android.widget.Toast.LENGTH_SHORT).show()
            } else if (preferPasswordField && username.isBlank()) {
                ClipboardUtils.copyToClipboard(appContext, password,
                    appContext.getString(R.string.autofill_password), sensitive = true)
                android.widget.Toast.makeText(appContext, R.string.password_copied,
                    android.widget.Toast.LENGTH_SHORT).show()
            } else {
                copyManualCredentialFallback(appContext, username, password,
                    appContext.getString(R.string.autofill_username), appContext.getString(R.string.autofill_password))
            }
        } finally {
            continuation.finish()
        }
    }

    private fun copyManualCredentialFallback(username: String, password: String) {
        copyManualCredentialFallback(
            context = this,
            username = username,
            password = password,
            usernameLabel = getString(R.string.autofill_username),
            passwordLabel = getString(R.string.autofill_password)
        )
        finish()
    }

    private fun copyManualCredentialFallback(
        context: Context,
        username: String,
        password: String,
        usernameLabel: String,
        passwordLabel: String,
    ) {
        val queued = SmartCopyNotificationHelper.copyAndQueueNext(
            context = context,
            firstValue = password,
            firstLabel = passwordLabel,
            secondValue = username,
            secondLabel = usernameLabel
        )
        android.widget.Toast.makeText(context, R.string.password_copied, android.widget.Toast.LENGTH_SHORT).show()
        if (!queued) {
            android.widget.Toast.makeText(
                context,
                R.string.smart_copy_notification_unavailable,
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private data class PreparedDataset(val dataset: Dataset, val values: Map<AutofillId, String>)

    private fun buildResultDataset(
        title: String,
        subtitle: String,
        filledValues: Map<AutofillId, String>,
        identityCountry: String = "",
    ): PreparedDataset? {
        val menuPresentation = AutofillDatasetBuilder.RemoteViewsFactory.createPasswordEntry(
            context = this,
            title = title.ifBlank { getString(R.string.autofill_manual_entry_title) },
            username = subtitle.ifBlank { getString(R.string.app_name) }
        )
        val fields = linkedMapOf<AutofillId, AutofillDatasetBuilder.FieldData?>()
        val targetNodes = AutofillTypedValues.fromIntent(intent)
        val targetHints = args.autofillIds.orEmpty().zip(args.autofillHints.orEmpty()).toMap()
        val prepared = AutofillTextRule.prepare(args.autofillIds.orEmpty(), args.autofillHints.orEmpty(),
            args.textRules, filledValues, targetNodes)
        prepared.forEach { (autofillId, value) ->
            val typedValue = AutofillTypedValues.resolve(targetNodes[autofillId], targetHints[autofillId], value,
                identityEnhancement = identityEnhancementEnabled, country = identityCountry)
            if (typedValue != null) {
                fields[autofillId] = AutofillDatasetBuilder.FieldData(
                    value = typedValue,
                    presentation = menuPresentation
                )
            }
        }
        if (fields.isEmpty()) return null
        val dataset = AutofillDatasetBuilder.create(menuPresentation = menuPresentation, fields = fields) { null }.build()
        return PreparedDataset(dataset, prepared.filterKeys { it in fields })
    }

    private fun handleBankCardAutofill(item: SecureItem, validation: LiveFillValidation?) {
        if (liveNotificationMode && validation == null) return
        val (_, data) = parseBankCardCandidate(
            item,
            decryptIfNeeded = if (item.mdbxDatabaseId != null) { value -> value }
                else SecurityManager(applicationContext)::decryptDataIfMonicaCiphertext
        ) ?: run {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        if (isManualMode) {
            val manualValue = data.cardNumber.ifBlank { data.cardholderName }
            if (manualValue.isNotBlank()) {
                copyToClipboard(getString(R.string.item_type_bank_card), manualValue, true)
            }
            finish()
            return
        }

        val autofillIds = args.autofillIds
        if (autofillIds.isNullOrEmpty()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val filledValues = linkedMapOf<AutofillId, String>()
        val hints = args.autofillHints
        var filledCount = 0
        autofillIds.forEachIndexed { index, autofillId ->
            val value = mapBankCardAutofillValue(hints?.getOrNull(index), data)
            if (!value.isNullOrBlank()) {
                filledValues[autofillId] = value
                filledCount++
            }
        }

        if (filledCount == 0 && autofillIds.size == 1 && hints?.singleOrNull().isNullOrBlank()) {
            val fallbackValue = data.cardNumber.ifBlank { data.cardholderName }
            if (fallbackValue.isNotBlank()) {
                filledValues[autofillIds.first()] = fallbackValue
                filledCount = 1
            }
        }

        if (filledCount == 0) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val prepared = buildResultDataset(
            title = bankCardDisplayTitle(item, data),
            subtitle = bankCardDisplaySubtitle(data),
            filledValues = filledValues,
        ) ?: run { setResult(Activity.RESULT_CANCELED); finish(); return }
        val authResult: Parcelable = if (args.responseAuthMode) {
            buildPickerResponse(prepared.dataset)
        } else {
            prepared.dataset
        }
        val resultIntent = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, authResult)
        }
        AutofillLogger.i(
            "PICKER",
            "Returning bank card autofill: itemId=${item.id}, filled=$filledCount, hints=${hints?.joinToString(",") ?: "none"}"
        )
        if (deliverAutofillResult(resultIntent, prepared.values, walletValidation = validation)) finish()
    }

    private fun handleDocumentAutofill(item: SecureItem, validation: LiveFillValidation?) {
        if (liveNotificationMode && validation == null) return
        val (_, data) = parseDocumentCandidate(
            item,
            decryptIfNeeded = if (item.mdbxDatabaseId != null) { value -> value }
                else SecurityManager(applicationContext)::decryptDataIfMonicaCiphertext
        ) ?: run {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        if (isManualMode) {
            val displayName = listOf(data.firstName, data.middleName, data.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { data.fullName }
            val manualValue = data.documentNumber.ifBlank { displayName }
            if (manualValue.isNotBlank()) {
                copyToClipboard(getString(R.string.item_type_document), manualValue, true)
            }
            finish()
            return
        }

        val autofillIds = args.autofillIds
        if (autofillIds.isNullOrEmpty()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val filledValues = linkedMapOf<AutofillId, String>()
        val hints = args.autofillHints
        var filledCount = 0
        autofillIds.forEachIndexed { index, autofillId ->
            val value = mapDocumentAutofillValue(hints?.getOrNull(index), data)
            if (!value.isNullOrBlank()) {
                filledValues[autofillId] = value
                filledCount++
            }
        }

        if (filledCount == 0 && autofillIds.size == 1 && hints?.singleOrNull().isNullOrBlank()) {
            val displayName = listOf(data.firstName, data.middleName, data.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { data.fullName }
            val fallbackValue = data.documentNumber
                .ifBlank { displayName }
            if (fallbackValue.isNotBlank()) {
                filledValues[autofillIds.first()] = fallbackValue
                filledCount = 1
            }
        }

        if (filledCount == 0) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val prepared = buildResultDataset(
            title = documentDisplayTitle(item, data),
            subtitle = documentDisplaySubtitle(data),
            filledValues = filledValues,
            identityCountry = data.country,
        ) ?: run { setResult(Activity.RESULT_CANCELED); finish(); return }
        val authResult: Parcelable = if (args.responseAuthMode) {
            buildPickerResponse(prepared.dataset)
        } else {
            prepared.dataset
        }
        val resultIntent = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, authResult)
        }
        AutofillLogger.i(
            "PICKER",
            "Returning document autofill: itemId=${item.id}, filled=$filledCount, hints=${hints?.joinToString(",") ?: "none"}"
        )
        attachIdentityContinuation(resultIntent, item)
        if (deliverAutofillResult(resultIntent, prepared.values, walletValidation = validation)) {
            identityResultDelivered = true
            finish()
        }
    }

    private fun handleBillingAddressAutofill(item: SecureItem, validation: LiveFillValidation?) {
        if (liveNotificationMode && validation == null) return
        val (_, data) = parseBillingAddressCandidate(
            item,
            decryptIfNeeded = if (item.mdbxDatabaseId != null) { value -> value }
                else SecurityManager(applicationContext)::decryptDataIfMonicaCiphertext
        ) ?: run {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        if (isManualMode) {
            val manualValue = data.formatForDisplay()
            if (manualValue.isNotBlank()) {
                copyToClipboard(getString(R.string.billing_address), manualValue, false)
            }
            finish()
            return
        }

        val autofillIds = args.autofillIds
        if (autofillIds.isNullOrEmpty()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val filledValues = linkedMapOf<AutofillId, String>()
        val hints = args.autofillHints
        var filledCount = 0
        autofillIds.forEachIndexed { index, autofillId ->
            val value = mapBillingAddressAutofillValue(hints?.getOrNull(index), data)
            if (!value.isNullOrBlank()) {
                filledValues[autofillId] = value
                filledCount++
            }
        }

        if (filledCount == 0 && autofillIds.size == 1 && hints?.singleOrNull().isNullOrBlank()) {
            val fallbackValue = data.toAutofillAddressForPicker().ifBlank { data.fullName }
            if (fallbackValue.isNotBlank()) {
                filledValues[autofillIds.first()] = fallbackValue
                filledCount = 1
            }
        }

        if (filledCount == 0) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val prepared = buildResultDataset(
            title = billingAddressDisplayTitle(item, data),
            subtitle = billingAddressDisplaySubtitle(data),
            filledValues = filledValues,
            identityCountry = data.country,
        ) ?: run { setResult(Activity.RESULT_CANCELED); finish(); return }
        val authResult: Parcelable = if (args.responseAuthMode) {
            buildPickerResponse(prepared.dataset)
        } else {
            prepared.dataset
        }
        val resultIntent = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, authResult)
        }
        AutofillLogger.i(
            "PICKER",
            "Returning billing address autofill: itemId=${item.id}, filled=$filledCount, hints=${hints?.joinToString(",") ?: "none"}"
        )
        attachIdentityContinuation(resultIntent, item)
        if (deliverAutofillResult(resultIntent, prepared.values, walletValidation = validation)) {
            identityResultDelivered = true
            finish()
        }
    }

    private fun isOtpHint(normalizedHint: String): Boolean {
        if (normalizedHint.isBlank()) return false
        return normalizedHint == EnhancedAutofillStructureParserV2.FieldHint.OTP_CODE.name.lowercase() ||
            normalizedHint == "one-time-code" ||
            normalizedHint.contains("totp") ||
            normalizedHint.contains("otp") ||
            normalizedHint.contains("2fa") ||
            normalizedHint.contains("twofactor") ||
            normalizedHint.contains("two_factor") ||
            normalizedHint.contains("verification") ||
            normalizedHint.contains("验证码") ||
            normalizedHint.contains("驗證碼") ||
            normalizedHint.contains("一次性")
    }

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    private fun launchPasswordAutofillSideEffects(password: PasswordEntry) {
        kotlinx.coroutines.GlobalScope.launch(Dispatchers.Default) {
            if (args.rememberLastFilled) {
                rememberLastFilledCredential(password.id)
            }
            rememberLearnedFieldSignature()
        }
    }

    private suspend fun generateOtpCodeForPassword(password: PasswordEntry): String? {
        val data = AutofillOtpActions(applicationContext).resolveData(password) ?: return null
        return TotpGenerator.generateOtp(data).takeIf { it.isNotBlank() }
    }

    private suspend fun rememberLastFilledCredential(passwordId: Long) {
        val normalizedIdentifiers = buildList {
            args.interactionIdentifier
                ?.trim()
                ?.lowercase()
                ?.takeIf { it.isNotBlank() }
                ?.let(::add)
            args.interactionIdentifierAliases
                ?.asSequence()
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotBlank() }
                ?.forEach(::add)
        }.distinct()
        val primaryIdentifier = normalizedIdentifiers.firstOrNull() ?: return
        try {
            android.util.Log.i(
                "AutofillPickerV2",
                "Persisting last-filled credential: passwordId=$passwordId, primaryId=$primaryIdentifier"
            )
            AutofillLogger.i(
                "PICKER",
                "Persisting last-filled credential: passwordId=$passwordId, primaryId=$primaryIdentifier"
            )
            withContext(Dispatchers.IO) {
                val preferences = AutofillPreferences(applicationContext)
                preferences.completeAutofillInteraction(primaryIdentifier, passwordId)
            }
        } catch (e: Exception) {
            AutofillLogger.e("PICKER", "Failed to persist last-filled credential", e)
        }
    }

    private suspend fun rememberLearnedFieldSignature() {
        val signatureKey = args.fieldSignatureKey?.trim()?.lowercase().orEmpty()
        if (signatureKey.isBlank()) return
        try {
            withContext(Dispatchers.IO) {
                AutofillPreferences(applicationContext).markFieldSignatureLearned(signatureKey)
            }
        } catch (e: Exception) {
            AutofillLogger.e("PICKER", "Failed to persist learned field signature", e)
        }
    }
    
    /**
     * 复制内容到剪贴板
     */
    private fun canPublishCredentials(): Boolean = !requestRevoked && !isFinishing && !isDestroyed &&
        (!liveNotificationMode || LiveFillNotification.isCurrent(this, liveNotificationToken)) &&
        lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
        getSystemService(android.os.PowerManager::class.java)?.isInteractive == true &&
        getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false

    private fun copyToClipboard(label: String, text: String, isSensitive: Boolean = false) {
        if (!canPublishCredentials()) return
        try {
            ClipboardUtils.copyToClipboard(
                context = this,
                text = text,
                label = label,
                sensitive = isSensitive || ClipboardUtils.isCredentialLabel(label)
            )
            
            val messageRes = if (isSensitive) R.string.password_copied else R.string.username_copied
            android.widget.Toast.makeText(this, messageRes, android.widget.Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            AutofillLogger.e("PICKER", "Clipboard copy failed", e)
        }
    }
}

private data class AutofillPickerLoadedData(
    val suggestedPasswords: List<PasswordEntry>,
    val allPasswords: List<PasswordEntry>,
    val displayUsernames: Map<Long, String>,
    val searchAppLabels: Map<Long, List<String>>,
    val allBankCards: List<SecureItem>,
    val allDocuments: List<SecureItem>,
    val allBillingAddresses: List<SecureItem>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutofillPickerContent(
    args: AutofillPickerActivityV2.Args,
    isIdentityContinuation: (SecureItem) -> Boolean,
    repository: PasswordRepository,
    securityManager: SecurityManager,
    keepassDatabases: List<LocalKeePassDatabase>,
    generatorPreferences: GeneratorPreferences? = null,
    canSkipVerification: Boolean = false,
    initialReadGeneration: Long,
    requireAuthentication: Boolean = true,
    iconCardsEnabled: Boolean = false,
    isManualMode: Boolean = false,
    liveNotificationMode: Boolean = false,
    notificationEntry: Boolean = false,
    showTargetContextInManualMode: Boolean = false,
    manualModeReason: String = "unknown",
    onAutofillRequested: (PasswordEntry, Boolean, Long) -> Unit,
    onAccessibilityFillRequested: (PasswordEntry, Long) -> Unit,
    onAutofillBankCard: (SecureItem, LiveFillValidation?) -> Unit,
    onAutofillDocument: (SecureItem, LiveFillValidation?) -> Unit,
    onAutofillBillingAddress: (SecureItem, LiveFillValidation?) -> Unit,
    onFillGeneratedPassword: (String) -> Unit,
    onCopyGeneratedPassword: (String) -> Unit,
    onCopy: (String, String, Boolean) -> Unit,
    canPublishCredentials: () -> Boolean,
    passwordSourceFor: (Long, Boolean, AutofillScope, Int) -> AutofillPasswordSource,
    onClose: () -> Unit,
    onMarkAsNonAutofill: () -> Unit,
    onSmartCopy: suspend (PasswordEntry, Boolean, Long) -> Unit
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    var selectedScope by remember { mutableStateOf<AutofillScope>(AutofillScope.All) }
    val sourceFilter = selectedScope.toDefaultSourceFilter().toUiFilter()
    val selectedKeePassDatabaseId = (selectedScope as? AutofillScope.KeePass)?.databaseId
    val selectedVaultId = (selectedScope as? AutofillScope.Bitwarden)?.vaultId
    val selectedMdbxDatabaseId = (selectedScope as? AutofillScope.Mdbx)?.databaseId
    val scopeAtComposition = selectedScope
    var pickerDefaultsRestored by remember { mutableStateOf(false) }
    var sourceScopeRevision by remember { mutableIntStateOf(0) }
    var reloadRevision by remember { mutableIntStateOf(0) }
    val sourceRevisionAtComposition = sourceScopeRevision
    val reloadRevisionAtComposition = reloadRevision
    val loadScopeToken = remember(selectedScope, sourceScopeRevision, reloadRevision) { Any() }
    val latestLoadScopeToken by rememberUpdatedState(loadScopeToken)
    val activeDataLoadJob = remember { java.util.concurrent.atomic.AtomicReference<kotlinx.coroutines.Job?>() }
    var walletParseRevision by remember(loadScopeToken) { mutableIntStateOf(0) }
    fun isCurrentLoadScope() = latestLoadScopeToken === loadScopeToken &&
        sourceScopeRevision == sourceRevisionAtComposition && reloadRevision == reloadRevisionAtComposition &&
        selectedScope == scopeAtComposition

    // 导航状态: "list", "detail", "add"
    var currentScreen by remember { mutableStateOf("list") }
    var selectedPassword by remember(loadScopeToken) { mutableStateOf<PasswordEntry?>(null) }
    
    var nativeGroups by remember(loadScopeToken) { mutableStateOf<Map<Long, List<String>>>(emptyMap()) }
    var unavailableNativeDatabases by remember(loadScopeToken) { mutableStateOf<Set<Long>>(emptySet()) }
    var unavailableMdbxDatabases by remember(loadScopeToken) { mutableStateOf<Set<Long>>(emptySet()) }
    var allPasswords by remember(loadScopeToken) { mutableStateOf<List<PasswordEntry>>(emptyList()) }
    var displayUsernames by remember(loadScopeToken) { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var searchAppLabels by remember(loadScopeToken) { mutableStateOf<Map<Long, List<String>>>(emptyMap()) }
    var suggestedPasswords by remember(loadScopeToken) { mutableStateOf<List<PasswordEntry>>(emptyList()) }
    var searchedPasswords by remember(loadScopeToken) { mutableStateOf<List<PasswordEntry>>(emptyList()) }
    var allBankCards by remember(loadScopeToken) { mutableStateOf<List<SecureItem>>(emptyList()) }
    var allDocuments by remember(loadScopeToken) { mutableStateOf<List<SecureItem>>(emptyList()) }
    var allBillingAddresses by remember(loadScopeToken) { mutableStateOf<List<SecureItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchLoading by remember(loadScopeToken) { mutableStateOf(false) }
    var showMarkAsNonAutofillDialog by remember { mutableStateOf(false) }
    var structuredCopyDialog by remember(loadScopeToken) { mutableStateOf<StructuredAutofillCopyDialogState?>(null) }
    var showGeneratedPasswordSheet by rememberSaveable { mutableStateOf(false) }
    val defaultGeneratedPasswordOptions = remember { AutofillPasswordGeneratorOptions() }
    var generatedPasswordLength by rememberSaveable { mutableIntStateOf(defaultGeneratedPasswordOptions.length) }
    var generatedIncludeUppercase by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.includeUppercase) }
    var generatedIncludeLowercase by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.includeLowercase) }
    var generatedIncludeNumbers by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.includeNumbers) }
    var generatedIncludeSymbols by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.includeSymbols) }
    var generatedAllowedSymbols by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.allowedSymbols) }
    var generatedExcludeSimilar by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.excludeSimilar) }
    var generatedExcludeAmbiguous by rememberSaveable { mutableStateOf(defaultGeneratedPasswordOptions.excludeAmbiguous) }
    var generatedUppercaseMin by rememberSaveable { mutableIntStateOf(defaultGeneratedPasswordOptions.uppercaseMin) }
    var generatedLowercaseMin by rememberSaveable { mutableIntStateOf(defaultGeneratedPasswordOptions.lowercaseMin) }
    var generatedNumbersMin by rememberSaveable { mutableIntStateOf(defaultGeneratedPasswordOptions.numbersMin) }
    var generatedSymbolsMin by rememberSaveable { mutableIntStateOf(defaultGeneratedPasswordOptions.symbolsMin) }
    var generatorPreferencesApplied by rememberSaveable { mutableStateOf(false) }
    val generatedPasswordOptions = AutofillPasswordGeneratorOptions(
        length = generatedPasswordLength,
        includeUppercase = generatedIncludeUppercase,
        includeLowercase = generatedIncludeLowercase,
        includeNumbers = generatedIncludeNumbers,
        includeSymbols = generatedIncludeSymbols,
        allowedSymbols = generatedAllowedSymbols,
        excludeSimilar = generatedExcludeSimilar,
        excludeAmbiguous = generatedExcludeAmbiguous,
        uppercaseMin = generatedUppercaseMin,
        lowercaseMin = generatedLowercaseMin,
        numbersMin = generatedNumbersMin,
        symbolsMin = generatedSymbolsMin,
    )
    var generatedPassword by rememberSaveable { mutableStateOf(generateAutofillPassword(generatedPasswordOptions)) }
    LaunchedEffect(generatorPreferences) {
        val preferences = generatorPreferences ?: return@LaunchedEffect
        if (generatorPreferencesApplied) return@LaunchedEffect
        val options = preferences.toAutofillPasswordGeneratorOptions()
        generatedPasswordLength = options.length
        generatedIncludeUppercase = options.includeUppercase
        generatedIncludeLowercase = options.includeLowercase
        generatedIncludeNumbers = options.includeNumbers
        generatedIncludeSymbols = options.includeSymbols
        generatedAllowedSymbols = options.allowedSymbols
        generatedExcludeSimilar = options.excludeSimilar
        generatedExcludeAmbiguous = options.excludeAmbiguous
        generatedUppercaseMin = options.uppercaseMin
        generatedLowercaseMin = options.lowercaseMin
        generatedNumbersMin = options.numbersMin
        generatedSymbolsMin = options.symbolsMin
        generatedPassword = generateAutofillPassword(options)
        generatorPreferencesApplied = true
    }
    var useGeneratedPasswordForNextAdd by rememberSaveable { mutableStateOf(false) }
    var selectedKeePassGroupPath by remember { mutableStateOf<String?>(null) }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var isFilterExpanded by remember { mutableStateOf(false) }
    var isLoading by remember(loadScopeToken) { mutableStateOf(true) }
    val coroutineScope = rememberCoroutineScope()
    
    // 检查通知权限 - 用于决定是否显示智能复制选项
    val context = androidx.compose.ui.platform.LocalContext.current
    val autofillPreferences = remember(context) { AutofillPreferences(context) }
    val requestProfile = remember(args.autofillHints) {
        buildAutofillPickerRequestProfile(args.autofillHints)
    }
    val initialContentType = remember(requestProfile) {
        when {
            requestProfile.wantsBillingAddresses -> AutofillPickerContentType.BILLING_ADDRESS
            requestProfile.wantsBankCards -> AutofillPickerContentType.PAYMENT
            requestProfile.wantsDocuments -> AutofillPickerContentType.DOCUMENT
            else -> AutofillPickerContentType.ACCOUNT
        }
    }
    var selectedContentType by rememberSaveable { mutableStateOf(initialContentType) }
    var identityTabChosen by rememberSaveable { mutableStateOf(false) }
    val loginHintCount = remember(args.autofillHints) {
        args.autofillHints.orEmpty().count(::isLoginAutofillHint)
    }
    val bankCardHintCount = remember(args.autofillHints) {
        args.autofillHints.orEmpty().count(::isBankCardAutofillHint)
    }
    val documentHintCount = remember(args.autofillHints) {
        args.autofillHints.orEmpty().count(::isDocumentAutofillHint)
    }
    val billingAddressHintCount = remember(args.autofillHints) {
        args.autofillHints.orEmpty().count(::isBillingAddressKeyAutofillHint)
    }
    val addTargets = remember {
        listOf(
            AutofillAddTarget.PASSWORD,
            AutofillAddTarget.BANK_CARD,
            AutofillAddTarget.DOCUMENT,
            AutofillAddTarget.BILLING_ADDRESS,
        )
    }
    val defaultAddTarget = when (selectedContentType) {
        AutofillPickerContentType.ACCOUNT -> AutofillAddTarget.PASSWORD
        AutofillPickerContentType.PAYMENT -> AutofillAddTarget.BANK_CARD
        AutofillPickerContentType.DOCUMENT -> AutofillAddTarget.DOCUMENT
        AutofillPickerContentType.BILLING_ADDRESS -> AutofillAddTarget.BILLING_ADDRESS
    }
    var pendingAddTarget by rememberSaveable { mutableStateOf<AutofillAddTarget?>(null) }
    val appDb = remember(context) { PasswordDatabase.getDatabase(context.applicationContext) }
    val walletFillRepository = remember(appDb, securityManager, loadScopeToken) {
        WalletAutofillRepository(appDb, securityManager::decryptDataIfMonicaCiphertext)
    }
    DisposableEffect(walletFillRepository) {
        onDispose { walletFillRepository.clear() }
    }
    val secureItemRepository = remember(appDb, securityManager) {
        SecureItemRepository(
            appDb.secureItemDao(),
            mdbxRepository = MdbxRepositoryFactory.create(context.applicationContext, appDb, securityManager),
            decryptSensitiveValue = securityManager::decryptDataIfMonicaCiphertext
        )
    }
    val customFieldRepository = remember(appDb) { CustomFieldRepository(appDb.customFieldDao()) }
    val hasNotificationPermission = remember {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val canMarkAsNonAutofill = !isManualMode && !args.isSaveMode && !args.fieldSignatureKey.isNullOrBlank()
    
    val autofillUsernameLabel = stringResource(R.string.autofill_username)
    val autofillPasswordLabel = stringResource(R.string.autofill_password)
    val autofillCopyPasswordUnavailable = stringResource(R.string.autofill_copy_password_unavailable)
    val autofillCopyAccountUnavailable = stringResource(R.string.autofill_copy_account_unavailable)
    val detectedAutofillTypeLabel = when {
        requestProfile.wantsBillingAddresses && !requestProfile.wantsPasswords -> stringResource(R.string.billing_address)
        requestProfile.wantsBankCards && !requestProfile.wantsPasswords -> stringResource(R.string.item_type_bank_card)
        requestProfile.wantsDocuments && !requestProfile.wantsPasswords -> stringResource(R.string.item_type_document)
        else -> stringResource(R.string.item_type_password)
    }
    val canDirectFillBankCard = !isManualMode &&
        (!notificationEntry || MonicaAccessibilityService.isCredentialFillAvailable(context)) &&
        !args.autofillIds.isNullOrEmpty() &&
        requestProfile.wantsBankCards
    val canDirectFillDocument = !isManualMode &&
        (!notificationEntry || MonicaAccessibilityService.isCredentialFillAvailable(context)) &&
        !args.autofillIds.isNullOrEmpty() &&
        requestProfile.wantsDocuments
    val canDirectFillBillingAddress = !isManualMode &&
        (!notificationEntry || MonicaAccessibilityService.isCredentialFillAvailable(context)) &&
        !args.autofillIds.isNullOrEmpty() &&
        requestProfile.wantsBillingAddresses

    val currentReadGeneration by SecurityManager.dataReadGeneration.collectAsState()
    var authorizationGeneration by remember(canSkipVerification, requireAuthentication) {
        mutableStateOf(initialReadGeneration)
    }
    var isAuthenticated by remember(canSkipVerification, requireAuthentication) {
        mutableStateOf(canSkipVerification && !requireAuthentication)
    }
    // Recreated requests must not restore permission to reopen newly locked databases.
    var freshVerification by remember { mutableStateOf(false) }
    var copyJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val nativeLockVersions by takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.collectAsState()
    // Scope changes do not grant permission to reopen a database locked after this authentication.
    val authorizedNativeLockVersions = if (isAuthenticated) remember(authorizationGeneration, freshVerification) {
        takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.value.toMap()
    } else null
    fun authorizedForRead() = isAuthenticated &&
        authorizedNativeLockVersions == takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.value &&
        securityManager.isDataReadCurrent(authorizationGeneration)
    if (isAuthenticated && authorizedNativeLockVersions != takagi.ru.monica.utils.KeePassKdbxService.nativeLockVersions.value) {
        LaunchedEffect(nativeLockVersions) { copyJob?.cancel(); onClose() }
        return
    }
    val passwordSource = if (isAuthenticated && pickerDefaultsRestored) remember(authorizationGeneration, freshVerification, selectedScope, sourceScopeRevision) {
        passwordSourceFor(authorizationGeneration, freshVerification, selectedScope, sourceScopeRevision)
    } else null
    if (isAuthenticated && passwordSource != null && !passwordSource.areCurrent(allPasswords)) {
        LaunchedEffect(nativeLockVersions) { copyJob?.cancel(); onClose() }
        return
    }
    val onAutofill: (PasswordEntry, Boolean) -> Unit = { password, saveUri ->
        if (isCurrentLoadScope() && authorizedForRead() && (!saveUri || !AutofillPasswordSource.isMdbx(password)))
            onAutofillRequested(password, saveUri, authorizationGeneration)
    }
    val onAccessibilityFill: (PasswordEntry) -> Unit = { password ->
        if (isCurrentLoadScope() && authorizedForRead()) onAccessibilityFillRequested(password, authorizationGeneration)
    }
    // A lock revokes this picker request. Returning to its list must not mint a new authorization.
    if (isAuthenticated && currentReadGeneration != authorizationGeneration) {
        LaunchedEffect(Unit) { copyJob?.cancel(); onClose() }
        return
    }

    var showAccessibilitySetup by remember { mutableStateOf(false) }
    val requestAccessibilityFill: (PasswordEntry) -> Unit = { password ->
        if (MonicaAccessibilityService.isCredentialFillAvailable(context)) onAccessibilityFill(password)
        else showAccessibilitySetup = true
    }
    if (showAccessibilitySetup) {
        AlertDialog(
            onDismissRequest = { showAccessibilitySetup = false },
            title = { Text(stringResource(R.string.autofill_accessibility_fill)) },
            text = { Text(stringResource(if (liveNotificationMode) R.string.live_notification_setup_message else R.string.autofill_accessibility_setup_message)) },
            confirmButton = { TextButton(onClick = {
                showAccessibilitySetup = false
                context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                if (liveNotificationMode) onClose()
            }) { Text(stringResource(R.string.autofill_accessibility_open_settings)) } },
            dismissButton = { TextButton(onClick = { showAccessibilitySetup = false }) {
                Text(stringResource(R.string.cancel))
            } },
        )
    }
    val handlePasswordAction: (PasswordItemAction) -> Unit = action@{ action ->
        if (!isCurrentLoadScope() || !authorizedForRead()) return@action
        copyJob?.cancel()
        when (action) {
            is PasswordItemAction.Autofill -> onAutofill(action.password, false)
            is PasswordItemAction.AccessibilityFill -> requestAccessibilityFill(action.password)
            is PasswordItemAction.AutofillAndSaveUri -> onAutofill(action.password, true)
            is PasswordItemAction.ViewDetails -> {
                selectedPassword = action.password
                currentScreen = "detail"
            }
            is PasswordItemAction.CopyUsername -> {
                if (authorizedForRead()) {
                    val generation = authorizationGeneration
                    copyJob?.cancel()
                    copyJob = coroutineScope.launch {
                        val current = passwordSource?.resolve(action.password) ?: return@launch
                        val account = takagi.ru.monica.security.BoundedSecureDataRead.read(securityManager, generation) {
                            AccountFillPolicy.resolveAccountIdentifier(current, securityManager)
                        }
                        if (!securityManager.isDataReadCurrent(generation) || passwordSource?.isCurrent(current) != true) return@launch
                        if (!account.isNullOrBlank()) onCopy(autofillUsernameLabel, account, false)
                        else android.widget.Toast.makeText(context, autofillCopyAccountUnavailable, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            is PasswordItemAction.CopyPassword -> {
                if (authorizedForRead()) {
                    val generation = authorizationGeneration
                    copyJob?.cancel()
                    copyJob = coroutineScope.launch {
                        val current = passwordSource?.resolve(action.password) ?: return@launch
                        val value = takagi.ru.monica.security.BoundedSecureDataRead.read(securityManager, generation) {
                            AutofillSecretResolver.resolvePasswordOrNull(securityManager, current, "AutofillPickerV2").orEmpty()
                        }
                        if (!securityManager.isDataReadCurrent(generation) || passwordSource?.isCurrent(current) != true) return@launch
                        if (!value.isNullOrBlank()) onCopy(autofillPasswordLabel, value, true)
                        else android.widget.Toast.makeText(context, autofillCopyPasswordUnavailable, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            is PasswordItemAction.SmartCopyUsernameFirst -> {
                if (authorizedForRead()) {
                    val generation = authorizationGeneration
                    copyJob?.cancel()
                    copyJob = coroutineScope.launch { onSmartCopy(action.password, true, generation) }
                }
            }
            is PasswordItemAction.SmartCopyPasswordFirst -> {
                if (authorizedForRead()) {
                    val generation = authorizationGeneration
                    copyJob?.cancel()
                    copyJob = coroutineScope.launch { onSmartCopy(action.password, false, generation) }
                }
            }
            is PasswordItemAction.FillUsername -> onAutofill(action.password, false)
            is PasswordItemAction.FillPassword -> onAutofill(action.password, false)
            is PasswordItemAction.FillTotp -> onAutofill(action.password, false)
        }
    }


    if (!isAuthenticated) {
        takagi.ru.monica.autofill_ng.auth.AutofillDeviceVerification(
            onSuccess = { verifiedGeneration ->
                coroutineScope.launch {
                    val latest = takagi.ru.monica.utils.SettingsManager(context).settingsFlow.first()
                    if (!securityManager.isDataReadCurrent(verifiedGeneration)) return@launch
                    authorizationGeneration = verifiedGeneration
                    freshVerification = true
                    AutofillSessionGrants.grant(AutofillGrantContext(
                        args.applicationId.orEmpty(), args.webDomain,
                        args.interactionIdentifier, args.fieldSignatureKey,
                    ), enabled = latest.autofillKeepUnlocked && latest.autofillAuthRequired)
                    isAuthenticated = true
                }
            },
            onCancel = onClose,
        )
        return
    }

    LaunchedEffect(Unit) {
        try {
            selectedScope = autofillPreferences.v2DefaultScope.first()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AutofillLogger.e("PICKER", "Failed to restore picker defaults", error)
        }
        pickerDefaultsRestored = true
    }

    // One writer preserves event order; each event captures its complete immutable selection.
    val scopeWrites = remember { kotlinx.coroutines.channels.Channel<AutofillScope>(kotlinx.coroutines.channels.Channel.CONFLATED) }
    LaunchedEffect(autofillPreferences, scopeWrites) {
        for (scope in scopeWrites) {
            try {
                autofillPreferences.setV2DefaultScope(scope)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AutofillLogger.e("PICKER", "Failed to persist picker defaults", error)
            }
        }
    }
    DisposableEffect(scopeWrites) { onDispose { scopeWrites.close() } }
    fun changeScope(next: AutofillScope) {
        if (next == selectedScope) return
        activeDataLoadJob.get()?.cancel()
        copyJob?.cancel()
        passwordSource?.clear()
        walletFillRepository.clear()
        sourceScopeRevision++
        selectedScope = next
        selectedKeePassGroupPath = null
        selectedFolderId = null
        selectedPassword = null
        structuredCopyDialog = null
        scopeWrites.trySend(next)
    }

    val (appIcon, appName) = remember(args.applicationId) {
        args.applicationId?.let { packageName ->
            try {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(packageName, 0)
                val icon = pm.getApplicationIcon(appInfo)
                val name = pm.getApplicationLabel(appInfo).toString()
                icon to name
            } catch (e: Exception) {
                null to null
            }
        } ?: (null to null)
    }
    val markNonAutofillTargetLabel = remember(args.webDomain, appName, args.applicationId) {
        args.webDomain?.takeIf { it.isNotBlank() }
            ?: appName?.takeIf { it.isNotBlank() }
            ?: args.applicationId?.takeIf { it.isNotBlank() }
            ?: ""
    }
    
    val mdbxRegistrations by remember(appDb) { appDb.localMdbxDatabaseDao().getAvailableDatabases() }
        .collectAsState(initial = emptyList())
    val mdbxDatabases = remember(mdbxRegistrations) { mdbxRegistrations.filter { it.isUsable } }
    val mdbxNameById = remember(mdbxDatabases) { mdbxDatabases.associate { it.id to it.name } }

    val bitwardenVaults by appDb.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())
    val selectedVaultFolders by remember(appDb, selectedVaultId) {
        if (selectedVaultId != null) {
            appDb.bitwardenFolderDao().getFoldersByVaultFlow(selectedVaultId!!)
        } else {
            flowOf(emptyList<BitwardenFolder>())
        }
    }.collectAsState(initial = emptyList())

    LaunchedEffect(Unit) {
        AutofillLogger.i(
            "PICKER_UI",
            "Picker content mounted",
            metadata = mapOf(
                "manualMode" to isManualMode,
                "manualReason" to manualModeReason,
                "mainAppAuthenticated" to canSkipVerification,
                "autofillAuthRequired" to requireAuthentication,
                "iconCardsEnabled" to iconCardsEnabled,
                "responseAuth" to args.responseAuthMode,
                "idCount" to (args.autofillIds?.size ?: 0),
                "hintCount" to (args.autofillHints?.size ?: 0),
                "loginHintCount" to loginHintCount,
                "bankCardHintCount" to bankCardHintCount,
                "documentHintCount" to documentHintCount,
                "wantsPasswords" to requestProfile.wantsPasswords,
                "wantsBankCards" to requestProfile.wantsBankCards,
                "wantsDocuments" to requestProfile.wantsDocuments,
            )
        )
    }

    LaunchedEffect(
        isManualMode,
        canMarkAsNonAutofill,
        args.isSaveMode,
        args.fieldSignatureKey,
        args.applicationId,
        args.webDomain,
        appName,
        markNonAutofillTargetLabel,
    ) {
        AutofillLogger.i(
            "PICKER_UI",
            "Picker source diagnostics",
            metadata = mapOf(
                "manualMode" to isManualMode,
                "manualReason" to manualModeReason,
                "canMarkAsNonAutofill" to canMarkAsNonAutofill,
                "isSaveMode" to args.isSaveMode,
                "fieldSignaturePresent" to !args.fieldSignatureKey.isNullOrBlank(),
                "applicationId" to (args.applicationId ?: "none"),
                "webDomain" to (args.webDomain ?: "none"),
                "resolvedAppName" to (appName ?: "none"),
                "markTargetLabel" to if (markNonAutofillTargetLabel.isBlank()) "none" else markNonAutofillTargetLabel,
                "autofillIdCount" to (args.autofillIds?.size ?: 0),
            )
        )
    }

    // Wait for the saved scope before loading; each scope owns its results and loading state.
    LaunchedEffect(pickerDefaultsRestored, passwordSource, loadScopeToken) {
        if (!pickerDefaultsRestored) return@LaunchedEffect
        val source = passwordSource ?: return@LaunchedEffect
        val loadJob = currentCoroutineContext()[kotlinx.coroutines.Job]
        activeDataLoadJob.set(loadJob)
        val start = System.currentTimeMillis()
        isLoading = true
        try {
            val loadedData = withContext(Dispatchers.IO) {
                val embeddedWallet = walletFillRepository.loadEmbeddedItems(scopeAtComposition)
                val entries = source.load(scopeAtComposition).filterNot { it.isKeyCredential() }
                val urlRules = if ((args.suggestedPasswordIds != null && !args.refreshLoginSuggestions) ||
                    (args.applicationId.isNullOrBlank() && args.webDomain.isNullOrBlank())) emptyMap()
                    else source.urlRules(entries)
                AutofillPickerLoadedData(
                    suggestedPasswords = AutofillPickerSuggestions.load(entries, args, autofillPreferences, appName,
                        urlRules, activeScope = scopeAtComposition),
                    allPasswords = entries,
                    searchAppLabels = AutofillPickerSearch.loadAppLabels(entries) { packageName ->
                        try {
                            val manager = context.packageManager
                            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
                        } catch (_: android.content.pm.PackageManager.NameNotFoundException) { null }
                          catch (_: SecurityException) { null }
                    },
                    // Resolve legacy encrypted usernames once on IO. Presentation must never
                    // replace the original record passed to copy/fill/save actions.
                    displayUsernames = entries.associate { entry -> entry.id to
                        runCatching { AccountFillPolicy.resolveAccountIdentifier(entry, securityManager) }.getOrDefault("") },
                    allBankCards = secureItemRepository.getActiveItemsByType(ItemType.BANK_CARD).first()
                        .filter { it.mdbxDatabaseId == null && it.matchesWalletAutofillScope(scopeAtComposition) } +
                        (embeddedWallet + source.nativeWalletItems).filter { it.itemType == ItemType.BANK_CARD },
                    allDocuments = secureItemRepository.getActiveItemsByType(ItemType.DOCUMENT).first()
                        .filter { it.mdbxDatabaseId == null && it.matchesWalletAutofillScope(scopeAtComposition) } +
                        (embeddedWallet + source.nativeWalletItems).filter { it.itemType == ItemType.DOCUMENT },
                    allBillingAddresses = secureItemRepository.getActiveItemsByType(ItemType.BILLING_ADDRESS).first()
                        .filter { it.mdbxDatabaseId == null && it.matchesWalletAutofillScope(scopeAtComposition) } +
                        (embeddedWallet + source.nativeWalletItems).filter { it.itemType == ItemType.BILLING_ADDRESS }
                )
            }
            currentCoroutineContext().ensureActive()
            if (!isCurrentLoadScope() || !authorizedForRead() || !canPublishCredentials() ||
                !source.areCurrent(loadedData.allPasswords)) return@LaunchedEffect
            nativeGroups = source.groups
            unavailableNativeDatabases = source.unavailableDatabaseIds
            unavailableMdbxDatabases = source.unavailableMdbxDatabaseIds
            suggestedPasswords = loadedData.suggestedPasswords
            allPasswords = loadedData.allPasswords
            displayUsernames = loadedData.displayUsernames
            searchAppLabels = loadedData.searchAppLabels
            allBankCards = loadedData.allBankCards
            allDocuments = loadedData.allDocuments
            allBillingAddresses = loadedData.allBillingAddresses
            AutofillLogger.i(
                "PICKER_UI",
                "Picker data load complete",
                metadata = mapOf(
                    "suggestedRequested" to (args.suggestedPasswordIds?.size ?: 0),
                    "suggestedLoaded" to suggestedPasswords.size,
                    "allLoaded" to allPasswords.size,
                    "bankCardsLoaded" to allBankCards.size,
                    "documentsLoaded" to allDocuments.size,
                    "billingAddressesLoaded" to allBillingAddresses.size,
                    "elapsedMs" to (System.currentTimeMillis() - start)
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AutofillLogger.e(
                "PICKER_UI",
                "Picker data load failed",
                e,
                metadata = mapOf("elapsedMs" to (System.currentTimeMillis() - start))
            )
        } finally {
            if (isCurrentLoadScope() && currentCoroutineContext().isActive) isLoading = false
            activeDataLoadJob.compareAndSet(loadJob, null)
        }
    }

    LaunchedEffect(searchQuery, allPasswords, searchAppLabels) {
        val query = searchQuery.trim()
        if (query.isBlank()) {
            searchedPasswords = emptyList()
            isSearchLoading = false
            return@LaunchedEffect
        }
        searchedPasswords = emptyList()
        isSearchLoading = true
        try {
            // 防抖，避免每次按键都触发数据库搜索。
            delay(260)
            searchedPasswords = withContext(Dispatchers.IO) {
                allPasswords.filter { AutofillPickerSearch.matches(it, query, searchAppLabels[it.id].orEmpty()) }
            }
        } catch (e: Exception) {
            AutofillLogger.e("PICKER", "Error searching passwords", e)
            searchedPasswords = emptyList()
        } finally {
            isSearchLoading = false
        }
    }

    val keepassNameById = remember(keepassDatabases) {
        keepassDatabases.associate { it.id to it.name }
    }
    val vaultLabelById = remember(vaultRemarks, bitwardenVaults) {
        bitwardenVaults.associate { vault ->
            vault.id to (vault.displayLabel(vaultRemarks))
        }
    }
    val folderNameById = remember(selectedVaultFolders) {
        selectedVaultFolders.associate { it.bitwardenFolderId to it.name }
    }
    val keepassGroupsForSelectedDb = remember(allPasswords, allBankCards, allDocuments, allBillingAddresses, selectedKeePassDatabaseId, nativeGroups) {
        (sequenceOf(
            allPasswords.asSequence().map { Triple(it.keepassDatabaseId, it.keepassGroupPath, Unit) },
            allBankCards.asSequence().map { Triple(it.keepassDatabaseId, it.keepassGroupPath, Unit) },
            allDocuments.asSequence().map { Triple(it.keepassDatabaseId, it.keepassGroupPath, Unit) },
            allBillingAddresses.asSequence().map { Triple(it.keepassDatabaseId, it.keepassGroupPath, Unit) }
        )
            .flatten()
            .filter { it.first == selectedKeePassDatabaseId }
            .mapNotNull { it.second?.trim()?.takeIf { path -> path.isNotBlank() } } +
            nativeGroups[selectedKeePassDatabaseId].orEmpty().asSequence())
            .distinct()
            .sorted()
            .toList()
    }
    val hasUncategorizedKeepassEntries = remember(allPasswords, allBankCards, allDocuments, allBillingAddresses, selectedKeePassDatabaseId) {
        allPasswords.any { entry ->
            entry.keepassDatabaseId == selectedKeePassDatabaseId && entry.keepassGroupPath.isNullOrBlank()
        } || allBankCards.any { entry ->
            entry.keepassDatabaseId == selectedKeePassDatabaseId && entry.keepassGroupPath.isNullOrBlank()
        } || allDocuments.any { entry ->
            entry.keepassDatabaseId == selectedKeePassDatabaseId && entry.keepassGroupPath.isNullOrBlank()
        } || allBillingAddresses.any { entry ->
            entry.keepassDatabaseId == selectedKeePassDatabaseId && entry.keepassGroupPath.isNullOrBlank()
        }
    }
    val hasUncategorizedBitwardenEntries = remember(allPasswords, allBankCards, allDocuments, allBillingAddresses, selectedVaultId) {
        selectedVaultId != null && (
            allPasswords.any { entry ->
                entry.bitwardenVaultId == selectedVaultId && entry.bitwardenFolderId.isNullOrBlank()
            } || allBankCards.any { entry ->
                entry.bitwardenVaultId == selectedVaultId && entry.bitwardenFolderId.isNullOrBlank()
            } || allDocuments.any { entry ->
                entry.bitwardenVaultId == selectedVaultId && entry.bitwardenFolderId.isNullOrBlank()
            } || allBillingAddresses.any { entry ->
                entry.bitwardenVaultId == selectedVaultId && entry.bitwardenFolderId.isNullOrBlank()
            }
        )
    }

    val parsedBankCards by key(loadScopeToken, walletParseRevision) {
        produceState<List<Pair<SecureItem, BankCardData>>>(emptyList(), allBankCards, securityManager) {
            value = emptyList()
            val parsed = withContext(Dispatchers.IO) {
                allBankCards.mapNotNull { item ->
                    parseBankCardCandidate(item, walletValueDecoder(item, securityManager))
                }
            }
            if (isCurrentLoadScope() && authorizedForRead() && canPublishCredentials()) value = parsed
        }
    }
    val parsedDocuments by key(loadScopeToken, walletParseRevision) {
        produceState<List<Pair<SecureItem, DocumentData>>>(emptyList(), allDocuments, securityManager) {
            value = emptyList()
            val parsed = withContext(Dispatchers.IO) {
                allDocuments.mapNotNull { item ->
                    parseDocumentCandidate(item, walletValueDecoder(item, securityManager))
                }
            }
            if (isCurrentLoadScope() && authorizedForRead() && canPublishCredentials()) value = parsed
        }
    }
    val parsedBillingAddresses by key(loadScopeToken, walletParseRevision) {
        produceState<List<Pair<SecureItem, BillingAddressData>>>(emptyList(), allBillingAddresses, securityManager) {
            value = emptyList()
            val parsed = withContext(Dispatchers.IO) {
                allBillingAddresses.mapNotNull { item ->
                    parseBillingAddressCandidate(item, walletValueDecoder(item, securityManager))
                }
            }
            if (isCurrentLoadScope() && authorizedForRead() && canPublishCredentials()) value = parsed
        }
    }

    val credentialNumbers = remember(allPasswords, displayUsernames) {
        allPasswords.groupBy { it.passwordProjectKey() to displayUsernames[it.id] }.values
            .filter { it.size > 1 }.flatMap { group ->
                group.sortedBy { it.id }.mapIndexed { index, entry -> entry.id to index + 1 }
            }.toMap()
    }
    val basePasswords = if (searchQuery.isBlank()) allPasswords else searchedPasswords

    val sourceFilteredPasswords by remember(
        basePasswords,
        sourceFilter,
        selectedMdbxDatabaseId,
        selectedKeePassDatabaseId,
        selectedKeePassGroupPath,
        selectedVaultId,
        selectedFolderId
    ) {
        derivedStateOf {
            basePasswords.filter { entry ->
                when (sourceFilter) {
                    AutofillStorageSourceFilter.ALL -> true
                    AutofillStorageSourceFilter.LOCAL ->
                        entry.isLocalOnlyEntry()
                    AutofillStorageSourceFilter.KEEPASS -> {
                        val keepassId = entry.keepassDatabaseId
                        keepassId != null &&
                            (selectedKeePassDatabaseId == null || keepassId == selectedKeePassDatabaseId) &&
                            when (selectedKeePassGroupPath) {
                                null -> true
                                KEEPASS_GROUP_UNCATEGORIZED -> entry.keepassGroupPath.isNullOrBlank()
                                else -> entry.keepassGroupPath == selectedKeePassGroupPath
                            }
                    }
                    AutofillStorageSourceFilter.MDBX -> entry.matchesAutofillScope(scopeAtComposition)
                    AutofillStorageSourceFilter.BITWARDEN -> {
                        val vaultId = entry.bitwardenVaultId
                        vaultId != null &&
                            (selectedVaultId == null || vaultId == selectedVaultId) &&
                            when (selectedFolderId) {
                                null -> true
                                BITWARDEN_FOLDER_UNCATEGORIZED -> entry.bitwardenFolderId.isNullOrBlank()
                                else -> entry.bitwardenFolderId == selectedFolderId
                            }
                    }
                }
            }
        }
    }

    val filteredPasswords by remember(sourceFilteredPasswords, searchQuery) {
        derivedStateOf {
            if (searchQuery.isBlank()) {
                sourceFilteredPasswords
            } else {
                sourceFilteredPasswords
            }
        }
    }

    val filteredBankCards by remember(
        parsedBankCards,
        sourceFilter,
        selectedMdbxDatabaseId,
        selectedKeePassDatabaseId,
        selectedKeePassGroupPath,
        selectedVaultId,
        selectedFolderId,
        searchQuery
    ) {
        derivedStateOf {
            parsedBankCards.filter { (item, data) ->
                item.matchesAutofillSourceFilter(
                    sourceFilter = sourceFilter,
                    selectedKeePassDatabaseId = selectedKeePassDatabaseId,
                    selectedKeePassGroupPath = selectedKeePassGroupPath,
                    selectedVaultId = selectedVaultId,
                    selectedFolderId = selectedFolderId,
                    selectedMdbxDatabaseId = selectedMdbxDatabaseId
                ) && (searchQuery.isBlank() || item.title.contains(searchQuery.trim(), ignoreCase = true) || data.matchesAutofillSearch(searchQuery))
            }
        }
    }

    val filteredDocuments by remember(
        parsedDocuments,
        sourceFilter,
        selectedMdbxDatabaseId,
        selectedKeePassDatabaseId,
        selectedKeePassGroupPath,
        selectedVaultId,
        selectedFolderId,
        searchQuery
    ) {
        derivedStateOf {
            parsedDocuments.filter { (item, data) ->
                item.matchesAutofillSourceFilter(
                    sourceFilter = sourceFilter,
                    selectedKeePassDatabaseId = selectedKeePassDatabaseId,
                    selectedKeePassGroupPath = selectedKeePassGroupPath,
                    selectedVaultId = selectedVaultId,
                    selectedFolderId = selectedFolderId,
                    selectedMdbxDatabaseId = selectedMdbxDatabaseId
                ) && (searchQuery.isBlank() || item.title.contains(searchQuery.trim(), ignoreCase = true) || data.matchesAutofillSearch(searchQuery))
            }
        }
    }

    val filteredBillingAddresses by remember(
        parsedBillingAddresses,
        sourceFilter,
        selectedMdbxDatabaseId,
        selectedKeePassDatabaseId,
        selectedKeePassGroupPath,
        selectedVaultId,
        selectedFolderId,
        searchQuery
    ) {
        derivedStateOf {
            parsedBillingAddresses.filter { (item, data) ->
                item.matchesAutofillSourceFilter(
                    sourceFilter = sourceFilter,
                    selectedKeePassDatabaseId = selectedKeePassDatabaseId,
                    selectedKeePassGroupPath = selectedKeePassGroupPath,
                    selectedVaultId = selectedVaultId,
                    selectedFolderId = selectedFolderId,
                    selectedMdbxDatabaseId = selectedMdbxDatabaseId
                ) && (searchQuery.isBlank() || item.title.contains(searchQuery.trim(), ignoreCase = true) || data.matchesAutofillSearch(searchQuery))
            }
        }
    }

    val continuedType = when {
        canDirectFillDocument && filteredDocuments.any { isIdentityContinuation(it.first) } -> AutofillPickerContentType.DOCUMENT
        canDirectFillBillingAddress && filteredBillingAddresses.any { isIdentityContinuation(it.first) } -> AutofillPickerContentType.BILLING_ADDRESS
        else -> null
    }
    // A saved identity can supply a billing address or a split phone number. If the default
    // address tab has no entries, show the available source after loading; never select an item.
    val availableType = continuedType ?: AutofillPickerContentType.DOCUMENT.takeIf {
        !isLoading && selectedContentType == AutofillPickerContentType.BILLING_ADDRESS &&
            filteredBillingAddresses.isEmpty() && canDirectFillDocument && filteredDocuments.isNotEmpty()
    }
    LaunchedEffect(availableType) {
        if (!identityTabChosen && availableType != null && searchQuery.isBlank()) {
            selectedContentType = availableType
            identityTabChosen = true
        }
    }

    val filteredPasswordIds = remember(filteredPasswords) { filteredPasswords.map { it.id }.toHashSet() }
    val suggestedHiddenByCurrentFilter by remember(suggestedPasswords, filteredPasswordIds) {
        derivedStateOf {
            suggestedPasswords.count { it.id !in filteredPasswordIds }
        }
    }
    val visibleSuggestedPasswords = if (searchQuery.isBlank()) {
        suggestedPasswords.filter { it.id in filteredPasswordIds }
    } else {
        emptyList()
    }

    val filterSummary = when (sourceFilter) {
        AutofillStorageSourceFilter.ALL -> stringResource(R.string.filter_all)
        AutofillStorageSourceFilter.LOCAL -> stringResource(R.string.filter_local_only)
        AutofillStorageSourceFilter.KEEPASS -> {
            val databaseLabel = if (selectedKeePassDatabaseId == null) stringResource(R.string.password_picker_all_databases)
                else keepassNameById[selectedKeePassDatabaseId] ?: stringResource(R.string.autofill_selected_source_unavailable)
            val groupLabel = when (selectedKeePassGroupPath) {
                null -> null
                KEEPASS_GROUP_UNCATEGORIZED -> stringResource(R.string.category_none)
                else -> decodeKeePassPathForDisplay(selectedKeePassGroupPath)
            }
            if (groupLabel.isNullOrBlank()) {
                "${stringResource(R.string.filter_keepass)} · $databaseLabel"
            } else {
                "${stringResource(R.string.filter_keepass)} · $databaseLabel · $groupLabel"
            }
        }
        AutofillStorageSourceFilter.MDBX -> {
            val databaseLabel = if (selectedMdbxDatabaseId == null) stringResource(R.string.password_picker_all_databases)
                else mdbxNameById[selectedMdbxDatabaseId] ?: stringResource(R.string.autofill_selected_source_unavailable)
            "${stringResource(R.string.filter_mdbx)} · $databaseLabel"
        }
        AutofillStorageSourceFilter.BITWARDEN -> {
            val vaultLabel = if (selectedVaultId == null) stringResource(R.string.password_picker_all_vaults)
                else vaultLabelById[selectedVaultId] ?: stringResource(R.string.autofill_selected_source_unavailable)
            val folderLabel = when (selectedFolderId) {
                null -> null
                BITWARDEN_FOLDER_UNCATEGORIZED -> stringResource(R.string.category_none)
                else -> selectedFolderId?.let { folderNameById[it] }
            }
            if (folderLabel.isNullOrBlank()) {
                "${stringResource(R.string.filter_bitwarden)} · $vaultLabel"
            } else {
                "${stringResource(R.string.filter_bitwarden)} · $vaultLabel · $folderLabel"
            }
        }
    }

    val activeFilterCount = when (sourceFilter) {
        AutofillStorageSourceFilter.ALL -> 0
        AutofillStorageSourceFilter.LOCAL -> 1
        AutofillStorageSourceFilter.MDBX -> 1 + (if (selectedMdbxDatabaseId != null) 1 else 0)
        AutofillStorageSourceFilter.KEEPASS -> 1 +
            (if (selectedKeePassDatabaseId != null) 1 else 0) +
            (if (selectedKeePassGroupPath != null) 1 else 0)
        AutofillStorageSourceFilter.BITWARDEN -> 1 +
            (if (selectedVaultId != null) 1 else 0) +
            (if (selectedFolderId != null) 1 else 0)
    }

    val filterTokens = when (sourceFilter) {
        AutofillStorageSourceFilter.ALL -> listOf(stringResource(R.string.filter_all))
        AutofillStorageSourceFilter.LOCAL -> listOf(stringResource(R.string.filter_local_only))
        AutofillStorageSourceFilter.KEEPASS -> buildList {
            add(stringResource(sourceFilter.labelResId()))
            selectedKeePassDatabaseId?.let { keepassNameById[it] }?.let(::add)
            when (selectedKeePassGroupPath) {
                null -> Unit
                KEEPASS_GROUP_UNCATEGORIZED -> add(stringResource(R.string.category_none))
                else -> selectedKeePassGroupPath?.let { add(decodeKeePassPathForDisplay(it)) }
            }
        }
        AutofillStorageSourceFilter.MDBX -> buildList {
            add(stringResource(R.string.filter_mdbx))
            if (selectedMdbxDatabaseId != null) add(mdbxNameById[selectedMdbxDatabaseId]
                ?: stringResource(R.string.autofill_selected_source_unavailable))
        }
        AutofillStorageSourceFilter.BITWARDEN -> buildList {
            add(stringResource(sourceFilter.labelResId()))
            selectedVaultId?.let { vaultLabelById[it] }?.let(::add)
            when (selectedFolderId) {
                null -> Unit
                BITWARDEN_FOLDER_UNCATEGORIZED -> add(stringResource(R.string.category_none))
                else -> {
                    val folderLabel = folderNameById[selectedFolderId]
                        .orEmpty()
                        .ifBlank { selectedFolderId ?: "" }
                    if (folderLabel.isNotBlank()) add(folderLabel)
                }
            }
        }
    }.filter { it.isNotBlank() }

    LaunchedEffect(
        isLoading,
        isSearchLoading,
        sourceFilter,
        selectedMdbxDatabaseId,
        selectedKeePassDatabaseId,
        selectedKeePassGroupPath,
        selectedVaultId,
        selectedFolderId,
        searchQuery.length,
        allPasswords.size,
        allBankCards.size,
        allDocuments.size,
        allBillingAddresses.size,
        suggestedPasswords.size,
        filteredPasswords.size,
        visibleSuggestedPasswords.size,
        suggestedHiddenByCurrentFilter,
        filteredBankCards.size,
        filteredDocuments.size,
        filteredBillingAddresses.size
    ) {
        AutofillLogger.d(
            "PICKER_UI",
            "UI state snapshot",
            metadata = mapOf(
                "isLoading" to isLoading,
                "isSearchLoading" to isSearchLoading,
                "queryLen" to searchQuery.length,
                "sourceFilter" to sourceFilter.name,
                "allCount" to allPasswords.size,
                "bankCardCount" to allBankCards.size,
                "documentCount" to allDocuments.size,
                "billingAddressCount" to allBillingAddresses.size,
                "suggestedCount" to suggestedPasswords.size,
                "filteredCount" to filteredPasswords.size,
                "visibleSuggestedCount" to visibleSuggestedPasswords.size,
                "suggestedHiddenByCurrentFilter" to suggestedHiddenByCurrentFilter,
                "filteredBankCards" to filteredBankCards.size,
                "filteredDocuments" to filteredDocuments.size,
                "filteredBillingAddresses" to filteredBillingAddresses.size,
                "selectedKeePassDb" to (selectedKeePassDatabaseId ?: -1L),
                "selectedKeePassGroupSet" to (selectedKeePassGroupPath != null),
                "selectedVaultId" to (selectedVaultId ?: -1L),
                "selectedFolderSet" to (selectedFolderId != null)
            )
        )
    }

    val application = context.applicationContext as Application
    val addMenuActions = remember(addTargets, generatedPasswordOptions) {
        buildList {
            add(
                AutofillFabMenuAction(
                    icon = Icons.Default.Password,
                    labelRes = R.string.autofill_generate_password,
                    onClick = {
                        useGeneratedPasswordForNextAdd = false
                        generatedPassword = generateAutofillPassword(generatedPasswordOptions)
                        showGeneratedPasswordSheet = true
                    }
                )
            )
            addAll(addTargets.map { target ->
                when (target) {
                    AutofillAddTarget.PASSWORD -> AutofillFabMenuAction(
                        icon = Icons.Default.Lock,
                        labelRes = R.string.item_type_password,
                        onClick = {
                            useGeneratedPasswordForNextAdd = false
                            pendingAddTarget = AutofillAddTarget.PASSWORD
                            currentScreen = "add"
                        }
                    )
                    AutofillAddTarget.DOCUMENT -> AutofillFabMenuAction(
                        icon = Icons.Default.Badge,
                        labelRes = R.string.item_type_document,
                        onClick = { pendingAddTarget = AutofillAddTarget.DOCUMENT; currentScreen = "add" }
                    )
                    AutofillAddTarget.BANK_CARD -> AutofillFabMenuAction(
                        icon = Icons.Default.CreditCard,
                        labelRes = R.string.item_type_bank_card,
                        onClick = { pendingAddTarget = AutofillAddTarget.BANK_CARD; currentScreen = "add" }
                    )
                    AutofillAddTarget.BILLING_ADDRESS -> AutofillFabMenuAction(
                        icon = Icons.Default.Home,
                        labelRes = R.string.add_billing_address,
                        onClick = { pendingAddTarget = AutofillAddTarget.BILLING_ADDRESS; currentScreen = "add" }
                    )
                }
            })
        }
    }
    val handleBankCardClick: (SecureItem, BankCardData) -> Unit = { item, _ ->
        coroutineScope.launch {
            val current = if (item.mdbxDatabaseId != null) passwordSource?.resolveCurrentWallet(item)
                else walletFillRepository.resolveCurrent(item)
            val parsed = current?.let { parseBankCardCandidate(it, walletValueDecoder(it, securityManager)) }
            if (!isCurrentLoadScope() || !authorizedForRead() || !canPublishCredentials() ||
                (current?.mdbxDatabaseId != null && passwordSource?.isWalletCurrent(current) != true)) return@launch
            if (parsed == null) {
                android.widget.Toast.makeText(context, R.string.ime_custom_field_unavailable, android.widget.Toast.LENGTH_SHORT).show()
            } else if (canDirectFillBankCard) {
                onAutofillBankCard(parsed.first, if (!liveNotificationMode) null
                    else if (parsed.first.mdbxDatabaseId != null) passwordSource?.notificationWalletValidation(parsed.first)
                    else walletFillRepository.notificationValidation(parsed.first))
            } else {
                structuredCopyDialog = StructuredAutofillCopyDialogState.BankCard(parsed.first, parsed.second)
            }
        }
    }
    val handleDocumentClick: (SecureItem, DocumentData) -> Unit = { item, _ ->
        coroutineScope.launch {
            val current = if (item.mdbxDatabaseId != null) passwordSource?.resolveCurrentWallet(item)
                else walletFillRepository.resolveCurrent(item)
            val parsed = current?.let { parseDocumentCandidate(it, walletValueDecoder(it, securityManager)) }
            if (!isCurrentLoadScope() || !authorizedForRead() || !canPublishCredentials() ||
                (current?.mdbxDatabaseId != null && passwordSource?.isWalletCurrent(current) != true)) return@launch
            if (parsed == null) {
                android.widget.Toast.makeText(context, R.string.ime_custom_field_unavailable, android.widget.Toast.LENGTH_SHORT).show()
            } else if (canDirectFillDocument) {
                onAutofillDocument(parsed.first, if (!liveNotificationMode) null
                    else if (parsed.first.mdbxDatabaseId != null) passwordSource?.notificationWalletValidation(parsed.first)
                    else walletFillRepository.notificationValidation(parsed.first))
            } else {
                structuredCopyDialog = StructuredAutofillCopyDialogState.Document(parsed.first, parsed.second)
            }
        }
    }
    val handleBillingAddressClick: (SecureItem, BillingAddressData) -> Unit = { item, _ ->
        coroutineScope.launch {
            val current = if (item.mdbxDatabaseId != null) passwordSource?.resolveCurrentWallet(item)
                else walletFillRepository.resolveCurrent(item)
            val parsed = current?.let { parseBillingAddressCandidate(it, walletValueDecoder(it, securityManager)) }
            if (!isCurrentLoadScope() || !authorizedForRead() || !canPublishCredentials() ||
                (current?.mdbxDatabaseId != null && passwordSource?.isWalletCurrent(current) != true)) return@launch
            if (parsed == null) {
                android.widget.Toast.makeText(context, R.string.ime_custom_field_unavailable, android.widget.Toast.LENGTH_SHORT).show()
            } else if (canDirectFillBillingAddress) {
                onAutofillBillingAddress(parsed.first, if (!liveNotificationMode) null
                    else if (parsed.first.mdbxDatabaseId != null) passwordSource?.notificationWalletValidation(parsed.first)
                    else walletFillRepository.notificationValidation(parsed.first))
            } else {
                structuredCopyDialog = StructuredAutofillCopyDialogState.BillingAddress(parsed.first, parsed.second)
            }
        }
    }
    val navigateBackToList: () -> Unit = {
        pendingAddTarget = null
        reloadRevision++
        currentScreen = "list"
    }

    if (showMarkAsNonAutofillDialog && canMarkAsNonAutofill) {
        AlertDialog(
            onDismissRequest = { showMarkAsNonAutofillDialog = false },
            title = {
                Text(text = stringResource(R.string.autofill_mark_not_field_dialog_title))
            },
            text = {
                Text(
                    text = if (markNonAutofillTargetLabel.isNotBlank()) {
                        stringResource(
                            R.string.autofill_mark_not_field_dialog_message_with_target,
                            markNonAutofillTargetLabel,
                        )
                    } else {
                        stringResource(R.string.autofill_mark_not_field_dialog_message)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMarkAsNonAutofillDialog = false
                        onMarkAsNonAutofill()
                    }
                ) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAsNonAutofillDialog = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }

    structuredCopyDialog?.let { dialogState ->
        val compatibleType = when (dialogState) {
            is StructuredAutofillCopyDialogState.BankCard -> requestProfile.wantsBankCards
            is StructuredAutofillCopyDialogState.Document -> requestProfile.wantsDocuments
            is StructuredAutofillCopyDialogState.BillingAddress -> requestProfile.wantsBillingAddresses
        }
        val needsAccessibility = compatibleType && notificationEntry &&
            !MonicaAccessibilityService.isCredentialFillAvailable(context)
        val unavailableMessage = when {
            needsAccessibility -> stringResource(if (liveNotificationMode) R.string.live_notification_setup_message
                else R.string.autofill_accessibility_setup_message)
            compatibleType -> stringResource(R.string.autofill_active_fill_target_unavailable)
            else -> null
        }
        StructuredAutofillCopyDialog(
            state = dialogState,
            detectedTypeLabel = detectedAutofillTypeLabel,
            unavailableMessage = unavailableMessage,
            onEnableAccessibility = if (needsAccessibility) ({ showAccessibilitySetup = true }) else null,
            // A notification is not a framework authentication callback. Return to the
            // original form without retaining selected values or enabling another service.
            onReturnToForm = if (liveNotificationMode && compatibleType) ({
                structuredCopyDialog = null
                onClose()
            }) else null,
            onCopy = { action ->
                structuredCopyDialog = null
                val item = when (dialogState) {
                    is StructuredAutofillCopyDialogState.BankCard -> dialogState.item
                    is StructuredAutofillCopyDialogState.Document -> dialogState.item
                    is StructuredAutofillCopyDialogState.BillingAddress -> dialogState.item
                }
                copyJob?.cancel()
                copyJob = coroutineScope.launch {
                    val current = if (item.mdbxDatabaseId != null) passwordSource?.resolveCurrentWallet(item)
                        else walletFillRepository.resolveCurrent(item)
                    if (current != item || !isCurrentLoadScope() || !authorizedForRead() || !canPublishCredentials() ||
                        (item.mdbxDatabaseId != null && passwordSource?.isWalletCurrent(item) != true)) return@launch
                    onCopy(action.label, action.value, action.sensitive)
                }
            },
            onDismiss = { structuredCopyDialog = null }
        )
    }

    if (showGeneratedPasswordSheet) {
        GeneratedPasswordBottomSheet(
            fillLabelRes = if (notificationEntry) R.string.autofill_accessibility_fill else R.string.autofill_generated_password_fill,
            password = generatedPassword,
            options = generatedPasswordOptions,
            onRefresh = { generatedPassword = generateAutofillPassword(generatedPasswordOptions) },
            onLengthChange = { length ->
                generatedPasswordLength = length
                generatedPassword = generateAutofillPassword(generatedPasswordOptions.copy(length = length))
            },
            onUppercaseChange = { enabled ->
                generatedIncludeUppercase = enabled
                generatedPassword = generateAutofillPassword(generatedPasswordOptions.copy(includeUppercase = enabled))
            },
            onLowercaseChange = { enabled ->
                generatedIncludeLowercase = enabled
                generatedPassword = generateAutofillPassword(generatedPasswordOptions.copy(includeLowercase = enabled))
            },
            onNumbersChange = { enabled ->
                generatedIncludeNumbers = enabled
                generatedPassword = generateAutofillPassword(generatedPasswordOptions.copy(includeNumbers = enabled))
            },
            onSymbolsChange = { enabled ->
                generatedIncludeSymbols = enabled
                generatedPassword = generateAutofillPassword(generatedPasswordOptions.copy(includeSymbols = enabled))
            },
            onReadableModeChange = { enabled ->
                generatedExcludeSimilar = enabled
                generatedExcludeAmbiguous = enabled
                generatedPassword = generateAutofillPassword(
                    generatedPasswordOptions.copy(
                        excludeSimilar = enabled,
                        excludeAmbiguous = enabled
                    )
                )
            },
            onCopy = {
                if (authorizedForRead()) onCopyGeneratedPassword(generatedPassword)
                showGeneratedPasswordSheet = false
            },
            onFill = {
                showGeneratedPasswordSheet = false
                if (authorizedForRead()) {
                    if (notificationEntry && !MonicaAccessibilityService.isCredentialFillAvailable(context)) showAccessibilitySetup = true
                    else onFillGeneratedPassword(generatedPassword)
                }
            },
            onSaveAsNew = {
                showGeneratedPasswordSheet = false
                useGeneratedPasswordForNextAdd = true
                pendingAddTarget = AutofillAddTarget.PASSWORD
                currentScreen = "add"
            },
            onDismiss = { showGeneratedPasswordSheet = false }
        )
    }
    
    // 根据当前屏幕显示内容 - 带动画过渡
    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = {
            if (targetState == "list") {
                // 返回列表：从左滑入
                (slideInHorizontally(animationSpec = tween(300)) { -it } + fadeIn(tween(300)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(300)) { it } + fadeOut(tween(300)))
            } else {
                // 进入子页面：从右滑入
                (slideInHorizontally(animationSpec = tween(300)) { it } + fadeIn(tween(300)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(300)) { -it } + fadeOut(tween(300)))
            }
        },
        label = "screen_transition"
    ) { screen ->
        when (screen) {
        "list" -> {
            // 根据模式显示不同标题
            val showTargetContext = !isManualMode || showTargetContextInManualMode
            val title = when {
                args.isSaveMode -> stringResource(R.string.autofill_save_form_data)
                isManualMode && !showTargetContextInManualMode -> stringResource(R.string.autofill_manual_quick_copy)
                else -> stringResource(R.string.autofill_with_monica)
            }
            
            AutofillScaffold(
                topBar = {
                    AutofillHeader(
                        title = title,
                        username = if (showTargetContext) args.capturedUsername else null,
                        password = if (showTargetContext) args.capturedPassword else null,
                        applicationId = if (showTargetContext) args.applicationId else null,
                        webDomain = if (showTargetContext) args.webDomain else null,
                        appIcon = if (showTargetContext) appIcon else null,
                        appName = if (showTargetContext) appName else stringResource(R.string.autofill_select_password_and_copy),
                        onClose = onClose
                    )
                }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Controls and entries share one viewport: short landscape windows and
                    // expanded filters must never consume the entire height above the list.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("autofill_picker_scroll"),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        item(key = "picker_search") {
                            AutofillExpressiveSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                showMarkButton = canMarkAsNonAutofill,
                                onMarkClick = { showMarkAsNonAutofillDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        item(key = "picker_filters") {
                            AutofillFilterTrigger(
                                sourceFilter = sourceFilter,
                                summary = filterSummary,
                                chips = filterTokens,
                                activeFilterCount = activeFilterCount,
                                expanded = isFilterExpanded,
                                onClick = { if (pickerDefaultsRestored) isFilterExpanded = !isFilterExpanded },
                                panelContent = {
                                    AutofillFilterPanelBody(
                                        sourceFilter = sourceFilter,
                                        activeFilterCount = activeFilterCount,
                                        keepassDatabases = keepassDatabases,
                                        keepassNameById = keepassNameById,
                                        selectedKeePassDatabaseId = selectedKeePassDatabaseId,
                                        selectedKeePassGroupPath = selectedKeePassGroupPath,
                                        keepassGroupsForSelectedDb = keepassGroupsForSelectedDb,
                                        hasUncategorizedKeepassEntries = hasUncategorizedKeepassEntries,
                                        bitwardenVaults = bitwardenVaults,
                                        vaultLabelById = vaultLabelById,
                                        selectedVaultId = selectedVaultId,
                                        selectedFolderId = selectedFolderId,
                                        selectedVaultFolders = selectedVaultFolders,
                                        folderNameById = folderNameById,
                                        hasUncategorizedBitwardenEntries = hasUncategorizedBitwardenEntries,
                                        mdbxDatabases = mdbxDatabases,
                                        mdbxNameById = mdbxNameById,
                                        selectedMdbxDatabaseId = selectedMdbxDatabaseId,
                                        onSourceFilterChange = { next ->
                                            if (next != selectedScope.toDefaultSourceFilter().toUiFilter()) changeScope(next.toPreferenceFilter().toAutofillScope())
                                        },
                                        onSelectKeePassDatabase = { changeScope(AutofillScope.KeePass(it)) },
                                        onSelectKeePassGroup = { selectedKeePassGroupPath = it; copyJob?.cancel(); structuredCopyDialog = null },
                                        onSelectVault = { changeScope(AutofillScope.Bitwarden(it)) },
                                        onSelectFolder = { selectedFolderId = it; copyJob?.cancel(); structuredCopyDialog = null },
                                        onSelectMdbxDatabase = { changeScope(AutofillScope.Mdbx(it)) },
                                        onResetAllFilters = { changeScope(AutofillScope.All) }
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                            )
                        }
                        item(key = "picker_types") {
                            AutofillPickerContentTypeTabs(
                                selectedType = selectedContentType,
                                passwordCount = filteredPasswords.size,
                                bankCardCount = filteredBankCards.size,
                                documentCount = filteredDocuments.size,
                                billingAddressCount = filteredBillingAddresses.size,
                                onSelectType = { identityTabChosen = true; selectedContentType = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )
                        }
                        if (unavailableNativeDatabases.isNotEmpty() &&
                            (sourceFilter == AutofillStorageSourceFilter.ALL ||
                                sourceFilter == AutofillStorageSourceFilter.KEEPASS &&
                                (selectedKeePassDatabaseId == null || selectedKeePassDatabaseId in unavailableNativeDatabases))) {
                            item(key = "picker_keepass_error") {
                                Text(stringResource(R.string.keepass_native_load_failed),
                                    modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (unavailableMdbxDatabases.isNotEmpty() ||
                            (selectedMdbxDatabaseId != null && selectedMdbxDatabaseId !in mdbxNameById)) {
                            item(key = "picker_mdbx_error") {
                                Text(stringResource(R.string.autofill_selected_source_unavailable),
                                    modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (isLoading) {
                            item(key = "picker_loading") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 128.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PasswordListInitialLoadingIndicator()
                                }
                            }
                        } else {
                            when (selectedContentType) {
                                AutofillPickerContentType.ACCOUNT -> {
                                    val showSuggestedSection = searchQuery.isBlank() &&
                                        visibleSuggestedPasswords.isNotEmpty()
                                    val suggestedIds = visibleSuggestedPasswords.map { it.id }.toSet()
                                    val mainPasswords = if (showSuggestedSection) {
                                        filteredPasswords.filter { it.id !in suggestedIds }
                                    } else {
                                        filteredPasswords
                                    }
                                    val showNoSuggestionsHint = sourceFilter == AutofillStorageSourceFilter.ALL &&
                                        selectedKeePassDatabaseId == null &&
                                        selectedKeePassGroupPath == null &&
                                        selectedVaultId == null &&
                                        selectedFolderId == null &&
                                        searchQuery.isBlank() &&
                                        visibleSuggestedPasswords.isEmpty()

                                    if (isSearchLoading) {
                                        item(key = "search_loading") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            }
                                        }
                                    }

                                    if (showSuggestedSection) {
                                        item {
                                            Text(
                                                text = stringResource(R.string.autofill_suggested_fill),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }

                                        itemsIndexed(
                                            items = visibleSuggestedPasswords,
                                            key = { _, entry -> "suggested_${entry.id}" }
                                        ) { index, password ->
                                            SuggestedPasswordListItem(
                                                password = password,
                                                index = index,
                                                count = visibleSuggestedPasswords.size,
                                                displayUsernameOverride = displayUsernames[password.id],
                                            credentialLabel = credentialNumbers[password.id]?.let { stringResource(R.string.project_credential_password_number, it) },
                                                iconCardsEnabled = iconCardsEnabled,
                                                showSmartCopyOptions = hasNotificationPermission,
                                                showFrameworkFillActions = !notificationEntry,
                                                onAction = handlePasswordAction
                                            )
                                        }

                                        item {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                    }

                                    if (showNoSuggestionsHint) {
                                        item {
                                            NoSuggestionsHint()
                                        }
                                    }

                                    if (mainPasswords.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = if (showSuggestedSection) {
                                                    stringResource(R.string.autofill_other_entries)
                                                } else {
                                                    when (sourceFilter) {
                                                        AutofillStorageSourceFilter.ALL -> stringResource(R.string.autofill_all_entries)
                                                        AutofillStorageSourceFilter.LOCAL -> stringResource(R.string.filter_local_only)
                                                        AutofillStorageSourceFilter.KEEPASS -> stringResource(R.string.filter_keepass)
                                                        AutofillStorageSourceFilter.BITWARDEN -> stringResource(R.string.filter_bitwarden)
                                                        AutofillStorageSourceFilter.MDBX -> stringResource(R.string.filter_mdbx)
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }
                                    } else if (!showNoSuggestionsHint) {
                                        item {
                                            EmptyPasswordState(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 160.dp)
                                                    .padding(top = 32.dp)
                                            )
                                        }
                                    }

                                    itemsIndexed(
                                        items = mainPasswords,
                                        key = { _, entry -> entry.id }
                                    ) { index, password ->
                                        PasswordListItem(
                                            password = password,
                                            index = index,
                                            count = mainPasswords.size,
                                            displayUsernameOverride = displayUsernames[password.id],
                                            credentialLabel = credentialNumbers[password.id]?.let { stringResource(R.string.project_credential_password_number, it) },
                                            showDropdownMenu = true,
                                            iconCardsEnabled = iconCardsEnabled,
                                            showSmartCopyOptions = hasNotificationPermission,
                                            showFrameworkFillActions = !notificationEntry,
                                            onAction = handlePasswordAction
                                        )
                                    }

                                }
                                AutofillPickerContentType.PAYMENT -> {
                                    if (filteredBankCards.isNotEmpty()) {
                                        item(key = "cards_header") {
                                            Text(
                                                text = stringResource(R.string.item_type_bank_card),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }
                                        items(
                                            items = filteredBankCards,
                                            key = { (item, _) -> "card_${item.id}" }
                                        ) { (item, data) ->
                                            AutofillStructuredItemCard(
                                                title = bankCardDisplayTitle(item, data),
                                                icon = Icons.Default.CreditCard,
                                                subtitle = bankCardDisplaySubtitle(data),
                                                billingAddress = bankCardBillingAddressDisplay(data),
                                                onClick = { handleBankCardClick(item, data) }
                                            )
                                        }
                                    } else {
                                        item {
                                            EmptyPasswordState(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 160.dp)
                                                    .padding(top = 32.dp)
                                            )
                                        }
                                    }

                                }
                                AutofillPickerContentType.DOCUMENT -> {
                                    if (filteredDocuments.isNotEmpty()) {
                                        item(key = "documents_header") {
                                            Text(
                                                text = stringResource(R.string.item_type_document),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }
                                        items(
                                            items = filteredDocuments.sortedByDescending { isIdentityContinuation(it.first) },
                                            key = { (item, _) -> "document_${item.id}" }
                                        ) { (item, data) ->
                                            AutofillStructuredItemCard(
                                                title = if (isIdentityContinuation(item)) stringResource(R.string.autofill_identity_continue, documentDisplayTitle(item, data)) else documentDisplayTitle(item, data),
                                                icon = Icons.Default.Badge,
                                                subtitle = documentDisplaySubtitle(data),
                                                billingAddress = documentBillingAddressDisplay(data),
                                                onClick = { handleDocumentClick(item, data) }
                                            )
                                        }
                                    } else {
                                        item {
                                            EmptyPasswordState(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 160.dp)
                                                    .padding(top = 32.dp)
                                            )
                                        }
                                    }

                                }
                                AutofillPickerContentType.BILLING_ADDRESS -> {
                                    if (filteredBillingAddresses.isNotEmpty()) {
                                        item(key = "billing_addresses_header") {
                                            Text(
                                                text = stringResource(R.string.billing_address),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                            )
                                        }
                                        items(
                                            items = filteredBillingAddresses.sortedByDescending { isIdentityContinuation(it.first) },
                                            key = { (item, _) -> "billing_address_${item.id}" }
                                        ) { (item, data) ->
                                            AutofillStructuredItemCard(
                                                title = if (isIdentityContinuation(item)) stringResource(R.string.autofill_identity_continue, billingAddressDisplayTitle(item, data)) else billingAddressDisplayTitle(item, data),
                                                icon = Icons.Default.Home,
                                                subtitle = billingAddressDisplaySubtitle(data),
                                                billingAddress = data.toAutofillAddressForPicker(),
                                                onClick = { handleBillingAddressClick(item, data) }
                                            )
                                        }
                                    } else {
                                        item {
                                            EmptyPasswordState(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 160.dp)
                                                    .padding(top = 32.dp)
                                            )
                                        }
                                    }

                                }
                            }
                        }
                    }

                    if (addMenuActions.isNotEmpty()) {
                        AutofillFabMenu(
                            menuActions = addMenuActions,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp)
                        )
                    }
                }
            }
        }
        
        "detail" -> {
            selectedPassword?.let { password ->
                InlinePasswordDetailContent(
                    password = password,
                    securityManager = securityManager,
                    authorizationGeneration = authorizationGeneration,
                    canPublishCredentials = { canPublishCredentials() && passwordSource?.isCurrent(password) == true },
                    resolveCurrent = { passwordSource?.resolve(password) },
                    onAutofill = { onAutofill(password, false) },
                    onAutofillAndSaveUri = { onAutofill(password, true) },
                    onAccessibilityFill = { requestAccessibilityFill(password) },
                    showFrameworkFillActions = !notificationEntry,
                    onBack = { currentScreen = "list" }
                )
            }
        }
        
        "add" -> {
            val isWebFlow = !args.webDomain.isNullOrBlank()
            val initialTitle = when {
                isWebFlow -> args.webDomain.orEmpty()
                !appName.isNullOrBlank() -> appName
                else -> args.applicationId.orEmpty()
            }.orEmpty()
            when (pendingAddTarget ?: defaultAddTarget) {
                AutofillAddTarget.PASSWORD -> {
                    var passwordSaveNavigationPending by remember(loadScopeToken) {
                        mutableStateOf(false)
                    }
                    val autofillPasswordViewModel: PasswordViewModel = viewModel(
                        factory = remember(repository, securityManager, secureItemRepository, customFieldRepository, appDb, context) {
                            object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    if (modelClass.isAssignableFrom(PasswordViewModel::class.java)) {
                                        return PasswordViewModel(
                                            repository = repository,
                                            securityManager = securityManager,
                                            secureItemRepository = secureItemRepository,
                                            customFieldRepository = customFieldRepository,
                                            context = context.applicationContext,
                                            localKeePassDatabaseDao = appDb.localKeePassDatabaseDao(),
                                            strings = AppLocaleStringResolver(context),
                                        ) as T
                                    }
                                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                                }
                            }
                        }
                    )
                    val autofillLocalKeePassViewModel: LocalKeePassViewModel = viewModel(
                        factory = remember(appDb, securityManager, application) {
                            object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    if (modelClass.isAssignableFrom(LocalKeePassViewModel::class.java)) {
                                        return LocalKeePassViewModel(
                                            application = application,
                                            dao = appDb.localKeePassDatabaseDao(),
                                            securityManager = securityManager,
                                        ) as T
                                    }
                                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                                }
                            }
                        }
                    )
                    AddEditPasswordScreen(
                        viewModel = autofillPasswordViewModel,
                        nativeEditorAuthorization = {
                            isCurrentLoadScope() && authorizedForRead() && canPublishCredentials()
                        },
                        localKeePassViewModel = autofillLocalKeePassViewModel,
                        passwordId = null,
                        initialDraft = AddEditPasswordInitialDraft(
                            title = initialTitle,
                            website = args.webDomain.orEmpty(),
                            username = args.capturedUsername.orEmpty(),
                            password = generatedPassword.takeIf {
                                useGeneratedPasswordForNextAdd &&
                                    pendingAddTarget == AutofillAddTarget.PASSWORD
                            } ?: args.capturedPassword.orEmpty(),
                            appPackageName = if (isWebFlow) "" else args.applicationId.orEmpty(),
                            appName = if (isWebFlow) "" else appName.orEmpty(),
                        ),
                        forceShowAppBinding = true,
                        onSaveCompleted = { firstPasswordId ->
                            if (firstPasswordId == null) {
                                navigateBackToList()
                                return@AddEditPasswordScreen
                            }
                            // The editor immediately invokes onNavigateBack after this callback.
                            // That paired navigation must preserve this explicit save-result read.
                            passwordSaveNavigationPending = true
                            coroutineScope.launch {
                                val source = passwordSource ?: run {
                                    navigateBackToList()
                                    return@launch
                                }
                                if (!isCurrentLoadScope() || !authorizedForRead()) return@launch
                                // This explicit save refreshes ALL for its selected result. Retire the
                                // previous list before replacing source maps so it cannot veto that refresh.
                                activeDataLoadJob.get()?.cancel()
                                walletParseRevision++
                                nativeGroups = emptyMap()
                                unavailableNativeDatabases = emptySet()
                                allPasswords = emptyList()
                                suggestedPasswords = emptyList()
                                displayUsernames = emptyMap()
                                searchAppLabels = emptyMap()
                                searchedPasswords = emptyList()
                                allBankCards = emptyList()
                                allDocuments = emptyList()
                                allBillingAddresses = emptyList()
                                selectedPassword = null
                                structuredCopyDialog = null
                                isLoading = true
                                source.load()
                                if (!isCurrentLoadScope() || !authorizedForRead() || !canPublishCredentials()) return@launch
                                val savedEntry = source.getSavedRoomEntry(firstPasswordId)
                                if (savedEntry != null && isCurrentLoadScope() && !notificationEntry) {
                                    onAutofill(savedEntry, !AutofillPasswordSource.isMdbx(savedEntry))
                                } else if (isCurrentLoadScope()) {
                                    navigateBackToList()
                                }
                            }
                        },
                        onNavigateBack = {
                            if (passwordSaveNavigationPending) {
                                passwordSaveNavigationPending = false
                                pendingAddTarget = null
                                currentScreen = "list"
                            } else {
                                navigateBackToList()
                            }
                        }
                    )
                }
                AutofillAddTarget.DOCUMENT -> {
                    val autofillDocumentViewModel: DocumentViewModel = viewModel(
                        factory = remember(secureItemRepository, appDb, securityManager, context) {
                            object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    if (modelClass.isAssignableFrom(DocumentViewModel::class.java)) {
                                        return DocumentViewModel(
                                            repository = secureItemRepository,
                                            context = context.applicationContext,
                                            localKeePassDatabaseDao = appDb.localKeePassDatabaseDao(),
                                            securityManager = securityManager,
                                            strings = AppLocaleStringResolver(context),
                                        ) as T
                                    }
                                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                                }
                            }
                        }
                    )
                    AddEditDocumentScreen(
                        viewModel = autofillDocumentViewModel,
                        documentId = null,
                        onNavigateBack = navigateBackToList
                    )
                }
                AutofillAddTarget.BANK_CARD -> {
                    val autofillBankCardViewModel: BankCardViewModel = viewModel(
                        factory = remember(secureItemRepository, appDb, securityManager, context) {
                            object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    if (modelClass.isAssignableFrom(BankCardViewModel::class.java)) {
                                        return BankCardViewModel(
                                            repository = secureItemRepository,
                                            context = context.applicationContext,
                                            localKeePassDatabaseDao = appDb.localKeePassDatabaseDao(),
                                            securityManager = securityManager,
                                            strings = AppLocaleStringResolver(context),
                                        ) as T
                                    }
                                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                                }
                            }
                        }
                    )
                    AddEditBankCardScreen(
                        viewModel = autofillBankCardViewModel,
                        cardId = null,
                        onNavigateBack = navigateBackToList
                    )
                }
                AutofillAddTarget.BILLING_ADDRESS -> {
                    val autofillBillingAddressViewModel: BillingAddressViewModel = viewModel(
                        factory = remember(secureItemRepository, securityManager) {
                            object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    if (modelClass.isAssignableFrom(BillingAddressViewModel::class.java)) {
                                        return BillingAddressViewModel(
                                            repository = secureItemRepository,
                                            securityManager = securityManager,
                                            context = context.applicationContext,
                                        ) as T
                                    }
                                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                                }
                            }
                        }
                    )
                    AddEditBillingAddressScreen(
                        viewModel = autofillBillingAddressViewModel,
                        addressId = null,
                        onNavigateBack = navigateBackToList
                    )
                }
            }
        }
        }
    }



}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutofillStructuredItemCard(
    title: String,
    subtitle: String,
    billingAddress: String,
    onClick: () -> Unit,
    icon: ImageVector = Icons.Default.Badge,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = rememberAutofillInteractiveShape(AutofillCornerRadii.uniform(16.dp), pressed)
    // The subtitle already includes the address for address-only entries.
    val distinctAddress = billingAddress.takeIf { it.isNotBlank() && !subtitle.contains(it) }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AutofillPolygonBadge(
                icon = icon,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                polygon = MaterialShapes.Circle,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title.ifBlank { "-" }, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (distinctAddress != null) {
                    Text(stringResource(R.string.billing_address), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                    Text(distinctAddress, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private enum class AutofillStorageSourceFilter {
    ALL,
    LOCAL,
    KEEPASS,
    BITWARDEN,
    MDBX
}

private enum class AutofillPickerContentType {
    ACCOUNT,
    PAYMENT,
    DOCUMENT,
    BILLING_ADDRESS
}

@Composable
private fun AutofillPickerContentTypeTabs(
    selectedType: AutofillPickerContentType,
    passwordCount: Int,
    bankCardCount: Int,
    documentCount: Int,
    billingAddressCount: Int,
    onSelectType: (AutofillPickerContentType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AutofillPickerContentTypeChip(
            selected = selectedType == AutofillPickerContentType.ACCOUNT,
            icon = Icons.Default.Lock,
            label = stringResource(R.string.item_type_password),
            count = passwordCount,
            onClick = { onSelectType(AutofillPickerContentType.ACCOUNT) }
        )
        AutofillPickerContentTypeChip(
            selected = selectedType == AutofillPickerContentType.PAYMENT,
            icon = Icons.Default.CreditCard,
            label = stringResource(R.string.item_type_bank_card),
            count = bankCardCount,
            onClick = { onSelectType(AutofillPickerContentType.PAYMENT) }
        )
        AutofillPickerContentTypeChip(
            selected = selectedType == AutofillPickerContentType.DOCUMENT,
            icon = Icons.Default.Badge,
            label = stringResource(R.string.item_type_document),
            count = documentCount,
            onClick = { onSelectType(AutofillPickerContentType.DOCUMENT) }
        )
        AutofillPickerContentTypeChip(
            selected = selectedType == AutofillPickerContentType.BILLING_ADDRESS,
            icon = Icons.Default.Home,
            label = stringResource(R.string.billing_address),
            count = billingAddressCount,
            onClick = { onSelectType(AutofillPickerContentType.BILLING_ADDRESS) }
        )
    }
}

@Composable
private fun AutofillPickerContentTypeChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    count: Int,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val chipShape = rememberAutofillInteractiveShape(
        radii = AutofillCornerRadii.uniform(if (selected) 18.dp else 12.dp),
        pressed = pressed,
        pressedRadius = 8.dp,
    )
    val containerColor = animateAutofillColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "autofillTabContainer",
    )
    val contentColor = animateAutofillColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "autofillTabContent",
    )
    val countColor = contentColor.copy(alpha = if (selected) 0.82f else 0.72f)
    val formattedLabel = remember(label, count, selected, contentColor, countColor) {
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                )
            ) {
                append(label)
            }
            withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Medium,
                    color = countColor,
                    fontFeatureSettings = "tnum",
                )
            ) {
                append(" ")
                append(count.toString())
            }
        }
    }

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(chipShape)
                .indication(interactionSource, ripple(bounded = true)),
            shape = chipShape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = formattedLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun AutofillStorageSourceFilter.toPreferenceFilter(): AutofillPreferences.AutofillDefaultSourceFilter {
    return when (this) {
        AutofillStorageSourceFilter.ALL -> AutofillPreferences.AutofillDefaultSourceFilter.ALL
        AutofillStorageSourceFilter.LOCAL -> AutofillPreferences.AutofillDefaultSourceFilter.LOCAL
        AutofillStorageSourceFilter.KEEPASS -> AutofillPreferences.AutofillDefaultSourceFilter.KEEPASS
        AutofillStorageSourceFilter.BITWARDEN -> AutofillPreferences.AutofillDefaultSourceFilter.BITWARDEN
        AutofillStorageSourceFilter.MDBX -> AutofillPreferences.AutofillDefaultSourceFilter.MDBX
    }
}

private fun AutofillPreferences.AutofillDefaultSourceFilter.toUiFilter(): AutofillStorageSourceFilter {
    return when (this) {
        AutofillPreferences.AutofillDefaultSourceFilter.ALL -> AutofillStorageSourceFilter.ALL
        AutofillPreferences.AutofillDefaultSourceFilter.LOCAL -> AutofillStorageSourceFilter.LOCAL
        AutofillPreferences.AutofillDefaultSourceFilter.KEEPASS -> AutofillStorageSourceFilter.KEEPASS
        AutofillPreferences.AutofillDefaultSourceFilter.BITWARDEN -> AutofillStorageSourceFilter.BITWARDEN
        AutofillPreferences.AutofillDefaultSourceFilter.MDBX -> AutofillStorageSourceFilter.MDBX
    }
}

private sealed interface StructuredAutofillCopyDialogState {
    data class BankCard(
        val item: SecureItem,
        val data: BankCardData,
    ) : StructuredAutofillCopyDialogState

    data class Document(
        val item: SecureItem,
        val data: DocumentData,
    ) : StructuredAutofillCopyDialogState

    data class BillingAddress(
        val item: SecureItem,
        val data: BillingAddressData,
    ) : StructuredAutofillCopyDialogState
}

private data class StructuredCopyAction(
    val label: String,
    val value: String,
    val displayValue: String = value,
    val sensitive: Boolean = false,
)

@Composable
private fun StructuredAutofillCopyDialog(
    state: StructuredAutofillCopyDialogState,
    detectedTypeLabel: String,
    unavailableMessage: String?,
    onEnableAccessibility: (() -> Unit)?,
    onReturnToForm: (() -> Unit)?,
    onCopy: (StructuredCopyAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val targetTypeLabel = when (state) {
        is StructuredAutofillCopyDialogState.BankCard -> stringResource(R.string.item_type_bank_card)
        is StructuredAutofillCopyDialogState.Document -> stringResource(R.string.item_type_document)
        is StructuredAutofillCopyDialogState.BillingAddress -> stringResource(R.string.billing_address)
    }
    val title = when (state) {
        is StructuredAutofillCopyDialogState.BankCard -> bankCardDisplayTitle(state.item, state.data)
        is StructuredAutofillCopyDialogState.Document -> documentDisplayTitle(state.item, state.data)
        is StructuredAutofillCopyDialogState.BillingAddress -> billingAddressDisplayTitle(state.item, state.data)
    }
    val subtitle = when (state) {
        is StructuredAutofillCopyDialogState.BankCard -> bankCardDisplaySubtitle(state.data)
        is StructuredAutofillCopyDialogState.Document -> documentDisplaySubtitle(state.data)
        is StructuredAutofillCopyDialogState.BillingAddress -> billingAddressDisplaySubtitle(state.data)
    }
    val actions = when (state) {
        is StructuredAutofillCopyDialogState.BankCard -> bankCardCopyActions(state.data)
        is StructuredAutofillCopyDialogState.Document -> documentCopyActions(state.data)
        is StructuredAutofillCopyDialogState.BillingAddress -> billingAddressCopyActions(state.data)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title.ifBlank { targetTypeLabel },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = unavailableMessage ?: stringResource(
                        R.string.autofill_structured_copy_message,
                        detectedTypeLabel,
                        targetTypeLabel,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onReturnToForm != null) {
                    Text(
                        text = stringResource(R.string.live_notification_system_fill_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onReturnToForm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.live_notification_return_to_form))
                    }
                }
                OutlinedButton(
                    enabled = onEnableAccessibility != null,
                    onClick = { onEnableAccessibility?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(text = stringResource(if (onEnableAccessibility != null) R.string.autofill_accessibility_open_settings
                        else R.string.autofill_structured_fill_unavailable))
                }
                actions.forEach { action ->
                    StructuredCopyActionButton(
                        action = action,
                        onClick = { onCopy(action) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun StructuredCopyActionButton(
    action: StructuredCopyAction,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "${stringResource(R.string.copy)} ${action.label}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = action.displayValue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun bankCardCopyActions(data: BankCardData): List<StructuredCopyAction> {
    val expiry = bankCardExpiryCopyValue(data)
    return buildList {
        addCopyAction(stringResource(R.string.card_number), data.cardNumber, maskBankCardNumber(data.cardNumber), true)
        addCopyAction(stringResource(R.string.cardholder_label), data.cardholderName)
        addCopyAction(stringResource(R.string.expiry_label), expiry)
        addCopyAction(stringResource(R.string.cvv), data.cvv, sensitive = true)
        addCopyAction(stringResource(R.string.bank_name), data.bankName)
        addCopyAction(stringResource(R.string.bank_branch), data.bankBranch)
        addCopyAction(stringResource(R.string.bank_card_brand_label), data.brand)
        addCopyAction(stringResource(R.string.bank_card_nickname_label), data.nickname)
        addCopyAction(stringResource(R.string.billing_address), bankCardBillingAddressDisplay(data))
        addCopyAction(stringResource(R.string.bank_card_customer_service_phone_label), data.customerServicePhone)
    }
}

@Composable
private fun documentCopyActions(data: DocumentData): List<StructuredCopyAction> {
    return buildList {
        addCopyAction(stringResource(R.string.document_number_label), data.documentNumber, maskDocumentNumber(data.documentNumber), true)
        addCopyAction(stringResource(R.string.full_name), data.displayFullName().ifBlank { data.fullName })
        addCopyAction(stringResource(R.string.document_first_name_label), data.firstName)
        addCopyAction(stringResource(R.string.document_last_name_label), data.lastName)
        addCopyAction(stringResource(R.string.email), data.email)
        addCopyAction(stringResource(R.string.phone), data.phone)
        addCopyAction(stringResource(R.string.billing_address), documentBillingAddressDisplay(data))
        addCopyAction(stringResource(R.string.document_passport_number_label), data.passportNumber, maskDocumentNumber(data.passportNumber), true)
        addCopyAction(stringResource(R.string.document_license_number_label), data.licenseNumber, maskDocumentNumber(data.licenseNumber), true)
        addCopyAction(stringResource(R.string.document_ssn_label), data.ssn, maskDocumentNumber(data.ssn), true)
        addCopyAction(stringResource(R.string.issued_date), data.issuedDate)
        addCopyAction(stringResource(R.string.expiry_date_label), data.expiryDate)
        addCopyAction(stringResource(R.string.issued_by), data.issuedBy)
        addCopyAction(stringResource(R.string.nationality), data.nationality)
        addCopyAction(stringResource(R.string.document_company_label), data.company)
        addCopyAction(stringResource(R.string.autofill_username), data.username)
    }
}

@Composable
private fun billingAddressCopyActions(data: BillingAddressData): List<StructuredCopyAction> {
    return buildList {
        addCopyAction(stringResource(R.string.billing_address), data.formatForDisplay())
        addCopyAction(stringResource(R.string.full_name), data.fullName)
        addCopyAction(stringResource(R.string.document_company_label), data.company)
        addCopyAction(stringResource(R.string.street_address), data.streetAddress)
        addCopyAction(stringResource(R.string.apartment), data.apartment)
        addCopyAction(stringResource(R.string.city), data.city)
        addCopyAction(stringResource(R.string.state_province), data.stateProvince)
        addCopyAction(stringResource(R.string.postal_code), data.postalCode)
        addCopyAction(stringResource(R.string.country), data.country)
        addCopyAction(stringResource(R.string.phone), data.phone)
        addCopyAction(stringResource(R.string.email), data.email)
    }
}

private fun MutableList<StructuredCopyAction>.addCopyAction(
    label: String,
    value: String,
    displayValue: String = value,
    sensitive: Boolean = false,
) {
    val trimmed = value.trim()
    if (trimmed.isNotBlank()) {
        add(
            StructuredCopyAction(
                label = label,
                value = trimmed,
                displayValue = displayValue.trim().ifBlank { trimmed },
                sensitive = sensitive,
            )
        )
    }
}

private fun bankCardExpiryCopyValue(data: BankCardData): String {
    val month = data.expiryMonth.trim()
    val year = data.expiryYear.trim()
    return when {
        month.isBlank() -> year
        year.isBlank() -> month
        else -> "$month/$year"
    }
}

private data class AutofillFabMenuAction(
    val icon: ImageVector,
    val labelRes: Int,
    val onClick: () -> Unit,
)

internal data class AutofillPasswordGeneratorOptions(
    val length: Int = 12,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeNumbers: Boolean = true,
    val includeSymbols: Boolean = true,
    val allowedSymbols: String? = null,
    val excludeSimilar: Boolean = false,
    val excludeAmbiguous: Boolean = false,
    val uppercaseMin: Int = 0,
    val lowercaseMin: Int = 0,
    val numbersMin: Int = 0,
    val symbolsMin: Int = 0,
) {
    val readableMode: Boolean
        get() = excludeSimilar || excludeAmbiguous
}

internal fun GeneratorPreferences.toAutofillPasswordGeneratorOptions(): AutofillPasswordGeneratorOptions {
    val sharedOptions = toSymbolPasswordGeneratorOptions()
    return AutofillPasswordGeneratorOptions(
        length = sharedOptions.length,
        includeUppercase = sharedOptions.includeUppercase,
        includeLowercase = sharedOptions.includeLowercase,
        includeNumbers = sharedOptions.includeNumbers,
        includeSymbols = sharedOptions.includeSymbols,
        allowedSymbols = sharedOptions.allowedSymbols,
        excludeSimilar = sharedOptions.excludeSimilar,
        excludeAmbiguous = sharedOptions.excludeAmbiguous,
        uppercaseMin = sharedOptions.uppercaseMin,
        lowercaseMin = sharedOptions.lowercaseMin,
        numbersMin = sharedOptions.numbersMin,
        symbolsMin = sharedOptions.symbolsMin,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeneratedPasswordBottomSheet(
    fillLabelRes: Int = R.string.autofill_generated_password_fill,
    password: String,
    options: AutofillPasswordGeneratorOptions,
    onRefresh: () -> Unit,
    onLengthChange: (Int) -> Unit,
    onUppercaseChange: (Boolean) -> Unit,
    onLowercaseChange: (Boolean) -> Unit,
    onNumbersChange: (Boolean) -> Unit,
    onSymbolsChange: (Boolean) -> Unit,
    onReadableModeChange: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onFill: () -> Unit,
    onSaveAsNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Password,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.autofill_generated_password_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.regenerate)
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.copy_password)
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                SelectionContainer {
                    Text(
                        text = password,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSaveAsNew,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.save_as_new_entry))
                }
                Button(
                    onClick = onFill,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(text = stringResource(fillLabelRes))
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.autofill_generated_password_options),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AutofillPasswordLengthRow(
                        length = options.length,
                        onLengthChange = onLengthChange,
                    )
                    val selectedTypeCount = listOf(
                        options.includeUppercase,
                        options.includeLowercase,
                        options.includeNumbers,
                        options.includeSymbols,
                    ).count { it }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AutofillPasswordOptionSwitchRow(
                                text = stringResource(R.string.autofill_generated_password_uppercase),
                                checked = options.includeUppercase,
                                enabled = !options.includeUppercase || selectedTypeCount > 1,
                                onCheckedChange = onUppercaseChange,
                            )
                            AutofillPasswordOptionSwitchRow(
                                text = stringResource(R.string.autofill_generated_password_numbers),
                                checked = options.includeNumbers,
                                enabled = !options.includeNumbers || selectedTypeCount > 1,
                                onCheckedChange = onNumbersChange,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AutofillPasswordOptionSwitchRow(
                                text = stringResource(R.string.autofill_generated_password_lowercase),
                                checked = options.includeLowercase,
                                enabled = !options.includeLowercase || selectedTypeCount > 1,
                                onCheckedChange = onLowercaseChange,
                            )
                            AutofillPasswordOptionSwitchRow(
                                text = stringResource(R.string.autofill_generated_password_symbols),
                                checked = options.includeSymbols,
                                enabled = !options.includeSymbols || selectedTypeCount > 1,
                                onCheckedChange = onSymbolsChange,
                            )
                        }
                    }
                    AutofillPasswordOptionSwitchRow(
                        text = stringResource(R.string.autofill_generated_password_readable),
                        checked = options.readableMode,
                        enabled = true,
                        onCheckedChange = onReadableModeChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun AutofillPasswordLengthRow(
    length: Int,
    onLengthChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.autofill_generated_password_length),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = length.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = length.toFloat(),
            onValueChange = { value -> onLengthChange(value.roundToInt().coerceIn(8, 32)) },
            valueRange = 8f..32f,
            steps = 23,
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        )
    }
}

@Composable
private fun AutofillPasswordOptionSwitchRow(
    text: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = switchClick(checked, enabled, onCheckedChange))
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.height(36.dp)
        )
    }
}

private fun generateAutofillPassword(options: AutofillPasswordGeneratorOptions): String {
    return PasswordGenerator.generatePassword(
        length = options.length,
        includeUppercase = options.includeUppercase,
        includeLowercase = options.includeLowercase,
        includeNumbers = options.includeNumbers,
        includeSymbols = options.includeSymbols,
        allowedSymbols = options.allowedSymbols,
        excludeSimilar = options.excludeSimilar,
        excludeAmbiguous = options.excludeAmbiguous,
        uppercaseMin = if (options.includeUppercase) options.uppercaseMin else 0,
        lowercaseMin = if (options.includeLowercase) options.lowercaseMin else 0,
        numbersMin = if (options.includeNumbers) options.numbersMin else 0,
        symbolsMin = if (options.includeSymbols) options.symbolsMin else 0
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutofillFabMenu(
    menuActions: List<AutofillFabMenuAction>,
    modifier: Modifier = Modifier,
) {
    val motion = autofillMotionEnabled()
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val buttonShape = rememberAutofillPolygonShape(
        from = MaterialShapes.Clover4Leaf,
        to = MaterialShapes.Circle,
        morphed = isExpanded || pressed,
        fast = false,
    )

    fun updateExpanded(next: Boolean) {
        isExpanded = next
    }

    BackHandler(enabled = isExpanded) {
        updateExpanded(false)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = isExpanded,
            enter = if (motion) fadeIn(animationSpec = tween(durationMillis = 120)) else EnterTransition.None,
            exit = if (motion) fadeOut(animationSpec = tween(durationMillis = 90)) else ExitTransition.None,
            modifier = Modifier.matchParentSize()
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        updateExpanded(false)
                    }
            )
        }

        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            menuActions.forEachIndexed { index, action ->
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = if (motion) fadeIn(
                        animationSpec = tween(durationMillis = 160, delayMillis = index * 28)
                    ) + slideInVertically(
                        initialOffsetY = { it / 3 },
                        animationSpec = tween(
                            durationMillis = 220,
                            delayMillis = index * 28,
                            easing = LinearEasing
                        )
                    ) else EnterTransition.None,
                    exit = if (motion) fadeOut(animationSpec = tween(durationMillis = 90)) + slideOutVertically(
                        targetOffsetY = { it / 4 },
                        animationSpec = tween(durationMillis = 120)
                    ) else ExitTransition.None
                ) {
                    Surface(
                        onClick = {
                            updateExpanded(false)
                            action.onClick()
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        tonalElevation = 4.dp,
                        shadowElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(action.labelRes),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.size(56.dp),
                shape = buttonShape,
                interactionSource = interactionSource,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                onClick = { updateExpanded(!isExpanded) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = stringResource(R.string.add)
                    )
                }
            }
        }
    }
}

private enum class AutofillAddTarget {
    PASSWORD,
    DOCUMENT,
    BANK_CARD,
    BILLING_ADDRESS
}

private fun resolveAutofillAddTargets(
    requestProfile: AutofillPickerRequestProfile,
    loginHintCount: Int,
    bankCardHintCount: Int,
    documentHintCount: Int,
    billingAddressHintCount: Int,
): List<AutofillAddTarget> {
    val requestedTargets = buildList {
        if (requestProfile.wantsPasswords) add(AutofillAddTarget.PASSWORD to loginHintCount)
        if (requestProfile.wantsDocuments) add(AutofillAddTarget.DOCUMENT to documentHintCount)
        if (requestProfile.wantsBankCards) add(AutofillAddTarget.BANK_CARD to bankCardHintCount)
        if (requestProfile.wantsBillingAddresses) add(AutofillAddTarget.BILLING_ADDRESS to billingAddressHintCount)
    }
    if (requestedTargets.isEmpty()) return emptyList()

    fun priorityOf(target: AutofillAddTarget): Int = when (target) {
        AutofillAddTarget.PASSWORD -> 3
        AutofillAddTarget.DOCUMENT -> 2
        AutofillAddTarget.BANK_CARD -> 1
        AutofillAddTarget.BILLING_ADDRESS -> 2
    }

    return requestedTargets.sortedWith(
        compareBy<Pair<AutofillAddTarget, Int>> { it.second }
            .thenBy { priorityOf(it.first) }
    ).map { it.first }
}

private const val KEEPASS_GROUP_UNCATEGORIZED = "__keepass_uncategorized__"
private const val BITWARDEN_FOLDER_UNCATEGORIZED = "__bitwarden_uncategorized__"

private fun SecureItem.matchesAutofillSourceFilter(
    sourceFilter: AutofillStorageSourceFilter,
    selectedKeePassDatabaseId: Long?,
    selectedKeePassGroupPath: String?,
    selectedVaultId: Long?,
    selectedFolderId: String?,
    selectedMdbxDatabaseId: Long?,
): Boolean {
    return when (sourceFilter) {
        AutofillStorageSourceFilter.ALL -> true
        AutofillStorageSourceFilter.LOCAL ->
            isLocalPasswordOwnership(keepassDatabaseId, bitwardenVaultId, mdbxDatabaseId)
        AutofillStorageSourceFilter.KEEPASS -> {
            val keepassId = keepassDatabaseId
            keepassId != null &&
                (selectedKeePassDatabaseId == null || keepassId == selectedKeePassDatabaseId) &&
                when (selectedKeePassGroupPath) {
                    null -> true
                    KEEPASS_GROUP_UNCATEGORIZED -> keepassGroupPath.isNullOrBlank()
                    else -> keepassGroupPath == selectedKeePassGroupPath
                }
        }
        AutofillStorageSourceFilter.MDBX -> mdbxDatabaseId != null &&
            (selectedMdbxDatabaseId == null || mdbxDatabaseId == selectedMdbxDatabaseId)
        AutofillStorageSourceFilter.BITWARDEN -> {
            val vaultId = bitwardenVaultId
            vaultId != null &&
                (selectedVaultId == null || vaultId == selectedVaultId) &&
                when (selectedFolderId) {
                    null -> true
                    BITWARDEN_FOLDER_UNCATEGORIZED -> bitwardenFolderId.isNullOrBlank()
                    else -> bitwardenFolderId == selectedFolderId
                }
        }
    }
}

private fun BillingAddressData.toAutofillAddressForPicker(): String {
    return listOf(
        streetAddress,
        apartment,
        city,
        stateProvince,
        postalCode,
        country,
    ).filter { it.isNotBlank() }.joinToString(", ")
}

private fun AutofillStorageSourceFilter.labelResId(): Int = when (this) {
    AutofillStorageSourceFilter.ALL -> R.string.filter_all
    AutofillStorageSourceFilter.LOCAL -> R.string.filter_monica
    AutofillStorageSourceFilter.KEEPASS -> R.string.filter_keepass
    AutofillStorageSourceFilter.BITWARDEN -> R.string.filter_bitwarden
    AutofillStorageSourceFilter.MDBX -> R.string.filter_mdbx
}

private fun AutofillStorageSourceFilter.icon(): ImageVector = when (this) {
    AutofillStorageSourceFilter.ALL -> Icons.Default.FilterList
    AutofillStorageSourceFilter.LOCAL -> Icons.Default.Smartphone
    AutofillStorageSourceFilter.KEEPASS -> Icons.Default.Storage
    AutofillStorageSourceFilter.BITWARDEN -> Icons.Default.CloudSync
    AutofillStorageSourceFilter.MDBX -> Icons.Default.Storage
}

@Composable
private fun NoSuggestionsHint() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.SearchOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(32.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.autofill_no_suggestions_in_context),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AutofillExpressiveSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    showMarkButton: Boolean,
    onMarkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = autofillMotionEnabled()
    val fieldInteractionSource = remember { MutableInteractionSource() }
    val isFocused by fieldInteractionSource.collectIsFocusedAsState()
    val searchShape = rememberAutofillInteractiveShape(
        radii = AutofillCornerRadii.uniform(if (isFocused) 18.dp else 24.dp),
        pressed = false,
    )
    val containerColor = animateAutofillColor(
        targetValue = if (isFocused) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "autofillSearchContainer",
    )
    val leadingIconColor = animateAutofillColor(
        targetValue = if (isFocused || query.isNotBlank()) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "autofillSearchIcon",
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            interactionSource = fieldInteractionSource,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { innerTextField ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = searchShape,
                    color = containerColor,
                    border = if (isFocused) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    } else {
                        null
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = if (query.isNotBlank()) 4.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = leadingIconColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_passwords),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                        AnimatedVisibility(
                            visible = query.isNotBlank(),
                            enter = if (motion) fadeIn(tween(120)) + scaleIn(initialScale = 0.85f) else EnterTransition.None,
                            exit = if (motion) fadeOut(tween(90)) + scaleOut(targetScale = 0.85f) else ExitTransition.None,
                        ) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
        )
        if (showMarkButton) {
            val markInteractionSource = remember { MutableInteractionSource() }
            val markPressed by markInteractionSource.collectIsPressedAsState()
            val markShape = rememberAutofillInteractiveShape(
                radii = AutofillCornerRadii.uniform(16.dp),
                pressed = markPressed,
                pressedRadius = 10.dp,
            )
            Surface(
                onClick = onMarkClick,
                interactionSource = markInteractionSource,
                modifier = Modifier.size(48.dp),
                shape = markShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = stringResource(R.string.autofill_mark_not_field_button),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutofillFilterTrigger(
    sourceFilter: AutofillStorageSourceFilter,
    summary: String,
    chips: List<String>,
    activeFilterCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    panelContent: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val motion = autofillMotionEnabled()
    val fontScale = LocalDensity.current.fontScale
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hasActiveFilter = activeFilterCount > 0
    val triggerRadii = remember(expanded) {
        if (expanded) {
            AutofillCornerRadii.topCap(outer = 18.dp, inner = 6.dp)
        } else {
            AutofillCornerRadii.uniform(18.dp)
        }
    }
    val triggerShape = rememberAutofillInteractiveShape(
        radii = triggerRadii,
        pressed = pressed,
        pressedRadius = 10.dp,
    )
    val panelShape = remember {
        AutofillCornerRadii.bottomCap(outer = 18.dp, inner = 6.dp).toShape()
    }
    val targetRotation = if (expanded) 180f else 0f
    val arrowRotation by animateFloatAsState(
        targetValue = targetRotation,
        animationSpec = if (motion) AnimationUtils.expansionRotationSpec else snap(),
        label = "filter_arrow_rotation"
    )
    val triggerContainerColor = animateAutofillColor(
        targetValue = if (expanded) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "filterTriggerContainer",
    )
    val iconContainerColor = animateAutofillColor(
        targetValue = if (hasActiveFilter) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "filterIconContainer",
    )
    val iconTintColor = animateAutofillColor(
        targetValue = if (hasActiveFilter) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "filterIconTint",
    )
    val chevronContainerColor = animateAutofillColor(
        targetValue = if (expanded) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "filterChevronContainer",
    )
    val chevronTintColor = animateAutofillColor(
        targetValue = if (expanded) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "filterChevronTint",
    )
    val resolvedSummary = remember(summary, chips) {
        summary.ifBlank { chips.joinToString(" · ") }
    }
    val visibility = remember(motion) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    HighRefreshDuringMotion(active = motion && !visibility.isIdle, enabled = motion)

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = Modifier.fillMaxWidth(),
            shape = triggerShape,
            color = triggerContainerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AutofillPolygonBadge(
                    icon = sourceFilter.icon(),
                    containerColor = iconContainerColor,
                    contentColor = iconTintColor,
                    polygon = MaterialShapes.Clover4Leaf,
                    morphedPolygon = MaterialShapes.Circle,
                    morphed = expanded || pressed,
                    size = 32.dp,
                    iconSize = 18.dp,
                )

                if (fontScale >= 1.35f) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.filter_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = resolvedSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (hasActiveFilter) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (hasActiveFilter) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.filter_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Surface(
                            modifier = Modifier.weight(1f, fill = false),
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasActiveFilter) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (hasActiveFilter) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            Text(
                                text = resolvedSummary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (hasActiveFilter) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (activeFilterCount > 1) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        Text(
                            text = activeFilterCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }

                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = chevronContainerColor,
                    contentColor = chevronTintColor,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = arrowRotation },
                        )
                    }
                }
            }
        }

        if (panelContent != null) {
            AnimatedVisibility(
                visibleState = visibility,
                enter = autofillExpansionEnter(motion),
                exit = autofillExpansionExit(motion),
                label = "autofillFilterPanelVisibility",
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = panelShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            panelContent()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterScopeCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 10.dp,
                    end = 10.dp,
                    top = if (trailing != null) 2.dp else 8.dp,
                    bottom = 10.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (trailing != null) 4.dp else 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun AutofillSourceFilterChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val chipShape = rememberAutofillInteractiveShape(
        radii = AutofillCornerRadii.uniform(if (selected) 18.dp else 12.dp),
        pressed = pressed,
        pressedRadius = 8.dp,
    )
    val containerColor = animateAutofillColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "sourceFilterContainer",
    )
    val contentColor = animateAutofillColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "sourceFilterContent",
    )

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(chipShape)
                .indication(interactionSource, ripple(bounded = true)),
            shape = chipShape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AutofillFilterResetButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val buttonShape = rememberAutofillInteractiveShape(
        radii = AutofillCornerRadii.uniform(16.dp),
        pressed = pressed,
        pressedRadius = 9.dp,
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .clip(buttonShape)
                .indication(interactionSource, ripple(bounded = true)),
            shape = buttonShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.clear),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutofillCompactDropdownField(
    fieldLabel: String,
    value: String,
    leadingIcon: ImageVector,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    menuContent: @Composable ColumnScope.() -> Unit,
) {
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
    ) {
        // Keep read-only BasicTextField as the menuAnchor so SemanticsProperties.EditableText
        // and clickable anchor semantics remain intact for accessibility and UI tests.
        BasicTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            decorationBox = { innerTextField ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = if (expanded) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = if (expanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = fieldLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (expanded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(modifier = Modifier.fillMaxWidth()) {
                                innerTextField()
                            }
                        }
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    }
                }
            },
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = menuContent,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutofillFilterPanelBody(
    sourceFilter: AutofillStorageSourceFilter,
    activeFilterCount: Int,
    keepassDatabases: List<LocalKeePassDatabase>,
    keepassNameById: Map<Long, String>,
    selectedKeePassDatabaseId: Long?,
    selectedKeePassGroupPath: String?,
    keepassGroupsForSelectedDb: List<String>,
    hasUncategorizedKeepassEntries: Boolean,
    bitwardenVaults: List<BitwardenVault>,
    vaultLabelById: Map<Long, String>,
    selectedVaultId: Long?,
    selectedFolderId: String?,
    selectedVaultFolders: List<BitwardenFolder>,
    folderNameById: Map<String, String>,
    hasUncategorizedBitwardenEntries: Boolean,
    onSourceFilterChange: (AutofillStorageSourceFilter) -> Unit,
    onSelectKeePassDatabase: (Long?) -> Unit,
    onSelectKeePassGroup: (String?) -> Unit,
    onSelectVault: (Long?) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onResetAllFilters: () -> Unit,
    mdbxDatabases: List<takagi.ru.monica.data.LocalMdbxDatabase>,
    mdbxNameById: Map<Long, String>,
    selectedMdbxDatabaseId: Long?,
    onSelectMdbxDatabase: (Long?) -> Unit,
) {
    var keepassMenuExpanded by remember { mutableStateOf(false) }
    var mdbxMenuExpanded by remember { mutableStateOf(false) }
    var keepassGroupMenuExpanded by remember { mutableStateOf(false) }
    var vaultMenuExpanded by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    val sourceOptions = remember { AutofillStorageSourceFilter.values().toList() }
    val hasActiveFilters = activeFilterCount > 0
    val hasScopeCard = sourceFilter == AutofillStorageSourceFilter.KEEPASS ||
        sourceFilter == AutofillStorageSourceFilter.MDBX ||
        sourceFilter == AutofillStorageSourceFilter.BITWARDEN
    val fontScale = LocalDensity.current.fontScale

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sourceOptions.forEach { option ->
                AutofillSourceFilterChip(
                    selected = sourceFilter == option,
                    icon = option.icon(),
                    label = stringResource(option.labelResId()),
                    onClick = { onSourceFilterChange(option) },
                )
            }
        }

        if (sourceFilter == AutofillStorageSourceFilter.KEEPASS) {
            val selectedDbValue = if (selectedKeePassDatabaseId == null) {
                stringResource(R.string.password_picker_all_databases)
            } else {
                keepassNameById[selectedKeePassDatabaseId]
                    ?: stringResource(R.string.autofill_selected_source_unavailable)
            }
            val selectedGroupValue = when (selectedKeePassGroupPath) {
                null -> stringResource(R.string.password_picker_all_folders)
                KEEPASS_GROUP_UNCATEGORIZED -> stringResource(R.string.category_none)
                else -> decodeKeePassPathForDisplay(selectedKeePassGroupPath)
            }
            FilterScopeCard(
                title = stringResource(R.string.filter_keepass),
                trailing = if (hasActiveFilters) {
                    { AutofillFilterResetButton(onClick = onResetAllFilters) }
                } else null,
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val sideBySide = selectedKeePassDatabaseId != null && maxWidth >= 420.dp && fontScale < 1.3f
                    val dbDropdown: @Composable (Modifier) -> Unit = { fieldModifier ->
                        AutofillCompactDropdownField(
                            fieldLabel = stringResource(R.string.password_picker_filter_database),
                            value = selectedDbValue,
                            leadingIcon = Icons.Default.Storage,
                            expanded = keepassMenuExpanded,
                            onExpandedChange = { keepassMenuExpanded = it },
                            modifier = fieldModifier,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.password_picker_all_databases)) },
                                onClick = {
                                    onSelectKeePassDatabase(null)
                                    keepassMenuExpanded = false
                                }
                            )
                            keepassDatabases.forEach { databaseItem ->
                                DropdownMenuItem(
                                    text = { Text(databaseItem.name) },
                                    onClick = {
                                        onSelectKeePassDatabase(databaseItem.id)
                                        keepassMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    val groupDropdown: @Composable (Modifier) -> Unit = { fieldModifier ->
                        AutofillCompactDropdownField(
                            fieldLabel = stringResource(R.string.password_picker_filter_folder),
                            value = selectedGroupValue,
                            leadingIcon = Icons.Default.Folder,
                            expanded = keepassGroupMenuExpanded,
                            onExpandedChange = { keepassGroupMenuExpanded = it },
                            modifier = fieldModifier,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.password_picker_all_folders)) },
                                onClick = {
                                    onSelectKeePassGroup(null)
                                    keepassGroupMenuExpanded = false
                                }
                            )
                            if (hasUncategorizedKeepassEntries) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.category_none)) },
                                    onClick = {
                                        onSelectKeePassGroup(KEEPASS_GROUP_UNCATEGORIZED)
                                        keepassGroupMenuExpanded = false
                                    }
                                )
                            }
                            keepassGroupsForSelectedDb.forEach { groupPath ->
                                DropdownMenuItem(
                                    text = { Text(decodeKeePassPathForDisplay(groupPath)) },
                                    onClick = {
                                        onSelectKeePassGroup(groupPath)
                                        keepassGroupMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (sideBySide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            dbDropdown(Modifier.weight(1f))
                            groupDropdown(Modifier.weight(1f))
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            dbDropdown(Modifier.fillMaxWidth())
                            if (selectedKeePassDatabaseId != null) {
                                groupDropdown(Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }

        if (sourceFilter == AutofillStorageSourceFilter.MDBX) {
            val selectedMdbxValue = if (selectedMdbxDatabaseId == null) {
                stringResource(R.string.password_picker_all_databases)
            } else {
                mdbxNameById[selectedMdbxDatabaseId]
                    ?: stringResource(R.string.autofill_selected_source_unavailable)
            }
            FilterScopeCard(
                title = stringResource(R.string.filter_mdbx),
                trailing = if (hasActiveFilters) {
                    { AutofillFilterResetButton(onClick = onResetAllFilters) }
                } else null,
            ) {
                AutofillCompactDropdownField(
                    fieldLabel = stringResource(R.string.password_picker_filter_database),
                    value = selectedMdbxValue,
                    leadingIcon = Icons.Default.Storage,
                    expanded = mdbxMenuExpanded,
                    onExpandedChange = { mdbxMenuExpanded = it },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.password_picker_all_databases)) },
                        onClick = {
                            onSelectMdbxDatabase(null)
                            mdbxMenuExpanded = false
                        }
                    )
                    mdbxDatabases.forEach { database ->
                        DropdownMenuItem(
                            text = { Text(database.name) },
                            onClick = {
                                onSelectMdbxDatabase(database.id)
                                mdbxMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (sourceFilter == AutofillStorageSourceFilter.BITWARDEN) {
            val selectedVaultValue = if (selectedVaultId == null) {
                stringResource(R.string.password_picker_all_vaults)
            } else {
                vaultLabelById[selectedVaultId]
                    ?: stringResource(R.string.autofill_selected_source_unavailable)
            }
            val selectedFolderValue = when (selectedFolderId) {
                null -> stringResource(R.string.password_picker_all_folders)
                BITWARDEN_FOLDER_UNCATEGORIZED -> stringResource(R.string.category_none)
                else -> folderNameById[selectedFolderId].orEmpty()
            }
            FilterScopeCard(
                title = stringResource(R.string.filter_bitwarden),
                trailing = if (hasActiveFilters) {
                    { AutofillFilterResetButton(onClick = onResetAllFilters) }
                } else null,
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val sideBySide = selectedVaultId != null && maxWidth >= 420.dp && fontScale < 1.3f
                    val vaultDropdown: @Composable (Modifier) -> Unit = { fieldModifier ->
                        AutofillCompactDropdownField(
                            fieldLabel = stringResource(R.string.password_picker_filter_vault),
                            value = selectedVaultValue,
                            leadingIcon = Icons.Default.CloudSync,
                            expanded = vaultMenuExpanded,
                            onExpandedChange = { vaultMenuExpanded = it },
                            modifier = fieldModifier,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.password_picker_all_vaults)) },
                                onClick = {
                                    onSelectVault(null)
                                    vaultMenuExpanded = false
                                }
                            )
                            bitwardenVaults.forEach { vault ->
                                val label = vaultLabelById[vault.id].orEmpty()
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        onSelectVault(vault.id)
                                        vaultMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    val folderDropdown: @Composable (Modifier) -> Unit = { fieldModifier ->
                        AutofillCompactDropdownField(
                            fieldLabel = stringResource(R.string.password_picker_filter_folder),
                            value = selectedFolderValue,
                            leadingIcon = Icons.Default.Folder,
                            expanded = folderMenuExpanded,
                            onExpandedChange = { folderMenuExpanded = it },
                            modifier = fieldModifier,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.password_picker_all_folders)) },
                                onClick = {
                                    onSelectFolder(null)
                                    folderMenuExpanded = false
                                }
                            )
                            if (hasUncategorizedBitwardenEntries) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.category_none)) },
                                    onClick = {
                                        onSelectFolder(BITWARDEN_FOLDER_UNCATEGORIZED)
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                            selectedVaultFolders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    onClick = {
                                        onSelectFolder(folder.bitwardenFolderId)
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (sideBySide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            vaultDropdown(Modifier.weight(1f))
                            folderDropdown(Modifier.weight(1f))
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            vaultDropdown(Modifier.fillMaxWidth())
                            if (selectedVaultId != null) {
                                folderDropdown(Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }

        if (hasActiveFilters && !hasScopeCard) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                AutofillFilterResetButton(onClick = onResetAllFilters)
            }
        }
    }
}




/** MDBX native disclosure returns literal values; Monica ciphertext markers there are plain text. */
private fun walletValueDecoder(item: SecureItem, security: SecurityManager): (String) -> String =
    if (item.mdbxDatabaseId != null) { value -> value } else security::decryptDataIfMonicaCiphertext
