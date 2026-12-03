package takagi.ru.monica.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.ui.components.GroupedItemDefaults
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.utils.SshKeyGenerator

/**
 * SSH 密钥生成器的配置区域。
 *
 * 独立出来避免 [GeneratorScreen] 继续膨胀。外部负责监听参数变化并驱动生成；
 * 本组件只负责渲染并把用户选择写回 ViewModel 对应 `StateFlow`。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GeneratorSshKeySection(
    algorithm: String,
    onAlgorithmChange: (String) -> Unit,
    rsaKeySize: Int,
    onRsaKeySizeChange: (Int) -> Unit,
) {
    val isRsa = algorithm.equals(SshKeyData.ALGORITHM_RSA, ignoreCase = true)
    val selectedAlgorithm = if (isRsa) SshKeyData.ALGORITHM_RSA else SshKeyData.ALGORITHM_ED25519
    val algorithmOptions = remember {
        listOf(SshKeyData.ALGORITHM_ED25519, SshKeyData.ALGORITHM_RSA)
    }
    val sizeOptions = remember { SshKeyGenerator.RSA_ALLOWED_KEY_SIZES.sorted() }
    val animate = generatorExpressiveAnimationsEnabled()
    val cornerSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val algorithmBottomCorner by animateDpAsState(
        targetValue = if (isRsa) 4.dp else 24.dp,
        animationSpec = cornerSpec,
        label = "sshAlgorithmBottomCorner",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = algorithmBottomCorner,
                    bottomEnd = algorithmBottomCorner,
                ),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(34.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.ssh_key_algorithm_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    GeneratorConnectedToggleGroup(
                        options = algorithmOptions,
                        selectedValue = selectedAlgorithm,
                        onSelect = onAlgorithmChange,
                        label = { option ->
                            stringResource(
                                if (option == SshKeyData.ALGORITHM_RSA) {
                                    R.string.ssh_key_algorithm_rsa
                                } else {
                                    R.string.ssh_key_algorithm_ed25519
                                }
                            )
                        },
                    )
                }
            }

            MonicaExpandableContent(expanded = isRsa) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(GroupedItemDefaults.Spacing))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(
                            topStart = 4.dp,
                            topEnd = 4.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 24.dp,
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.ssh_key_size_label),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            GeneratorConnectedToggleGroup(
                                options = sizeOptions,
                                selectedValue = rsaKeySize,
                                onSelect = onRsaKeySizeChange,
                                label = { size -> "$size bits" },
                            )
                        }
                    }
                }
            }
        }

        AlgorithmDescriptionCard(isRsa = isRsa)
    }
}

@Composable
private fun AlgorithmDescriptionCard(isRsa: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = stringResource(
                    if (isRsa) R.string.ssh_key_rsa_description
                    else R.string.ssh_key_ed25519_description
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
