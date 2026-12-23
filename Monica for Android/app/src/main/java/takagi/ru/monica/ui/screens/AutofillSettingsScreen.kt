package takagi.ru.monica.ui.screens

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight


import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.components.SettingsPanelGroup
import takagi.ru.monica.ui.components.SettingsPanelRow
import takagi.ru.monica.R
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import takagi.ru.monica.autofill_ng.AutofillPreferences
import takagi.ru.monica.autofill_ng.DomainMatchStrategy
import takagi.ru.monica.autofill_ng.core.AutofillServiceChecker
import takagi.ru.monica.ui.components.AutofillStatusCard
import takagi.ru.monica.utils.SettingsManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun AutofillSettingsScreen(
    onNavigateBack: () -> Unit
) {
    var showDefaultManager by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 准备共享元素 Modifier
    val sharedTransitionScope = takagi.ru.monica.ui.LocalSharedTransitionScope.current
    val animatedVisibilityScope = takagi.ru.monica.ui.LocalAnimatedVisibilityScope.current
    
    var scaffoldModifier: Modifier = Modifier
    if (false && sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope!!) {
            scaffoldModifier = Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "autofill_settings_card"),
                animatedVisibilityScope = animatedVisibilityScope!!,
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds
            )
        }
    }
    

    val autofillPreferences = remember { AutofillPreferences(context) }
    val settingsManager = remember { SettingsManager(context) }
    
    // 自动填充验证设置
    val appSettings by settingsManager.settingsFlow.collectAsState(initial = takagi.ru.monica.data.AppSettings())
    val autofillAuthRequired = appSettings.autofillAuthRequired
    val domainMatchStrategy by autofillPreferences.domainMatchStrategy.collectAsState(initial = DomainMatchStrategy.BASE_DOMAIN)
    val fillSuggestionsEnabled by autofillPreferences.isFillSuggestionsEnabled.collectAsState(initial = true)
    val manualSelectionEnabled by autofillPreferences.isManualSelectionEnabled.collectAsState(initial = true)
    val biometricQuickFillEnabled by autofillPreferences.isBiometricQuickFillEnabled.collectAsState(initial = true)
    val requestSaveDataEnabled by autofillPreferences.isRequestSaveDataEnabled.collectAsState(initial = true)
    val autoSaveAppInfoEnabled by autofillPreferences.isAutoSaveAppInfoEnabled.collectAsState(initial = true)
    val autoSaveWebsiteInfoEnabled by autofillPreferences.isAutoSaveWebsiteInfoEnabled.collectAsState(initial = true)
    val autoUpdateDuplicatePasswordsEnabled by autofillPreferences.isAutoUpdateDuplicatePasswordsEnabled.collectAsState(initial = false)
    val showSaveNotificationEnabled by autofillPreferences.isShowSaveNotificationEnabled.collectAsState(initial = true)
    val smartTitleGenerationEnabled by autofillPreferences.isSmartTitleGenerationEnabled.collectAsState(initial = true)
    val blacklistEnabled by autofillPreferences.isBlacklistEnabled.collectAsState(initial = true)
    val blacklistPackages by autofillPreferences.blacklistPackages.collectAsState(initial = AutofillPreferences.DEFAULT_BLACKLIST_PACKAGES)
    
    var showStrategyDialog by remember { mutableStateOf(false) }
    var showBlacklistPage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    
    // 服务状态检查器
    val serviceChecker = remember { AutofillServiceChecker(context) }
    var serviceStatus by remember { mutableStateOf<AutofillServiceChecker.ServiceStatus?>(null) }
    
    // 获取生命周期所有者
    val lifecycleOwner = LocalLifecycleOwner.current
    
    // 刷新状态的函数
    fun refreshAutofillStatus() {
        scope.launch {
            serviceStatus = serviceChecker.checkServiceStatus()
        }
    }
    
    // 监听生命周期,当界面 Resume 时刷新状态
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                android.util.Log.d("AutofillSettings", "界面 Resume,刷新自动填充状态")
                refreshAutofillStatus()
            }
        }
        
        lifecycleOwner.lifecycle.addObserver(observer)
        
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    // 首次加载时检查状态
    LaunchedEffect(Unit) {
        refreshAutofillStatus()
    }
    
    if (showDefaultManager) DefaultPasswordManagerSheet { showDefaultManager = false; refreshAutofillStatus() }

    if (showBlacklistPage) {
        BlacklistScreen(
            blacklistPackages = blacklistPackages,
            onDismiss = { showBlacklistPage = false },
            onPackageToggle = { packageName, isBlacklisted ->
                scope.launch {
                    if (isBlacklisted) {
                        autofillPreferences.addToBlacklist(packageName)
                    } else {
                        autofillPreferences.removeFromBlacklist(packageName)
                    }
                }
            }
        )
        return
    }

    Scaffold(
        modifier = scaffoldModifier,
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text(
                            stringResource(R.string.autofill_settings_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.autofill_settings_back))
                    }
                },
                actions = {
                    // 添加刷新按钮
                    IconButton(
                        onClick = { 
                            android.util.Log.d("AutofillSettings", "手动刷新状态")
                            refreshAutofillStatus() 
                        }
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.autofill_settings_refresh),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部状态卡片 - 使用新的 AutofillStatusCard 组件
            serviceStatus?.let { status ->
                AutofillStatusCard(
                    status = status, compact = true,
                    onEnableClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
                            intent.data = Uri.parse("package:${context.packageName}")
                            context.startActivity(intent)
                        }
                    }
                )
            }
            
            // 系统设置卡片
            takagi.ru.monica.ui.components.SettingsPanelGroup("") {
                takagi.ru.monica.ui.components.SettingsPanelRow(
                    Icons.Outlined.Settings,
                    Setting.DEFAULT_MANAGER_TITLE,
                    Setting.DEFAULT_MANAGER_TITLE.summary(),
                    onClick = { showDefaultManager = true }
                )
            }

            SectionCard(
                title = stringResource(R.string.autofill_system_settings_title),
                icon = Icons.Outlined.Settings,
                iconTint = MaterialTheme.colorScheme.primary
            ) {
                AutofillSettingItem(
                    icon = Icons.Outlined.Smartphone,
                    setting = Setting.AUTOFILL_SYSTEM_SET_PROVIDER,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
                            intent.data = Uri.parse("package:${context.packageName}")
                            context.startActivity(intent)
                        }
                    }
                )
                
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

                    AutofillSettingItem(
                        icon = Icons.Outlined.Key,
                        setting = Setting.AUTOFILL_SYSTEM_PASSKEY_SETTINGS,
                        onClick = {
                            val intent = Intent(Settings.ACTION_SETTINGS)
                            context.startActivity(intent)
                        }
                    )
                }
                

                AutofillSettingItem(
                    icon = Icons.Outlined.Language,
                    setting = Setting.AUTOFILL_SYSTEM_CHROME_SETTINGS,
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://passwords.google.com/options"))
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            val chromeIntent = context.packageManager.getLaunchIntentForPackage("com.android.chrome")
                            if (chromeIntent != null) {
                                context.startActivity(chromeIntent)
                            }
                        }
                    }
                )
            }
            
            // 匹配设置卡片
            SectionCard(
                title = stringResource(R.string.autofill_match_settings_title),
                icon = Icons.Outlined.Link,
                iconTint = MaterialTheme.colorScheme.secondary
            ) {
                AutofillSettingItem(
                    icon = Icons.Outlined.AccountTree,
                    setting = Setting.AUTOFILL_DOMAIN_STRATEGY_TITLE,
                    subtitle = DomainMatchStrategy.getDisplayName(context, domainMatchStrategy),
                    trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    onClick = { showStrategyDialog = true }
                )
            }
            
            // 填充行为卡片
            SectionCard(
                title = stringResource(R.string.autofill_fill_behavior_title),
                icon = Icons.Outlined.Input,
                iconTint = MaterialTheme.colorScheme.tertiary
            ) {

                SwitchSettingItem(
                    icon = Icons.Outlined.AutoAwesome,
                    setting = Setting.AUTOFILL_FILL_SUGGESTIONS,
                    checked = fillSuggestionsEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setFillSuggestionsEnabled(it)
                        }
                    }
                )
                

                SwitchSettingItem(
                    icon = Icons.Outlined.TouchApp,
                    setting = Setting.AUTOFILL_FILL_MANUAL_SELECTION,
                    checked = manualSelectionEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setManualSelectionEnabled(it)
                        }
                    }
                )


                val respectAutofillDisabled by autofillPreferences.isRespectAutofillDisabledEnabled.collectAsState(initial = false)
                SwitchSettingItem(
                    icon = Icons.Outlined.DoNotDisturb,
                    setting = Setting.AUTOFILL_RESPECT_DISABLED_FLAG_TITLE,
                    checked = respectAutofillDisabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setRespectAutofillDisabledEnabled(it)
                        }
                    }
                )
            }
            
            // 验证器设置卡片
            SectionCard(
                title = stringResource(R.string.autofill_otp_settings_title),
                icon = Icons.Outlined.LockClock,
                iconTint = MaterialTheme.colorScheme.secondary
            ) {
                val showOtpNotification by autofillPreferences.isOtpNotificationEnabled.collectAsState(initial = false)
                val autoCopyOtp by autofillPreferences.isAutoCopyOtpEnabled.collectAsState(initial = false)
                val otpDuration by autofillPreferences.otpNotificationDuration.collectAsState(initial = 30)

                SwitchSettingItem(
                    icon = Icons.Outlined.Notifications,
                    setting = Setting.AUTOFILL_SHOW_OTP_NOTIFICATION,
                    checked = showOtpNotification,
                    onCheckedChange = {  enabled ->
                        scope.launch {
                            autofillPreferences.setOtpNotificationEnabled(enabled)
                            if (enabled) {
                                // 跳转到通知设置
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            }
                        }
                    }
                )


                SwitchSettingItem(
                    icon = Icons.Outlined.ContentCopy,
                    setting = Setting.AUTOFILL_AUTO_COPY_OTP,
                    checked = autoCopyOtp,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setAutoCopyOtpEnabled(it)
                        }
                    }
                )
                
                // Duration Slider or Selection? Simple text input or predefined here for simplicity?
                // Using a simple row for now as slider takes more space.
                // Let's use a dialog selection or just a simple cycle for now.
                // Or simply repurpose AutofillSettingItem to click and pick.
                // Let's add a "Duration: Xs" item.

                 AutofillSettingItem(
                    icon = Icons.Outlined.Timer,
                    setting = Setting.AUTOFILL_OTP_NOTIFICATION_DURATION,
                    subtitle = "${otpDuration}s",
                    onClick = {
                        // Cycle through values 15 -> 30 -> 60 -> 120 -> 15
                        val next = when (otpDuration) {
                            15 -> 30
                            30 -> 60
                            60 -> 120
                            else -> 15
                        }
                        scope.launch {
                            autofillPreferences.setOtpNotificationDuration(next)
                        }
                    }
                )
            }
            
            // 保存行为卡片
            SectionCard(
                title = stringResource(R.string.autofill_save_behavior_title),
                icon = Icons.Outlined.Save,
                iconTint = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f)
            ) {
                SwitchSettingItem(
                    icon = Icons.Outlined.AddCircleOutline,
                    setting = Setting.AUTOFILL_SAVE_ENABLE,
                    checked = requestSaveDataEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setRequestSaveDataEnabled(it)
                        }
                    }
                )
                

                SwitchSettingItem(
                    icon = Icons.Outlined.Sync,
                    setting = Setting.AUTOFILL_SAVE_UPDATE_DUPLICATE,
                    checked = autoUpdateDuplicatePasswordsEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setAutoUpdateDuplicatePasswordsEnabled(it)
                        }
                    }
                )
                

                SwitchSettingItem(
                    icon = Icons.Outlined.Notifications,
                    setting = Setting.AUTOFILL_SAVE_SHOW_NOTIFICATION,
                    checked = showSaveNotificationEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setShowSaveNotificationEnabled(it)
                        }
                    }
                )
                

                SwitchSettingItem(
                    icon = Icons.Outlined.AutoAwesome,
                    setting = Setting.AUTOFILL_SAVE_SMART_TITLE,
                    checked = smartTitleGenerationEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setSmartTitleGenerationEnabled(it)
                        }
                    }
                )
                

                SwitchSettingItem(
                    icon = Icons.Outlined.PhoneAndroid,
                    setting = Setting.AUTOFILL_SAVE_APP_INFO,
                    checked = autoSaveAppInfoEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setAutoSaveAppInfoEnabled(it)
                        }
                    }
                )
                

                SwitchSettingItem(
                    icon = Icons.Outlined.Public,
                    setting = Setting.AUTOFILL_SAVE_WEBSITE_INFO,
                    checked = autoSaveWebsiteInfoEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setAutoSaveWebsiteInfoEnabled(it)
                        }
                    }
                )
            }
            
            // 黑名单卡片
            SectionCard(
                title = stringResource(R.string.autofill_blacklist_title),
                icon = Icons.Outlined.Block,
                iconTint = MaterialTheme.colorScheme.error
            ) {
                SwitchSettingItem(
                    icon = Icons.Outlined.Block,
                    setting = Setting.AUTOFILL_BLACKLIST_ENABLE,
                    checked = blacklistEnabled,
                    onCheckedChange = {
                        scope.launch {
                            autofillPreferences.setBlacklistEnabled(it)
                        }
                    }
                )
                
                if (blacklistEnabled) {

                    AutofillSettingItem(
                        icon = Icons.Outlined.Apps,
                        setting = Setting.AUTOFILL_BLACKLIST_MANAGE,
                        subtitle = stringResource(R.string.autofill_blacklist_manage_desc, blacklistPackages.size),
                        trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        onClick = { showBlacklistPage = true }
                    )
                }
            }
            
            // 底部说明
            InfoCard()
        }
    }
    
    // 域名匹配策略选择对话框
    if (showStrategyDialog) {
        StrategySelectionDialog(
            currentStrategy = domainMatchStrategy,
            onStrategySelected = { strategy ->
                scope.launch {
                    autofillPreferences.setDomainMatchStrategy(strategy)
                    showStrategyDialog = false
                }
            },
            onDismiss = { showStrategyDialog = false }
        )
    }
    

}

// 状态Banner组件
@Composable
fun StatusBanner(isEnabled: Boolean) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isEnabled) 
                MaterialTheme.colorScheme.primaryContainer 
            else 
                MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            if (isEnabled)
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            else
                                MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isEnabled) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = if (isEnabled)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.error
                    )
                }
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEnabled) {
                            stringResource(R.string.autofill_status_enabled)
                        } else {
                            stringResource(R.string.autofill_status_disabled)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isEnabled)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            MaterialTheme.colorScheme.onErrorContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isEnabled) 
                            stringResource(R.string.autofill_status_enabled_desc)
                        else 
                            stringResource(R.string.autofill_status_disabled_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isEnabled)
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        else
                            MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

// 分区卡片组件
@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    SettingsPanelGroup(title, Modifier.settingsSearchAnchor(title), content)
}

// 设置项组件
@Composable
fun AutofillSettingItem(
    icon: ImageVector,
    setting: Setting,
    subtitle: String = setting.summary(),
    trailingIcon: ImageVector = Icons.Outlined.OpenInNew,
    onClick: () -> Unit
) {
    val title = setting.title()
    SettingsPanelRow(icon, setting, subtitle, onClick = onClick)
}

// 开关设置项组件
@Composable
fun SwitchSettingItem(
    icon: ImageVector,
    setting: Setting,
    subtitle: String = setting.summary(),
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val title = setting.title()
    SettingsPanelRow(icon, setting, subtitle, checked = checked, onCheckedChange = onCheckedChange)
}

// 普通设置项组件
@Composable
fun AutofillSettingItem(
    icon: ImageVector,
    setting: Setting,
    subtitle: String = setting.summary(),
    onClick: () -> Unit
) {
    val title = setting.title()
    SettingsPanelRow(icon, setting, subtitle, onClick = onClick)
}

// 策略选择对话框
@Composable
fun StrategySelectionDialog(
    currentStrategy: DomainMatchStrategy,
    onStrategySelected: (DomainMatchStrategy) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    
    AlertDialog(
        modifier = Modifier.testTag("autofill_strategy_dialog"),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.AccountTree,
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { 
            Text(
                stringResource(R.string.autofill_domain_strategy_dialog_title),
                fontWeight = FontWeight.Bold
            ) 
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DomainMatchStrategy.values().forEach { strategy ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onStrategySelected(strategy) },
                        color = if (strategy == currentStrategy) 
                            MaterialTheme.colorScheme.primaryContainer 
                        else 
                            Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RadioButton(
                                selected = strategy == currentStrategy,
                                onClick = { onStrategySelected(strategy) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = DomainMatchStrategy.getDisplayName(context, strategy),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (strategy == currentStrategy) 
                                        FontWeight.SemiBold 
                                    else 
                                        FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = DomainMatchStrategy.getDescription(context, strategy),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("autofill_strategy_close")) {
                Text(stringResource(R.string.autofill_domain_strategy_dialog_close))
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

// 黑名单管理对话框
@Composable
fun InfoCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.autofill_info_card_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}



