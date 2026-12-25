package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.cardwallet.WalletDetailPull
import takagi.ru.monica.ui.cardwallet.walletDetailDrag
import takagi.ru.monica.ui.cardwallet.walletDetailFieldEntrance
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import takagi.ru.monica.R
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.data.model.WalletExpiryStatus
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.cardwallet.CardFaceArtwork
import takagi.ru.monica.ui.cardwallet.CardFaceImageProcessor
import takagi.ru.monica.ui.cardwallet.CardFacePreviewData
import takagi.ru.monica.ui.cardwallet.WalletExpiryHint
import takagi.ru.monica.ui.components.BankCardShape
import takagi.ru.monica.ui.components.ExpandableSecretSlot
import takagi.ru.monica.ui.components.FIXED_SINGLE_LINE_MASK
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.PasswordFieldActionMenuButton
import takagi.ru.monica.ui.components.PasswordFieldActionMenuHost
import takagi.ru.monica.ui.components.SecretLifecycleLockGuard
import takagi.ru.monica.ui.components.SingleLineSecretMaskText
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.copyPasswordDetailFieldValue
import takagi.ru.monica.ui.components.entryGroupShape
import takagi.ru.monica.ui.components.observeWindowTouchPoint
import takagi.ru.monica.ui.components.rememberPasswordFieldActionMenuState
import takagi.ru.monica.ui.components.rememberSecretRevealMotion
import takagi.ru.monica.ui.components.rememberTouchPressLocation
import takagi.ru.monica.ui.components.touchFieldMenuTrigger
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.icons.MonicaIcons
import takagi.ru.monica.utils.ClipboardUtils

private val BentoOuterRadius = 24.dp
private val BentoInnerRadius = 6.dp
private val BentoGap = 3.dp

internal data class WalletDetailFieldEntry(
    val key: String,
    val label: String,
    val value: String,
    val copyValue: String = value,
    val icon: ImageVector? = null,
    val protected: Boolean = false,
    val sensitiveCopy: Boolean = protected,
    val monospace: Boolean = false,
    val stateKey: Any = key,
    val expiryHint: WalletExpiryHint? = null,
    val footerContent: (@Composable () -> Unit)? = null,
)

internal fun bentoTileShape(
    topStartLarge: Boolean,
    topEndLarge: Boolean,
    bottomStartLarge: Boolean,
    bottomEndLarge: Boolean,
): RoundedCornerShape = RoundedCornerShape(
    topStart = if (topStartLarge) BentoOuterRadius else BentoInnerRadius,
    topEnd = if (topEndLarge) BentoOuterRadius else BentoInnerRadius,
    bottomStart = if (bottomStartLarge) BentoOuterRadius else BentoInnerRadius,
    bottomEnd = if (bottomEndLarge) BentoOuterRadius else BentoInnerRadius,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletDetailTopBar(
    title: String,
    onNavigateBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp),
            )
        },
        navigationIcon = {
            FilledTonalIconButton(
                onClick = hapticClick(onNavigateBack),
                modifier = Modifier.padding(start = 8.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        scrollBehavior = scrollBehavior,
    )
}

/**
 * Shared responsive scroll container for portrait and wide dual-pane wallet details.
 * Keeps readable line measure on wide panes without cramping narrow screens.
 */
@Composable
internal fun WalletDetailContentColumn(
    paddingValues: PaddingValues,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(paddingValues),
        contentAlignment = Alignment.TopCenter,
    ) {
        val horizontalPadding = if (maxWidth >= 520.dp) 20.dp else 14.dp
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = horizontalPadding, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

/**
 * Top card-face showcase preserving the exact card preview artwork while framing it with
 * subtle depth, press physics, and a compact metadata/customization strip directly beneath.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun WalletHeroCardStage(
    scrollState: ScrollState,
    onNavigateBack: () -> Unit,
    previewData: CardFacePreviewData,
    config: CardFaceConfig?,
    bitmap: Bitmap?,
    enabled: Boolean,
    showCustomizeChip: Boolean,
    onCustomizeClick: () -> Unit,
    typeBadge: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    pull: WalletDetailPull = remember { WalletDetailPull() },
) {
    val colorScheme = MaterialTheme.colorScheme
    val animate = !LocalReduceAnimations.current && LocalExpansionAnimationsEnabled.current
    val cardInteraction = remember { MutableInteractionSource() }
    val cardPressed by cardInteraction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (cardPressed && enabled) 0.985f else 1f,
        animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "walletHeroCardScale",
    )

    Column(
        modifier = modifier.fillMaxWidth().zIndex(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            onClick = onCustomizeClick,
            enabled = enabled,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO)
                .walletDetailDrag(scrollState, onNavigateBack, pull)
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                },
            shape = BankCardShape,
            shadowElevation = 4.dp,
            interactionSource = cardInteraction,
        ) {
            CardFaceArtwork(
                previewData = previewData,
                bitmap = bitmap,
                displayMode = config?.displayMode ?: CardFaceDisplayMode.ALL,
                showBrandIcon = config?.showBrandIcon ?: true,
                modifier = Modifier.fillMaxSize(),
            )
        }

        FlowRow(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            typeBadge()
            if (showCustomizeChip) {
                Surface(
                    onClick = hapticClick(onCustomizeClick),
                    enabled = enabled,
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.card_face_customize),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Expressive Hero Bento cluster surfacing the spotlight credential (card or document number)
 * paired directly with high-priority short metrics (e.g. Expiry + CVV, Issued + Expiry, or Route).
 * Automatically stacks into full-width connected tiles on narrow panes or large font scales.
 */
@Composable
internal fun WalletHeroBentoCluster(
    spotlightField: WalletDetailFieldEntry?,
    pairFields: List<WalletDetailFieldEntry>,
    context: Context,
    modifier: Modifier = Modifier,
) {
    if (spotlightField == null && pairFields.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val canPairSideBySide = pairFields.size == 2 && maxWidth >= 320.dp && density.fontScale <= 1.25f

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(BentoGap),
        ) {
            if (spotlightField != null) {
                val hasBelow = pairFields.isNotEmpty()
                androidx.compose.runtime.key(spotlightField.key, spotlightField.stateKey) {
                    WalletHeroSpotlightTile(
                        field = spotlightField,
                        context = context,
                        shape = bentoTileShape(
                            topStartLarge = true,
                            topEndLarge = true,
                            bottomStartLarge = !hasBelow,
                            bottomEndLarge = !hasBelow,
                        ),
                    )
                }
            }

            if (pairFields.isNotEmpty()) {
                val hasAbove = spotlightField != null
                if (canPairSideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BentoGap),
                        verticalAlignment = Alignment.Top,
                    ) {
                        androidx.compose.runtime.key(pairFields[0].key, pairFields[0].stateKey) {
                            WalletBentoMetricTile(
                                field = pairFields[0],
                                context = context,
                                shape = bentoTileShape(
                                    topStartLarge = !hasAbove,
                                    topEndLarge = false,
                                    bottomStartLarge = true,
                                    bottomEndLarge = false,
                                ),
                                compactPairMode = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        androidx.compose.runtime.key(pairFields[1].key, pairFields[1].stateKey) {
                            WalletBentoMetricTile(
                                field = pairFields[1],
                                context = context,
                                shape = bentoTileShape(
                                    topStartLarge = false,
                                    topEndLarge = !hasAbove,
                                    bottomStartLarge = false,
                                    bottomEndLarge = true,
                                ),
                                compactPairMode = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    pairFields.forEachIndexed { index, field ->
                        val isFirst = !hasAbove && index == 0
                        val isLast = index == pairFields.lastIndex
                        androidx.compose.runtime.key(field.key, field.stateKey) {
                            WalletBentoMetricTile(
                                field = field,
                                context = context,
                                shape = bentoTileShape(
                                    topStartLarge = isFirst,
                                    topEndLarge = isFirst,
                                    bottomStartLarge = isLast,
                                    bottomEndLarge = isLast,
                                ),
                                compactPairMode = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletHeroSpotlightTile(
    field: WalletDetailFieldEntry,
    context: Context,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val menu = rememberPasswordFieldActionMenuState()
    val morePressLocation = rememberTouchPressLocation()
    var visible by remember(field.stateKey, field.value, field.protected) { mutableStateOf(!field.protected) }
    if (field.protected) {
        SecretLifecycleLockGuard(
            active = visible,
            sessionKey = field.stateKey,
            onClear = { visible = false },
        )
    }
    val revealMotion = if (field.protected) {
        rememberSecretRevealMotion(expanded = visible, stateKey = field.stateKey)
    } else {
        null
    }
    val showDescription = stringResource(R.string.show)
    val hideDescription = stringResource(R.string.hide)
    val performCopy: () -> Unit = { performFieldCopy(context, field) }
    val onToggleVisibility: (() -> Unit)? = if (field.protected) {
        { visible = !visible }
    } else {
        null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colorScheme.surfaceContainerHigh,
    ) {
        // Popup emits an anchor Layout node. Keep it inside the tile so the outer
        // spaced Column / weighted Row still receives exactly one child per tile.
        PasswordFieldActionMenuHost(
            state = menu,
            label = field.label,
            value = field.copyValue,
            displayValue = if (field.protected && !visible) FIXED_SINGLE_LINE_MASK else field.value,
            context = context,
            includeVisibilityToggle = field.protected,
            isVisible = visible,
            onToggleVisibility = onToggleVisibility,
            onCopy = performCopy,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .walletDetailFieldEntrance()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            val actionCount = if (field.protected) 3 else 2
            val separateActions = maxWidth < (if (actionCount >= 3) 290.dp else 250.dp) ||
                LocalDensity.current.fontScale > 1.25f

            val actions: @Composable () -> Unit = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (field.protected && onToggleVisibility != null) {
                        TonalCircleActionButton(
                            icon = if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            contentDescription = if (visible) hideDescription else showDescription,
                            containerColor = if (visible) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
                            contentColor = if (visible) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            size = 38.dp,
                            onClick = hapticClick(onToggleVisibility),
                        )
                    }
                    TonalCircleActionButton(
                        icon = MonicaIcons.Action.copy,
                        contentDescription = stringResource(R.string.copy),
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        size = 38.dp,
                        onClick = hapticClick(performCopy),
                    )
                    TonalCircleActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.field_action_more),
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurfaceVariant,
                        size = 38.dp,
                        modifier = Modifier.observeWindowTouchPoint(morePressLocation),
                        onClick = { menu.openAt(morePressLocation.resolveAnchor()) },
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (field.icon != null) {
                            Icon(
                                imageVector = field.icon,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = field.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!separateActions) {
                        actions()
                    }
                }

                val valueTriggerModifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .touchFieldMenuTrigger(
                        label = field.label,
                        onOpen = { anchor -> menu.openAt(anchor) },
                    )
                    .padding(vertical = 2.dp)

                val valueStyle = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (field.monospace) FontFamily.Monospace else FontFamily.Default,
                    letterSpacing = if (field.monospace) 0.6.sp else 0.sp,
                    textDirection = if (field.monospace) TextDirection.Ltr else TextDirection.Content,
                )

                if (field.protected && revealMotion != null) {
                    Box(modifier = valueTriggerModifier) {
                        ExpandableSecretSlot(
                            revealed = visible,
                            motion = revealMotion,
                            stateKey = field.stateKey,
                            collapsedContent = {
                                SingleLineSecretMaskText(
                                    color = colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            },
                            expandedContent = {
                                Text(
                                    text = field.value,
                                    style = valueStyle,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                } else {
                    Text(
                        text = field.value,
                        modifier = valueTriggerModifier,
                        style = valueStyle,
                        color = colorScheme.onSurface,
                        maxLines = Int.MAX_VALUE,
                    )
                }

                if (separateActions) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        actions()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletBentoMetricTile(
    field: WalletDetailFieldEntry,
    context: Context,
    shape: Shape,
    compactPairMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val menu = rememberPasswordFieldActionMenuState()
    val morePressLocation = rememberTouchPressLocation()
    var visible by remember(field.stateKey, field.value, field.protected) { mutableStateOf(!field.protected) }
    if (field.protected) {
        SecretLifecycleLockGuard(
            active = visible,
            sessionKey = field.stateKey,
            onClear = { visible = false },
        )
    }
    val revealMotion = if (field.protected) {
        rememberSecretRevealMotion(expanded = visible, stateKey = field.stateKey)
    } else {
        null
    }
    val showDescription = stringResource(R.string.show)
    val hideDescription = stringResource(R.string.hide)
    val performCopy: () -> Unit = { performFieldCopy(context, field) }
    val onToggleVisibility: (() -> Unit)? = if (field.protected) {
        { visible = !visible }
    } else {
        null
    }

    val containerColor = when (field.expiryHint?.status) {
        WalletExpiryStatus.EXPIRED -> colorScheme.errorContainer.copy(alpha = 0.40f)
        WalletExpiryStatus.DUE_TODAY -> colorScheme.errorContainer.copy(alpha = 0.36f)
        WalletExpiryStatus.DUE_SOON -> colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else -> colorScheme.surfaceContainerHigh
    }
    val headerIconTint = when (field.expiryHint?.status) {
        WalletExpiryStatus.EXPIRED,
        WalletExpiryStatus.DUE_TODAY -> colorScheme.error
        WalletExpiryStatus.DUE_SOON -> colorScheme.tertiary
        else -> colorScheme.primary
    }

    val valueTriggerModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .touchFieldMenuTrigger(
            label = field.label,
            onOpen = { anchor -> menu.openAt(anchor) },
        )
        .padding(vertical = 2.dp)

    val valueStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = if (field.monospace) FontFamily.Monospace else FontFamily.Default,
        textDirection = if (field.monospace) TextDirection.Ltr else TextDirection.Content,
    )

    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
    ) {
        // Popup emits an anchor Layout node. Keep it inside the tile so the outer
        // spaced Column / weighted Row still receives exactly one child per tile.
        PasswordFieldActionMenuHost(
            state = menu,
            label = field.label,
            value = field.copyValue,
            displayValue = if (field.protected && !visible) FIXED_SINGLE_LINE_MASK else field.value,
            context = context,
            includeVisibilityToggle = field.protected,
            isVisible = visible,
            onToggleVisibility = onToggleVisibility,
            onCopy = performCopy,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compactPairMode) Modifier.heightIn(min = 122.dp) else Modifier)
                .walletDetailFieldEntrance()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = if (compactPairMode) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (field.icon != null) {
                            Icon(
                                imageVector = field.icon,
                                contentDescription = null,
                                tint = headerIconTint,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = field.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = if (compactPairMode) 1 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!field.protected && field.expiryHint != null && compactPairMode) {
                        TonalCircleActionButton(
                            icon = MonicaIcons.Action.copy,
                            contentDescription = stringResource(R.string.copy),
                            containerColor = colorScheme.surface.copy(alpha = 0.55f),
                            contentColor = colorScheme.onSurfaceVariant,
                            size = 30.dp,
                            iconSize = 15.dp,
                            onClick = hapticClick(performCopy),
                        )
                    }
                }

                if (field.protected && revealMotion != null) {
                    Box(modifier = valueTriggerModifier) {
                        ExpandableSecretSlot(
                            revealed = visible,
                            motion = revealMotion,
                            stateKey = field.stateKey,
                            collapsedContent = {
                                SingleLineSecretMaskText(
                                    color = colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            },
                            expandedContent = {
                                Text(
                                    text = field.value,
                                    style = valueStyle,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                        )
                    }
                } else {
                    Text(
                        text = field.value,
                        modifier = valueTriggerModifier,
                        style = valueStyle,
                        color = colorScheme.onSurface,
                        maxLines = Int.MAX_VALUE,
                    )
                }
            }

            if (field.expiryHint != null) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    WalletExpiryBadge(hint = field.expiryHint)
                    if (!compactPairMode) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TonalCircleActionButton(
                                icon = MonicaIcons.Action.copy,
                                contentDescription = stringResource(R.string.copy),
                                containerColor = colorScheme.surface.copy(alpha = 0.65f),
                                contentColor = colorScheme.onSurfaceVariant,
                                size = 34.dp,
                                iconSize = 17.dp,
                                onClick = hapticClick(performCopy),
                            )
                            TonalCircleActionButton(
                                icon = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.field_action_more),
                                containerColor = colorScheme.surface.copy(alpha = 0.65f),
                                contentColor = colorScheme.onSurfaceVariant,
                                size = 34.dp,
                                iconSize = 17.dp,
                                modifier = Modifier.observeWindowTouchPoint(morePressLocation),
                                onClick = { menu.openAt(morePressLocation.resolveAnchor()) },
                            )
                        }
                    }
                }
            } else if (field.footerContent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                ) {
                    field.footerContent.invoke()
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (field.protected && onToggleVisibility != null) {
                        TonalCircleActionButton(
                            icon = if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            contentDescription = if (visible) hideDescription else showDescription,
                            containerColor = if (visible) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
                            contentColor = if (visible) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            size = 34.dp,
                            iconSize = 17.dp,
                            onClick = hapticClick(onToggleVisibility),
                        )
                    }
                    TonalCircleActionButton(
                        icon = MonicaIcons.Action.copy,
                        contentDescription = stringResource(R.string.copy),
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurfaceVariant,
                        size = 34.dp,
                        iconSize = 17.dp,
                        onClick = hapticClick(performCopy),
                    )
                    TonalCircleActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.field_action_more),
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurfaceVariant,
                        size = 34.dp,
                        iconSize = 17.dp,
                        modifier = Modifier.observeWindowTouchPoint(morePressLocation),
                        onClick = { menu.openAt(morePressLocation.resolveAnchor()) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TonalCircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Material 3 Expressive connected reading section with clean outside-the-surface header hierarchy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WalletDetailSection(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .semantics { heading() },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (badge != null) {
                badge()
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

@Composable
internal fun WalletDetailGroupItem(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = entryGroupShape(index, count),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

/**
 * Expressive pill chip for Bank Card type or Document/Pass template type.
 */
@Composable
internal fun WalletDetailTypeBadge(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Compact semantic expiry status pill using pure Material 3 tokens and official Material icons.
 */
@Composable
internal fun WalletExpiryBadge(
    hint: WalletExpiryHint,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor: Color
    val contentColor: Color
    val icon: ImageVector

    when (hint.status) {
        WalletExpiryStatus.VALID -> {
            containerColor = colorScheme.secondaryContainer
            contentColor = colorScheme.onSecondaryContainer
            icon = Icons.Default.EventAvailable
        }
        WalletExpiryStatus.DUE_SOON -> {
            containerColor = colorScheme.tertiaryContainer
            contentColor = colorScheme.onTertiaryContainer
            icon = Icons.Default.Schedule
        }
        WalletExpiryStatus.DUE_TODAY -> {
            containerColor = colorScheme.errorContainer
            contentColor = colorScheme.onErrorContainer
            icon = Icons.Default.NotificationImportant
        }
        WalletExpiryStatus.EXPIRED -> {
            containerColor = colorScheme.error
            contentColor = colorScheme.onError
            icon = Icons.Default.EventBusy
        }
    }

    Surface(
        modifier = modifier.testTag("wallet_expiry_badge"),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = hint.text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Renders a list of [WalletDetailFieldEntry] items inside a connected M3E [WalletDetailSection].
 */
@Composable
internal fun WalletDetailFieldGroupSection(
    title: String,
    fields: List<WalletDetailFieldEntry>,
    context: Context,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: (@Composable () -> Unit)? = null,
) {
    if (fields.isEmpty()) return
    WalletDetailSection(
        title = title,
        modifier = modifier,
        icon = icon,
        badge = badge,
    ) {
        fields.forEachIndexed { index, field ->
            androidx.compose.runtime.key(field.key, field.stateKey) {
                WalletDetailGroupItem(index = index, count = fields.size) {
                    val resolvedFooter: (@Composable () -> Unit)? = field.footerContent
                        ?: field.expiryHint?.let { hint -> { WalletExpiryBadge(hint = hint) } }
                    if (field.protected) {
                        WalletDetailProtectedFieldRow(
                            label = field.label,
                            value = field.value,
                            copyValue = field.copyValue,
                            context = context,
                            icon = field.icon,
                            sensitiveCopy = field.sensitiveCopy,
                            stateKey = field.stateKey,
                            footerContent = resolvedFooter,
                        )
                    } else {
                        WalletDetailFieldRow(
                            label = field.label,
                            value = field.value,
                            copyValue = field.copyValue,
                            context = context,
                            icon = field.icon,
                            protected = false,
                            visible = true,
                            onToggleVisibility = null,
                            sensitiveCopy = field.sensitiveCopy,
                            monospace = field.monospace,
                            stateKey = field.stateKey,
                            footerContent = resolvedFooter,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WalletDetailProtectedFieldRow(
    label: String,
    value: String,
    copyValue: String = value,
    context: Context,
    icon: ImageVector? = null,
    sensitiveCopy: Boolean = true,
    stateKey: Any = label,
    footerContent: (@Composable () -> Unit)? = null,
) {
    var visible by remember(stateKey, value) { mutableStateOf(false) }
    SecretLifecycleLockGuard(
        active = visible,
        sessionKey = stateKey,
        onClear = { visible = false },
    )
    WalletDetailFieldRow(
        label = label,
        value = value,
        copyValue = copyValue,
        context = context,
        icon = icon,
        protected = true,
        visible = visible,
        onToggleVisibility = { visible = !visible },
        sensitiveCopy = sensitiveCopy,
        monospace = true,
        stateKey = stateKey,
        footerContent = footerContent,
    )
}

/**
 * Compact horizontal Material 3 Expressive detail row:
 * - Anchors each row with a subtle 36dp rounded-square icon badge (when provided),
 *   stacked label + readable value in the center, and vertically centered trailing actions.
 * - Adapts action placement below the value on narrow panes or large font scales so text
 *   and buttons never squeeze one another.
 * - Preserves tap-on-value touch menu (copy, large display, QR/barcode, share, reveal toggle).
 * - Uses single-layer ExpandableSecretSlot for protected fields (never nested with animateContentSize).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WalletDetailFieldRow(
    label: String,
    value: String,
    copyValue: String = value,
    context: Context,
    icon: ImageVector? = null,
    protected: Boolean = false,
    visible: Boolean = true,
    onToggleVisibility: (() -> Unit)? = null,
    sensitiveCopy: Boolean = protected,
    monospace: Boolean = false,
    stateKey: Any = label,
    footerContent: (@Composable () -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val menu = rememberPasswordFieldActionMenuState()
    val revealMotion = if (protected) {
        rememberSecretRevealMotion(expanded = visible, stateKey = stateKey)
    } else {
        null
    }
    val showDescription = stringResource(R.string.show)
    val hideDescription = stringResource(R.string.hide)
    val performCopy: () -> Unit = {
        if (sensitiveCopy) {
            ClipboardUtils.copyToClipboard(
                context = context,
                text = copyValue,
                label = label,
                sensitive = true,
            )
            Toast.makeText(context, context.getString(R.string.copied, label), Toast.LENGTH_SHORT).show()
        } else {
            copyPasswordDetailFieldValue(context, label, copyValue)
        }
    }

    val containerModifier = if (protected) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.fillMaxWidth().animateMonicaContentSize()
    }

    BoxWithConstraints(modifier = containerModifier) {
        val actionCount = if (protected && onToggleVisibility != null) 3 else 2
        val inlineMinWidth = if (actionCount >= 3) 320.dp else 276.dp
        val separateActions = maxWidth < inlineMinWidth || LocalDensity.current.fontScale > 1.25f

        val actions: @Composable () -> Unit = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (protected && onToggleVisibility != null) {
                    IconButton(
                        onClick = hapticClick(onToggleVisibility),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = if (visible) MonicaIcons.Security.visibilityOff else MonicaIcons.Security.visibility,
                            contentDescription = if (visible) hideDescription else showDescription,
                            modifier = Modifier.size(20.dp),
                            tint = if (visible) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = hapticClick(performCopy),
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = MonicaIcons.Action.copy,
                        contentDescription = stringResource(R.string.copy),
                        modifier = Modifier.size(19.dp),
                        tint = colorScheme.onSurfaceVariant,
                    )
                }
                PasswordFieldActionMenuButton(
                    state = menu,
                    label = label,
                    value = copyValue,
                    displayValue = if (protected && !visible) FIXED_SINGLE_LINE_MASK else value,
                    context = context,
                    includeVisibilityToggle = protected,
                    isVisible = visible,
                    onToggleVisibility = onToggleVisibility,
                    onCopy = performCopy,
                    modifier = Modifier.size(44.dp),
                )
            }
        }

        val valueTriggerModifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .touchFieldMenuTrigger(
                label = label,
                onOpen = { anchor -> menu.openAt(anchor) },
            )
            .padding(vertical = 2.dp)

        val valueTextStyle = if (monospace) {
            MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                textDirection = TextDirection.Ltr,
            )
        } else {
            MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().walletDetailFieldEntrance(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    if (protected && revealMotion != null) {
                        Box(modifier = valueTriggerModifier) {
                            ExpandableSecretSlot(
                                revealed = visible,
                                motion = revealMotion,
                                stateKey = stateKey,
                                collapsedContent = {
                                    SingleLineSecretMaskText(
                                        color = colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    )
                                },
                                expandedContent = {
                                    Text(
                                        text = value,
                                        style = valueTextStyle,
                                        color = colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                },
                            )
                        }
                    } else {
                        Text(
                            text = value,
                            modifier = valueTriggerModifier,
                            style = valueTextStyle,
                            color = colorScheme.onSurface,
                            maxLines = Int.MAX_VALUE,
                        )
                    }
                    if (footerContent != null) {
                        Box(modifier = Modifier.padding(top = 4.dp)) {
                            footerContent()
                        }
                    }
                }

                if (!separateActions) {
                    actions()
                }
            }

            if (separateActions) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    actions()
                }
            }
        }
    }
}

private fun performFieldCopy(context: Context, field: WalletDetailFieldEntry) {
    if (field.sensitiveCopy) {
        ClipboardUtils.copyToClipboard(
            context = context,
            text = field.copyValue,
            label = field.label,
            sensitive = true,
        )
        Toast.makeText(context, context.getString(R.string.copied, field.label), Toast.LENGTH_SHORT).show()
    } else {
        copyPasswordDetailFieldValue(context, field.label, field.copyValue)
    }
}

@Composable
internal fun WalletDetailNotesSection(
    notes: String,
    context: Context,
    modifier: Modifier = Modifier,
) {
    if (notes.isBlank()) return
    val notesTitle = stringResource(R.string.notes)
    val menu = rememberPasswordFieldActionMenuState()
    val performCopy: () -> Unit = { copyPasswordDetailFieldValue(context, notesTitle, notes) }

    WalletDetailSection(
        title = notesTitle,
        modifier = modifier,
        icon = Icons.Default.Notes,
    ) {
        WalletDetailGroupItem(index = 0, count = 1) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val separateActions = maxWidth < 290.dp || LocalDensity.current.fontScale > 1.25f
                val actions: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = hapticClick(performCopy),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = MonicaIcons.Action.copy,
                                contentDescription = stringResource(R.string.copy),
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PasswordFieldActionMenuButton(
                            state = menu,
                            label = notesTitle,
                            value = notes,
                            displayValue = notes,
                            context = context,
                            onCopy = performCopy,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }

                if (separateActions) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            actions()
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 6.dp),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = notes,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        actions()
                    }
                }
            }
        }
    }
}

internal data class WalletDetailPhotoItem(
    val bitmap: Bitmap,
    val label: String,
    val contentDescription: String,
    val onClick: () -> Unit,
)

@Composable
internal fun WalletDetailPhotoSection(
    title: String,
    photos: List<WalletDetailPhotoItem>,
    modifier: Modifier = Modifier,
) {
    if (photos.isEmpty()) return
    WalletDetailSection(
        title = title,
        modifier = modifier,
        icon = Icons.Default.PhotoLibrary,
    ) {
        WalletDetailGroupItem(index = 0, count = 1) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = photos.size > 1 && maxWidth >= 340.dp && LocalDensity.current.fontScale <= 1.35f
                if (sideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        photos.forEach { photo ->
                            WalletDetailPhotoTile(
                                photo = photo,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.6f),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        photos.forEach { photo ->
                            WalletDetailPhotoTile(
                                photo = photo,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .aspectRatio(1.6f),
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
private fun WalletDetailPhotoTile(
    photo: WalletDetailPhotoItem,
    modifier: Modifier = Modifier,
) {
    val animate = !LocalReduceAnimations.current && LocalExpansionAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 12.dp else 18.dp,
        animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "walletPhotoCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = if (animate) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "walletPhotoScale",
    )

    Surface(
        onClick = photo.onClick,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        interactionSource = interactionSource,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                bitmap = photo.bitmap.asImageBitmap(),
                contentDescription = photo.contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = CircleShape,
            ) {
                Text(
                    text = photo.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = CircleShape,
            ) {
                Box(
                    modifier = Modifier.padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WalletDetailDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Surface(
                shape = MaterialShapes.Cookie7Sided.toShape(),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Box(
                    modifier = Modifier.size(54.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            FilledTonalButton(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
