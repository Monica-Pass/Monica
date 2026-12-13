package design.monica.details.accountsync

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import design.monica.details.R
import design.monica.details.approvaldesign.*
import design.monica.details.settings.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Only synthetic, in-memory targets. No provider, database or credential access. */
class AccountSyncPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = intent.getBooleanExtra("dark", night)
        val motion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f &&
            !intent.getBooleanExtra("reduceMotion", false)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.auto(0, 0) { dark })
        val language = intent.getStringExtra("lang") ?: if (intent.getBooleanExtra("rtl", false)) "ar" else null
        val localized = language?.let {
            createConfigurationContext(Configuration(resources.configuration).apply {
                setLocale(java.util.Locale.forLanguageTag(it))
            }).resources
        } ?: resources
        val rtl = localized.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        window.decorView.layoutDirection = localized.configuration.layoutDirection
        setContent {
            val density = LocalDensity.current
            val scale = intent.getFloatExtra("fontScale", density.fontScale).takeIf { it.isFinite() } ?: density.fontScale
            CompositionLocalProvider(
                LocalResources provides localized,
                LocalConfiguration provides localized.configuration,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(density.density, scale.coerceIn(0.8f, 2.2f)),
            ) {
                ApprovalDesignTheme(darkTheme = dark, motionEnabled = motion) {
                    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                        AccountSyncPreview(intent.getStringExtra("scenario") ?: "dock", onBack = { finish() })
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSyncPreview(scenario: String?, onBack: () -> Unit) {
    val fromSettings = scenario?.startsWith("dock") == true
    val fixtureName = scenario?.removePrefix("dock-")
    var managing by remember { mutableStateOf(!fromSettings) }
    val motion = LocalApprovalMotionEnabled.current
    val resources = LocalResources.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val demoAccounts = remember(resources) { demoAccounts(resources) }
    fun steamFixture(): SteamApprovalUiState {
        val fixture = ApprovalDesignFixtures.steamStateFor(ApprovalScenario.LIST, System.currentTimeMillis())
        return fixture.copy(pendingLogins = fixture.pendingLogins.mapIndexed { index, login ->
            login.copy(location = resources.getString(if (index == 0) R.string.preview_shanghai else R.string.preview_hangzhou))
        })
    }
    val accounts = remember {
        val initial = when (fixtureName) {
            "empty" -> emptyList()
            "current" -> demoAccounts.map { it.copy(targets = it.targets.map { t -> t.copy(phase = SyncPhase.CURRENT, issue = null) }) }
            "blocked" -> demoAccounts.map {
                when (it.id) {
                    "one" -> it.copy(needsLogin = true)
                    "drive" -> it.copy(targets = it.targets.map { t ->
                        if (t.backup) t else t.copy(phase = SyncPhase.LOCKED)
                    })
                    else -> it
                }
            }
            else -> demoAccounts
        }
        initial.toMutableStateList()
    }
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var serial by remember { mutableIntStateOf(0) }
    var openId by remember { mutableStateOf<String?>(null) }
    var configuring by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    val approvalOwner = demoAccounts.first { it.provider == Provider.BITWARDEN }
    var approval by remember {
        val fixture = ApprovalDesignFixtures.bitwardenStateFor(ApprovalScenario.LIST, System.currentTimeMillis())
        mutableStateOf(fixture.copy(
            account = fixture.account.copy(email = approvalOwner.identity),
            requests = when (fixtureName) {
                "dock", "empty", "current", "steam" -> emptyList()
                "multiple" -> fixture.requests
                else -> fixture.requests.take(1)
            },
        ))
    }
    var steam by remember {
        val fixture = steamFixture()
        mutableStateOf(fixture.copy(pendingLogins = when (fixtureName) {
            "steam", "both" -> fixture.pendingLogins.takeLast(1)
            "multiple" -> fixture.pendingLogins
            else -> emptyList()
        }))
    }
    var review by remember { mutableStateOf<ApprovalService?>(null) }
    var session by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf<ApprovalSheetStep>(ApprovalSheetStep.ListStep) }
    // Stagger local events so both providers can be previewed without a server.
    LaunchedEffect(scenario) {
        if (scenario != "dock") return@LaunchedEffect
        delay(4000)
        if (accounts.any { it.id == approvalOwner.id }) {
            val incoming = ApprovalDesignFixtures.bitwardenStateFor(ApprovalScenario.LIST, System.currentTimeMillis())
            approval = approval.copy(requests = incoming.requests.take(1))
        }
        delay(6000)
        val incoming = steamFixture()
        steam = steam.copy(pendingLogins = incoming.pendingLogins.takeLast(1))
    }
    LaunchedEffect(approval.requests) {
        val expiry = approval.requests.minOfOrNull { it.expiresAtMs } ?: return@LaunchedEffect
        delay((expiry - System.currentTimeMillis()).coerceAtLeast(1L))
        approval = approval.copy(requests = approval.requests.filter { it.expiresAtMs > System.currentTimeMillis() })
    }
    val notices = listOfNotNull(
        approval.requests.firstOrNull()?.let {
            LoginNotice(ApprovalService.BITWARDEN, approval.account.email, it.device, approval.requests.size)
        },
        steam.pendingLogins.firstOrNull()?.let {
            LoginNotice(ApprovalService.STEAM, steam.account.accountName, it.deviceName, steam.pendingLogins.size)
        },
    )

    fun updateAccount(id: String, change: (SyncAccount) -> SyncAccount) {
        val index = accounts.indexOfFirst { it.id == id }
        if (index >= 0) accounts[index] = change(accounts[index])
    }

    fun runTarget(owner: SyncAccount, target: SyncTarget) {
        val account = accounts.firstOrNull { it.id == owner.id && !it.needsLogin } ?: return
        if (target !in account.targets || target.phase == SyncPhase.RUNNING) return
        fun replace(previous: SyncTarget, next: SyncTarget) = updateAccount(account.id) { current ->
            current.copy(targets = current.targets.map { if (it == previous) next else it })
        }
        if (target.phase == SyncPhase.LOCKED) {
            replace(target, target.copy(phase = SyncPhase.PENDING, issue = null))
            return
        }
        val running = target.copy(phase = SyncPhase.RUNNING, issue = null)
        replace(target, running)
        scope.launch {
            delay(2300L)
            replace(running, running.copy(phase = SyncPhase.CURRENT, lastSuccess = resources.getString(R.string.preview_now)))
        }
    }

    fun openRequests(service: ApprovalService) {
        step = when (service) {
            ApprovalService.BITWARDEN -> approval.requests.filter { it.expiresAtMs > System.currentTimeMillis() }
                .singleOrNull()?.let { ApprovalSheetStep.BitwardenReview(it.id) }
            ApprovalService.STEAM -> steam.pendingLogins.singleOrNull()?.let { ApprovalSheetStep.SteamReview(it.id) }
        } ?: ApprovalSheetStep.ListStep
        session++
        review = service
    }

    fun syncAll() {
        accounts.toList().filterNot { it.needsLogin }.forEach { owner ->
            owner.vaults.filter { it.canRun }.forEach { runTarget(owner, it) }
        }
    }
    fun leaveAccounts() {
        openId = null
        if (fromSettings) managing = false else onBack()
    }
    BackHandler(fromSettings && managing, ::leaveAccounts)
    val saved = rememberSaveableStateHolder()
    AnimatedContent(managing, transitionSpec = {
        if (!motion) EnterTransition.None togetherWith ExitTransition.None
        else {
            val direction = if (targetState != rtl) 1 else -1
            (slideInHorizontally(tween(260)) { direction * it / 5 } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(tween(220)) { -direction * it / 6 } + fadeOut(tween(150)))
        }
    }, label = "settingsAccounts") { showAccounts ->
        if (showAccounts) {
            AccountSyncScreen(
                accounts = accounts.toList(), notices = notices, onBack = ::leaveAccounts,
                onReview = ::openRequests, openId = openId, onExpand = { openId = it },
                onSyncAll = ::syncAll, onAdd = { adding = true }, onRun = ::runTarget,
                onConfigure = { configuring = it.id },
                onSignIn = { owner -> updateAccount(owner.id) { it.copy(needsLogin = false) } },
                onRemove = { removing = it.id },
            )
        } else saved.SaveableStateProvider("settings") {
            val entry = syncDockEntry()
            SettingsDesignPreviewScreen(
                options = SettingsPreviewOptions(plusActivated = true, reduceMotion = !motion),
                callbacks = SettingsPreviewCallbacks(onOpenSetting = { if (it == entry.id) managing = true }),
                extraEntry = entry,
            ) { searching, progress, bottom, search ->
                SyncDock(accounts.toList(), notices, searching, progress, bottom, search,
                    onManage = { accountId ->
                        openId = accountId
                        managing = true
                        adding = accounts.isEmpty()
                    }, onReview = ::openRequests, onSyncAll = ::syncAll)
            }
        }
    }
    if (adding) {
        AddAccountSheet(onClose = { adding = false }) { provider ->
            serial++
            val id = "added$serial"
            val identity = if (provider == Provider.WEBDAV) "nas$serial.example.com" else "studio$serial@example.com"
            // Bitwarden exposes the signed-in user's existing vault. Cloud storage starts unconfigured.
            val existing = if (provider == Provider.BITWARDEN) {
                listOf(SyncTarget("personal$id", resources.getString(R.string.preview_personal), TargetKind.BITWARDEN))
            } else emptyList()
            accounts.add(SyncAccount(id, provider, identity, existing))
            adding = false
            openId = id
        }
    }
    accounts.firstOrNull { it.id == configuring }?.let { owner ->
        ConfigureAccountSheet(owner, onClose = { configuring = null }) { kind, name ->
            updateAccount(owner.id) { current ->
                val target = SyncTarget("target${++serial}", name, kind)
                current.copy(targets = current.targets + target)
            }
            configuring = null
        }
    }
    accounts.firstOrNull { it.id == removing }?.let { owner ->
        RemoveAccountDialog(owner, onDismiss = { removing = null }) {
            if (!owner.busy && accounts.remove(owner)) {
                if (owner.id == approvalOwner.id) approval = approval.copy(requests = emptyList())
                openId = null
            }
            removing = null
        }
    }
    BitwardenLoginApprovalBottomSheet(
        visible = review == ApprovalService.BITWARDEN, sessionKey = session, state = approval, step = step,
        onStepChange = { step = it }, onDismiss = { review = null },
        onRefresh = {
            approval = approval.copy(busy = true)
            scope.launch {
                delay(450)
                approval = approval.copy(busy = false, requests = approval.requests.filter { it.expiresAtMs > System.currentTimeMillis() })
            }
        },
        onRespond = { request, approve ->
            val now = System.currentTimeMillis()
            if (request in approval.requests && now < request.expiresAtMs && !approval.busy) {
                approval = approval.copy(requests = approval.requests - request)
                step = ApprovalSheetStep.Outcome(ApprovalOutcomeUi(
                    service = ApprovalService.BITWARDEN, approved = approve,
                    title = resources.getString(if (approve) R.string.preview_approved else R.string.preview_denied),
                    subtitle = resources.getString(R.string.preview_bw_simulated),
                    accountLabel = approval.account.email, detailSummary = request.device,
                    timestampLabel = formatShortClock(now),
                ))
            }
        },
    )
    var tab by remember(session) { mutableStateOf(SteamListTab.PENDING) }
    var qr by remember(session) { mutableStateOf("") }
    val approved = stringResource(R.string.sync_steam_approved)
    val denied = stringResource(R.string.sync_steam_denied)
    val simulated = stringResource(R.string.sync_steam_simulated)
    val qrLabel = stringResource(R.string.sync_steam_qr)
    fun finishSteam(approve: Boolean, detail: String) {
        step = ApprovalSheetStep.Outcome(ApprovalOutcomeUi(
            service = ApprovalService.STEAM, approved = approve, title = if (approve) approved else denied,
            subtitle = simulated, accountLabel = steam.account.accountName, detailSummary = detail,
            timestampLabel = formatShortClock(System.currentTimeMillis()),
        ))
    }
    SteamLoginApprovalBottomSheet(
        visible = review == ApprovalService.STEAM, sessionKey = session, state = steam, step = step,
        activeTab = tab, qrInput = qr, onSelectTab = { tab = it }, onQrInputChange = { qr = it },
        onFillSampleQr = { qr = ApprovalDesignFixtures.SAMPLE_STEAM_QR_URL },
        onDismiss = { review = null; qr = "" }, onStepChange = { step = it },
        onRefresh = {
            steam = steam.copy(busy = true)
            scope.launch { delay(450); steam = steam.copy(busy = false) }
        },
        onRespondPending = { login, approve ->
            if (login in steam.pendingLogins && !steam.busy && steam.account.canApproveLogins) {
                steam = steam.copy(pendingLogins = steam.pendingLogins - login)
                finishSteam(approve, login.deviceName)
            }
        },
        onRespondQr = { _, approve -> qr = ""; finishSteam(approve, qrLabel) },
    )
}
