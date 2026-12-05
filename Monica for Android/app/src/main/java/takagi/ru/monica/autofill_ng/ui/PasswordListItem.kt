package takagi.ru.monica.autofill_ng.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.primaryLinkedAppPackageName
import takagi.ru.monica.ui.icons.EmojiIconText
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_SIMPLE
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_UPLOADED
import takagi.ru.monica.ui.icons.rememberAutoMatchedSimpleIcon
import takagi.ru.monica.ui.icons.rememberSimpleIconBitmap
import takagi.ru.monica.ui.icons.rememberUploadedPasswordIcon

/**
 * 密码列表项操作类型
 */
sealed class PasswordItemAction {
    /** 自动填充（不保存URI） */
    data class Autofill(val password: PasswordEntry) : PasswordItemAction()

    /** User explicitly chooses accessibility regardless of picker entry point. */
    data class AccessibilityFill(val password: PasswordEntry) : PasswordItemAction()

    /** 自动填充并保存应用或网站信息 */
    data class AutofillAndSaveUri(val password: PasswordEntry) : PasswordItemAction()

    /** 仅填充用户名 */
    data class FillUsername(val password: PasswordEntry) : PasswordItemAction()

    /** 仅填充密码 */
    data class FillPassword(val password: PasswordEntry) : PasswordItemAction()

    /** 填充 2FA 验证码 */
    data class FillTotp(val password: PasswordEntry) : PasswordItemAction()

    /** 复制用户名 */
    data class CopyUsername(val password: PasswordEntry) : PasswordItemAction()

    /** 复制密码 */
    data class CopyPassword(val password: PasswordEntry) : PasswordItemAction()

    /** 复制账号，稍后复制密码 */
    data class SmartCopyUsernameFirst(val password: PasswordEntry) : PasswordItemAction()

    /** 复制密码，稍后复制账号 */
    data class SmartCopyPasswordFirst(val password: PasswordEntry) : PasswordItemAction()

    /** 查看详情 */
    data class ViewDetails(val password: PasswordEntry) : PasswordItemAction()
}

/**
 * 紧凑 M3 Expressive 密码列表项
 *
 * 设计特点:
 * - 统一的 M3E 色阶容器与按压微圆角回弹，支持相邻条目外大内小分组圆角
 * - 紧凑 40dp 图标容器与清晰双行层级，保证 >= 56dp 触控高度
 * - 同名多账号通过独立色调标签清晰区分
 * - 保留居中操作弹窗与原有点击/填充逻辑
 */
@Composable
fun PasswordListItem(
    password: PasswordEntry,
    credentialLabel: String? = null,
    displayUsernameOverride: String? = null,
    showDropdownMenu: Boolean = false,
    iconCardsEnabled: Boolean = false,
    showSmartCopyOptions: Boolean = false,
    showFrameworkFillActions: Boolean = true,
    onPrepareAutofill: ((PasswordEntry) -> Unit)? = null,
    onAction: ((PasswordItemAction) -> Unit)? = null,
    onItemClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
) {
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val displayTitle = password.title.ifEmpty { password.username }.toSafeComposeText()
    val displayUsername = (displayUsernameOverride ?: password.username).toSafeComposeText()
    val safeCredentialLabel = credentialLabel?.takeIf { it.isNotBlank() }?.toSafeComposeText()
    val baseRadii = remember(index, count) {
        if (count > 1) {
            AutofillCornerRadii.vertical(index = index, count = count, outer = 18.dp, inner = 6.dp)
        } else {
            AutofillCornerRadii.uniform(16.dp)
        }
    }
    val itemShape = rememberAutofillInteractiveShape(
        radii = baseRadii,
        pressed = pressed,
        pressedRadius = 10.dp,
    )
    val verticalPadding = if (count > 1) 1.dp else 2.dp

    Surface(
        onClick = {
            if (showDropdownMenu && onAction != null) {
                onPrepareAutofill?.invoke(password)
                expanded = true
            } else {
                onItemClick?.invoke()
            }
        },
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        shape = itemShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIconOrFallback(
                password = password,
                iconCardsEnabled = iconCardsEnabled,
                emphasized = false,
                modifier = Modifier.size(40.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (displayUsername.isNotEmpty() || safeCredentialLabel != null) {
                    PasswordAccountSubtitleRow(
                        username = displayUsername,
                        credentialLabel = safeCredentialLabel,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        badgeContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        badgeContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (showDropdownMenu && onAction != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.56f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (showDropdownMenu && onAction != null && expanded) {
        PasswordActionDialog(
            password = password,
            displayUsername = displayUsername,
            credentialLabel = credentialLabel,
            showSmartCopyOptions = showSmartCopyOptions,
            onDismiss = { expanded = false },
            onAction = onAction,
            showFrameworkFillActions = showFrameworkFillActions,
        )
    }
}

@Composable
private fun PasswordAccountSubtitleRow(
    username: String,
    credentialLabel: String?,
    iconTint: Color,
    textColor: Color,
    badgeContainerColor: Color,
    badgeContentColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (username.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = iconTint,
            )
            Text(
                text = username,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (credentialLabel != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeContainerColor,
                contentColor = badgeContentColor,
            ) {
                Text(
                    text = credentialLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/**
 * 智能图标组件
 *
 * 显示逻辑:
 * 1. 图标开关关闭时，始终显示默认钥匙图标
 * 2. 图标开关开启时，优先级与主应用密码列表一致
 *    SIMPLE_ICON -> UPLOADED -> AutoMatched -> Favicon -> AppIcon(app-only) -> DefaultKey
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppIconOrFallback(
    password: PasswordEntry,
    iconCardsEnabled: Boolean,
    emphasized: Boolean = false,
    modifier: Modifier = Modifier
) {
    val fallbackShape = CircleShape
    val iconShape = CircleShape
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (!iconCardsEnabled) {
            DefaultKeyIcon(emphasized = emphasized, shape = fallbackShape)
        } else {
            val simpleIcon = if (password.customIconType == PASSWORD_ICON_TYPE_SIMPLE) {
                rememberSimpleIconBitmap(
                    slug = password.customIconValue,
                    tintColor = if (emphasized) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    enabled = true
                )
            } else {
                null
            }

            val uploadedIcon = if (password.customIconType == PASSWORD_ICON_TYPE_UPLOADED) {
                rememberUploadedPasswordIcon(password.customIconValue)
            } else {
                null
            }
            val emojiIcon = password.customIconValue.takeIf {
                password.customIconType == PASSWORD_ICON_TYPE_EMOJI
            }

            val primaryAppPackageName = password.primaryLinkedAppPackageName()
            val autoMatchedSimpleIcon = rememberAutoMatchedSimpleIcon(
                website = password.website,
                title = password.title,
                appPackageName = primaryAppPackageName,
                tintColor = if (emphasized) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                enabled = password.customIconType == PASSWORD_ICON_TYPE_NONE
            )

            val favicon = if (password.website.isNotBlank()) {
                rememberFavicon(
                    url = password.website,
                    enabled = autoMatchedSimpleIcon.resolved && autoMatchedSimpleIcon.slug == null
                )
            } else {
                null
            }

            val appIcon = if (
                primaryAppPackageName.isNotBlank() &&
                !isWebAddress(password.website)
            ) {
                rememberAppIcon(primaryAppPackageName)
            } else {
                null
            }

            when {
                emojiIcon != null -> {
                    EmojiIconText(
                        emoji = emojiIcon,
                        size = 24.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                simpleIcon != null -> {
                    Image(
                        bitmap = simpleIcon,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(iconShape)
                    )
                }
                uploadedIcon != null -> {
                    Image(
                        bitmap = uploadedIcon,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(iconShape)
                    )
                }
                autoMatchedSimpleIcon.bitmap != null -> {
                    Image(
                        bitmap = autoMatchedSimpleIcon.bitmap,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(iconShape)
                    )
                }
                favicon != null -> {
                    Image(
                        bitmap = favicon,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(iconShape)
                    )
                }
                appIcon != null -> {
                    Image(
                        bitmap = appIcon,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(iconShape)
                    )
                }
                else -> {
                    DefaultKeyIcon(emphasized = emphasized, shape = fallbackShape)
                }
            }
        }
    }
}

@Composable
private fun DefaultKeyIcon(
    emphasized: Boolean = false,
    shape: Shape = RoundedCornerShape(12.dp),
    modifier: Modifier = Modifier
) {
    val containerColor = if (emphasized) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val iconTint = if (emphasized) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Key,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * 应用图标组件 (保持向后兼容)
 *
 * @param packageName 应用包名
 * @param modifier 修饰符
 */
@Composable
fun AppIcon(
    packageName: String,
    modifier: Modifier = Modifier
) {
    val icon = rememberAppIcon(packageName)

    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * 建议密码列表项 - M3 Expressive 高亮色调卡片
 *
 * 用于显示匹配当前上下文的建议密码，使用 primaryContainer 高对比度强调色块、
 * 清晰账号副行、独立多凭据区分标签与右侧引导指示。
 */
@Composable
fun SuggestedPasswordListItem(
    password: PasswordEntry,
    credentialLabel: String? = null,
    displayUsernameOverride: String? = null,
    iconCardsEnabled: Boolean = false,
    showSmartCopyOptions: Boolean = false,
    showFrameworkFillActions: Boolean = true,
    onPrepareAutofill: ((PasswordEntry) -> Unit)? = null,
    onAction: (PasswordItemAction) -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
) {
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val displayTitle = password.title.ifEmpty { password.username }.toSafeComposeText()
    val displayUsername = (displayUsernameOverride ?: password.username).toSafeComposeText()
    val safeCredentialLabel = credentialLabel?.takeIf { it.isNotBlank() }?.toSafeComposeText()
    val baseRadii = remember(index, count) {
        if (count > 1) {
            AutofillCornerRadii.vertical(index = index, count = count, outer = 20.dp, inner = 6.dp)
        } else {
            AutofillCornerRadii.uniform(18.dp)
        }
    }
    val cardShape = rememberAutofillInteractiveShape(
        radii = baseRadii,
        pressed = pressed,
        pressedRadius = 11.dp,
    )
    val verticalPadding = if (count > 1) 1.dp else 3.dp

    Surface(
        onClick = {
            onPrepareAutofill?.invoke(password)
            expanded = true
        },
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        shape = cardShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIconOrFallback(
                password = password,
                iconCardsEnabled = iconCardsEnabled,
                emphasized = true,
                modifier = Modifier.size(40.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (displayUsername.isNotEmpty() || safeCredentialLabel != null) {
                    PasswordAccountSubtitleRow(
                        username = displayUsername,
                        credentialLabel = safeCredentialLabel,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        textColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                        badgeContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
                        badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Surface(
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (expanded) {
        PasswordActionDialog(
            password = password,
            displayUsername = displayUsername,
            credentialLabel = credentialLabel,
            showSmartCopyOptions = showSmartCopyOptions,
            onDismiss = { expanded = false },
            onAction = onAction,
            showFrameworkFillActions = showFrameworkFillActions,
        )
    }
}
