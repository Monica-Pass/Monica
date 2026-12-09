package design.monica.details.securityanalysis

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import java.util.Locale
import kotlinx.coroutines.delay

/** An isolated host for aggregate samples. It does not load any vault or run a password check. */
class SecurityAnalysisPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = intent.getBooleanExtra("dark", false)
        val rtl = intent.getBooleanExtra("rtl", false)
        val reduceMotion = intent.getBooleanExtra("reduceMotion", false) ||
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
        val densityDpi = intent.getIntExtra("densityDpi", 480).coerceIn(120, 960)
        val fontScale = intent.getFloatExtra("fontScale", 1f).let {
            if (it.isFinite()) it.coerceIn(0.6f, 2.2f) else 1f
        }
        val locale = if (intent.getStringExtra("language") == "en") Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
        val config = Configuration(resources.configuration).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
            this.densityDpi = densityDpi
            this.fontScale = fontScale
        }
        val localized = createConfigurationContext(config)
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val scenario = intent.getStringExtra("scenario").orEmpty()

        setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalConfiguration provides localized.resources.configuration,
                LocalDensity provides Density(densityDpi / 160f, fontScale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                AnalysisPreviewHost(dark, !reduceMotion, scenario, onClose = ::finish)
            }
        }
    }
}

@Composable
private fun AnalysisPreviewHost(
    dark: Boolean,
    motionEnabled: Boolean,
    scenario: String,
    onClose: () -> Unit,
) {
    var scopeKey by rememberSaveable { mutableStateOf("all") }
    var auto by rememberSaveable { mutableStateOf(true) }
    var openIssue by rememberSaveable { mutableStateOf<AnalysisIssue?>(null) }
    var request by rememberSaveable { mutableIntStateOf(if (scenario == "loading") 1 else 0) }
    var completed by rememberSaveable { mutableIntStateOf(0) }
    var progress by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(scenario) {
        if (scenario == "motion") {
            delay(2400L)
            scopeKey = "keepass"
        }
    }
    val working = completed < request
    LaunchedEffect(request, completed) {
        if (!working) return@LaunchedEffect
        for (step in listOf(12, 42, 76, 100)) {
            progress = step
            delay(if (scenario == "loading" && completed == 0) 1500L else 200L)
        }
        completed = request
    }
    val empty = scenario == "empty"
    val scopes = listOf(
        AnalysisScopeOption("all", stringResource(R.string.sec_preview_host_all), if (empty) 0 else 368),
        AnalysisScopeOption("local", stringResource(R.string.sec_preview_host_local), if (empty) 0 else 124),
        AnalysisScopeOption("keepass", stringResource(R.string.sec_preview_host_keepass), if (empty) 0 else 86),
        AnalysisScopeOption("bitwarden", stringResource(R.string.sec_preview_host_bitwarden), if (empty) 0 else 158),
    )
    val snapshot = if (empty) EmptySnapshot else Samples.getValue(scopeKey)
    val prior = snapshot.strength
    val moved = minOf(prior.medium, if (scopeKey == "all") 24 else 9)
    val distribution = if (completed == 0 || empty) prior else
        prior.copy(medium = prior.medium - moved, veryStrong = prior.veryStrong + moved)
    val state = AnalysisPreviewState(
        scopeKey = scopeKey,
        scopes = scopes,
        score = snapshot.score,
        affectedCount = snapshot.affectedCount,
        strength = distribution,
        issues = snapshot.issues,
        autoAnalysis = auto,
        isAnalyzing = working,
        progress = if (working) progress else 0,
        error = if (scenario == "error" && completed == 0 && !working) {
            stringResource(R.string.sec_preview_host_error)
        } else null,
    )
    val back = { if (openIssue == null) onClose() else openIssue = null }
    BackHandler(onBack = back)
    val holder = rememberSaveableStateHolder()
    val issue = openIssue
    if (issue == null) {
        holder.SaveableStateProvider("analysis-overview") {
            SecurityAnalysisDesign(
                state = state,
                darkTheme = dark,
                motionEnabled = motionEnabled,
                onBack = back,
                onRefresh = { if (!working) { progress = 0; request++ } },
                onScopeSelected = { selected -> if (scopes.any { it.key == selected }) scopeKey = selected },
                onAutoAnalysisChanged = { auto = it },
                onIssueSelected = { openIssue = it },
            )
        }
    } else {
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            PreviewIssueDetail(snapshot.issues.first { it.kind == issue }, back)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewIssueDetail(issue: AnalysisIssueRow, onBack: () -> Unit) {
    val title = stringResource(when (issue.kind) {
        AnalysisIssue.COMPROMISED -> R.string.sec_preview_host_compromised
        AnalysisIssue.DUPLICATE_PASSWORDS -> R.string.sec_preview_host_duplicate_passwords
        AnalysisIssue.NO_2FA -> R.string.sec_preview_host_no_2fa
        AnalysisIssue.INACTIVE_PASSKEY -> R.string.sec_preview_host_inactive_passkey
        AnalysisIssue.DUPLICATE_URLS -> R.string.sec_preview_host_duplicate_urls
    })
    Scaffold(
        modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }
            .testTag("analysis_detail_${issue.kind.key}"),
        topBar = {
            TopAppBar(title = { Text(title) }, navigationIcon = {
                FilledTonalIconButton(onClick = onBack, modifier = Modifier.testTag("analysis_detail_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.sec_preview_host_back))
                }
            })
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.sec_preview_host_affected, issue.count), style = MaterialTheme.typography.titleLarge)
                    issue.groupCount?.let { Text(stringResource(R.string.sec_preview_host_groups, it)) }
                }
            }
            Text(stringResource(R.string.sec_preview_host_detail_fixture), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class AnalysisSample(
    val score: Int?,
    val affectedCount: Int,
    val strength: AnalysisStrength,
    val issues: List<AnalysisIssueRow>,
)

private fun issueRows(
    compromised: Int = 0, reused: Int = 0, reuseGroups: Int = 0, missing2fa: Int = 0,
    passkeys: Int = 0, repeatedUrls: Int = 0, urlGroups: Int = 0,
): List<AnalysisIssueRow> = listOf(
    AnalysisIssueRow(AnalysisIssue.COMPROMISED, compromised),
    AnalysisIssueRow(AnalysisIssue.DUPLICATE_PASSWORDS, reused, reuseGroups),
    AnalysisIssueRow(AnalysisIssue.NO_2FA, missing2fa),
    AnalysisIssueRow(AnalysisIssue.INACTIVE_PASSKEY, passkeys),
    AnalysisIssueRow(AnalysisIssue.DUPLICATE_URLS, repeatedUrls, urlGroups),
)

private val EmptySnapshot = AnalysisSample(null, 0, AnalysisStrength(), issueRows())
private val Samples = mapOf(
    "all" to AnalysisSample(76, 89, AnalysisStrength(28, 102, 141, 97), issueRows(2, 60, 18, 44, 27, 31, 12)),
    "local" to AnalysisSample(72, 43, AnalysisStrength(12, 52, 46, 14), issueRows(1, 34, 9, 18, 5, 8, 3)),
    "keepass" to AnalysisSample(89, 17, AnalysisStrength(0, 12, 28, 46), issueRows(0, 8, 3, 7, 13, 5, 2)),
    "bitwarden" to AnalysisSample(82, 29, AnalysisStrength(16, 38, 67, 37), issueRows(1, 18, 6, 19, 9, 18, 7)),
)
