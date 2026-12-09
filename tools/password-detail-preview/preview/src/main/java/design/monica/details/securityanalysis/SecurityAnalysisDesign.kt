package design.monica.details.securityanalysis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import design.monica.details.R
import kotlinx.coroutines.isActive

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
internal fun SecurityAnalysisDesign(
    state: AnalysisPreviewState,
    darkTheme: Boolean,
    motionEnabled: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onScopeSelected: (String) -> Unit,
    onAutoAnalysisChanged: (Boolean) -> Unit,
    onIssueSelected: (AnalysisIssue) -> Unit,
) {
    SecurityAnalysisDesignTheme(darkTheme = darkTheme) {
        val colorScheme = MaterialTheme.colorScheme
        val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
        var selectedTier by remember { mutableStateOf<StrengthTier?>(null) }

        // Clear transient tier highlight when switching vaults so the full transition stays clear.
        LaunchedEffect(state.scopeKey) {
            selectedTier = null
        }

        val isEmpty = state.score == null && state.strength.total == 0
        val panelEnter = if (motionEnabled) {
            expandVertically(tween(260)) + fadeIn(tween(220))
        } else {
            EnterTransition.None
        }
        val panelExit = if (motionEnabled) {
            shrinkVertically(tween(220)) + fadeOut(tween(180))
        } else {
            ExitTransition.None
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .semantics { testTagsAsResourceId = true }
                .testTag("analysis_root")
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = colorScheme.background,
            contentColor = colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.sec_design_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = colorScheme.onSurface,
                            ),
                            modifier = Modifier.testTag("analysis_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.sec_design_back),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !state.isAnalyzing,
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = colorScheme.primary,
                                disabledContentColor = colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                            ),
                            modifier = Modifier.testTag("analysis_refresh"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.sec_design_refresh),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colorScheme.background,
                        scrolledContainerColor = colorScheme.surfaceContainerLow,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Inline actionable error banner
                    AnimatedVisibility(
                        visible = state.error != null,
                        enter = panelEnter,
                        exit = panelExit,
                    ) {
                        state.error?.let { message ->
                            AnalysisErrorBanner(
                                message = message,
                                onRetry = onRefresh,
                            )
                        }
                    }

                    // Vault scope rail directly above the health instrument for instant switching
                    if (state.scopes.isNotEmpty()) {
                        AnalysisScopeSection(
                            scopes = state.scopes,
                            selectedScopeKey = state.scopeKey,
                            motionEnabled = motionEnabled,
                            onScopeSelected = onScopeSelected,
                        )
                    }

                    // Hero health + animated password strength spectrum, or purposeful empty state
                    val selectedScopeCount = state.scopes.firstOrNull { it.key == state.scopeKey }?.itemCount
                    if (isEmpty) {
                        AnalysisEmptyCard(
                            isAnalyzing = state.isAnalyzing,
                            motionEnabled = motionEnabled,
                            onRefresh = onRefresh,
                        )
                    } else {
                        VaultHealthAndSpectrumCard(
                            score = state.score,
                            affectedCount = state.affectedCount,
                            strength = state.strength,
                            selectedScopeCount = selectedScopeCount,
                            selectedTier = selectedTier,
                            isAnalyzing = state.isAnalyzing,
                            motionEnabled = motionEnabled,
                            onTierToggled = { tier ->
                                selectedTier = if (selectedTier == tier) null else tier
                            },
                        )
                    }

                    // Findings grouped list card (all 5 issue categories, zero repeated counts)
                    if (state.issues.isNotEmpty()) {
                        AnalysisFindingsSection(
                            issues = state.issues,
                            onIssueSelected = onIssueSelected,
                        )
                    }

                    // Automatic analysis preference card
                    AutoAnalysisPreferenceSection(
                        checked = state.autoAnalysis,
                        onCheckedChange = onAutoAnalysisChanged,
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun AnalysisErrorBanner(
    message: String,
    onRetry: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.errorContainer,
        border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analysis_error"),
    ) {
        BoxWithConstraints(modifier = Modifier.padding(14.dp)) {
            val stackButton = maxWidth < 290.dp || LocalDensity.current.fontScale >= 1.5f
            if (stackButton) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = colorScheme.onErrorContainer,
                            modifier = Modifier.padding(top = 1.dp).size(20.dp),
                        )
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FilledTonalButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(text = stringResource(R.string.sec_design_retry))
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sec_design_retry),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisScopeSection(
    scopes: List<AnalysisScopeOption>,
    selectedScopeKey: String,
    motionEnabled: Boolean,
    onScopeSelected: (String) -> Unit,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(selectedScopeKey, scopes, motionEnabled) {
        val index = scopes.indexOfFirst { it.key == selectedScopeKey }
        if (index < 0) return@LaunchedEffect
        val layout = rowState.layoutInfo
        val selectedVisible = layout.visibleItemsInfo.any {
            it.index == index && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset
        }
        if (!selectedVisible) {
            if (motionEnabled && index > 0) rowState.animateScrollToItem(index)
            else rowState.scrollToItem(index)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionEyebrow(text = stringResource(R.string.sec_design_scope_section))
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("analysis_scope"),
            state = rowState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(scopes, key = { it.key }) { scope ->
                ScopeOptionChip(
                    option = scope,
                    isSelected = scope.key == selectedScopeKey,
                    motionEnabled = motionEnabled,
                    onClick = { onScopeSelected(scope.key) },
                )
            }
        }
    }
}

@Composable
private fun ScopeOptionChip(
    option: AnalysisScopeOption,
    isSelected: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalAnalysisStrengthPalette.current
    val colorSpec = if (motionEnabled) tween<Color>(durationMillis = 200) else snap()
    val cornerSpec = if (motionEnabled) {
        spring<Dp>(dampingRatio = 0.82f, stiffness = 420f)
    } else {
        snap()
    }
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) colorScheme.primaryContainer else palette.cardSurface,
        animationSpec = colorSpec,
        label = "scopeChipBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = colorSpec,
        label = "scopeChipFg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            colorScheme.primaryContainer
        } else {
            colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = colorSpec,
        label = "scopeChipBorder",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected) 20.dp else 12.dp,
        animationSpec = cornerSpec,
        label = "scopeChipRadius",
    )
    val countColor by animateColorAsState(
        targetValue = if (isSelected) {
            colorScheme.onPrimaryContainer.copy(alpha = 0.76f)
        } else {
            colorScheme.onSurfaceVariant
        },
        animationSpec = colorSpec,
        label = "scopeChipCountFg",
    )
    val checkEnter = if (motionEnabled) {
        fadeIn(tween(150)) + expandHorizontally(tween(180))
    } else {
        EnterTransition.None
    }
    val checkExit = if (motionEnabled) {
        fadeOut(tween(120)) + shrinkHorizontally(tween(160))
    } else {
        ExitTransition.None
    }

    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag("analysis_scope_${option.key}"),
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (isSelected) 12.dp else 14.dp,
                end = 14.dp,
                top = 9.dp,
                bottom = 9.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                visible = isSelected,
                enter = checkEnter,
                exit = checkExit,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(16.dp),
                )
            }
            Text(
                text = option.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = option.itemCount.toString(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = countColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class ScoreSealMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VaultHealthAndSpectrumCard(
    score: Int?,
    affectedCount: Int,
    strength: AnalysisStrength,
    selectedScopeCount: Int?,
    selectedTier: StrengthTier?,
    isAnalyzing: Boolean,
    motionEnabled: Boolean,
    onTierToggled: (StrengthTier) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalAnalysisStrengthPalette.current

    val bandColor = when {
        score == null -> AnalysisTierColor(
            accent = colorScheme.primary,
            container = colorScheme.primaryContainer,
            onContainer = colorScheme.onPrimaryContainer,
        )
        score >= 80 -> palette.veryStrong
        score >= 55 -> palette.medium
        else -> palette.weak
    }
    val verdictText = when {
        isAnalyzing -> stringResource(R.string.sec_design_analyzing_title)
        score == null -> ""
        score >= 80 -> stringResource(R.string.sec_design_score_good)
        score >= 55 -> stringResource(R.string.sec_design_score_fair)
        else -> stringResource(R.string.sec_design_score_attention)
    }

    val colorSpec = if (motionEnabled) tween<Color>(durationMillis = 280) else snap()
    val animatedSealBg by animateColorAsState(bandColor.container, colorSpec, label = "scoreSealBg")
    val animatedSealFg by animateColorAsState(bandColor.onContainer, colorSpec, label = "scoreSealFg")
    val showDistinctScoredCount = strength.total > 0 && selectedScopeCount != strength.total

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = palette.cardSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Expressive sculpted score seal paired with a concise verdict & affected count
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                val stackHeader = maxWidth < (236f + 72f * (fontScale - 1f).coerceAtLeast(0f)).dp
                if (stackHeader) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ScoreSealBadge(
                            score = score,
                            isAnalyzing = isAnalyzing,
                            motionEnabled = motionEnabled,
                            containerColor = animatedSealBg,
                            contentColor = animatedSealFg,
                        )
                        ScoreSummaryText(
                            verdictText = verdictText,
                            isAnalyzing = isAnalyzing,
                            affectedCount = affectedCount,
                            scoredTotal = if (showDistinctScoredCount) strength.total else null,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ScoreSealBadge(
                            score = score,
                            isAnalyzing = isAnalyzing,
                            motionEnabled = motionEnabled,
                            containerColor = animatedSealBg,
                            contentColor = animatedSealFg,
                        )
                        ScoreSummaryText(
                            verdictText = verdictText,
                            isAnalyzing = isAnalyzing,
                            affectedCount = affectedCount,
                            scoredTotal = if (showDistinctScoredCount) strength.total else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

            // A highlight changes only the chart and legend, not the chart's vertical position.
            Text(
                text = stringResource(R.string.sec_design_strength_title),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )

            SecurityStrengthDistribution(
                strength = strength,
                selectedTier = selectedTier,
                motionEnabled = motionEnabled && !isAnalyzing,
                onTierSelected = onTierToggled,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScoreSealBadge(
    score: Int?,
    isAnalyzing: Boolean,
    motionEnabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    baseSize: Dp = 84.dp,
) {
    val displayScore = score?.coerceIn(0, 100)
    val fontScale = LocalDensity.current.fontScale
    val sealSize = baseSize + (28f * (fontScale - 1f).coerceIn(0f, 1.2f)).dp
    val a11yLabel = displayScore?.let { stringResource(R.string.sec_design_score_out_of_100, it) }
    val denom = stringResource(R.string.sec_design_score_denom)
    val restingShape = if (displayScore != null && displayScore >= 80) 1f else 0f
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst) }
    val shapeProgress = remember { Animatable(restingShape) }
    LaunchedEffect(isAnalyzing, motionEnabled, restingShape) {
        val durationScale = coroutineContext[MotionDurationScale]
        when {
            !motionEnabled || durationScale?.scaleFactor == 0f -> shapeProgress.snapTo(restingShape)
            isAnalyzing -> {
                val pulse = tween<Float>(durationMillis = 660, easing = FastOutSlowInEasing)
                var target = if (shapeProgress.value <= 0.5f) 1f else 0f
                while (isActive && durationScale?.scaleFactor != 0f) {
                    shapeProgress.animateTo(target, pulse)
                    target = 1f - target
                }
                if (isActive) shapeProgress.snapTo(restingShape)
            }
            else -> shapeProgress.animateTo(
                restingShape,
                spring(dampingRatio = 0.86f, stiffness = 260f, visibilityThreshold = 0.001f),
            )
        }
    }
    Box(
        modifier = Modifier
            .size(sealSize)
            .testTag("analysis_score")
            .graphicsLayer {
                shape = ScoreSealMorphShape(morph, if (motionEnabled) shapeProgress.value else restingShape)
                clip = true
            }
            .background(containerColor)
            .clearAndSetSemantics { if (a11yLabel != null) contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        if (displayScore == null) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(30.dp),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = displayScore.toString(),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 31.sp,
                        lineHeight = 33.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = denom,
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                    color = contentColor.copy(alpha = 0.74f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun ScoreSummaryText(
    verdictText: String,
    isAnalyzing: Boolean,
    affectedCount: Int,
    scoredTotal: Int?,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (verdictText.isNotEmpty()) {
            Text(
                text = verdictText,
                modifier = Modifier.analysisStatus(isAnalyzing),
                style = MaterialTheme.typography.headlineSmall,
                color = colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (affectedCount > 0) {
                stringResource(R.string.sec_design_affected_items, affectedCount)
            } else {
                stringResource(R.string.sec_design_no_affected_items)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (scoredTotal != null && scoredTotal > 0) {
            Text(
                text = stringResource(R.string.sec_design_scored_passwords, scoredTotal),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun Modifier.analysisStatus(isAnalyzing: Boolean): Modifier = if (isAnalyzing) {
    testTag("analysis_loading").semantics { liveRegion = LiveRegionMode.Polite }
} else {
    this
}

@Composable
private fun AnalysisEmptyCard(
    isAnalyzing: Boolean,
    motionEnabled: Boolean,
    onRefresh: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalAnalysisStrengthPalette.current
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = palette.cardSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analysis_empty"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScoreSealBadge(
                score = null,
                isAnalyzing = isAnalyzing,
                motionEnabled = motionEnabled,
                containerColor = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
                baseSize = 64.dp,
            )
            Text(
                text = stringResource(
                    if (isAnalyzing) R.string.sec_design_analyzing_title else R.string.sec_design_empty_title,
                ),
                modifier = Modifier.analysisStatus(isAnalyzing),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.sec_design_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = onRefresh,
                enabled = !isAnalyzing,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(text = stringResource(R.string.sec_design_empty_action))
            }
        }
    }
}

@Composable
private fun AnalysisFindingsSection(
    issues: List<AnalysisIssueRow>,
    onIssueSelected: (AnalysisIssue) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = stringResource(R.string.sec_design_findings_section))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            issues.forEachIndexed { index, row ->
                FindingRowCard(
                    row = row,
                    shape = groupedCardShape(index, issues.size),
                    onClick = { onIssueSelected(row.kind) },
                )
            }
        }
    }
}

@Composable
private fun FindingRowCard(
    row: AnalysisIssueRow,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalAnalysisStrengthPalette.current
    val hasIssues = row.count > 0

    val icon: ImageVector = when (row.kind) {
        AnalysisIssue.COMPROMISED -> Icons.Rounded.WarningAmber
        AnalysisIssue.DUPLICATE_PASSWORDS -> Icons.Rounded.ContentCopy
        AnalysisIssue.NO_2FA -> Icons.Rounded.Security
        AnalysisIssue.INACTIVE_PASSKEY -> Icons.Rounded.VpnKey
        AnalysisIssue.DUPLICATE_URLS -> Icons.Rounded.Link
    }

    val title: String = stringResource(
        when (row.kind) {
            AnalysisIssue.COMPROMISED -> R.string.sec_design_issue_compromised_title
            AnalysisIssue.DUPLICATE_PASSWORDS -> R.string.sec_design_issue_reused_title
            AnalysisIssue.NO_2FA -> R.string.sec_design_issue_no_2fa_title
            AnalysisIssue.INACTIVE_PASSKEY -> R.string.sec_design_issue_passkey_title
            AnalysisIssue.DUPLICATE_URLS -> R.string.sec_design_issue_urls_title
        },
    )

    // Supporting copy adds distinct context (or groupCount for grouped findings) without repeating `row.count`.
    val subtitle: String = when (row.kind) {
        AnalysisIssue.COMPROMISED -> stringResource(
            if (hasIssues) R.string.sec_design_issue_compromised_sub
            else R.string.sec_design_issue_compromised_clear,
        )
        AnalysisIssue.DUPLICATE_PASSWORDS -> when {
            !hasIssues -> stringResource(R.string.sec_design_issue_reused_clear)
            row.groupCount != null && row.groupCount > 0 -> stringResource(
                R.string.sec_design_issue_reused_groups,
                row.groupCount,
            )
            else -> stringResource(R.string.sec_design_issue_reused_sub_fallback)
        }
        AnalysisIssue.NO_2FA -> stringResource(
            if (hasIssues) R.string.sec_design_issue_no_2fa_sub
            else R.string.sec_design_issue_no_2fa_clear,
        )
        AnalysisIssue.INACTIVE_PASSKEY -> stringResource(
            if (hasIssues) R.string.sec_design_issue_passkey_sub
            else R.string.sec_design_issue_passkey_clear,
        )
        AnalysisIssue.DUPLICATE_URLS -> when {
            !hasIssues -> stringResource(R.string.sec_design_issue_urls_clear)
            row.groupCount != null && row.groupCount > 0 -> stringResource(
                R.string.sec_design_issue_urls_groups,
                row.groupCount,
            )
            else -> stringResource(R.string.sec_design_issue_urls_sub_fallback)
        }
    }

    val tone = when {
        !hasIssues -> palette.veryStrong
        row.kind == AnalysisIssue.COMPROMISED -> palette.weak
        row.kind == AnalysisIssue.DUPLICATE_PASSWORDS -> palette.medium
        row.kind == AnalysisIssue.NO_2FA -> palette.strong
        else -> AnalysisTierColor(
            accent = colorScheme.primary,
            container = colorScheme.primaryContainer,
            onContainer = colorScheme.onPrimaryContainer,
        )
    }

    val badgeContainer = if (hasIssues) tone.container else palette.trackSurface
    val badgeContent = if (hasIssues) tone.onContainer else colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        shape = shape,
        color = palette.cardSurface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .testTag("analysis_issue_${row.kind.key}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tone.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (hasIssues) icon else Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = tone.onContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = row.count.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeContent,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AutoAnalysisPreferenceSection(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalAnalysisStrengthPalette.current
    val autoTitle = stringResource(R.string.sec_design_auto_title)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = stringResource(R.string.sec_design_auto_section))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = palette.cardSurface,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable(
                    role = Role.Switch,
                    onClick = { onCheckedChange(!checked) },
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Autorenew,
                        contentDescription = null,
                        tint = colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = autoTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.sec_design_auto_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    thumbContent = if (checked) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .testTag("analysis_auto")
                        .semantics { contentDescription = autoTitle },
                )
            }
        }
    }
}

@Composable
private fun SectionEyebrow(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(horizontal = 4.dp)
            .semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
