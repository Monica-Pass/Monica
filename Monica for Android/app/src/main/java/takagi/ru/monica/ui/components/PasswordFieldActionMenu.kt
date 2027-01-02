/*
 * Reusable field action menu for sensitive detail pages.
 *
 * Password detail fields reuse the same actions in several places: copy, large
 * text display, QR display, sharing, Send draft creation, and optional secret
 * visibility toggles. Keeping this component separate prevents detail screens
 * from accumulating repeated field-action UI logic.
 */

package takagi.ru.monica.ui.components

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.DialogProperties
import com.journeyapps.barcodescanner.BarcodeEncoder
import takagi.ru.monica.R
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.icons.MonicaIcons
import takagi.ru.monica.utils.ClipboardUtils

@Stable
class PasswordFieldActionMenuState {
    var expanded by mutableStateOf(false)
    internal var showLargeDisplay by mutableStateOf(false)
    internal var showBarcode by mutableStateOf(false)

    internal var windowAnchor by mutableStateOf<IntOffset?>(null)

    fun open() { openAt(null as IntOffset?) }

    fun openAt(position: Offset?) {
        openAt(position?.round())
    }

    internal fun openAt(anchor: IntOffset?) {
        windowAnchor = anchor
        expanded = true
    }

    fun dismiss() {
        expanded = false
        windowAnchor = null
    }

    companion object {
        // Persist only non-secret modal page booleans; never persist secret values or stale touch anchors.
        val Saver = listSaver<PasswordFieldActionMenuState, Boolean>(
            save = { listOf(it.showLargeDisplay, it.showBarcode) },
            restore = { values ->
                PasswordFieldActionMenuState().apply {
                    showLargeDisplay = values[0]
                    showBarcode = values[1]
                }
            },
        )
    }
}

@Composable
fun rememberPasswordFieldActionMenuState(): PasswordFieldActionMenuState {
    return rememberSaveable(saver = PasswordFieldActionMenuState.Saver) { PasswordFieldActionMenuState() }
}

@Composable
fun PasswordFieldActionMenuButton(
    state: PasswordFieldActionMenuState,
    label: String,
    value: String,
    displayValue: String,
    context: Context,
    includeVisibilityToggle: Boolean = false,
    isVisible: Boolean = true,
    onToggleVisibility: (() -> Unit)? = null,
    onCreateSend: ((title: String, text: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    onCopy: (() -> Unit)? = null,
) {
    val pressLocation = rememberTouchPressLocation()
    Box(modifier = modifier.observeWindowTouchPoint(pressLocation)) {
        IconButton(onClick = { state.openAt(pressLocation.resolveAnchor()) }) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.field_action_more),
                modifier = Modifier.size(iconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        PasswordFieldActionDropdown(
            state = state,
            label = label,
            value = value,
            context = context,
            includeVisibilityToggle = includeVisibilityToggle,
            isVisible = isVisible,
            onToggleVisibility = onToggleVisibility,
            onCreateSend = onCreateSend,
            onCopy = onCopy,
        )
    }

    PasswordFieldActionDialogs(state = state, label = label, value = value, context = context, onCopy = onCopy)
}

@Composable
fun PasswordFieldActionMenuHost(
    state: PasswordFieldActionMenuState,
    label: String,
    value: String,
    displayValue: String,
    context: Context,
    includeVisibilityToggle: Boolean = false,
    isVisible: Boolean = true,
    onToggleVisibility: (() -> Unit)? = null,
    onCreateSend: ((title: String, text: String) -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
) {
    PasswordFieldActionDropdown(
        state = state,
        label = label,
        value = value,
        context = context,
        includeVisibilityToggle = includeVisibilityToggle,
        isVisible = isVisible,
        onToggleVisibility = onToggleVisibility,
        onCreateSend = onCreateSend,
        onCopy = onCopy,
    )
    PasswordFieldActionDialogs(state = state, label = label, value = value, context = context, onCopy = onCopy)
}

@Composable
private fun PasswordFieldActionDialogs(
    state: PasswordFieldActionMenuState,
    label: String,
    value: String,
    context: Context,
    onCopy: (() -> Unit)? = null,
) {
    if (state.showLargeDisplay) {
        LargeFieldValueDialog(
            label = label,
            value = value,
            context = context,
            onDismiss = { state.showLargeDisplay = false },
            onCopy = onCopy,
        )
    }

    if (state.showBarcode) {
        FieldBarcodePage(
            label = label,
            value = value,
            onDismiss = { state.showBarcode = false },
        )
    }
}

@Composable
private fun PasswordFieldActionDropdown(
    state: PasswordFieldActionMenuState,
    label: String,
    value: String,
    context: Context,
    includeVisibilityToggle: Boolean,
    isVisible: Boolean,
    onToggleVisibility: (() -> Unit)?,
    onCreateSend: ((title: String, text: String) -> Unit)?,
    onCopy: (() -> Unit)? = null,
) {
    if (!state.expanded) return

    val copyLabel = stringResource(R.string.copy)
    val visibilityLabel = stringResource(if (isVisible) R.string.hide_password else R.string.show_password)
    val largeLabel = stringResource(R.string.field_action_show_large)
    val barcodeLabel = stringResource(R.string.field_action_show_barcode)
    val sendLabel = stringResource(R.string.send_create_title)
    val shareLabel = stringResource(R.string.share)

    val primaryGroup = listOf(
        FieldMenuAction(
            id = "copy",
            label = copyLabel,
            icon = MonicaIcons.Action.copy,
            onClick = {
                if (onCopy != null) onCopy() else copyPasswordDetailFieldValue(context, label, value)
            },
        ),
    )

    val displayGroup = buildList {
        if (includeVisibilityToggle && onToggleVisibility != null) {
            add(
                FieldMenuAction(
                    id = "visibility",
                    label = visibilityLabel,
                    icon = if (isVisible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                    onClick = onToggleVisibility,
                ),
            )
        }
        add(
            FieldMenuAction(
                id = "large",
                label = largeLabel,
                icon = Icons.Default.TextFields,
                onClick = { state.showLargeDisplay = true },
            ),
        )
        add(
            FieldMenuAction(
                id = "barcode",
                label = barcodeLabel,
                icon = Icons.Default.QrCode2,
                onClick = { state.showBarcode = true },
            ),
        )
    }

    val shareGroup = buildList {
        if (onCreateSend != null) {
            add(
                FieldMenuAction(
                    id = "send",
                    label = sendLabel,
                    icon = Icons.AutoMirrored.Filled.Send,
                    onClick = { onCreateSend(label, value) },
                ),
            )
        }
        add(
            FieldMenuAction(
                id = "share",
                label = shareLabel,
                icon = Icons.Default.Share,
                onClick = { sharePasswordDetailFieldValue(context, label, value) },
            ),
        )
    }

    TouchFieldMenu(
        anchor = state.windowAnchor,
        title = label,
        groups = listOf(primaryGroup, displayGroup, shareGroup),
        onDismiss = { state.dismiss() },
    )
}

@Composable
private fun LargeFieldValueDialog(
    label: String,
    value: String,
    context: Context,
    onDismiss: () -> Unit,
    onCopy: (() -> Unit)? = null,
) {
    SecretLifecycleLockGuard(active = true, sessionKey = label, onClear = onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = rememberOverlaySecurePolicy()),
        title = { Text(label) },
        text = {
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(scrollState),
            ) {
                SelectionContainer {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
        dismissButton = {
            TextButton(onClick = hapticClick { if (onCopy != null) onCopy() else copyPasswordDetailFieldValue(context, label, value) }) {
                Text(stringResource(R.string.copy))
            }
        },
    )
}

internal data class FieldBarcodeRender(
    val bitmap: android.graphics.Bitmap? = null,
    val loading: Boolean = false,
    val needsWiderScreen: Boolean = false,
)

internal fun encodeFieldBarcode(value: String, format: FieldBarcodeFormat, availableWidth: Int): FieldBarcodeRender =
    runCatching {
        val isQr = format == FieldBarcodeFormat.QR_CODE
        val matrix = createFieldBarcodeMatrix(value, format, if (isQr) 720 else availableWidth, if (isQr) 720 else 360)
        if (!isQr && matrix.width > availableWidth) {
            FieldBarcodeRender(needsWiderScreen = true)
        } else {
            FieldBarcodeRender(bitmap = BarcodeEncoder().createBitmap(matrix))
        }
    }.getOrElse { FieldBarcodeRender() }

@Composable
internal fun FieldBarcodePage(
    label: String,
    value: String,
    onDismiss: () -> Unit,
) {
    val hasQrTemplateAction = LocalQrTemplateActions.current != null
    CodeViewerBottomSheet(
        sessionKey = label,
        title = label,
        value = value,
        onDismiss = onDismiss,
        sheetTestTag = "field_barcode_sheet",
        qrErrorRes = R.string.field_action_barcode_failed,
        imageContentDescriptionOverride = stringResource(R.string.field_action_show_barcode),
        barcodeHeightPxOverride = 360,
        persistFormatEnumOnly = true,
        showSaveAction = true,
        extraContent = if (hasQrTemplateAction) {
            { QrTemplateEntryButton() }
        } else {
            null
        },
    )
}

fun copyPasswordDetailFieldValue(context: Context, label: String, value: String, sensitive: Boolean = true) {
    ClipboardUtils.copyToClipboard(context, value, label, sensitive = sensitive)
    Toast.makeText(context, context.getString(R.string.copied, label), Toast.LENGTH_SHORT).show()
}

private fun sharePasswordDetailFieldValue(context: Context, label: String, value: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, label)
        putExtra(Intent.EXTRA_TEXT, value)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
}
