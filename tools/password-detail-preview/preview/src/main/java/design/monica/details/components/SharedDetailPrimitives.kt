package design.monica.details.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import design.monica.details.model.AccountCredentialFixture
import design.monica.details.model.DetailFixture
import design.monica.details.model.HistoryRevisionFixture
import design.monica.details.model.ScenarioId
import kotlinx.coroutines.delay

sealed interface DetailSheet {
    data object None : DetailSheet
    data object MoreActions : DetailSheet
    data object EditPreview : DetailSheet
    data object WifiQr : DetailSheet
    data class HistoryDetail(val revision: HistoryRevisionFixture) : DetailSheet
}

@Stable
class DetailInteractiveState(
    initialFavorite: Boolean,
    initialTitle: String,
    initialNotes: String,
) {
    var isFavorite by mutableStateOf(initialFavorite)
    var activeAccountIndex by mutableIntStateOf(0)
    var revealedKeys by mutableStateOf(setOf<String>())
    var expandedSections by mutableStateOf(setOf("attachments", "uris", "hosts", "crypto", "custom_fields"))
    var activeSheet by mutableStateOf<DetailSheet>(DetailSheet.None)
    var feedbackMessage by mutableStateOf<String?>(null)
    var feedbackCounter by mutableIntStateOf(0)
    var editedTitle by mutableStateOf(initialTitle)
    var editedNotes by mutableStateOf(initialNotes)

    fun isRevealed(key: String): Boolean = key in revealedKeys

    fun toggleReveal(key: String) {
        revealedKeys = if (key in revealedKeys) revealedKeys - key else revealedKeys + key
    }

    fun isSectionExpanded(key: String): Boolean = key in expandedSections

    fun toggleSection(key: String) {
        expandedSections = if (key in expandedSections) expandedSections - key else expandedSections + key
    }

    fun toggleFavorite() {
        isFavorite = !isFavorite
        notify(if (isFavorite) "已收藏该条目" else "已取消收藏")
    }

    fun notify(message: String) {
        feedbackMessage = message
        feedbackCounter++
    }

    fun clearFeedback() {
        feedbackMessage = null
    }
}

@Composable
fun rememberDetailInteractiveState(fixture: DetailFixture): DetailInteractiveState {
    val state = remember(fixture.scenario) {
        DetailInteractiveState(
            initialFavorite = fixture.initialFavorite,
            initialTitle = fixture.title,
            initialNotes = fixture.notes,
        )
    }
    LaunchedEffect(state.feedbackCounter) {
        if (state.feedbackMessage != null) {
            delay(2000L)
            state.clearFeedback()
        }
    }
    return state
}

fun DetailFixture.activeAccount(state: DetailInteractiveState): AccountCredentialFixture {
    val idx = state.activeAccountIndex.coerceIn(0, (accounts.size - 1).coerceAtLeast(0))
    return accounts[idx]
}

fun scenarioIcon(scenario: ScenarioId): ImageVector = when (scenario) {
    ScenarioId.LOGIN -> Icons.Rounded.VpnKey
    ScenarioId.MULTI -> Icons.Rounded.People
    ScenarioId.KEEPASS -> Icons.Rounded.Key
    ScenarioId.BITWARDEN -> Icons.Rounded.Shield
    ScenarioId.WIFI -> Icons.Rounded.Wifi
    ScenarioId.API -> Icons.Rounded.Code
    ScenarioId.SSH -> Icons.Rounded.Terminal
    ScenarioId.PASSKEY -> Icons.Rounded.Fingerprint
}

fun groupedTileShape(
    index: Int,
    count: Int,
    outer: Dp = 22.dp,
    inner: Dp = 6.dp,
): Shape {
    if (count <= 1) return RoundedCornerShape(outer)
    return when (index) {
        0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

fun maskSecret(secret: String, groupSize: Int = 4): String {
    val visibleDots = secret.length.coerceIn(8, 20)
    return buildString {
        for (i in 0 until visibleDots) {
            if (i > 0 && i % groupSize == 0) append(' ')
            append('•')
        }
    }
}

fun buildSyntaxSecret(
    secret: String,
    baseColor: Color,
    digitColor: Color,
    symbolColor: Color,
): AnnotatedString = buildAnnotatedString {
    secret.forEach { ch ->
        val color = when {
            ch.isDigit() -> digitColor
            ch.isLetter() || ch.isWhitespace() -> baseColor
            else -> symbolColor
        }
        withStyle(SpanStyle(color = color, fontWeight = if (ch.isDigit()) FontWeight.SemiBold else FontWeight.Medium)) {
            append(ch)
        }
    }
}

@Composable
fun LocalFeedbackPill(
    message: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = CircleShape,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.inversePrimary,
                )
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun DeterministicQrCanvas(
    payload: String,
    darkColor: Color,
    lightColor: Color,
    modifier: Modifier = Modifier,
) {
    val gridSize = 25
    val matrix = remember(payload) {
        val cells = Array(gridSize) { BooleanArray(gridSize) }

        fun drawFinder(startRow: Int, startCol: Int) {
            for (r in 0..6) {
                for (c in 0..6) {
                    val onBorder = r == 0 || r == 6 || c == 0 || c == 6
                    val inCore = r in 2..4 && c in 2..4
                    cells[startRow + r][startCol + c] = onBorder || inCore
                }
            }
        }

        fun inFinderArea(r: Int, c: Int): Boolean {
            val topLeft = r <= 7 && c <= 7
            val topRight = r <= 7 && c >= gridSize - 8
            val bottomLeft = r >= gridSize - 8 && c <= 7
            return topLeft || topRight || bottomLeft
        }

        drawFinder(0, 0)
        drawFinder(0, gridSize - 7)
        drawFinder(gridSize - 7, 0)

        // Small alignment pattern at (16..20, 16..20)
        for (r in 16..20) {
            for (c in 16..20) {
                val onBorder = r == 16 || r == 20 || c == 16 || c == 20
                val center = r == 18 && c == 18
                cells[r][c] = onBorder || center
            }
        }

        // Timing patterns
        for (i in 8 until gridSize - 8) {
            cells[6][i] = i % 2 == 0
            cells[i][6] = i % 2 == 0
        }

        // Deterministic payload-seeded data modules
        var seed = payload.hashCode().toLong() * 2654435761L xor 0x5DEECE66DL
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val inAlign = r in 16..20 && c in 16..20
                if (!inFinderArea(r, c) && !inAlign && r != 6 && c != 6) {
                    seed = seed * 6364136223846793005L + 1442695040888963407L
                    cells[r][c] = ((seed ushr 32) and 1L) == 1L
                }
            }
        }
        cells
    }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(lightColor)
            .padding(12.dp),
    ) {
        val moduleSize = size.width / gridSize
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                if (matrix[r][c]) {
                    drawRect(
                        color = darkColor,
                        topLeft = Offset(c * moduleSize, r * moduleSize),
                        size = Size(moduleSize + 0.5f, moduleSize + 0.5f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailModalSheetHost(
    fixture: DetailFixture,
    state: DetailInteractiveState,
) {
    when (val sheet = state.activeSheet) {
        DetailSheet.None -> Unit

        DetailSheet.MoreActions -> {
            ModalBottomSheet(
                onDismissRequest = { state.activeSheet = DetailSheet.None },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                ) {
                    Text(
                        text = "条目操作",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.Edit,
                        title = "编辑条目",
                        subtitle = "修改凭据、字段与备注",
                        onClick = { state.activeSheet = DetailSheet.EditPreview },
                    )
                    SheetActionRow(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        title = "创建安全发送 (Send)",
                        subtitle = "生成阅后即焚加密链接",
                        onClick = {
                            state.activeSheet = DetailSheet.None
                            state.notify("已准备安全发送草稿")
                        },
                    )
                    if (fixture.wifiDetail != null) {
                        SheetActionRow(
                            icon = Icons.Rounded.QrCode2,
                            title = "出示 Wi-Fi 二维码",
                            subtitle = "扫码快捷接入 ${fixture.wifiDetail.ssid}",
                            onClick = { state.activeSheet = DetailSheet.WifiQr },
                        )
                    }
                    SheetActionRow(
                        icon = Icons.Rounded.Share,
                        title = "复制凭据摘要",
                        subtitle = "标题与账号信息",
                        onClick = {
                            state.activeSheet = DetailSheet.None
                            state.notify("已复制凭据摘要")
                        },
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.Archive,
                        title = "归档条目",
                        subtitle = "从默认列表隐藏，保留全部历史",
                        onClick = {
                            state.activeSheet = DetailSheet.None
                            state.notify("已移入归档")
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
                    SheetActionRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "移至回收站",
                        subtitle = "30 天内可恢复",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            state.activeSheet = DetailSheet.None
                            state.notify("已移至回收站（预览模式未实际删除）")
                        },
                    )
                }
            }
        }

        DetailSheet.EditPreview -> {
            var draftTitle by remember(state.editedTitle) { mutableStateOf(state.editedTitle) }
            var draftNotes by remember(state.editedNotes) { mutableStateOf(state.editedNotes) }
            ModalBottomSheet(
                onDismissRequest = { state.activeSheet = DetailSheet.None },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "快速编辑",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        IconButton(onClick = { state.activeSheet = DetailSheet.None }) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭")
                        }
                    }
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("条目标题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    )
                    OutlinedTextField(
                        value = draftNotes,
                        onValueChange = { draftNotes = it },
                        label = { Text("备注") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            onClick = { state.activeSheet = DetailSheet.None },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("取消")
                        }
                        Button(
                            onClick = {
                                if (draftTitle.isNotBlank()) state.editedTitle = draftTitle.trim()
                                state.editedNotes = draftNotes
                                state.activeSheet = DetailSheet.None
                                state.notify("已更新本地预览内容")
                            },
                            modifier = Modifier.weight(1.4f),
                        ) {
                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("保存更改")
                        }
                    }
                }
            }
        }

        DetailSheet.WifiQr -> {
            val wifi = fixture.wifiDetail
            if (wifi != null) {
                var showWifiPass by remember { mutableStateOf(false) }
                ModalBottomSheet(
                    onDismissRequest = { state.activeSheet = DetailSheet.None },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = wifi.ssid,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "${wifi.securityProtocol}${if (wifi.isHidden) " · 隐藏网络" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White,
                            tonalElevation = 2.dp,
                            modifier = Modifier.size(220.dp),
                        ) {
                            DeterministicQrCanvas(
                                payload = wifi.qrPayload,
                                darkColor = Color(0xFF111318),
                                lightColor = Color.White,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "无线密码",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (showWifiPass) wifi.passphrase else maskSecret(wifi.passphrase),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                                    )
                                }
                                IconButton(onClick = { showWifiPass = !showWifiPass }) {
                                    Icon(
                                        if (showWifiPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "显示或隐藏密码",
                                    )
                                }
                                IconButton(onClick = { state.notify("已复制 Wi-Fi 密码") }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                state.activeSheet = DetailSheet.None
                                state.notify("已发起系统连接请求")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Wifi, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("立即连接此网络")
                        }
                    }
                }
            }
        }

        is DetailSheet.HistoryDetail -> {
            val rev = sheet.revision
            var showOldSecret by remember(rev) { mutableStateOf(false) }
            ModalBottomSheet(
                onDismissRequest = { state.activeSheet = DetailSheet.None },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.History, null, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column {
                            Text(
                                text = "已保存版本 #${rev.versionIndex}",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = rev.timestampLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = rev.summary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rev.changedFields.forEach { field ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = field,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "该版本密码快照",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (showOldSecret) rev.previousSecretPreview else maskSecret(rev.previousSecretPreview),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                            IconButton(onClick = { showOldSecret = !showOldSecret }) {
                                Icon(
                                    if (showOldSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示历史密码",
                                )
                            }
                            IconButton(onClick = { state.notify("已复制历史版本密码") }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                            }
                        }
                    }
                    Button(
                        onClick = {
                            state.activeSheet = DetailSheet.None
                            state.notify("已预览恢复版本 #${rev.versionIndex}")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("恢复此历史版本")
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            headlineContent = { Text(title, color = tint) },
            supportingContent = { Text(subtitle) },
            leadingContent = { Icon(icon, null, tint = tint) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}
