package design.monica.details.fieldmenu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import design.monica.details.codesheet.CodeSheetFixture
import design.monica.details.codesheet.CodeSheetScenario
import design.monica.details.codesheet.CodeViewerBottomSheet

internal enum class DemoMenuKind(val title: String) {
    USERNAME("用户名操作"), PASSWORD("密码操作"), TOTP("验证码操作"),
}

internal data class DemoMenuRequest(val owner: Int, val kind: DemoMenuKind, val anchor: IntOffset)

internal data class DemoMenuOverlay(val title: String, val value: String, val codeSheet: Boolean)

@Stable
internal class FieldMenuDemoState(val hapticsEnabled: Boolean) {
    var request by mutableStateOf<DemoMenuRequest?>(null)
        private set
    var overlay by mutableStateOf<DemoMenuOverlay?>(null)
    var feedback by mutableStateOf<PreviewFieldAction?>(null)
    val snackbar = SnackbarHostState()

    fun open(owner: Int, kind: DemoMenuKind, point: IntOffset) {
        if (request == null && overlay == null) {
            snackbar.currentSnackbarData?.dismiss()
            feedback = null
            request = DemoMenuRequest(owner, kind, point)
        }
    }

    fun close(expected: DemoMenuRequest) {
        if (request == expected) request = null
    }

    fun dropOwner(owner: Int) {
        if (request?.owner == owner) request = null
    }

    fun clear() {
        request = null
        overlay = null
        feedback = null
        snackbar.currentSnackbarData?.dismiss()
    }
}

internal fun demoMenuGroups(kind: DemoMenuKind, passwordVisible: Boolean): List<List<PreviewFieldAction>> {
    if (kind == DemoMenuKind.TOTP) return listOf(
        listOf(
            PreviewFieldAction("copy_current", "复制当前验证码", Icons.Rounded.ContentCopy),
            PreviewFieldAction("copy_next", "复制 Next", Icons.Rounded.Update),
        ),
        listOf(
            PreviewFieldAction("qr_migrate", "生成二维码（迁移）", Icons.Rounded.MoveToInbox),
            PreviewFieldAction("qr_current", "生成二维码（当前验证码）", Icons.Rounded.QrCode2),
        ),
        listOf(PreviewFieldAction("edit", "编辑", Icons.Rounded.Edit)),
    )
    return listOf(
        buildList {
            add(PreviewFieldAction("copy", "复制", Icons.Rounded.ContentCopy))
            if (kind == DemoMenuKind.PASSWORD) {
                add(PreviewFieldAction(
                    "visibility",
                    if (passwordVisible) "隐藏密码" else "显示密码",
                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                ))
            }
        },
        listOf(
            PreviewFieldAction("large", "以大号字体显示", Icons.Rounded.TextFields),
            PreviewFieldAction("qr", "显示为二维码/条码", Icons.Rounded.QrCode2),
        ),
        listOf(
            PreviewFieldAction("send", "创建 Send", Icons.AutoMirrored.Rounded.Send),
            PreviewFieldAction("share", "分享", Icons.Rounded.Share),
        ),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DemoInlineTotpCard(
    owner: Int,
    state: FieldMenuDemoState,
    modifier: Modifier = Modifier,
) {
    val open: (IntOffset) -> Unit = { state.open(owner, DemoMenuKind.TOTP, it) }
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "308 574",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text("Next", style = MaterialTheme.typography.labelMedium)
                Text("249 083", style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr,
                ))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(48.dp).clip(CircleShape).testTag("field_menu_totp_more")
                    .touchFieldMenuTrigger("更多验证码操作", state.hapticsEnabled, open),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "更多验证码操作")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LinearWavyProgressIndicator(progress = { .54f }, modifier = Modifier.weight(1f), waveSpeed = 0.dp)
            Text("16 s", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun FieldMenuDemoOverlay(state: FieldMenuDemoState, reduceMotion: Boolean) {
    val outcome = state.overlay ?: return
    if (outcome.codeSheet) {
        CodeViewerBottomSheet(
            sessionKey = outcome,
            fixture = CodeSheetFixture(CodeSheetScenario.NORMAL, outcome.title, outcome.title, outcome.value),
            reduceMotion = reduceMotion,
            onSaveImagePreview = { _, _, _ -> },
            onCopyValuePreview = {},
            onDismiss = { state.overlay = null },
        )
    } else {
        AlertDialog(
            onDismissRequest = { state.overlay = null },
            title = { Text(outcome.title) },
            text = {
                Text(
                    outcome.value,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.headlineMedium.copy(textDirection = TextDirection.Ltr),
                )
            },
            confirmButton = { TextButton(onClick = { state.overlay = null }) { Text("关闭") } },
            modifier = Modifier.testTag("field_menu_large_preview"),
        )
    }
}
