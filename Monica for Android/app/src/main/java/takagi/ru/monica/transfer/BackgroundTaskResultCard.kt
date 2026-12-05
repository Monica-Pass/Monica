package takagi.ru.monica.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.animateMonicaContentSize

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BackgroundTaskResultCard(job: ExportJobState) {
    val isSuccess = job.status == ExportJobStatus.SUCCEEDED
    val isCancelled = job.status == ExportJobStatus.CANCELLED
    val containerColor = when {
        isSuccess -> MaterialTheme.colorScheme.secondaryContainer
        isCancelled -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = when {
        isSuccess -> MaterialTheme.colorScheme.onSecondaryContainer
        isCancelled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val badgeContainer = when {
        isSuccess -> MaterialTheme.colorScheme.primary
        isCancelled -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.error
    }
    val badgeContent = when {
        isSuccess -> MaterialTheme.colorScheme.onPrimary
        isCancelled -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onError
    }
    val badgePolygon = when {
        isSuccess -> MaterialShapes.Sunny
        isCancelled -> MaterialShapes.PuffyDiamond
        else -> MaterialShapes.SoftBurst
    }
    val icon = when {
        isSuccess -> Icons.Default.CheckCircle
        isCancelled -> Icons.Default.Cancel
        else -> Icons.Default.ErrorOutline
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .animateMonicaContentSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ExpressiveDynamicBadge(
                    icon = icon,
                    polygon = badgePolygon,
                    containerColor = badgeContainer,
                    contentColor = badgeContent,
                    size = 46.dp,
                    iconSize = 24.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(
                            when (job.status) {
                                ExportJobStatus.SUCCEEDED -> R.string.transfer_task_done
                                ExportJobStatus.CANCELLED -> R.string.transfer_cancelled
                                else -> R.string.transfer_task_failed
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    job.message?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor.copy(alpha = 0.88f),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = DatabaseExportJobs::dismiss,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}
