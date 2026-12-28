@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.sheetlab

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import design.monica.details.R
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize
import java.time.*
import java.time.format.*

internal enum class GroupPolicy(val labelRes: Int) { INHERIT(R.string.lab_form_policy_inherit), ENABLE(R.string.lab_form_policy_enable), DISABLE(R.string.lab_form_policy_disable) }

internal data class PreviewGroup(
    val name: String,
    val art: GroupArt = GroupArt(),
    val notes: String = "",
    val tags: String = "",
    val expires: Boolean = false,
    val expiryMillis: Long? = null,
    val autoType: GroupPolicy = GroupPolicy.INHERIT,
    val search: GroupPolicy = GroupPolicy.INHERIT,
    val sequence: String = "",
) : java.io.Serializable

@Composable
internal fun FormDemo(onDismiss: () -> Unit, initial: PreviewGroup? = null, onSave: (PreviewGroup) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val motion = remember { MotionScheme.expressive() }
    val motionOn = LocalExpansionAnimationsEnabled.current && LocalApprovalMotionEnabled.current && ValueAnimator.areAnimatorsEnabled()

    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var groupIcon by rememberSaveable { mutableStateOf(initial?.art ?: GroupArt()) }
    var sequence by rememberSaveable { mutableStateOf(initial?.sequence.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(initial?.notes.orEmpty()) }
    var tags by rememberSaveable { mutableStateOf(initial?.tags.orEmpty()) }
    var expires by rememberSaveable { mutableStateOf(initial?.expires ?: false) }
    var expiryMillis by rememberSaveable { mutableStateOf(initial?.expiryMillis ?: LocalDate.now().plusDays(90).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var advancedOpen by rememberSaveable { mutableStateOf(false) }
    var autoType by rememberSaveable { mutableStateOf(initial?.autoType ?: GroupPolicy.INHERIT) }
    var search by rememberSaveable { mutableStateOf(initial?.search ?: GroupPolicy.INHERIT) }
    var touched by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val cleanName = name.trim()
    val nameError = when {
        cleanName.isEmpty() && (submitted || touched) -> stringResource(R.string.lab_form_error_name_required)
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
        title = stringResource(if (initial == null) R.string.lab_form_title else R.string.lab_group_settings),
        icon = if (initial == null) Icons.Rounded.CreateNewFolder else Icons.Rounded.Tune, active = active,
        confirmLabel = stringResource(if (initial == null) R.string.lab_form_save else R.string.lab_group_save), cancelLabel = stringResource(R.string.lab_form_cancel),
        onDismiss = onDismiss,
        onConfirm = {
            submitted = true
            if (cleanName.isNotEmpty()) {
                focus.clearFocus()
                onSave(PreviewGroup(cleanName, groupIcon, notes, tags, expires, expiryMillis, autoType, search, sequence))
            }
        },
    ) {
        GroupIconButton(groupIcon) { groupIcon = it }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FormField(name, { name = it; touched = true }, R.string.lab_form_name_label, R.string.lab_form_name_placeholder,
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 6.dp), modifier = Modifier.testTag("form_name"),
                icon = Icons.Rounded.Folder, errorText = nameError, imeAction = ImeAction.Next) { focus.moveFocus(FocusDirection.Down) }
            FormField(notes, { notes = it }, R.string.lab_form_notes_label, R.string.lab_form_notes_placeholder,
                Icons.AutoMirrored.Rounded.Notes, RoundedCornerShape(6.dp), Modifier.testTag("form_notes"), singleLine = false)
            FormField(tags, { tags = it }, R.string.lab_form_tags_label, R.string.lab_form_tags_placeholder,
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
                FormCardHeader(Icons.Rounded.Event, expires, stringResource(R.string.lab_form_expiry_title),
                    stringResource(if (expires) R.string.lab_form_policy_enable else R.string.lab_form_expiry_subtitle),
                    Modifier.toggleable(value = expires, role = Role.Switch, onValueChange = { expires = it }).testTag("form_expiry_switch")) {
                    Switch(checked = expires, onCheckedChange = null, thumbContent = if (expires) ({ Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null)
                }
                Reveal(open = expires) {
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Surface(onClick = { showDatePicker = true }, shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("form_expiry_date")) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.CalendarToday, null, Modifier.size(18.dp), tint = cs.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.lab_form_expiry_date_label), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(expiryText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(stringResource(R.string.lab_form_expiry_change), style = MaterialTheme.typography.labelLarge, color = cs.primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        val chevron by animateFloatAsState(if (advancedOpen) 180f else 0f, if (motionOn) motion.fastSpatialSpec() else snap(), label = "advChev")
        Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                Surface(onClick = { focus.clearFocus(); advancedOpen = !advancedOpen }, shape = RoundedCornerShape(20.dp), color = Color.Transparent, modifier = Modifier.fillMaxWidth().testTag("form_advanced_toggle")) {
                    FormCardHeader(Icons.Rounded.Tune, customPolicy || advancedOpen, stringResource(R.string.lab_form_advanced_title),
                        stringResource(if (customPolicy) R.string.lab_form_advanced_custom else R.string.lab_form_advanced_default), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), customPolicy) {
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(22.dp).rotate(chevron), tint = cs.onSurfaceVariant)
                    }
                }
                Reveal(open = advancedOpen) {
                    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PolicySelector(R.string.lab_form_policy_autotype, Icons.Rounded.Keyboard, autoType, motionOn, motion, "autotype") { autoType = it }
                        FormField(sequence, { sequence = it }, R.string.lab_form_sequence, R.string.lab_form_sequence_example,
                            Icons.Rounded.Code, RoundedCornerShape(14.dp), Modifier.testTag("form_sequence"),
                            imeAction = ImeAction.Done, textDirection = TextDirection.Ltr) { focus.clearFocus() }
                        PolicySelector(R.string.lab_form_policy_search, Icons.Rounded.Search, search, motionOn, motion, "search") { search = it }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = expiryMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { expiryMillis = it }; showDatePicker = false }) { Text(stringResource(R.string.lab_form_date_confirm)) } },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.lab_form_cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
internal fun SheetFormLayout(
    title: String, icon: ImageVector, active: Boolean, confirmLabel: String, cancelLabel: String,
    onDismiss: () -> Unit, onConfirm: () -> Unit, modifier: Modifier = Modifier, confirmEnabled: Boolean = true, fields: @Composable ColumnScope.() -> Unit,
) = Column(modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.testTag("form_root")) {
    LabHeader(title = title, icon = icon, active = active, onDismiss = onDismiss)
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = fields)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val btnPad = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        FilledTonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), contentPadding = btnPad,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("form_cancel")) { Text(cancelLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Button(onClick = onConfirm, enabled = confirmEnabled, shapes = ButtonDefaults.shapes(), contentPadding = btnPad,
            modifier = Modifier.weight(1.35f).heightIn(min = 48.dp).testTag("form_save")) {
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
            Surface(onClick = { onSelect(policy) }, color = bg, contentColor = fg, shape = RoundedCornerShape(sR, eR, eR, sR),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp).semantics { this.selected = active; role = Role.RadioButton }.testTag("form_${tagPrefix}_${policy.name.lowercase()}")) {
                Box(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(policy.labelRes), style = MaterialTheme.typography.labelMedium, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
