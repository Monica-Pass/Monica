package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.rememberBringIntoViewOnFocusModifier
import takagi.ru.monica.ui.components.monicaFieldTextStyle
import kotlin.math.abs

internal val CloudBackupOuterRadius = 24.dp
internal val CloudBackupHeroRadius = 28.dp
internal val CloudBackupInnerRadius = 6.dp
internal val CloudBackupPressedRadius = 12.dp
internal val CloudBackupGroupGap = 2.dp
internal val CloudBackupMediumMaxWidth = 680.dp
internal val CloudBackupExpandedMaxWidth = 1160.dp

internal enum class CloudBackupPaneMode {
    Compact,
    Medium,
    Expanded,
    Sheet,
}

@Immutable
internal data class CloudBackupLayoutMetrics(
    val mode: CloudBackupPaneMode,
    val availableWidth: Dp,
    val effectiveWidth: Dp,
    val contentMaxWidth: Dp,
    val horizontalPadding: Dp,
    val useTwoPane: Boolean,
    val useTwoColumnFields: Boolean,
)

internal val CloudBackupDefaultCompactMetrics = CloudBackupLayoutMetrics(
    mode = CloudBackupPaneMode.Compact,
    availableWidth = 412.dp,
    effectiveWidth = 412.dp,
    contentMaxWidth = Dp.Unspecified,
    horizontalPadding = 12.dp,
    useTwoPane = false,
    useTwoColumnFields = false,
)

internal val CloudBackupSheetMetrics = CloudBackupLayoutMetrics(
    mode = CloudBackupPaneMode.Sheet,
    availableWidth = 560.dp,
    effectiveWidth = 560.dp,
    contentMaxWidth = Dp.Unspecified,
    horizontalPadding = 12.dp,
    useTwoPane = false,
    useTwoColumnFields = false,
)

internal val LocalCloudBackupLayoutMetrics = compositionLocalOf { CloudBackupDefaultCompactMetrics }

/**
 * Computes responsive layout metrics from the actual measured container width and active font scale,
 * so multi-window, foldables, rotation, large accessibility type, and narrow test frames all adapt.
 */
internal fun computeCloudBackupLayoutMetrics(
    availableWidth: Dp,
    fontScale: Float,
): CloudBackupLayoutMetrics {
    val safeFontScale = fontScale.coerceAtLeast(1f)
    val effectiveWidth = availableWidth / safeFontScale
    return when {
        availableWidth >= 840.dp && effectiveWidth >= 600.dp -> CloudBackupLayoutMetrics(
            mode = CloudBackupPaneMode.Expanded,
            availableWidth = availableWidth,
            effectiveWidth = effectiveWidth,
            contentMaxWidth = CloudBackupExpandedMaxWidth,
            horizontalPadding = 24.dp,
            useTwoPane = true,
            useTwoColumnFields = effectiveWidth >= 640.dp,
        )
        availableWidth >= 600.dp -> CloudBackupLayoutMetrics(
            mode = CloudBackupPaneMode.Medium,
            availableWidth = availableWidth,
            effectiveWidth = effectiveWidth,
            contentMaxWidth = CloudBackupMediumMaxWidth,
            horizontalPadding = 20.dp,
            useTwoPane = false,
            useTwoColumnFields = effectiveWidth >= 520.dp,
        )
        else -> CloudBackupLayoutMetrics(
            mode = CloudBackupPaneMode.Compact,
            availableWidth = availableWidth,
            effectiveWidth = effectiveWidth,
            contentMaxWidth = Dp.Unspecified,
            horizontalPadding = 12.dp,
            useTwoPane = false,
            useTwoColumnFields = false,
        )
    }
}

@Composable
internal fun cloudBackupMotionEnabled(): Boolean =
    LocalExpansionAnimationsEnabled.current

@Immutable
internal data class CloudBackupCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    fun toShape(): RoundedCornerShape = RoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
    )

    companion object {
        fun uniform(radius: Dp) = CloudBackupCornerRadii(radius, radius, radius, radius)

        fun vertical(
            index: Int,
            count: Int,
            outer: Dp = CloudBackupOuterRadius,
            inner: Dp = CloudBackupInnerRadius,
        ): CloudBackupCornerRadii {
            val top = if (count <= 1 || index <= 0) outer else inner
            val bottom = if (count <= 1 || index >= count - 1) outer else inner
            return CloudBackupCornerRadii(
                topStart = top,
                topEnd = top,
                bottomStart = bottom,
                bottomEnd = bottom,
            )
        }

        fun topCap(
            outer: Dp = CloudBackupOuterRadius,
            inner: Dp = CloudBackupInnerRadius,
        ) = CloudBackupCornerRadii(outer, outer, inner, inner)

        fun bottomCap(
            outer: Dp = CloudBackupOuterRadius,
            inner: Dp = CloudBackupInnerRadius,
        ) = CloudBackupCornerRadii(inner, inner, outer, outer)

        fun middle(inner: Dp = CloudBackupInnerRadius) = uniform(inner)

        fun bottomStartCell(
            outer: Dp = CloudBackupOuterRadius,
            inner: Dp = CloudBackupInnerRadius,
        ) = CloudBackupCornerRadii(inner, inner, outer, inner)

        fun bottomEndCell(
            outer: Dp = CloudBackupOuterRadius,
            inner: Dp = CloudBackupInnerRadius,
        ) = CloudBackupCornerRadii(inner, inner, inner, outer)
    }
}

/**
 * Spring-animated corner shape inspired by Image Toolbox's interactive shapes and M3 Expressive
 * spatial springs. Snaps immediately when reduced motion is enabled.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberAnimatedCloudBackupShape(
    radii: CloudBackupCornerRadii,
    pressed: Boolean = false,
    focused: Boolean = false,
    pressedRadius: Dp = CloudBackupPressedRadius,
    focusedInnerRadius: Dp = 14.dp,
): RoundedCornerShape {
    val motion = cloudBackupMotionEnabled()
    val targetTopStart = resolveInteractiveCorner(radii.topStart, pressed, focused, pressedRadius, focusedInnerRadius)
    val targetTopEnd = resolveInteractiveCorner(radii.topEnd, pressed, focused, pressedRadius, focusedInnerRadius)
    val targetBottomStart = resolveInteractiveCorner(radii.bottomStart, pressed, focused, pressedRadius, focusedInnerRadius)
    val targetBottomEnd = resolveInteractiveCorner(radii.bottomEnd, pressed, focused, pressedRadius, focusedInnerRadius)

    if (!motion) {
        return RoundedCornerShape(
            topStart = targetTopStart,
            topEnd = targetTopEnd,
            bottomEnd = targetBottomEnd,
            bottomStart = targetBottomStart,
        )
    }

    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val topStart by animateDpAsState(targetTopStart, spec, label = "cbTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "cbTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "cbBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "cbBottomEnd")
    val animating = topStart != targetTopStart || topEnd != targetTopEnd ||
        bottomStart != targetBottomStart || bottomEnd != targetBottomEnd
    HighRefreshDuringMotion(animating)

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

private fun resolveInteractiveCorner(
    base: Dp,
    pressed: Boolean,
    focused: Boolean,
    pressedRadius: Dp,
    focusedInnerRadius: Dp,
): Dp = when {
    pressed -> pressedRadius
    focused && base < focusedInnerRadius -> focusedInnerRadius
    else -> base
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class CloudBackupMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberCloudBackupPolygonShape(
    from: RoundedPolygon,
    to: RoundedPolygon = from,
    morphed: Boolean = false,
): Shape {
    if (from === to) return from.toShape()
    val motion = cloudBackupMotionEnabled()
    if (!motion) return (if (morphed) to else from).toShape()

    val morph = remember(from, to) { Morph(from, to) }
    val target = if (morphed) 1f else 0f
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "cbPolygonMorph",
    )
    HighRefreshDuringMotion(abs(progress - target) > 0.001f)
    return remember(morph, progress) { CloudBackupMorphShape(morph, progress) }
}

/**
 * Geometric Material 3 Expressive icon medallion with smooth tonal color transitions and optional
 * polygon morphing between states.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupPolygonBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    polygon: RoundedPolygon = MaterialShapes.Cookie6Sided,
    morphedPolygon: RoundedPolygon = polygon,
    morphed: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
) {
    val motion = cloudBackupMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedContainer by animateColorAsState(containerColor, colorSpec, label = "cbBadgeContainer")
    val animatedContent by animateColorAsState(contentColor, colorSpec, label = "cbBadgeContent")
    val shape = rememberCloudBackupPolygonShape(from = polygon, to = morphedPolygon, morphed = morphed)

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animatedContent,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CloudBackupSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

/**
 * Borderless tonal M3 Expressive filled input designed for grouped forms.
 *
 * - Soft tonal fill at rest (no heavy dark outline), with a crisp animated primary accent border
 *   and gentle corner bloom on focus or error.
 * - Preserves TextFieldValue cursor/selection stability across recompositions, IME bring-into-view,
 *   and LTR ordering for protocol/password inputs under RTL locales.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupTonalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    radii: CloudBackupCornerRadii = CloudBackupCornerRadii.uniform(18.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    focusedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    saveTextState: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val motion = cloudBackupMotionEnabled()
    val shape = rememberAnimatedCloudBackupShape(
        radii = radii,
        focused = focused && enabled,
        focusedInnerRadius = 14.dp,
    )

    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val dpSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec<Dp>() else snap()

    val targetBorderColor = when {
        isError -> colorScheme.error
        focused && enabled -> colorScheme.primary
        else -> Color.Transparent
    }
    val targetBorderWidth = when {
        isError || (focused && enabled) -> 1.5.dp
        else -> 0.dp
    }
    val borderColor by animateColorAsState(targetBorderColor, colorSpec, label = "cbFieldBorderColor")
    val borderWidth by animateDpAsState(targetBorderWidth, dpSpec, label = "cbFieldBorderWidth")

    val textState = if (saveTextState) {
        rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
        }
    } else {
        remember {
            mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
        }
    }
    var fieldValue by textState
    val displayedValue = if (value == fieldValue.text) {
        fieldValue
    } else {
        TextFieldValue(
            text = value,
            selection = TextRange(
                fieldValue.selection.start.coerceIn(0, value.length),
                fieldValue.selection.end.coerceIn(0, value.length),
            ),
        )
    }
    SideEffect {
        if (fieldValue != displayedValue) fieldValue = displayedValue
    }

    val protocolField = visualTransformation is PasswordVisualTransformation ||
        keyboardOptions.keyboardType in setOf(
            KeyboardType.Password,
            KeyboardType.NumberPassword,
            KeyboardType.Email,
            KeyboardType.Uri,
        )
    val effectiveTextStyle = monicaFieldTextStyle(if (protocolField) TextDirection.Ltr else null)

    val colors = TextFieldDefaults.colors(
        focusedContainerColor = focusedContainerColor,
        unfocusedContainerColor = containerColor,
        disabledContainerColor = colorScheme.surfaceContainerLow,
        errorContainerColor = colorScheme.errorContainer.copy(alpha = 0.55f),
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedLeadingIconColor = colorScheme.primary,
        unfocusedLeadingIconColor = colorScheme.onSurfaceVariant,
        errorLeadingIconColor = colorScheme.error,
        focusedTrailingIconColor = colorScheme.primary,
        unfocusedTrailingIconColor = colorScheme.onSurfaceVariant,
        errorTrailingIconColor = colorScheme.error,
        focusedLabelColor = colorScheme.primary,
        unfocusedLabelColor = colorScheme.onSurfaceVariant,
        errorLabelColor = colorScheme.error,
    )

    val baseFieldModifier = Modifier
        .fillMaxWidth()
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .then(rememberBringIntoViewOnFocusModifier())
        .clip(shape)
        .then(
            if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                Modifier.border(BorderStroke(borderWidth, borderColor), shape)
            } else {
                Modifier
            }
        )

    val renderField: @Composable (Modifier) -> Unit = { appliedModifier ->
        TextField(
            value = displayedValue,
            onValueChange = { next ->
                val previousText = fieldValue.text
                fieldValue = next
                if (next.text != previousText) {
                    onValueChange(next.text)
                }
            },
            modifier = appliedModifier,
            enabled = enabled,
            textStyle = effectiveTextStyle,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = placeholder?.let { text ->
                { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            leadingIcon = leadingIcon?.let { icon ->
                { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) }
            },
            trailingIcon = trailingIcon,
            isError = isError,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            interactionSource = interactionSource,
            shape = shape,
            colors = colors,
        )
    }

    if (supportingText.isNullOrBlank()) {
        renderField(modifier.then(baseFieldModifier))
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            renderField(baseFieldModifier)
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) colorScheme.error else colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
            )
        }
    }
}

/**
 * Connected M3 Expressive section switcher for configured cloud backup routes.
 * Renders as a horizontal connected pill bar on compact/medium screens and as a vertical tactile
 * navigation stack in the leading rail on expanded screens.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudBackupSegmentedTabs(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    backupCount: Int,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        Triple(0, Icons.Default.History, stringResource(R.string.webdav_backup_list)),
        Triple(1, Icons.Default.Settings, stringResource(R.string.settings)),
    )
    if (vertical) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(CloudBackupGroupGap),
        ) {
            tabs.forEach { (index, icon, label) ->
                CloudBackupSegmentedTabItem(
                    index = index,
                    total = tabs.size,
                    selected = selectedTab == index,
                    icon = icon,
                    label = label,
                    badge = if (index == 0 && backupCount > 0) backupCount.toString() else null,
                    vertical = true,
                    onClick = { onSelect(index) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(CloudBackupGroupGap),
        ) {
            tabs.forEach { (index, icon, label) ->
                CloudBackupSegmentedTabItem(
                    index = index,
                    total = tabs.size,
                    selected = selectedTab == index,
                    icon = icon,
                    label = label,
                    badge = if (index == 0 && backupCount > 0) backupCount.toString() else null,
                    vertical = false,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CloudBackupSegmentedTabItem(
    index: Int,
    total: Int,
    selected: Boolean,
    icon: ImageVector,
    label: String,
    badge: String?,
    vertical: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = cloudBackupMotionEnabled()
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()

    val baseRadii = if (selected) {
        CloudBackupCornerRadii.uniform(CloudBackupOuterRadius)
    } else if (vertical) {
        CloudBackupCornerRadii.vertical(index, total)
    } else {
        val start = if (index == 0) CloudBackupOuterRadius else CloudBackupInnerRadius
        val end = if (index == total - 1) CloudBackupOuterRadius else CloudBackupInnerRadius
        CloudBackupCornerRadii(topStart = start, topEnd = end, bottomStart = start, bottomEnd = end)
    }
    val shape = rememberAnimatedCloudBackupShape(
        radii = baseRadii,
        pressed = pressed,
        pressedRadius = 14.dp,
    )

    val containerColor by animateColorAsState(
        targetValue = if (selected) colorScheme.secondaryContainer else colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "cbTabContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "cbTabContent",
    )

    Surface(
        modifier = modifier
            .heightIn(min = if (vertical) 56.dp else 48.dp)
            .clip(shape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                onClick = onClick,
            )
            .testTag("cloud_backup_tab_$index"),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (vertical) 16.dp else 12.dp,
                vertical = if (vertical) 14.dp else 10.dp,
            ),
            horizontalArrangement = if (vertical) Arrangement.spacedBy(12.dp) else Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            if (!vertical) Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (vertical) Modifier.weight(1f) else Modifier,
            )
            if (badge != null && vertical) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        colorScheme.surface.copy(alpha = 0.65f)
                    } else {
                        colorScheme.surfaceContainerHigh
                    },
                    contentColor = contentColor,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
