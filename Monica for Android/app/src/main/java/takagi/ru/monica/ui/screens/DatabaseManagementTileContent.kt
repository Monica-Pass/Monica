package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
internal data class DatabaseManagementTileMetrics(
    val nameHeight: Dp,
    val sourceHeight: Dp,
    val statusHeight: Dp,
    val actionHeight: Dp,
)

/** Resolve shared font metrics once per grid, including the supported scripts' fallback fonts. */
@Composable
internal fun rememberDatabaseManagementTileMetrics(): DatabaseManagementTileMetrics {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val density = LocalDensity.current
    val titleStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val bodyStyle = MaterialTheme.typography.bodySmall
    val actionStyle = MaterialTheme.typography.labelLarge
    return remember(measurer, density, titleStyle, bodyStyle, actionStyle) {
        // Metrics sample only; this text is never displayed. Latin-only metrics can
        // otherwise make Chinese and mixed-script database names a few pixels taller.
        val sample = "Ag国あ한Яấ😀"
        fun height(style: TextStyle, lines: Int): Dp = with(density) {
            measurer.measure(List(lines) { sample }.joinToString("\n"), style = style).size.height.toDp()
        }
        DatabaseManagementTileMetrics(
            nameHeight = height(titleStyle, 2),
            sourceHeight = height(bodyStyle, 1),
            statusHeight = height(bodyStyle, 2),
            actionHeight = maxOf(48.dp, height(actionStyle, 2) + 16.dp),
        )
    }
}

/** Identical text slots keep lazy-grid tiles equal without measuring off-screen databases. */
@Composable
internal fun DatabaseManagementTileContent(
    name: String,
    status: String,
    warning: Boolean,
    metrics: DatabaseManagementTileMetrics,
    sourceLabel: String = "",
    titleColor: Color = LocalContentColor.current,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    reserveActionSlot: Boolean = false,
    actionLabel: String = "",
    onAction: (() -> Unit)? = null,
    header: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            header()
        }
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.height(metrics.nameHeight),
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = titleColor,
        )
        if (sourceLabel.isNotBlank()) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.height(metrics.sourceHeight),
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = statusColor.copy(alpha = 0.85f),
            )
        } else {
            Spacer(modifier = Modifier.height(metrics.sourceHeight))
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (warning) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
            } else {
                Color.Transparent
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (warning) 8.dp else 0.dp,
                    vertical = 4.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (warning) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(15.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (warning) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.height(metrics.statusHeight),
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (warning) MaterialTheme.colorScheme.onErrorContainer else statusColor,
                )
            }
        }
        if (reserveActionSlot) {
            Box(Modifier.fillMaxWidth().height(metrics.actionHeight)) {
                if (onAction != null) {
                    FilledTonalButton(
                        onClick = onAction,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
