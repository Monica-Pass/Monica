package takagi.ru.monica.ui.screens

import androidx.compose.material3.Scaffold
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.selection.SelectionContainer
import takagi.ru.monica.ui.components.ConnectedFieldGroup
import takagi.ru.monica.ui.components.EntryTypeChip
import takagi.ru.monica.ui.components.EntryTypeChipOption
import takagi.ru.monica.ui.components.LocalConnectedFieldEdges
import takagi.ru.monica.ui.components.LocalFilledEntryForm
import takagi.ru.monica.ui.components.LocalStandaloneTemplateFields
import takagi.ru.monica.ui.components.LocalTemplateFieldShape
import takagi.ru.monica.ui.components.MonicaExposedChoiceMenu
import takagi.ru.monica.ui.components.MonicaMenuChoice
import takagi.ru.monica.ui.components.MultiStorageTargetSelectorCard
import takagi.ru.monica.ui.components.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.ui.components.MultiStorageTargetPickerBottomSheet
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.utils.GpgKeyGenerator
import takagi.ru.monica.viewmodel.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GpgKeyScreen(
    passwords: PasswordViewModel,
    onBack: () -> Unit,
    passwordId: Long? = null,
    initialTarget: StorageTarget = StorageTarget.MonicaLocal(null),
    onSaved: ((Long?) -> Unit)? = null,
    onSelectType: ((EntryTypeChipOption) -> Unit)? = null,
    getKeePassGroups: (Long) -> kotlinx.coroutines.flow.Flow<List<takagi.ru.monica.utils.KeePassGroupInfo>> = { flowOf(emptyList()) },
    editor: GpgEditorViewModel = viewModel(key = "gpg:${passwordId ?: "new"}"),
) {
    val seed = remember(passwordId, editor) {
        editor.key?.takeIf { passwordId == null }?.let { generated ->
            AddEditPasswordInitialDraft(title = editor.title.ifBlank { generated.userId },
                template = TemplateCredentialDraft("GPG_KEY", mapOf(
                    "publicKey" to generated.publicKey, "privateKey" to generated.privateKey,
                    "fingerprint" to generated.fingerprint, "userId" to generated.userId)))
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(takagi.ru.monica.ui.components.LocalTemplateTargets provides
        (takagi.ru.monica.ui.components.LocalTemplateTargets.current ?: listOf(initialTarget))) {
        AddEditPasswordScreen(viewModel = passwords, passwordId = passwordId, initialLoginType = "GPG_KEY", initialDraft = seed,
            onNavigateBack = onBack, onSaveCompleted = onSaved,
            onSwitchToWifi = { onSelectType?.invoke(EntryTypeChipOption.WIFI) },
            onSwitchToSshKey = { onSelectType?.invoke(EntryTypeChipOption.SSH_KEY) },
            onSwitchToApiToken = { onSelectType?.invoke(EntryTypeChipOption.API_TOKEN) })
    }
}

@Composable
internal fun GpgGenerationForm(editor: GpgEditorViewModel, showHeading: Boolean = true) {
    var passphraseVisible by remember { mutableStateOf(false) }
    val algorithmOptions = remember {
        listOf(3072, 4096).map { MonicaMenuChoice(it, "RSA $it", Icons.Rounded.Key) }
    }
    val noExpiryLabel = stringResource(R.string.gpg_no_expiry)
    val days365Label = stringResource(R.string.gpg_days, 365)
    val days730Label = stringResource(R.string.gpg_days, 730)
    val expiryOptions = remember(noExpiryLabel, days365Label, days730Label) {
        listOf(
            MonicaMenuChoice(365, days365Label, Icons.Rounded.Schedule),
            MonicaMenuChoice(730, days730Label, Icons.Rounded.Schedule),
            MonicaMenuChoice(0, noExpiryLabel, Icons.Rounded.Schedule),
        )
    }
    val selectedExpiryLabel = expiryOptions.firstOrNull { it.value == editor.days }?.label ?: days365Label

    CompositionLocalProvider(
        LocalFilledEntryForm provides true,
        LocalConnectedFieldEdges provides null,
        LocalTemplateFieldShape provides false,
        LocalStandaloneTemplateFields provides true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showHeading) {
                GeneratorSectionHeader(title = stringResource(R.string.gpg_options))
            }

            ConnectedFieldGroup(
                {
                    OutlinedTextField(
                        value = editor.name,
                        onValueChange = { editor.name = it },
                        enabled = !editor.busy,
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        isError = editor.nameInvalid,
                        supportingText = if (editor.nameInvalid) {
                            { Text(stringResource(R.string.gpg_name_invalid)) }
                        } else {
                            null
                        },
                        label = { Text(stringResource(R.string.gpg_name)) },
                        modifier = Modifier.fillMaxWidth().testTag("gpg_name"),
                    )
                },
                {
                    OutlinedTextField(
                        value = editor.email,
                        onValueChange = { editor.email = it },
                        enabled = !editor.busy,
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                        ),
                        isError = editor.emailInvalid,
                        supportingText = if (editor.emailInvalid) {
                            { Text(stringResource(R.string.gpg_email_invalid)) }
                        } else {
                            null
                        },
                        label = { Text(stringResource(R.string.gpg_email)) },
                        modifier = Modifier.fillMaxWidth().testTag("gpg_email"),
                    )
                },
            )

            ConnectedFieldGroup(
                {
                    GpgOptionDropdown(
                        label = stringResource(R.string.ssh_key_algorithm_label),
                        value = "RSA ${editor.bits}",
                        selectedValue = editor.bits,
                        options = algorithmOptions,
                        leadingIcon = Icons.Rounded.Key,
                        enabled = !editor.busy,
                        onSelect = { editor.bits = it },
                    )
                },
                {
                    GpgOptionDropdown(
                        label = stringResource(R.string.gpg_expiry),
                        value = selectedExpiryLabel,
                        selectedValue = editor.days,
                        options = expiryOptions,
                        leadingIcon = Icons.Rounded.Schedule,
                        enabled = !editor.busy,
                        onSelect = { editor.days = it },
                    )
                },
            )

            OutlinedTextField(
                value = editor.passphrase,
                onValueChange = { editor.passphrase = it },
                enabled = !editor.busy,
                singleLine = true,
                saveTextState = false,
                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                label = { Text(stringResource(R.string.gpg_passphrase)) },
                visualTransformation = if (passphraseVisible) {
                    androidx.compose.ui.text.input.VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { passphraseVisible = !passphraseVisible }) {
                        Icon(
                            imageVector = if (passphraseVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (passphraseVisible) R.string.hide_password else R.string.show_password
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("gpg_passphrase"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GpgOptionDropdown(
    label: String,
    value: String,
    selectedValue: Int,
    options: List<MonicaMenuChoice<Int>>,
    leadingIcon: ImageVector,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    val menuLock = rememberGeneratorMenuLockState()
    var expanded by remember(menuLock.lockGeneration) { mutableStateOf(false) }
    val effectiveExpanded = expanded && enabled && !menuLock.locked
    LaunchedEffect(enabled, menuLock.locked) {
        if (!enabled || menuLock.locked) {
            expanded = false
        }
    }
    ExposedDropdownMenuBox(
        expanded = effectiveExpanded,
        onExpandedChange = { if (enabled && !menuLock.locked) expanded = it },
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            leadingIcon = { Icon(leadingIcon, contentDescription = null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(effectiveExpanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        if (!menuLock.locked) {
            key(menuLock.lockGeneration) {
                MonicaExposedChoiceMenu(
                    expanded = effectiveExpanded,
                    onDismissRequest = { expanded = false },
                    choices = options,
                    selectedValue = selectedValue,
                    onSelect = { option -> menuLock.dispatchIfCurrent { if (enabled) onSelect(option) } },
                )
            }
        }
    }
}

internal enum class GpgExportKind { PUBLIC, PRIVATE, PAIR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GpgKeyResult(key: GpgKeyGenerator.Key, privateVisible: Boolean, onReveal: () -> Unit,
    onCopy: (String, Boolean) -> Unit, onExport: (GpgExportKind) -> Unit,
    onCreateEntry: (() -> Unit)? = null) {
    val menuLock = rememberGeneratorMenuLockState()
    var actions by remember(key, menuLock.lockGeneration) { mutableStateOf(false) }
    Box {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.testTag("gpg_result").clickable { menuLock.dispatchIfCurrent { actions = true } }) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(key.userId, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { menuLock.dispatchIfCurrent { actions = true } }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_options)) }
            }
            SelectionContainer { Text(key.fingerprint.chunked(4).joinToString(" "), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("gpg_fingerprint")) }
            if (privateVisible) SelectionContainer { Text(key.privateKey, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("gpg_private")) }
        }
    }
    if (!menuLock.locked) {
        key(menuLock.lockGeneration) {
            val publicActions = listOf(
                GeneratorKeyAction(R.string.gpg_copy_public, Icons.Rounded.Key) {
                    menuLock.dispatchIfCurrent { onCopy(key.publicKey, false) }
                },
                GeneratorKeyAction(R.string.gpg_copy_fingerprint, Icons.Rounded.Fingerprint) {
                    menuLock.dispatchIfCurrent { onCopy(key.fingerprint, false) }
                },
                GeneratorKeyAction(R.string.gpg_export_public, Icons.Rounded.SaveAlt) {
                    menuLock.dispatchIfCurrent { onExport(GpgExportKind.PUBLIC) }
                },
            )
            val privateActions = if (key.privateKey.isNotBlank()) listOf(
                GeneratorKeyAction(R.string.gpg_copy_private, Icons.Rounded.Lock) {
                    menuLock.dispatchIfCurrent { onCopy(key.privateKey, true) }
                },
                GeneratorKeyAction(R.string.gpg_export_private, Icons.Rounded.SaveAlt) {
                    menuLock.dispatchIfCurrent { onExport(GpgExportKind.PRIVATE) }
                },
                GeneratorKeyAction(R.string.gpg_export_pair, Icons.Rounded.SaveAlt) {
                    menuLock.dispatchIfCurrent { onExport(GpgExportKind.PAIR) }
                },
            ) else emptyList()
            val createActions = onCreateEntry?.let { create ->
                listOf(GeneratorKeyAction(R.string.gpg_create_entry, Icons.Rounded.Add) {
                    menuLock.dispatchIfCurrent(create)
                })
            }.orEmpty()
            GeneratorKeyActionMenu(actions, { actions = false }, listOf(publicActions, privateActions, createActions), "gpg_actions")
        }
    }
    }
}

@Composable
internal fun GpgGeneratedResult(key: GpgKeyGenerator.Key, onCreateEntry: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var visible by remember(key.fingerprint) { mutableStateOf(false) }
    var exportText by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pgp-keys")) { uri ->
        val value = exportText
        exportText = ""
        if (uri != null) scope.launch {
            try { withContext(Dispatchers.IO) { require(value.isNotBlank()); context.contentResolver.openOutputStream(uri)?.use { it.write(value.toByteArray(Charsets.UTF_8)) } ?: error("Cannot export key") } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failed = true }
        }
    }
    Column {
        if (failed) Text(stringResource(R.string.gpg_export_error), color = MaterialTheme.colorScheme.error)
        GpgKeyResult(key, visible, { visible = !visible }, { value, secret -> ClipboardUtils.copyToClipboard(context, value, "GPG key", sensitive = secret) }, { kind ->
            exportText = when (kind) { GpgExportKind.PUBLIC -> key.publicKey; GpgExportKind.PRIVATE -> key.privateKey; GpgExportKind.PAIR -> key.publicKey.trimEnd() + "\n" + key.privateKey.trimStart() }
            export.launch("gpg-key.asc")
        }, onCreateEntry)
    }
}

@Composable
internal fun GpgDetailContent(fields: List<CustomField>, privateKey: String, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf<GpgKeyGenerator.Key?>(null) }
    var failed by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var exportText by remember { mutableStateOf("") }
    LaunchedEffect(fields, privateKey) {
        key = null
        visible = false
        failed = false
        try {
            key = withContext(Dispatchers.Default) {
                val public = GpgKeyGenerator.parse(GpgEntryFields.publicKey(fields.associate { it.title to it.value }))
                if (privateKey.isBlank()) public else GpgKeyGenerator.parse(privateKey).also {
                    require(it.fingerprint == public.fingerprint)
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pgp-keys")) { uri ->
        val value = exportText
        exportText = ""
        if (uri != null) scope.launch {
            try { withContext(Dispatchers.IO) {
                require(value.isNotBlank()) { "Key is no longer available" }
                context.contentResolver.openOutputStream(uri)?.use { it.write(value.toByteArray(Charsets.UTF_8)) }
                    ?: error("Cannot export key")
            } } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failed = true }
        }
    }
    Column(modifier.then(if (embedded) Modifier.fillMaxWidth() else Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp))) {
        Text(stringResource(R.string.gpg_title), style = MaterialTheme.typography.titleLarge)
        if (failed) Text(stringResource(R.string.gpg_error), color = MaterialTheme.colorScheme.error)
        key?.let { data ->
            GpgKeyResult(data, visible, { visible = !visible }, { text, secret ->
                ClipboardUtils.copyToClipboard(context, text, "GPG key", sensitive = secret)
            }, { kind ->
                exportText = when (kind) {
                    GpgExportKind.PUBLIC -> data.publicKey
                    GpgExportKind.PRIVATE -> data.privateKey
                    GpgExportKind.PAIR -> data.publicKey.trimEnd() + "\n" + data.privateKey.trimStart()
                }
                export.launch("gpg-key.asc")
            })
        }
    }
}
