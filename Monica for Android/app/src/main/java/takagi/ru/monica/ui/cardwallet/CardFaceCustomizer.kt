package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardFaceAttachment
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.MonicaSlider
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable

data class CardFaceEditResult(
    val config: CardFaceConfig?,
    val imageBytes: ByteArray?,
    val previewBitmap: Bitmap?
)

// Saved attachments have opaque names. Only mark a source when the editor knows its origin.
private sealed interface ArtworkOrigin {
    data object Local : ArtworkOrigin
    data object Subscription : ArtworkOrigin
    data class BuiltIn(val template: WalletFaceTemplate?) : ArtworkOrigin
}

private data class PendingArtwork(val bitmap: Bitmap, val origin: ArtworkOrigin)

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
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(initialConfig ?: CardFaceConfig()) }
    var tab by remember { mutableStateOf(FaceTab.Design) }
    var preview by remember { mutableStateOf(initialBitmap) }
    var preparedBytes by remember { mutableStateOf(initialImageBytes?.copyOf()) }
    var cropSource by remember { mutableStateOf<PendingArtwork?>(null) }
    var imageOrigin by remember { mutableStateOf<ArtworkOrigin?>(null) }
    var showSubscriptions by remember { mutableStateOf(false) }
    // Compose may retain a bitmap in a submitted frame; let GC release crop sources.
    var isProcessing by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<Int?>(null) }
    val currentBytes by rememberUpdatedState(preparedBytes)
    DisposableEffect(Unit) { onDispose { currentBytes?.fill(0) } }
    LaunchedEffect(initialBitmap) {
        if (preparedBytes == null && config.imageAttachmentName != null && config.imageAttachmentName == initialConfig?.imageAttachmentName) preview = initialBitmap
    }
    fun setArtwork(artwork: PendingArtwork?, bytes: ByteArray? = null, autoMatch: Boolean = false) {
        preparedBytes?.fill(0)
        preparedBytes = bytes
        preview = artwork?.bitmap
        imageOrigin = artwork?.origin
        config = config.copy(
            imageAttachmentName = artwork?.let { CardFaceAttachment.newFileName() },
            autoMatch = autoMatch
        )
        imageError = null
    }

    fun prepareImage(bitmap: Bitmap, region: CardCropGeometry, onPrepared: (CardFaceImageProcessor.Prepared) -> Unit) {
        if (isSaving || isProcessing || !imageSelectionAllowed) return
        imageError = null
        isProcessing = true
        scope.launch {
            try {
                CardFaceImageProcessor.crop(bitmap, region)
                    .onSuccess(onPrepared)
                    .onFailure { imageError = R.string.card_face_image_invalid }
            } finally {
                isProcessing = false
            }
        }
    }

    fun applyChanges() {
        val bitmap = preview
        if (imageOrigin is ArtworkOrigin.BuiltIn && bitmap != null) {
            // Preview templates immediately and encode only the final selection.
            prepareImage(bitmap, CardCropGeometry.centered(bitmap.width, bitmap.height)) { prepared ->
                onApply(CardFaceEditResult(config, prepared.bytes, prepared.preview))
            }
        } else {
            // The editor owns its buffer; the caller receives an independent copy.
            onApply(CardFaceEditResult(config, preparedBytes?.copyOf(), bitmap))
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
                    cropSource = PendingArtwork(prepared, ArtworkOrigin.Local)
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
                CardFaceCropper(source.bitmap, isProcessing, imageError,
                    onCancel = { cropSource = null },
                    onConfirm = { region ->
                        prepareImage(source.bitmap, region) { prepared ->
                            setArtwork(source.copy(bitmap = prepared.preview), prepared.bytes)
                            cropSource = null
                        }
                    })
            } else Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(stringResource(R.string.card_face_customize), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss, enabled = !isProcessing && !isSaving) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                            }
                        },
                        actions = {
                            Button(
                                onClick = ::applyChanges,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier.padding(end = 8.dp),
                                enabled = !isProcessing && !isSaving
                            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.SemiBold) }
                        }
                    )
                }
            ) { padding ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.TopCenter) {
                    val compact = maxHeight < 470.dp || LocalDensity.current.fontScale > 1.6f
                    val scroll = rememberScrollState()
                    val editable = !isSaving && !isProcessing
                    val width = minOf(maxWidth, if (compact) 320.dp else maxHeight * .67f, 520.dp)
                    Column(Modifier.widthIn(max = 520.dp).fillMaxSize()
                        .then(if (compact) Modifier.verticalScroll(scroll) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(10.dp))
                        CardFaceArtwork(
                            previewData = previewData.copy(title = title, config = config),
                            bitmap = preview,
                            displayMode = config.displayMode,
                            showBrandIcon = config.showBrandIcon,
                            modifier = Modifier.width(width).aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO),
                        )
                        Spacer(Modifier.height(16.dp))
                        FaceTabs(tab, this@BoxWithConstraints.maxWidth >= 322.dp && LocalDensity.current.fontScale <= 1.15f) { tab = it }
                        key(tab) {
                            Column(Modifier.fillMaxWidth().then(if (compact) Modifier else Modifier.weight(1f)
                                .verticalScroll(rememberScrollState())).padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                when (tab) {
                                    FaceTab.Design -> {
                                        val canSelect = imageSelectionAllowed && editable
                                        val active = when {
                                            config.autoMatch -> null
                                            config.imageAttachmentName == null -> ArtworkOrigin.BuiltIn(null)
                                            else -> imageOrigin
                                        }
                                        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                                            FaceFieldSwitch(R.string.card_style_match, config.autoMatch, editable) {
                                                config = config.copy(autoMatch = it)
                                                imageError = null
                                            }
                                        }
                                        BuiltInDesigns(active, canSelect) { setArtwork(it) }
                                        Spacer(Modifier.height(10.dp))
                                        ArtworkSource(Icons.Rounded.Subscriptions, R.string.image_sources_choose, null,
                                            first = true, enabled = canSelect, active = active == ArtworkOrigin.Subscription) {
                                            showSubscriptions = true
                                        }
                                        val choose = if (config.imageAttachmentName == null) R.string.card_face_choose_image
                                            else R.string.card_face_replace_image
                                        ArtworkSource(Icons.Rounded.AddPhotoAlternate, choose, R.string.card_face_image_hint,
                                            first = false, enabled = canSelect, active = active == ArtworkOrigin.Local) {
                                            picker.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
                                        }
                                        if (isProcessing) Text(stringResource(R.string.card_face_processing))
                                        imageError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                                        if (!imageSelectionAllowed && !imageSelectionWarning.isNullOrBlank()) {
                                            Text(imageSelectionWarning, color = MaterialTheme.colorScheme.error)
                                        }
                                        if (config.imageAttachmentName != null) {
                                            TextButton(onClick = { setArtwork(null, autoMatch = config.autoMatch) }, enabled = editable,
                                                modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                                Icon(Icons.Default.DeleteOutline, null, Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(R.string.card_face_remove))
                                            }
                                        }
                                    }
                                    FaceTab.Effects -> {
                                        EffectSlider(R.string.card_style_brightness, Icons.Rounded.Brightness6,
                                            config.brightness, 50f..150f, true, editable, locale) { config = config.copy(brightness = it) }
                                        EffectSlider(R.string.card_style_blur, Icons.Rounded.BlurOn,
                                            config.blur, 0f..100f, false, editable, locale) { config = config.copy(blur = it) }
                                        TextButton(enabled = editable, onClick = { config = config.copy(brightness = 100, blur = 0) }) {
                                            Text(stringResource(R.string.card_style_reset_effects))
                                        }
                                    }
                                    FaceTab.Info -> FaceInformation(previewData, config, editable, locale) { config = it }
                                }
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
            onSelect = { bitmap ->
                cropSource = PendingArtwork(bitmap, ArtworkOrigin.Subscription)
                imageError = null
                showSubscriptions = false
            }
        )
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

private val builtInTemplates = listOf<WalletFaceTemplate?>(null) + WalletFaceTemplate.entries.sortedBy { it.icon != null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuiltInDesigns(active: ArtworkOrigin?, enabled: Boolean, onSelect: (PendingArtwork?) -> Unit) {
    var showAll by remember { mutableStateOf(false) }
    val strip = rememberLazyListState()
    val motion = LocalExpansionAnimationsEnabled.current
    val selectedIndex = if (active is ArtworkOrigin.BuiltIn) builtInTemplates.indexOf(active.template) else -1
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        val layout = strip.layoutInfo
        val tile = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        if (tile == null) {
            strip.scrollToItem(selectedIndex)
        } else if (tile.offset < layout.viewportStartOffset || tile.offset + tile.size > layout.viewportEndOffset) {
            if (motion) strip.animateScrollToItem(selectedIndex) else strip.scrollToItem(selectedIndex)
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button) { showAll = true }
            .heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.card_face_templates), Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.vault_overview_view_all), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tileWidth = (maxWidth - 16.dp) / 3
        LazyRow(Modifier.fillMaxWidth().selectableGroup(), state = strip,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(builtInTemplates.size) { index ->
                val template = builtInTemplates[index]
                TemplateTile(template, selectedIndex == index, enabled,
                    Modifier.width(tileWidth).testTag("wallet_template_strip_${template?.ordinal ?: "solid"}"), onSelect)
            }
        }
    }
    if (showAll) {
        // Keep the gallery stationary so only its list handles vertical gestures.
        ModalBottomSheet(
            onDismissRequest = { showAll = false },
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
            sheetGesturesEnabled = false,
            dragHandle = null,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.card_face_templates), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { showAll = false }, modifier = Modifier.testTag("wallet_template_close")) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                builtInTemplates.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { template ->
                            TemplateTile(template, active == ArtworkOrigin.BuiltIn(template), enabled,
                                Modifier.weight(1f).testTag("wallet_template_${template?.ordinal ?: "solid"}"),
                                onDismiss = { showAll = false }, onSelect = onSelect)
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateTile(
    template: WalletFaceTemplate?, active: Boolean, enabled: Boolean, modifier: Modifier,
    onSelect: (PendingArtwork?) -> Unit, onDismiss: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val direction = LocalLayoutDirection.current
    val painter = template?.icon?.let { rememberVectorPainter(it) }
    val label = if (template == null) stringResource(R.string.default_label)
        else stringResource(R.string.card_face_template_number, template.ordinal + 1)
    val shape = RoundedCornerShape(15.dp)
    Box(modifier.aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO).clip(shape)
        .selectable(active, enabled = enabled, role = Role.RadioButton, onClick = hapticClick {
            if (!active) {
                onSelect(template?.let { PendingArtwork(it.render(painter, direction), ArtworkOrigin.BuiltIn(it)) })
            }
            onDismiss()
        })
        .semantics { contentDescription = label }
        .then(if (active) Modifier.border(2.dp, colors.primary, shape) else Modifier).padding(4.dp)) {
        val background = Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp))
        if (template == null) Box(background.background(colors.surfaceContainerHighest))
        else template.Background(background)
        if (active) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.BottomEnd).padding(5.dp)
            .background(colors.primary, CircleShape).size(22.dp).padding(3.dp), colors.onPrimary)
    }
}

private enum class FaceTab(val title: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Design(R.string.card_style_artwork, Icons.Rounded.Palette),
    Effects(R.string.card_style_effects, Icons.Rounded.BlurOn),
    Info(R.string.card_style_content, Icons.Rounded.Tune)
}

@Composable
private fun FaceTabs(tab: FaceTab, showTabIcons: Boolean, select: (FaceTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        FaceTab.entries.forEach { item ->
            val active = tab == item
            val ink = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
            val start = if (item == FaceTab.Design) 28.dp else 6.dp
            val end = if (item == FaceTab.Info) 28.dp else 6.dp
            val shape = RoundedCornerShape(start, end, end, start)
            Row(Modifier.weight(1f).fillMaxHeight().clip(shape)
                .background(if (active) colors.primaryContainer else colors.surfaceContainerHigh)
                .selectable(active, role = Role.Tab) { select(item) }
                .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                if (showTabIcons) {
                    Icon(item.icon, null, Modifier.size(18.dp), ink)
                }
                Text(stringResource(item.title), color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun FaceInformation(
    previewData: CardFacePreviewData, current: CardFaceConfig, editable: Boolean, locale: java.util.Locale,
    update: (CardFaceConfig) -> Unit,
) {
    val choices = listOf(
        stringResource(R.string.card_face_display_all),
        stringResource(R.string.card_face_display_identifier, previewData.identifierLabel),
        stringResource(R.string.card_face_display_hidden),
    )
    FaceChoices(choices, current.displayMode.ordinal, editable) {
        update(current.copy(displayMode = CardFaceDisplayMode.entries[it]))
    }
    if (current.displayMode != CardFaceDisplayMode.HIDDEN) {
        Spacer(Modifier.height(8.dp))
        FaceLayoutPicker(previewData, current.layout, editable) { update(current.copy(layout = it)) }
        Text(stringResource(R.string.card_style_font), Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        EffectSlider(R.string.card_style_weight, Icons.Rounded.FormatBold, current.weight, 300f..900f,
            first = true, enabled = editable, locale = locale, steps = 11, percentage = false) { update(current.copy(weight = it)) }
        EffectSlider(R.string.card_style_width, Icons.Rounded.SwapHoriz, current.width, 50f..150f,
            first = false, enabled = editable, locale = locale, steps = 9) { update(current.copy(width = it)) }
        Spacer(Modifier.height(10.dp))
    }
    if (current.displayMode == CardFaceDisplayMode.ALL) {
        val bank = previewData.icon == Icons.Default.CreditCard
        val address = previewData.icon == Icons.Default.Home
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            if (previewData.subtitle.isNotBlank()) {
                val label = when {
                    bank -> R.string.bank_name
                    address -> R.string.full_name
                    else -> R.string.issued_by
                }
                FaceFieldSwitch(label, !current.hideSubtitle, editable) {
                    update(current.copy(hideSubtitle = !it))
                }
            }
            if (previewData.footerStart.isNotBlank()) {
                val label = when {
                    bank -> R.string.cardholder_name
                    address -> R.string.city
                    else -> R.string.full_name
                }
                FaceFieldSwitch(label, !current.hideFooterStart, editable) {
                    update(current.copy(hideFooterStart = !it))
                }
            }
            if (previewData.footerEnd.isNotBlank()) {
                val label = when {
                    address -> R.string.postal_code
                    previewData.hasServiceNumber -> R.string.wallet_pass_service
                    else -> R.string.expiry_date
                }
                FaceFieldSwitch(label, !current.hideFooterEnd, editable) {
                    update(current.copy(hideFooterEnd = !it))
                }
            }
        }
    }
    if (previewData.brand != null) {
        val showBrand = current.showBrandIcon && current.displayMode != CardFaceDisplayMode.HIDDEN
        val enabled = editable && current.displayMode != CardFaceDisplayMode.HIDDEN
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .hapticSwitchToggleable(
                        value = showBrand,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = { update(current.copy(showBrandIcon = it)) }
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
}

private fun faceGroupShape(first: Boolean) = RoundedCornerShape(
    topStart = if (first) 22.dp else 6.dp, topEnd = if (first) 22.dp else 6.dp,
    bottomStart = if (first) 6.dp else 22.dp, bottomEnd = if (first) 6.dp else 22.dp,
)

@Composable
private fun EffectSlider(
    title: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, value: Int,
    range: ClosedFloatingPointRange<Float>, first: Boolean, enabled: Boolean, locale: java.util.Locale,
    steps: Int = 0, percentage: Boolean = true,
    change: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(title)
    val display = if (percentage) java.text.NumberFormat.getPercentInstance(locale).format(value / 100.0)
        else java.text.NumberFormat.getIntegerInstance(locale).format(value)
    Column(Modifier.fillMaxWidth().clip(faceGroupShape(first)).background(colors.surfaceContainer)
        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, Modifier.size(22.dp), colors.primary)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(display, color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
        MonicaSlider(enabled = enabled, value = value.toFloat(), onValueChange = { change(it.roundToInt()) }, valueRange = range, steps = steps,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label; stateDescription = display })
    }
}

@Composable
private fun ArtworkSource(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, hint: Int?,
    first: Boolean, enabled: Boolean, active: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(faceGroupShape(first)).background(colors.surfaceContainer)
        .semantics { selected = active }
        .clickable(enabled = enabled, onClick = onClick)
        .heightIn(min = 66.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(if (first) colors.tertiaryContainer else colors.secondaryContainer,
            if (first) CircleShape else RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp), if (first) colors.onTertiaryContainer else colors.onSecondaryContainer)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (active) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), colors.primary)
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), colors.onSurfaceVariant)
    }
}

@Composable
private fun FaceChoices(labels: List<String>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val motion = LocalExpansionAnimationsEnabled.current
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Icons.Rounded.CreditCard, Icons.Rounded.Pin, Icons.Rounded.Image).forEachIndexed { index, icon ->
            val active = index == selected
            val weight by animateFloatAsState(
                if (active) 1.12f else .94f,
                if (motion) spring(.8f, 380f) else snap(), label = "choice width",
            )
            val radius by animateDpAsState(
                if (active) 22.dp else 6.dp,
                if (motion) spring(.8f, 380f) else snap(), label = "choice corner",
            )
            val start = if (index == 0) 22.dp else radius
            val end = if (index == labels.lastIndex) 22.dp else radius
            Column(
                modifier = Modifier.weight(weight).fillMaxHeight().clip(RoundedCornerShape(start, end, end, start))
                    .background(if (active) colors.primaryContainer else colors.surfaceContainer)
                    .selectable(active, enabled = enabled, role = Role.RadioButton) { onSelect(index) }
                    .padding(vertical = 10.dp, horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val ink = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
                Icon(icon, null, Modifier.size(21.dp), ink)
                Text(labels[index], style = MaterialTheme.typography.labelLarge, color = ink, textAlign = TextAlign.Center)
            }
        }
    }
}
