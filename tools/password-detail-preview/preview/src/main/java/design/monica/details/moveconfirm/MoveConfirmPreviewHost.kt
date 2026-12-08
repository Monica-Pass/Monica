package design.monica.details.moveconfirm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Distinct preview outcomes for host readout.
 * Intentionally separates [PREVIEW_PRESERVE_COMPAT_PROPOSAL] from [PREVIEW_DISCARD_PROCEED]
 * so the proposed compatible-save option is never treated as the existing discard confirmation.
 */
private enum class MoveConfirmPreviewOutcome {
    WAITING,
    PREVIEW_PRESERVE_COMPAT_PROPOSAL,
    PREVIEW_DISCARD_PROCEED,
    PREVIEW_CANCEL_BUTTON,
    PREVIEW_DISMISS_REQUEST,
    PREVIEW_HOST_DISPOSED,
}

/**
 * Standalone preview host for [MoveDegradationConfirmDialog].
 *
 * Keeps proposal caveats, preview controls, and callback readouts strictly outside the
 * product dialog itself, and never executes any real move, deletion, Gate, or compat encoding.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun MoveConfirmPreviewHost(
    options: MoveConfirmPreviewOptions = MoveConfirmPreviewOptions(),
    onBack: () -> Unit,
) {
    var operation by rememberSaveable(options.operation) { mutableStateOf(options.operation) }
    var scenario by rememberSaveable(options.scenario) { mutableStateOf(options.scenario) }
    var language by rememberSaveable(options.language) { mutableStateOf(options.language) }
    var expandedOverride by rememberSaveable(options.initialExpanded) {
        mutableStateOf(options.initialExpanded)
    }
    var preserveDefault by rememberSaveable(options.initialPreserveCompatible) {
        mutableStateOf(options.initialPreserveCompatible)
    }
    var dialogVisible by rememberSaveable(options.autoOpen) { mutableStateOf(options.autoOpen) }
    var promptEpoch by rememberSaveable(options.autoOpen) {
        mutableIntStateOf(if (options.autoOpen) 1 else 0)
    }
    var lastOutcome by rememberSaveable(options.operation) {
        mutableStateOf(MoveConfirmPreviewOutcome.WAITING)
    }
    var lastOutcomeOperation by rememberSaveable(options.operation) {
        mutableStateOf(options.operation)
    }
    var pendingLockSimulation by remember { mutableStateOf(false) }

    val summary = remember(scenario, language) {
        MoveConfirmFixtures.forScenario(scenario = scenario, language = language)
    }
    val dialogStrings = remember(language, operation) {
        MoveConfirmStrings.forLanguage(language = language, operation = operation)
    }
    val zh = language == MoveConfirmLanguage.ZH
    val isCopy = operation == MoveConfirmOperation.COPY
    val colorScheme = MaterialTheme.colorScheme

    LaunchedEffect(pendingLockSimulation, promptEpoch) {
        if (pendingLockSimulation && dialogVisible) {
            delay(900L)
            pendingLockSimulation = false
            // Unmount immediately while pending to verify DisposableEffect cancellation.
            dialogVisible = false
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .testTag(MoveConfirmTestTags.HOST),
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when {
                                isCopy && zh -> "跨库复制确认预览"
                                isCopy -> "Copy Confirmation Preview"
                                zh -> "跨库移动确认预览"
                                else -> "Move Confirmation Preview"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (zh) {
                                "兼容保存设计提案 · 待业务实现"
                            } else {
                                "Compatible-save design proposal · Pending backend"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (zh) "返回" else "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    scrolledContainerColor = colorScheme.surfaceContainerLow,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .alpha(if (dialogVisible) 0f else 1f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Host-only proposal notice (strictly outside the product dialog)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                contentColor = colorScheme.onTertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (zh) {
                                "兼容保存设计提案（待业务实现）"
                            } else {
                                "Compatible-save design proposal (pending backend)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = when {
                                isCopy && zh -> "现有后端尚未支持通用兼容字段写入；「保留并复制」仅触发独立提案回调，来源条目始终保留，本预览不会真实写入任何目标副本。"
                                isCopy -> "Backend does not yet implement generic compatible-field storage. “Keep & copy” fires a separate proposal callback. Originals are always kept, and this preview never writes a target copy."
                                zh -> "现有后端尚未支持通用兼容字段写入；「保留并移动」仅触发独立提案回调，不等同于现有丢弃确认（onConfirm=true）。"
                                else -> "Backend does not yet implement generic compatible-field storage. “Keep & move” fires a separate proposal callback and is never treated as the existing discard confirm."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onTertiaryContainer.copy(alpha = 0.86f),
                        )
                    }
                }
            }

            // Host-only callback readout
            OutcomeBannerCard(
                outcome = lastOutcome,
                operation = lastOutcomeOperation,
                zh = zh,
            )

            // Reopen & lock-unmount actions
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = if (isCopy) {
                                MaterialShapes.Cookie6Sided.toShape()
                            } else {
                                MaterialShapes.Clover4Leaf.toShape()
                            },
                            color = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(42.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isCopy) {
                                        Icons.Rounded.ContentCopy
                                    } else {
                                        Icons.Rounded.DriveFileMove
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (zh) scenario.labelZh else scenario.labelEn,
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = if (zh) scenario.captionZh else scenario.captionEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            pendingLockSimulation = false
                            promptEpoch += 1
                            dialogVisible = true
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(MoveConfirmTestTags.REOPEN),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                isCopy && zh -> "重新查看复制确认弹窗"
                                isCopy -> "Reopen copy confirmation dialog"
                                zh -> "重新查看确认弹窗"
                                else -> "Reopen confirmation dialog"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            promptEpoch += 1
                            dialogVisible = true
                            pendingLockSimulation = true
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(MoveConfirmTestTags.SIMULATE_LOCK),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (zh) {
                                "模拟锁定立即移除（0.9 秒后）"
                            } else {
                                "Simulate lock unmount (after 0.9s)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Operation & scenario switcher
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (zh) "操作类型" else "Operation",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MoveConfirmOperation.entries.forEach { item ->
                            FilterChip(
                                selected = operation == item,
                                onClick = {
                                    operation = item
                                    lastOutcomeOperation = item
                                    lastOutcome = MoveConfirmPreviewOutcome.WAITING
                                    expandedOverride = null
                                    preserveDefault = options.initialPreserveCompatible
                                    pendingLockSimulation = false
                                    promptEpoch += 1
                                    dialogVisible = true
                                },
                                label = { Text(if (zh) item.labelZh else item.labelEn) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (item == MoveConfirmOperation.COPY) {
                                            Icons.Rounded.ContentCopy
                                        } else {
                                            Icons.Rounded.DriveFileMove
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                modifier = Modifier.testTag(MoveConfirmTestTags.operationChip(item.key)),
                            )
                        }
                    }

                    Text(
                        text = if (zh) "切换测试场景" else "Preview scenarios",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MoveConfirmScenario.entries.forEach { item ->
                            FilterChip(
                                selected = scenario == item,
                                onClick = {
                                    scenario = item
                                    expandedOverride = null
                                    preserveDefault = options.initialPreserveCompatible
                                    pendingLockSimulation = false
                                    promptEpoch += 1
                                    dialogVisible = true
                                },
                                label = { Text(if (zh) item.labelZh else item.labelEn) },
                                modifier = Modifier.testTag(MoveConfirmTestTags.scenarioChip(item.key)),
                            )
                        }
                    }
                }
            }

            // Language switcher & fixture breakdown
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (zh) "弹窗语言与数据口径" else "Language & fixture counts",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MoveConfirmLanguage.entries.forEach { item ->
                            FilterChip(
                                selected = language == item,
                                onClick = { language = item },
                                label = { Text(item.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                modifier = Modifier.testTag(MoveConfirmTestTags.langChip(item.key)),
                            )
                        }
                    }
                    Text(
                        text = if (zh) {
                            "去重条目数：${summary.degradedEntryCount} · " +
                                "影响项总数：${summary.totalDetailCount} · " +
                                "列表展示：${summary.detailLines.size} 项 · " +
                                "未显示明细：${summary.overflowCount} 项"
                        } else {
                            "Distinct entries: ${summary.degradedEntryCount} · " +
                                "Total affected items: ${summary.totalDetailCount} · " +
                                "Listed: ${summary.detailLines.size} · " +
                                "Overflow: ${summary.overflowCount}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (dialogVisible) {
        MoveDegradationConfirmDialog(
            promptKey = "${operation.key}_${scenario.key}_${language.key}_$promptEpoch",
            summary = summary,
            operation = operation,
            strings = dialogStrings,
            initialExpanded = expandedOverride,
            initialPreserveCompatible = preserveDefault,
            reduceMotion = options.reduceMotion,
            onConfirmPreserveProposal = {
                pendingLockSimulation = false
                lastOutcomeOperation = operation
                lastOutcome = MoveConfirmPreviewOutcome.PREVIEW_PRESERVE_COMPAT_PROPOSAL
                dialogVisible = false
            },
            onConfirmDiscard = {
                pendingLockSimulation = false
                lastOutcomeOperation = operation
                lastOutcome = MoveConfirmPreviewOutcome.PREVIEW_DISCARD_PROCEED
                dialogVisible = false
            },
            onDismiss = {
                pendingLockSimulation = false
                dialogVisible = false
            },
            onDismissWithReason = { reason ->
                lastOutcomeOperation = operation
                lastOutcome = when (reason) {
                    MoveConfirmDismissReason.CANCEL_BUTTON ->
                        MoveConfirmPreviewOutcome.PREVIEW_CANCEL_BUTTON
                    MoveConfirmDismissReason.DISMISS_REQUEST ->
                        MoveConfirmPreviewOutcome.PREVIEW_DISMISS_REQUEST
                    MoveConfirmDismissReason.HOST_DISPOSED ->
                        MoveConfirmPreviewOutcome.PREVIEW_HOST_DISPOSED
                }
            },
        )
    }
}

@Composable
private fun OutcomeBannerCard(
    outcome: MoveConfirmPreviewOutcome,
    operation: MoveConfirmOperation,
    zh: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isCopy = operation == MoveConfirmOperation.COPY
    val visual = when (outcome) {
        MoveConfirmPreviewOutcome.WAITING -> OutcomeVisual(
            containerColor = colorScheme.surfaceContainer,
            contentColor = colorScheme.onSurface,
            icon = Icons.Rounded.Info,
            headline = if (zh) "等待操作反馈" else "Awaiting preview action",
            detail = when {
                isCopy && zh -> "仅设计提案演示回调，不会执行真实复制、写入目标副本、兼容编码或 Gate 授权；来源条目始终保留。"
                isCopy -> "Design proposal preview only — no real copy, target write, compat encoding, or Gate authorization; source originals always remain untouched."
                zh -> "仅设计演示回调，不会执行真实移动、删除、兼容编码或 Gate 授权。"
                else -> "Design preview only — no real move, deletion, compat encoding, or Gate authorization."
            },
        )

        MoveConfirmPreviewOutcome.PREVIEW_PRESERVE_COMPAT_PROPOSAL -> OutcomeVisual(
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            icon = if (isCopy) Icons.Rounded.ContentCopy else Icons.Rounded.DriveFileMove,
            headline = when {
                isCopy && zh -> "提案演示回调：选择「保留并复制」（待业务实现）"
                isCopy -> "Proposal preview callback: “Keep & copy” (pending backend)"
                zh -> "提案演示回调：选择「保留并移动」（待业务实现）"
                else -> "Proposal preview callback: “Keep & move” (pending backend)"
            },
            detail = when {
                isCopy && zh -> "仅设计提案演示回调，不等同于现有舍弃确认（onConfirm=true）；未向目标库写入任何副本或兼容数据，来源条目保持不变。"
                isCopy -> "Design proposal preview callback only — not the discard confirm. No copy or compatible data was written to the target vault, and source originals are untouched."
                zh -> "已走独立兼容保留提案回调，不等同于现有丢弃确认（onConfirm=true）；未写入兼容数据，也未移动或删除条目。"
                else -> "Fired separate compatible-preserve proposal callback — not the legacy discard confirm. No data was written, moved, or deleted."
            },
        )

        MoveConfirmPreviewOutcome.PREVIEW_DISCARD_PROCEED -> OutcomeVisual(
            containerColor = if (isCopy) colorScheme.tertiaryContainer else colorScheme.errorContainer,
            contentColor = if (isCopy) colorScheme.onTertiaryContainer else colorScheme.onErrorContainer,
            icon = Icons.Rounded.WarningAmber,
            headline = when {
                isCopy && zh -> "设计提案演示回调：选择跳过不支持内容并触发「仍要复制」"
                isCopy -> "Design proposal callback: “Copy anyway” (omit unsupported)"
                zh -> "设计演示动作：选择舍弃并触发「仍要移动」"
                else -> "Preview callback: “Move anyway” (discard unsupported)"
            },
            detail = when {
                isCopy && zh -> "仅记录设计提案预览回调，未向目标库写入任何副本，来源条目保持不变。"
                isCopy -> "Recorded design proposal preview callback only — no target copy was written, and source originals remain unchanged."
                zh -> "仅记录舍弃确认演示回调，未移动任何条目，也未删除来源。"
                else -> "Recorded discard-proceed preview callback only. No entries were moved or deleted."
            },
        )

        MoveConfirmPreviewOutcome.PREVIEW_CANCEL_BUTTON -> OutcomeVisual(
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
            icon = if (isCopy) Icons.Rounded.Info else Icons.Rounded.CheckCircle,
            headline = when {
                isCopy && zh -> "设计演示动作：点击「取消」（未开始复制）"
                isCopy -> "Preview callback: “Cancel” (copy not started)"
                zh -> "设计演示动作：点击「取消」（保留原条目）"
                else -> "Preview callback: “Cancel” (keep originals)"
            },
            detail = when {
                isCopy && zh -> "已关闭弹窗并回调取消，未向目标库写入副本，也未改动来源条目。"
                isCopy -> "Dialog closed and cancel callback fired; no copy was written and no vault state changed."
                zh -> "已关闭弹窗并回调取消，未改动任何数据库。"
                else -> "Dialog closed and cancel callback fired; no vault state changed."
            },
        )

        MoveConfirmPreviewOutcome.PREVIEW_DISMISS_REQUEST -> OutcomeVisual(
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
            icon = if (isCopy) Icons.Rounded.Info else Icons.Rounded.CheckCircle,
            headline = if (zh) {
                "设计演示动作：通过返回或点击外部取消"
            } else {
                "Preview callback: dismissed via Back or outside tap"
            },
            detail = if (zh) {
                "无论明细是否展开，整个确认弹窗已统一取消。"
            } else {
                "Whole confirmation dialog cancelled regardless of detail expansion."
            },
        )

        MoveConfirmPreviewOutcome.PREVIEW_HOST_DISPOSED -> OutcomeVisual(
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
            icon = Icons.Rounded.Lock,
            headline = if (zh) {
                "设计演示动作：宿主锁定/销毁立即取消"
            } else {
                "Preview callback: cancelled on host lock/dispose"
            },
            detail = if (zh) {
                "弹窗已立即卸载，未保留条目标题等待退出动画。"
            } else {
                "Dialog unmounted immediately without holding entry titles for an exit animation."
            },
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = visual.containerColor,
        contentColor = visual.contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MoveConfirmTestTags.RESULT),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = visual.headline,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = visual.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = visual.contentColor.copy(alpha = 0.85f),
                )
            }
        }
    }
}

private data class OutcomeVisual(
    val containerColor: Color,
    val contentColor: Color,
    val icon: ImageVector,
    val headline: String,
    val detail: String,
)
