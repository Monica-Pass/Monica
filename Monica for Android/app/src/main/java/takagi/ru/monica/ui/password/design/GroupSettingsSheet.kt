@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.password.design

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.*
import takagi.ru.monica.bitwarden.ui.BitwardenExpandableSection
import takagi.ru.monica.bitwarden.ui.rememberBitwardenVaultMotion
import takagi.ru.monica.keepass.KeePassNativeGroupRecord
import takagi.ru.monica.keepass.KeePassNativeGroupUpdate
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy
import app.keemobile.kotpass.models.CustomIcon
import app.keemobile.kotpass.constants.GroupOverride
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize
import java.time.*
import java.time.format.*

@Composable
private fun Reveal(open: Boolean, content: @Composable () -> Unit) {
    BitwardenExpandableSection(rememberBitwardenVaultMotion(open), content = content)
}

internal fun groupShape(first: Boolean, last: Boolean): RoundedCornerShape {
    val top = if (first) 22.dp else 5.dp
    val bottom = if (last) 22.dp else 5.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun GroupHeader(title: String, icon: ImageVector, active: Boolean, onDismiss: () -> Unit, count: Int? = null) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ApprovalMorphingBadge(icon, active, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf,
            cs.tertiaryContainer, cs.onTertiaryContainer, cs.primaryContainer, cs.onPrimaryContainer)
        Text(title, Modifier.weight(1f).padding(horizontal = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (count != null) Text("$count", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        IconButton(hapticClick(onDismiss), Modifier.testTag("close")) {
            Icon(Icons.Rounded.Close, stringResource(R.string.close))
        }
    }
}

private enum class GroupPolicy(val labelRes: Int, val native: GroupOverride) {
    INHERIT(R.string.kp_folder_inherit, GroupOverride.Inherit),
    ENABLE(R.string.enabled, GroupOverride.Enabled),
    DISABLE(R.string.disabled, GroupOverride.Disabled);

    companion object {
        fun from(value: GroupOverride?) = entries.firstOrNull { it.native == value } ?: INHERIT
    }
}

@Composable
internal fun GroupSettingsSheet(
    initial: KeePassNativeGroupRecord?,
    icons: Map<UUID, CustomIcon>,
    onDismiss: () -> Unit,
    onSave: (KeePassNativeGroupUpdate, (String?) -> Unit) -> Unit,
) {
    var saving by remember { mutableStateOf(false) }
    val dismiss = { if (!saving) onDismiss() }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !saving })
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheet,
        properties = ModalBottomSheetProperties(securePolicy = rememberDialogScreenshotPolicy()),
        containerColor = approvalSheetContainerColor()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            GroupSettingsForm(initial, icons, saving, { saving = it }, dismiss, onSave)
        }
    }
}

@Composable
private fun GroupSettingsForm(
    initial: KeePassNativeGroupRecord?,
    icons: Map<UUID, CustomIcon>,
    saving: Boolean,
    setSaving: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (KeePassNativeGroupUpdate, (String?) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val iconError = stringResource(R.string.keepass_native_custom_icon_invalid)
    val zone = remember { ZoneId.systemDefault() }
    val originalDate = remember { initial?.times?.expiryTime?.atZone(zone)?.toLocalDate() }
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val motion = remember { MotionScheme.expressive() }
    val motionOn = LocalExpansionAnimationsEnabled.current && LocalApprovalMotionEnabled.current && ValueAnimator.areAnimatorsEnabled()

    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var groupIcon by remember { mutableStateOf(initial?.artwork() ?: GroupArt()) }
    var sequence by remember { mutableStateOf(initial?.defaultAutoTypeSequence.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var tags by remember { mutableStateOf(initial?.tags?.joinToString(", ").orEmpty()) }
    var expires by remember { mutableStateOf(initial?.times?.expires == true) }
    var expiryMillis by remember { mutableStateOf((originalDate ?: LocalDate.now().plusDays(30)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var advancedOpen by remember { mutableStateOf(false) }
    var autoType by remember { mutableStateOf(GroupPolicy.from(initial?.enableAutoType)) }
    var search by remember { mutableStateOf(GroupPolicy.from(initial?.enableSearching)) }
    var touched by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    val cleanName = name.trim()
    val nameError = when {
        cleanName.isEmpty() && (submitted || touched) -> stringResource(R.string.keepass_error_group_name_required)
        else -> null
    }
    val expiryDate = remember(expiryMillis) { Instant.ofEpochMilli(expiryMillis).atZone(ZoneOffset.UTC).toLocalDate() }
    // Use the same localized resources as the sheet labels, even in a separate dialog window.
    val locale = LocalResources.current.configuration.locales[0]
    val expiryText = remember(expiryDate, locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(expiryDate)
    }
    val parsedTags = remember(tags) { tags.split(',', ';', '،', '，').map(String::trim).filter(String::isNotEmpty).distinct() }
    val customPolicy = autoType != GroupPolicy.INHERIT || search != GroupPolicy.INHERIT || sequence.isNotBlank()
    val active = cleanName.isNotEmpty() || notes.isNotBlank() || parsedTags.isNotEmpty() || expires || customPolicy || groupIcon.icon != GroupIcon.Folder

    SheetFormLayout(
        title = stringResource(if (initial == null) R.string.keepass_native_create_group else R.string.keepass_native_group_properties),
        icon = if (initial == null) Icons.Rounded.CreateNewFolder else Icons.Rounded.Tune, active = active,
        confirmLabel = stringResource(if (initial == null) R.string.create else R.string.save), cancelLabel = stringResource(R.string.cancel),
        onDismiss = onDismiss,
        confirmEnabled = !saving && cleanName.isNotEmpty(),
        onConfirm = {
            submitted = true
            if (cleanName.isNotEmpty()) {
                focus.clearFocus()
                val update = KeePassNativeGroupUpdate(
                    name = cleanName.takeIf { it != initial?.name?.trim() },
                    notes = notes.takeIf { it != initial?.notes },
                    tags = parsedTags.takeIf { tags != initial?.tags?.joinToString(", ") },
                    expires = expires.takeIf { it != initial?.times?.expires },
                    expiryTime = if (expires && expiryDate != originalDate) expiryDate.atStartOfDay(zone).toInstant() else null,
                    defaultAutoTypeSequence = sequence.takeIf { initial == null || it != initial.defaultAutoTypeSequence.orEmpty() },
                    enableAutoType = autoType.native.takeIf { it != initial?.enableAutoType },
                    enableSearching = search.native.takeIf { it != initial?.enableSearching },
                )
                val selected = groupIcon
                setSaving(true)
                error = null
                scope.launch {
                    val prepared = try {
                        withContext(Dispatchers.Default) { update.withGroupArt(selected, initial) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = iconError
                        setSaving(false)
                        return@launch
                    }
                    onSave(prepared) { failure ->
                        setSaving(false)
                        error = failure
                    }
                }
            }
        },
    ) {
        error?.let { Text(it, color = cs.error) }
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        GroupIconButton(groupIcon, icons) { groupIcon = it }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FormField(name, { name = it; touched = true }, R.string.folder_name, R.string.kp_folder_example,
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 6.dp), modifier = Modifier.testTag("group_name"),
                icon = Icons.Rounded.Folder, errorText = nameError, imeAction = ImeAction.Next) { focus.moveFocus(FocusDirection.Down) }
            FormField(notes, { notes = it }, R.string.notes, R.string.permission_importance_optional,
                Icons.AutoMirrored.Rounded.Notes, RoundedCornerShape(6.dp), Modifier.testTag("form_notes"), singleLine = false)
            FormField(tags, { tags = it }, R.string.note_tags, R.string.note_tags_placeholder,
                Icons.Rounded.Tag, RoundedCornerShape(6.dp, 6.dp, 20.dp, 20.dp), Modifier.testTag("form_tags"), imeAction = ImeAction.Done) { focus.clearFocus() }
            var lastTags by remember { mutableStateOf(parsedTags) }
            if (parsedTags.isNotEmpty()) SideEffect { lastTags = parsedTags }
            Reveal(open = parsedTags.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 4.dp, top = 8.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    parsedTags.ifEmpty { lastTags }.forEach { tag ->
                        Surface(shape = CircleShape, color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer) {
                            Text(tag, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }

        Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                FormCardHeader(Icons.Rounded.Event, expires, stringResource(R.string.keepass_entry_expires),
                    stringResource(if (expires) R.string.enabled else R.string.keepass_entry_never_expires),
                    Modifier.hapticSwitchToggleable(value = expires, role = Role.Switch, onValueChange = { expires = it }).testTag("form_expiry_switch")) {
                    Switch(checked = expires, onCheckedChange = null, thumbContent = if (expires) ({ Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null)
                }
                Reveal(open = expires) {
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Surface(onClick = hapticClick { showDatePicker = true }, shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("form_expiry_date")) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.CalendarToday, null, Modifier.size(18.dp), tint = cs.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.expiry_date), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(expiryText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(stringResource(R.string.qs_change), style = MaterialTheme.typography.labelLarge, color = cs.primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        val chevron by animateFloatAsState(if (advancedOpen) 180f else 0f, if (motionOn) motion.fastSpatialSpec() else snap(), label = "advChev")
        Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                Surface(onClick = hapticClick { focus.clearFocus(); advancedOpen = !advancedOpen }, shape = RoundedCornerShape(20.dp), color = Color.Transparent, modifier = Modifier.fillMaxWidth().testTag("group_advanced")) {
                    FormCardHeader(Icons.Rounded.Tune, customPolicy || advancedOpen, stringResource(R.string.advanced_options),
                        stringResource(if (customPolicy) R.string.color_scheme_custom else R.string.keepass_native_policy_inherit), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), customPolicy) {
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(22.dp).rotate(chevron), tint = cs.onSurfaceVariant)
                    }
                }
                Reveal(open = advancedOpen) {
                    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PolicySelector(R.string.keepass_native_auto_type, Icons.Rounded.Keyboard, autoType, motionOn, motion, "autotype") { autoType = it }
                        FormField(sequence, { sequence = it }, R.string.keepass_native_default_auto_type_sequence, R.string.kp_sequence_example,
                            Icons.Rounded.Code, RoundedCornerShape(14.dp), Modifier.testTag("group_sequence"),
                            imeAction = ImeAction.Done, textDirection = TextDirection.Ltr) { focus.clearFocus() }
                        PolicySelector(R.string.kp_folder_search, Icons.Rounded.Search, search, motionOn, motion, "search") { search = it }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = expiryMillis,
            yearRange = minOf(1900, expiryDate.year)..maxOf(2100, expiryDate.year))
        DatePickerDialog(
            properties = androidx.compose.ui.window.DialogProperties(securePolicy = rememberDialogScreenshotPolicy()),
            onDismissRequest = { showDatePicker = false },
            confirmButton = { TextButton(onClick = hapticClick { state.selectedDateMillis?.let { expiryMillis = it }; showDatePicker = false }) { Text(stringResource(R.string.filter_panel_done)) } },
            dismissButton = { TextButton(onClick = hapticClick { showDatePicker = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun SheetFormLayout(
    title: String, icon: ImageVector, active: Boolean, confirmLabel: String, cancelLabel: String,
    onDismiss: () -> Unit, onConfirm: () -> Unit, modifier: Modifier = Modifier, confirmEnabled: Boolean = true, fields: @Composable ColumnScope.() -> Unit,
) = Column(modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.testTag("form_root")) {
    GroupHeader(title = title, icon = icon, active = active, onDismiss = onDismiss)
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = fields)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val btnPad = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        FilledTonalButton(onClick = hapticClick(onDismiss), shapes = ButtonDefaults.shapes(), contentPadding = btnPad,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("form_cancel")) { Text(cancelLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Button(onClick = hapticClick(onConfirm), enabled = confirmEnabled, shapes = ButtonDefaults.shapes(), contentPadding = btnPad,
            modifier = Modifier.weight(1.35f).heightIn(min = 48.dp).testTag("group_create")) {
            Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(confirmLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FormField(
    value: String, onValueChange: (String) -> Unit, labelRes: Int, placeholderRes: Int, icon: ImageVector? = null, shape: Shape,
    modifier: Modifier = Modifier, errorText: String? = null, singleLine: Boolean = true, imeAction: ImeAction = ImeAction.Default,
    textDirection: TextDirection = TextDirection.Content, onIme: () -> Unit = {},
) = Column(Modifier.fillMaxWidth()) {
    val cs = MaterialTheme.colorScheme
    TextField(
        value = value, onValueChange = onValueChange, modifier = modifier.fillMaxWidth().animateMonicaContentSize(), shape = shape, isError = errorText != null,
        label = { Text(stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = textDirection),
        placeholder = { Text(stringResource(placeholderRes), style = MaterialTheme.typography.bodyMedium.copy(textDirection = textDirection), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { if (icon != null) Icon(icon, null, Modifier.size(20.dp)) }, singleLine = singleLine,
        minLines = if (singleLine) 1 else 2, maxLines = if (singleLine) 1 else 4,
        keyboardOptions = KeyboardOptions(imeAction = imeAction), keyboardActions = KeyboardActions(onNext = { onIme() }, onDone = { onIme() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = cs.surfaceContainerHighest, unfocusedContainerColor = cs.surfaceContainerHigh, errorContainerColor = cs.errorContainer.copy(alpha = 0.45f),
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
    )
    FormErrorReveal(errorText)
}

@Composable
private fun FormErrorReveal(errorText: String?) {
    val cs = MaterialTheme.colorScheme
    var last by remember { mutableStateOf("") }
    if (errorText != null) SideEffect { last = errorText }
    Reveal(open = errorText != null) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(16.dp), tint = cs.error)
            Text(errorText ?: last, style = MaterialTheme.typography.labelMedium, color = cs.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FormCardHeader(
    icon: ImageVector, active: Boolean, title: String, subtitle: String, modifier: Modifier = Modifier, subtitleAccent: Boolean = false, trailing: @Composable () -> Unit,
) = Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(12.dp), color = if (active) cs.primaryContainer else cs.surfaceContainerHigh,
        contentColor = if (active) cs.onPrimaryContainer else cs.onSurfaceVariant, modifier = Modifier.size(36.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(18.dp)) }
    }
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (subtitleAccent) cs.primary else cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    trailing()
}

@Composable
private fun PolicySelector(
    labelRes: Int, icon: ImageVector, selected: GroupPolicy, motionOn: Boolean, motion: MotionScheme, tagPrefix: String, onSelect: (GroupPolicy) -> Unit,
) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        GroupPolicy.entries.forEachIndexed { idx, policy ->
            val active = selected == policy
            val sR by animateDpAsState(if (active || idx == 0) 16.dp else 5.dp, if (motionOn) motion.fastSpatialSpec() else snap(), label = "pS")
            val eR by animateDpAsState(if (active || idx == GroupPolicy.entries.lastIndex) 16.dp else 5.dp, if (motionOn) motion.fastSpatialSpec() else snap(), label = "pE")
            val bg by animateColorAsState(if (active) cs.secondaryContainer else cs.surfaceContainerHigh, if (motionOn) motion.fastEffectsSpec() else snap(), label = "pB")
            val fg by animateColorAsState(if (active) cs.onSecondaryContainer else cs.onSurfaceVariant, if (motionOn) motion.fastEffectsSpec() else snap(), label = "pF")
            Surface(onClick = hapticClick { onSelect(policy) }, color = bg, contentColor = fg, shape = RoundedCornerShape(sR, eR, eR, sR),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).semantics { this.selected = active; role = Role.RadioButton }.testTag("form_${tagPrefix}_${policy.name.lowercase()}")) {
                Box(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(policy.labelRes), style = MaterialTheme.typography.labelMedium, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
