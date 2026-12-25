package takagi.ru.monica.ui.password

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.icons.EmojiIconText
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.UnmatchedIconHandlingStrategy
import takagi.ru.monica.bitwarden.sync.SyncStatus
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.PasskeyBindingCodec
import takagi.ru.monica.data.primaryLinkedAppPackageName
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.components.SyncStatusIcon
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.icons.UnmatchedIconFallback
import takagi.ru.monica.ui.icons.shouldShowFallbackSlot

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class
)
@Composable
fun PasswordEntryCard(
    entry: PasswordEntry,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = {},
    onToggleFavorite: (() -> Unit)? = null,
    reorderHandle: Modifier? = null,
    supportingBadge: (@Composable () -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isInExpandedGroup: Boolean = false,
    isSingleCard: Boolean = false,
    iconCardsEnabled: Boolean = false,
    unmatchedIconHandlingStrategy: UnmatchedIconHandlingStrategy = UnmatchedIconHandlingStrategy.DEFAULT_ICON,
    passwordCardDisplayMode: takagi.ru.monica.data.PasswordCardDisplayMode = takagi.ru.monica.data.PasswordCardDisplayMode.SHOW_ALL,
    passwordCardDisplayFields: List<PasswordCardDisplayField> = PasswordCardDisplayField.DEFAULT_ORDER,
    showAuthenticator: Boolean = false,
    hideOtherContentWhenAuthenticator: Boolean = false,
    totpTimeOffsetSeconds: Int = 0,
    smoothAuthenticatorProgress: Boolean = true,
    decryptAuthenticatorKey: ((String) -> String)? = null,
    leadingIconOverride: (@Composable () -> Unit)? = null,
    enableSharedBounds: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape? = null,
    rowModifier: Modifier = Modifier,
    checked: Boolean = isSelected,
    hasPasskey: Boolean? = null,
    hasOtp: Boolean? = null,
) {
    val cs = MaterialTheme.colorScheme
    val displayTitle = entry.title.ifBlank { stringResource(R.string.untitled) }
    val sharedTransitionScope = takagi.ru.monica.ui.LocalSharedTransitionScope.current
    val animatedVisibilityScope = takagi.ru.monica.ui.LocalAnimatedVisibilityScope.current
    val reduceAnimations = takagi.ru.monica.ui.LocalReduceAnimations.current
    val motionOn = LocalApprovalMotionEnabled.current && !reduceAnimations
    val motion = LocalApprovalMotion.current
    val largeText = LocalDensity.current.fontScale >= 1.35f
    var sharedModifier: Modifier = Modifier
    val cardShape = shape ?: if (isSingleCard) RoundedCornerShape(14.dp) else RoundedCornerShape(12.dp)
    if (enableSharedBounds && !reduceAnimations && sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            sharedModifier = Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "password_card_${entry.id}"),
                animatedVisibilityScope = animatedVisibilityScope,
                resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds
            )
        }
    }

    val authenticatorState = if (showAuthenticator) {
        rememberPasswordAuthenticatorDisplayState(
            authenticatorKey = entry.authenticatorKey,
            fallbackIssuer = entry.website.ifBlank { entry.title },
            fallbackAccountName = entry.username.ifBlank { entry.title },
            timeOffsetSeconds = totpTimeOffsetSeconds,
            smoothProgress = smoothAuthenticatorProgress,
            decryptAuthenticatorKey = decryptAuthenticatorKey
        )
    } else {
        null
    }
    val shouldHideDisplayLines = hideOtherContentWhenAuthenticator && authenticatorState != null
    val rawTags = if (!shouldHideDisplayLines &&
        passwordCardDisplayMode != takagi.ru.monica.data.PasswordCardDisplayMode.TITLE_ONLY
    ) {
        if (entry.keepassDatabaseId == null) {
            LocalPasswordTags.current[entry.id].orEmpty()
        } else if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
            LocalKeePassTags.current[entry.id].orEmpty()
        } else {
            rememberKeePassTags(entry.keepassDatabaseId, entry.id, entry.keepassEntryUuid)
        }
    } else {
        emptyList()
    }
    val cleanTags = remember(rawTags) { rawTags.map { it.trim() }.filter { it.isNotEmpty() } }
    var tagsExpanded by remember(entry.id, cleanTags) { mutableStateOf(false) }

    val effectiveHasPasskey = hasPasskey ?: remember(entry.passkeyBindings) {
        entry.passkeyBindings.isNotBlank() &&
            PasskeyBindingCodec.decodeList(entry.passkeyBindings).isNotEmpty()
    }
    val effectiveHasOtp = hasOtp ?: (entry.authenticatorKey.isNotBlank() && authenticatorState == null)

    val cardColor by animateColorAsState(
        targetValue = when {
            isSelected -> cs.secondaryContainer
            tagsExpanded && cleanTags.isNotEmpty() -> lerp(cs.surfaceContainer, cs.secondaryContainer, 0.22f)
            else -> cs.surfaceContainer
        },
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "passwordCardBg",
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(sharedModifier),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        shape = cardShape
    ) {
        // Keep outer corners stable and animate height on one inner container only.
        Box {
            Row(
                modifier = rowModifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                    .then(if (!reduceAnimations) Modifier.animateMonicaContentSize() else Modifier)
                    .padding(
                        start = 12.dp,
                        end = if (isSingleCard) PasswordActionEndInset else 8.dp,
                        top = 9.dp,
                        bottom = 9.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (iconCardsEnabled) {
                    if (leadingIconOverride != null) {
                        leadingIconOverride()
                        Spacer(modifier = Modifier.width(12.dp))
                    } else {
                        val keePassIcon = takagi.ru.monica.ui.icons.rememberKeePassCustomIcon(entry.keepassDatabaseId, entry.keepassEntryUuid,
                            enabled = entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE)
                        val simpleIcon = if (entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_SIMPLE) {
                            takagi.ru.monica.ui.icons.rememberSimpleIconBitmap(
                                slug = entry.customIconValue,
                                tintColor = cs.primary,
                                enabled = true
                            )
                        } else null
                        val uploadedIcon = if (entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_UPLOADED) {
                            takagi.ru.monica.ui.icons.rememberUploadedPasswordIcon(entry.customIconValue)
                        } else null
                        val emojiIcon = entry.customIconValue.takeIf { entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI }
                        val hasResolvedCustomIcon = simpleIcon != null || uploadedIcon != null || emojiIcon != null || keePassIcon != null
                        val primaryAppPackageName = if (hasResolvedCustomIcon) {
                            ""
                        } else {
                            entry.primaryLinkedAppPackageName()
                        }
                        val appIcon = if (
                            !hasResolvedCustomIcon &&
                            primaryAppPackageName.isNotBlank() &&
                            !takagi.ru.monica.autofill_ng.ui.isWebAddress(entry.website)
                        ) {
                            takagi.ru.monica.autofill_ng.ui.rememberAppIcon(primaryAppPackageName)
                        } else null
                        val autoMatchedSimpleIcon = takagi.ru.monica.ui.icons.rememberAutoMatchedSimpleIcon(
                            website = entry.website,
                            title = entry.title,
                            appPackageName = primaryAppPackageName,
                            tintColor = cs.primary,
                            enabled = !hasResolvedCustomIcon &&
                                entry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
                        )

                        val favicon = if (!hasResolvedCustomIcon && entry.website.isNotBlank()) {
                            takagi.ru.monica.autofill_ng.ui.rememberFavicon(
                                url = entry.website,
                                enabled = autoMatchedSimpleIcon.resolved && autoMatchedSimpleIcon.slug == null
                            )
                        } else null

                        if (emojiIcon != null) {
                            EmojiIconText(emoji = emojiIcon, size = 28.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (simpleIcon != null) {
                            Image(
                                bitmap = simpleIcon,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(40.dp).padding(2.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (uploadedIcon != null) {
                            Image(
                                bitmap = uploadedIcon,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(40.dp).padding(2.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (keePassIcon != null) {
                            takagi.ru.monica.ui.icons.KeePassCustomIconImage(keePassIcon, Modifier.size(40.dp).padding(2.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (autoMatchedSimpleIcon.bitmap != null) {
                            Image(
                                bitmap = autoMatchedSimpleIcon.bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(40.dp).padding(2.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (favicon != null) {
                            Image(
                                bitmap = favicon,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(40.dp).padding(2.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (appIcon != null) {
                            Image(
                                bitmap = appIcon,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(40.dp).padding(2.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        } else if (shouldShowFallbackSlot(unmatchedIconHandlingStrategy)) {
                            UnmatchedIconFallback(
                                strategy = unmatchedIconHandlingStrategy,
                                primaryText = entry.website,
                                secondaryText = entry.title,
                                defaultIcon = Icons.Default.Key,
                                iconSize = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = if (largeText) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (effectiveHasPasskey) {
                            PasswordCapabilityBadge(
                                icon = Icons.Rounded.Key,
                                label = stringResource(R.string.passkey_title),
                            )
                        }
                        if (effectiveHasOtp) {
                            PasswordCapabilityBadge(
                                icon = Icons.Rounded.VerifiedUser,
                                label = stringResource(R.string.item_type_authenticator),
                            )
                        }
                    }

                    if (entry.isApiKeyEntry()) {
                        Text(
                            stringResource(R.string.api_key_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary
                        )
                    }

                    val displayLines = remember(
                        entry.username,
                        entry.website,
                        entry.notes,
                        entry.updatedAt,
                        passwordCardDisplayFields,
                        passwordCardDisplayMode,
                        shouldHideDisplayLines,
                    ) {
                        if (
                            passwordCardDisplayMode == takagi.ru.monica.data.PasswordCardDisplayMode.TITLE_ONLY ||
                            shouldHideDisplayLines
                        ) {
                            emptyList()
                        } else {
                            resolvePasswordCardDisplayLines(entry, passwordCardDisplayFields).take(3)
                        }
                    }
                    displayLines.forEach { line ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(if (isSingleCard) 8.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                line.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = cs.primary.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "\u2066${line.text}\u2069",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (cleanTags.isNotEmpty()) {
                        PasswordTagStrip(
                            tags = cleanTags,
                            expanded = tagsExpanded,
                            onExpandedChange = { tagsExpanded = it },
                        )
                    }

                    if (showAuthenticator && authenticatorState != null) {
                        PasswordAuthenticatorInlineRow(
                            state = authenticatorState,
                            isSingleCard = isSingleCard,
                            smoothProgress = smoothAuthenticatorProgress
                        )
                    }
                }

                val hasSourceIcon = entry.isBitwardenEntry() || entry.isKeePassEntry()
                val hasEndAction = isSelectionMode || onToggleFavorite != null
                if (hasSourceIcon || reorderHandle != null || hasEndAction) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (entry.isBitwardenEntry()) {
                            val syncStatus = when {
                                entry.hasPendingBitwardenSync() -> SyncStatus.PENDING
                                else -> SyncStatus.SYNCED
                            }
                            SyncStatusIcon(status = syncStatus, size = 16.dp)
                        } else if (entry.isKeePassEntry()) {
                            PasswordKeePassSourceIcon()
                        }

                        if (reorderHandle != null) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = stringResource(R.string.entry_content_drag),
                                modifier = reorderHandle.size(40.dp).padding(9.dp),
                                tint = cs.onSurfaceVariant,
                            )
                        }
                        if (hasEndAction) {
                            PasswordCardEndAction(isSelectionMode, checked, onClick) {
                                if (onToggleFavorite != null) {
                                    PasswordFavoriteButton(
                                        favorite = entry.isFavorite,
                                        label = stringResource(
                                            if (entry.isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                                        ),
                                        motionOn = motionOn,
                                        motion = motion,
                                        onClick = onToggleFavorite,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            supportingBadge?.let { badge ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                ) {
                    badge()
                }
            }
        }
    }
}

@Composable
private fun PasswordAuthenticatorInlineRow(
    state: PasswordAuthenticatorDisplayState,
    isSingleCard: Boolean,
    smoothProgress: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (isSingleCard) 8.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
            )
            Text(
                text = state.code,
                style = if (isSingleCard) {
                    MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                },
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            state.remainingSeconds?.let { remaining ->
                Text(
                    text = stringResource(R.string.password_card_authenticator_seconds, remaining),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (state.progress != null) {
            PasswordAuthenticatorProgressIndicator(
                state = state,
                smoothProgress = smoothProgress
            )
        }
    }
}
