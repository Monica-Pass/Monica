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
            "current" -> demoAccounts.map { it.copy(phase = SyncPhase.CURRENT, issue = null) }
            "blocked" -> demoAccounts.map {
                when (it.id) {
                    "one" -> it.copy(phase = SyncPhase.SIGN_IN, issue = "需要重新登录")
                    "drive" -> it.copy(phase = SyncPhase.LOCKED, issue = "请先解锁密码库")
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
    var approval by remember {
        val fixture = ApprovalDesignFixtures.bitwardenStateFor(ApprovalScenario.LIST, System.currentTimeMillis())
        mutableStateOf(fixture.copy(
            account = fixture.account.copy(email = demoAccounts.first().identity),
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

    fun runTarget(target: SyncAccount) {
        val index = accounts.indexOfFirst { it.id == target.id && it.canRun }
        if (index < 0) return
        val running = accounts[index].copy(phase = SyncPhase.RUNNING, issue = null)
        accounts[index] = running
        scope.launch {
            delay(2300L + index * 350L)
            val position = accounts.indexOf(running)
            if (position >= 0) accounts[position] = running.copy(phase = SyncPhase.CURRENT, lastSuccess = "刚刚")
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
        onSyncAll = { accounts.filter { !it.backup && it.canRun }.forEach(::runTarget) },
        onAdd = { adding = true },
        onRun = { selected ->
            if (selected.canRun) runTarget(selected)
            else if (selected.phase == SyncPhase.LOCKED || selected.phase == SyncPhase.SIGN_IN) {
                val index = accounts.indexOf(selected)
                if (index >= 0) accounts[index] = selected.copy(phase = SyncPhase.PENDING, issue = null)
            }
        },
        onRemove = { selected ->
            if (accounts.remove(selected) && selected.id == "bw") approval = approval.copy(requests = emptyList())
        },
    )
    if (adding) {
        AddAccountSheet(onClose = { adding = false }) { provider ->
            serial++
            val template = demoAccounts.first { it.provider == provider }
            accounts.add(template.copy(
                id = "added$serial", identity = if (provider == Provider.WEBDAV) "nas$serial.example.com" else "studio$serial@example.com",
                phase = SyncPhase.PENDING, lastSuccess = null, issue = null,
            ))
            adding = false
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
