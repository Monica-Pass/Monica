package design.monica.details.securityanalysis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import design.monica.details.R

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
                        FilledTonalIconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurface,
                            ),
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .testTag("analysis_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.sec_design_back),
                            )
                        }
                    },
                    actions = {
                        FilledTonalIconButton(
                            onClick = onRefresh,
                            enabled = !state.isAnalyzing,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                disabledContainerColor = colorScheme.surfaceContainerHigh,
                                disabledContentColor = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            ),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("analysis_refresh"),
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
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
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

                    // Live analysis progress banner
                    AnimatedVisibility(
                        visible = state.isAnalyzing,
                        enter = panelEnter,
                        exit = panelExit,
                    ) {
                        AnalysisLoadingBanner(
                            progress = state.progress,
                            motionEnabled = motionEnabled,
                        )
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
                            onRefresh = onRefresh,
                        )
                    } else {
                        VaultHealthAndSpectrumCard(
                            score = state.score,
                            affectedCount = state.affectedCount,
                            strength = state.strength,
                            selectedScopeCount = selectedScopeCount,
                            selectedTier = selectedTier,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnalysisLoadingBanner(
    progress: Int,
    motionEnabled: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val clampedProgress = progress.coerceIn(0, 100)
    val animatedFraction by animateFloatAsState(
        targetValue = clampedProgress / 100f,
        animationSpec = if (motionEnabled) tween(durationMillis = 280) else snap(),
        label = "analysisProgress",
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analysis_loading"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sec_design_analyzing_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (clampedProgress > 0) {
                    Text(
                        text = stringResource(R.string.sec_design_analyzing_percent, clampedProgress),
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (motionEnabled) {
                LinearWavyProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = colorScheme.primary,
                    trackColor = colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                )
            } else {
                LinearWavyProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = colorScheme.primary,
                    trackColor = colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                    waveSpeed = 0.dp,
                )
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = stringResource(R.string.sec_design_scope_section))
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("analysis_scope"),
            state = rowState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(scopes, key = { it.key }) { scope ->
                ScopeOptionPill(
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
private fun ScopeOptionPill(
    option: AnalysisScopeOption,
    isSelected: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalAnalysisStrengthPalette.current
    val colorSpec = if (motionEnabled) tween<Color>(durationMillis = 200) else snap()
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) colorScheme.primary else palette.cardSurface,
        animationSpec = colorSpec,
        label = "scopePillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
        animationSpec = colorSpec,
        label = "scopePillFg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) colorScheme.primary else colorScheme.outlineVariant.copy(alpha = 0.55f),
        animationSpec = colorSpec,
        label = "scopePillBorder",
    )
    val countBg = if (isSelected) {
        colorScheme.onPrimary.copy(alpha = 0.18f)
    } else {
        palette.trackSurface
    }
    val countFg = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant

    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag("analysis_scope_${option.key}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp).graphicsLayer { alpha = if (isSelected) 1f else 0f },
            )
            Text(
                text = option.label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(countBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.itemCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = countFg,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
    val isStrongBand = score != null && score >= 80
    val verdictText = when {
        score == null -> ""
        score >= 80 -> stringResource(R.string.sec_design_score_good)
        score >= 55 -> stringResource(R.string.sec_design_score_fair)
        else -> stringResource(R.string.sec_design_score_attention)
    }

    val colorSpec = if (motionEnabled) tween<Color>(durationMillis = 280) else snap()
    val animatedSealBg by animateColorAsState(bandColor.container, colorSpec, label = "scoreSealBg")
    val animatedSealFg by animateColorAsState(bandColor.onContainer, colorSpec, label = "scoreSealFg")
    val sealMorphProgress by animateFloatAsState(
        targetValue = if (isStrongBand) 1f else 0f,
        animationSpec = if (motionEnabled) tween(durationMillis = 360) else snap(),
        label = "scoreSealMorph",
    )
    val sealMorph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst) }
    val showDistinctScoredCount = strength.total > 0 && selectedScopeCount != strength.total

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = palette.cardSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top health header: Expressive score emblem + concise verdict & unique affected count
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                val stackHeader = maxWidth < 280.dp || fontScale >= 1.45f
                if (stackHeader) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ScoreSealBadge(
                            score = score,
                            morph = sealMorph,
                            morphProgress = sealMorphProgress,
                            containerColor = animatedSealBg,
                            contentColor = animatedSealFg,
                        )
                        ScoreSummaryText(
                            verdictText = verdictText,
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
                            morph = sealMorph,
                            morphProgress = sealMorphProgress,
                            containerColor = animatedSealBg,
                            contentColor = animatedSealFg,
                        )
                        ScoreSummaryText(
                            verdictText = verdictText,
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

            // Signature animated Canvas graphic (strictly owns `analysis_chart`, no surrounding text)
            KineticStrengthSpectrumGraphic(
                strength = strength,
                selectedTier = selectedTier,
                motionEnabled = motionEnabled,
                onTierTapped = onTierToggled,
            )

            // 4 interactive strength breakdown stat tiles (`analysis_strength_*`)
            StrengthBreakdownGrid(
                strength = strength,
                selectedTier = selectedTier,
                motionEnabled = motionEnabled,
                onTierSelected = onTierToggled,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScoreSealBadge(
    score: Int?,
    morph: Morph,
    morphProgress: Float,
    containerColor: Color,
    contentColor: Color,
) {
    val displayScore = score?.coerceIn(0, 100)
    val fontScale = LocalDensity.current.fontScale
    val sealSize = (92f * fontScale.coerceIn(1f, 1.48f)).dp
    val a11yLabel = if (displayScore != null) {
        stringResource(R.string.sec_design_score_out_of_100, displayScore)
    } else {
        stringResource(R.string.sec_design_title)
    }
    Box(
        modifier = Modifier
            .size(sealSize)
            .graphicsLayer {
                shape = ScoreSealMorphShape(morph, morphProgress)
                clip = true
            }
            .background(containerColor)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yLabel
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = displayScore?.toString() ?: "—",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 30.sp,
                    lineHeight = 32.sp,
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
            if (displayScore != null) {
                Text(
                    text = stringResource(R.string.sec_design_score_denom),
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                    color = contentColor.copy(alpha = 0.72f),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnalysisEmptyCard(
    isAnalyzing: Boolean,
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
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = stringResource(R.string.sec_design_empty_title),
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
