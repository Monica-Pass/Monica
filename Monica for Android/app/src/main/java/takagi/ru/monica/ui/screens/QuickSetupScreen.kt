package takagi.ru.monica.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.QuickSetupPreset
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.main.navigation.SteamDockIcon
import takagi.ru.monica.ui.quicksetup.*
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.utils.decodeCreateLocation
import takagi.ru.monica.viewmodel.SettingsViewModel

private const val REMEMBER_LAST = "remember"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickSetupScreen(
    settingsViewModel: SettingsViewModel,
    securityManager: SecurityManager,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onOpenMasterPassword: () -> Unit,
    onOpenSecurityQuestions: () -> Unit,
    onOpenAutofillSettings: () -> Unit,
    onOpenBitwardenSettings: () -> Unit,
    onOpenWebDavBackup: () -> Unit,
    onOpenLocalKeePass: () -> Unit,
    onOpenImportData: (fromApps: Boolean) -> Unit,
    onOpenMonicaPlus: () -> Unit,
) {
    val settings by settingsViewModel.settings.collectAsState()
    val context = LocalContext.current
    val app = context.applicationContext ?: context
    val manager = remember(app) { SettingsManager(app) }
    val registry = remember(app) { PasswordDatabase.getDatabase(app).allCreateDatabaseRegistrations() }
    val databases by registry.collectAsState(initial = null)
    val savedKeyFlow = remember(manager) {
        manager.allCreateDefaultDatabaseFlow.map { it?.stableKey ?: REMEMBER_LAST }
    }
    val savedKey by savedKeyFlow.collectAsState(initial = null)
    val remarks = rememberBitwardenVaultRemarks()
    val options = databases?.let { buildAllCreateDefaultOptions(it.mdbx, it.keepass, it.bitwarden, remarks) }.orEmpty()
    var step by rememberSaveable { mutableStateOf(QuickSetupStep.WELCOME) }
    var draftKey by rememberSaveable { mutableStateOf<String?>(null) }
    val chosenKey = draftKey ?: savedKey
    val chosenTarget = decodeCreateLocation(chosenKey)
    val selectionUnavailable = chosenTarget != null && databases?.contains(chosenTarget) == false
    val showDatabase = databases?.hasMultiple == true || step == QuickSetupStep.DEFAULT_DATABASE
    val steps = QuickSetupStep.entries.filter { it != QuickSetupStep.DEFAULT_DATABASE || showDatabase }
    val index = steps.indexOf(step)
    val scope = rememberCoroutineScope()
    val stepState = rememberSaveableStateHolder()
    var saving by remember { mutableStateOf(false) }
    var dockDragging by remember { mutableStateOf(false) }
    var pendingName by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = pendingName?.let(QuickSetupPreset::valueOf)
    var review by rememberSaveable { mutableStateOf(false) }
    var forward by rememberSaveable { mutableStateOf(true) }
    var languageOpen by rememberSaveable { mutableStateOf(false) }
    var colorPulse by remember { mutableIntStateOf(0) }
    val revisit = settings.quickSetupCompleted
    val motion = !settings.reduceAnimations && rememberSystemAnimatorsEnabled()
    val direction = LocalLayoutDirection.current
    val scheme = remember { MotionScheme.expressive() }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    fun go(target: QuickSetupStep) {
        if (target == step) return
        forward = target.ordinal > step.ordinal
        pendingName = null
        draftKey = null
        step = target
    }
    fun summary() {
        review = false
        go(QuickSetupStep.READY)
    }
    fun back() {
        if (saving || dockDragging) return
        if (review) summary() else steps.getOrNull(index - 1)?.let(::go)
    }
    fun save(action: suspend () -> Unit) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, R.string.qs_save_failed, Toast.LENGTH_LONG).show()
            } finally {
                saving = false
            }
        }
    }
    fun finish(close: () -> Unit) = save { settingsViewModel.completeQuickSetup(); close() }
    fun next() {
        if (saving || dockDragging) return
        when (step) {
            QuickSetupStep.READY -> finish(onFinish)
            QuickSetupStep.DATA_IMPORT -> save {
                // A child import screen may have just returned, before Compose receives Room's update.
                if (registry.first().hasMultiple) go(QuickSetupStep.DEFAULT_DATABASE) else summary()
            }
            QuickSetupStep.DEFAULT_DATABASE -> save {
                if (draftKey != null && draftKey != savedKey) {
                    if (chosenTarget != null && !registry.first().contains(chosenTarget)) {
                        Toast.makeText(context, R.string.all_create_default_database_unavailable_notice, Toast.LENGTH_LONG).show()
                        return@save
                    }
                    manager.setAllCreateDefaultDatabase(chosenTarget)
                }
                summary()
            }
            QuickSetupStep.PRESET -> if (pending != null) save {
                settingsViewModel.applyQuickSetupPreset(pending)
                if (review) summary() else go(QuickSetupStep.BOTTOM_NAV)
            } else if (review) summary() else go(QuickSetupStep.BOTTOM_NAV)
            else -> if (review) summary() else go(steps[index + 1])
        }
    }
    BackHandler(enabled = index > 0 || saving || dockDragging) { back() }
    CompositionLocalProvider(LocalQuickSetupMotionEnabled provides motion, LocalQuickSetupMotion provides scheme) {
        val primary = when {
            step == QuickSetupStep.READY -> if (revisit) R.string.qs_finish else R.string.qs_enter_monica
            step == QuickSetupStep.WELCOME -> R.string.qs_start
            step == QuickSetupStep.PRESET && pending != null -> R.string.qs_use_preset
            review && step != QuickSetupStep.DATA_IMPORT -> R.string.qs_return_summary
            else -> R.string.qs_next
        }
        Scaffold(
            topBar = {
                QuickSetupTopBar(step, index, steps.size, review, !saving && !dockDragging,
                    onSkip = { finish(onSkip) }, onReturnToReady = ::summary)
            },
            bottomBar = {
                QuickSetupBottomBar(
                    primaryText = stringResource(primary), isFinalAction = step == QuickSetupStep.READY,
                    enabled = !saving && !dockDragging,
                    nextEnabled = step != QuickSetupStep.DEFAULT_DATABASE ||
                        (databases != null && savedKey != null && (!selectionUnavailable || draftKey == null)),
                    onBack = if (index > 0) ::back else null, onNext = ::next,
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                QuickSetupExpressiveStage(step, if (forward) 1 else -1, revisit, pending, colorPulse, ::summary)
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { expressiveStepContentTransition(targetState.ordinal > initialState.ordinal, direction, motion, scheme) },
                    modifier = Modifier.fillMaxWidth().weight(1f), label = "quickSetupStep",
                ) { target ->
                    stepState.SaveableStateProvider(target.name) {
                        if (target == QuickSetupStep.BOTTOM_NAV) {
                            QuickSetupDockStep(settings, !saving, { dockDragging = it }) { order, visible ->
                                save { settingsViewModel.updateQuickSetupNavigation(order, visible) }
                            }
                        } else {
                            Column(
                                Modifier.fillMaxSize().testTag("quick_setup_${target.name}")
                                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                when (target) {
                                    QuickSetupStep.WELCOME -> WelcomeStepContent(settings.language) { languageOpen = true }
                                    QuickSetupStep.PRESET -> PresetStepContent(settings, pending) { if (!saving) pendingName = it?.name }
                                    QuickSetupStep.CUSTOMIZE -> CustomizeStepContent(settings, dark, onColorSchemeSelected = {
                                        if (it != settings.colorScheme) {
                                            settingsViewModel.updateColorScheme(it)
                                            colorPulse++
                                        }
                                    }, viewModel = settingsViewModel)
                                    QuickSetupStep.SECURITY -> SecurityStepContent(settings.biometricEnabled,
                                        securityManager.isMasterPasswordSet(), securityManager.areSecurityQuestionsSet(),
                                        onOpenMasterPassword, onOpenSecurityQuestions, onOpenAutofillSettings,
                                        settingsViewModel::updateBiometricEnabled)
                                    QuickSetupStep.DATA_IMPORT -> DataImportStepContent(onOpenBitwardenSettings, onOpenLocalKeePass,
                                        onOpenWebDavBackup, onOpenImportData)
                                    QuickSetupStep.DEFAULT_DATABASE -> if (databases != null && savedKey != null) {
                                        QuickSetupDefaultDatabasePage(options, chosenTarget, selectionUnavailable) {
                                            if (!saving) draftKey = it?.stableKey ?: REMEMBER_LAST
                                        }
                                    }
                                    QuickSetupStep.READY -> ReadyStepContent(settings, securityManager.isMasterPasswordSet(),
                                        onJumpToStep = { review = true; go(it) },
                                        onOpenMonicaPlus = onOpenMonicaPlus,
                                        databaseLabel = if (databases?.hasMultiple != true || savedKey == null) null
                                            else options.firstOrNull { it.target.stableKey == savedKey }?.title
                                                ?: stringResource(if (savedKey == REMEMBER_LAST) R.string.all_create_default_database_remember
                                                    else R.string.all_create_default_database_unavailable_notice),
                                    )
                                    QuickSetupStep.BOTTOM_NAV -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
        if (languageOpen) {
            LanguageSelectionDialog(settings.language, { chosen ->
                languageOpen = false
                if (chosen != settings.language) settingsViewModel.updateLanguage(chosen)
            }, { languageOpen = false })
        }
    }
}

internal fun tabIcon(tab: BottomNavContentTab): ImageVector = when (tab) {
    BottomNavContentTab.VAULT_V2 -> Icons.Default.Home
    BottomNavContentTab.PASSWORDS -> Icons.Default.Lock
    BottomNavContentTab.AUTHENTICATOR -> Icons.Default.Security
    BottomNavContentTab.CARD_WALLET -> Icons.Default.Wallet
    BottomNavContentTab.GENERATOR -> Icons.Default.AutoAwesome
    BottomNavContentTab.NOTES -> Icons.Default.Note
    BottomNavContentTab.SEND -> Icons.Default.Send
    BottomNavContentTab.PASSKEY -> Icons.Default.Key
    BottomNavContentTab.STEAM -> SteamDockIcon
}
