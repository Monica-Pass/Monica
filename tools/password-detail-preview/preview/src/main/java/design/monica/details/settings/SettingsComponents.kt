package design.monica.details.settings

import androidx.compose.ui.res.stringResource
import design.monica.details.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Note
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.abs
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp

/**
 * Matches Monica's real `settingsSectionItemShape`: outer 24dp corners, inner 4dp corners.
 */
fun settingsGroupItemShape(index: Int, totalItems: Int): RoundedCornerShape = when {
    totalItems <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    index == totalItems - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(4.dp)
}

/**
 * Monica Plus hero card shown at the top of Settings ONLY when `plusActivated == false`.
 * Preserves Monica's expressive shape language (`MonicaPlusCard.kt`) without outer strokes or emojis.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsPlusHeroCard(
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val compactLayout = LocalDensity.current.fontScale >= 1.35f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed && motionEnabled) 22.dp else 28.dp,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.72f, stiffness = 550f) else snap(),
        label = "plusCardCorner",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled) 0.985f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.75f, stiffness = 600f) else snap(),
        label = "plusCardScale",
    )
    val emblemRotation by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled) 10f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.68f, stiffness = 500f) else snap(),
        label = "plusEmblemRotation",
    )

    val startContainer = colors.primaryContainer
    val endContainer = lerp(colors.primaryContainer, colors.tertiaryContainer, 0.72f)
    val gradientColors = if (isRtl) listOf(endContainer, startContainer) else listOf(startContainer, endContainer)

    val emblemShape = MaterialShapes.Cookie7Sided.toShape()
    val primaryBackdropShape = MaterialShapes.SoftBurst.toShape()
    val secondaryBackdropShape = MaterialShapes.Cookie6Sided.toShape()
    val rtlSign = if (isRtl) -1f else 1f

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag(SettingsPreviewTestTags.PLUS_CARD)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = startContainer,
            contentColor = colors.onPrimaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(gradientColors)),
        ) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            translationX = rtlSign * 24.dp.toPx()
                            translationY = 14.dp.toPx()
                            rotationZ = -18f * rtlSign
                        }
                        .size(120.dp)
                        .background(
                            color = colors.tertiary.copy(alpha = if (isDark) 0.18f else 0.12f),
                            shape = primaryBackdropShape,
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            translationX = rtlSign * (-42).dp.toPx()
                            translationY = (-18).dp.toPx()
                            rotationZ = 22f * rtlSign
                        }
                        .size(50.dp)
                        .background(
                            color = colors.primary.copy(alpha = if (isDark) 0.14f else 0.09f),
                            shape = secondaryBackdropShape,
                        ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compactLayout) 14.dp else 18.dp,
                        vertical = if (compactLayout) 16.dp else 18.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .size(if (compactLayout) 46.dp else 52.dp)
                        .graphicsLayer { rotationZ = emblemRotation },
                    shape = emblemShape,
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(if (compactLayout) 22.dp else 25.dp),
                            tint = colors.onPrimary,
                        )
                    }
                }

                Spacer(Modifier.width(if (compactLayout) 12.dp else 14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "Monica Plus",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp,
                        ),
                        color = colors.onPrimaryContainer,
                    )
                    Text(
                        text = stringResource(R.string.preview_support),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.onPrimaryContainer.copy(alpha = if (isDark) 0.86f else 0.82f),
                    )
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    modifier = Modifier.size(if (compactLayout) 30.dp else 34.dp),
                    shape = CircleShape,
                    color = colors.onPrimaryContainer.copy(alpha = if (isDark) 0.14f else 0.10f),
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colors.onPrimaryContainer,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Security Analysis hero card shown in the exact top slot ONLY when `plusActivated == true`.
 * Shares the M3 Expressive sculpted proportion of the Plus card while keeping a calm security palette.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsSecurityAnalysisHeroCard(
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val compactLayout = LocalDensity.current.fontScale >= 1.35f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed && motionEnabled) 22.dp else 28.dp,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.72f, stiffness = 550f) else snap(),
        label = "analysisCardCorner",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled) 0.985f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.75f, stiffness = 600f) else snap(),
        label = "analysisCardScale",
    )
    val emblemRotation by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled) 8f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.70f, stiffness = 520f) else snap(),
        label = "analysisEmblemRotation",
    )

    val startContainer = colors.surfaceContainerHigh
    val endContainer = lerp(
        colors.surfaceContainerHigh,
        colors.primaryContainer,
        if (isDark) 0.36f else 0.56f,
    )
    val gradientColors = if (isRtl) listOf(endContainer, startContainer) else listOf(startContainer, endContainer)

    val emblemShape = MaterialShapes.Sunny.toShape()
    val primaryBackdropShape = MaterialShapes.Clover4Leaf.toShape()
    val secondaryBackdropShape = MaterialShapes.Sunny.toShape()
    val rtlSign = if (isRtl) -1f else 1f

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag(SettingsPreviewTestTags.ANALYSIS_CARD)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = startContainer,
            contentColor = colors.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(gradientColors)),
        ) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            translationX = rtlSign * 24.dp.toPx()
                            translationY = 14.dp.toPx()
                            rotationZ = 14f * rtlSign
                        }
                        .size(116.dp)
                        .background(
                            color = colors.primary.copy(alpha = if (isDark) 0.14f else 0.08f),
                            shape = primaryBackdropShape,
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            translationX = rtlSign * (-46).dp.toPx()
                            translationY = (-18).dp.toPx()
                            rotationZ = -12f * rtlSign
                        }
                        .size(46.dp)
                        .background(
                            color = colors.secondary.copy(alpha = if (isDark) 0.12f else 0.07f),
                            shape = secondaryBackdropShape,
                        ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compactLayout) 14.dp else 18.dp,
                        vertical = if (compactLayout) 16.dp else 18.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .size(if (compactLayout) 46.dp else 52.dp)
                        .graphicsLayer { rotationZ = emblemRotation },
                    shape = emblemShape,
                    color = colors.primaryContainer,
                    contentColor = colors.primary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(if (compactLayout) 22.dp else 25.dp),
                            tint = colors.primary,
                        )
                    }
                }

                Spacer(Modifier.width(if (compactLayout) 12.dp else 14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.preview_analysis),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                        ),
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.preview_analysis_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    modifier = Modifier.size(if (compactLayout) 30.dp else 34.dp),
                    shape = CircleShape,
                    color = colors.onSurface.copy(alpha = if (isDark) 0.10f else 0.07f),
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

/**
 * Redesigned Search Results surface:
 * - Grouped in Monica's original category order
 * - Distinct per-setting icon wells (no repeated generic Tune icon)
 * - Highlighted title and short location; descriptions are only used for matching
 * - Zero outer borders, zero left vertical bars, zero complex badges, zero fake history/suggestions
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsSearchResultsView(
    query: String,
    groupedSections: List<GroupedSettingsSearchSection>,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onSelectResult: (PreviewSettingDefinition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val settingsRoot = stringResource(PreviewSettingCategory.TOP_ENTRY.titleId)
    val totalCount = remember(groupedSections) { groupedSections.sumOf { it.items.size } }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .testTag(SettingsPreviewTestTags.RESULTS),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding,
        ),
    ) {
        if (groupedSections.isEmpty()) {
            item(key = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 72.dp)
                        .testTag(SettingsPreviewTestTags.RESULTS_EMPTY),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = MaterialShapes.SoftBurst.toShape(),
                        color = colors.surfaceContainerHigh,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SearchOff,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.preview_no_results),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.preview_retry_query),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            item(key = "result_count_header") {
                Text(
                    text = stringResource(R.string.preview_result_count, totalCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                )
            }

            groupedSections.forEach { section ->
                item(key = "search_section_${section.category.key}") {
                    SettingsSectionHeader(title = stringResource(section.category.titleId))
                }

                itemsIndexed(
                    items = section.items,
                    key = { _, item -> "search_result_${item.id}" },
                ) { index, item ->
                    val shape = settingsGroupItemShape(index, section.items.size)
                    val iconTint = if (item.isDestructive) colors.error else colors.primary
                    val iconWell = if (item.isDestructive) {
                        colors.errorContainer.copy(alpha = if (isDark) 0.42f else 0.72f)
                    } else {
                        colors.primaryContainer.copy(alpha = if (isDark) 0.34f else 0.56f)
                    }

                    val highlightedTitle = remember(item.title, query, colors.primary) {
                        highlightQueryMatches(
                            text = item.title,
                            query = query,
                            highlightColor = colors.primary,
                            highlightWeight = FontWeight.Bold,
                        )
                    }

                    Surface(
                        onClick = { onSelectResult(item) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = if (index < section.items.lastIndex) 2.dp else 0.dp)
                            .testTag(SettingsPreviewTestTags.result(item.id)),
                        shape = shape,
                        color = colors.surfaceContainer,
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(iconWell),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(21.dp),
                                )
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = highlightedTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.path.dropWhile { it == settingsRoot }.joinToString(" › "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(Modifier.width(10.dp))

                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Immutable
data class PreviewBottomNavTab(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
private fun defaultMonicaBottomNavTabs() = listOf(
    PreviewBottomNavTab("passwords", stringResource(R.string.preview_passwords), Icons.Default.Lock),
    PreviewBottomNavTab("authenticator", stringResource(R.string.preview_codes), Icons.Default.Security),
    PreviewBottomNavTab("passkey", stringResource(R.string.preview_passkeys), Icons.Default.Key),
    PreviewBottomNavTab("card_wallet", stringResource(R.string.preview_wallet), Icons.Default.Wallet),
    PreviewBottomNavTab("notes", stringResource(R.string.preview_notes), Icons.AutoMirrored.Filled.Note),
    PreviewBottomNavTab("settings", stringResource(R.string.preview_settings), Icons.Default.Settings),
)

/**
 * Original Monica 6-tab Material 3 NavigationBar with Settings selected by default.
 */
@Composable
fun SettingsBottomNavigationBar(
    selectedTabKey: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compactFont = LocalDensity.current.fontScale >= 1.35f
    NavigationBar(
        modifier = modifier.testTag(SettingsPreviewTestTags.BOTTOM_NAV),
        tonalElevation = 0.dp,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        defaultMonicaBottomNavTabs().forEach { tab ->
            NavigationBarItem(
                selected = tab.key == selectedTabKey,
                onClick = { onSelectTab(tab.key) },
                modifier = Modifier.testTag(SettingsPreviewTestTags.bottomNavTab(tab.key)),
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = if (compactFont) 10.sp else 11.sp,
                        ),
                    )
                },
            )
        }
    }
}

/**
 * Bottom-end Search FAB that continuously expands into a Gaussian-blurred floating bottom search bar
 * paired with a matching blurred circular close button right above the IME / navigation bar.
 *
 * - Real API 31+ Gaussian blur of the underlying content (`GaussianBlurSurface`), solid M3E tonal
 *   fallback on API 26–30.
 * - Foreground search input text and icons are never blurred.
 * - Zero liquid glass, zero specular highlight, zero outer stroke.
 * - Supports LTR & RTL, 1.5x font scale, reduced motion / system animator scale 0.
 */
@Composable
fun FloatingSearchDock(
    searchOpen: Boolean,
    expandProgress: Float,
    query: String,
    blurState: BackdropBlurState,
    focusRequester: FocusRequester,
    drawInvalidationRead: () -> Int,
    onOpenSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onSwipe: (Float?) -> Unit,
    onSubmitSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val p = expandProgress.coerceIn(0f, 1f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val searchLabel = stringResource(R.string.preview_search)
    val swipe by rememberUpdatedState(onSwipe)
    val close by rememberUpdatedState(onCloseSearch)
    val progress by rememberUpdatedState(p)
    val editorOverflow = remember { androidx.compose.runtime.mutableStateOf(false) }

    // Frosted M3E neutral surface tint over the real Gaussian-blurred backdrop (no liquid glass).
    val blurTintColor = if (isDark) {
        colors.surfaceContainerHigh.copy(alpha = 0.48f)
    } else {
        lerp(colors.surfaceContainerHighest, colors.surfaceContainerLow, 0.28f).copy(alpha = 0.42f)
    }
    val fallbackSolidColor = if (isDark) {
        colors.surfaceContainerHigh
    } else {
        colors.surfaceContainerHighest
    }
    val shadowColor = colors.scrim.copy(alpha = if (isDark) 0.34f else 0.14f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        val fabSize = 56.dp
        val closeButtonSize = 56.dp
        val dockGap = 10.dp
        val expandedBarWidth = (maxWidth - closeButtonSize - dockGap).coerceAtLeast(160.dp)
        // Observe on the stationary parent. Shrinking the pill must not move the pointer origin.
        val dismissGesture = if (!searchOpen) Modifier else Modifier.pointerInput(rtl, expandedBarWidth) {
            val sign = if (rtl) -1f else 1f
            val travel = (expandedBarWidth + dockGap).toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val start = if (rtl) size.width - down.position.x else down.position.x
                if (progress < .98f || start > expandedBarWidth.toPx()) return@awaitEachGesture
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                val slop = viewConfiguration.touchSlop
                var captured = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull()?.takeIf { it.id == down.id && !it.isConsumed } ?: break
                    val delta = change.position - down.position
                    val dx = delta.x * sign
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (!captured) {
                        if (!change.pressed || change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
                        if (delta.getDistance() <= slop) continue
                        if (dx <= abs(delta.y) * 1.25f) break
                        // Leave horizontal scrolling of long queries to the editor. The icon always works.
                        if (start > 48.dp.toPx() && editorOverflow.value) break
                        captured = true
                    }
                    change.consume()
                    val fraction = ((dx - slop) / travel).coerceIn(0f, 1f)
                    swipe(fraction)
                    if (!change.pressed) {
                        val velocity = tracker.calculateVelocity().x * sign
                        val fling = 700.dp.toPx()
                        if (velocity > -fling && (fraction >= .32f || (fraction > .06f && velocity > fling))) close()
                        else swipe(null)
                        return@awaitEachGesture
                    }
                }
                if (captured) swipe(null)
            }
        }

        if (!searchOpen && p <= 0.001f) {
            // Resting state: M3 Expressive Search FAB anchored at bottom-end.
            Surface(
                onClick = onOpenSearch,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(fabSize)
                    .testTag(SettingsPreviewTestTags.SEARCH_FAB)
                    .semantics {
                        contentDescription = searchLabel
                        role = Role.Button
                    },
                shape = RoundedCornerShape(18.dp),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                shadowElevation = 4.dp,
                tonalElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        } else {
            val currentBarWidth = lerp(fabSize, expandedBarWidth, p)
            val currentEndGap = lerp(0.dp, closeButtonSize + dockGap, p)
            val currentCorner = lerp(18.dp, 28.dp, p)
            val barShape = RoundedCornerShape(currentCorner)
            val inputAlpha = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
            val closeAlpha = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
            val closeScale = 0.78f + 0.22f * closeAlpha
            val searchIconTint = lerp(colors.onPrimaryContainer, colors.onSurfaceVariant, p)
            val fabCarryOverlayAlpha = (1f - p * 1.25f).coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dismissGesture)
                    .heightIn(min = fabSize),
                contentAlignment = Alignment.CenterEnd,
            ) {
                // Expanding Gaussian-blurred Search Pill (grows continuously from bottom-end FAB).
                GaussianBlurSurface(
                    blurState = blurState,
                    shape = barShape,
                    baseBackdropColor = colors.surface,
                    tintColor = blurTintColor,
                    fallbackColor = fallbackSolidColor,
                    blurRadius = 16.dp,
                    shadowElevation = 3.dp,
                    shadowColor = shadowColor,
                    blurStrength = 1f,
                    drawInvalidationRead = drawInvalidationRead,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = currentEndGap)
                        .width(currentBarWidth)
                        .heightIn(min = fabSize)
                        .then(
                            if (searchOpen) Modifier.testTag(SettingsPreviewTestTags.SEARCH_BAR)
                            else Modifier,
                        ),
                ) {
                    // Seamless handoff fill from primaryContainer FAB into frosted Gaussian pill.
                    if (fabCarryOverlayAlpha > 0.001f) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(colors.primaryContainer.copy(alpha = fabCarryOverlayAlpha)),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = fabSize)
                            .padding(
                                start = 16.dp,
                                end = 14.dp,
                                top = 6.dp,
                                bottom = 6.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = searchIconTint,
                            modifier = Modifier.size(22.dp),
                        )

                        if (inputAlpha > 0.01f) {
                            Spacer(Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer { alpha = inputAlpha },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                BasicTextField(
                                    value = query,
                                    onTextLayout = { result ->
                                        editorOverflow.value = result.didOverflowWidth || result.size.width >
                                            with(result.layoutInput.density) { (expandedBarWidth - 62.dp).toPx() }
                                    },
                                    enabled = searchOpen,
                                    onValueChange = onQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = colors.onSurface,
                                    ),
                                    cursorBrush = SolidColor(colors.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .then(
                                            if (searchOpen) Modifier.testTag(SettingsPreviewTestTags.SEARCH_INPUT)
                                            else Modifier,
                                        ),
                                    decorationBox = { innerTextField ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            if (query.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.preview_hint),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
                            }


                        }
                    }
                }

                // Matching Gaussian-blurred Circular Close Button anchored in the bottom-end thumb zone.
                if (closeAlpha > 0.01f) {
                    val closeInteraction = remember { MutableInteractionSource() }
                    GaussianBlurSurface(
                        blurState = blurState,
                        shape = CircleShape,
                        baseBackdropColor = colors.surface,
                        tintColor = blurTintColor,
                        fallbackColor = fallbackSolidColor,
                        blurRadius = 16.dp,
                        shadowElevation = 3.dp,
                        shadowColor = shadowColor,
                        blurStrength = 1f,
                        drawInvalidationRead = drawInvalidationRead,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(closeButtonSize)
                            .graphicsLayer {
                                alpha = closeAlpha
                                scaleX = closeScale
                                scaleY = closeScale
                            }
                            .then(
                                if (searchOpen) {
                                    Modifier
                                        .testTag(SettingsPreviewTestTags.SEARCH_CLOSE)
                                        .clickable(
                                            interactionSource = closeInteraction,
                                            indication = ripple(bounded = true),
                                            role = Role.Button,
                                            onClickLabel = stringResource(R.string.preview_close),
                                            onClick = onCloseSearch,
                                        )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.preview_close),
                                tint = colors.onSurface,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = (1f - closeAlpha) * -45f },
                            )
                        }
                    }
                }
            }
        }
    }
}
