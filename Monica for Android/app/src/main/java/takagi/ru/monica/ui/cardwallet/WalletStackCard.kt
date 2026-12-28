package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.EnterExitState
import takagi.ru.monica.ui.LocalAnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.ui.components.BankCardShape
import takagi.ru.monica.ui.haptic.hapticClick

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WalletStackCard(
    entry: WalletStackListEntry.Stack,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onManage: (() -> Unit)?,
    onCoverBounds: (Rect) -> Unit,
    coverVisible: Boolean = true,
    controlsVisible: Boolean = coverVisible,
    modifier: Modifier = Modifier,
    showBackplates: Boolean = true,
    selectedCount: Int? = null,
    onExpand: (() -> Unit)? = null,
    cardFace: (@Composable (WalletListItem, Modifier) -> Unit)? = null,
) {
    val navigation = LocalAnimatedVisibilityScope.current?.transition
    // Keep controls at their list size; reveal them after the moving card has returned.
    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(120),
        label = "wallet_stack_controls_alpha"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (selectedCount == null) Modifier.testTag("wallet_stack_${entry.stack.id}") else Modifier)
            .then(if (selectedCount == null) Modifier.combinedClickable(
                onClick = hapticClick(onClick), onLongClick = onLongClick, role = Role.Button
            ) else Modifier)
    ) {
        Box(Modifier.fillMaxWidth().padding(bottom = if (showBackplates) 14.dp else 0.dp)) {
            Box(
                Modifier.fillMaxWidth()
                    .aspectRatio(CardFaceImageProcessor.CARD_ASPECT_RATIO)
                    .testTag("wallet_stack_cover")
                    // Keep the full card rectangle even when the list clips an edge.
                    .onGloballyPositioned { coordinates ->
                        // Read the transition at measurement time: window coordinates include
                        // navigation scale/translation, while size is the untransformed size.
                        // Never replace the settled collapse target with that mixed rectangle.
                        if (navigation == null || (!navigation.isRunning &&
                                navigation.currentState == EnterExitState.Visible &&
                                navigation.targetState == EnterExitState.Visible)) {
                            onCoverBounds(Rect(coordinates.positionInWindow(), coordinates.size.toSize()))
                        }
                    }
                    .graphicsLayer { alpha = if (coverVisible) 1f else 0f }
            ) {
                if (showBackplates) WalletStackBackplates((entry.cards.size - 1).coerceAtMost(3), Modifier.fillMaxSize())
                val density = LocalDensity.current
                val controlsWidth = remember(density) {
                    mutableIntStateOf(with(density) { (if (selectedCount == null) 112.dp else 184.dp).roundToPx() })
                }
                if (cardFace != null) cardFace(entry.cover, Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize()) {
                    WalletStackFace(
                        entry.cover, Modifier.fillMaxSize(),
                        reservedTopEndWidth = with(density) { controlsWidth.intValue.toDp() }
                    )
                }
                WalletStackActionGroup(
                    stackId = entry.stack.id,
                    cardCount = entry.cards.size,
                    selectedCount = selectedCount,
                    onManage = onManage,
                    onExpand = onExpand,
                    enabled = controlsVisible,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .onSizeChanged { controlsWidth.intValue = it.width }
                        .graphicsLayer { alpha = controlsAlpha }
                )
            }
        }
    }
}

/** Decorative surfaces only: a closed stack never loads the other members' artwork. */
@Composable
internal fun WalletStackBackplates(layerCount: Int, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.surfaceContainerHighest
    val edge = MaterialTheme.colorScheme.outlineVariant
    Box(modifier) {
        for (layer in layerCount.coerceIn(0, 3) downTo 1) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1f - layer * 0.035f
                        translationY = (layer * 4).dp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(BankCardShape)
                    .background(androidx.compose.ui.graphics.lerp(color, edge, layer * 0.14f))
            )
        }
    }
}

@Composable
internal fun WalletStackFace(
    card: WalletListItem,
    modifier: Modifier = Modifier,
    folded: () -> Float = { 0f },
    bottom: () -> Float = { 0f },
    reservedTopEndWidth: Dp = 0.dp,
) {
    val config = when (card.type) {
        WalletListItemType.BANK_CARD -> card.bankCardData?.cardFace
        WalletListItemType.DOCUMENT -> card.documentData?.cardFace
        WalletListItemType.BILLING_ADDRESS -> card.billingAddressData?.cardFace
    }
    val preview = when (card.type) {
        WalletListItemType.BANK_CARD -> card.bankCardData?.let { bankCardFacePreviewData(card.item.title, it) }
        WalletListItemType.DOCUMENT -> card.documentData?.let { documentCardFacePreviewData(card.item.title, it) }
        WalletListItemType.BILLING_ADDRESS -> card.billingAddressData?.let { billingAddressCardFacePreviewData(card.item.title, it) }
    } ?: CardFacePreviewData(title = card.item.title)
    val bitmap = config?.let { rememberCardFaceBitmap(card.item, it.imageAttachmentName, maxDimension = 640) }
    CardFaceArtwork(
        previewData = preview,
        bitmap = bitmap,
        displayMode = config?.displayMode ?: CardFaceDisplayMode.ALL,
        showBrandIcon = config?.showBrandIcon ?: true,
        modifier = modifier.shadow(2.dp, BankCardShape),
        reservedTopEndWidth = reservedTopEndWidth,
        folded = folded,
        bottom = bottom,
    )
}
