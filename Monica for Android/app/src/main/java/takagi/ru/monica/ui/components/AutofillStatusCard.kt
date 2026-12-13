package takagi.ru.monica.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.core.AutofillServiceChecker

/**
 * 自动填充状态卡片
 * 
 * 显示服务状态和问题提示
 * 
 * @param status 服务状态
 * @param onEnableClick 启用服务点击回调
 * @param onTroubleshootClick 故障排查点击回调(可选)
 */
@Composable
fun AutofillStatusCard(
    status: AutofillServiceChecker.ServiceStatus,
    onEnableClick: () -> Unit,
    onTroubleshootClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = LocalContext.current
    val title = when {
        status.isEnabled -> stringResource(R.string.autofill_status_enabled)
        !status.isSystemEnabled -> stringResource(R.string.autofill_status_disabled)
        else -> status.getSummary(context)
    }
    
    if (compact) {
        var details by rememberSaveable(status.isEnabled) { mutableStateOf(false) }
        val hasDetails = status.recommendations.isNotEmpty() || onTroubleshootClick != null
        Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                SettingsContentRow(
                    if (status.isEnabled) Icons.Default.CheckCircle else Icons.Default.Warning,
                    title,
                    if (status.isEnabled || !status.isSystemEnabled) status.getSummary(context)
                    else status.recommendations.firstOrNull().orEmpty(),
                    onClick = if (hasDetails) ({ details = !details }) else null)
                if (hasDetails && details) Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    status.recommendations.forEach { recommendation ->
                        Text(recommendation, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    onTroubleshootClick?.let { action -> TextButton(onClick = action) {
                        Text(stringResource(R.string.autofill_status_troubleshoot))
                    } }
                }
                if (!status.isSystemEnabled) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onEnableClick) { Text(stringResource(R.string.autofill_status_go_to_settings)) }
                }
            }
        }
        return
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (status.isEnabled) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 状态图标和标题
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (status.isEnabled) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.Warning
                    },
                    contentDescription = null,
                    tint = if (status.isEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(32.dp)
                )
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (status.isEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            }
            
            // 状态详情
            if (!status.isSystemEnabled) {
                HorizontalDivider()
                
                Text(
                    text = status.getSummary(context),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                
                Button(
                    onClick = onEnableClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.autofill_status_go_to_settings))
                }
            }
            
            // 故障排查按钮(可选)
            if (onTroubleshootClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onTroubleshootClick
                    ) {
                        Text(
                            stringResource(R.string.autofill_status_troubleshoot),
                            color = if (status.isEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                }
            }
        }
    }
}


