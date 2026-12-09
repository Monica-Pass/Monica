package takagi.ru.monica.ui.password

import takagi.ru.monica.R
import androidx.compose.ui.res.stringResource

import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun MappingDegradationConfirmDialog(
    prompt: MappingDegradationGatePrompt,
    onConfirm: (MappingTransferDecision) -> Unit,
    onDismiss: () -> Unit,
) {
    val promptKey = prompt
    val summary = prompt.summary
    val isCopy = prompt.isCopy
    val strings = transferStrings(prompt)
    val motionEnabled = localExpressiveMotionEnabled()
    var preserveCompatible by remember(prompt) { mutableStateOf(prompt.canPreserve) }
    var detailsExpanded by remember(prompt) { mutableStateOf(false) }
    var actionCommitted by remember(prompt) { mutableStateOf(false) }
    val scrollState = remember(prompt) { ScrollState(0) }
    fun commitProceed() {
        if (!actionCommitted) {
            actionCommitted = true
            onConfirm(if (prompt.canPreserve && preserveCompatible) MappingTransferDecision.PRESERVE else MappingTransferDecision.OMIT)
        }
    }
    fun commitDismiss() {
        if (!actionCommitted) { actionCommitted = true; onDismiss() }
    }
    DisposableEffect(prompt) {
        onDispose { prompt.response.complete(MappingTransferDecision.CANCEL) }
    }

    val entranceAlpha = remember(promptKey, motionEnabled) {
        Animatable(if (motionEnabled) 0f else 1f)
    }
    val entranceScale = remember(promptKey, motionEnabled) {
        Animatable(if (motionEnabled) 0.95f else 1f)
    }
    val entranceEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val entranceSpatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    LaunchedEffect(promptKey, motionEnabled) {
        if (!motionEnabled) {
            entranceAlpha.snapTo(1f)
            entranceScale.snapTo(1f)
        } else {
            launch { entranceAlpha.animateTo(1f, animationSpec = entranceEffectsSpec) }
            launch { entranceScale.animateTo(1f, animationSpec = entranceSpatialSpec) }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val isLight = colorScheme.surface.luminance() > 0.5f
    val dialogContainerColor = if (isLight) colorScheme.surface else colorScheme.surfaceContainerHigh
    val recessedPanelColor = if (isLight) colorScheme.surfaceContainerLow else colorScheme.surfaceContainer

    val capturedDensity = LocalDensity.current
    val capturedLayoutDirection = LocalLayoutDirection.current
    val fontScale = capturedDensity.fontScale
    val containerSize = LocalWindowInfo.current.containerSize
    val configuration = LocalConfiguration.current
    val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()

    val hostWidthDp = if (containerSize.width > 0) {
        with(capturedDensity) { containerSize.width.toDp() }
    } else {
        configuration.screenWidthDp.dp
    }
    val hostHeightDp = if (containerSize.height > 0) {
        with(capturedDensity) { containerSize.height.toDp() }
    } else {
        configuration.screenHeightDp.dp
    }
    val safeVerticalDp = safeDrawingPadding.calculateTopPadding() +
        safeDrawingPadding.calculateBottomPadding()
    val usableHeightDp = (hostHeightDp - safeVerticalDp).coerceAtLeast(240.dp)

    val horizontalMargin = if (hostWidthDp < 360.dp) 16.dp else 24.dp
    val dialogWidth = (hostWidthDp - horizontalMargin * 2)
        .coerceAtMost(480.dp)
        .coerceAtLeast(240.dp.coerceAtMost(hostWidthDp))
    val dialogMaxHeight = (usableHeightDp * 0.88f).coerceAtLeast(240.dp)

    val compactLayout = dialogWidth < 320.dp || fontScale >= 1.45f
    val stackActionButtons = dialogWidth < 310.dp || fontScale >= 1.45f
    val stackHeaderIcon = dialogWidth < 310.dp && fontScale >= 1.7f
    val stackRoleRowCount = dialogWidth < 310.dp && fontScale >= 1.75f
    val innerHorizontalPadding = if (compactLayout) 18.dp else 22.dp
    val innerTopPadding = if (compactLayout) 18.dp else 22.dp
    val innerBottomPadding = if (compactLayout) 16.dp else 20.dp
    val consequenceScrollsWithBody =
        usableHeightDp < 460.dp || (usableHeightDp < 560.dp && fontScale >= 1.5f)

    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val discardBadgeBg = if (isCopy) colorScheme.tertiaryContainer else colorScheme.errorContainer
    val discardBadgeFg = if (isCopy) colorScheme.onTertiaryContainer else colorScheme.onErrorContainer
    val discardConfirmBg = if (isCopy) colorScheme.tertiary else colorScheme.error
    val discardConfirmFg = if (isCopy) colorScheme.onTertiary else colorScheme.onError

    val badgeBgColor by animateColorAsState(
        targetValue = if (preserveCompatible) colorScheme.primaryContainer else discardBadgeBg,
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmBadgeBg",
    )
    val badgeFgColor by animateColorAsState(
        targetValue = if (preserveCompatible) colorScheme.onPrimaryContainer else discardBadgeFg,
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmBadgeFg",
    )
    val confirmBgColor by animateColorAsState(
        targetValue = if (preserveCompatible) colorScheme.primary else discardConfirmBg,
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmProceedBg",
    )
    val confirmFgColor by animateColorAsState(
        targetValue = if (preserveCompatible) colorScheme.onPrimary else discardConfirmFg,
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmProceedFg",
    )

    BasicAlertDialog(
        onDismissRequest = { commitDismiss() },
        // Keep the Android window fixed while Compose resizes and recenters the card in one frame.
        // A wrap-content window otherwise recenters independently of the detail height animation.
        modifier = Modifier.fillMaxSize(),
        properties = DialogProperties(
            securePolicy = takagi.ru.monica.ui.components.rememberOverlaySecurePolicy(),
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // BasicAlertDialog hosts a separate Android window; reapply captured host density
        // and layout direction so preview fontScale and RTL overrides take true effect.
        CompositionLocalProvider(
            LocalDensity provides capturedDensity,
            LocalLayoutDirection provides capturedLayoutDirection,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(safeDrawingPadding).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { commitDismiss() },
                ),
                contentAlignment = Alignment.Center,
            ) {
            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .heightIn(max = dialogMaxHeight)
                    .pointerInput(Unit) { detectTapGestures { /* keep inside taps inside */ } }
                    .graphicsLayer {
                        alpha = entranceAlpha.value
                        scaleX = entranceScale.value
                        scaleY = entranceScale.value
                    }
                    .semantics { testTagsAsResourceId = true }
                    .testTag(MoveConfirmTestTags.DIALOG),
                shape = RoundedCornerShape(28.dp),
                color = dialogContainerColor,
                shadowElevation = 6.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Single vertical scroll area wrapping header, summary, details, and compat option.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .testTag(MoveConfirmTestTags.SCROLL)
                            .padding(
                                start = innerHorizontalPadding,
                                end = innerHorizontalPadding,
                                top = innerTopPadding,
                                bottom = 12.dp,
                            ),
                    ) {
                        DialogHeader(
                            title = strings.title,
                            leadMessage = if ((summary.degradedEntryCount == 1 && summary.overflowCount == 0)) {
                                strings.singleLeadMessage
                            } else {
                                strings.multiLeadMessage(summary.degradedEntryCount)
                            },
                            isCopy = isCopy,
                            preserveCompatible = preserveCompatible,
                            badgeBgColor = badgeBgColor,
                            badgeFgColor = badgeFgColor,
                            stacked = stackHeaderIcon,
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        if ((summary.degradedEntryCount == 1 && summary.overflowCount == 0)) {
                            val resolvedTitle = summary.entryLines.firstOrNull()?.entryTitle
                                ?.trim()
                                .orEmpty()
                                .ifEmpty { strings.untitledEntry }
                            SingleEntryCompactPanel(
                                entryTitle = resolvedTitle,
                                roleCounts = summary.roleCounts,
                                strings = strings,
                                panelColor = recessedPanelColor,
                                pillColor = if (isLight) colorScheme.surface else colorScheme.surfaceContainerHigh,
                            )
                        } else if (summary.roleCounts.isNotEmpty() || summary.entryLines.isNotEmpty()) {
                            UnifiedMultiSummaryPanel(
                                promptKey = promptKey,
                                summary = summary,
                                strings = strings,
                                panelColor = recessedPanelColor,
                                expanded = detailsExpanded,
                                motionEnabled = motionEnabled,
                                stackedRowCount = stackRoleRowCount,
                                onToggleExpand = { detailsExpanded = !detailsExpanded },
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        PreserveCompatibleToggle(
                            enabled = prompt.canPreserve,
                            checked = preserveCompatible,
                            title = strings.preserveTitle,
                            subtitle = strings.preserveSubtitle,
                            isLight = isLight,
                            inactiveContainerColor = recessedPanelColor,
                            motionEnabled = motionEnabled,
                            onCheckedChange = { preserveCompatible = it },
                        )

                        if (consequenceScrollsWithBody) {
                            Spacer(modifier = Modifier.height(12.dp))
                            ConsequenceNotice(
                                isCopy = isCopy,
                                preserveCompatible = preserveCompatible,
                                text = if (preserveCompatible) {
                                    strings.preserveConsequence
                                } else {
                                    strings.discardConsequence
                                },
                            )
                        }
                    }

                    // Hairline scroll cue appears only when more scrollable content exists below.
                    val dividerAlpha by animateFloatAsState(
                        targetValue = if (scrollState.canScrollForward) 1f else 0f,
                        animationSpec = if (motionEnabled) {
                            MaterialTheme.motionScheme.fastEffectsSpec()
                        } else {
                            snap()
                        },
                        label = "moveConfirmScrollDivider",
                    )
                    if (dividerAlpha > 0.01f) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = colorScheme.outlineVariant.copy(alpha = 0.4f * dividerAlpha),
                        )
                    }

                    // Fixed footer: clear consequence notice + equal-size twin action buttons.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = innerHorizontalPadding,
                                end = innerHorizontalPadding,
                                top = if (consequenceScrollsWithBody) 10.dp else 12.dp,
                                bottom = innerBottomPadding,
                            ),
                    ) {
                        if (!consequenceScrollsWithBody) {
                            ConsequenceNotice(
                                isCopy = isCopy,
                                preserveCompatible = preserveCompatible,
                                text = if (preserveCompatible) {
                                    strings.preserveConsequence
                                } else {
                                    strings.discardConsequence
                                },
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                        }

                        val buttonPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        EqualSizeActionButtons(
                            stacked = stackActionButtons,
                            spacing = 10.dp,
                            minButtonHeight = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            FilledTonalButton(
                                onClick = { commitDismiss() },
                                enabled = !actionCommitted,
                                shape = CircleShape,
                                contentPadding = buttonPadding,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier
                                    .semantics { contentDescription = strings.cancelContentDescription }
                                    .testTag(MoveConfirmTestTags.CANCEL),
                            ) {
                                Text(
                                    text = strings.cancel,
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                    softWrap = true,
                                    maxLines = Int.MAX_VALUE,
                                    overflow = TextOverflow.Clip,
                                )
                            }

                            Button(
                                onClick = { commitProceed() },
                                enabled = !actionCommitted,
                                shape = CircleShape,
                                contentPadding = buttonPadding,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = confirmBgColor,
                                    contentColor = confirmFgColor,
                                ),
                                modifier = Modifier.testTag(MoveConfirmTestTags.PROCEED),
                            ) {
                                Text(
                                    text = if (preserveCompatible) {
                                        strings.confirmPreserve
                                    } else {
                                        strings.confirmDiscard
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                    softWrap = true,
                                    maxLines = Int.MAX_VALUE,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DialogHeader(
    title: String,
    leadMessage: String,
    isCopy: Boolean,
    preserveCompatible: Boolean,
    badgeBgColor: Color,
    badgeFgColor: Color,
    stacked: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val badgeShape = if (isCopy) {
        MaterialShapes.Cookie6Sided.toShape()
    } else {
        MaterialShapes.Clover4Leaf.toShape()
    }
    val badgeIcon = when {
        isCopy -> Icons.Rounded.ContentCopy
        preserveCompatible -> Icons.Rounded.DriveFileMove
        else -> Icons.Rounded.WarningAmber
    }
    val badge: @Composable () -> Unit = {
        Surface(
            shape = badgeShape,
            color = badgeBgColor,
            contentColor = badgeFgColor,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    val textBlock: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colorScheme.onSurface,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() }
                    .testTag(MoveConfirmTestTags.TITLE),
            )
            Text(
                text = leadMessage,
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.ContentOrLtr),
                color = colorScheme.onSurfaceVariant,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MoveConfirmTestTags.MESSAGE),
            )
        }
    }

    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            badge()
            textBlock(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.padding(top = 2.dp)) {
                badge()
            }
            textBlock(Modifier.weight(1f))
        }
    }
}

/**
 * Direct single-entry presentation: entry title once, followed by compact content-type pills.
 * Eliminates repeating the title and types across separate summary and detail cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingleEntryCompactPanel(
    entryTitle: String,
    roleCounts: List<MappingDegradationRoleCount>,
    strings: TransferStrings,
    panelColor: Color,
    pillColor: Color,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = panelColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(17.dp),
                )
                Text(
                    text = entryTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(MoveConfirmTestTags.SINGLE_TITLE),
                )
            }

            if (roleCounts.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    roleCounts.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = pillColor,
                            modifier = Modifier
                                .semantics(mergeDescendants = true) {}
                                .testTag(MoveConfirmTestTags.roleRow(item.roleTitleRes.toString())),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = roleIcon(item.roleTitleRes),
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = strings.roleLabel(item.roleTitleRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurface,
                                    softWrap = true,
                                    maxLines = Int.MAX_VALUE,
                                    overflow = TextOverflow.Clip,
                                )
                                if (item.count > 1) {
                                    Text(
                                        text = strings.roleItemCount(item.count),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDirection = TextDirection.ContentOrLtr,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag(
                                            MoveConfirmTestTags.roleCount(item.roleTitleRes.toString()),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single cohesive tonal panel combining compact role counts and an integrated
 * expandable detail list (up to [MOVE_CONFIRM_DETAIL_LINE_CAP] items + overflow note).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UnifiedMultiSummaryPanel(
    promptKey: Any,
    summary: MappingDegradationSummary,
    strings: TransferStrings,
    panelColor: Color,
    expanded: Boolean,
    motionEnabled: Boolean,
    stackedRowCount: Boolean,
    onToggleExpand: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val visibility = remember(promptKey, motionEnabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "moveConfirmDetailsTransition")

    // Same spatial spring as BitwardenVaultMotion; effects springs are too quick for layout.
    val heightSpec = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 410f,
            visibilityThreshold = 0.001f,
        )
    }
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val chevronSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    val heightProgress by transition.animateFloat(
        transitionSpec = { if (motionEnabled) heightSpec else snap() },
        label = "moveConfirmDetailsHeight",
    ) { isOpen -> if (isOpen) 1f else 0f }

    val contentAlpha by transition.animateFloat(
        transitionSpec = { if (motionEnabled) fadeSpec else snap() },
        label = "moveConfirmDetailsAlpha",
    ) { isOpen -> if (isOpen) 1f else 0f }

    val chevronRotation by transition.animateFloat(
        transitionSpec = { if (motionEnabled) chevronSpec else snap() },
        label = "moveConfirmChevronRotation",
    ) { isOpen -> if (isOpen) 180f else 0f }

    val retainsBody = if (motionEnabled) {
        visibility.currentState || visibility.targetState || !visibility.isIdle || heightProgress > 0.001f
    } else {
        expanded
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = panelColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (summary.roleCounts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    summary.roleCounts.forEach { item ->
                        CompactRoleRow(
                            roleCount = item,
                            strings = strings,
                            stacked = stackedRowCount,
                        )
                    }
                }
            }

            if (summary.entryLines.isNotEmpty()) {
                if (summary.roleCounts.isNotEmpty()) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.28f),
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }

                val triggerClip = RoundedCornerShape(
                    topStart = if (summary.roleCounts.isEmpty()) 20.dp else 0.dp,
                    topEnd = if (summary.roleCounts.isEmpty()) 20.dp else 0.dp,
                    bottomStart = if (retainsBody) 0.dp else 20.dp,
                    bottomEnd = if (retainsBody) 0.dp else 20.dp,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(triggerClip)
                        .clickable(
                            role = Role.Button,
                            onClick = onToggleExpand,
                        )
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                        .semantics(mergeDescendants = true) {
                            stateDescription = if (expanded) {
                                strings.expandedStateDescription
                            } else {
                                strings.collapsedStateDescription
                            }
                        }
                        .testTag(MoveConfirmTestTags.EXPAND),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (expanded) {
                            strings.hideDetails((summary.entryLines.size + summary.overflowCount))
                        } else {
                            strings.showDetails((summary.entryLines.size + summary.overflowCount))
                        },
                        style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.ContentOrLtr),
                        color = colorScheme.primary,
                        softWrap = true,
                        maxLines = Int.MAX_VALUE,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                    )
                }

                if (retainsBody) {
                    SmoothHeightReveal(
                        heightFraction = heightProgress,
                        contentAlpha = contentAlpha,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(MoveConfirmTestTags.DETAILS),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        ) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = colorScheme.outlineVariant.copy(alpha = 0.22f),
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            summary.entryLines.forEachIndexed { index, line ->
                                DetailLineRow(
                                    index = index,
                                    line = line,
                                    strings = strings,
                                )
                                if (index < summary.entryLines.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = colorScheme.outlineVariant.copy(alpha = 0.18f),
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                }
                            }

                            if (summary.overflowCount > 0) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = colorScheme.outlineVariant.copy(alpha = 0.22f),
                                    modifier = Modifier.padding(vertical = 9.dp),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics(mergeDescendants = true) {}
                                        .testTag(MoveConfirmTestTags.OVERFLOW),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 1.dp)
                                            .size(15.dp),
                                    )
                                    Text(
                                        text = strings.overflowNotice(
                                            summary.entryLines.size,
                                            summary.overflowCount,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr),
                                        color = colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                        maxLines = Int.MAX_VALUE,
                                        overflow = TextOverflow.Clip,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactRoleRow(
    roleCount: MappingDegradationRoleCount,
    strings: TransferStrings,
    stacked: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val label = strings.roleLabel(roleCount.roleTitleRes)
    val countText = strings.roleItemCount(roleCount.count)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag(MoveConfirmTestTags.roleRow(roleCount.roleTitleRes.toString())),
        verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = roleIcon(roleCount.roleTitleRes),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = if (stacked) 2.dp else 0.dp)
                .size(18.dp),
        )
        if (stacked) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                )
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                        textDirection = TextDirection.ContentOrLtr,
                    ),
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(MoveConfirmTestTags.roleCount(roleCount.roleTitleRes.toString())),
                )
            }
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = countText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum",
                    textDirection = TextDirection.ContentOrLtr,
                ),
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(MoveConfirmTestTags.roleCount(roleCount.roleTitleRes.toString())),
            )
        }
    }
}

@Composable
private fun DetailLineRow(
    index: Int,
    line: MappingDegradationEntryLine,
    strings: TransferStrings,
) {
    val colorScheme = MaterialTheme.colorScheme
    val displayTitle = line.entryTitle.trim().ifEmpty { strings.untitledEntry }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag(MoveConfirmTestTags.detailLine(index)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.ContentOrLtr),
            fontWeight = FontWeight.Medium,
            color = colorScheme.onSurface,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = roleIcon(line.roleTitleRes),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = strings.roleLabel(line.roleTitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Interactive M3 Switch row for the proposed compatible-field preservation choice.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PreserveCompatibleToggle(
    enabled: Boolean,
    checked: Boolean,
    title: String,
    subtitle: String,
    isLight: Boolean,
    inactiveContainerColor: Color,
    motionEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val activeContainer = colorScheme.primaryContainer.copy(alpha = if (isLight) 0.54f else 0.42f)

    val containerColor by animateColorAsState(
        targetValue = if (checked) activeContainer else inactiveContainerColor,
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmPreserveBg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (checked) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmPreserveTitle",
    )
    val subtitleColor by animateColorAsState(
        targetValue = if (checked) {
            colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        } else {
            colorScheme.onSurfaceVariant
        },
        animationSpec = if (motionEnabled) colorSpec else snap(),
        label = "moveConfirmPreserveSub",
    )

    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                enabled = enabled,
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .testTag(MoveConfirmTestTags.PRESERVE),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = titleColor,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip,
                )
            }
            Switch(
                enabled = enabled,
                checked = checked,
                onCheckedChange = null,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun ConsequenceNotice(
    isCopy: Boolean,
    preserveCompatible: Boolean,
    text: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val leadingIcon: ImageVector? = when {
        !preserveCompatible -> Icons.Rounded.WarningAmber
        isCopy -> Icons.Rounded.Info
        else -> null
    }
    val accentColor = when {
        !preserveCompatible && isCopy -> colorScheme.tertiary
        !preserveCompatible -> colorScheme.error
        isCopy -> colorScheme.primary
        else -> colorScheme.onSurfaceVariant
    }
    val textColor = when {
        !preserveCompatible && isCopy -> colorScheme.tertiary
        !preserveCompatible -> colorScheme.error
        else -> colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag(MoveConfirmTestTags.CONSEQUENCE),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr),
            fontWeight = if (preserveCompatible) FontWeight.Normal else FontWeight.Medium,
            color = textColor,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Clip,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Single-driver height reveal that measures true natural content height
 * and smoothly interpolates clipped height and opacity with zero overshoot.
 */
@Composable
private fun SmoothHeightReveal(
    heightFraction: Float,
    contentAlpha: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { alpha = contentAlpha.coerceIn(0f, 1f) },
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val naturalHeight = placeables.maxOfOrNull { it.height } ?: 0
        val currentHeight = (naturalHeight * heightFraction.coerceIn(0f, 1f)).roundToInt()
        layout(constraints.maxWidth, constraints.constrainHeight(currentHeight)) {
            placeables.forEach { it.placeRelative(0, 0) }
        }
    }
}

/**
 * Places two action buttons at identical width and identical height (`>= minButtonHeight`).
 * Renders side-by-side on standard screens and stacks vertically on narrow or large-font layouts.
 */
@Composable
private fun EqualSizeActionButtons(
    stacked: Boolean,
    spacing: Dp,
    minButtonHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth.coerceAtLeast(0)
        val spacingPx = spacing.roundToPx()
        val minHeightPx = minButtonHeight.roundToPx()
        if (measurables.isEmpty()) {
            return@Layout layout(width, 0) {}
        }

        if (stacked || measurables.size == 1) {
            val tallest = measurables.maxOf { it.maxIntrinsicHeight(width) }
            val targetHeight = maxOf(minHeightPx, tallest)
            val childConstraints = Constraints(
                minWidth = width,
                maxWidth = width,
                minHeight = targetHeight,
                maxHeight = Constraints.Infinity,
            )
            val placeables = measurables.map { it.measure(childConstraints) }
            val totalHeight = placeables.sumOf { it.height } +
                spacingPx * (placeables.size - 1).coerceAtLeast(0)
            layout(width, constraints.constrainHeight(totalHeight)) {
                var y = 0
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height
                    if (index < placeables.lastIndex) y += spacingPx
                }
            }
        } else {
            val count = measurables.size
            val slotWidth = ((width - spacingPx * (count - 1)) / count).coerceAtLeast(0)
            val tallest = measurables.maxOf { it.maxIntrinsicHeight(slotWidth) }
            val targetHeight = maxOf(minHeightPx, tallest)
            val childConstraints = Constraints(
                minWidth = slotWidth,
                maxWidth = slotWidth,
                minHeight = targetHeight,
                maxHeight = Constraints.Infinity,
            )
            val placeables = measurables.map { it.measure(childConstraints) }
            val rowHeight = placeables.maxOf { it.height }
            layout(width, constraints.constrainHeight(rowHeight)) {
                var x = 0
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(x, 0)
                    x += slotWidth
                    if (index < placeables.lastIndex) x += spacingPx
                }
            }
        }
    }
}

private fun roleIcon(role: Int): ImageVector = when (role) {
    R.string.entry_mapping_role_password_history -> Icons.Rounded.History
    R.string.entry_mapping_role_icon -> Icons.Rounded.Image
    R.string.entry_mapping_role_attachment -> Icons.Rounded.AttachFile
    R.string.entry_mapping_role_link_refs, R.string.entry_mapping_role_bound_relations -> Icons.Rounded.Link
    R.string.entry_mapping_role_archived -> Icons.Rounded.Archive
    else -> Icons.Rounded.Tune
}

private object MoveConfirmTestTags {
    const val DIALOG = "move_confirm_dialog"
    const val SCROLL = "move_confirm_scroll"
    const val EXPAND = "move_confirm_expand"
    const val PRESERVE = "move_confirm_preserve"
    const val CANCEL = "move_confirm_cancel"
    const val PROCEED = "move_confirm_proceed"

    const val TITLE = "move_confirm_title"
    const val MESSAGE = "move_confirm_message"
    const val SINGLE_TITLE = "move_confirm_single_title"
    const val DETAILS = "move_confirm_details"
    const val OVERFLOW = "move_confirm_overflow"
    const val CONSEQUENCE = "move_confirm_consequence"

    fun roleRow(roleKey: String): String = "move_confirm_role_$roleKey"
    fun roleCount(roleKey: String): String = "move_confirm_role_count_$roleKey"
    fun detailLine(index: Int): String = "move_confirm_detail_$index"
}

private class TransferStrings(
    val title: String,
    val singleLeadMessage: String,
    val multiLeadMessage: (entryCount: Int) -> String,
    val roleItemCount: (count: Int) -> String,
    val showDetails: (totalCount: Int) -> String,
    val hideDetails: (totalCount: Int) -> String,
    val expandedStateDescription: String,
    val collapsedStateDescription: String,
    val overflowNotice: (shownCount: Int, remainingCount: Int) -> String,
    val untitledEntry: String,
    val preserveTitle: String,
    val preserveSubtitle: String,
    val preserveConsequence: String,
    val discardConsequence: String,
    val cancel: String,
    val cancelContentDescription: String,
    val confirmPreserve: String,
    val confirmDiscard: String,
    val roleLabel: (Int) -> String,
)

@Composable
private fun transferStrings(prompt: MappingDegradationGatePrompt): TransferStrings {
    val resources = androidx.compose.ui.platform.LocalResources.current
    val details = stringResource(R.string.entry_mapping_degradation_dialog_details)
    val hide = stringResource(R.string.mdbx_ui_collapse_details)
    val count = prompt.summary.degradedEntryCount
    val affected = stringResource(R.string.transfer_design_affected, count)
    val copy = prompt.isCopy
    val cancel = stringResource(R.string.cancel)
    return TransferStrings(
        title = stringResource(if (copy) R.string.transfer_design_copy_title else R.string.transfer_design_move_title),
        singleLeadMessage = affected, multiLeadMessage = { affected },
        roleItemCount = { java.text.NumberFormat.getIntegerInstance().format(it) },
        showDetails = { "$details · $it" }, hideDetails = { "$hide · $it" },
        expandedStateDescription = hide, collapsedStateDescription = details,
        overflowNotice = { _, n -> resources.getQuantityString(R.plurals.entry_mapping_degradation_dialog_overflow, n, n) },
        untitledEntry = stringResource(R.string.untitled),
        preserveTitle = stringResource(if (prompt.reviewingBoundNotes) R.string.transfer_note_include else R.string.transfer_design_preserve),
        preserveSubtitle = stringResource(when {
            prompt.reviewingBoundNotes && !prompt.canPreserve -> R.string.transfer_note_unavailable
            prompt.canPreserve -> R.string.transfer_design_supported
            else -> R.string.transfer_design_unavailable
        }),
        preserveConsequence = stringResource(if (prompt.reviewingBoundNotes) R.string.transfer_note_snapshot else if (copy) R.string.transfer_design_copy_kept else R.string.transfer_design_move_verified),
        discardConsequence = stringResource(if (prompt.reviewingBoundNotes) R.string.transfer_note_omit else if (copy) R.string.transfer_design_copy_omission else R.string.transfer_design_move_loss),
        cancel = cancel, cancelContentDescription = cancel,
        confirmPreserve = stringResource(if (copy) R.string.transfer_design_preserve_copy else R.string.transfer_design_preserve_move),
        confirmDiscard = stringResource(if (copy) R.string.transfer_design_omit_copy else R.string.transfer_design_omit_move),
        roleLabel = { resources.getString(it) },
    )
}
