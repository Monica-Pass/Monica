package takagi.ru.monica.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.GeneratorPreferences
import takagi.ru.monica.data.toSymbolPasswordGeneratorOptions
import takagi.ru.monica.ui.components.MonicaSlider as Slider
import takagi.ru.monica.ui.haptic.MonicaSwitch as Switch
import takagi.ru.monica.ui.haptic.hapticSwitchToggleable
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.util.PasswordGenerator

internal data class GeneratorSuggestion(val label: String, val value: String)

private enum class CredentialGeneratorKind(val title: Int, val icon: ImageVector) {
    SYMBOL(R.string.cg_symbols, Icons.Rounded.Tag),
    PHRASE(R.string.generator_passphrase, Icons.Rounded.TextFields),
    PIN(R.string.pin_code, Icons.Rounded.Pin),
    USERNAME(R.string.cg_random_username, Icons.Rounded.Person),
    EMAIL(R.string.cg_email_alias, Icons.Rounded.AlternateEmail),
}

private data class CharacterClassItem(
    val tag: String,
    val monogram: String,
    val labelRes: Int,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit,
    val minimum: Int,
    val onMinimumChange: (Int) -> Unit,
    val containerColor: Color,
    val contentColor: Color,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val tileBadgeMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie7Sided) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class MorphingPolygonShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        path.transform(Matrix().apply { scale(size.width, size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/** Shared entry generators. Results stay in memory until the user explicitly applies them. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val motionEnabled = LocalExpansionAnimationsEnabled.current && ValueAnimator.areAnimatorsEnabled()
    val defaults = remember(preferences) { preferences.toSymbolPasswordGeneratorOptions() }

    var kind by remember { mutableStateOf(if (username) CredentialGeneratorKind.USERNAME else CredentialGeneratorKind.SYMBOL) }
    var length by remember { mutableIntStateOf(if (username) 12 else defaults.length) }
    var words by remember { mutableIntStateOf(preferences.passphraseWordCount.coerceIn(3, 12)) }
    var pinLength by remember { mutableIntStateOf(preferences.pinLength.coerceIn(3, 9)) }
    var aliasLength by remember { mutableIntStateOf(5) }
    val emailSuggestions = remember(suggestions) {
        suggestions.filter { android.util.Patterns.EMAIL_ADDRESS.matcher(it.value.trim()).matches() }
    }
    var email by remember { mutableStateOf(emailSuggestions.firstOrNull()?.value.orEmpty()) }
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

    val draft = listOf(
        kind, length, words, pinLength, aliasLength, email,
        upper, lower, numbers, symbols, similar,
        upperMin, lowerMin, numberMin, symbolMin, nonce,
    )
    val sliderInteractions = remember { MutableInteractionSource() }
    val dragging by sliderInteractions.collectIsDraggedAsState()
    var result by remember { mutableStateOf("") }
    var completedDraft by remember { mutableStateOf<List<Any>?>(null) }
    var failed by remember { mutableStateOf(false) }

    val minimumTotal = (if (upper) upperMin else 0) +
        (if (lower) lowerMin else 0) +
        (if (numbers) numberMin else 0) +
        (if (symbols) symbolMin else 0)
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
                        CredentialGeneratorKind.SYMBOL -> PasswordGenerator.generatePassword(
                            length, upper, lower, numbers, symbols,
                            defaults.allowedSymbols, similar, defaults.excludeAmbiguous,
                            if (upper) upperMin else 0, if (lower) lowerMin else 0,
                            if (numbers) numberMin else 0, if (symbols) symbolMin else 0,
                        )
                        CredentialGeneratorKind.PHRASE -> PasswordGenerator.generatePassphrase(
                            words, preferences.passphraseDelimiter, preferences.passphraseCapitalize,
                            preferences.passphraseIncludeNumber, preferences.passphraseCustomWord,
                            preferences.passphraseCustomWords.lines(), context,
                        )
                        CredentialGeneratorKind.PIN -> PasswordGenerator.generatePinCode(pinLength)
                        CredentialGeneratorKind.USERNAME -> PasswordGenerator.generatePassword(
                            length,
                            includeUppercase = false,
                            includeLowercase = true,
                            includeNumbers = true,
                            includeSymbols = false,
                        )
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
        // Consume the top safe area before the sheet's draggable layout. Offset-dependent
        // inner padding can make near-full content switch between wrapped and constrained
        // heights mid-drag, updating the expanded anchor and snapping the sheet back.
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        CompositionLocalProvider(
            LocalDensity provides callerDensity,
            LocalLayoutDirection provides callerDirection,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .testTag("credential_generator_scroll")
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = MaterialShapes.Clover4Leaf.toShape(),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = kind.icon,
                                contentDescription = null,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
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

                // One-tap M3E Connected Mode Switcher
                GeneratorModeSegmentedBar(
                    options = modeOptions,
                    selectedKind = kind,
                    onSelect = { kind = it },
                )

                // Hero Output Stage
                val hasError = !valid || (failed && completedDraft == draft)
                GeneratorHeroStage(
                    result = result,
                    hasError = hasError,
                    errorMessage = stringResource(
                        if (kind == CredentialGeneratorKind.EMAIL) R.string.cg_valid_email else R.string.cg_invalid_options,
                    ),
                    canApply = canApply,
                    nonce = nonce,
                    motionEnabled = motionEnabled,
                    onRegenerate = { nonce++ },
                    onApply = { if (canApply) onApply(result) },
                )

                // Saved Suggestions (fixed uniform height so scrolling never shifts controls)
                if (suggestions.isNotEmpty()) {
                    GeneratorSuggestionsRow(
                        suggestions = suggestions,
                        motionEnabled = motionEnabled,
                        onPick = onApply,
                    )
                }

                // Length / Word Count Card with expressive Sunny badge & rolling MonicaSlider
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
                fun setCount(value: Int) {
                    when (kind) {
                        CredentialGeneratorKind.PHRASE -> words = value
                        CredentialGeneratorKind.PIN -> pinLength = value
                        CredentialGeneratorKind.EMAIL -> aliasLength = value
                        else -> length = value
                    }
                }

                GeneratorLengthCard(
                    title = stringResource(if (kind == CredentialGeneratorKind.PHRASE) R.string.cg_words else R.string.cg_length),
                    value = count,
                    range = range,
                    sliderInteractions = sliderInteractions,
                    motionEnabled = motionEnabled,
                    onValueChange = ::setCount,
                )

                // Email Base Address Input (EMAIL mode)
                if (kind == CredentialGeneratorKind.EMAIL) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.Transparent,
                                errorBorderColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generator_email"),
                        )
                        if (emailSuggestions.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                emailSuggestions.forEach { item ->
                                    val candidate = item.value.trim()
                                    MonicaExpressiveFilterChip(
                                        selected = email.trim().equals(candidate, ignoreCase = true),
                                        onClick = { email = candidate },
                                        label = candidate,
                                        leadingIcon = Icons.Rounded.AlternateEmail,
                                        selectedLeadingIcon = Icons.Rounded.Check,
                                    )
                                }
                            }
                        }
                    }
                }

                // Symbol Character Rules (SYMBOL mode)
                if (kind == CredentialGeneratorKind.SYMBOL) {
                    val classes = listOf(
                        CharacterClassItem(
                            tag = "upper",
                            monogram = "A-Z",
                            labelRes = R.string.uppercase_az,
                            checked = upper,
                            onCheckedChange = { upper = it },
                            minimum = upperMin,
                            onMinimumChange = { upperMin = it },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        CharacterClassItem(
                            tag = "lower",
                            monogram = "a-z",
                            labelRes = R.string.lowercase_az,
                            checked = lower,
                            onCheckedChange = { lower = it },
                            minimum = lowerMin,
                            onMinimumChange = { lowerMin = it },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        CharacterClassItem(
                            tag = "numbers",
                            monogram = "0-9",
                            labelRes = R.string.numbers_09,
                            checked = numbers,
                            onCheckedChange = { numbers = it },
                            minimum = numberMin,
                            onMinimumChange = { numberMin = it },
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                        CharacterClassItem(
                            tag = "symbols",
                            monogram = "!@#",
                            labelRes = R.string.symbols,
                            checked = symbols,
                            onCheckedChange = { symbols = it },
                            minimum = symbolMin,
                            onMinimumChange = { symbolMin = it },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )

                    CharacterClassRuleGroup(
                        items = classes,
                        minimumTotal = minimumTotal,
                        length = length,
                        motionEnabled = motionEnabled,
                    )

                    // Exclude Similar Switch Row
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .hapticSwitchToggleable(similar) { similar = it },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(36.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = if (similar) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (similar) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = null,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.exclude_similar),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Switch(
                                checked = similar,
                                onCheckedChange = { similar = it },
                                modifier = Modifier.testTag("generator_similar"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GeneratorModeSegmentedBar(
    options: List<CredentialGeneratorKind>,
    selectedKind: CredentialGeneratorKind,
    onSelect: (CredentialGeneratorKind) -> Unit,
) {
    val labels = options.associateWith { stringResource(it.title) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.labelLarge
    val maxLabelWidth = remember(labels, measurer, textStyle) {
        labels.values.maxOf { measurer.measure(it, textStyle, softWrap = false).size.width }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .testTag("generator_kind"),
    ) {
        val estimatedItemWidth = with(density) { maxLabelWidth.toDp() } + 48.dp
        val fitSingleRow = density.fontScale < 1.5f &&
            maxWidth >= estimatedItemWidth * options.size + 4.dp * (options.size - 1)
        val rows = if (fitSingleRow) listOf(options) else options.chunked(1)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    rowItems.forEachIndexed { index, option ->
                        val isSelected = option == selectedKind
                        val shapes = when {
                            rowItems.size == 1 -> androidx.compose.material3.ToggleButtonDefaults.shapesFor(48.dp)
                            index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            index == rowItems.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        }
                        ToggleButton(
                            checked = isSelected,
                            onCheckedChange = { onSelect(option) },
                            shapes = shapes,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .semantics {
                                    role = Role.RadioButton
                                    selected = isSelected
                                }
                                .testTag("generator_kind_${option.name}"),
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.Check else option.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = labels.getValue(option),
                                style = textStyle,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = if (fitSingleRow) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GeneratorHeroStage(
    result: String,
    hasError: Boolean,
    errorMessage: String,
    canApply: Boolean,
    nonce: Int,
    motionEnabled: Boolean,
    onRegenerate: () -> Unit,
    onApply: () -> Unit,
) {
    val spatialSpec = if (motionEnabled) MaterialTheme.motionScheme.defaultSpatialSpec<Float>() else snap()
    val fastSpatialDp = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val refreshRotation by animateFloatAsState(
        targetValue = nonce * 180f,
        animationSpec = spatialSpec,
        label = "generatorRefreshRotation",
    )
    val pulseScale = remember { Animatable(1f) }
    LaunchedEffect(nonce, motionEnabled) {
        if (!motionEnabled) {
            pulseScale.snapTo(1f)
        } else if (nonce > 0) {
            pulseScale.snapTo(0.985f)
            pulseScale.animateTo(1f, spatialSpec)
        }
    }

    val wellContainerColor by animateColorAsState(
        targetValue = if (hasError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = colorSpec,
        label = "generatorWellContainer",
    )

    val refreshInteractions = remember { MutableInteractionSource() }
    val refreshPressed by refreshInteractions.collectIsPressedAsState()
    val refreshCorner by animateDpAsState(
        targetValue = if (refreshPressed) 14.dp else 25.dp,
        animationSpec = fastSpatialDp,
        label = "generatorRefreshCorner",
    )

    val applyInteractions = remember { MutableInteractionSource() }
    val applyPressed by applyInteractions.collectIsPressedAsState()
    val applyCorner by animateDpAsState(
        targetValue = if (applyPressed) 14.dp else 25.dp,
        animationSpec = fastSpatialDp,
        label = "generatorApplyCorner",
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = wellContainerColor,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(96.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val availableWidth = with(LocalDensity.current) { maxWidth.roundToPx() }
                    val availableHeight = with(LocalDensity.current) { maxHeight.roundToPx() }
                    if (hasError) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .testTag("generator_error"),
                        )
                    } else {
                        SelectionContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            val colored = buildAnnotatedString {
                                result.forEach { char ->
                                    withStyle(
                                        SpanStyle(
                                            color = when {
                                                char.isDigit() -> MaterialTheme.colorScheme.primary
                                                !char.isLetter() -> MaterialTheme.colorScheme.tertiary
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                        ),
                                    ) { append(char) }
                                }
                            }
                            val measurer = rememberTextMeasurer()
                            val baseStyle = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                            )
                            val resultStyle = remember(colored, baseStyle, availableWidth, availableHeight, measurer) {
                                // Pre-measure before drawing: no intermediate font-size frames or layout shifts.
                                listOf(1f, 0.9f, 0.8f, 0.7f, 0.6f, 0.5f).map { scale ->
                                    baseStyle.copy(
                                        fontSize = baseStyle.fontSize * scale,
                                        lineHeight = baseStyle.lineHeight * scale,
                                    )
                                }.let { styles ->
                                    styles.firstOrNull { style ->
                                        measurer.measure(
                                            colored,
                                            style,
                                            constraints = Constraints(maxWidth = availableWidth),
                                        ).size.height <= availableHeight
                                    } ?: styles.last()
                                }
                            }
                            Text(
                                text = colored,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("generator_result"),
                                style = resultStyle,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = hapticClick(onRegenerate),
                    interactionSource = refreshInteractions,
                    shape = RoundedCornerShape(refreshCorner),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("generator_refresh"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.regenerate),
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { rotationZ = refreshRotation },
                        )
                    }
                }

                Button(
                    onClick = onApply,
                    enabled = canApply,
                    interactionSource = applyInteractions,
                    shape = RoundedCornerShape(applyCorner),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("generator_apply"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cg_use),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GeneratorSuggestionsRow(
    suggestions: List<GeneratorSuggestion>,
    motionEnabled: Boolean,
    onPick: (String) -> Unit,
) {
    // LazyRow measures visible items only. Reserve identical text slots so scrolling
    // from a short suggestion to a long one cannot resize the sheet or move its controls.
    val suggestionTitleStyle = MaterialTheme.typography.labelMedium
    val suggestionValueStyle = MaterialTheme.typography.bodyLarge
    val suggestionHeight = with(LocalDensity.current) {
        suggestionTitleStyle.lineHeight.toDp() + suggestionValueStyle.lineHeight.toDp() * 2
    } + 44.dp
    val fastSpatialDp = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.cg_saved_suggestions),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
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
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val corner by animateDpAsState(
                    targetValue = if (pressed) 14.dp else 22.dp,
                    animationSpec = fastSpatialDp,
                    label = "suggestionCorner_$index",
                )
                Surface(
                    onClick = { onPick(suggestion.value) },
                    interactionSource = interactionSource,
                    shape = RoundedCornerShape(corner),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .height(suggestionHeight)
                        .widthIn(min = 168.dp, max = 264.dp)
                        .testTag("generator_suggestion_$index"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = suggestion.label,
                                style = suggestionTitleStyle,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GeneratorLengthCard(
    title: String,
    value: Int,
    range: IntRange,
    sliderInteractions: MutableInteractionSource,
    motionEnabled: Boolean,
    onValueChange: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val valueStyle = MaterialTheme.typography.titleSmall.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
    )
    val badgeRotation by animateFloatAsState(
        targetValue = if (motionEnabled) (value - range.first) * 10f else 0f,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.defaultSpatialSpec() else snap(),
        label = "lengthBadgeRotation",
    )
    // Reserve space for the widest possible value in range so the Sunny shape fits cleanly at 200% font scale.
    val sampleValueText = remember(range, value) {
        val candidate = range.last.toString()
        if (value.toString().length > candidate.length) value.toString() else candidate
    }
    val measuredValueSize = remember(sampleValueText, valueStyle, measurer) {
        measurer.measure(sampleValueText, valueStyle, softWrap = false).size
    }
    val measuredTitleWidth = remember(title, titleStyle, measurer) {
        measurer.measure(title, titleStyle, softWrap = false).size.width
    }
    val badgeSize = with(density) {
        val widthDp = measuredValueSize.width.toDp()
        val heightDp = measuredValueSize.height.toDp()
        maxOf(46.dp, widthDp / 0.66f, heightDp * 1.75f)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val titleWidthDp = with(density) { measuredTitleWidth.toDp() }
                val controlsWidthDp = 42.dp * 2 + badgeSize + 12.dp
                val singleLineHeader = maxWidth >= titleWidthDp + controlsWidthDp + 12.dp

                val controls: @Composable () -> Unit = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilledTonalIconButton(
                            onClick = { onValueChange(value - 1) },
                            enabled = value > range.first,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("generator_length_decrease"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = stringResource(R.string.cg_decrease),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            modifier = Modifier.size(badgeSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                modifier = Modifier
                                    .size(badgeSize)
                                    .graphicsLayer { rotationZ = badgeRotation },
                                shape = MaterialShapes.Sunny.toShape(),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {}
                            Text(
                                text = value.toString(),
                                style = valueStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("generator_length_value"),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { onValueChange(value + 1) },
                            enabled = value < range.last,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("generator_length_increase"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cg_increase),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (singleLineHeader) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = title,
                            modifier = Modifier.weight(1f),
                            style = titleStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        controls()
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = title,
                            style = titleStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            controls()
                        }
                    }
                }
            }

            Slider(
                value = value.toFloat(),
                onValueChange = { onValueChange(it.toInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                interactionSource = sliderInteractions,
                steps = if (range.last > 32) 0 else range.last - range.first - 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generator_length_slider"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CharacterClassRuleGroup(
    items: List<CharacterClassItem>,
    minimumTotal: Int,
    length: Int,
    motionEnabled: Boolean,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val monogramStyle = MaterialTheme.typography.labelMedium.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
    )
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
    val valueStyle = MaterialTheme.typography.titleSmall.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
    )
    val labels = items.map { stringResource(it.labelRes) }

    val maxMonogramSize = remember(items, monogramStyle, measurer) {
        var maxW = 0
        var maxH = 0
        items.forEach { item ->
            val sz = measurer.measure(item.monogram, monogramStyle, softWrap = false).size
            if (sz.width > maxW) maxW = sz.width
            if (sz.height > maxH) maxH = sz.height
        }
        maxW to maxH
    }
    val maxLabelWidth = remember(labels, labelStyle, measurer) {
        labels.maxOf { measurer.measure(it, labelStyle, softWrap = false).size.width }
    }
    val maxStepperValueWidth = remember(valueStyle, measurer) {
        measurer.measure("128", valueStyle, softWrap = false).size.width
    }

    val badgeSize = with(density) {
        val widthDp = maxMonogramSize.first.toDp()
        val heightDp = maxMonogramSize.second.toDp()
        maxOf(36.dp, widthDp / 0.66f, heightDp * 1.75f)
    }
    val stepperValueMinWidth = with(density) {
        maxOf(26.dp, maxStepperValueWidth.toDp() + 4.dp)
    }
    val exceedsLength = minimumTotal > length

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = stringResource(R.string.cg_minimum),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (exceedsLength) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (minimumTotal > 0) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = if (exceedsLength) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (exceedsLength) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                ) {
                    Text(
                        text = minimumTotal.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val longestLabelDp = with(density) { maxLabelWidth.toDp() }
            val compactStepperWidth = 34.dp * 2 + stepperValueMinWidth + 12.dp
            val useSingleRow = density.fontScale < 1.35f &&
                maxWidth >= badgeSize + longestLabelDp + compactStepperWidth + 46.dp

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items.forEachIndexed { index, item ->
                    CharacterClassRuleRow(
                        item = item,
                        label = labels[index],
                        index = index,
                        lastIndex = items.lastIndex,
                        badgeSize = badgeSize,
                        monogramStyle = monogramStyle,
                        stepperValueMinWidth = stepperValueMinWidth,
                        useSingleRow = useSingleRow,
                        motionEnabled = motionEnabled,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CharacterClassRuleRow(
    item: CharacterClassItem,
    label: String,
    index: Int,
    lastIndex: Int,
    badgeSize: Dp,
    monogramStyle: androidx.compose.ui.text.TextStyle,
    stepperValueMinWidth: Dp,
    useSingleRow: Boolean,
    motionEnabled: Boolean,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val spatialDp = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()
    val spatialFloat = if (motionEnabled) MaterialTheme.motionScheme.defaultSpatialSpec<Float>() else snap()
    val effectsColor = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val topCorner by animateDpAsState(
        targetValue = if (pressed) 12.dp else if (index == 0) 22.dp else 6.dp,
        animationSpec = spatialDp,
        label = "charRowTopCorner_${item.tag}",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (pressed) 12.dp else if (index == lastIndex) 22.dp else 6.dp,
        animationSpec = spatialDp,
        label = "charRowBottomCorner_${item.tag}",
    )
    val morphProgress by animateFloatAsState(
        targetValue = if (item.checked) 1f else 0f,
        animationSpec = spatialFloat,
        label = "charTileMorph_${item.tag}",
    )
    val rowContainer by animateColorAsState(
        targetValue = if (item.checked) {
            item.containerColor.copy(alpha = 0.58f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = effectsColor,
        label = "charTileContainer_${item.tag}",
    )
    val badgeContainer by animateColorAsState(
        targetValue = if (item.checked) item.containerColor else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = effectsColor,
        label = "charBadgeContainer_${item.tag}",
    )
    val badgeContent by animateColorAsState(
        targetValue = if (item.checked) item.contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = effectsColor,
        label = "charBadgeContent_${item.tag}",
    )

    val rowShape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )
    val badgeShape = remember(morphProgress) { MorphingPolygonShape(tileBadgeMorph, morphProgress) }

    val badgeNode: @Composable () -> Unit = {
        Surface(
            modifier = Modifier.size(badgeSize),
            shape = badgeShape,
            color = badgeContainer,
            contentColor = badgeContent,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = item.monogram,
                    style = monogramStyle,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }

    val checkIndicator: @Composable () -> Unit = {
        Surface(
            modifier = Modifier.size(22.dp),
            shape = CircleShape,
            color = if (item.checked) item.contentColor else MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            if (item.checked) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = item.containerColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }

    Surface(
        shape = rowShape,
        color = rowContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (useSingleRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(rowShape)
                        .toggleable(
                            value = item.checked,
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Checkbox,
                            onValueChange = item.onCheckedChange,
                        )
                        .testTag("generator_${item.tag}")
                        .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    badgeNode()
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (item.checked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (item.checked) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Box(
                    modifier = Modifier.padding(end = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (item.checked) {
                        GeneratorStepper(
                            value = item.minimum,
                            range = 0..128,
                            tag = item.tag,
                            buttonSize = 34.dp,
                            valueMinWidth = stepperValueMinWidth,
                            onChange = item.onMinimumChange,
                        )
                    } else {
                        Box(modifier = Modifier.padding(end = 6.dp)) {
                            checkIndicator()
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(rowShape)
                        .toggleable(
                            value = item.checked,
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Checkbox,
                            onValueChange = item.onCheckedChange,
                        )
                        .testTag("generator_${item.tag}")
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    badgeNode()
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (item.checked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (item.checked) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                    checkIndicator()
                }

                MonicaExpandableContent(
                    expanded = item.checked,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.cg_minimum),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        GeneratorStepper(
                            value = item.minimum,
                            range = 0..128,
                            tag = item.tag,
                            buttonSize = 40.dp,
                            valueMinWidth = stepperValueMinWidth,
                            onChange = item.onMinimumChange,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratorStepper(
    value: Int,
    range: IntRange,
    tag: String,
    buttonSize: Dp,
    valueMinWidth: Dp,
    onChange: (Int) -> Unit,
) {
    val canDecrease = value > range.first
    val canIncrease = value < range.last

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(2.dp),
        ) {
            Surface(
                onClick = { onChange(value - 1) },
                enabled = canDecrease,
                shape = CircleShape,
                color = if (canDecrease) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    Color.Transparent
                },
                contentColor = if (canDecrease) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
                },
                modifier = Modifier
                    .size(buttonSize)
                    .testTag("generator_${tag}_decrease"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = stringResource(R.string.cg_decrease),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .widthIn(min = valueMinWidth)
                    .padding(horizontal = 2.dp)
                    .testTag("generator_${tag}_value"),
            )
            Surface(
                onClick = { onChange(value + 1) },
                enabled = canIncrease,
                shape = CircleShape,
                color = if (canIncrease) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    Color.Transparent
                },
                contentColor = if (canIncrease) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
                },
                modifier = Modifier
                    .size(buttonSize)
                    .testTag("generator_${tag}_increase"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cg_increase),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
