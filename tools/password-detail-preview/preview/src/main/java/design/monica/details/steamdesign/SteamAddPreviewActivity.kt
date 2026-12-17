package design.monica.details.steamdesign

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import design.monica.details.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import design.monica.details.approvaldesign.ApprovalDesignTheme
import java.util.Locale

class SteamAddPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val configuration = Configuration(resources.configuration).apply {
            intent.getStringExtra("lang")?.let { setLocale(Locale.forLanguageTag(it)) }
        }
        val localized = createConfigurationContext(configuration).resources
        val dark = intent.getBooleanExtra(
            "dark",
            configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )
        val reduced = intent.getBooleanExtra("reduceMotion", false)
        val showDialog = intent.getBooleanExtra("open", true)
        val initialStep = intent.getStringExtra("step")?.takeIf {
            it in setOf("login", "qr", "risk", "secret", "transfer")
        }
        val motion = !reduced && Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
        val fontScale = intent.getFloatExtra("fontScale", configuration.fontScale)
            .takeIf { it.isFinite() }?.coerceIn(0.8f, 2.2f) ?: configuration.fontScale
        val rtl = configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(0, 0) { dark })
        window.decorView.layoutDirection = configuration.layoutDirection
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalResources provides localized,
                LocalConfiguration provides configuration,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                ApprovalDesignTheme(darkTheme = dark, motionEnabled = motion) {
                    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                        SteamAddPreview(showDialog, motion, initialStep)
                    }
                }
            }
        }
    }
}

/** An isolated picker preview. Choosing a method only displays its label. */
@Composable
private fun SteamAddPreview(initiallyOpen: Boolean, motion: Boolean, initialStep: String?) {
    var open by remember { mutableStateOf(initiallyOpen && initialStep == null) }
    var step by remember { mutableStateOf(initialStep) }
    var selected by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.steam_add_service), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.delete_design_demo), color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Rounded.SportsEsports, null, Modifier.size(64.dp), tint = colors.primary)
        val label = when (selected) {
            "mafile" -> R.string.steam_add_mafile
            "secret" -> R.string.steam_add_secret
            "login" -> R.string.steam_add_login
            "qr" -> R.string.steam_add_qr
            else -> null
        }
        if (label != null) {
            Text(stringResource(label), Modifier.padding(top = 12.dp).testTag("picked_$selected"),
                style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { open = true }, modifier = Modifier.testTag("steam_open")) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.steam_add_open))
        }
        Spacer(Modifier.weight(1f))
    }
    if (open) {
        SteamAddAccountDialog(
            motionEnabled = motion,
            onChoose = {
                selected = it
                open = false
                if (it != "mafile") step = it
            },
            onDismiss = { open = false },
        )
    }
    step?.let { start -> SteamStepsDialog(start, motion) { step = null } }
}
