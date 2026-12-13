package design.monica.details.approvaldesign

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ApprovalService(val wireKey: String, val labelZh: String) {
    BITWARDEN("bitwarden", "Bitwarden"),
    STEAM("steam", "Steam");

    companion object {
        fun fromWireKey(raw: String?): ApprovalService = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "steam" -> STEAM
            else -> BITWARDEN
        }
    }
}

enum class ApprovalScenario {
    LIST, REVIEW, EXPIRED, EMPTY, ERROR, UNAVAILABLE, QR;

    companion object {
        fun fromWireKey(raw: String?): ApprovalScenario = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "review" -> REVIEW
            "expired" -> EXPIRED
            "empty" -> EMPTY
            "error" -> ERROR
            "unavailable" -> UNAVAILABLE
            "qr" -> QR
            else -> LIST
        }
    }
}

enum class SteamListTab {
    PENDING,
    QR,
}

enum class SteamUnavailableReason(val titleZh: String, val messageZh: String) {
    MISSING_SESSION(
        titleZh = "缺少登录批准会话",
        messageZh = "当前账号缺少有效的 Steam 登录会话，暂时无法刷新请求、批准登录或确认二维码。请在账号详情页重新绑定后再试。",
    ),
    MISSING_STEAM_ID(
        titleZh = "仅支持验证码",
        messageZh = "缺少 SteamID，当前验证器仅可生成动态验证码，无法用于登录批准。",
    ),
    MISSING_SHARED_SECRET(
        titleZh = "缺少共享密钥",
        messageZh = "缺少 shared_secret，无法签名登录批准请求，请导入完整 Steam 验证器后再试。",
    ),
}

@Immutable
data class BitwardenApprovalAccount(
    val email: String,
    val serverHost: String,
)

@Immutable
data class BitwardenLoginRequestUi(
    val id: String,
    val device: String,
    val ip: String,
    val phrase: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
)

@Immutable
data class BitwardenApprovalUiState(
    val account: BitwardenApprovalAccount,
    val requests: List<BitwardenLoginRequestUi>,
    val busy: Boolean = false,
    val error: String? = null,
    val unavailableMessage: String? = null,
)

@Immutable
data class SteamApprovalAccount(
    val accountName: String,
    val displayName: String,
    val steamId: String,
    val canApproveLogins: Boolean = true,
    val unavailableReason: SteamUnavailableReason? = null,
)

@Immutable
data class SteamPendingLoginUi(
    val id: String,
    val deviceName: String,
    val location: String,
    val ip: String,
    val detectedAtMs: Long,
    val clientId: Long,
)

@Immutable
data class SteamApprovalUiState(
    val account: SteamApprovalAccount,
    val pendingLogins: List<SteamPendingLoginUi>,
    val busy: Boolean = false,
    val error: String? = null,
    val expiredNotice: String? = null,
)

@Immutable
data class ApprovalOutcomeUi(
    val service: ApprovalService,
    val approved: Boolean,
    val title: String,
    val subtitle: String,
    val accountLabel: String,
    val detailSummary: String,
    val timestampLabel: String,
)

sealed interface ApprovalSheetStep {
    data object ListStep : ApprovalSheetStep
    data class BitwardenReview(val requestId: String) : ApprovalSheetStep
    data class SteamReview(val loginId: String) : ApprovalSheetStep
    data class SteamQrConfirm(val rawQrUrl: String, val approve: Boolean) : ApprovalSheetStep
    data class Outcome(val outcome: ApprovalOutcomeUi) : ApprovalSheetStep
}

object ApprovalTestTags {
    const val HOST_ROOT = "approval_host_root"
    const val HOST_OPEN_SHEET = "approval_host_open_sheet"

    const val SHEET = "approval_sheet"
    const val SHEET_SCROLL = "approval_sheet_scroll"
    const val SHEET_TITLE = "approval_sheet_title"
    const val SHEET_BACK = "approval_sheet_back"
    const val SHEET_REFRESH = "approval_sheet_refresh"
    const val SHEET_CLOSE = "approval_sheet_close"
    const val SHEET_SCRIM = "approval_sheet_scrim"

    const val BW_ACCOUNT_CARD = "approval_bw_account"
    const val BW_ERROR_CARD = "approval_bw_error"
    const val BW_EXPIRED_BANNER = "approval_bw_expired_banner"
    const val BW_EMPTY_STATE = "approval_bw_empty"
    const val BW_PHRASE_STAGE = "approval_bw_phrase_stage"
    const val BW_PHRASE_TEXT = "approval_bw_phrase_text"
    const val BW_MATCH_CHECKBOX = "approval_bw_match_checkbox"
    const val BW_APPROVE = "approval_bw_approve"
    const val BW_DENY = "approval_bw_deny"
    const val BW_RETRY = "approval_bw_retry"
    fun bwRequestRow(id: String) = "approval_bw_request_$id"

    const val STEAM_ACCOUNT_CARD = "approval_steam_account"
    const val STEAM_TAB_PENDING = "approval_steam_tab_pending"
    const val STEAM_TAB_QR = "approval_steam_tab_qr"
    const val STEAM_ERROR_CARD = "approval_steam_error"
    const val STEAM_UNAVAILABLE_CARD = "approval_steam_unavailable"
    const val STEAM_EMPTY_STATE = "approval_steam_empty"
    const val STEAM_QR_INPUT = "approval_steam_qr_input"
    const val STEAM_QR_SAMPLE = "approval_steam_qr_sample"
    const val STEAM_QR_APPROVE_ENTRY = "approval_steam_qr_approve_entry"
    const val STEAM_QR_REJECT_ENTRY = "approval_steam_qr_reject_entry"
    const val STEAM_QR_CONFIRM_SUBMIT = "approval_steam_qr_confirm_submit"
    const val STEAM_QR_CONFIRM_CANCEL = "approval_steam_qr_confirm_cancel"
    const val STEAM_APPROVE = "approval_steam_approve"
    const val STEAM_DENY = "approval_steam_deny"
    const val STEAM_RETRY = "approval_steam_retry"
    fun steamRequestRow(id: String) = "approval_steam_request_$id"

    const val OUTCOME_STAGE = "approval_outcome_stage"
    const val OUTCOME_BACK_TO_LIST = "approval_outcome_back_to_list"
    const val OUTCOME_DONE = "approval_outcome_done"
}

internal object ApprovalDesignFixtures {
    const val BITWARDEN_LIFETIME_MS = 15 * 60_000L
    const val BITWARDEN_URGENT_MS = 2 * 60_000L

    val bitwardenAccount = BitwardenApprovalAccount(
        email = "monica.preview@example.invalid",
        serverHost = "vault.bitwarden.com",
    )

    val steamReadyAccount = SteamApprovalAccount(
        accountName = "monica_guard_demo",
        displayName = "Monica Demo",
        steamId = "76561198000012345",
        canApproveLogins = true,
        unavailableReason = null,
    )

    val steamUnavailableAccount = SteamApprovalAccount(
        accountName = "monica_code_only",
        displayName = "Monica 仅验证码",
        steamId = "76561198000067890",
        canApproveLogins = false,
        unavailableReason = SteamUnavailableReason.MISSING_SESSION,
    )

    const val SAMPLE_STEAM_QR_URL = "https://s.team/q/1/8294017536120948271"

    fun bitwardenStateFor(scenario: ApprovalScenario, nowMs: Long): BitwardenApprovalUiState {
        val activeRequests = listOf(
            BitwardenLoginRequestUi(
                id = "bw-req-1",
                device = "Chrome · Windows 11",
                ip = "198.51.100.24",
                phrase = "grove-halves-nappy-caddy-bobble",
                createdAtMs = nowMs - 15_000L,
                expiresAtMs = nowMs + 14 * 60_000L + 45_000L,
            ),
            BitwardenLoginRequestUi(
                id = "bw-req-2",
                device = "Bitwarden Desktop · macOS",
                ip = "203.0.113.88",
                phrase = "cedar-lantern-vivid-harbor-quartz",
                createdAtMs = nowMs - 13 * 60_000L - 25_000L,
                expiresAtMs = nowMs + 1 * 60_000L + 35_000L,
            ),
        )
        val expiredRequests = listOf(
            BitwardenLoginRequestUi(
                id = "bw-req-expired",
                device = "Firefox · Linux Desktop",
                ip = "192.0.2.42",
                phrase = "amber-compass-drift-velvet-spire",
                createdAtMs = nowMs - 16 * 60_000L,
                expiresAtMs = nowMs - 60_000L,
            ),
        )

        return when (scenario) {
            ApprovalScenario.LIST,
            ApprovalScenario.REVIEW,
            ApprovalScenario.QR,
            -> BitwardenApprovalUiState(
                account = bitwardenAccount,
                requests = activeRequests,
            )

            ApprovalScenario.EXPIRED -> BitwardenApprovalUiState(
                account = bitwardenAccount,
                requests = expiredRequests,
            )

            ApprovalScenario.EMPTY -> BitwardenApprovalUiState(
                account = bitwardenAccount,
                requests = emptyList(),
            )

            ApprovalScenario.ERROR -> BitwardenApprovalUiState(
                account = bitwardenAccount,
                requests = activeRequests.take(1),
                error = "无法连接服务器获取最新登录请求（模拟网络超时），请检查网络后重试。",
            )

            ApprovalScenario.UNAVAILABLE -> BitwardenApprovalUiState(
                account = bitwardenAccount,
                requests = emptyList(),
                unavailableMessage = "当前 Bitwarden 账号会话未就绪，请先解锁并重新验证账号后再处理设备登录请求。",
            )
        }
    }

    fun steamStateFor(scenario: ApprovalScenario, nowMs: Long): SteamApprovalUiState {
        val activeLogins = listOf(
            SteamPendingLoginUi(
                id = "steam-req-1",
                deviceName = "DESKTOP-STUDIO (Windows 11)",
                location = "中国 上海",
                ip = "198.51.100.71",
                detectedAtMs = nowMs - 40_000L,
                clientId = 948271630142L,
            ),
            SteamPendingLoginUi(
                id = "steam-req-2",
                deviceName = "Steam Deck · Gaming Mode",
                location = "中国 杭州",
                ip = "203.0.113.19",
                detectedAtMs = nowMs - 3 * 60_000L,
                clientId = 510948273615L,
            ),
        )

        return when (scenario) {
            ApprovalScenario.LIST,
            ApprovalScenario.REVIEW,
            ApprovalScenario.QR,
            -> SteamApprovalUiState(
                account = steamReadyAccount,
                pendingLogins = activeLogins,
            )

            ApprovalScenario.EXPIRED -> SteamApprovalUiState(
                account = steamReadyAccount,
                pendingLogins = emptyList(),
                expiredNotice = "上一条 Steam 登录请求已超时失效，请在目标设备重新发起登录并刷新列表。",
            )

            ApprovalScenario.EMPTY -> SteamApprovalUiState(
                account = steamReadyAccount,
                pendingLogins = emptyList(),
            )

            ApprovalScenario.ERROR -> SteamApprovalUiState(
                account = steamReadyAccount,
                pendingLogins = activeLogins.take(1),
                error = "Steam Guard 会话刷新失败（模拟错误），请稍后重试。",
            )

            ApprovalScenario.UNAVAILABLE -> SteamApprovalUiState(
                account = steamUnavailableAccount,
                pendingLogins = emptyList(),
            )
        }
    }

    fun initialStepFor(
        service: ApprovalService,
        scenario: ApprovalScenario,
        bwState: BitwardenApprovalUiState,
        steamState: SteamApprovalUiState,
    ): ApprovalSheetStep = when (service) {
        ApprovalService.BITWARDEN -> when (scenario) {
            ApprovalScenario.REVIEW,
            ApprovalScenario.EXPIRED,
            -> bwState.requests.firstOrNull()?.let { ApprovalSheetStep.BitwardenReview(it.id) }
                ?: ApprovalSheetStep.ListStep
            else -> ApprovalSheetStep.ListStep
        }

        ApprovalService.STEAM -> when (scenario) {
            ApprovalScenario.REVIEW -> steamState.pendingLogins.firstOrNull()
                ?.let { ApprovalSheetStep.SteamReview(it.id) }
                ?: ApprovalSheetStep.ListStep
            else -> ApprovalSheetStep.ListStep
        }
    }

    fun initialSteamTabFor(scenario: ApprovalScenario): SteamListTab =
        if (scenario == ApprovalScenario.QR) SteamListTab.QR else SteamListTab.PENDING
}

internal fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

internal fun formatShortClock(epochMs: Long): String {
    if (epochMs <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
}

internal fun formatMonthDayTime(epochMs: Long): String {
    if (epochMs <= 0L) return "--"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
}
