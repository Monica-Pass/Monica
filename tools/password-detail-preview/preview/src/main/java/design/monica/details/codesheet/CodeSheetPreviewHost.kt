package design.monica.details.codesheet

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp

/**
 * Minimal standalone preview host for [CodeViewerBottomSheet].
 *
 * - Keeps the backdrop clean while the sheet is open (no debug clutter peeking behind the scrim).
 * - Honors [CodeSheetPreviewOptions.initialFormat] on initial launch; reopening defaults to QR.
 * - Never writes to MediaStore/gallery, real clipboard, or any database; callbacks update only
 *   the concise host readout (`code_sheet_result`).
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun CodeSheetPreviewHost(
    options: CodeSheetPreviewOptions = CodeSheetPreviewOptions(),
    onBack: () -> Unit,
) {
    var scenario by remember(options.scenario) { mutableStateOf(options.scenario) }
    var sheetVisible by remember(options.autoOpen) { mutableStateOf(options.autoOpen) }
    var openFormat by remember(options.initialFormat) { mutableStateOf(options.initialFormat) }
    var sessionEpoch by remember(options.autoOpen, options.initialFormat, options.scenario) {
        mutableIntStateOf(if (options.autoOpen) 1 else 0)
    }
    var lastResult by remember { mutableStateOf("仅独立界面演示，保存与复制不写入相册或剪贴板。") }
    var sessionActionNote by remember { mutableStateOf<String?>(null) }
    var hasRecordedAction by remember { mutableStateOf(false) }

    val fixture = remember(scenario) { CodeSheetFixtures.forScenario(scenario) }
    val colorScheme = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .testTag(CodeSheetTestTags.HOST),
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (sheetVisible) 0f else 1f),
            containerColor = colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "二维码 / 条码弹窗预览",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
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
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (hasRecordedAction) {
                        colorScheme.secondaryContainer
                    } else {
                        colorScheme.surfaceContainerLow
                    },
                    contentColor = if (hasRecordedAction) {
                        colorScheme.onSecondaryContainer
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(CodeSheetTestTags.RESULT),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (hasRecordedAction) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Info
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = lastResult,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Button(
                    onClick = {
                        // Reopening always defaults to QR format.
                        openFormat = CodeFormat.QR_CODE
                        sessionActionNote = null
                        sessionEpoch += 1
                        sheetVisible = true
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(CodeSheetTestTags.REOPEN),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "打开码查看弹窗",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "场景",
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CodeSheetScenario.entries.forEach { item ->
                                FilterChip(
                                    selected = scenario == item,
                                    onClick = {
                                        scenario = item
                                        openFormat = CodeFormat.QR_CODE
                                        sessionActionNote = null
                                        sessionEpoch += 1
                                        sheetVisible = true
                                    },
                                    label = { Text(item.chipLabelZh) },
                                    modifier = Modifier.testTag(CodeSheetTestTags.scenarioChip(item.key)),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        if (sheetVisible) {
            CodeViewerBottomSheet(
                sessionKey = "${scenario.key}_${openFormat.key}_$sessionEpoch",
                fixture = fixture,
                initialFormat = openFormat,
                reduceMotion = options.reduceMotion,
                onSaveImagePreview = { format, widthPx, heightPx ->
                    val note = "演示回调：保存${format.labelZh}（${widthPx}×${heightPx}px，未写入相册）"
                    hasRecordedAction = true
                    sessionActionNote = note
                    lastResult = note
                },
                onCopyValuePreview = { fieldLabel ->
                    val note = "演示回调：复制${fieldLabel}（未写入剪贴板）"
                    hasRecordedAction = true
                    sessionActionNote = note
                    lastResult = note
                },
                onDismiss = { reason ->
                    hasRecordedAction = true
                    val prior = sessionActionNote
                    lastResult = if (prior != null) {
                        "$prior · 已关闭（${reason.labelZh}）"
                    } else {
                        "已关闭（${reason.labelZh}）· 仅界面演示"
                    }
                    sheetVisible = false
                },
            )
        }
    }
}
