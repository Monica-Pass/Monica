package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.MdbxTigaMode

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MdbxEngineTypeSection(
    selectedEngine: MdbxEngineType,
    onEngineChange: (MdbxEngineType) -> Unit,
    remote: Boolean,
    allowLegacyImport: Boolean = false,
    selectedTigaMode: MdbxTigaMode? = null,
    onTigaModeChange: ((MdbxTigaMode) -> Unit)? = null
) {
    val strings = rememberScreenStrings()
    var expanded by remember { mutableStateOf(false) }
    val motion = rememberDatabaseManagementExpansionMotion(expanded)
    val motionEnabled = databaseManagementMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val borderColor by animateColorAsState(
        targetValue = if (expanded) colors.primary.copy(alpha = 0.28f) else colors.outlineVariant.copy(alpha = 0.18f),
        animationSpec = colorSpec,
        label = "mdbxEngineBorder",
    )
    val engineLabel = if (selectedEngine == MdbxEngineType.KOTLIN_MDBX1) "MDBX 1" else "MDBX 2"
    val summary = listOfNotNull(engineLabel, selectedTigaMode?.label).joinToString(" · ")

    MdbxCard(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .mdbxClickable(shape = MdbxPanelShape) { expanded = !expanded }
                    .heightIn(min = 68.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DatabaseManagementMorphingMedallion(
                    icon = Icons.Default.Tune,
                    containerColor = if (expanded) colors.primaryContainer else colors.secondaryContainer.copy(alpha = 0.62f),
                    contentColor = if (expanded) colors.onPrimaryContainer else colors.primary,
                    fromPolygon = MaterialShapes.Circle,
                    toPolygon = MaterialShapes.Cookie6Sided,
                    progress = { motion.expressiveProgress() },
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = strings.get(R.string.mdbx_ui_database_options),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.databaseManagementHeaderMotion(motion, title = true),
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.databaseManagementHeaderMotion(motion, depth = 0),
                    )
                }
                DatabaseManagementTogglePill(
                    expanded = expanded,
                    motion = motion,
                    contentDescription = if (expanded) {
                        strings.get(R.string.mdbx_ui_collapse_database_options)
                    } else {
                        strings.get(R.string.mdbx_ui_expand_database_options)
                    },
                )
            }
            DatabaseManagementExpandableBody(motion = motion) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        .databaseManagementStaggerEntrance(motion, stage = 0),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.24f))
                    Text(
                        strings.get(R.string.mdbx_ui_database_engine),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                    if (allowLegacyImport) {
                        val engines = listOf(MdbxEngineType.RUST_MDBX2, MdbxEngineType.KOTLIN_MDBX1)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            engines.forEachIndexed { index, engine ->
                                val isSelected = selectedEngine == engine
                                DatabaseManagementConnectedActionButton(
                                    label = if (engine == MdbxEngineType.KOTLIN_MDBX1) {
                                        strings.get(R.string.mdbx_legacy_import_option)
                                    } else {
                                        "MDBX 2"
                                    },
                                    icon = if (isSelected) Icons.Rounded.Check else null,
                                    radii = if (isSelected) {
                                        DatabaseManagementCornerRadii.uniform(22.dp)
                                    } else {
                                        DatabaseManagementCornerRadii.horizontalConnected(
                                            first = index == 0,
                                            last = index == engines.lastIndex,
                                            outer = 22.dp,
                                            inner = 8.dp,
                                        )
                                    },
                                    minHeight = 46.dp,
                                    containerColor = if (isSelected) colors.primaryContainer else databaseManagementInnerTileColor(),
                                    contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    onClick = { onEngineChange(engine) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    } else {
                        Text("MDBX 2", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = when {
                            !allowLegacyImport -> strings.get(R.string.mdbx_legacy_creation_disabled)
                            selectedEngine == MdbxEngineType.KOTLIN_MDBX1 ->
                                strings.get(R.string.mdbx_legacy_unavailable_description)
                            selectedEngine == MdbxEngineType.RUST_MDBX2 && remote ->
                                strings.get(R.string.mdbx_ui_engine_remote_description)
                            selectedEngine == MdbxEngineType.RUST_MDBX2 ->
                                strings.get(R.string.mdbx_ui_engine_local_description)
                            else -> strings.get(R.string.mdbx_ui_engine_local_description)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    if (selectedTigaMode != null && onTigaModeChange != null) {
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.24f))
                        Text(
                            stringResource(R.string.mdbx_tiga_section),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                        )
                        Text(
                            stringResource(
                                when (selectedTigaMode) {
                                    MdbxTigaMode.GLITTER -> R.string.mdbx_client_mode_unsupported
                                    MdbxTigaMode.POWER -> R.string.mdbx_tiga_power_desc
                                    MdbxTigaMode.MULTI -> R.string.mdbx_tiga_multi_desc
                                    MdbxTigaMode.SKY -> R.string.mdbx_tiga_sky_desc
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        val modes = mdbxTigaModesForCreation()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            modes.forEachIndexed { index, mode ->
                                val isSelected = selectedTigaMode == mode
                                DatabaseManagementConnectedActionButton(
                                    label = mode.label,
                                    icon = if (isSelected) Icons.Rounded.Check else null,
                                    radii = if (isSelected) {
                                        DatabaseManagementCornerRadii.uniform(22.dp)
                                    } else {
                                        DatabaseManagementCornerRadii.horizontalConnected(
                                            first = index == 0,
                                            last = index == modes.lastIndex,
                                            outer = 22.dp,
                                            inner = 8.dp,
                                        )
                                    },
                                    minHeight = 44.dp,
                                    containerColor = if (isSelected) colors.primaryContainer else databaseManagementInnerTileColor(),
                                    contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    onClick = { onTigaModeChange(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
