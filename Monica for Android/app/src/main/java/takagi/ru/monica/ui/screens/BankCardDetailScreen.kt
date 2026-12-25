package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import takagi.ru.monica.R
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.AttachmentError
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.ui.AttachmentsDetailSection
import takagi.ru.monica.bitwarden.BitwardenVaultPremiumStore
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.CardType
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.WalletEditorOrder
import takagi.ru.monica.data.model.WalletExpiry
import takagi.ru.monica.data.model.formatForDisplay
import takagi.ru.monica.data.model.toStorageTarget
import takagi.ru.monica.keepass.KeePassSecureItemPhotoAttachments
import takagi.ru.monica.ui.cardwallet.WalletDetailPull
import takagi.ru.monica.ui.cardwallet.CardFaceCustomizer
import takagi.ru.monica.ui.cardwallet.bankCardFacePreviewData
import takagi.ru.monica.ui.cardwallet.rememberCardFaceBitmap
import takagi.ru.monica.ui.cardwallet.walletExpiryHint
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import takagi.ru.monica.ui.components.ActionStripItem
import takagi.ru.monica.ui.components.ActionStrip
import takagi.ru.monica.ui.components.CustomFieldDisplayCard
import takagi.ru.monica.ui.components.EntryPaymentFormat
import takagi.ru.monica.ui.components.rememberEntryContentStyle
import takagi.ru.monica.util.ImageManager
import takagi.ru.monica.viewmodel.BankCardViewModel

private val BANK_CARD_DEFAULT_SECTION_ORDER = listOf(
    "billing",
    "extended",
    "name_parts",
    "custom",
    "notes",
    "photos",
    "attachments",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankCardDetailScreen(
    viewModel: BankCardViewModel,
    cardId: Long,
    onNavigateBack: () -> Unit,
    onEditCard: (Long) -> Unit,
    modifier: Modifier = Modifier,
    embeddedAccess: takagi.ru.monica.attachments.EmbeddedWalletAccess? = null
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val database = remember { PasswordDatabase.getDatabase(context) }
    val scrollState = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val allCards by viewModel.allCards.collectAsState(initial = emptyList())
    val bitwardenVaults by database.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())

    var cardItem by remember(cardId, embeddedAccess) { mutableStateOf<SecureItem?>(null) }
    var cardData by remember(cardId, embeddedAccess) { mutableStateOf<BankCardData?>(null) }
    var showDeleteDialog by remember(cardId, embeddedAccess) { mutableStateOf(false) }
    var showCardFaceCustomizer by remember(cardId, embeddedAccess) { mutableStateOf(false) }
    var isSavingCardFace by remember(cardId, embeddedAccess) { mutableStateOf(false) }

    // 图片相关状态
    var frontImageBitmap by remember(cardId, embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    var backImageBitmap by remember(cardId, embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    var fullScreenImage by remember(cardId, embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    val scope = rememberCoroutineScope()
    val imageManager = remember { ImageManager(context) }

    // Load card details and images
    LaunchedEffect(cardId, embeddedAccess) {
        (embeddedAccess?.snapshot?.displayItem() ?: viewModel.getCardById(cardId))?.let { item ->
            cardItem = item
            cardData = viewModel.parseCardData(item.itemData)

            if (item.keepassDatabaseId != null && !item.keepassEntryUuid.isNullOrBlank()) {
                launch(Dispatchers.IO) {
                    runCatching {
                        AttachmentContainer.keepassReconciler(context).reconcile(
                            owner = AttachmentOwner.secureItem(item.id),
                            databaseId = item.keepassDatabaseId,
                            entryUuid = item.keepassEntryUuid,
                            excludedFileNames = KeePassSecureItemPhotoAttachments.managedFileNames(ItemType.BANK_CARD)
                        )
                    }.onFailure { error ->
                        android.util.Log.w(
                            "BankCardDetailScreen",
                            "KeePass attachment metadata reconcile failed: ${error::class.simpleName}"
                        )
                    }
                }
            }

            // 加载图片
            if (item.imagePaths.isNotBlank()) {
                try {
                    val pathsList = Json.decodeFromString<List<String>>(item.imagePaths)
                    withContext(Dispatchers.IO) {
                        if (pathsList.isNotEmpty() && pathsList[0].isNotBlank()) {
                            frontImageBitmap = imageManager.loadImage(pathsList[0])
                        }
                        if (pathsList.size > 1 && pathsList[1].isNotBlank()) {
                            backImageBitmap = imageManager.loadImage(pathsList[1])
                        }
                    }
                } catch (_: Exception) {
                    // 忽略解析错误
                }
            }
        }
    }

    val replicaTargets = remember(cardItem, allCards) {
        val currentItem = cardItem
        if (currentItem == null) {
            emptyList()
        } else if (!currentItem.replicaGroupId.isNullOrBlank()) {
            allCards
                .filter { card -> card.replicaGroupId == currentItem.replicaGroupId && !card.isDeleted }
                .map { it.toStorageTarget() }
                .distinctBy(StorageTarget::stableKey)
                .ifEmpty { listOf(currentItem.toStorageTarget()) }
        } else {
            listOf(currentItem.toStorageTarget())
        }
    }
    val attachmentBitwardenVault = remember(cardItem?.bitwardenVaultId, bitwardenVaults) {
        cardItem?.bitwardenVaultId?.let { vaultId ->
            bitwardenVaults.firstOrNull { it.id == vaultId }
        }
    }
    val attachmentBitwardenContext = takagi.ru.monica.attachments.ui.rememberAttachmentBitwardenContext(
        attachmentBitwardenVault, cardItem?.bitwardenCipherId
    )
    val attachmentKeePassContext = remember(cardItem?.keepassDatabaseId, cardItem?.keepassEntryUuid) {
        val databaseId = cardItem?.keepassDatabaseId
        val entryUuid = cardItem?.keepassEntryUuid?.takeIf { it.isNotBlank() }
        if (databaseId != null && entryUuid != null) {
            AttachmentFacade.KeePassContext(databaseId = databaseId, entryUuid = entryUuid)
        } else {
            null
        }
    }
    val standaloneCardFaceBitmap = rememberCardFaceBitmap(
        item = cardItem,
        imageAttachmentName = cardData?.cardFace?.imageAttachmentName,
        maxDimension = 1200
    )
    var embeddedFace by remember(embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(embeddedAccess) {
        val access = embeddedAccess ?: return@LaunchedEffect
        for (asset in access.snapshot.assets) {
            val bitmap = when (asset.role) {
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.CARD_FACE,
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.FRONT,
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.BACK -> access.image(asset.name)
                else -> null
            }
            when (asset.role) {
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.CARD_FACE -> embeddedFace = bitmap
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.FRONT -> frontImageBitmap = bitmap
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.BACK -> backImageBitmap = bitmap
                else -> Unit
            }
        }
    }
    val cardFaceBitmap = if (embeddedAccess != null) embeddedFace else standaloneCardFaceBitmap
    val cardFaceImageAllowed = attachmentBitwardenVault?.let { vault ->
        BitwardenVaultPremiumStore.isPremium(context, vault.id)
    } ?: true
    val archiveAction = takagi.ru.monica.ui.components.rememberBitwardenArchiveAction(
        if (embeddedAccess == null) cardItem else null
    ) { cardItem = it }
    val entryContentStyle = rememberEntryContentStyle()

    val pull = remember(cardId) { WalletDetailPull() }
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            WalletDetailTopBar(
                modifier = pull.controls,
                title = cardItem?.title ?: stringResource(R.string.bank_card_details),
                onNavigateBack = onNavigateBack,
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (embeddedAccess == null) ActionStrip(
                modifier = pull.controls,
                actions = listOf(
                    ActionStripItem(
                        icon = if (cardItem?.isFavorite == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = stringResource(R.string.favorite),
                        onClick = {
                            cardItem?.let { item ->
                                viewModel.toggleFavorite(item.id)
                                cardItem = item.copy(isFavorite = !item.isFavorite)
                            }
                        },
                        tint = if (cardItem?.isFavorite == true) MaterialTheme.colorScheme.primary else null
                    ),
                    ActionStripItem(
                        icon = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit),
                        onClick = { onEditCard(cardId) }
                    ),
                    ActionStripItem(
                        icon = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete),
                        onClick = { showDeleteDialog = true },
                        tint = MaterialTheme.colorScheme.error
                    )
                ) + listOfNotNull(archiveAction),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    ) { paddingValues ->
        cardItem?.let { item ->
            WalletDetailContentColumn(
                paddingValues = paddingValues,
                scrollState = scrollState,
            ) {
                cardData?.let { data ->
                    WalletHeroCardStage(
                        pull = pull,
                        scrollState = scrollState,
                        onNavigateBack = onNavigateBack,
                        previewData = bankCardFacePreviewData(item.title, data),
                        config = data.cardFace,
                        bitmap = cardFaceBitmap,
                        enabled = embeddedAccess == null && !isSavingCardFace,
                        showCustomizeChip = embeddedAccess == null,
                        onCustomizeClick = { showCardFaceCustomizer = true },
                        typeBadge = { BankCardTypeBadge(cardType = data.cardType) },
                    )

                    val expiryDate = remember(data.expiryMonth, data.expiryYear) {
                        WalletExpiry.bankCard(data.expiryMonth, data.expiryYear)
                    }
                    val expiryHint = walletExpiryHint(expiryDate)
                    val expiryText = remember(data.expiryMonth, data.expiryYear) {
                        if (data.expiryMonth.isNotBlank() || data.expiryYear.isNotBlank()) {
                            EntryPaymentFormat.joinExpiry(data.expiryMonth, data.expiryYear)
                        } else {
                            ""
                        }
                    }

                    val cardNumberField = if (data.cardNumber.isNotBlank()) {
                        WalletDetailFieldEntry(
                            key = "card_number",
                            label = stringResource(R.string.card_number),
                            value = data.cardNumber.chunked(4).joinToString(" "),
                            copyValue = data.cardNumber,
                            icon = Icons.Default.CreditCard,
                            protected = entryContentStyle,
                            sensitiveCopy = true,
                            monospace = true,
                            stateKey = "${item.id}:card_number",
                        )
                    } else {
                        null
                    }

                    val bentoPairFields = buildList {
                        if (expiryText.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "expiry",
                                    label = stringResource(R.string.expiry_date),
                                    value = expiryText,
                                    icon = Icons.Default.CalendarToday,
                                    monospace = true,
                                    stateKey = "${item.id}:expiry",
                                    expiryHint = expiryHint,
                                )
                            )
                        }
                        if (data.cvv.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "cvv",
                                    label = stringResource(R.string.cvv),
                                    value = data.cvv,
                                    icon = Icons.Default.Lock,
                                    protected = true,
                                    sensitiveCopy = true,
                                    monospace = true,
                                    stateKey = "${item.id}:cvv",
                                )
                            )
                        }
                    }

                    WalletHeroBentoCluster(
                        spotlightField = cardNumberField,
                        pairFields = bentoPairFields,
                        context = context,
                    )

                    val secondaryCardFields = buildList {
                        if (data.cardholderName.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "cardholder",
                                    label = stringResource(R.string.card_holder),
                                    value = data.cardholderName,
                                    icon = Icons.Default.Person,
                                    stateKey = "${item.id}:cardholder",
                                )
                            )
                        }
                        if (data.bankName.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "bank_name",
                                    label = stringResource(R.string.bank_name),
                                    value = data.bankName,
                                    icon = Icons.Default.AccountBalance,
                                    stateKey = "${item.id}:bank_name",
                                )
                            )
                        }
                        if (data.bankBranch.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "bank_branch",
                                    label = stringResource(R.string.bank_branch),
                                    value = data.bankBranch,
                                    icon = Icons.Default.Store,
                                    stateKey = "${item.id}:bank_branch",
                                )
                            )
                        }
                    }

                    if (secondaryCardFields.isNotEmpty()) {
                        WalletDetailFieldGroupSection(
                            title = stringResource(R.string.card_details),
                            fields = secondaryCardFields,
                            context = context,
                            icon = Icons.Default.CreditCard,
                        )
                    }

                    val billingDisplay = remember(data.billingAddress) {
                        if (data.billingAddress.isNotEmpty()) {
                            CardWalletDataCodec.parseBillingAddress(data.billingAddress).formatForDisplay()
                        } else {
                            ""
                        }
                    }
                    val validFromDisplay = remember(data.validFromMonth, data.validFromYear) {
                        listOf(data.validFromMonth, data.validFromYear)
                            .filter { it.isNotBlank() }
                            .joinToString("/")
                    }
                    val extendedFields = buildList {
                        if (data.nickname.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "nickname",
                                    label = stringResource(R.string.bank_card_nickname_label),
                                    value = data.nickname,
                                    icon = Icons.Default.Label,
                                    stateKey = "${item.id}:nickname",
                                )
                            )
                        }
                        if (data.brand.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "brand",
                                    label = stringResource(R.string.bank_card_brand_label),
                                    value = data.brand,
                                    icon = Icons.Default.CreditCard,
                                    stateKey = "${item.id}:brand",
                                )
                            )
                        }
                        if (validFromDisplay.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "valid_from",
                                    label = stringResource(R.string.bank_card_valid_from_date),
                                    value = validFromDisplay,
                                    icon = Icons.Default.CalendarToday,
                                    monospace = true,
                                    stateKey = "${item.id}:valid_from",
                                )
                            )
                        }
                        if (data.iban.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "iban",
                                    label = "IBAN",
                                    value = data.iban,
                                    icon = Icons.Default.AccountBalance,
                                    sensitiveCopy = true,
                                    monospace = true,
                                    stateKey = "${item.id}:iban",
                                )
                            )
                        }
                        if (data.swiftBic.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "swift_bic",
                                    label = "SWIFT / BIC",
                                    value = data.swiftBic,
                                    icon = Icons.Default.AccountBalance,
                                    monospace = true,
                                    stateKey = "${item.id}:swift_bic",
                                )
                            )
                        }
                        if (data.accountNumber.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "account_number",
                                    label = stringResource(R.string.bank_card_account_number_label),
                                    value = data.accountNumber,
                                    icon = Icons.Default.Tag,
                                    sensitiveCopy = true,
                                    monospace = true,
                                    stateKey = "${item.id}:account_number",
                                )
                            )
                        }
                        if (data.routingNumber.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "routing_number",
                                    label = stringResource(R.string.bank_card_routing_number_label),
                                    value = data.routingNumber,
                                    icon = Icons.Default.Tag,
                                    monospace = true,
                                    stateKey = "${item.id}:routing_number",
                                )
                            )
                        }
                        if (data.branchCode.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "branch_code",
                                    label = stringResource(R.string.bank_card_branch_code_label),
                                    value = data.branchCode,
                                    icon = Icons.Default.Store,
                                    monospace = true,
                                    stateKey = "${item.id}:branch_code",
                                )
                            )
                        }
                        if (data.currency.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "currency",
                                    label = stringResource(R.string.bank_card_currency_label),
                                    value = data.currency,
                                    icon = Icons.Default.AttachMoney,
                                    stateKey = "${item.id}:currency",
                                )
                            )
                        }
                        if (data.customerServicePhone.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "customer_service_phone",
                                    label = stringResource(R.string.bank_card_customer_service_phone_label),
                                    value = data.customerServicePhone,
                                    icon = Icons.Default.Phone,
                                    stateKey = "${item.id}:customer_service_phone",
                                )
                            )
                        }
                        if (data.pin.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "pin",
                                    label = stringResource(R.string.bank_card_pin_label),
                                    value = data.pin,
                                    icon = Icons.Default.Pin,
                                    protected = true,
                                    sensitiveCopy = true,
                                    monospace = true,
                                    stateKey = "${item.id}:pin",
                                )
                            )
                        }
                    }

                    val namePartFields = buildList {
                        if (data.cardholderFirstName.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "first_name",
                                    label = stringResource(R.string.document_first_name_label),
                                    value = data.cardholderFirstName,
                                    stateKey = "${item.id}:first_name",
                                )
                            )
                        }
                        if (data.cardholderMiddleName.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "middle_name",
                                    label = stringResource(R.string.document_middle_name_label),
                                    value = data.cardholderMiddleName,
                                    stateKey = "${item.id}:middle_name",
                                )
                            )
                        }
                        if (data.cardholderLastName.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "last_name",
                                    label = stringResource(R.string.document_last_name_label),
                                    value = data.cardholderLastName,
                                    stateKey = "${item.id}:last_name",
                                )
                            )
                        }
                    }

                    val photos = buildList {
                        frontImageBitmap?.let { bmp ->
                            val frontText = stringResource(R.string.card_front)
                            add(
                                WalletDetailPhotoItem(
                                    bitmap = bmp,
                                    label = frontText,
                                    contentDescription = frontText,
                                    onClick = { fullScreenImage = bmp },
                                )
                            )
                        }
                        backImageBitmap?.let { bmp ->
                            val backText = stringResource(R.string.card_back)
                            add(
                                WalletDetailPhotoItem(
                                    bitmap = bmp,
                                    label = backText,
                                    contentDescription = backText,
                                    onClick = { fullScreenImage = bmp },
                                )
                            )
                        }
                    }

                    val resolvedSectionOrder = remember(data.editorSectionOrder) {
                        WalletEditorOrder.resolve(data.editorSectionOrder, BANK_CARD_DEFAULT_SECTION_ORDER)
                    }

                    resolvedSectionOrder.forEach { sectionKey ->
                        when (sectionKey) {
                            "billing" -> {
                                if (billingDisplay.isNotBlank()) {
                                    val billingTitle = stringResource(R.string.billing_address)
                                    WalletDetailFieldGroupSection(
                                        title = billingTitle,
                                        icon = Icons.Default.Home,
                                        fields = listOf(
                                            WalletDetailFieldEntry(
                                                key = "billing_address",
                                                label = billingTitle,
                                                value = billingDisplay,
                                                stateKey = "${item.id}:billing_address",
                                            )
                                        ),
                                        context = context,
                                    )
                                }
                            }
                            "extended" -> {
                                if (extendedFields.isNotEmpty()) {
                                    WalletDetailFieldGroupSection(
                                        title = stringResource(R.string.extended_fields_title),
                                        icon = Icons.Default.Tune,
                                        fields = extendedFields,
                                        context = context,
                                    )
                                }
                            }
                            "name_parts" -> {
                                if (namePartFields.isNotEmpty()) {
                                    WalletDetailFieldGroupSection(
                                        title = stringResource(R.string.wallet_cardholder_name_parts),
                                        icon = Icons.Default.Person,
                                        fields = namePartFields,
                                        context = context,
                                    )
                                }
                            }
                            "custom" -> {
                                if (data.customFields.isNotEmpty()) {
                                    CustomFieldDisplayCard(
                                        fields = CardWalletDataCodec.customFieldsToDisplay(data.customFields),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            "notes" -> {
                                if (item.notes.isNotBlank()) {
                                    WalletDetailNotesSection(
                                        notes = item.notes,
                                        context = context,
                                    )
                                }
                            }
                            "photos" -> {
                                if (photos.isNotEmpty()) {
                                    WalletDetailPhotoSection(
                                        title = stringResource(R.string.card_photos),
                                        photos = photos,
                                    )
                                }
                            }
                            "attachments" -> {
                                if (embeddedAccess?.isNative == true) {
                                    takagi.ru.monica.attachments.ui.NativeEmbeddedWalletAttachments(embeddedAccess)
                                } else {
                                    AttachmentsDetailSection(
                                        owner = embeddedAccess?.owner ?: AttachmentOwner.secureItem(item.id),
                                        includedFileNames = embeddedAccess?.snapshot?.assets
                                            ?.filter { it.role == takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.ATTACHMENT }
                                            ?.map { it.name }
                                            ?.toSet(),
                                        displayFileNames = embeddedAccess?.snapshot?.assets
                                            ?.associate { it.name to it.displayName }
                                            .orEmpty(),
                                        bitwardenContext = embeddedAccess?.bitwardenContext ?: attachmentBitwardenContext,
                                        keepassContext = embeddedAccess?.keepassContext ?: attachmentKeePassContext,
                                        hideManagedCardFaces = true,
                                        excludedFileNames = KeePassSecureItemPhotoAttachments.managedFileNames(ItemType.BANK_CARD) +
                                            listOfNotNull(cardData?.cardFace?.imageAttachmentName),
                                    )
                                }
                            }
                        }
                    }
                } ?: run {
                    if (item.notes.isNotBlank()) {
                        WalletDetailNotesSection(notes = item.notes, context = context)
                    }
                    val fallbackPhotos = buildList {
                        frontImageBitmap?.let { bmp ->
                            val frontText = stringResource(R.string.card_front)
                            add(WalletDetailPhotoItem(bmp, frontText, frontText) { fullScreenImage = bmp })
                        }
                        backImageBitmap?.let { bmp ->
                            val backText = stringResource(R.string.card_back)
                            add(WalletDetailPhotoItem(bmp, backText, backText) { fullScreenImage = bmp })
                        }
                    }
                    if (fallbackPhotos.isNotEmpty()) {
                        WalletDetailPhotoSection(
                            title = stringResource(R.string.card_photos),
                            photos = fallbackPhotos,
                        )
                    }
                    if (embeddedAccess?.isNative == true) {
                        takagi.ru.monica.attachments.ui.NativeEmbeddedWalletAttachments(embeddedAccess)
                    } else {
                        AttachmentsDetailSection(
                            owner = embeddedAccess?.owner ?: AttachmentOwner.secureItem(item.id),
                            includedFileNames = embeddedAccess?.snapshot?.assets
                                ?.filter { it.role == takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.ATTACHMENT }
                                ?.map { it.name }
                                ?.toSet(),
                            displayFileNames = embeddedAccess?.snapshot?.assets
                                ?.associate { it.name to it.displayName }
                                .orEmpty(),
                            bitwardenContext = embeddedAccess?.bitwardenContext ?: attachmentBitwardenContext,
                            keepassContext = embeddedAccess?.keepassContext ?: attachmentKeePassContext,
                            hideManagedCardFaces = true,
                            excludedFileNames = KeePassSecureItemPhotoAttachments.managedFileNames(ItemType.BANK_CARD),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (embeddedAccess == null) 96.dp else 24.dp))
            }
        }
    }

    if (showCardFaceCustomizer && cardItem != null && cardData != null) {
        val item = requireNotNull(cardItem)
        val data = requireNotNull(cardData)
        CardFaceCustomizer(
            title = item.title,
            previewData = bankCardFacePreviewData(item.title, data),
            initialConfig = data.cardFace,
            initialBitmap = cardFaceBitmap,
            isSaving = isSavingCardFace,
            imageSelectionAllowed = cardFaceImageAllowed,
            imageSelectionWarning = if (cardFaceImageAllowed) null
                else stringResource(R.string.card_face_bitwarden_premium_required),
            onDismiss = { showCardFaceCustomizer = false },
            onApply = { edit ->
                if (!isSavingCardFace) {
                    isSavingCardFace = true
                    val updatedData = data.copy(cardFace = edit.config)
                    viewModel.saveCardAcrossTargets(
                        expectedMdbxRef = item.mdbxNativeRef,
                        id = item.id,
                        title = item.title,
                        cardData = updatedData,
                        notes = item.notes,
                        isFavorite = item.isFavorite,
                        imagePaths = item.imagePaths,
                        targets = listOf(item.toStorageTarget()),
                        cardFaceImageBytes = edit.imageBytes,
                        onComplete = { result ->
                            if (result.isSuccess) {
                                scope.launch {
                                    cardItem = viewModel.getCardById(item.id)
                                    cardData = updatedData
                                    isSavingCardFace = false
                                    showCardFaceCustomizer = false
                                }
                            } else {
                                isSavingCardFace = false
                                val message = if (result.exceptionOrNull() is AttachmentError.PremiumRequired)
                                    R.string.card_face_bitwarden_premium_required else R.string.card_face_save_failed
                                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
                edit.imageBytes?.fill(0)
            }
        )
    }

    // 全屏图片查看对话框（支持双指缩放）
    fullScreenImage?.let { bitmap ->
        var scale by remember(bitmap) { mutableFloatStateOf(1f) }
        var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }

        val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
            scale = (scale * zoomChange).coerceIn(0.5f, 5f)
            offset += panChange
        }

        Dialog(
            onDismissRequest = { fullScreenImage = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.92f))
                    .clickable {
                        // 只有在未缩放时点击才关闭
                        if (scale <= 1.05f) {
                            fullScreenImage = null
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                        .transformable(state = transformableState),
                    contentScale = ContentScale.Fit
                )

                // 关闭按钮
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    IconButton(onClick = { fullScreenImage = null }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                        )
                    }
                }

                // 重置缩放按钮（当缩放时显示）
                if (scale > 1.05f) {
                    FilledTonalButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp)
                    ) {
                        Text(stringResource(R.string.reset_zoom))
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        val deleteMessage = if (replicaTargets.size > 1) {
            screenStrings.get(R.string.delete_current_replica_only_message, replicaTargets.size - 1)
        } else {
            screenStrings.get(R.string.delete_card_message)
        }
        WalletDetailDeleteDialog(
            title = stringResource(R.string.delete_card_title),
            message = deleteMessage,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                cardItem?.let { viewModel.deleteCard(it.id) }
                showDeleteDialog = false
                onNavigateBack()
            },
        )
    }
}

@Composable
private fun BankCardTypeBadge(cardType: CardType) {
    val colorScheme = MaterialTheme.colorScheme
    when (cardType) {
        CardType.CREDIT -> WalletDetailTypeBadge(
            label = stringResource(R.string.credit_card),
            icon = Icons.Default.CreditCard,
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
        )
        CardType.DEBIT -> WalletDetailTypeBadge(
            label = stringResource(R.string.debit_card),
            icon = Icons.Default.AccountBalance,
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
        )
        CardType.PREPAID -> WalletDetailTypeBadge(
            label = stringResource(R.string.prepaid_card),
            icon = Icons.Default.Payments,
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
        )
    }
}
