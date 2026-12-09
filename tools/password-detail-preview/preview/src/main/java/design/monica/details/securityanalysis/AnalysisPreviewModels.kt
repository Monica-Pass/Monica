package design.monica.details.securityanalysis

internal enum class AnalysisIssue(val key: String) {
    COMPROMISED("compromised"),
    DUPLICATE_PASSWORDS("duplicate_passwords"),
    NO_2FA("no_2fa"),
    INACTIVE_PASSKEY("inactive_passkey"),
    DUPLICATE_URLS("duplicate_urls"),
}

internal data class AnalysisStrength(
    val weak: Int = 0,
    val medium: Int = 0,
    val strong: Int = 0,
    val veryStrong: Int = 0,
) {
    val total: Int get() = weak + medium + strong + veryStrong
}

internal data class AnalysisScopeOption(val key: String, val label: String, val itemCount: Int)

internal data class AnalysisIssueRow(val kind: AnalysisIssue, val count: Int, val groupCount: Int? = null)

internal data class AnalysisPreviewState(
    val scopeKey: String,
    val scopes: List<AnalysisScopeOption>,
    val score: Int?,
    val affectedCount: Int,
    val strength: AnalysisStrength,
    val issues: List<AnalysisIssueRow>,
    val autoAnalysis: Boolean = true,
    val isAnalyzing: Boolean = false,
    val progress: Int = 0,
    val error: String? = null,
)
