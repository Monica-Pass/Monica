@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package takagi.ru.monica.ui.password

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.model.PasswordTags
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

private val EDITOR_CARD_OUTER_RADIUS = 24.dp
private val EDITOR_CARD_INNER_RADIUS = 8.dp
private val EDITOR_PILL_SHAPE = RoundedCornerShape(12.dp)

@Composable
internal fun PasswordTagEditor(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val motionEnabled = localExpressiveMotionEnabled()
    // The parent always holds the full value, including the last unfinished chip.
    var committed by remember { mutableStateOf(tags) }
    var draft by remember { mutableStateOf("") }

    fun update(input: String) {
        val separator = PasswordTags.lastSeparator(input)
        if (separator >= 0) {
            committed = (committed + PasswordTags.parse(input.substring(0, separator))).distinct()
        }
        draft = input.substring(separator + 1).trimStart()
        onTagsChange((committed + PasswordTags.parse(draft)).distinct())
    }

    fun commitDraft() {
        committed = tags
        draft = ""
    }

    fun removeTag(tag: String) {
        committed = committed - tag
        if (draft.trim() == tag) draft = ""
        onTagsChange(tags - tag)
    }

    val hasTags = tags.isNotEmpty()
    val composerBottomRadius by animateDpAsState(
        targetValue = if (hasTags) EDITOR_CARD_INNER_RADIUS else EDITOR_CARD_OUTER_RADIUS,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "passwordTagComposerBottomRadius",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateMonicaContentSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                topStart = EDITOR_CARD_OUTER_RADIUS,
                topEnd = EDITOR_CARD_OUTER_RADIUS,
                bottomStart = composerBottomRadius,
                bottomEnd = composerBottomRadius,
            ),
            color = colorScheme.surfaceContainerLow,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { update(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_tags_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.note_tags_placeholder),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = colorScheme.primary,
                        )
                    },
                    trailingIcon = if (draft.isNotBlank()) {
                        {
                            FilledTonalIconButton(
                                onClick = { commitDraft() },
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.add),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commitDraft() }),
                    singleLine = false,
                    maxLines = 3,
                    minLines = 1,
                    saveTextState = false,
                    entryContentStyle = true,
                )
            }
        }

        if (hasTags) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(
                    topStart = EDITOR_CARD_INNER_RADIUS,
                    topEnd = EDITOR_CARD_INNER_RADIUS,
                    bottomStart = EDITOR_CARD_OUTER_RADIUS,
                    bottomEnd = EDITOR_CARD_OUTER_RADIUS,
                ),
                color = colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Label,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.keepass_native_tags),
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            TagCountBadge(count = tags.size)
                        }
                        CompactClearAction(
                            onClick = { committed = emptyList(); update("") },
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tags.forEach { tag ->
                            EditableTagPill(
                                tag = tag,
                                isDraftPreview = tag !in committed,
                                colorScheme = colorScheme,
                                isDark = isDark,
                                onRemove = { removeTag(tag) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableTagPill(
    tag: String,
    isDraftPreview: Boolean,
    colorScheme: ColorScheme,
    isDark: Boolean,
    onRemove: () -> Unit,
) {
    val tone = remember(tag, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
        stableSoftTone(tag, colorScheme, isDark)
    }
    val removeLabel = stringResource(R.string.remove)
    val removeDescription = "$removeLabel $tag"

    Surface(
        shape = EDITOR_PILL_SHAPE,
        color = tone.container,
        contentColor = tone.content,
        border = if (isDraftPreview) {
            BorderStroke(1.dp, tone.content.copy(alpha = 0.36f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = tag,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tone.content.copy(alpha = 0.14f), CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = removeLabel,
                        onClick = onRemove,
                    )
                    .semantics { contentDescription = removeDescription },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = tone.content,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun PasswordTagFilterSection(
    tags: List<String>,
    selected: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
) {
    if (tags.isEmpty() && selected.isEmpty()) return

    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val motionEnabled = localExpressiveMotionEnabled()
    val expansionAnimationsEnabled = LocalExpansionAnimationsEnabled.current

    // Keep expansion toggle strictly in memory; never persist tag filter UI state in savedState.
    var expanded by remember { mutableStateOf(true) }

    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = if (expansionAnimationsEnabled) {
            MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        } else {
            snap()
        },
        label = "passwordTagFilterArrowRotation",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HorizontalDivider(
            modifier = Modifier.padding(bottom = 2.dp),
            color = colorScheme.outlineVariant.copy(alpha = 0.45f),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                    ) { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Label,
                    contentDescription = null,
                    tint = if (selected.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.keepass_native_tags),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected.isNotEmpty()) {
                    TagCountBadge(count = selected.size)
                }
            }

            if (selected.isNotEmpty()) {
                CompactClearAction(
                    onClick = { onSelectionChange(emptySet()) },
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = { expanded = !expanded },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.collapse else R.string.expand,
                    ),
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
                )
            }
        }

        MonicaExpandableContent(expanded = expanded) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TagFilterOptionChip(
                    tag = stringResource(R.string.note_all_tags),
                    isSelected = selected.isEmpty(),
                    colorScheme = colorScheme,
                    isDark = isDark,
                    motionEnabled = motionEnabled,
                    onClick = { onSelectionChange(emptySet()) },
                    modifier = Modifier.testTag("password_tag_all"),
                )
                tags.forEachIndexed { index, tag ->
                    val isSelected = tag in selected
                    TagFilterOptionChip(
                        tag = tag,
                        isSelected = isSelected,
                        colorScheme = colorScheme,
                        isDark = isDark,
                        motionEnabled = motionEnabled,
                        onClick = {
                            val next = if (isSelected) selected - tag else selected + tag
                            onSelectionChange(next)
                        },
                        modifier = Modifier.testTag("password_tag_option_$index"),
                    )
                }
            }
        }
    }
}

@Composable
private fun TagFilterOptionChip(
    tag: String,
    isSelected: Boolean,
    colorScheme: ColorScheme,
    isDark: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = remember(tag, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
        stableSoftTone(tag, colorScheme, isDark)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected || isPressed) 12.dp else 20.dp,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "tagFilterOptionCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) tone.container else colorScheme.surfaceContainerLow,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "tagFilterOptionContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) tone.content else colorScheme.onSurface,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "tagFilterOptionContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            tone.content.copy(alpha = 0.28f)
        } else {
            colorScheme.outlineVariant.copy(alpha = 0.88f)
        },
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "tagFilterOptionBorder",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(containerColor, shape)
            .border(1.dp, borderColor, shape)
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Checkbox,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(tone.content.copy(alpha = 0.82f), CircleShape),
            )
        }
        Text(
            text = tag,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun TagCountBadge(count: Int) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun CompactClearAction(onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 30.dp)
            .clip(shape)
            .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.72f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.clear),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
