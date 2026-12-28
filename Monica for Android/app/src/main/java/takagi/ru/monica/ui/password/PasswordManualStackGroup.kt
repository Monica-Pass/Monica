package takagi.ru.monica.ui.password

import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.cardwallet.CardBrandIcon
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.hapticClick

@Composable
internal fun PasswordManualStackGroup(
    groupKey: String,
    onReorder: (List<String>) -> Unit,
    cards: List<PasswordPageCardItemUi>,
    isSelectionMode: Boolean,
    selectedItemKeys: Set<String>,
    onCardClick: (PasswordPageCardItemUi) -> Unit,
    onToggleCardSelection: (PasswordPageCardItemUi) -> Unit,
    onToggleGroupSelection: (List<PasswordPageCardItemUi>) -> Unit,
    onRequestDelete: (List<PasswordPageCardItemUi>) -> Unit,
    onToggleFavorite: (PasswordPageCardItemUi) -> Unit,
    iconCardsEnabled: Boolean,
    unmatchedIconHandlingStrategy: takagi.ru.monica.data.UnmatchedIconHandlingStrategy,
    passwordCardDisplayMode: takagi.ru.monica.data.PasswordCardDisplayMode,
    passwordCardDisplayFields: List<takagi.ru.monica.data.PasswordCardDisplayField>,
    showAuthenticator: Boolean,
    hideOtherContentWhenAuthenticator: Boolean,
    totpTimeOffsetSeconds: Int,
    smoothAuthenticatorProgress: Boolean,
    decryptAuthenticatorKey: ((String) -> String)? = null
) {
    if (cards.isEmpty()) return

    var expanded by rememberSaveable(groupKey) { mutableStateOf(false) }
    val leadCard = cards.first()
    val expand = hapticClick { expanded = true }

    val content: @Composable (Boolean) -> Unit = { open ->
        if (!open) {
            Box(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                // Match automatic stacks: fixed depth with the front card's actual height.
                for (index in 2 downTo 1) {
                    Card(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                scaleX = 1f - index * 0.02f
                                translationY = (index * 2).dp.toPx()
                                alpha = 0.7f - index * 0.2f
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                        shape = RoundedCornerShape(14.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = (index * 1.5).dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {}
                }
                PasswordListSingleCardItem(
                    entry = leadCard.entry,
                    onClick = {
                        if (isSelectionMode) {
                            onToggleGroupSelection(cards)
                        } else {
                            expand()
                        }
                    },
                    onLongClick = { onToggleGroupSelection(cards) },
                    onSwipeLeft = { onRequestDelete(cards) },
                    onSwipeRight = { onToggleGroupSelection(cards) },
                    isSwiped = false,
                    isSelectionMode = isSelectionMode,
                    isSelected = cards.all { it.key in selectedItemKeys },
                    onToggleFavorite = if (leadCard.supportsFavorite) {
                        { onToggleFavorite(leadCard) }
                    } else {
                        null
                    },
                    unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
                    passwordCardDisplayMode = passwordCardDisplayMode,
                    passwordCardDisplayFields = passwordCardDisplayFields,
                    showAuthenticator = showAuthenticator,
                    hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
                    totpTimeOffsetSeconds = totpTimeOffsetSeconds,
                    smoothAuthenticatorProgress = smoothAuthenticatorProgress,
                    decryptAuthenticatorKey = decryptAuthenticatorKey,
                    iconCardsEnabled = iconCardsEnabled,
                    enableSharedBounds = false,
                    leadingIconOverride = leadCard.bankCardBrand?.let { brand ->
                        {
                            CardBrandIcon(
                                brand = brand,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(width = 52.dp, height = 34.dp)
                            )
                        }
                    },
                    badge = leadCard.badgeText?.let { text ->
                        PasswordListCardBadge(
                            text = text,
                            color = leadCard.badgeColor ?: MaterialTheme.colorScheme.primary
                        )
                    }
                )
            }
        } else {
            val byKey = remember(cards) { cards.associateBy { it.key } }
            androidx.compose.foundation.layout.Column {
                IconButton(
                    onClick = hapticClick { expanded = false },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(
                        Icons.Default.ExpandLess,
                        stringResource(R.string.collapse),
                    )
                }
                PasswordStackRows(
                    keys = byKey.keys.toList(),
                    choosing = isSelectionMode,
                    spacing = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                    onOrder = onReorder,
                ) { id, handle ->
                    val card = byKey[id] ?: return@PasswordStackRows
                    PasswordListSingleCardItem(
                        entry = card.entry,
                        rowModifier = handle,
                        onClick = {
                            if (isSelectionMode) {
                                onToggleCardSelection(card)
                            } else {
                                onCardClick(card)
                            }
                        },
                        onLongClick = if (isSelectionMode) null else ({ onToggleCardSelection(card) }),
                        onSwipeLeft = { onRequestDelete(listOf(card)) },
                        onSwipeRight = { onToggleCardSelection(card) },
                        isSwiped = false,
                        isSelectionMode = isSelectionMode,
                        isSelected = card.key in selectedItemKeys,
                        onToggleFavorite = if (card.supportsFavorite) {
                            { onToggleFavorite(card) }
                        } else {
                            null
                        },
                        unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
                        passwordCardDisplayMode = passwordCardDisplayMode,
                        passwordCardDisplayFields = passwordCardDisplayFields,
                        showAuthenticator = showAuthenticator,
                        hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
                        totpTimeOffsetSeconds = totpTimeOffsetSeconds,
                        smoothAuthenticatorProgress = smoothAuthenticatorProgress,
                        decryptAuthenticatorKey = decryptAuthenticatorKey,
                        iconCardsEnabled = iconCardsEnabled,
                        enableSharedBounds = false,
                        leadingIconOverride = card.bankCardBrand?.let { brand ->
                            {
                                CardBrandIcon(
                                    brand = brand,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(width = 52.dp, height = 34.dp)
                                )
                            }
                        },
                        badge = card.badgeText?.let { text ->
                            PasswordListCardBadge(
                                text = text,
                                color = card.badgeColor ?: MaterialTheme.colorScheme.primary
                            )
                        }
                    )
                }
            }
        }
    }
    if (!LocalExpansionAnimationsEnabled.current) {
        content(expanded)
    } else {
        val reveal = updateTransition(expanded, label = "manual password stack")
        HighRefreshDuringMotion(
            active = reveal.currentState != reveal.targetState || reveal.isRunning,
            enabled = LocalExpansionAnimationsEnabled.current,
        )
        reveal.PasswordStackContent { open -> content(open) }
    }
}
