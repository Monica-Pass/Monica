package takagi.ru.monica.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.credentials.CredentialManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DoNotDisturb
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Input
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences
import takagi.ru.monica.autofill_ng.AutofillScope
import takagi.ru.monica.autofill_ng.DomainMatchStrategy
import takagi.ru.monica.autofill_ng.core.AutofillServiceChecker
import takagi.ru.monica.autofill_ng.protection.AutofillProtectionActivity
import takagi.ru.monica.autofill_ng.toDefaultSourceFilter
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.passkey.MonicaCredentialProviderService
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.AppIcon
import takagi.ru.monica.ui.components.AppInfo
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaModalBottomSheet
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.components.loadInstalledApps
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable
import takagi.ru.monica.ui.navigation.MonicaPageContent
import takagi.ru.monica.utils.DeviceUtils
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch

@Composable
fun AutofillSettingsV2Screen(
    onNavigateBack: () -> Unit,
    onNavigateToBlockedFields: () -> Unit,
    onNavigateToSaveBlockedTargets: () -> Unit,
    isHyperOs: Boolean = remember { DeviceUtils.isHyperOS() },
) {
    if (!isHyperOs) {
        AutofillSettingsContent(onNavigateBack, onNavigateToBlockedFields, onNavigateToSaveBlockedTargets, null)
        return
    }

    // Restore the autofill list position, never the authorization for a developer page.
    val saved = rememberSaveableStateHolder()
    val generation by SecurityManager.dataReadGeneration.collectAsState()
    var showCompatibility by remember(generation) { mutableStateOf(false) }
    MonicaPageContent(showCompatibility, animate = !LocalReduceAnimations.current) {
        if (showCompatibility) {
            HyperOsCompatibilitySettingsScreen(onNavigateBack = { showCompatibility = false })
        } else {
            saved.SaveableStateProvider("autofill") {
                AutofillSettingsContent(onNavigateBack, onNavigateToBlockedFields, onNavigateToSaveBlockedTargets) {
                    showCompatibility = true
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutofillSettingsContent(
    onNavigateBack: () -> Unit,
    onNavigateToBlockedFields: () -> Unit,
    onNavigateToSaveBlockedTargets: () -> Unit,
    onOpenHyperOs: (() -> Unit)?,
) {
    var showDefaultManager by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preferences = remember { AutofillPreferences(context) }
    val settingsManager = remember { SettingsManager(context) }
    val serviceChecker = remember { AutofillServiceChecker(context) }
    val localKeepassDao = remember(context.applicationContext) {
        PasswordDatabase.getDatabase(context.applicationContext).localKeePassDatabaseDao()
    }
    val bitwardenVaultDao = remember(context.applicationContext) {
        PasswordDatabase.getDatabase(context.applicationContext).bitwardenVaultDao()
    }

    val autofillEnabled by preferences.isAutofillEnabled.collectAsState(initial = true)
    val identityEnhancementEnabled by preferences.isIdentityEnhancementEnabled.collectAsState(initial = false)
    val activeFillNotificationEnabled by preferences.isActiveFillNotificationEnabled.collectAsState(initial = false)
    val requestLiveFillPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch { preferences.setActiveFillNotificationEnabled(granted) }
    }
    val imeKeyboardOptions by preferences.imeKeyboardOptions.collectAsState(initial = takagi.ru.monica.ime.ImeKeyboardOptions())
    val appSettings by settingsManager.settingsFlow.collectAsState(initial = AppSettings())
    val openCompatibility = onOpenHyperOs?.let { rememberDeveloperSettingsAccess(appSettings, it) }
    val autofillAuthRequired = appSettings.autofillAuthRequired
    val strictMode by preferences.isBitwardenStrictModeEnabled.collectAsState(initial = true)
    val subdomainMatch by preferences.isBitwardenSubdomainMatchEnabled.collectAsState(initial = true)
    val domainMatchStrategy by preferences.domainMatchStrategy.collectAsState(initial = DomainMatchStrategy.BASE_DOMAIN)
    val savePromptEnabled by preferences.isRequestSaveDataEnabled.collectAsState(initial = true)
    val autoUpdateDuplicatePasswordsEnabled by preferences.isAutoUpdateDuplicatePasswordsEnabled.collectAsState(initial = false)
    val showSaveNotificationEnabled by preferences.isShowSaveNotificationEnabled.collectAsState(initial = true)
    val smartTitleGenerationEnabled by preferences.isSmartTitleGenerationEnabled.collectAsState(initial = true)
    val autoSaveAppInfoEnabled by preferences.isAutoSaveAppInfoEnabled.collectAsState(initial = true)
    val autoSaveWebsiteInfoEnabled by preferences.isAutoSaveWebsiteInfoEnabled.collectAsState(initial = true)
    val showOtpNotificationEnabled by preferences.isOtpNotificationEnabled.collectAsState(initial = false)
    val otpNotificationDurationSeconds by preferences.otpNotificationDuration.collectAsState(initial = 30)
    val autoCopyOtpEnabled by preferences.isAutoCopyOtpEnabled.collectAsState(initial = false)
    val respectOffEnabled by preferences.isV2RespectAutofillOffEnabled.collectAsState(initial = true)
    val inlineSuggestionsEnabled by preferences.isInlineSuggestionsEnabled.collectAsState(initial = true)
    val passwordSuggestionEnabled by preferences.isPasswordSuggestionEnabled.collectAsState(initial = true)
    val blacklistEnabled by preferences.isBlacklistEnabled.collectAsState(initial = true)
    val blacklistPackages by preferences.blacklistPackages.collectAsState(initial = emptySet())
    val saveBlockedTargetRecords by preferences.saveBlockedTargetRecords.collectAsState(initial = emptyList())
    val blockedFieldSignatureRecords by preferences.blockedFieldSignatureRecords.collectAsState(initial = emptyList())
    val saveCheckScope by preferences.saveCheckScope.collectAsState(initial = null)
    val defaultScope by preferences.v2DefaultScope.collectAsState(initial = null)
    val defaultSourceFilter = defaultScope?.toDefaultSourceFilter() ?: AutofillPreferences.AutofillDefaultSourceFilter.ALL
    val defaultKeepassDatabaseId = (defaultScope as? AutofillScope.KeePass)?.databaseId
    val defaultBitwardenVaultId = (defaultScope as? AutofillScope.Bitwarden)?.vaultId
    val defaultMdbxDatabaseId = (defaultScope as? AutofillScope.Mdbx)?.databaseId
    val mdbxFlow = remember(context.applicationContext) {
        PasswordDatabase.getDatabase(context.applicationContext).localMdbxDatabaseDao().getAvailableDatabases()
    }
    val mdbxRegistrations by mdbxFlow.collectAsState(initial = null)
    val mdbxDatabases = remember(mdbxRegistrations) { mdbxRegistrations?.filter { it.isUsable } }
    val keepassFlow = remember(localKeepassDao) { localKeepassDao.getAllDatabases() }
    val keepassDatabases by keepassFlow.collectAsState(initial = null)
    val bitwardenFlow = remember(bitwardenVaultDao) { bitwardenVaultDao.getAllVaultsFlow() }
    val bitwardenVaults by bitwardenFlow.collectAsState(initial = null)

    var serviceStatus by remember { mutableStateOf<AutofillServiceChecker.ServiceStatus?>(null) }
    var showDomainStrategyDialog by remember { mutableStateOf(false) }
    var showBlacklistDialog by remember { mutableStateOf(false) }
    var showOtpDurationDialog by remember { mutableStateOf(false) }

    fun refreshStatus() {
        serviceStatus = serviceChecker.checkServiceStatus()
    }

    fun openSystemAutofillSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        } else {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    fun openSystemKeyboardSettings() {
        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
    }

    fun openAutofillProtection() {
        context.startActivity(Intent(context, AutofillProtectionActivity::class.java))
    }

    LaunchedEffect(Unit) {
        preferences.ensureBitwardenV2EngineMode()
        refreshStatus()
    }

    // A list that has not loaded (or a missing registration) must not clear the user's
    // stored filter. Only explicit choices below update the default source/database.

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showDefaultManager) DefaultPasswordManagerSheet { showDefaultManager = false; refreshStatus() }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                expandedHeight = 64.dp * LocalDensity.current.fontScale.coerceAtLeast(1f),
                title = {
                    Text(
                        text = stringResource(R.string.autofill_passkey_settings_title),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.autofill_settings_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = ::refreshStatus) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.autofill_settings_refresh),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AutofillStatusHeroCard(
                    serviceStatus = serviceStatus,
                    onOpenSystemSettings = ::openSystemAutofillSettings,
                    onOpenProtection = ::openAutofillProtection,
                )

                AutofillMasterToggleCard(
                    setting = Setting.AUTOFILL_V2_ENABLE_SERVICE,
                    icon = Icons.Outlined.Input,
                    checked = autofillEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            preferences.setAutofillEnabled(enabled)
                            refreshStatus()
                        }
                    },
                )

                AutofillExpressiveSection(
                    title = stringResource(R.string.autofill_system_settings_title),
                    icon = Icons.Outlined.Settings,
                    tone = AutofillSectionTone.PRIMARY,
                    containedSettingTitleRes = buildSet {
                        add(Setting.AUTOFILL_V2_SET_SYSTEM_SERVICE.titleRes)
                        add(Setting.DEFAULT_MANAGER_TITLE.titleRes)
                        if (openCompatibility != null) add(Setting.HYPEROS_COMPATIBILITY_TITLE.titleRes)
                        add(Setting.AUTOFILL_PROTECTION_ENTRY_TITLE.titleRes)
                    },
                ) {
                    AutofillActionRow(
                        icon = Icons.Outlined.Smartphone,
                        setting = Setting.AUTOFILL_V2_SET_SYSTEM_SERVICE,
                        tone = AutofillSectionTone.PRIMARY,
                        onClick = ::openSystemAutofillSettings,
                    )
                    AutofillActionRow(
                        icon = Icons.Outlined.Settings,
                        setting = Setting.DEFAULT_MANAGER_TITLE,
                        tone = AutofillSectionTone.PRIMARY,
                        onClick = { showDefaultManager = true },
                    )
                    if (openCompatibility != null) {
                        AutofillActionRow(
                            icon = Icons.Outlined.Extension,
                            setting = Setting.HYPEROS_COMPATIBILITY_TITLE,
                            onClick = openCompatibility,
                            modifier = Modifier.testTag("autofill_hyperos_compatibility_entry"),
                        )
                    }
                    AutofillActionRow(
                        icon = Icons.Outlined.Security,
                        setting = Setting.AUTOFILL_PROTECTION_ENTRY_TITLE,
                        tone = AutofillSectionTone.PRIMARY,
                        onClick = ::openAutofillProtection,
                    )
                }

                AutofillExpressiveSection(
                    title = stringResource(R.string.passkey_settings_title),
                    icon = Icons.Outlined.Key,
                    tone = AutofillSectionTone.PRIMARY,
                    containedSettingTitleRes = setOf(
                        Setting.AUTOFILL_SYSTEM_PASSKEY_SETTINGS.titleRes,
                        Setting.HARDWARE_KEY_ENABLE.titleRes,
                        Setting.PASSKEY_CREATE_WITH_PRF.titleRes,
                        Setting.KEEPASS_PASSKEY_SUFFIX.titleRes,
                        Setting.TRUSTED_BROWSERS.titleRes,
                    ),
                ) {
                    AutofillActionRow(
                        icon = Icons.Outlined.Key,
                        setting = Setting.AUTOFILL_SYSTEM_PASSKEY_SETTINGS,
                        tone = AutofillSectionTone.PRIMARY,
                        onClick = { openCredentialProviderSettings(context) },
                    )
                    PasskeyPrfSetting(preferences)
                    KeePassPasskeyNamingSetting()
                    takagi.ru.monica.passkey.hardware.HardwarePasskeySetting(inSettingsGroup = true)
                    AutofillActionRow(
                        icon = Icons.Outlined.Language,
                        setting = Setting.TRUSTED_BROWSERS,
                        tone = AutofillSectionTone.PRIMARY,
                        onClick = {
                            context.startActivity(
                                Intent(context, takagi.ru.monica.passkey.TrustedBrowsersActivity::class.java),
                            )
                        },
                    )
                }

                AutofillSourceSettings(
                    source = defaultSourceFilter,
                    keepassId = defaultKeepassDatabaseId,
                    bitwardenId = defaultBitwardenVaultId,
                    keepassDatabases = keepassDatabases,
                    bitwardenVaults = bitwardenVaults,
                    onSourceSelected = { choice -> scope.launch { preferences.selectV2DefaultSourceFilter(choice) } },
                    onKeepassSelected = { id ->
                        scope.launch {
                            preferences.selectV2DefaultDatabase(AutofillPreferences.AutofillDefaultSourceFilter.KEEPASS, id)
                        }
                    },
                    onBitwardenSelected = { id ->
                        scope.launch {
                            preferences.selectV2DefaultDatabase(AutofillPreferences.AutofillDefaultSourceFilter.BITWARDEN, id)
                        }
                    },
                    mdbxId = defaultMdbxDatabaseId,
                    mdbxDatabases = mdbxDatabases,
                    onMdbxSelected = { id ->
                        scope.launch {
                            preferences.selectV2DefaultDatabase(AutofillPreferences.AutofillDefaultSourceFilter.MDBX, id)
                        }
                    },
                    defaultsReady = defaultScope != null,
                )

                val fillActiveCount = listOf(
                    autofillAuthRequired,
                    inlineSuggestionsEnabled,
                    passwordSuggestionEnabled,
                    activeFillNotificationEnabled,
                ).count { it }
                AutofillExpressiveSection(
                    title = stringResource(R.string.autofill_fill_behavior_title),
                    icon = Icons.Outlined.Tune,
                    tone = AutofillSectionTone.SECONDARY,
                    summaryBadge = stringResource(R.string.autofill_active_count, fillActiveCount, 4),
                    containedSettingTitleRes = setOf(
                        Setting.AUTOFILL_AUTH_REQUIRED.titleRes,
                        Setting.AUTOFILL_KEEP_UNLOCKED.titleRes,
                        Setting.AUTOFILL_INLINE_SUGGESTIONS.titleRes,
                        Setting.PASSWORD_SUGGESTION_TITLE.titleRes,
                        Setting.AUTOFILL_ACTIVE_FILL_NOTIFICATION_TITLE.titleRes,
                    ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AutofillSwitchRow(
                            icon = Icons.Outlined.Lock,
                            setting = Setting.AUTOFILL_AUTH_REQUIRED,
                            checked = autofillAuthRequired,
                            tone = AutofillSectionTone.SECONDARY,
                            onCheckedChange = { enabled ->
                                scope.launch { settingsManager.updateAutofillAuthRequired(enabled) }
                            },
                        )
                        MonicaExpandableContent(expanded = autofillAuthRequired) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                AutofillSwitchRow(
                                    icon = Icons.Outlined.LockOpen,
                                    setting = Setting.AUTOFILL_KEEP_UNLOCKED,
                                    checked = appSettings.autofillKeepUnlocked,
                                    tone = AutofillSectionTone.SECONDARY,
                                    onCheckedChange = { enabled ->
                                        scope.launch { settingsManager.updateAutofillKeepUnlocked(enabled) }
                                    },
                                )
                            }
                        }
                    }
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Input,
                        setting = Setting.AUTOFILL_INLINE_SUGGESTIONS,
                        checked = inlineSuggestionsEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setInlineSuggestionsEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.AutoAwesome,
                        setting = Setting.PASSWORD_SUGGESTION_TITLE,
                        checked = passwordSuggestionEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setPasswordSuggestionEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Notifications,
                        setting = Setting.AUTOFILL_ACTIVE_FILL_NOTIFICATION_TITLE,
                        checked = activeFillNotificationEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                requestLiveFillPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                scope.launch { preferences.setActiveFillNotificationEnabled(enabled) }
                            }
                        },
                    )
                }

                val domainStrategyLabel = DomainMatchStrategy.getDisplayName(context, domainMatchStrategy)
                AutofillExpressiveSection(
                    title = stringResource(R.string.autofill_match_settings_title),
                    icon = Icons.Outlined.Link,
                    tone = AutofillSectionTone.SECONDARY,
                    summaryBadge = domainStrategyLabel,
                    containedSettingTitleRes = setOf(
                        Setting.AUTOFILL_DOMAIN_STRATEGY_TITLE.titleRes,
                        Setting.AUTOFILL_V2_STRICT_MATCH.titleRes,
                        Setting.AUTOFILL_V2_SUBDOMAIN_MATCH.titleRes,
                        Setting.AUTOFILL_IDENTITY_ENHANCEMENT.titleRes,
                        Setting.AUTOFILL_V2_RESPECT_OFF.titleRes,
                    ),
                ) {
                    AutofillActionRow(
                        modifier = Modifier.testTag("autofill-domain-setting"),
                        icon = Icons.Outlined.Language,
                        setting = Setting.AUTOFILL_DOMAIN_STRATEGY_TITLE,
                        valueBadge = domainStrategyLabel,
                        subtitle = DomainMatchStrategy.getDescription(context, domainMatchStrategy),
                        tone = AutofillSectionTone.SECONDARY,
                        onClick = { showDomainStrategyDialog = true },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Link,
                        setting = Setting.AUTOFILL_V2_STRICT_MATCH,
                        checked = strictMode,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setBitwardenStrictModeEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.AccountTree,
                        setting = Setting.AUTOFILL_V2_SUBDOMAIN_MATCH,
                        checked = subdomainMatch,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setBitwardenSubdomainMatchEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.AccountTree,
                        setting = Setting.AUTOFILL_IDENTITY_ENHANCEMENT,
                        checked = identityEnhancementEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setIdentityEnhancementEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.DoNotDisturb,
                        setting = Setting.AUTOFILL_V2_RESPECT_OFF,
                        checked = respectOffEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setV2RespectAutofillOffEnabled(enabled) }
                        },
                    )
                }

                val saveActiveCount = listOf(
                    savePromptEnabled,
                    autoUpdateDuplicatePasswordsEnabled,
                    showSaveNotificationEnabled,
                    smartTitleGenerationEnabled,
                    autoSaveAppInfoEnabled,
                    autoSaveWebsiteInfoEnabled,
                ).count { it }
                AutofillExpressiveSection(
                    title = stringResource(R.string.autofill_save_behavior_title),
                    icon = Icons.Outlined.AddCircleOutline,
                    tone = AutofillSectionTone.SECONDARY,
                    summaryBadge = stringResource(R.string.autofill_active_count, saveActiveCount, 6),
                    containedSettingTitleRes = setOf(
                        Setting.AUTOFILL_SAVE_ENABLE.titleRes,
                        Setting.AUTOFILL_SAVE_CHECK_SCOPE.titleRes,
                        Setting.AUTOFILL_SAVE_UPDATE_DUPLICATE.titleRes,
                        Setting.AUTOFILL_SAVE_SHOW_NOTIFICATION.titleRes,
                        Setting.AUTOFILL_SAVE_SMART_TITLE.titleRes,
                        Setting.AUTOFILL_SAVE_APP_INFO.titleRes,
                        Setting.AUTOFILL_SAVE_WEBSITE_INFO.titleRes,
                    ),
                ) {
                    AutofillSwitchRow(
                        icon = Icons.Outlined.AddCircleOutline,
                        setting = Setting.AUTOFILL_SAVE_ENABLE,
                        checked = savePromptEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setRequestSaveDataEnabled(enabled) }
                        },
                    )
                    AutofillSaveScopeSetting(
                        value = saveCheckScope,
                        keepass = keepassDatabases,
                        bitwarden = bitwardenVaults,
                        mdbx = mdbxDatabases,
                        onSave = { value -> scope.launch { preferences.setSaveCheckScope(value) } },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Refresh,
                        setting = Setting.AUTOFILL_SAVE_UPDATE_DUPLICATE,
                        checked = autoUpdateDuplicatePasswordsEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setAutoUpdateDuplicatePasswordsEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Notifications,
                        setting = Setting.AUTOFILL_SAVE_SHOW_NOTIFICATION,
                        checked = showSaveNotificationEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setShowSaveNotificationEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.AutoAwesome,
                        setting = Setting.AUTOFILL_SAVE_SMART_TITLE,
                        checked = smartTitleGenerationEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setSmartTitleGenerationEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Apps,
                        setting = Setting.AUTOFILL_SAVE_APP_INFO,
                        checked = autoSaveAppInfoEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setAutoSaveAppInfoEnabled(enabled) }
                        },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Language,
                        setting = Setting.AUTOFILL_SAVE_WEBSITE_INFO,
                        checked = autoSaveWebsiteInfoEnabled,
                        tone = AutofillSectionTone.SECONDARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setAutoSaveWebsiteInfoEnabled(enabled) }
                        },
                    )
                }

                AutofillExpressiveSection(
                    title = stringResource(R.string.autofill_otp_settings_title),
                    icon = Icons.Outlined.Timer,
                    tone = AutofillSectionTone.TERTIARY,
                    summaryBadge = stringResource(R.string.clipboard_auto_clear_seconds, otpNotificationDurationSeconds),
                    containedSettingTitleRes = setOf(
                        Setting.AUTOFILL_SHOW_OTP_NOTIFICATION.titleRes,
                        Setting.AUTOFILL_OTP_NOTIFICATION_DURATION.titleRes,
                        Setting.AUTOFILL_AUTO_COPY_OTP.titleRes,
                    ),
                ) {
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Notifications,
                        setting = Setting.AUTOFILL_SHOW_OTP_NOTIFICATION,
                        checked = showOtpNotificationEnabled,
                        tone = AutofillSectionTone.TERTIARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setOtpNotificationEnabled(enabled) }
                            if (enabled) {
                                val notificationIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                try {
                                    context.startActivity(notificationIntent)
                                } catch (_: Exception) {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        },
                                    )
                                }
                            }
                        },
                    )
                    AutofillActionRow(
                        modifier = Modifier.testTag("autofill-otp-duration-setting"),
                        icon = Icons.Outlined.Timer,
                        setting = Setting.AUTOFILL_OTP_NOTIFICATION_DURATION,
                        valueBadge = stringResource(R.string.clipboard_auto_clear_seconds, otpNotificationDurationSeconds),
                        subtitle = stringResource(R.string.autofill_otp_notification_duration_desc),
                        tone = AutofillSectionTone.TERTIARY,
                        onClick = { showOtpDurationDialog = true },
                    )
                    AutofillSwitchRow(
                        icon = Icons.Outlined.ContentCopy,
                        setting = Setting.AUTOFILL_AUTO_COPY_OTP,
                        checked = autoCopyOtpEnabled,
                        tone = AutofillSectionTone.TERTIARY,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setAutoCopyOtpEnabled(enabled) }
                        },
                    )
                }

                val imeActiveCount = listOf(
                    imeKeyboardOptions.keyVibrationEnabled,
                    imeKeyboardOptions.scramblePin,
                    imeKeyboardOptions.hidePinPreview,
                ).count { it }
                AutofillExpressiveSection(
                    title = stringResource(R.string.ime_settings_title),
                    icon = Icons.Outlined.Keyboard,
                    tone = AutofillSectionTone.TERTIARY,
                    summaryBadge = stringResource(R.string.autofill_active_count, imeActiveCount, 3),
                    containedSettingTitleRes = setOf(
                        Setting.IME_MANAGE_INPUT_METHODS.titleRes,
                        Setting.IME_KEY_VIBRATION_TITLE.titleRes,
                        Setting.IME_SCRAMBLE_PIN_TITLE.titleRes,
                        Setting.IME_HIDE_PIN_PREVIEW_TITLE.titleRes,
                    ),
                ) {
                    AutofillActionRow(
                        icon = Icons.Outlined.Settings,
                        setting = Setting.IME_MANAGE_INPUT_METHODS,
                        tone = AutofillSectionTone.TERTIARY,
                        onClick = ::openSystemKeyboardSettings,
                    )
                    Box(modifier = Modifier.testTag("ime_key_vibration_setting")) {
                        AutofillSwitchRow(
                            icon = Icons.Outlined.Vibration,
                            setting = Setting.IME_KEY_VIBRATION_TITLE,
                            checked = imeKeyboardOptions.keyVibrationEnabled,
                            tone = AutofillSectionTone.TERTIARY,
                            onCheckedChange = { scope.launch { preferences.setImeKeyVibrationEnabled(it) } },
                        )
                    }
                    Box(modifier = Modifier.testTag("ime_scramble_pin_setting")) {
                        AutofillSwitchRow(
                            icon = Icons.Outlined.Keyboard,
                            setting = Setting.IME_SCRAMBLE_PIN_TITLE,
                            checked = imeKeyboardOptions.scramblePin,
                            tone = AutofillSectionTone.TERTIARY,
                            onCheckedChange = { scope.launch { preferences.setImeScramblePin(it) } },
                        )
                    }
                    Box(modifier = Modifier.testTag("ime_hide_pin_preview_setting")) {
                        AutofillSwitchRow(
                            icon = Icons.Outlined.VisibilityOff,
                            setting = Setting.IME_HIDE_PIN_PREVIEW_TITLE,
                            checked = imeKeyboardOptions.hidePinPreview,
                            tone = AutofillSectionTone.TERTIARY,
                            onCheckedChange = { scope.launch { preferences.setImeHidePinPreview(it) } },
                        )
                    }
                }

                val totalExclusions = blacklistPackages.size + saveBlockedTargetRecords.size + blockedFieldSignatureRecords.size
                AutofillExpressiveSection(
                    title = stringResource(R.string.autofill_section_exclusions),
                    icon = Icons.Outlined.Block,
                    tone = AutofillSectionTone.ERROR,
                    summaryBadge = totalExclusions.toString(),
                    containedSettingTitleRes = setOf(
                        Setting.AUTOFILL_V2_BLACKLIST.titleRes,
                        Setting.AUTOFILL_BLACKLIST_MANAGE.titleRes,
                        Setting.AUTOFILL_SAVE_BLOCKED_TARGETS_MANAGE.titleRes,
                        Setting.AUTOFILL_BLOCKED_FIELDS_MANAGE.titleRes,
                    ),
                ) {
                    AutofillSwitchRow(
                        icon = Icons.Outlined.Block,
                        setting = Setting.AUTOFILL_V2_BLACKLIST,
                        subtitle = stringResource(R.string.autofill_v2_blacklist_desc, blacklistPackages.size),
                        checked = blacklistEnabled,
                        tone = AutofillSectionTone.ERROR,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setBlacklistEnabled(enabled) }
                        },
                    )
                    AutofillActionRow(
                        icon = Icons.Outlined.Apps,
                        setting = Setting.AUTOFILL_BLACKLIST_MANAGE,
                        subtitle = stringResource(R.string.autofill_blacklist_manage_desc, blacklistPackages.size),
                        trailingCount = blacklistPackages.size,
                        tone = AutofillSectionTone.ERROR,
                        onClick = { showBlacklistDialog = true },
                    )
                    AutofillActionRow(
                        icon = Icons.Outlined.Language,
                        setting = Setting.AUTOFILL_SAVE_BLOCKED_TARGETS_MANAGE,
                        subtitle = stringResource(
                            R.string.autofill_save_blocked_targets_manage_desc,
                            saveBlockedTargetRecords.size,
                        ),
                        trailingCount = saveBlockedTargetRecords.size,
                        tone = AutofillSectionTone.ERROR,
                        onClick = onNavigateToSaveBlockedTargets,
                    )
                    AutofillActionRow(
                        icon = Icons.Outlined.DoNotDisturb,
                        setting = Setting.AUTOFILL_BLOCKED_FIELDS_MANAGE,
                        subtitle = stringResource(
                            R.string.autofill_blocked_fields_manage_desc,
                            blockedFieldSignatureRecords.size,
                        ),
                        trailingCount = blockedFieldSignatureRecords.size,
                        tone = AutofillSectionTone.ERROR,
                        onClick = onNavigateToBlockedFields,
                    )
                }

                AutofillFooterNoticeCard(
                    text = stringResource(R.string.autofill_v2_freeze_notice),
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (showDomainStrategyDialog) {
            DomainStrategyDialog(
                currentStrategy = domainMatchStrategy,
                onStrategySelected = { strategy ->
                    scope.launch { preferences.setDomainMatchStrategy(strategy) }
                },
                onDismiss = { showDomainStrategyDialog = false },
            )
        }

        if (showBlacklistDialog) {
            V2BlacklistManagementDialog(
                blacklistPackages = blacklistPackages,
                onDismiss = { showBlacklistDialog = false },
                onPackageToggle = { packageName, shouldBlock ->
                    scope.launch {
                        if (shouldBlock) {
                            preferences.addToBlacklist(packageName)
                        } else {
                            preferences.removeFromBlacklist(packageName)
                        }
                    }
                },
            )
        }

        if (showOtpDurationDialog) {
            OtpDurationDialog(
                currentDuration = otpNotificationDurationSeconds,
                onDurationSelected = { duration ->
                    scope.launch { preferences.setOtpNotificationDuration(duration) }
                    showOtpDurationDialog = false
                },
                onDismiss = { showOtpDurationDialog = false },
            )
        }
    }
}

/** OEMs may omit or restrict individual settings activities; keep navigation safe. */
private fun openCredentialProviderSettings(context: Context) {
    val needsProviderEnable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        try {
            context.getSystemService(CredentialManager::class.java)
                ?.isEnabledCredentialProviderService(ComponentName(context, MonicaCredentialProviderService::class.java)) == false
        } catch (_: RuntimeException) {
            // Some system implementations throw for this query; unknown is not disabled.
            false
        }
    } else false
    val destinations = buildList {
        if (needsProviderEnable) {
            add(Intent(Settings.ACTION_CREDENTIAL_PROVIDER, Uri.parse("package:${context.packageName}")))
        }
        add(Intent(Settings.ACTION_SECURITY_SETTINGS))
        add(Intent(Settings.ACTION_SETTINGS))
    }
    for (intent in destinations) {
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Try the next available system settings destination.
        } catch (_: SecurityException) {
            // A restricted OEM entry must not crash the settings page.
        }
    }
}

@Composable
private fun DomainStrategyDialog(
    currentStrategy: DomainMatchStrategy,
    onStrategySelected: (DomainMatchStrategy) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AutofillSettingsChoiceSheet(
        title = stringResource(R.string.autofill_domain_strategy_dialog_title),
        description = "",
        choices = DomainMatchStrategy.entries.map { strategy ->
            AutofillSettingsChoice(
                strategy.name,
                DomainMatchStrategy.getDisplayName(context, strategy),
                DomainMatchStrategy.getDescription(context, strategy),
            )
        },
        selectedKey = currentStrategy.name,
        onSelect = { key ->
            onStrategySelected(DomainMatchStrategy.valueOf(key))
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun V2BlacklistManagementDialog(
    blacklistPackages: Set<String>,
    onDismiss: () -> Unit,
    onPackageToggle: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        installedApps = loadInstalledApps(context)
        isLoading = false
    }

    val filteredApps = remember(installedApps, searchQuery) {
        val matchingApps = if (searchQuery.isBlank()) installedApps else {
            val query = searchQuery.trim().lowercase(java.util.Locale.getDefault())
            installedApps.filter { app ->
                app.appName.lowercase(java.util.Locale.getDefault()).contains(query) ||
                    app.packageName.lowercase(java.util.Locale.getDefault()).contains(query)
            }
        }
        // Blocked apps are the active items in this management view; keep them
        // visible at the top while retaining alphabetical order within each group.
        matchingApps.sortedWith(
            compareByDescending<AppInfo> { blacklistPackages.contains(it.packageName) }
                .thenBy { it.appName.lowercase(java.util.Locale.getDefault()) }
                .thenBy { it.packageName.lowercase(java.util.Locale.getDefault()) },
        )
    }

    MonicaModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.autofill_blacklist_dialog_title),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (blacklistPackages.isNotEmpty()) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (blacklistPackages.isNotEmpty()) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Text(
                        text = blacklistPackages.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Text(
                text = stringResource(R.string.autofill_blacklist_dialog_desc),
                modifier = Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text(stringResource(R.string.search_apps)) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
            )

            val listMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.52f).coerceAtLeast(180f).dp

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) {
                            stringResource(R.string.autofill_blacklist_no_apps)
                        } else {
                            stringResource(R.string.autofill_blacklist_no_match, searchQuery)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Keep rows tied to packages rather than their current
                    // position so filtering cannot reuse a previous icon.
                    itemsIndexed(
                        items = filteredApps,
                        key = { _, item -> item.packageName },
                    ) { index, app ->
                        val checked = blacklistPackages.contains(app.packageName)
                        val rowBg by autofillSettingColor(
                            targetValue = if (checked) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            label = "blacklistRowBg",
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = settingsSectionItemShape(index, filteredApps.size),
                            color = rowBg,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hapticSwitchToggleable(
                                        value = checked,
                                        role = Role.Switch,
                                        onValueChange = { onPackageToggle(app.packageName, it) },
                                    )
                                    .heightIn(min = 60.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIcon(app = app, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = checked,
                                    onCheckedChange = null,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = onDismiss) {
                    Text(text = stringResource(R.string.autofill_blacklist_dialog_done))
                }
            }
        }
    }
}

@Composable
private fun OtpDurationDialog(
    currentDuration: Int,
    onDurationSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AutofillSettingsChoiceSheet(
        title = stringResource(R.string.autofill_otp_notification_duration),
        description = stringResource(R.string.autofill_otp_notification_duration_desc),
        choices = listOf(15, 30, 60, 120).map { AutofillSettingsChoice(it.toString(), "${it}s") },
        selectedKey = currentDuration.toString(),
        onSelect = { onDurationSelected(it.toInt()) },
        onDismiss = onDismiss,
    )
}
