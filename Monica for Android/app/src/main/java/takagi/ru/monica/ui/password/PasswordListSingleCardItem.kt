package takagi.ru.monica.ui.password

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.UnmatchedIconHandlingStrategy
import takagi.ru.monica.ui.gestures.SwipeActions

internal data class PasswordListCardBadge(
    val text: String,
    val color: Color
)

@Composable
internal fun PasswordListSingleCardItem(
    entry: PasswordEntry,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    isSwiped: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleFavorite: (() -> Unit)?,
    unmatchedIconHandlingStrategy: UnmatchedIconHandlingStrategy,
    passwordCardDisplayMode: takagi.ru.monica.data.PasswordCardDisplayMode,
    passwordCardDisplayFields: List<PasswordCardDisplayField>,
    showAuthenticator: Boolean,
    hideOtherContentWhenAuthenticator: Boolean,
    totpTimeOffsetSeconds: Int,
    smoothAuthenticatorProgress: Boolean,
    iconCardsEnabled: Boolean,
    enableSharedBounds: Boolean,
    decryptAuthenticatorKey: ((String) -> String)? = null,
    leadingIconOverride: (@Composable () -> Unit)? = null,
    badge: PasswordListCardBadge? = null,
    rowModifier: Modifier = Modifier,
    reorderHandle: Modifier? = null,
) {
    SwipeActions(
        onSwipeLeft = onSwipeLeft,
        onSwipeRight = onSwipeRight,
        isSwiped = isSwiped,
        enabled = onLongClick != null
    ) {
        PasswordEntryCard(
            entry = entry,
            rowModifier = rowModifier,
            onClick = onClick,
            onLongClick = onLongClick,
            onToggleFavorite = onToggleFavorite,
            reorderHandle = reorderHandle,
            supportingBadge = null,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            isInExpandedGroup = false,
            isSingleCard = true,
            iconCardsEnabled = iconCardsEnabled,
            unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
            passwordCardDisplayMode = passwordCardDisplayMode,
            passwordCardDisplayFields = passwordCardDisplayFields,
            showAuthenticator = showAuthenticator,
            hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
            totpTimeOffsetSeconds = totpTimeOffsetSeconds,
            smoothAuthenticatorProgress = smoothAuthenticatorProgress,
            decryptAuthenticatorKey = decryptAuthenticatorKey,
            leadingIconOverride = leadingIconOverride,
            enableSharedBounds = enableSharedBounds,
            hasPasskey = if (badge?.text == "passkey") true else null,
            hasOtp = if (badge?.text == "2FA") true else null,
        )
    }
}
