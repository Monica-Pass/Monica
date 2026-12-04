package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HdrStrong
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.NoteCodeBlockCollapseMode
import takagi.ru.monica.ui.components.MarkdownPreviewText
import takagi.ru.monica.ui.components.OutlinedTextField

private val NoteEditorFieldColors
    @Composable
    get() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.Transparent,
        unfocusedBorderColor = Color.Transparent,
        disabledBorderColor = Color.Transparent,
        errorBorderColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent,
        errorContainerColor = Color.Transparent
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NoteEditorSection(
    modifier: Modifier = Modifier,
    title: String,
    onTitleChange: (String) -> Unit,
    content: TextFieldValue,
    onContentChange: (TextFieldValue) -> Unit,
    isMarkdownPreview: Boolean,
    onMarkdownPreviewModeChange: (Boolean) -> Unit,
    showModeSwitcher: Boolean = true,
    codeBlockCollapseMode: NoteCodeBlockCollapseMode,
    inlineImageBitmaps: Map<String, Bitmap>,
    onPreviewInlineImage: (String) -> Unit,
    onTaskItemToggle: ((lineIndex: Int, checked: Boolean) -> Unit)? = null,
    tagsText: String,
    onTagsTextChange: (String) -> Unit,
    borderless: Boolean = false,
    showTags: Boolean = true,
    editorTakesRemainingSpace: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val titleBringIntoViewRequester = remember { BringIntoViewRequester() }
    val contentBringIntoViewRequester = remember { BringIntoViewRequester() }
    val tagsBringIntoViewRequester = remember { BringIntoViewRequester() }
    var titleFocused by remember { mutableStateOf(false) }
    var contentFocused by remember { mutableStateOf(false) }
    var tagsFocused by remember { mutableStateOf(false) }
    val compactEditorViewportHeight = (configuration.screenHeightDp.dp * 0.40f).coerceIn(220.dp, 420.dp)

    LaunchedEffect(titleFocused) {
        if (titleFocused) {
            delay(120)
            titleBringIntoViewRequester.bringIntoView()
        }
    }

    LaunchedEffect(contentFocused, content.selection, content.text, isMarkdownPreview) {
        if (contentFocused && !isMarkdownPreview) {
            delay(120)
            contentBringIntoViewRequester.bringIntoView()
        }
    }

    LaunchedEffect(tagsFocused) {
        if (tagsFocused) {
            delay(120)
            tagsBringIntoViewRequester.bringIntoView()
        }
    }

    @Composable
    fun WritingBodyContent(innerModifier: Modifier = Modifier) {
        Column(
            modifier = innerModifier,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showModeSwitcher) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (borderless) 0.dp else 14.dp)
                        .padding(bottom = 4.dp)
                ) {
                    NoteModeSegmentedSwitch(
                        isMarkdownPreview = isMarkdownPreview,
                        onModeChange = onMarkdownPreviewModeChange
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(titleBringIntoViewRequester)
                    .onFocusChanged { focusState ->
                        titleFocused = focusState.isFocused
                    },
                placeholder = {
                    Text(
                        stringResource(R.string.title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
                    )
                },
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = NoteEditorFieldColors
            )

            Box(
                modifier = if (editorTakesRemainingSpace) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 210.dp, max = compactEditorViewportHeight)
                }
            ) {
                if (!isMarkdownPreview) {
                    OutlinedTextField(
                        value = content,
                        onValueChange = onContentChange,
                        modifier = if (editorTakesRemainingSpace) {
                            Modifier
                                .fillMaxSize()
                                .bringIntoViewRequester(contentBringIntoViewRequester)
                                .onFocusChanged { focusState ->
                                    contentFocused = focusState.isFocused
                                    if (focusState.isFocused) {
                                        scope.launch {
                                            delay(120)
                                            contentBringIntoViewRequester.bringIntoView()
                                        }
                                    }
                                }
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(contentBringIntoViewRequester)
                                .onFocusChanged { focusState ->
                                    contentFocused = focusState.isFocused
                                    if (focusState.isFocused) {
                                        scope.launch {
                                            delay(120)
                                            contentBringIntoViewRequester.bringIntoView()
                                        }
                                    }
                                }
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.note_placeholder),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        minLines = if (editorTakesRemainingSpace) 1 else 8,
                        maxLines = Int.MAX_VALUE,
                        shape = RoundedCornerShape(if (borderless) 0.dp else 16.dp),
                        colors = NoteEditorFieldColors
                    )
                } else {
                    val previewScrollState = rememberScrollState()
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = if (borderless) 0.dp else 12.dp,
                                vertical = if (borderless) 4.dp else 6.dp
                            ),
                        shape = RoundedCornerShape(if (borderless) 0.dp else 18.dp),
                        color = if (borderless) {
                            Color.Transparent
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(previewScrollState)
                                .padding(if (borderless) 4.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (content.text.isBlank()) {
                                Text(
                                    text = stringResource(R.string.note_markdown_preview_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                MarkdownPreviewText(
                                    markdown = content.text,
                                    imageBitmaps = inlineImageBitmaps,
                                    codeBlockCollapseMode = codeBlockCollapseMode,
                                    onInlineImageClick = onPreviewInlineImage,
                                    onTaskItemToggle = onTaskItemToggle,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (borderless) {
        Column(
            modifier = modifier.then(
                if (editorTakesRemainingSpace) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
            )
        ) {
            WritingBodyContent(
                innerModifier = if (editorTakesRemainingSpace) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxWidth()
                }
            )
            if (showTags) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = onTagsTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(tagsBringIntoViewRequester)
                        .onFocusChanged { focusState ->
                            tagsFocused = focusState.isFocused
                        },
                    placeholder = { Text(stringResource(R.string.note_tags_placeholder)) },
                    singleLine = true,
                    colors = NoteEditorFieldColors
                )
            }
        }
    } else {
        // Connected M3E vertical block group: writing canvas on top, tonal tags strip seamlessly below.
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val topBlockShape = RoundedCornerShape(
                topStart = 26.dp,
                topEnd = 26.dp,
                bottomStart = if (showTags) 6.dp else 26.dp,
                bottomEnd = if (showTags) 6.dp else 26.dp
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = topBlockShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                WritingBodyContent(
                    innerModifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 10.dp)
                )
            }

            if (showTags) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 6.dp,
                        bottomStart = 26.dp,
                        bottomEnd = 26.dp
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(32.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Tag,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = tagsText,
                            onValueChange = onTagsTextChange,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewRequester(tagsBringIntoViewRequester)
                                .onFocusChanged { focusState ->
                                    tagsFocused = focusState.isFocused
                                },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.note_tags_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            singleLine = true,
                            colors = NoteEditorFieldColors
                        )
                    }
                }
            }
        }
    }
}

internal enum class MarkdownEditorAction {
    List,
    Checkbox,
    Heading,
    Bold,
    Italic,
    Underline,
    Strike,
    Quote,
    CodeBlock,
    Image
}

@Composable
internal fun MarkdownQuickToolbar(
    onAction: (MarkdownEditorAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val actions = remember {
        listOf(
            MarkdownEditorAction.List to Icons.Default.FormatListBulleted,
            MarkdownEditorAction.Checkbox to Icons.Default.CheckBox,
            MarkdownEditorAction.Heading to Icons.Default.HdrStrong,
            MarkdownEditorAction.Bold to Icons.Default.FormatBold,
            MarkdownEditorAction.Italic to Icons.Default.FormatItalic,
            MarkdownEditorAction.Underline to Icons.Default.FormatUnderlined,
            MarkdownEditorAction.Strike to Icons.Default.Remove,
            MarkdownEditorAction.Quote to Icons.Default.FormatQuote,
            MarkdownEditorAction.CodeBlock to Icons.Default.Code,
            MarkdownEditorAction.Image to Icons.Default.Image
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 3.dp
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(actions) { _, (action, icon) ->
                MarkdownToolbarActionButton(
                    icon = icon,
                    contentDescription = action.name,
                    onClick = { onAction(action) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MarkdownToolbarActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val animate = noteExpressiveMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "markdownBtnScale"
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 12.dp else 20.dp,
        animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "markdownBtnCorner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
        label = "markdownBtnContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
        label = "markdownBtnContent"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            shape = RoundedCornerShape(corner),
            color = containerColor,
            contentColor = contentColor
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

internal fun applyMarkdownAction(
    field: TextFieldValue,
    action: MarkdownEditorAction
): TextFieldValue {
    val start = field.selection.start.coerceAtLeast(0)
    val end = field.selection.end.coerceAtLeast(0)
    val safeStart = minOf(start, field.text.length)
    val safeEnd = minOf(end, field.text.length)
    val selected = field.text.substring(safeStart, safeEnd)

    return when (action) {
        MarkdownEditorAction.List -> insertPrefix(field, "- ")
        MarkdownEditorAction.Checkbox -> insertPrefix(field, "[ ] ")
        MarkdownEditorAction.Heading -> insertPrefix(field, "# ")
        MarkdownEditorAction.Quote -> insertPrefix(field, "> ")
        MarkdownEditorAction.Bold -> wrapSelection(field, selected, "**", "**")
        MarkdownEditorAction.Italic -> wrapSelection(field, selected, "*", "*")
        MarkdownEditorAction.Underline -> wrapSelection(field, selected, "_", "_")
        MarkdownEditorAction.Strike -> wrapSelection(field, selected, "~~", "~~")
        MarkdownEditorAction.CodeBlock -> wrapSelection(field, selected, "```\n", "\n```")
        MarkdownEditorAction.Image -> field
    }
}

private fun insertPrefix(field: TextFieldValue, prefix: String): TextFieldValue {
    val start = field.selection.start.coerceIn(0, field.text.length)
    val end = field.selection.end.coerceIn(0, field.text.length)
    val before = field.text.substring(0, start)
    val selected = field.text.substring(start, end)
    val after = field.text.substring(end)
    val replacement = prefix + selected
    val newText = before + replacement + after
    val cursor = (before.length + replacement.length).coerceAtMost(newText.length)
    return field.copy(text = newText, selection = TextRange(cursor))
}

private fun wrapSelection(
    field: TextFieldValue,
    selected: String,
    prefix: String,
    suffix: String
): TextFieldValue {
    val start = field.selection.start.coerceIn(0, field.text.length)
    val end = field.selection.end.coerceIn(0, field.text.length)
    val before = field.text.substring(0, start)
    val after = field.text.substring(end)
    val replacementCore = selected.ifBlank { "text" }
    val replacement = prefix + replacementCore + suffix
    val newText = before + replacement + after
    val coreStart = before.length + prefix.length
    val coreEnd = coreStart + replacementCore.length
    return field.copy(text = newText, selection = TextRange(coreStart, coreEnd))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteImagesSection(
    noteImagePaths: List<String>,
    noteImageBitmaps: Map<String, Bitmap>,
    imageActionsEnabled: Boolean,
    disabledReason: String?,
    onAddImageClick: () -> Unit,
    onPreviewImage: (String) -> Unit,
    onRemoveImage: (String) -> Unit
) {
    val animate = noteExpressiveMotionEnabled()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.section_photos),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = disabledReason ?: stringResource(R.string.note_images_embedded_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NoteTonalIconAction(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.note_add_image),
                    onClick = onAddImageClick,
                    enabled = imageActionsEnabled,
                    containerColor = if (imageActionsEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (imageActionsEnabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                    visualSize = 40.dp
                )
            }

            if (noteImagePaths.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(noteImagePaths) { fileName ->
                        val bitmap = noteImageBitmaps[fileName]
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable { onPreviewImage(fileName) },
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            }

                            val removeDesc = stringResource(R.string.note_remove_image)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                                    .clickable(
                                        enabled = imageActionsEnabled,
                                        role = Role.Button,
                                        onClickLabel = removeDesc,
                                        onClick = { onRemoveImage(fileName) }
                                    )
                                    .semantics {
                                        contentDescription = removeDesc
                                        role = Role.Button
                                    },
                                contentAlignment = Alignment.TopEnd
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(26.dp),
                                    shape = RoundedCornerShape(9.dp),
                                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.58f),
                                    contentColor = Color.White
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val corner: Dp by animateDpAsState(
                    targetValue = if (pressed && imageActionsEnabled) 12.dp else 18.dp,
                    animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
                    label = "noteEmptyImageAddCorner"
                )
                Surface(
                    onClick = onAddImageClick,
                    enabled = imageActionsEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    shape = RoundedCornerShape(corner),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (imageActionsEnabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                    interactionSource = interactionSource
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.note_add_image),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
