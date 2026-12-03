package takagi.ru.monica.ui.components

import takagi.ru.monica.ui.components.MonicaSlider as Slider
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.GeneratorPreferences
import takagi.ru.monica.data.toSymbolPasswordGeneratorOptions
import takagi.ru.monica.ui.password.TopActionsMenuItem
import takagi.ru.monica.ui.password.TopActionsMenuPopup
import takagi.ru.monica.util.PasswordGenerator

internal data class GeneratorSuggestion(val label: String, val value: String)
private enum class CredentialGeneratorKind(val title: Int, val icon: ImageVector) {
    SYMBOL(R.string.cg_symbols, Icons.Rounded.Tag),
    PHRASE(R.string.generator_passphrase, Icons.Rounded.TextFields),
    PIN(R.string.pin_code, Icons.Rounded.Pin),
    USERNAME(R.string.cg_random_username, Icons.Rounded.Person),
    EMAIL(R.string.cg_email_alias, Icons.Rounded.AlternateEmail),
}

/** Shared entry generators. Results stay in memory until the user explicitly applies them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CredentialGeneratorSheet(
    username: Boolean,
    suggestions: List<GeneratorSuggestion>,
    preferences: GeneratorPreferences = GeneratorPreferences(),
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val context = LocalContext.current
    val callerDensity = LocalDensity.current
    val callerDirection = LocalLayoutDirection.current
    val defaults = remember(preferences) { preferences.toSymbolPasswordGeneratorOptions() }
    var kind by remember { mutableStateOf(if (username) CredentialGeneratorKind.USERNAME else CredentialGeneratorKind.SYMBOL) }
    var menu by remember { mutableStateOf(false) }
    var length by remember { mutableIntStateOf(if (username) 12 else defaults.length) }
    var words by remember { mutableIntStateOf(preferences.passphraseWordCount.coerceIn(3, 12)) }
    var pinLength by remember { mutableIntStateOf(preferences.pinLength.coerceIn(3, 9)) }
    var aliasLength by remember { mutableIntStateOf(5) }
    var email by remember { mutableStateOf(suggestions.firstOrNull { android.util.Patterns.EMAIL_ADDRESS.matcher(it.value).matches() }?.value.orEmpty()) }
    var upper by remember { mutableStateOf(defaults.includeUppercase) }
    var lower by remember { mutableStateOf(defaults.includeLowercase) }
    var numbers by remember { mutableStateOf(defaults.includeNumbers) }
    var symbols by remember { mutableStateOf(defaults.includeSymbols) }
    var similar by remember { mutableStateOf(defaults.excludeSimilar) }
    var upperMin by remember { mutableIntStateOf(defaults.uppercaseMin.coerceAtMost(128)) }
    var lowerMin by remember { mutableIntStateOf(defaults.lowercaseMin.coerceAtMost(128)) }
    var numberMin by remember { mutableIntStateOf(defaults.numbersMin.coerceAtMost(128)) }
    var symbolMin by remember { mutableIntStateOf(defaults.symbolsMin.coerceAtMost(128)) }
    var nonce by remember { mutableIntStateOf(0) }
    val draft = listOf(kind, length, words, pinLength, aliasLength, email, upper, lower, numbers, symbols,
        similar, upperMin, lowerMin, numberMin, symbolMin, nonce)
    val sliderInteractions = remember { MutableInteractionSource() }
    val dragging by sliderInteractions.collectIsDraggedAsState()
    var result by remember { mutableStateOf("") }
    var completedDraft by remember { mutableStateOf<List<Any>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val minimumTotal = (if (upper) upperMin else 0) + (if (lower) lowerMin else 0) +
        (if (numbers) numberMin else 0) + (if (symbols) symbolMin else 0)
    val valid = when (kind) {
        CredentialGeneratorKind.SYMBOL -> (upper || lower || numbers || symbols) && minimumTotal <= length
        CredentialGeneratorKind.EMAIL -> android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
        else -> true
    }
    LaunchedEffect(draft, dragging) {
        if (valid && !dragging) {
            result = withContext(Dispatchers.Default) {
                runCatching {
                    when (kind) {
                        CredentialGeneratorKind.SYMBOL -> PasswordGenerator.generatePassword(length, upper, lower, numbers, symbols,
                            defaults.allowedSymbols, similar, defaults.excludeAmbiguous,
                            if (upper) upperMin else 0, if (lower) lowerMin else 0,
                            if (numbers) numberMin else 0, if (symbols) symbolMin else 0)
                        CredentialGeneratorKind.PHRASE -> PasswordGenerator.generatePassphrase(words,
                            preferences.passphraseDelimiter, preferences.passphraseCapitalize, preferences.passphraseIncludeNumber,
                            preferences.passphraseCustomWord, preferences.passphraseCustomWords.lines(), context)
                        CredentialGeneratorKind.PIN -> PasswordGenerator.generatePinCode(pinLength)
                        CredentialGeneratorKind.USERNAME -> PasswordGenerator.generatePassword(length,
                            includeUppercase = false, includeLowercase = true, includeNumbers = true, includeSymbols = false)
                        CredentialGeneratorKind.EMAIL -> {
                            val base = email.trim()
                            val suffix = PasswordGenerator.generatePassword(aliasLength, false, true, true, false)
                            base.substringBeforeLast('@') + "+" + suffix + "@" + base.substringAfterLast('@')
                        }
                    }
                }.getOrDefault("")
            }
            failed = result.isEmpty()
            completedDraft = draft
        }
    }
    val canApply = valid && !dragging && completedDraft == draft && result.isNotEmpty()
    val modeOptions = remember(username) {
        if (username) {
            listOf(CredentialGeneratorKind.USERNAME, CredentialGeneratorKind.EMAIL)
        } else {
            listOf(CredentialGeneratorKind.SYMBOL, CredentialGeneratorKind.PHRASE, CredentialGeneratorKind.PIN)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CompositionLocalProvider(
            LocalDensity provides callerDensity,
            LocalLayoutDirection provides callerDirection,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .testTag("credential_generator_scroll")
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(if (username) R.string.cg_username_title else R.string.password_generator_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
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
                Box {
                    FilledTonalButton(
                        onClick = { menu = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("generator_kind"),
                    ) {
                        Icon(
                            imageVector = kind.icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(kind.title),
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = if (menu) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).testTag("generator_kind_chevron"),
                        )
                    }
                    TopActionsMenuPopup(
                        expanded = menu,
                        onDismiss = { menu = false },
                    ) {
                        modeOptions.forEach { option ->
                            val isSelected = option == kind
                            TopActionsMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(option.title),
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.Check else option.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    kind = option
                                    menu = false
                                },
                                modifier = Modifier
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .semantics { selected = isSelected }
                                    .testTag("generator_kind_${option.name}"),
                            )
                        }
                    }
                }
                val hasError = !valid || (failed && completedDraft == draft)
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (hasError) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .height(96.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                val availableWidth = with(LocalDensity.current) { maxWidth.roundToPx() }
                                val availableHeight = with(LocalDensity.current) { maxHeight.roundToPx() }
                                if (hasError) {
                                    Text(
                                        text = stringResource(if (kind == CredentialGeneratorKind.EMAIL) R.string.cg_valid_email else R.string.cg_invalid_options),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .testTag("generator_error"),
                                    )
                                } else {
                                    SelectionContainer(
                                        Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        val colored = buildAnnotatedString {
                                            result.forEach { char ->
                                                withStyle(SpanStyle(color = when {
                                                    char.isDigit() -> MaterialTheme.colorScheme.primary
                                                    !char.isLetter() -> MaterialTheme.colorScheme.tertiary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                })) { append(char) }
                                            }
                                        }
                                        val measurer = rememberTextMeasurer()
                                        val baseStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace)
                                        val resultStyle = remember(colored, baseStyle, availableWidth, availableHeight, measurer) {
                                            // Measure before drawing: no intermediate font-size states or flashing layout.
                                            listOf(1f, .9f, .8f, .7f, .6f, .5f).map { scale ->
                                                baseStyle.copy(fontSize = baseStyle.fontSize * scale, lineHeight = baseStyle.lineHeight * scale)
                                            }.let { styles ->
                                                styles.firstOrNull { style ->
                                                    measurer.measure(colored, style, constraints = Constraints(maxWidth = availableWidth)).size.height <= availableHeight
                                                } ?: styles.last()
                                            }
                                        }
                                        Text(colored, Modifier.fillMaxWidth().testTag("generator_result"), style = resultStyle)
                                    }
                                }
                            }
                        }
                        // Actions sit below the full-width result, including on narrow screens and large fonts.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalIconButton(
                                onClick = { nonce++ },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("generator_refresh"),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.regenerate),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { if (canApply) onApply(result) },
                                enabled = canApply,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("generator_apply"),
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.cg_use), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (suggestions.isNotEmpty()) {
                    // LazyRow measures visible items only. Reserve identical text slots so scrolling
                    // from a short suggestion to a long one cannot resize the sheet or move its controls.
                    val suggestionTitleStyle = MaterialTheme.typography.labelMedium
                    val suggestionValueStyle = MaterialTheme.typography.bodyLarge
                    val suggestionHeight = with(LocalDensity.current) {
                        suggestionTitleStyle.lineHeight.toDp() + suggestionValueStyle.lineHeight.toDp() * 2
                    } + 40.dp
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.cg_saved_suggestions),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(suggestionHeight)
                                .testTag("generator_suggestions"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(suggestions) { index, suggestion ->
                                Surface(
                                    onClick = { onApply(suggestion.value) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                    ),
                                    modifier = Modifier
                                        .height(suggestionHeight)
                                        .widthIn(min = 164.dp, max = 264.dp)
                                        .testTag("generator_suggestion_$index"),
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = suggestion.label,
                                            style = suggestionTitleStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = suggestion.value,
                                            style = suggestionValueStyle,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            minLines = 2,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val count = when (kind) {
                    CredentialGeneratorKind.PHRASE -> words
                    CredentialGeneratorKind.PIN -> pinLength
                    CredentialGeneratorKind.EMAIL -> aliasLength
                    else -> length
                }
                val range = when (kind) {
                    CredentialGeneratorKind.PHRASE -> 3..12
                    CredentialGeneratorKind.PIN -> 3..9
                    CredentialGeneratorKind.EMAIL -> 3..16
                    CredentialGeneratorKind.USERNAME -> 4..32
                    else -> 4..128
                }
                fun setCount(value: Int) { when (kind) {
                    CredentialGeneratorKind.PHRASE -> words = value
                    CredentialGeneratorKind.PIN -> pinLength = value
                    CredentialGeneratorKind.EMAIL -> aliasLength = value
                    else -> length = value
                } }
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(if (kind == CredentialGeneratorKind.PHRASE) R.string.cg_words else R.string.cg_length),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            GeneratorStepper(count, range, "length", ::setCount)
                        }
                        Slider(
                            count.toFloat(),
                            { setCount(it.toInt()) },
                            valueRange = range.first.toFloat()..range.last.toFloat(),
                            interactionSource = sliderInteractions,
                            steps = if (range.last > 32) 0 else range.last - range.first - 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generator_length_slider"),
                        )
                    }
                }
                if (kind == CredentialGeneratorKind.EMAIL) {
                    androidx.compose.material3.OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(stringResource(R.string.field_email)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AlternateEmail,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        isError = email.isNotBlank() && !valid,
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generator_email"),
                    )
                }
                if (kind == CredentialGeneratorKind.SYMBOL) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GeneratorOption(stringResource(R.string.uppercase_az), upper, { upper = it }, upperMin, { upperMin = it }, 0, "upper")
                    GeneratorOption(stringResource(R.string.lowercase_az), lower, { lower = it }, lowerMin, { lowerMin = it }, 1, "lower")
                    GeneratorOption(stringResource(R.string.numbers_09), numbers, { numbers = it }, numberMin, { numberMin = it }, 2, "numbers")
                    GeneratorOption(stringResource(R.string.symbols), symbols, { symbols = it }, symbolMin, { symbolMin = it }, 3, "symbols")
                    Surface(shape = entryGroupShape(4, 5), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.exclude_similar),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Switch(similar, { similar = it }, modifier = Modifier.testTag("generator_similar"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratorStepper(value: Int, range: IntRange, tag: String, onChange: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(2.dp),
        ) {
            IconButton(
                onClick = { onChange(value - 1) },
                enabled = value > range.first,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("generator_${tag}_decrease"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.cg_decrease),
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(min = 32.dp)
                    .padding(horizontal = 4.dp)
                    .testTag("generator_${tag}_value"),
            )
            IconButton(
                onClick = { onChange(value + 1) },
                enabled = value < range.last,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("generator_${tag}_increase"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cg_increase),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun GeneratorOption(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    minimum: Int,
    onMinimum: (Int) -> Unit,
    index: Int,
    tag: String,
) {
    Surface(shape = entryGroupShape(index, 5), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Checkbox(checked, onChange, modifier = Modifier.testTag("generator_$tag"))
            }
            if (checked) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.cg_minimum),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    GeneratorStepper(minimum, 0..128, tag, onMinimum)
                }
            }
        }
    }
}
