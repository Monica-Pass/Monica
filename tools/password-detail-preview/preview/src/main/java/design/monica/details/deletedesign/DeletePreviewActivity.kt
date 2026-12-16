package design.monica.details.deletedesign

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalDesignTheme
import kotlinx.coroutines.delay

/** Standalone fixtures. The preview keeps only the input length and never contacts a vault. */
class DeletePreviewActivity : ComponentActivity() {
    private var selection by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selection = intent.getStringExtra("scenario") ?: "password"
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
                        DeletePreview(selection, motion) { selection = it }
                    }
                }
            }
        }
    }

    override fun onPause() {
        selection = null
        super.onPause()
    }
}

internal enum class Sample(val id: String, val title: Int, val target: Int, val icon: ImageVector) {
    Password("password", R.string.delete_design_password, R.string.delete_design_sample_password, Icons.Rounded.Key),
    Totp("totp", R.string.delete_design_totp, R.string.delete_design_sample_totp, Icons.Rounded.Shield),
    Note("note", R.string.delete_design_note, R.string.delete_design_note_name, Icons.Rounded.Description),
    LongNote("long", R.string.delete_design_note, R.string.delete_design_long_name, Icons.Rounded.Description),
    Batch("batch", R.string.delete_design_batch, R.string.delete_design_batch_target, Icons.Rounded.Checklist),
}

@Composable
private fun DeletePreview(selection: String?, motion: Boolean, select: (String?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.surface) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.delete_design_vault), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.delete_design_demo), color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(20.dp))
            Sample.entries.forEach { sample ->
                Surface(
                    onClick = { select(sample.id) },
                    modifier = Modifier.fillMaxWidth().testTag("sample_${sample.id}"),
                    color = colors.surfaceContainer, shape = RoundedCornerShape(20.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(sample.icon, null, tint = colors.primary)
                        Text(stringResource(sample.target), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Rounded.Delete, stringResource(sample.title), tint = colors.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
    Sample.entries.find { it.id == selection }?.let { sample ->
        SampleDeleteDialog(sample, motion) { select(null) }
    }
}

@Composable
internal fun SampleDeleteDialog(sample: Sample, motion: Boolean, onClosed: () -> Unit) {
    key(sample) {
        var length by remember { mutableIntStateOf(0) }
        var failed by remember { mutableStateOf(false) }
        var pending by remember { mutableStateOf(false) }
        var closing by remember { mutableStateOf(false) }
        val verify = sample != Sample.Note
        // Exercise the failure state on the first password attempt. All other outcomes just close.
        var retried by remember { mutableStateOf(false) }
        var biometric by remember { mutableStateOf(false) }
        LaunchedEffect(pending) {
            if (!pending) return@LaunchedEffect
            delay(700)
            if (verify && !biometric && !retried) {
                retried = true
                failed = true
                pending = false
            } else closing = true
        }
        VerificationDialog(
            action = VerificationAction(
                Icons.Rounded.WarningAmber, Icons.Rounded.DeleteOutline,
                stringResource(R.string.delete_design_confirm), destructive = true,
            ),
            title = stringResource(sample.title), target = stringResource(sample.target),
            message = if (sample == Sample.Batch) stringResource(R.string.delete_design_batch_details) else null,
            requirePassword = verify, password = "•".repeat(length),
            error = if (failed) stringResource(R.string.delete_design_error) else null,
            busy = pending, biometricAvailable = verify && sample != Sample.Totp, motionEnabled = motion,
            closing = closing, onClosed = onClosed,
            onPasswordChange = { length = it.length.coerceAtMost(128); failed = false },
            onBiometric = { biometric = true; length = 0; failed = false; pending = true },
            onDismiss = { closing = true },
            onConfirm = {
                if (!pending && (!verify || length > 0)) {
                    length = 0
                    pending = true
                }
            },
        )
    }
}
