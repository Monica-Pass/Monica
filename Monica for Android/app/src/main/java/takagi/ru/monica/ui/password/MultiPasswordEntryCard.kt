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
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.icons.EmojiIconText
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.PasskeyBindingCodec
import takagi.ru.monica.data.primaryLinkedAppPackageName
import takagi.ru.monica.data.UnmatchedIconHandlingStrategy
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.accountsync.LocalApprovalMotion
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.icons.UnmatchedIconFallback
import takagi.ru.monica.ui.icons.shouldShowFallbackSlot

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun MultiPasswordEntryCard(
    passwords: List<PasswordEntry>,
    onClick: (PasswordEntry) -> Unit,
    onCardClick: (() -> Unit)? = null,
    onLongClick: () -> Unit = {},
    onToggleFavorite: ((PasswordEntry) -> Unit)? = null,
    isSelectionMode: Boolean = false,
    selectedPasswords: Set<Long> = emptySet(),
    isInExpandedGroup: Boolean = false,
    iconCardsEnabled: Boolean = false,
    unmatchedIconHandlingStrategy: UnmatchedIconHandlingStrategy = UnmatchedIconHandlingStrategy.DEFAULT_ICON,
    passwordCardDisplayMode: takagi.ru.monica.data.PasswordCardDisplayMode = takagi.ru.monica.data.PasswordCardDisplayMode.SHOW_ALL,
    passwordCardDisplayFields: List<PasswordCardDisplayField> = PasswordCardDisplayField.DEFAULT_ORDER,
    showAuthenticator: Boolean = false,
    hideOtherContentWhenAuthenticator: Boolean = false,
    totpTimeOffsetSeconds: Int = 0,
    smoothAuthenticatorProgress: Boolean = true,
    decryptAuthenticatorKey: ((String) -> String)? = null
) {
    val cs = MaterialTheme.colorScheme
    val reduceAnimations = LocalReduceAnimations.current
    val motionOn = LocalApprovalMotionEnabled.current && !reduceAnimations
    val motion = LocalApprovalMotion.current
    val largeText = LocalDensity.current.fontScale >= 1.35f
    val firstEntry = passwords.first()
    val firstEntryTitle = firstEntry.title.ifBlank { stringResource(R.string.untitled) }
    val cardShape = RoundedCornerShape(if (isInExpandedGroup) 12.dp else 14.dp)
    val anySelected = passwords.any { selectedPasswords.contains(it.id) }
    val cardColor by animateColorAsState(
        targetValue = if (anySelected) cs.secondaryContainer else cs.surfaceContainer,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "multiPasswordCardBg",
    )

    val authenticatorState = if (showAuthenticator) {
        rememberPasswordAuthenticatorDisplayState(
            authenticatorKey = firstEntry.authenticatorKey,
            fallbackIssuer = firstEntry.website.ifBlank { firstEntry.title },
            fallbackAccountName = firstEntry.username.ifBlank { firstEntry.title },
            timeOffsetSeconds = totpTimeOffsetSeconds,
            smoothProgress = smoothAuthenticatorProgress,
            decryptAuthenticatorKey = decryptAuthenticatorKey
        )
    } else {
        null
    }
    val hasPasskey = remember(passwords) {
        passwords.any {
            it.passkeyBindings.isNotBlank() && PasskeyBindingCodec.decodeList(it.passkeyBindings).isNotEmpty()
        }
    }
    val hasOtp = remember(passwords, authenticatorState) {
        authenticatorState == null && passwords.any { it.authenticatorKey.isNotBlank() }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        shape = cardShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .testTag("password_project_card")
                .combinedClickable(
                    onClick = { if (isSelectionMode) onClick(firstEntry) else onCardClick?.invoke() },
                    onLongClick = onLongClick
                )
                .padding(if (isInExpandedGroup) 12.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (iconCardsEnabled) {
                    val keePassIcon = takagi.ru.monica.ui.icons.rememberKeePassCustomIcon(firstEntry.keepassDatabaseId, firstEntry.keepassEntryUuid,
                        enabled = firstEntry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE)
                    val simpleIcon = if (firstEntry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_SIMPLE) {
                        takagi.ru.monica.ui.icons.rememberSimpleIconBitmap(
                            slug = firstEntry.customIconValue,
                            tintColor = cs.primary,
                            enabled = true
                        )
                    } else {
                        null
                    }
                    val uploadedIcon = if (firstEntry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_UPLOADED) {
                        takagi.ru.monica.ui.icons.rememberUploadedPasswordIcon(firstEntry.customIconValue)
                    } else {
                        null
                    }
                    val primaryAppPackageName = firstEntry.primaryLinkedAppPackageName()
                    val appIcon = if (
                        primaryAppPackageName.isNotBlank() &&
                        !takagi.ru.monica.autofill_ng.ui.isWebAddress(firstEntry.website)
                    ) {
                        takagi.ru.monica.autofill_ng.ui.rememberAppIcon(primaryAppPackageName)
                    } else null
                    val autoMatchedSimpleIcon = takagi.ru.monica.ui.icons.rememberAutoMatchedSimpleIcon(
                        website = firstEntry.website,
                        title = firstEntry.title,
                        appPackageName = primaryAppPackageName,
                        tintColor = cs.primary,
                        enabled = keePassIcon == null && firstEntry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
                    )

                    val favicon = if (firstEntry.website.isNotBlank()) {
                        takagi.ru.monica.autofill_ng.ui.rememberFavicon(
                            url = firstEntry.website,
                            enabled = keePassIcon == null && autoMatchedSimpleIcon.resolved && autoMatchedSimpleIcon.slug == null
                        )
                    } else null

                    val emojiIcon = firstEntry.customIconValue.takeIf { firstEntry.customIconType == takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI }
                    if (emojiIcon != null) {
                        EmojiIconText(emoji = emojiIcon, size = 26.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (simpleIcon != null) {
                        Image(
                            bitmap = simpleIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(32.dp).padding(1.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (uploadedIcon != null) {
                        Image(
                            bitmap = uploadedIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(32.dp).padding(1.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (keePassIcon != null) {
                        takagi.ru.monica.ui.icons.KeePassCustomIconImage(keePassIcon, Modifier.size(32.dp).padding(1.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (autoMatchedSimpleIcon.bitmap != null) {
                        Image(
                            bitmap = autoMatchedSimpleIcon.bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(32.dp).padding(1.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (favicon != null) {
                        Image(
                            bitmap = favicon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(32.dp).padding(1.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (appIcon != null) {
                        Image(
                            bitmap = appIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(32.dp).padding(1.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    } else if (shouldShowFallbackSlot(unmatchedIconHandlingStrategy)) {
                        UnmatchedIconFallback(
                            strategy = unmatchedIconHandlingStrategy,
                            primaryText = firstEntry.website,
                            secondaryText = firstEntry.title,
                            defaultIcon = Icons.Default.Key,
                            iconSize = 32.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = firstEntryTitle,
                        style = if (isInExpandedGroup) {
                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        } else {
                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        },
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = if (largeText) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasPasskey) {
                        PasswordCapabilityBadge(
                            icon = Icons.Rounded.Key,
                            label = stringResource(R.string.passkey_title),
                        )
                    }
                    if (hasOtp) {
                        PasswordCapabilityBadge(
                            icon = Icons.Rounded.VerifiedUser,
                            label = stringResource(R.string.item_type_authenticator),
                        )
                    }
                }

                val hasSourceIcon = firstEntry.isBitwardenEntry() || firstEntry.isKeePassEntry()
                val hasEndAction = isSelectionMode || onToggleFavorite != null
                if (hasSourceIcon || hasEndAction) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (firstEntry.isBitwardenEntry()) {
                            Icon(
                                Icons.Rounded.CloudSync,
                                contentDescription = stringResource(R.string.filter_bitwarden),
                                tint = cs.tertiary.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (firstEntry.isKeePassEntry()) {
                            PasswordKeePassSourceIcon()
                        }

                        if (hasEndAction) {
                            val allFavorited = passwords.all { it.isFavorite }
                            val anyFavorited = passwords.any { it.isFavorite }
                            if (isSelectionMode) {
                                if (anyFavorited) {
                                    Icon(
                                        Icons.Rounded.Favorite,
                                        contentDescription = stringResource(R.string.favorite),
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Checkbox(
                                    checked = passwords.all { it.id in selectedPasswords },
                                    onCheckedChange = null
                                )
                            } else if (onToggleFavorite != null) {
                                PasswordFavoriteButton(
                                    favorite = anyFavorited,
                                    label = stringResource(
                                        if (allFavorited) R.string.remove_from_favorites else R.string.add_to_favorites
                                    ),
                                    motionOn = motionOn,
                                    motion = motion,
                                    onClick = {
                                        passwords.forEach { entry ->
                                            onToggleFavorite(entry)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            val shouldHideDisplayLines = hideOtherContentWhenAuthenticator && authenticatorState != null
            val displayLines = if (
                passwordCardDisplayMode == takagi.ru.monica.data.PasswordCardDisplayMode.TITLE_ONLY || shouldHideDisplayLines
            ) {
                emptyList()
            } else {
                resolvePasswordCardDisplayLines(firstEntry, passwordCardDisplayFields).take(3)
            }
            displayLines.forEach { line ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isInExpandedGroup) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        line.icon,
                        contentDescription = null,
                        modifier = Modifier.size(if (isInExpandedGroup) 16.dp else 18.dp),
                        tint = cs.primary.copy(alpha = 0.8f)
                    )
                    Text(
                        text = "\u2066${line.text}\u2069",
                        style = if (isInExpandedGroup) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showAuthenticator && authenticatorState != null) {
                MultiPasswordAuthenticatorInlineRow(
                    state = authenticatorState,
                    isInExpandedGroup = isInExpandedGroup,
                    smoothProgress = smoothAuthenticatorProgress
                )
            }

            if (!isSelectionMode) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = cs.outlineVariant.copy(alpha = 0.5f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.password)}:",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant
                    )

                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        passwords.forEachIndexed { index, password ->
                            val isSelected = selectedPasswords.contains(password.id)

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) {
                                    cs.primary
                                } else {
                                    cs.secondaryContainer
                                },
                                onClick = { onClick(password) },
                                modifier = Modifier.heightIn(min = 32.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Key,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isSelected) {
                                            cs.onPrimary
                                        } else {
                                            cs.onSecondaryContainer
                                        }
                                    )

                                    Text(
                                        text = stringResource(R.string.password_item_title, index + 1),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) {
                                            cs.onPrimary
                                        } else {
                                            cs.onSecondaryContainer
                                        }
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
private fun MultiPasswordAuthenticatorInlineRow(
    state: PasswordAuthenticatorDisplayState,
    isInExpandedGroup: Boolean,
    smoothProgress: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (isInExpandedGroup) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                modifier = Modifier.size(if (isInExpandedGroup) 16.dp else 18.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
            )
            Text(
                text = state.code,
                style = if (isInExpandedGroup) {
                    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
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
