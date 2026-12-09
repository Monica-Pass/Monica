package takagi.ru.monica.transfer

import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.animateMonicaContentSize

internal fun TransferPhase.labelRes(): Int = when (this) {
    TransferPhase.READING -> R.string.transfer_reading
    TransferPhase.DECRYPTING -> R.string.transfer_decrypting
    TransferPhase.PREPARING -> R.string.transfer_preparing
    TransferPhase.WRITING -> R.string.transfer_writing
    TransferPhase.ATTACHMENTS -> R.string.transfer_attachments
    TransferPhase.PACKING -> R.string.transfer_packing
    TransferPhase.ENCRYPTING -> R.string.transfer_encrypting
    TransferPhase.UPLOADING -> R.string.transfer_uploading
    TransferPhase.DOWNLOADING -> R.string.transfer_downloading
    TransferPhase.SAVING -> R.string.transfer_saving
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferProgressCard(progress: TransferProgress, background: Boolean = false) {
    val reduceAnimations = LocalReduceAnimations.current || !LocalExpansionAnimationsEnabled.current
    val fraction = progress.fraction
    val animated by animateFloatAsState(
        targetValue = fraction ?: 0f,
        animationSpec = if (reduceAnimations) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "transfer-progress",
    )
    HighRefreshDuringMotion(!reduceAnimations)
    val context = LocalContext.current
    val detail = progress.total?.takeIf { it > 0 }?.let { total ->
        if (progress.bytes) {
            Formatter.formatShortFileSize(context, progress.completed) + " / " +
                Formatter.formatShortFileSize(context, total)
        } else {
            stringResource(R.string.transfer_items_progress, progress.completed, total)
        }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer-progress"),
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .animateMonicaContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (reduceAnimations) {
                    ContainedLoadingIndicator(
                        progress = { animated },
                        modifier = Modifier
                            .size(48.dp)
                            .clearAndSetSemantics {},
                        containerColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    ContainedLoadingIndicator(
                        modifier = Modifier
                            .size(48.dp)
                            .clearAndSetSemantics {},
                        containerColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(progress.phase.labelRes()),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (detail != null) {
                        FlowRow(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                            if (fraction != null) {
                                Text(
                                    text = java.text.NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0] ?: Locale.ROOT).format(fraction.coerceIn(0f, 1f)),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            if (reduceAnimations) {
                if (fraction == null) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { animated },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    )
                }
            } else {
                if (fraction == null) {
                    LinearWavyProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    )
                } else {
                    LinearWavyProgressIndicator(
                        progress = { animated },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    )
                }
            }

            if (background) {
                Text(
                    text = stringResource(R.string.transfer_background_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f),
                )
                val owner = LocalLifecycleOwner.current
                var notificationsEnabled by remember {
                    mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
                }
                DisposableEffect(owner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                        }
                    }
                    owner.lifecycle.addObserver(observer)
                    onDispose { owner.lifecycle.removeObserver(observer) }
                }
                if (!notificationsEnabled) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                )
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.permission_notification_name))
                    }
                }
            }
        }
    }
}
