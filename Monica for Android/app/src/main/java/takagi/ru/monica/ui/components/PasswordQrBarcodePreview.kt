package takagi.ru.monica.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.model.PasswordContentBlocks
import takagi.ru.monica.data.model.PasswordQrTemplate
import takagi.ru.monica.ui.icons.MonicaIcons
import takagi.ru.monica.ui.screens.rememberScreenStrings
import takagi.ru.monica.utils.ClipboardUtils

private data class QrResolutionError(val field: String?)

/**
 * Expressive bottom-anchored QR / Code 128 sheet for QR content blocks.
 * Display-only: format selection, resolved secrets, and bitmaps never enter saved state or storage.
 */
@Composable
internal fun PasswordQrCodeDetailSheet(
    stored: PasswordContentBlocks.Stored,
    block: PasswordContentBlocks.Block,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val readValues by rememberUpdatedState(LocalQrTemplateActions.current?.read)
    var resolvedValue by remember(stored.token, block.raw) { mutableStateOf<String?>(null) }
    var resolutionError by remember(stored.token, block.raw) { mutableStateOf<QrResolutionError?>(null) }

    LaunchedEffect(stored.token, block.raw) {
        resolvedValue = null
        resolutionError = null
        try {
            val values = if (PasswordQrTemplate.isTemplate(block)) {
                requireNotNull(readValues).invoke()
            } else {
                PasswordQrTemplate.Values(emptyMap())
            }
            resolvedValue = withContext(Dispatchers.Default) { PasswordQrTemplate.resolve(block, values) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (cause: Exception) {
            resolutionError = QrResolutionError((cause as? PasswordQrTemplate.Invalid)?.field)
        }
    }

    val title = block.title.ifBlank { stringResource(block.kind.labelRes()) }
    val displayKeys = remember(block.raw) {
        PasswordContentBlocks.editableKeys(block.kind).filter { key -> block.value(key).isNotEmpty() }
    }
    val revealedFields = remember(stored.token) { mutableStateMapOf<String, Boolean>() }
    var activeFieldMenu by remember(stored.token) { mutableStateOf<Pair<String, IntOffset?>?>(null) }

    CodeViewerBottomSheet(
        sessionKey = stored.token to block.raw,
        title = title,
        value = resolvedValue,
        resolutionError = resolutionError?.let { error ->
            if (error.field != null) stringResource(R.string.qr_template_field_error, error.field)
            else stringResource(R.string.qr_template_error)
        },
        onDismiss = {
            revealedFields.clear()
            activeFieldMenu = null
            onDismiss()
        },
        sheetTestTag = "content_block_detail_sheet",
        qrErrorRes = R.string.content_block_qr_error,
        persistFormatEnumOnly = false,
        showSaveAction = true,
        onPauseHideSecrets = {
            revealedFields.clear()
            activeFieldMenu = null
        },
        extraContent = if (displayKeys.isNotEmpty()) {
            { tonalPanelColor ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    displayKeys.forEachIndexed { index, key ->
                        val rawValue = block.value(key)
                        val label = stringResource(fieldLabel(key))
                        val isSecret = secretField(key)
                        val revealed = revealedFields[key] == true
                        val shape = entryGroupShape(index, displayKeys.size)
                        val revealMotion = if (isSecret) {
                            rememberSecretRevealMotion(expanded = revealed, stateKey = "${stored.token}:$key")
                        } else {
                            null
                        }

                        Surface(
                            color = tonalPanelColor,
                            shape = shape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .touchFieldMenuTrigger(
                                    label = label,
                                    onOpen = { anchor -> activeFieldMenu = key to anchor },
                                )
                                .testTag("block_detail_$key"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (isSecret && revealMotion != null) {
                                    ExpandableSecretSlot(
                                        revealed = revealed,
                                        motion = revealMotion,
                                        stateKey = "${stored.token}:$key",
                                        collapsedContent = {
                                            SingleLineSecretMaskText(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        },
                                        expandedContent = {
                                            Text(
                                                text = rawValue,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    textDirection = TextDirection.Ltr,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        },
                                    )
                                } else {
                                    Text(
                                        text = rawValue,
                                        maxLines = if (revealed) Int.MAX_VALUE else 4,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                activeFieldMenu?.let { (key, anchor) ->
                    val rawValue = block.value(key)
                    val label = stringResource(fieldLabel(key))
                    val revealed = revealedFields[key] == true
                    val copyLabel = stringResource(R.string.copy)
                    val toggleLabel = stringResource(if (revealed) R.string.hide_password else R.string.show_password)

                    TouchFieldMenu(
                        anchor = anchor,
                        title = label,
                        groups = listOf(
                            listOf(
                                FieldMenuAction(
                                    id = "copy",
                                    label = copyLabel,
                                    icon = MonicaIcons.Action.copy,
                                    onClick = {
                                        ClipboardUtils.copyToClipboard(context, rawValue, label, sensitive = true)
                                        Toast.makeText(
                                            context,
                                            screenStrings.get(R.string.copied, label),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                ),
                            ),
                            listOf(
                                FieldMenuAction(
                                    id = "toggle_visibility",
                                    label = toggleLabel,
                                    icon = if (revealed) {
                                        MonicaIcons.Security.visibilityOff
                                    } else {
                                        MonicaIcons.Security.visibility
                                    },
                                    onClick = { revealedFields[key] = !revealed },
                                ),
                            ),
                        ),
                        onDismiss = { activeFieldMenu = null },
                    )
                }
            }
        } else {
            null
        },
    )
}
