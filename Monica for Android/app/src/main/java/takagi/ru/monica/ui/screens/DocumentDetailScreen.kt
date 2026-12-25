package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ContactMail
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.DocumentType
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.WalletEditorOrder
import takagi.ru.monica.data.model.WalletExpiry
import takagi.ru.monica.data.model.WalletPassTemplate
import takagi.ru.monica.data.model.toStorageTarget
import takagi.ru.monica.keepass.KeePassSecureItemPhotoAttachments
import takagi.ru.monica.ui.cardwallet.WalletDetailPull
import takagi.ru.monica.ui.cardwallet.CardFaceCustomizer
import takagi.ru.monica.ui.cardwallet.documentCardFacePreviewData
import takagi.ru.monica.ui.cardwallet.rememberCardFaceBitmap
import takagi.ru.monica.ui.cardwallet.walletExpiryHint
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import takagi.ru.monica.ui.components.ActionStripItem
import takagi.ru.monica.ui.components.ActionStrip
import takagi.ru.monica.ui.components.CustomFieldDisplayCard
import takagi.ru.monica.ui.components.ImageDialog
import takagi.ru.monica.ui.components.WalletPassCodeButton
import takagi.ru.monica.ui.components.fields
import takagi.ru.monica.ui.components.icon
import takagi.ru.monica.ui.components.labelRes
import takagi.ru.monica.util.ImageManager
import takagi.ru.monica.viewmodel.DocumentViewModel

private val DOCUMENT_DEFAULT_SECTION_ORDER = listOf(
    "identity",
    "address",
    "home_contact",
    "work_contact",
    "custom",
    "photos",
    "notes",
    "attachments",
)

private val MONOSPACE_PASS_FIELDS = setOf(
    "points",
    "pointsExpiry",
    "serviceNumber",
    "departure",
    "arrival",
    "terminal",
    "gate",
    "seat",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    viewModel: DocumentViewModel,
    documentId: Long,
    onNavigateBack: () -> Unit,
    onEditDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
    embeddedAccess: takagi.ru.monica.attachments.EmbeddedWalletAccess? = null
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val database = remember { PasswordDatabase.getDatabase(context) }
    val imageManager = remember { ImageManager(context) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val allDocuments by viewModel.allDocuments.collectAsState(initial = emptyList())
    val bitwardenVaults by database.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())

    var documentItem by remember(documentId, embeddedAccess) { mutableStateOf<SecureItem?>(null) }
    var documentData by remember(documentId, embeddedAccess) { mutableStateOf<DocumentData?>(null) }
    var frontBitmap by remember(documentId, embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    var backBitmap by remember(documentId, embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    var showFrontImageDialog by remember(documentId, embeddedAccess) { mutableStateOf(false) }
    var showBackImageDialog by remember(documentId, embeddedAccess) { mutableStateOf(false) }
    var showDeleteDialog by remember(documentId, embeddedAccess) { mutableStateOf(false) }
    var showCardFaceCustomizer by remember(documentId, embeddedAccess) { mutableStateOf(false) }
    var isSavingCardFace by remember(documentId, embeddedAccess) { mutableStateOf(false) }

    // Load document details
    LaunchedEffect(documentId, embeddedAccess) {
        (embeddedAccess?.snapshot?.displayItem() ?: viewModel.getDocumentById(documentId))?.let { item ->
            documentItem = item

            documentData = embeddedAccess?.snapshot?.let { takagi.ru.monica.data.model.EmbeddedDocumentEditorData(it).data }
                ?: viewModel.parseDocumentData(item.itemData)

            if (item.keepassDatabaseId != null && !item.keepassEntryUuid.isNullOrBlank()) {
                launch(Dispatchers.IO) {
                    runCatching {
                        AttachmentContainer.keepassReconciler(context).reconcile(
                            owner = AttachmentOwner.secureItem(item.id),
                            databaseId = item.keepassDatabaseId,
                            entryUuid = item.keepassEntryUuid,
                            excludedFileNames = KeePassSecureItemPhotoAttachments.managedFileNames(ItemType.DOCUMENT)
                        )
                    }.onFailure { error ->
                        android.util.Log.w(
                            "DocumentDetailScreen",
                            "KeePass attachment metadata reconcile failed: ${error::class.simpleName}"
                        )
                    }
                }
            }

            try {
                if (item.imagePaths.isNotBlank()) {
                    val paths = Json.decodeFromString<List<String>>(item.imagePaths)
                    withContext(Dispatchers.IO) {
                        if (paths.isNotEmpty() && paths[0].isNotBlank()) frontBitmap = imageManager.loadImage(paths[0])
                        if (paths.size > 1 && paths[1].isNotBlank()) backBitmap = imageManager.loadImage(paths[1])
                    }
                }
            } catch (_: Exception) {
                // Handle image loading error
            }
        }
    }

    val replicaTargets = remember(documentItem, allDocuments) {
        val currentItem = documentItem
        if (currentItem == null) {
            emptyList()
        } else if (!currentItem.replicaGroupId.isNullOrBlank()) {
            allDocuments
                .filter { document -> document.replicaGroupId == currentItem.replicaGroupId && !document.isDeleted }
                .map { it.toStorageTarget() }
                .distinctBy(StorageTarget::stableKey)
                .ifEmpty { listOf(currentItem.toStorageTarget()) }
        } else {
            listOf(currentItem.toStorageTarget())
        }
    }
    val attachmentBitwardenVault = remember(documentItem?.bitwardenVaultId, bitwardenVaults) {
        documentItem?.bitwardenVaultId?.let { vaultId ->
            bitwardenVaults.firstOrNull { it.id == vaultId }
        }
    }
    val attachmentBitwardenContext = takagi.ru.monica.attachments.ui.rememberAttachmentBitwardenContext(
        attachmentBitwardenVault, documentItem?.bitwardenCipherId
    )
    val attachmentKeePassContext = remember(
        documentItem?.keepassDatabaseId,
        documentItem?.keepassEntryUuid
    ) {
        val databaseId = documentItem?.keepassDatabaseId
        val entryUuid = documentItem?.keepassEntryUuid?.takeIf { it.isNotBlank() }
        if (databaseId != null && entryUuid != null) {
            AttachmentFacade.KeePassContext(databaseId = databaseId, entryUuid = entryUuid)
        } else {
            null
        }
    }
    val standaloneCardFaceBitmap = rememberCardFaceBitmap(
        documentItem, documentData?.cardFace?.imageAttachmentName, maxDimension = 1200
    )
    var embeddedFace by remember(embeddedAccess) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(embeddedAccess) {
        val access = embeddedAccess ?: return@LaunchedEffect
        for (asset in access.snapshot.assets) {
            when (asset.role) {
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.CARD_FACE -> embeddedFace = access.image(asset.name)
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.FRONT -> frontBitmap = access.image(asset.name)
                takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.BACK -> backBitmap = access.image(asset.name)
                else -> Unit
            }
        }
    }
    val cardFaceBitmap = if (embeddedAccess != null) embeddedFace else standaloneCardFaceBitmap
    var exportPhoto by remember { mutableStateOf<String?>(null) }
    val exportEmbeddedPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val name = exportPhoto
        if (uri != null && name != null && embeddedAccess != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use { embeddedAccess.copyTo(name, it) }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, R.string.photo_save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val cardFaceImageAllowed = attachmentBitwardenVault?.let {
        BitwardenVaultPremiumStore.isPremium(context, it.id)
    } ?: true
    val archiveAction = takagi.ru.monica.ui.components.rememberBitwardenArchiveAction(
        if (embeddedAccess == null) documentItem else null
    ) { documentItem = it }

    val pull = remember(documentId) { WalletDetailPull() }
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            WalletDetailTopBar(
                modifier = pull.controls,
                title = documentItem?.title ?: stringResource(R.string.document_details),
                onNavigateBack = onNavigateBack,
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (embeddedAccess == null) ActionStrip(
                modifier = pull.controls,
                actions = listOf(
                    ActionStripItem(
                        icon = if (documentItem?.isFavorite == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = stringResource(R.string.favorite),
                        onClick = {
                            documentItem?.let { item ->
                                viewModel.toggleFavorite(item.id)
                                documentItem = item.copy(isFavorite = !item.isFavorite)
                            }
                        },
                        tint = if (documentItem?.isFavorite == true) MaterialTheme.colorScheme.primary else null
                    ),
                    ActionStripItem(
                        icon = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit),
                        onClick = { onEditDocument(documentId) }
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
        documentData?.let { data ->
            val itemKey = documentItem?.id ?: documentId
            val passTemplate = WalletPassTemplate.fromStored(data.walletTemplate)
            val expiryDate = remember(data) {
                WalletExpiry.document(data)
            }
            val expiryHint = walletExpiryHint(expiryDate)

            WalletDetailContentColumn(
                paddingValues = paddingValues,
                scrollState = scrollState,
            ) {
                WalletHeroCardStage(
                    pull = pull,
                    scrollState = scrollState,
                    onNavigateBack = onNavigateBack,
                    previewData = documentCardFacePreviewData(documentItem?.title.orEmpty(), data),
                    config = data.cardFace,
                    bitmap = cardFaceBitmap,
                    enabled = embeddedAccess == null && !isSavingCardFace,
                    showCustomizeChip = embeddedAccess == null,
                    onCustomizeClick = { showCardFaceCustomizer = true },
                    typeBadge = { DocumentTypeBadge(documentType = data.documentType, template = passTemplate) },
                )

                if (passTemplate != null) {
                    WalletPassCodeButton(
                        data = data,
                        onAddCode = { onEditDocument(documentId) },
                        keepassDatabaseId = documentItem?.keepassDatabaseId ?: embeddedAccess?.keepassContext?.databaseId,
                    )
                }

                val primarySectionTitle = stringResource(R.string.details)
                val primarySectionIcon = passTemplate?.icon() ?: documentTypeIcon(data.documentType)

                val primaryFields = buildList {
                    if (data.documentNumber.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "document_number",
                                label = stringResource(
                                    if (data.walletTemplate == "TRAVEL") R.string.wallet_pass_booking
                                    else if (data.walletTemplate.isNotBlank()) R.string.wallet_pass_number
                                    else R.string.document_number
                                ),
                                value = data.documentNumber,
                                icon = if (passTemplate != null) Icons.Default.ConfirmationNumber else Icons.Default.Badge,
                                sensitiveCopy = passTemplate == null,
                                monospace = true,
                                stateKey = "$itemKey:document_number",
                            )
                        )
                    }
                    if (data.fullName.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "full_name",
                                label = stringResource(
                                    if (data.walletTemplate == "TRAVEL") R.string.wallet_pass_passenger
                                    else if (data.walletTemplate.isNotBlank()) R.string.wallet_pass_holder
                                    else R.string.full_name
                                ),
                                value = data.fullName,
                                icon = Icons.Default.Person,
                                stateKey = "$itemKey:full_name",
                            )
                        )
                    }

                    if (passTemplate != null) {
                        if (data.issuedBy.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "pass_issuer",
                                    label = stringResource(R.string.wallet_pass_issuer),
                                    value = data.issuedBy,
                                    icon = Icons.Default.Business,
                                    stateKey = "$itemKey:pass_issuer",
                                )
                            )
                        }
                        passTemplate.fields().forEach { (fieldKey, labelRes) ->
                            val fieldValue = data.walletFields[fieldKey].orEmpty()
                            if (fieldValue.isNotBlank()) {
                                add(
                                    WalletDetailFieldEntry(
                                        key = "pass_$fieldKey",
                                        label = stringResource(labelRes),
                                        value = fieldValue,
                                        icon = walletPassFieldIcon(fieldKey),
                                        monospace = fieldKey in MONOSPACE_PASS_FIELDS,
                                        stateKey = "$itemKey:pass_$fieldKey",
                                    )
                                )
                            }
                        }
                        if (data.expiryDate.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "pass_expiry",
                                    label = stringResource(R.string.expiry_date_label),
                                    value = data.expiryDate,
                                    icon = Icons.Default.CalendarToday,
                                    monospace = true,
                                    stateKey = "$itemKey:pass_expiry",
                                    expiryHint = expiryHint,
                                )
                            )
                        }
                    } else {
                        if (data.issuedDate.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "issued_date",
                                    label = stringResource(R.string.issued_date),
                                    value = data.issuedDate,
                                    icon = Icons.Default.CalendarToday,
                                    monospace = true,
                                    stateKey = "$itemKey:issued_date",
                                )
                            )
                        }
                        if (data.expiryDate.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "expiry_date",
                                    label = stringResource(R.string.expiry_date),
                                    value = data.expiryDate,
                                    icon = Icons.Default.CalendarToday,
                                    monospace = true,
                                    stateKey = "$itemKey:expiry_date",
                                    expiryHint = expiryHint,
                                )
                            )
                        }
                        if (data.issuedBy.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "issued_by",
                                    label = stringResource(
                                        if (data.walletTemplate.isNotBlank()) R.string.wallet_pass_issuer
                                        else R.string.issued_by
                                    ),
                                    value = data.issuedBy,
                                    icon = Icons.Default.AccountBalance,
                                    stateKey = "$itemKey:issued_by",
                                )
                            )
                        }
                        if (data.nationality.isNotBlank()) {
                            add(
                                WalletDetailFieldEntry(
                                    key = "nationality",
                                    label = stringResource(R.string.nationality),
                                    value = data.nationality,
                                    icon = Icons.Default.Public,
                                    stateKey = "$itemKey:nationality",
                                )
                            )
                        }
                        if (data.walletTemplate.isNotBlank() && data.walletFields.isNotEmpty()) {
                            data.walletFields.entries
                                .filter { it.value.isNotBlank() }
                                .forEach { (fieldKey, fieldValue) ->
                                    add(
                                        WalletDetailFieldEntry(
                                            key = "unknown_pass_$fieldKey",
                                            label = fieldKey,
                                            value = fieldValue,
                                            icon = Icons.Default.Tag,
                                            stateKey = "$itemKey:unknown_pass_$fieldKey",
                                        )
                                    )
                                }
                        }
                    }
                }

                val fieldsByKey = primaryFields.associateBy(WalletDetailFieldEntry::key)
                val spotlightField = fieldsByKey["document_number"]
                val bentoPairFields = selectDocumentBentoPairFields(passTemplate, fieldsByKey)
                val promotedKeys = buildSet {
                    spotlightField?.let { add(it.key) }
                    bentoPairFields.forEach { add(it.key) }
                }
                val remainingPrimaryFields = primaryFields.filterNot { it.key in promotedKeys }

                WalletHeroBentoCluster(
                    spotlightField = spotlightField,
                    pairFields = bentoPairFields,
                    context = context,
                )

                if (remainingPrimaryFields.isNotEmpty()) {
                    WalletDetailFieldGroupSection(
                        title = primarySectionTitle,
                        fields = remainingPrimaryFields,
                        context = context,
                        icon = primarySectionIcon,
                    )
                }

                val identityFields = buildList {
                    if (data.title.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "title_prefix",
                                label = stringResource(R.string.document_title_prefix_label),
                                value = data.title,
                                icon = Icons.Default.Person,
                                stateKey = "$itemKey:title_prefix",
                            )
                        )
                    }
                    if (data.firstName.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "first_name",
                                label = stringResource(R.string.document_first_name_label),
                                value = data.firstName,
                                stateKey = "$itemKey:first_name",
                            )
                        )
                    }
                    if (data.middleName.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "middle_name",
                                label = stringResource(R.string.document_middle_name_label),
                                value = data.middleName,
                                stateKey = "$itemKey:middle_name",
                            )
                        )
                    }
                    if (data.lastName.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "last_name",
                                label = stringResource(R.string.document_last_name_label),
                                value = data.lastName,
                                stateKey = "$itemKey:last_name",
                            )
                        )
                    }
                    if (data.company.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "company",
                                label = stringResource(R.string.document_company_label),
                                value = data.company,
                                icon = Icons.Default.Business,
                                stateKey = "$itemKey:company",
                            )
                        )
                    }
                    if (data.username.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "username",
                                label = stringResource(R.string.username),
                                value = data.username,
                                icon = Icons.Default.AccountBox,
                                stateKey = "$itemKey:username",
                            )
                        )
                    }
                    if (data.email.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "email",
                                label = stringResource(R.string.email),
                                value = data.email,
                                icon = Icons.Default.Email,
                                stateKey = "$itemKey:email",
                            )
                        )
                    }
                    if (data.phone.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "phone",
                                label = stringResource(R.string.document_phone_label),
                                value = data.phone,
                                icon = Icons.Default.Phone,
                                stateKey = "$itemKey:phone",
                            )
                        )
                    }
                }

                val addressExtraFields = buildList {
                    if (data.district.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "district",
                                label = stringResource(R.string.wallet_district),
                                value = data.district,
                                icon = Icons.Default.LocationOn,
                                stateKey = "$itemKey:district",
                            )
                        )
                    }
                    if (data.address1.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "address1",
                                label = stringResource(R.string.document_address_line_1),
                                value = data.address1,
                                icon = Icons.Default.Home,
                                stateKey = "$itemKey:address1",
                            )
                        )
                    }
                    if (data.address2.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "address2",
                                label = stringResource(R.string.document_address_line_2),
                                value = data.address2,
                                stateKey = "$itemKey:address2",
                            )
                        )
                    }
                    if (data.address3.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "address3",
                                label = stringResource(R.string.document_address_line_3),
                                value = data.address3,
                                stateKey = "$itemKey:address3",
                            )
                        )
                    }
                    if (data.city.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "city",
                                label = stringResource(R.string.city),
                                value = data.city,
                                stateKey = "$itemKey:city",
                            )
                        )
                    }
                    if (data.stateProvince.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "state_province",
                                label = stringResource(R.string.state),
                                value = data.stateProvince,
                                stateKey = "$itemKey:state_province",
                            )
                        )
                    }
                    if (data.postalCode.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "postal_code",
                                label = stringResource(R.string.postal_code),
                                value = data.postalCode,
                                monospace = true,
                                stateKey = "$itemKey:postal_code",
                            )
                        )
                    }
                    if (data.country.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "country",
                                label = stringResource(R.string.country),
                                value = data.country,
                                icon = Icons.Default.Public,
                                stateKey = "$itemKey:country",
                            )
                        )
                    }
                    if (data.passportNumber.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "passport_number",
                                label = stringResource(R.string.document_passport_number_label),
                                value = data.passportNumber,
                                icon = Icons.Default.FlightTakeoff,
                                sensitiveCopy = true,
                                monospace = true,
                                stateKey = "$itemKey:passport_number",
                            )
                        )
                    }
                    if (data.licenseNumber.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "license_number",
                                label = stringResource(R.string.document_license_number_label),
                                value = data.licenseNumber,
                                icon = Icons.Default.DirectionsCar,
                                sensitiveCopy = true,
                                monospace = true,
                                stateKey = "$itemKey:license_number",
                            )
                        )
                    }
                    if (data.ssn.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "ssn",
                                label = stringResource(R.string.document_ssn_label),
                                value = data.ssn,
                                icon = Icons.Default.VerifiedUser,
                                sensitiveCopy = true,
                                monospace = true,
                                stateKey = "$itemKey:ssn",
                            )
                        )
                    }
                    if (data.additionalInfo.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "additional_info",
                                label = stringResource(R.string.document_additional_info_label),
                                value = data.additionalInfo,
                                icon = Icons.Default.Info,
                                stateKey = "$itemKey:additional_info",
                            )
                        )
                    }
                }

                val homeContactFields = buildList {
                    if (data.homeEmail.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "home_email",
                                label = stringResource(R.string.email),
                                value = data.homeEmail,
                                icon = Icons.Default.Email,
                                stateKey = "$itemKey:home_email",
                            )
                        )
                    }
                    if (data.homePhone.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "home_phone",
                                label = stringResource(R.string.phone),
                                value = data.homePhone,
                                icon = Icons.Default.Phone,
                                stateKey = "$itemKey:home_phone",
                            )
                        )
                    }
                }

                val workContactFields = buildList {
                    if (data.workEmail.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "work_email",
                                label = stringResource(R.string.email),
                                value = data.workEmail,
                                icon = Icons.Default.Email,
                                stateKey = "$itemKey:work_email",
                            )
                        )
                    }
                    if (data.workPhone.isNotBlank()) {
                        add(
                            WalletDetailFieldEntry(
                                key = "work_phone",
                                label = stringResource(R.string.phone),
                                value = data.workPhone,
                                icon = Icons.Default.Phone,
                                stateKey = "$itemKey:work_phone",
                            )
                        )
                    }
                }

                val photos = buildList {
                    frontBitmap?.let { bmp ->
                        add(
                            WalletDetailPhotoItem(
                                bitmap = bmp,
                                label = stringResource(R.string.card_front),
                                contentDescription = stringResource(R.string.front_image),
                                onClick = { showFrontImageDialog = true },
                            )
                        )
                    }
                    backBitmap?.let { bmp ->
                        add(
                            WalletDetailPhotoItem(
                                bitmap = bmp,
                                label = stringResource(R.string.card_back),
                                contentDescription = stringResource(R.string.back_image),
                                onClick = { showBackImageDialog = true },
                            )
                        )
                    }
                }

                val resolvedSectionOrder = remember(data.editorSectionOrder) {
                    WalletEditorOrder.resolve(data.editorSectionOrder, DOCUMENT_DEFAULT_SECTION_ORDER)
                }

                resolvedSectionOrder.forEach { sectionKey ->
                    when (sectionKey) {
                        "identity" -> {
                            if (identityFields.isNotEmpty()) {
                                WalletDetailFieldGroupSection(
                                    title = stringResource(R.string.document_identity_extended_title),
                                    icon = Icons.Default.Badge,
                                    fields = identityFields,
                                    context = context,
                                )
                            }
                        }
                        "address" -> {
                            if (addressExtraFields.isNotEmpty()) {
                                WalletDetailFieldGroupSection(
                                    title = stringResource(R.string.document_address_extra_title),
                                    icon = Icons.Default.Home,
                                    fields = addressExtraFields,
                                    context = context,
                                )
                            }
                        }
                        "home_contact" -> {
                            if (homeContactFields.isNotEmpty()) {
                                WalletDetailFieldGroupSection(
                                    title = stringResource(R.string.wallet_home_contact),
                                    icon = Icons.Default.ContactMail,
                                    fields = homeContactFields,
                                    context = context,
                                )
                            }
                        }
                        "work_contact" -> {
                            if (workContactFields.isNotEmpty()) {
                                WalletDetailFieldGroupSection(
                                    title = stringResource(R.string.wallet_work_contact),
                                    icon = Icons.Default.Work,
                                    fields = workContactFields,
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
                        "photos" -> {
                            if (photos.isNotEmpty()) {
                                WalletDetailPhotoSection(
                                    title = stringResource(R.string.document_images),
                                    photos = photos,
                                )
                            }
                        }
                        "notes" -> {
                            val notesText = documentItem?.notes.orEmpty()
                            if (notesText.isNotBlank()) {
                                WalletDetailNotesSection(
                                    notes = notesText,
                                    context = context,
                                )
                            }
                        }
                        "attachments" -> {
                            documentItem?.let { item ->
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
                                        excludedFileNames = KeePassSecureItemPhotoAttachments.managedFileNames(ItemType.DOCUMENT) +
                                            listOfNotNull(data.cardFace?.imageAttachmentName),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (embeddedAccess == null) 96.dp else 24.dp))
            }
        }
    }

    if (showCardFaceCustomizer && documentItem != null && documentData != null) {
        val item = requireNotNull(documentItem)
        val data = requireNotNull(documentData)
        CardFaceCustomizer(
            title = item.title,
            previewData = documentCardFacePreviewData(item.title, data),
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
                    viewModel.saveDocumentAcrossTargets(
                        expectedMdbxRef = item.mdbxNativeRef,
                        id = item.id,
                        title = item.title,
                        documentData = updatedData,
                        notes = item.notes,
                        isFavorite = item.isFavorite,
                        imagePaths = item.imagePaths,
                        targets = listOf(item.toStorageTarget()),
                        cardFaceImageBytes = edit.imageBytes,
                        onComplete = { result ->
                            if (result.isSuccess) {
                                scope.launch {
                                    documentItem = viewModel.getDocumentById(item.id)
                                    documentData = updatedData
                                    isSavingCardFace = false
                                    showCardFaceCustomizer = false
                                }
                            } else {
                                isSavingCardFace = false
                                val message = if (result.exceptionOrNull() is AttachmentError.PremiumRequired)
                                    R.string.card_face_bitwarden_premium_required else R.string.card_face_save_failed
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
                edit.imageBytes?.fill(0)
            }
        )
    }

    if (showFrontImageDialog) {
        frontBitmap?.let { bmp ->
            ImageDialog(
                bitmap = bmp,
                onDismiss = { showFrontImageDialog = false },
                onDownload = {
                    if (embeddedAccess != null) {
                        embeddedAccess.snapshot.assets.firstOrNull {
                            it.role == takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.FRONT
                        }?.let { asset ->
                            exportPhoto = asset.name
                            exportEmbeddedPhoto.launch(takagi.ru.monica.data.NativeApiTokenAssets.exportName(asset.displayName))
                        }
                    } else {
                        scope.launch {
                            val item = documentItem ?: return@launch
                            try {
                                val paths = Json.decodeFromString<List<String>>(item.imagePaths)
                                if (paths.isNotEmpty() && paths[0].isNotBlank()) {
                                    val success = imageManager.saveImageToGallery(paths[0], "Document_${item.title}_Front")
                                    if (success) {
                                        Toast.makeText(context, screenStrings.get(R.string.saved_to_gallery), Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, screenStrings.get(R.string.photo_save_failed), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, screenStrings.get(R.string.photo_process_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            )
        }
    }

    if (showBackImageDialog) {
        backBitmap?.let { bmp ->
            ImageDialog(
                bitmap = bmp,
                onDismiss = { showBackImageDialog = false },
                onDownload = {
                    if (embeddedAccess != null) {
                        embeddedAccess.snapshot.assets.firstOrNull {
                            it.role == takagi.ru.monica.data.model.EmbeddedWalletContent.AssetRole.BACK
                        }?.let { asset ->
                            exportPhoto = asset.name
                            exportEmbeddedPhoto.launch(takagi.ru.monica.data.NativeApiTokenAssets.exportName(asset.displayName))
                        }
                    } else {
                        scope.launch {
                            val item = documentItem ?: return@launch
                            try {
                                val paths = Json.decodeFromString<List<String>>(item.imagePaths)
                                if (paths.size > 1 && paths[1].isNotBlank()) {
                                    val success = imageManager.saveImageToGallery(paths[1], "Document_${item.title}_Back")
                                    if (success) {
                                        Toast.makeText(context, screenStrings.get(R.string.saved_to_gallery), Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, screenStrings.get(R.string.photo_save_failed), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, screenStrings.get(R.string.photo_process_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            )
        }
    }

    if (showDeleteDialog) {
        val deleteMessage = if (replicaTargets.size > 1) {
            screenStrings.get(R.string.delete_current_replica_only_message, replicaTargets.size - 1)
        } else {
            screenStrings.get(R.string.delete_document_message)
        }
        WalletDetailDeleteDialog(
            title = stringResource(R.string.delete_document_title),
            message = deleteMessage,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                documentItem?.let { viewModel.deleteDocument(it.id) }
                showDeleteDialog = false
                onNavigateBack()
            },
        )
    }
}

private fun selectDocumentBentoPairFields(
    passTemplate: WalletPassTemplate?,
    fieldsByKey: Map<String, WalletDetailFieldEntry>,
): List<WalletDetailFieldEntry> {
    return when (passTemplate) {
        WalletPassTemplate.TRAVEL -> {
            val origin = fieldsByKey["pass_origin"]
            val destination = fieldsByKey["pass_destination"]
            val gate = fieldsByKey["pass_gate"]
            val seat = fieldsByKey["pass_seat"]
            when {
                origin != null && destination != null -> listOf(origin, destination)
                gate != null && seat != null -> listOf(gate, seat)
                else -> listOfNotNull(fieldsByKey["pass_expiry"])
            }
        }
        WalletPassTemplate.REWARDS -> {
            val points = fieldsByKey["pass_points"]
            val expiry = fieldsByKey["pass_expiry"]
            val tier = fieldsByKey["pass_tier"]
            when {
                points != null && expiry != null -> listOf(points, expiry)
                tier != null && points != null -> listOf(tier, points)
                else -> listOfNotNull(expiry)
            }
        }
        WalletPassTemplate.MEMBERSHIP -> {
            val tier = fieldsByKey["pass_tier"]
            val expiry = fieldsByKey["pass_expiry"]
            when {
                tier != null && expiry != null -> listOf(tier, expiry)
                else -> listOfNotNull(expiry)
            }
        }
        null -> {
            val issued = fieldsByKey["issued_date"]
            val expiry = fieldsByKey["expiry_date"]
            when {
                issued != null && expiry != null -> listOf(issued, expiry)
                expiry != null -> listOf(expiry)
                else -> emptyList()
            }
        }
    }
}

@Composable
private fun DocumentTypeBadge(
    documentType: DocumentType,
    template: WalletPassTemplate?,
) {
    val colorScheme = MaterialTheme.colorScheme
    if (template != null) {
        val (container, content) = when (template) {
            WalletPassTemplate.MEMBERSHIP -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
            WalletPassTemplate.REWARDS -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
            WalletPassTemplate.TRAVEL -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        }
        WalletDetailTypeBadge(
            label = stringResource(template.labelRes()),
            icon = template.icon(),
            containerColor = container,
            contentColor = content,
        )
        return
    }
    val (container, content) = when (documentType) {
        DocumentType.ID_CARD -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
        DocumentType.PASSPORT -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        DocumentType.DRIVER_LICENSE -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        DocumentType.SOCIAL_SECURITY -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        DocumentType.OTHER -> colorScheme.surfaceContainerHigh to colorScheme.onSurfaceVariant
    }
    WalletDetailTypeBadge(
        label = getDocumentTypeName(documentType),
        icon = documentTypeIcon(documentType),
        containerColor = container,
        contentColor = content,
    )
}

private fun documentTypeIcon(type: DocumentType): ImageVector = when (type) {
    DocumentType.ID_CARD -> Icons.Default.Badge
    DocumentType.PASSPORT -> Icons.Default.FlightTakeoff
    DocumentType.DRIVER_LICENSE -> Icons.Default.DirectionsCar
    DocumentType.SOCIAL_SECURITY -> Icons.Default.VerifiedUser
    DocumentType.OTHER -> Icons.Default.Description
}

private fun walletPassFieldIcon(fieldKey: String): ImageVector = when (fieldKey) {
    "tier", "points" -> Icons.Default.Star
    "pointsExpiry", "departure", "arrival" -> Icons.Default.CalendarToday
    "website" -> Icons.Default.Language
    "serviceNumber" -> Icons.Default.FlightTakeoff
    "origin", "destination" -> Icons.Default.LocationOn
    "terminal", "gate", "seat", "travelClass" -> Icons.Default.ConfirmationNumber
    else -> Icons.Default.Tag
}

@Composable
private fun getDocumentTypeName(type: DocumentType): String {
    return when (type) {
        DocumentType.ID_CARD -> stringResource(R.string.id_card)
        DocumentType.PASSPORT -> stringResource(R.string.passport)
        DocumentType.DRIVER_LICENSE -> stringResource(R.string.drivers_license)
        DocumentType.SOCIAL_SECURITY -> stringResource(R.string.social_security_card)
        DocumentType.OTHER -> stringResource(R.string.other_document)
    }
}
