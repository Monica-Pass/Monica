package design.monica.details.approvaldesign

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Standalone preview Activity for the unified Material 3 Expressive Bitwarden & Steam
 * login approval bottom sheet design.
 *
 * Supported ADB intent extras (accepts typed or string values):
 * - `service`: `"bitwarden"` | `"steam"` (default `"bitwarden"`)
 * - `scenario`: `"list"` | `"review"` | `"expired"` | `"empty"` | `"error"` | `"unavailable"` | `"qr"`
 * - `dark`: Boolean (defaults to system night mode)
 * - `fontScale`: Float (defaults to system font scale, clamped `0.8f..2.2f`)
 * - `reduceMotion`: Boolean (default `false`, combined with system animator scale)
 * - `openSheet`: Boolean (default `true`)
 */
class ApprovalPreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val service = ApprovalService.fromWireKey(intent?.getStringExtra("service"))
        val initialScenario = ApprovalScenario.fromWireKey(intent?.getStringExtra("scenario"))
        val config = resources.configuration
        val nightMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = readBooleanExtra(intent, "dark", nightMode)
        val previewScale = readFloatExtra(intent, "fontScale", config.fontScale)
            .let { if (it.isFinite()) it.coerceIn(0.8f, 2.2f) else config.fontScale }
        val reduceMotion = readBooleanExtra(intent, "reduceMotion", false)
        val initialOpenSheet = readBooleanExtra(intent, "openSheet", true)
        val systemAnimationDisabled = isSystemAnimationDisabled()

        applyEdgeToEdgeBars(dark)

        setContent {
            var sheetVisible by remember { mutableStateOf(initialOpenSheet) }
            var sheetSessionId by remember { mutableIntStateOf(if (initialOpenSheet) 1 else 0) }

            val initialNow = remember { System.currentTimeMillis() }
            var bwState by remember {
                mutableStateOf(ApprovalDesignFixtures.bitwardenStateFor(initialScenario, initialNow))
            }
            var steamState by remember {
                mutableStateOf(ApprovalDesignFixtures.steamStateFor(initialScenario, initialNow))
            }
            var sheetStep by remember {
                mutableStateOf(
                    ApprovalDesignFixtures.initialStepFor(
                        service = service,
                        scenario = initialScenario,
                        bwState = bwState,
                        steamState = steamState,
                    ),
                )
            }
            var steamTab by remember {
                mutableStateOf(ApprovalDesignFixtures.initialSteamTabFor(initialScenario))
            }
            var steamQrInput by remember {
                mutableStateOf(
                    if (initialScenario == ApprovalScenario.QR) ApprovalDesignFixtures.SAMPLE_STEAM_QR_URL else "",
                )
            }
            val scope = rememberCoroutineScope()
            val motionEnabled = !reduceMotion && !systemAnimationDisabled

            val baseDensity = resources.displayMetrics.density
            val localizedContext = remember(dark, previewScale) {
                createConfigurationContext(
                    Configuration(resources.configuration).apply {
                        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                            if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                        this.fontScale = previewScale
                        setLocale(Locale.SIMPLIFIED_CHINESE)
                        setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
                        setLayoutDirection(Locale.SIMPLIFIED_CHINESE)
                    },
                )
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalResources provides localizedContext.resources,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalDensity provides Density(density = baseDensity, fontScale = previewScale),
            ) {
                ApprovalDesignTheme(
                    darkTheme = dark,
                    motionEnabled = motionEnabled,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { testTagsAsResourceId = true },
                    ) {
                        ApprovalAccountScreen(
                            service = service,
                            bwState = bwState,
                            steamState = steamState,
                            onBack = { finish() },
                            onOpenSheet = {
                                if (sheetSessionId > 0) {
                                    sheetStep = ApprovalSheetStep.ListStep
                                    steamTab = SteamListTab.PENDING
                                    steamQrInput = ""
                                }
                                sheetSessionId += 1
                                sheetVisible = true
                            },
                        )

                        when (service) {
                            ApprovalService.BITWARDEN -> {
                                BitwardenLoginApprovalBottomSheet(
                                    visible = sheetVisible,
                                    sessionKey = sheetSessionId,
                                    state = bwState,
                                    step = sheetStep,
                                    onStepChange = { sheetStep = it },
                                    onRefresh = {
                                        scope.launch {
                                            bwState = bwState.copy(busy = true, error = null)
                                            delay(if (motionEnabled) 450L else 120L)
                                            val refreshed = ApprovalDesignFixtures.bitwardenStateFor(
                                                scenario = ApprovalScenario.LIST,
                                                nowMs = System.currentTimeMillis(),
                                            )
                                            bwState = refreshed
                                            if (sheetStep is ApprovalSheetStep.BitwardenReview) {
                                                val currentId = (sheetStep as ApprovalSheetStep.BitwardenReview).requestId
                                                if (refreshed.requests.none { it.id == currentId }) {
                                                    sheetStep = ApprovalSheetStep.ListStep
                                                }
                                            }
                                        }
                                    },
                                    onRespond = { req, approve ->
                                        scope.launch {
                                            bwState = bwState.copy(busy = true, error = null)
                                            delay(if (motionEnabled) 320L else 80L)
                                            val now = System.currentTimeMillis()
                                            bwState = bwState.copy(
                                                busy = false,
                                                requests = bwState.requests.filterNot { it.id == req.id },
                                            )
                                            val outcome = ApprovalOutcomeUi(
                                                service = ApprovalService.BITWARDEN,
                                                approved = approve,
                                                title = if (approve) "已批准 Bitwarden 登录" else "已拒绝 Bitwarden 登录",
                                                subtitle = if (approve) {
                                                    "仅本地预览模拟，已核对指纹短语并模拟放行该设备登录。"
                                                } else {
                                                    "仅本地预览模拟，已模拟拒绝该设备的登录请求。"
                                                },
                                                accountLabel = "${bwState.account.email} · ${bwState.account.serverHost}",
                                                detailSummary = "${req.device} · IP ${req.ip}",
                                                timestampLabel = formatShortClock(now),
                                            )
                                            sheetStep = ApprovalSheetStep.Outcome(outcome)
                                        }
                                    },
                                    onDismiss = { sheetVisible = false },
                                )
                            }

                            ApprovalService.STEAM -> {
                                SteamLoginApprovalBottomSheet(
                                    visible = sheetVisible,
                                    sessionKey = sheetSessionId,
                                    state = steamState,
                                    step = sheetStep,
                                    activeTab = steamTab,
                                    qrInput = steamQrInput,
                                    onStepChange = { sheetStep = it },
                                    onSelectTab = { steamTab = it },
                                    onQrInputChange = { steamQrInput = it },
                                    onFillSampleQr = {
                                        steamQrInput = ApprovalDesignFixtures.SAMPLE_STEAM_QR_URL
                                    },
                                    onRefresh = {
                                        scope.launch {
                                            steamState = steamState.copy(busy = true, error = null)
                                            delay(if (motionEnabled) 450L else 120L)
                                            steamState = ApprovalDesignFixtures.steamStateFor(
                                                scenario = ApprovalScenario.LIST,
                                                nowMs = System.currentTimeMillis(),
                                            )
                                        }
                                    },
                                    onRespondPending = { login, approve ->
                                        scope.launch {
                                            steamState = steamState.copy(busy = true, error = null)
                                            delay(if (motionEnabled) 320L else 80L)
                                            val now = System.currentTimeMillis()
                                            steamState = steamState.copy(
                                                busy = false,
                                                pendingLogins = steamState.pendingLogins.filterNot { it.id == login.id },
                                            )
                                            val outcome = ApprovalOutcomeUi(
                                                service = ApprovalService.STEAM,
                                                approved = approve,
                                                title = if (approve) "已批准 Steam 登录" else "已拒绝 Steam 登录",
                                                subtitle = if (approve) {
                                                    "仅本地预览模拟，已模拟向 Steam Guard 发送批准响应。"
                                                } else {
                                                    "仅本地预览模拟，已模拟拒绝该设备的 Steam 登录。"
                                                },
                                                accountLabel = "${steamState.account.displayName} (${steamState.account.accountName})",
                                                detailSummary = "${login.deviceName} · ${login.location} · 客户端 ${login.clientId}",
                                                timestampLabel = formatMonthDayTime(now),
                                            )
                                            sheetStep = ApprovalSheetStep.Outcome(outcome)
                                        }
                                    },
                                    onRespondQr = { rawQr, approve ->
                                        scope.launch {
                                            steamState = steamState.copy(busy = true, error = null)
                                            delay(if (motionEnabled) 320L else 80L)
                                            val now = System.currentTimeMillis()
                                            steamState = steamState.copy(busy = false)
                                            steamQrInput = ""
                                            val outcome = ApprovalOutcomeUi(
                                                service = ApprovalService.STEAM,
                                                approved = approve,
                                                title = if (approve) "已批准 Steam 二维码登录" else "已拒绝 Steam 二维码登录",
                                                subtitle = if (approve) {
                                                    "仅本地预览模拟，已模拟确认该二维码链接的登录授权。"
                                                } else {
                                                    "仅本地预览模拟，已模拟拒绝该二维码链接。"
                                                },
                                                accountLabel = "${steamState.account.displayName} (${steamState.account.accountName})",
                                                detailSummary = rawQr,
                                                timestampLabel = formatMonthDayTime(now),
                                            )
                                            sheetStep = ApprovalSheetStep.Outcome(outcome)
                                        }
                                    },
                                    onDismiss = { sheetVisible = false },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyEdgeToEdgeBars(dark: Boolean) {
        val style = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    private fun isSystemAnimationDisabled(): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        return scale <= 0f
    }

    @Suppress("DEPRECATION")
    private fun readBooleanExtra(intent: Intent?, key: String, defaultValue: Boolean): Boolean {
        if (intent == null || !intent.hasExtra(key)) return defaultValue
        val extras = intent.extras ?: return defaultValue
        return when (val raw = extras.get(key)) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true) || raw == "1"
            is Number -> raw.toInt() != 0
            else -> defaultValue
        }
    }

    @Suppress("DEPRECATION")
    private fun readFloatExtra(intent: Intent?, key: String, defaultValue: Float): Float {
        if (intent == null || !intent.hasExtra(key)) return defaultValue
        val extras = intent.extras ?: return defaultValue
        return when (val raw = extras.get(key)) {
            is Float -> raw
            is Double -> raw.toFloat()
            is Int -> raw.toFloat()
            is String -> raw.trim().toFloatOrNull() ?: defaultValue
            else -> defaultValue
        }
    }
}
