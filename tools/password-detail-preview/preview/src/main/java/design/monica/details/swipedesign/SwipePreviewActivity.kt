package design.monica.details.swipedesign

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalDesignTheme
import design.monica.details.deletedesign.Sample
import design.monica.details.deletedesign.SampleDeleteDialog

/** Standalone fixtures. The preview keeps only the input length and never contacts a vault. */
class SwipePreviewActivity : ComponentActivity() {
    private var pending by mutableStateOf<Sample?>(null)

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
                        SwipePreview(motion) { sample ->
                            if (lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) pending = sample
                        }
                        pending?.let { SampleDeleteDialog(it, motion) { pending = null } }
                    }
                }
            }
        }
    }

    override fun onPause() {
        pending = null
        super.onPause()
    }
}

@Composable
private fun SwipePreview(motion: Boolean, request: (Sample) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val selectedIds = remember { mutableStateListOf<String>() }
    val groups = listOf(
        R.string.swipe_design_passwords to listOf(Sample.Password),
        R.string.swipe_design_totp to listOf(Sample.Totp),
        R.string.swipe_design_notes to listOf(Sample.Note, Sample.LongNote),
    )
    Surface(Modifier.fillMaxSize(), color = colors.surface) {
        LazyColumn(Modifier.safeDrawingPadding(), contentPadding = PaddingValues(14.dp, 12.dp)) {
            item {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.delete_design_vault), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.delete_design_demo), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
            }
            for ((heading, samples) in groups) {
                item {
                    Text(stringResource(heading), Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.titleSmall, color = colors.primary)
                }
                items(samples, key = { it.id }) { sample ->
                    val checked = sample.id in selectedIds
                    val shape = RoundedCornerShape(18.dp)
                    val background by animateColorAsState(
                        if (checked) colors.primaryContainer else colors.surfaceContainerHigh,
                        animationSpec = if (motion) tween(180) else snap(), label = "selection",
                    )
                    val toggle: () -> Unit = {
                        if (!selectedIds.remove(sample.id)) selectedIds.add(sample.id)
                    }
                    SwipeActionCard(
                        shape = shape, motionEnabled = motion, selected = checked,
                        deleteLabel = stringResource(R.string.delete_design_confirm),
                        selectionLabel = stringResource(if (checked) R.string.swipe_design_deselect else R.string.swipe_design_select),
                        onDeleteRequest = { request(sample) }, onToggleSelection = toggle,
                        modifier = Modifier.padding(bottom = 6.dp).testTag("swipe_${sample.id}").semantics { selected = checked },
                    ) {
                        Surface(onClick = toggle, shape = shape, color = background,
                            contentColor = if (checked) colors.onPrimaryContainer else colors.onSurface) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(color = if (checked) colors.primary else colors.secondaryContainer, shape = RoundedCornerShape(14.dp)) {
                                    Icon(if (checked) Icons.Rounded.Check else sample.icon, null, Modifier.padding(9.dp).size(22.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(stringResource(sample.target), style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(if (sample == Sample.Totp || sample == Sample.LongNote) R.string.swipe_design_work
                                        else R.string.swipe_design_personal), style = MaterialTheme.typography.bodyMedium,
                                        color = if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant)
                                }
                                Icon(if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                                    Modifier.size(20.dp), tint = if (checked) colors.primary else colors.outline)
                            }
                        }
                    }
                }
            }
        }
    }
}
