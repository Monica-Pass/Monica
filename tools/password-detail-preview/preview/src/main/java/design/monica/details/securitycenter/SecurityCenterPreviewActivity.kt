package design.monica.details.securitycenter

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalDesignTheme
import java.util.Locale
import kotlinx.coroutines.delay

internal data class StrengthBand(val label: String, val count: Int)
internal data class CenterIssue(val key: String, val label: String, val count: Int, val icon: ImageVector)
internal data class CenterState(
    val title: String, val back: String, val scope: String, val score: Int?, val scoreLabel: String,
    val scan: String, val scanning: Boolean, val motion: Boolean, val strengthTitle: String,
    val strengths: List<StrengthBand>, val reviewTitle: String, val issues: List<CenterIssue>,
    val autoLabel: String, val auto: Boolean,
)

class SecurityCenterPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = Configuration(resources.configuration).apply {
            intent.getStringExtra("lang")?.let { setLocale(Locale.forLanguageTag(it)) }
            fontScale = intent.getFloatExtra("fontScale", fontScale).coerceIn(0.8f, 2.2f)
        }
        val localized = createConfigurationContext(config).resources
        val dark = intent.getBooleanExtra("dark", config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
        val motion = !intent.getBooleanExtra("reduceMotion", false) &&
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(0, 0) { dark })
        window.decorView.layoutDirection = config.layoutDirection
        setContent {
            CompositionLocalProvider(
                LocalResources provides localized,
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (config.layoutDirection == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(LocalDensity.current.density, config.fontScale),
            ) {
                ApprovalDesignTheme(darkTheme = dark, motionEnabled = motion) {
                    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                        CenterPreview(motion, ::finish)
                    }
                }
            }
        }
    }
}

private data class SampleScope(val label: String, val score: Int, val bands: List<Int>, val counts: List<Int>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CenterPreview(motion: Boolean, exit: () -> Unit) {
    val scopes = listOf(
        SampleScope(stringResource(R.string.sc_all), 86, listOf(6, 24, 63, 35), listOf(2, 0, 8, 14, 12, 3)),
        SampleScope(stringResource(R.string.sc_local), 82, listOf(4, 12, 31, 23), listOf(1, 0, 6, 8, 7, 1)),
        SampleScope("KeePass", 90, listOf(2, 8, 21, 7), listOf(1, 0, 2, 5, 4, 2)),
        SampleScope("Bitwarden", 96, listOf(0, 4, 11, 5), listOf(0, 0, 0, 1, 1, 0)),
    )
    var scopeIndex by rememberSaveable { mutableIntStateOf(0) }
    var chooseScope by remember { mutableStateOf(false) }
    var auto by rememberSaveable { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = scopes[scopeIndex]
    val issues = listOf(
        CenterIssue("sites", stringResource(R.string.sc_sites), scope.counts[0], Icons.Rounded.LinkOff),
        CenterIssue("leaks", stringResource(R.string.sc_leaks), scope.counts[1], Icons.Rounded.GppBad),
        CenterIssue("reuse", stringResource(R.string.sc_reuse), scope.counts[2], Icons.Rounded.ContentCopy),
        CenterIssue("twofactor", stringResource(R.string.sc_twofactor), scope.counts[3], Icons.Rounded.PhonelinkLock),
        CenterIssue("passkeys", stringResource(R.string.sc_passkeys), scope.counts[4], Icons.Rounded.Key),
        CenterIssue("urls", stringResource(R.string.sc_urls), scope.counts[5], Icons.Rounded.Link),
    )
    val state = CenterState(
        stringResource(R.string.sc_title), stringResource(R.string.sc_back), scope.label, scope.score,
        stringResource(R.string.sc_score), stringResource(if (scanning) R.string.sc_running else R.string.sc_scan),
        scanning, motion, stringResource(R.string.sc_strength),
        stringArrayResource(R.array.sc_bands).mapIndexed { index, label -> StrengthBand(label, scope.bands[index]) },
        stringResource(R.string.sc_review), issues, stringResource(R.string.sc_auto), auto,
    )
    LaunchedEffect(scanning) {
        if (scanning) {
            delay(1800)
            scanning = false
        }
    }
    BackHandler(detail != null) { detail = null }
    val holder = rememberSaveableStateHolder()
    AnimatedContent(detail, transitionSpec = {
        val direction = if (targetState != null) AnimatedContentTransitionScope.SlideDirection.Start
            else AnimatedContentTransitionScope.SlideDirection.End
        if (motion) slideIntoContainer(direction, tween(320)) togetherWith slideOutOfContainer(direction, tween(320))
        else EnterTransition.None togetherWith ExitTransition.None
    }, label = "securityPages") { page ->
        holder.SaveableStateProvider(if (page == null) "home" else "$scopeIndex/$page") {
            if (page == null) {
                SecurityCenterScreen(state, exit, { scanning = true }, { chooseScope = true }, { auto = it }, { detail = it.key })
            } else {
                ReviewPage(issues.first { it.key == page }, scopeIndex, motion) { detail = null }
            }
        }
    }
    if (chooseScope) {
        ModalBottomSheet(onDismissRequest = { chooseScope = false }) {
            Column(Modifier.semantics { testTagsAsResourceId = true }.padding(start = 16.dp, end = 16.dp, bottom = 18.dp)) {
                scopes.forEachIndexed { index, sample ->
                    val selected = index == scopeIndex
                    Surface(onClick = {
                        scanning = false
                        scopeIndex = index
                        chooseScope = false
                    }, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().testTag("scope_$index"),
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent) {
                        Row(Modifier.padding(16.dp)) {
                            Text(sample.label, Modifier.weight(1f))
                            if (selected) Icon(Icons.Rounded.Check, null)
                        }
                    }
                }
            }
        }
    }
}
