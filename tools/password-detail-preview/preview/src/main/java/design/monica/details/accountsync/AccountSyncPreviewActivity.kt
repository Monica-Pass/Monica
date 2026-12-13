package design.monica.details.accountsync

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import design.monica.details.approvaldesign.*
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
        setContent {
            val density = LocalDensity.current
            val scale = intent.getFloatExtra("fontScale", density.fontScale).takeIf { it.isFinite() } ?: density.fontScale
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.coerceIn(0.8f, 2.2f))) {
                ApprovalDesignTheme(darkTheme = dark, motionEnabled = motion) {
                    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                        AccountSyncPreview(intent.getStringExtra("scenario"), onBack = { finish() })
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSyncPreview(scenario: String?, onBack: () -> Unit) {
    val accounts = remember {
        val initial = when (scenario) {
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
            requests = when (scenario) {
                "empty", "current" -> emptyList()
                "multiple" -> fixture.requests
                else -> fixture.requests.take(1)
            },
        ))
    }
    var review by remember { mutableStateOf(false) }
    var session by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf<ApprovalSheetStep>(ApprovalSheetStep.ListStep) }
    LaunchedEffect(approval.requests) {
        val expiry = approval.requests.minOfOrNull { it.expiresAtMs } ?: return@LaunchedEffect
        delay((expiry - System.currentTimeMillis()).coerceAtLeast(1L))
        approval = approval.copy(requests = approval.requests.filter { it.expiresAtMs > System.currentTimeMillis() })
    }
    val notice = approval.requests.firstOrNull()?.let {
        LoginNotice(approval.account.email, it.device, approval.requests.size)
    }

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
            replace(running, running.copy(phase = SyncPhase.CURRENT, lastSuccess = "刚刚"))
        }
    }

    fun openRequests() {
        val active = approval.requests.filter { it.expiresAtMs > System.currentTimeMillis() }
        step = active.singleOrNull()?.let { ApprovalSheetStep.BitwardenReview(it.id) } ?: ApprovalSheetStep.ListStep
        session++
        review = true
    }

    AccountSyncScreen(
        accounts = accounts.toList(), request = notice, onBack = onBack,
        onReview = ::openRequests,
        openId = openId, onExpand = { openId = it },
        onSyncAll = {
            accounts.toList().filterNot { it.needsLogin }.forEach { owner ->
                owner.vaults.filter { it.canRun }.forEach { runTarget(owner, it) }
            }
        },
        onAdd = { adding = true }, onRun = ::runTarget,
        onConfigure = { configuring = it.id },
        onSignIn = { owner -> updateAccount(owner.id) { it.copy(needsLogin = false) } },
        onRemove = { removing = it.id },
    )
    if (adding) {
        AddAccountSheet(onClose = { adding = false }) { provider ->
            serial++
            val id = "added$serial"
            val identity = if (provider == Provider.WEBDAV) "nas$serial.example.com" else "studio$serial@example.com"
            // Bitwarden exposes the signed-in user's existing vault. Cloud storage starts unconfigured.
            val existing = if (provider == Provider.BITWARDEN) {
                listOf(SyncTarget("personal$id", "个人保险库", TargetKind.BITWARDEN))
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
        visible = review, sessionKey = session, state = approval, step = step,
        onStepChange = { step = it }, onDismiss = { review = false },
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
                    title = if (approve) "已批准登录" else "已拒绝登录",
                    subtitle = "仅模拟此操作，未向 Bitwarden 发送请求。",
                    accountLabel = approval.account.email, detailSummary = request.device,
                    timestampLabel = formatShortClock(now),
                ))
            }
        },
    )
}
