package takagi.ru.monica.ui.screens

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import takagi.ru.monica.R
import takagi.ru.monica.data.CommonAccountPreferences
import takagi.ru.monica.data.CommonAccountTemplate
import takagi.ru.monica.data.model.BillingAddress
import takagi.ru.monica.data.model.formatForDisplay
import takagi.ru.monica.data.model.isEmpty
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.MonicaExpressiveFilterChip
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.haptic.hapticClick

private data class TemplateTypeStyle(
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val badgeShape: Shape,
)

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun CommonAccountTemplatesScreen(
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val preferences = remember { CommonAccountPreferences(context) }
    val templates by preferences.templatesFlow.collectAsState(initial = emptyList())
    val billingAddress by preferences.billingAddress.collectAsState(initial = BillingAddress())

    val emailType = stringResource(R.string.common_account_type_email)
    val accountType = stringResource(R.string.common_account_type_account)
    val phoneType = stringResource(R.string.common_account_type_phone)
    val passwordType = stringResource(R.string.common_account_type_password)
    val nameType = stringResource(R.string.common_account_type_name)
    val allFilter = stringResource(R.string.filter_all)
    val typeOptions = listOf(emailType, accountType, phoneType, passwordType, nameType)

    var showEditor by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editingType by remember { mutableStateOf(accountType) }
    var editingContent by remember { mutableStateOf("") }
    var hasEditedContent by remember { mutableStateOf(false) }
    var templateToDelete by remember { mutableStateOf<CommonAccountTemplate?>(null) }
    var selectedFilter by remember { mutableStateOf(allFilter) }
    var showBillingAddressEditor by remember { mutableStateOf(false) }
    var isResolvingLocation by remember { mutableStateOf(false) }
    var pendingLocationAddressConsumer by remember { mutableStateOf<((BillingAddress) -> Unit)?>(null) }

    fun normalizeType(raw: String): String {
        val normalized = raw.trim().lowercase(Locale.ROOT)
        return when {
            normalized == emailType.lowercase(Locale.ROOT) ||
                normalized == "email" || normalized == "邮箱" -> emailType
            normalized == accountType.lowercase(Locale.ROOT) ||
                normalized == "account" || normalized == "账号" -> accountType
            normalized == phoneType.lowercase(Locale.ROOT) ||
                normalized == "phone" || normalized == "手机号" || normalized == "电话" -> phoneType
            normalized == passwordType.lowercase(Locale.ROOT) ||
                normalized == "password" || normalized == "密码" -> passwordType
            normalized == nameType.lowercase(Locale.ROOT) ||
                normalized == "name" || normalized == "姓名" -> nameType
            else -> accountType
        }
    }

    fun openCreateEditor(type: String = if (selectedFilter == allFilter) accountType else selectedFilter) {
        editingId = null
        editingType = normalizeType(type)
        editingContent = ""
        hasEditedContent = false
        showEditor = true
    }

    fun openEditEditor(template: CommonAccountTemplate) {
        editingId = template.id
        editingType = normalizeType(template.type)
        editingContent = template.content
        hasEditedContent = false
        showEditor = true
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun resolvePendingLocationAddress() {
        val consumer = pendingLocationAddressConsumer ?: return
        scope.launch {
            isResolvingLocation = true
            try {
                val resolvedAddress = resolveBillingAddressFromCurrentLocation(context)
                if (resolvedAddress == null || resolvedAddress.isEmpty()) {
                    Toast.makeText(
                        context,
                        screenStrings.get(R.string.common_account_billing_location_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    consumer(resolvedAddress)
                    Toast.makeText(
                        context,
                        screenStrings.get(R.string.common_account_billing_location_filled),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                pendingLocationAddressConsumer = null
                isResolvingLocation = false
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            resolvePendingLocationAddress()
        } else {
            pendingLocationAddressConsumer = null
            Toast.makeText(
                context,
                screenStrings.get(R.string.common_account_billing_location_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun requestBillingAddressFromLocation(onResolved: (BillingAddress) -> Unit) {
        pendingLocationAddressConsumer = onResolved
        if (hasLocationPermission()) {
            resolvePendingLocationAddress()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    val filteredTemplates = remember(templates, selectedFilter, allFilter) {
        if (selectedFilter == allFilter) {
            templates
        } else {
            templates.filter { normalizeType(it.type) == selectedFilter }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.common_account_templates_title),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.padding(start = 8.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.go_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = hapticClick { openCreateEditor() },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.common_account_template_add),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("account_template_add"),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("account_templates_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "billing_address_hero") {
                BillingAddressHeroCard(
                    billingAddress = billingAddress,
                    isResolvingLocation = isResolvingLocation,
                    onEdit = { showBillingAddressEditor = true },
                    onUseLocation = {
                        requestBillingAddressFromLocation { address ->
                            scope.launch {
                                preferences.setBillingAddress(address)
                            }
                        }
                    },
                    onRemove = {
                        scope.launch {
                            preferences.setBillingAddress(BillingAddress())
                            Toast.makeText(
                                context,
                                screenStrings.get(R.string.billing_address_removed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }

            item(key = "filter_strip") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        (listOf(allFilter) + typeOptions).forEachIndexed { index, type ->
                            val chipStyle = if (index == 0) {
                                null
                            } else {
                                templateTypeStyle(type, emailType, phoneType, passwordType, nameType)
                            }
                            MonicaExpressiveFilterChip(
                                selected = selectedFilter == type,
                                onClick = { selectedFilter = type },
                                label = type,
                                modifier = Modifier.testTag("account_filter_$index"),
                                leadingIcon = chipStyle?.icon,
                                selectedLeadingIcon = Icons.Rounded.Check,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.common_account_templates_count, filteredTemplates.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (templates.isEmpty()) {
                item(key = "empty_all") {
                    TemplatesEmptyCard(
                        icon = Icons.Rounded.Person,
                        title = stringResource(R.string.common_account_templates_empty_title),
                        description = stringResource(R.string.common_account_templates_empty_desc),
                        actionLabel = stringResource(R.string.common_account_template_add),
                        onAction = { openCreateEditor() },
                    )
                }
            } else if (filteredTemplates.isEmpty()) {
                item(key = "empty_filtered") {
                    TemplatesEmptyCard(
                        icon = Icons.Rounded.SearchOff,
                        title = stringResource(R.string.no_results),
                        description = null,
                        actionLabel = null,
                        onAction = null,
                    )
                }
            } else {
                itemsIndexed(
                    items = filteredTemplates,
                    key = { _, template -> template.id },
                ) { index, template ->
                    CommonAccountTemplateRow(
                        template = template,
                        index = index,
                        lastIndex = filteredTemplates.lastIndex,
                        emailType = emailType,
                        accountType = accountType,
                        phoneType = phoneType,
                        passwordType = passwordType,
                        nameType = nameType,
                        onEdit = { openEditEditor(template) },
                        onDelete = { templateToDelete = template },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (showBillingAddressEditor) {
        BillingAddressEditorDialog(
            billingAddress = billingAddress,
            isResolvingLocation = isResolvingLocation,
            onDismiss = { showBillingAddressEditor = false },
            onUseLocation = { applyAddress ->
                requestBillingAddressFromLocation(applyAddress)
            },
            onSave = { address ->
                scope.launch {
                    preferences.setBillingAddress(address)
                    Toast.makeText(
                        context,
                        if (address.isEmpty()) {
                            screenStrings.get(R.string.billing_address_removed)
                        } else {
                            screenStrings.get(R.string.billing_address_saved)
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                    showBillingAddressEditor = false
                }
            },
        )
    }

    if (showEditor) {
        TemplateEditorBottomSheet(
            isEditMode = editingId != null,
            editingType = editingType,
            editingContent = editingContent,
            hasEditedContent = hasEditedContent,
            typeOptions = typeOptions,
            emailType = emailType,
            phoneType = phoneType,
            passwordType = passwordType,
            nameType = nameType,
            onTypeChange = { editingType = it },
            onContentChange = {
                editingContent = it
                hasEditedContent = true
            },
            onDismiss = { showEditor = false },
            onSave = {
                scope.launch {
                    val id = editingId
                    if (id == null) {
                        preferences.addTemplate(
                            type = normalizeType(editingType),
                            content = editingContent,
                        )
                    } else {
                        preferences.upsertTemplate(
                            CommonAccountTemplate(
                                id = id,
                                type = normalizeType(editingType),
                                content = editingContent,
                            ),
                        )
                    }
                    showEditor = false
                }
            },
        )
    }

    templateToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { templateToDelete = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.common_account_template_delete_title),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = target.content.ifBlank { stringResource(R.string.common_account_template_delete_message) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            preferences.deleteTemplate(target.id)
                            templateToDelete = null
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { templateToDelete = null },
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun BillingAddressHeroCard(
    billingAddress: BillingAddress,
    isResolvingLocation: Boolean,
    onEdit: () -> Unit,
    onUseLocation: () -> Unit,
    onRemove: () -> Unit,
) {
    val hasAddress = !billingAddress.isEmpty()

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialShapes.Clover4Leaf.toShape(),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.common_account_billing_address_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.common_account_billing_address_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                onClick = onEdit,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (hasAddress) {
                        billingAddress.formatForDisplay()
                    } else {
                        stringResource(R.string.billing_address_empty)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (hasAddress) FontWeight.Medium else FontWeight.Normal,
                    color = if (hasAddress) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onUseLocation,
                    enabled = !isResolvingLocation,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("billing_address_location"),
                ) {
                    if (isResolvingLocation) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.common_account_billing_use_location),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                FilledTonalButton(
                    onClick = onEdit,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("billing_address_edit"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (hasAddress) R.string.edit_billing_address else R.string.add_billing_address,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (hasAddress) {
                    FilledTonalIconButton(
                        onClick = onRemove,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("billing_address_remove"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.remove_billing_address),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
private fun TemplateEditorBottomSheet(
    isEditMode: Boolean,
    editingType: String,
    editingContent: String,
    hasEditedContent: Boolean,
    typeOptions: List<String>,
    emailType: String,
    phoneType: String,
    passwordType: String,
    nameType: String,
    onTypeChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val isValid = editingContent.isNotBlank()
    val callerDensity = LocalDensity.current
    val callerDirection = LocalLayoutDirection.current
    val motionEnabled = LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        CompositionLocalProvider(
            LocalDensity provides callerDensity,
            LocalLayoutDirection provides callerDirection,
        ) {
            val style = templateTypeStyle(
                type = editingType,
                emailType = emailType,
                phoneType = phoneType,
                passwordType = passwordType,
                nameType = nameType,
            )
            val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
            val spatialSpec = if (motionEnabled) MaterialTheme.motionScheme.defaultSpatialSpec<Float>() else snap()
            val badgeContainerColor by animateColorAsState(
                targetValue = style.containerColor,
                animationSpec = colorSpec,
                label = "editorBadgeContainer",
            )
            val badgeContentColor by animateColorAsState(
                targetValue = style.contentColor,
                animationSpec = colorSpec,
                label = "editorBadgeContent",
            )
            val badgeScale = remember { Animatable(1f) }
            LaunchedEffect(editingType, motionEnabled) {
                if (!motionEnabled) {
                    badgeScale.snapTo(1f)
                } else {
                    badgeScale.snapTo(0.86f)
                    badgeScale.animateTo(1f, spatialSpec)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .size(46.dp)
                            .graphicsLayer {
                                scaleX = badgeScale.value
                                scaleY = badgeScale.value
                            },
                        shape = style.badgeShape,
                        color = badgeContainerColor,
                        contentColor = badgeContentColor,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = style.icon,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (isEditMode) {
                                stringResource(R.string.common_account_template_edit)
                            } else {
                                stringResource(R.string.common_account_template_add)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.common_account_templates_create_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.common_account_template_type),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        typeOptions.forEach { option ->
                            val optionStyle = templateTypeStyle(
                                type = option,
                                emailType = emailType,
                                phoneType = phoneType,
                                passwordType = passwordType,
                                nameType = nameType,
                            )
                            MonicaExpressiveFilterChip(
                                selected = editingType == option,
                                onClick = { onTypeChange(option) },
                                label = option,
                                leadingIcon = optionStyle.icon,
                                selectedLeadingIcon = Icons.Rounded.Check,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = editingContent,
                    onValueChange = onContentChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_template_content"),
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(20.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = style.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    label = { Text(stringResource(R.string.common_account_template_content)) },
                    isError = hasEditedContent && editingContent.isBlank(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent,
                        errorBorderColor = MaterialTheme.colorScheme.error,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Button(
                        enabled = isValid,
                        onClick = onSave,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("account_template_save"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.save),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BillingAddressEditorDialog(
    billingAddress: BillingAddress,
    isResolvingLocation: Boolean,
    onDismiss: () -> Unit,
    onUseLocation: ((BillingAddress) -> Unit) -> Unit,
    onSave: (BillingAddress) -> Unit,
) {
    var streetAddress by remember(billingAddress) { mutableStateOf(billingAddress.streetAddress) }
    var apartment by remember(billingAddress) { mutableStateOf(billingAddress.apartment) }
    var city by remember(billingAddress) { mutableStateOf(billingAddress.city) }
    var stateProvince by remember(billingAddress) { mutableStateOf(billingAddress.stateProvince) }
    var postalCode by remember(billingAddress) { mutableStateOf(billingAddress.postalCode) }
    var country by remember(billingAddress) { mutableStateOf(billingAddress.country) }

    val fieldShape = RoundedCornerShape(16.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = Color.Transparent,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Surface(
                modifier = Modifier.size(46.dp),
                shape = MaterialShapes.Clover4Leaf.toShape(),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.billing_address),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        onUseLocation { resolved ->
                            streetAddress = resolved.streetAddress
                            apartment = resolved.apartment
                            city = resolved.city
                            stateProvince = resolved.stateProvince
                            postalCode = resolved.postalCode
                            country = resolved.country
                        }
                    },
                    enabled = !isResolvingLocation,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp),
                ) {
                    if (isResolvingLocation) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.common_account_billing_use_location))
                }
                OutlinedTextField(
                    value = streetAddress,
                    onValueChange = { streetAddress = it },
                    label = { Text(stringResource(R.string.street_address)) },
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apartment,
                    onValueChange = { apartment = it },
                    label = { Text(stringResource(R.string.apartment)) },
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text(stringResource(R.string.city)) },
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = stateProvince,
                        onValueChange = { stateProvince = it },
                        label = { Text(stringResource(R.string.state_province)) },
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = postalCode,
                        onValueChange = { postalCode = it },
                        label = { Text(stringResource(R.string.postal_code)) },
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = country,
                        onValueChange = { country = it },
                        label = { Text(stringResource(R.string.country)) },
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        BillingAddress(
                            streetAddress = streetAddress.trim(),
                            apartment = apartment.trim(),
                            city = city.trim(),
                            stateProvince = stateProvince.trim(),
                            postalCode = postalCode.trim(),
                            country = country.trim(),
                        ),
                    )
                },
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TemplatesEmptyCard(
    icon: ImageVector,
    title: String,
    description: String?,
    actionLabel: String?,
    onAction: (() -> Unit)?,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(60.dp),
                shape = MaterialShapes.Sunny.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (actionLabel != null && onAction != null) {
                FilledTonalButton(
                    onClick = onAction,
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CommonAccountTemplateRow(
    template: CommonAccountTemplate,
    index: Int,
    lastIndex: Int,
    emailType: String,
    accountType: String,
    phoneType: String,
    passwordType: String,
    nameType: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalizedType = when (template.type.trim().lowercase(Locale.ROOT)) {
        emailType.lowercase(Locale.ROOT), "email", "邮箱" -> emailType
        accountType.lowercase(Locale.ROOT), "account", "账号" -> accountType
        phoneType.lowercase(Locale.ROOT), "phone", "手机号", "电话" -> phoneType
        passwordType.lowercase(Locale.ROOT), "password", "密码" -> passwordType
        nameType.lowercase(Locale.ROOT), "name", "姓名" -> nameType
        else -> accountType
    }
    val style = templateTypeStyle(
        type = normalizedType,
        emailType = emailType,
        phoneType = phoneType,
        passwordType = passwordType,
        nameType = nameType,
    )
    val motionEnabled = LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val topCorner by animateDpAsState(
        targetValue = if (pressed) 14.dp else if (index == 0) 24.dp else 6.dp,
        animationSpec = cornerSpec,
        label = "accountRowTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (pressed) 14.dp else if (index == lastIndex) 24.dp else 6.dp,
        animationSpec = cornerSpec,
        label = "accountRowBottomCorner",
    )

    Surface(
        onClick = onEdit,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(
            topStart = topCorner,
            topEnd = topCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        ),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .testTag("account_template_${template.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = style.badgeShape,
                    color = style.containerColor,
                    contentColor = style.contentColor,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = style.icon,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = style.containerColor.copy(alpha = 0.55f),
                        contentColor = style.contentColor,
                    ) {
                        Text(
                            text = normalizedType,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("account_edit_${template.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.edit),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("account_delete_${template.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.delete),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = template.content,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = if (normalizedType == passwordType) FontFamily.Monospace else FontFamily.Default,
                ),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun templateTypeStyle(
    type: String,
    emailType: String,
    phoneType: String,
    passwordType: String,
    nameType: String,
): TemplateTypeStyle {
    return when (type) {
        emailType -> TemplateTypeStyle(
            icon = Icons.Rounded.Email,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            badgeShape = MaterialShapes.Clover4Leaf.toShape(),
        )
        phoneType -> TemplateTypeStyle(
            icon = Icons.Rounded.Phone,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            badgeShape = CircleShape,
        )
        passwordType -> TemplateTypeStyle(
            icon = Icons.Rounded.Lock,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            badgeShape = MaterialShapes.Cookie7Sided.toShape(),
        )
        nameType -> TemplateTypeStyle(
            icon = Icons.Rounded.Badge,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            badgeShape = MaterialShapes.SoftBurst.toShape(),
        )
        else -> TemplateTypeStyle(
            icon = Icons.Rounded.Person,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            badgeShape = RoundedCornerShape(14.dp),
        )
    }
}

@SuppressLint("MissingPermission")
private suspend fun resolveBillingAddressFromCurrentLocation(context: Context): BillingAddress? {
    if (!hasAnyLocationPermission(context)) return null

    val locationManager = context.getSystemService(LocationManager::class.java) ?: return null
    val providers = runCatching {
        locationManager.getProviders(true)
            .filter { provider ->
                provider == LocationManager.GPS_PROVIDER ||
                    provider == LocationManager.NETWORK_PROVIDER ||
                    provider == LocationManager.PASSIVE_PROVIDER
            }
    }.getOrDefault(emptyList())

    if (providers.isEmpty()) return null

    val lastKnown = providers
        .mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }
        .maxByOrNull { it.time }

    var freshLocation: Location? = null
    if (lastKnown == null) {
        for (provider in providers) {
            freshLocation = requestSingleLocation(locationManager, provider)
            if (freshLocation != null) break
        }
    }
    val location = lastKnown ?: freshLocation ?: return null

    return reverseGeocodeBillingAddress(context, location)
}

private fun hasAnyLocationPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
}

@SuppressLint("MissingPermission")
private suspend fun requestSingleLocation(
    locationManager: LocationManager,
    provider: String,
): Location? = withTimeoutOrNull(8_000L) {
    suspendCancellableCoroutine { continuation ->
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (continuation.isActive) {
                    continuation.resume(location)
                }
                runCatching { locationManager.removeUpdates(this) }
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Deprecated in Android framework")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        runCatching {
            locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }.onFailure {
            if (continuation.isActive) {
                continuation.resume(null)
            }
        }

        continuation.invokeOnCancellation {
            runCatching { locationManager.removeUpdates(listener) }
        }
    }
}

private suspend fun reverseGeocodeBillingAddress(
    context: Context,
    location: Location,
): BillingAddress? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    val geocoder = Geocoder(context, Locale.getDefault())
    val address = runCatching {
        @Suppress("DEPRECATION")
        geocoder.getFromLocation(location.latitude, location.longitude, 1)
            ?.firstOrNull()
    }.getOrNull() ?: return@withContext null

    address.toBillingAddress().takeUnless { it.isEmpty() }
}

private fun Address.toBillingAddress(): BillingAddress {
    val streetParts = listOfNotNull(
        subThoroughfare?.trim()?.takeIf { it.isNotBlank() },
        thoroughfare?.trim()?.takeIf { it.isNotBlank() },
    )
    val streetAddress = when {
        streetParts.isNotEmpty() -> streetParts.joinToString(" ")
        !featureName.isNullOrBlank() && featureName != locality -> featureName
        else -> getAddressLine(0)
            ?.substringBefore(',')
            ?.trim()
            .orEmpty()
    }

    return BillingAddress(
        streetAddress = streetAddress,
        apartment = subLocality.orEmpty(),
        city = locality ?: subAdminArea.orEmpty(),
        stateProvince = adminArea.orEmpty(),
        postalCode = postalCode.orEmpty(),
        country = countryName.orEmpty(),
    )
}
