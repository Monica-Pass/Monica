@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package takagi.ru.monica.ui.password

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

private val EDITOR_COMPOSER_RESTING_RADIUS = 24.dp
private val EDITOR_COMPOSER_FOCUSED_RADIUS = 18.dp
private val EDITOR_DECK_RADIUS = 24.dp
private val EDITOR_PILL_RADIUS = 16.dp
private val EDITOR_PILL_PRESSED_RADIUS = 10.dp

@Composable
internal fun PasswordTagEditor(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val motionEnabled = localExpressiveMotionEnabled()
    // Keep sensitive draft strictly in memory; parent always receives committed + draft so Back saves it.
    var committed by remember { mutableStateOf(tags) }
    var draft by remember { mutableStateOf("") }

    fun update(input: String) {
        val separator = PasswordTags.lastSeparator(input)
        val nextCommitted = if (separator >= 0) {
            (committed + PasswordTags.parse(input.substring(0, separator))).distinct()
        } else {
            committed
        }
        val nextDraft = input.substring(separator + 1).trimStart()
        committed = nextCommitted
        draft = nextDraft
        onTagsChange((nextCommitted + PasswordTags.parse(nextDraft)).distinct())
    }

    fun commitDraft() {
        val parsed = PasswordTags.parse(draft)
        if (parsed.isEmpty()) {
            if (draft.isNotEmpty()) draft = ""
            return
        }
        val nextCommitted = (committed + parsed).distinct()
        committed = nextCommitted
        draft = ""
        onTagsChange(nextCommitted)
    }

    fun removeTag(tag: String) {
        val nextCommitted = committed - tag
        val nextDraft = if (PasswordTags.parse(draft) == listOf(tag)) "" else draft
        committed = nextCommitted
        draft = nextDraft
        onTagsChange((nextCommitted + PasswordTags.parse(nextDraft)).distinct())
    }

    fun clearAll() {
        committed = emptyList()
        draft = ""
        onTagsChange(emptyList())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateMonicaContentSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TagComposerField(
            draft = draft,
            colorScheme = colorScheme,
            isDark = isDark,
            motionEnabled = motionEnabled,
            onDraftChange = ::update,
            onCommit = ::commitDraft,
        )

        if (committed.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(EDITOR_DECK_RADIUS),
                color = if (isDark) colorScheme.surfaceContainer else colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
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
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            TagCountBadge(count = committed.size)
                        }
                        CompactClearAction(onClick = ::clearAll)
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        committed.forEach { tag ->
                            key(tag) {
                                EditableTagPill(
                                    tag = tag,
                                    colorScheme = colorScheme,
                                    isDark = isDark,
                                    motionEnabled = motionEnabled,
                                    onRemove = { removeTag(tag) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagComposerField(
    draft: String,
    colorScheme: ColorScheme,
    isDark: Boolean,
    motionEnabled: Boolean,
    onDraftChange: (String) -> Unit,
    onCommit: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val hasDraft = draft.isNotBlank()
    val isActive = isFocused || hasDraft

    val cornerRadius by animateDpAsState(
        targetValue = if (isFocused) EDITOR_COMPOSER_FOCUSED_RADIUS else EDITOR_COMPOSER_RESTING_RADIUS,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "passwordTagComposerCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isFocused && isDark -> colorScheme.surfaceContainer
            isFocused -> colorScheme.surfaceContainerLow
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "passwordTagComposerContainer",
    )
    val badgeRadius by animateDpAsState(
        targetValue = if (isActive) 12.dp else 18.dp,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "passwordTagLeadingBadgeCorner",
    )
    val badgeContainerColor by animateColorAsState(
        targetValue = if (isActive) {
            colorScheme.primaryContainer
        } else {
            colorScheme.surfaceContainerHighest.copy(alpha = if (isDark) 0.78f else 0.85f)
        },
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "passwordTagLeadingBadgeContainer",
    )
    val badgeContentColor by animateColorAsState(
        targetValue = if (isActive) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "passwordTagLeadingBadgeContent",
    )

    BasicTextField(
        value = draft,
        onValueChange = onDraftChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("password_tags_input"),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onCommit() }),
        singleLine = false,
        maxLines = 3,
        minLines = 1,
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(cornerRadius),
                color = containerColor,
                    ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(badgeRadius))
                            .background(badgeContainerColor, RoundedCornerShape(badgeRadius)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = badgeContentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                text = stringResource(R.string.note_tags_placeholder),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.74f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }

                    AnimatedVisibility(
                        visible = hasDraft,
                        enter = if (motionEnabled) {
                            fadeIn(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()) +
                                scaleIn(
                                    initialScale = 0.78f,
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>(),
                                )
                        } else {
                            EnterTransition.None
                        },
                        exit = if (motionEnabled) {
                            fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()) +
                                scaleOut(
                                    targetScale = 0.78f,
                                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>(),
                                )
                        } else {
                            ExitTransition.None
                        },
                    ) {
                        TagCommitButton(
                            colorScheme = colorScheme,
                            motionEnabled = motionEnabled,
                            onClick = onCommit,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun TagCommitButton(
    colorScheme: ColorScheme,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed) 12.dp else 20.dp,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "passwordTagCommitButtonCorner",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(shape)
            .background(colorScheme.primary, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colorScheme.onPrimary),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.add),
            tint = colorScheme.onPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun EditableTagPill(
    tag: String,
    colorScheme: ColorScheme,
    isDark: Boolean,
    motionEnabled: Boolean,
    onRemove: () -> Unit,
) {
    val tone = remember(tag, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
        stableSoftTone(tag, colorScheme, isDark)
    }
    val removeLabel = stringResource(R.string.remove)
    val removeDescription = "$removeLabel $tag"
    val removeInteractionSource = remember { MutableInteractionSource() }
    val isRemovePressed by removeInteractionSource.collectIsPressedAsState()

    val pillCorner by animateDpAsState(
        targetValue = if (isRemovePressed) EDITOR_PILL_PRESSED_RADIUS else EDITOR_PILL_RADIUS,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "editableTagPillCorner",
    )
    val pillScale by animateFloatAsState(
        targetValue = if (isRemovePressed) 0.97f else 1f,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Float>() else snap(),
        label = "editableTagPillScale",
    )
    val removeContainerColor by animateColorAsState(
        targetValue = if (isRemovePressed) {
            tone.content.copy(alpha = if (isDark) 0.22f else 0.14f)
        } else {
            Color.Transparent
        },
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "editableTagRemoveContainer",
    )
    val removeIconTint by animateColorAsState(
        targetValue = if (isRemovePressed) {
            tone.content
        } else {
            tone.content.copy(alpha = if (isDark) 0.70f else 0.66f)
        },
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "editableTagRemoveTint",
    )

    Surface(
        modifier = Modifier.graphicsLayer {
            scaleX = pillScale
            scaleY = pillScale
        },
        shape = RoundedCornerShape(pillCorner),
        color = tone.container,
        contentColor = tone.content,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(removeContainerColor, CircleShape)
                    .clickable(
                        interactionSource = removeInteractionSource,
                        indication = ripple(bounded = true, color = tone.content),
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
                    tint = removeIconTint,
                    modifier = Modifier.size(14.dp),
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

    val allTagsUnselectedTone = SoftTone(
        container = colorScheme.surfaceContainerHighest,
        content = colorScheme.onSurfaceVariant,
    )
    val allTagsSelectedTone = SoftTone(
        container = colorScheme.primary,
        content = colorScheme.onPrimary,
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
                    fontWeight = if (selected.isNotEmpty()) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected.isNotEmpty()) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected.isNotEmpty()) {
                    TagCountBadge(count = selected.size)
                }
            }

            AnimatedVisibility(
                visible = !expanded && selected.isNotEmpty(),
                enter = if (expansionAnimationsEnabled) {
                    fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
                } else {
                    EnterTransition.None
                },
                exit = if (expansionAnimationsEnabled) {
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
                } else {
                    ExitTransition.None
                },
            ) {
                CompactClearAction(
                    onClick = { onSelectionChange(emptySet()) },
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.72f), CircleShape)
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
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TagFilterOptionChip(
                    label = stringResource(R.string.note_all_tags),
                    isSelected = selected.isEmpty(),
                    unselectedTone = allTagsUnselectedTone,
                    selectedTone = allTagsSelectedTone,
                    motionEnabled = motionEnabled,
                    onClick = { onSelectionChange(emptySet()) },
                    modifier = Modifier.testTag("password_tag_all"),
                )
                tags.forEachIndexed { index, tag ->
                    val isSelected = tag in selected
                    val softTone = remember(tag, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
                        stableSoftTone(tag, colorScheme, isDark)
                    }
                    val activeTone = remember(softTone, isDark) {
                        softTone.toSelectedTone(isDark)
                    }
                    TagFilterOptionChip(
                        label = tag,
                        isSelected = isSelected,
                        unselectedTone = softTone,
                        selectedTone = activeTone,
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
    label: String,
    isSelected: Boolean,
    unselectedTone: SoftTone,
    selectedTone: SoftTone,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = when {
            isSelected -> 11.dp
            isPressed -> 13.dp
            else -> 20.dp
        },
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap(),
        label = "tagFilterOptionCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) selectedTone.container else unselectedTone.container,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "tagFilterOptionContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) selectedTone.content else unselectedTone.content,
        animationSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = "tagFilterOptionContent",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(containerColor, shape)
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Checkbox,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (isSelected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            } else {
                Box(Modifier.size(7.dp).background(contentColor, CircleShape))
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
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
    Box(
        modifier = Modifier
            .heightIn(min = 28.dp)
            .clip(CircleShape)
            .background(colorScheme.secondaryContainer, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.clear),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSecondaryContainer,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
