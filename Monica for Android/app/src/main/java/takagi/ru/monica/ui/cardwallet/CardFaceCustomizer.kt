package takagi.ru.monica.ui.cardwallet

import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardFaceAttachment
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.ui.components.BankCardShape

data class CardFaceEditResult(
    val config: CardFaceConfig?,
    val imageBytes: ByteArray?,
    val previewBitmap: Bitmap?
)

@Composable
fun CardFaceCustomizer(
    title: String,
    cardData: BankCardData,
    initialConfig: CardFaceConfig?,
    initialBitmap: Bitmap?,
    initialImageBytes: ByteArray? = null,
    imageSelectionAllowed: Boolean,
    imageSelectionWarning: String?,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (CardFaceEditResult) -> Unit
) = CardFaceCustomizer(
    title = title,
    previewData = bankCardFacePreviewData(title, cardData),
    initialConfig = initialConfig,
    initialBitmap = initialBitmap,
    initialImageBytes = initialImageBytes,
    imageSelectionAllowed = imageSelectionAllowed,
    imageSelectionWarning = imageSelectionWarning,
    isSaving = isSaving,
    onDismiss = onDismiss,
    onApply = onApply
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardFaceCustomizer(
    title: String,
    previewData: CardFacePreviewData,
    initialConfig: CardFaceConfig?,
    initialBitmap: Bitmap?,
    initialImageBytes: ByteArray? = null,
    imageSelectionAllowed: Boolean = true,
    imageSelectionWarning: String? = null,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (CardFaceEditResult) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(initialConfig) }
    var preview by remember { mutableStateOf(initialBitmap) }
    var preparedBytes by remember { mutableStateOf(initialImageBytes?.copyOf()) }
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var showSubscriptions by remember { mutableStateOf(false) }
    // Compose may retain a bitmap in a submitted frame; let GC release crop sources.
    var isProcessing by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<Int?>(null) }
    val currentBytes by rememberUpdatedState(preparedBytes)
    DisposableEffect(Unit) { onDispose { currentBytes?.fill(0) } }
    LaunchedEffect(initialBitmap) {
        if (preparedBytes == null && config != null && config?.imageAttachmentName == initialConfig?.imageAttachmentName) preview = initialBitmap
    }
    fun removeImage() {
        preparedBytes?.fill(0)
        preparedBytes = null
        preview = null
        config = null
        imageError = null
    }
    var showTemplates by remember { mutableStateOf(false) }
    var stackPreview by remember { mutableStateOf(false) }

    fun prepareImage(source: Bitmap, region: CardCropGeometry) {
        if (isSaving || isProcessing || !imageSelectionAllowed) return
        imageError = null
        isProcessing = true
        scope.launch {
            try {
                CardFaceImageProcessor.crop(source, region).onSuccess { prepared ->
                    preparedBytes?.fill(0)
                    preparedBytes = prepared.bytes
                    preview = prepared.preview
                    val fileName = CardFaceAttachment.newFileName()
                    config = config?.copy(imageAttachmentName = fileName) ?: CardFaceConfig(fileName)
                    cropSource = null
                    showTemplates = false
                }.onFailure { imageError = R.string.card_face_image_invalid }
            } finally {
                isProcessing = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isProcessing = true
        imageError = null
        scope.launch {
            try {
                val result = CardFaceImageProcessor.decode(context, uri)
                val prepared = result.getOrNull()
                if (prepared == null) {
                    imageError = when ((result.exceptionOrNull() as? CardFaceImageProcessor.ImportException)?.reason) {
                        CardFaceImageProcessor.Failure.UNREADABLE -> R.string.card_face_image_unreadable
                        CardFaceImageProcessor.Failure.TOO_LARGE -> R.string.card_face_image_too_large
                        CardFaceImageProcessor.Failure.UNSUPPORTED -> R.string.card_face_image_unsupported
                        else -> R.string.card_face_image_invalid
                    }
                } else {
                    cropSource = prepared
                }
            } finally {
                isProcessing = false
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isProcessing && !isSaving) {
                val source = cropSource
                if (source != null) { cropSource = null } else onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val source = cropSource
            if (source != null) {
                CardFaceCropper(source, isProcessing, imageError,
                    onCancel = { cropSource = null },
                    onConfirm = { region -> prepareImage(source, region) })
            } else Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.card_face_customize)) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss, enabled = !isProcessing && !isSaving) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                            }
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    // The editor owns its buffer; the caller receives an independent copy.
                                    onApply(CardFaceEditResult(config, preparedBytes?.copyOf(), preview))
                                },
                                enabled = !isProcessing && !isSaving
                            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.SemiBold) }
                        }
                    )
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO)
                            .clip(BankCardShape)) {
                            CardFaceArtwork(
                                previewData = previewData.copy(title = title, config = config),
                                bitmap = preview,
                                displayMode = config?.displayMode ?: CardFaceDisplayMode.ALL,
                                showBrandIcon = config?.showBrandIcon ?: true,
                                modifier = Modifier.fillMaxSize(),
                                reservedTopEndWidth = 44.dp,
                            )
                            if (stackPreview) {
                                WalletFaceTemplate.Transit.Background(
                                    Modifier.fillMaxSize().offset(y = 52.dp).clip(BankCardShape)
                                )
                            }
                            FilledTonalIconToggleButton(
                                checked = stackPreview,
                                onCheckedChange = { stackPreview = it },
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                            ) { Icon(Icons.Default.Layers, stringResource(R.string.card_face_stack_preview)) }
                        }
                        val canSelect = imageSelectionAllowed && !isProcessing && !isSaving
                        FilledTonalButton(
                            onClick = { showTemplates = !showTemplates },
                            enabled = canSelect,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.card_face_templates)) }
                        if (showTemplates) {
                            TemplateGrid(canSelect) { bitmap ->
                                prepareImage(bitmap, CardCropGeometry.centered(bitmap.width, bitmap.height))
                            }
                        }
                        FilledTonalButton(onClick = { showSubscriptions = true },
                            enabled = imageSelectionAllowed && !isProcessing && !isSaving,
                            modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Image, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.image_sources_choose))
                        }
                        FilledTonalButton(
                            onClick = { picker.launch(arrayOf("image/jpeg", "image/png", "image/webp")) },
                            enabled = imageSelectionAllowed && !isProcessing && !isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isProcessing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Image, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(
                                if (isProcessing) R.string.card_face_processing
                                else if (config == null) R.string.card_face_choose_image
                                else R.string.card_face_replace_image
                            ))
                        }
                        Text(
                            stringResource(R.string.card_face_image_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        imageError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                        if (!imageSelectionAllowed && !imageSelectionWarning.isNullOrBlank()) {
                            Text(imageSelectionWarning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        config?.let { current ->
                            Text(stringResource(R.string.card_face_display_title), style = MaterialTheme.typography.titleSmall)
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                Column(Modifier.selectableGroup()) {
                                    DisplayModeOption(
                                        current.displayMode == CardFaceDisplayMode.ALL,
                                        stringResource(R.string.card_face_display_all),
                                        stringResource(R.string.card_face_display_all_description),
                                        !isProcessing && !isSaving
                                    ) { config = current.copy(displayMode = CardFaceDisplayMode.ALL) }
                                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                    DisplayModeOption(
                                        current.displayMode == CardFaceDisplayMode.CARD_NUMBER_ONLY,
                                        stringResource(R.string.card_face_display_identifier, previewData.identifierLabel),
                                        stringResource(R.string.card_face_display_identifier_description, previewData.identifierLabel),
                                        !isProcessing && !isSaving
                                    ) { config = current.copy(displayMode = CardFaceDisplayMode.CARD_NUMBER_ONLY) }
                                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                    DisplayModeOption(
                                        current.displayMode == CardFaceDisplayMode.HIDDEN,
                                        stringResource(R.string.card_face_display_hidden),
                                        stringResource(R.string.card_face_display_hidden_description),
                                        !isProcessing && !isSaving
                                    ) { config = current.copy(displayMode = CardFaceDisplayMode.HIDDEN) }
                                }
                            }
                            if (current.displayMode == CardFaceDisplayMode.ALL) {
                                val bank = previewData.icon == Icons.Default.CreditCard
                                val address = previewData.icon == Icons.Default.Home
                                val enabled = !isSaving && !isProcessing
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                    if (previewData.subtitle.isNotBlank()) {
                                        val label = when {
                                            bank -> R.string.bank_name
                                            address -> R.string.full_name
                                            else -> R.string.issued_by
                                        }
                                        FaceFieldSwitch(label, !current.hideSubtitle, enabled) {
                                            config = current.copy(hideSubtitle = !it)
                                        }
                                    }
                                    if (previewData.footerStart.isNotBlank()) {
                                        val label = when {
                                            bank -> R.string.cardholder_name
                                            address -> R.string.city
                                            else -> R.string.full_name
                                        }
                                        FaceFieldSwitch(label, !current.hideFooterStart, enabled) {
                                            config = current.copy(hideFooterStart = !it)
                                        }
                                    }
                                    if (previewData.footerEnd.isNotBlank()) {
                                        val label = when {
                                            address -> R.string.postal_code
                                            previewData.hasServiceNumber -> R.string.wallet_pass_service
                                            else -> R.string.expiry_date
                                        }
                                        FaceFieldSwitch(label, !current.hideFooterEnd, enabled) {
                                            config = current.copy(hideFooterEnd = !it)
                                        }
                                    }
                                }
                            }
                            if (previewData.brand != null) {
                                val showBrand = current.showBrandIcon && current.displayMode != CardFaceDisplayMode.HIDDEN
                                val enabled = !isProcessing && !isSaving && current.displayMode != CardFaceDisplayMode.HIDDEN
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth()
                                            .hapticSwitchToggleable(
                                                value = showBrand,
                                                enabled = enabled,
                                                role = Role.Switch,
                                                onValueChange = { config = current.copy(showBrandIcon = it) }
                                            ).padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(R.string.card_face_show_brand), style = MaterialTheme.typography.bodyLarge)
                                            Text(
                                                stringResource(if (current.displayMode == CardFaceDisplayMode.HIDDEN)
                                                    R.string.card_face_brand_hidden_description else R.string.card_face_brand_description),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(checked = showBrand, onCheckedChange = null, enabled = enabled)
                                    }
                                }
                            }
                            TextButton(onClick = ::removeImage, enabled = !isProcessing && !isSaving, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Icon(Icons.Default.DeleteOutline, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.card_face_remove))
                            }
                        }
                    }
                }
            }
        }
    }
    if (showSubscriptions) {
        takagi.ru.monica.ui.images.ImageSubscriptionBrowser(
            initialKind = takagi.ru.monica.ui.images.ImageSourceKind.CARD,
            onDismiss = { showSubscriptions = false },
            onSelect = { bitmap -> cropSource = bitmap; imageError = null; showSubscriptions = false }
        )
    }
}

@Composable
private fun DisplayModeOption(
    selected: Boolean,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }


}

@Composable
private fun FaceFieldSwitch(label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().hapticSwitchToggleable(
            value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange,
        ).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun TemplateGrid(enabled: Boolean, onSelect: (Bitmap) -> Unit) {
    val direction = LocalLayoutDirection.current
    WalletFaceTemplate.entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { template ->
                val painter = template.icon?.let { rememberVectorPainter(it) }
                val label = stringResource(R.string.card_face_template_number, template.ordinal + 1)
                template.Background(
                    Modifier.weight(1f).aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO)
                        .clip(BankCardShape).semantics { contentDescription = label }
                        .testTag("wallet_template_${template.ordinal}")
                        .clickable(enabled = enabled) { onSelect(template.render(painter, direction)) }
                )
            }
        }
    }
}
