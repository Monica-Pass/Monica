package takagi.ru.monica.ui.password

import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StackedPasswordGroup(
    passwords: List<takagi.ru.monica.data.PasswordEntry>,
    isExpanded: Boolean,
    stackCardMode: StackCardMode,
    onToggleExpand: () -> Unit,
    onPasswordClick: (takagi.ru.monica.data.PasswordEntry) -> Unit,
    onSwipeLeft: (takagi.ru.monica.data.PasswordEntry) -> Unit,
    onSwipeRight: (takagi.ru.monica.data.PasswordEntry) -> Unit,
    onGroupSwipeRight: (List<takagi.ru.monica.data.PasswordEntry>) -> Unit,
    onToggleFavorite: (takagi.ru.monica.data.PasswordEntry) -> Unit,
    onToggleGroupCover: (takagi.ru.monica.data.PasswordEntry) -> Unit,
    isSelectionMode: Boolean,
    selectedPasswords: Set<Long>,
    swipedItemId: Long? = null,
    onToggleSelection: (Long) -> Unit,
    onOpenMultiPasswordDialog: (List<takagi.ru.monica.data.PasswordEntry>) -> Unit,
    onLongClick: (takagi.ru.monica.data.PasswordEntry) -> Unit, // 新增：长按进入多选模式
    iconCardsEnabled: Boolean = false,
    unmatchedIconHandlingStrategy: takagi.ru.monica.data.UnmatchedIconHandlingStrategy = takagi.ru.monica.data.UnmatchedIconHandlingStrategy.DEFAULT_ICON,
    passwordCardDisplayMode: takagi.ru.monica.data.PasswordCardDisplayMode = takagi.ru.monica.data.PasswordCardDisplayMode.SHOW_ALL,
    passwordCardDisplayFields: List<PasswordCardDisplayField> = PasswordCardDisplayField.DEFAULT_ORDER,
    showAuthenticator: Boolean = false,
    hideOtherContentWhenAuthenticator: Boolean = false,
    totpTimeOffsetSeconds: Int = 0,
    smoothAuthenticatorProgress: Boolean = true,
    decryptAuthenticatorKey: ((String) -> String)? = null,
    enableSharedBounds: Boolean = true,
    displayTitle: String? = null
) {
    val leadPassword = passwords.firstOrNull() ?: return
    val collapsedTitle = displayTitle?.takeIf { it.isNotBlank() } ?: leadPassword.title
    val summary = remember(passwords) { summarizePasswordStack(passwords) }
    val isMergedPasswordCard = summary.isMergedPasswordCard

    // Expand stacks between projects; each project's password rows still form one card.
    if (stackCardMode == StackCardMode.ALWAYS_EXPANDED && passwords.size > 1 && !isMergedPasswordCard) {
        val projects = remember(passwords) { passwords.groupBy(::getPasswordInfoKey) }
        projects.forEach { (projectKey, projectPasswords) ->
            key(projectKey) {
                // AUTO terminates this expansion: this child is one project or one singleton.
                StackedPasswordGroup(
                    passwords = projectPasswords,
                    isExpanded = false,
                    stackCardMode = StackCardMode.AUTO,
                    onToggleExpand = onToggleExpand,
                    onPasswordClick = onPasswordClick,
                    onSwipeLeft = onSwipeLeft,
                    onSwipeRight = onSwipeRight,
                    onGroupSwipeRight = onGroupSwipeRight,
                    onToggleFavorite = onToggleFavorite,
                    onToggleGroupCover = onToggleGroupCover,
                    isSelectionMode = isSelectionMode,
                    selectedPasswords = selectedPasswords,
                    swipedItemId = swipedItemId,
                    onToggleSelection = onToggleSelection,
                    onOpenMultiPasswordDialog = onOpenMultiPasswordDialog,
                    onLongClick = onLongClick,
                    unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
                    passwordCardDisplayMode = passwordCardDisplayMode,
                    passwordCardDisplayFields = passwordCardDisplayFields,
                    showAuthenticator = showAuthenticator,
                    hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
                    totpTimeOffsetSeconds = totpTimeOffsetSeconds,
                    smoothAuthenticatorProgress = smoothAuthenticatorProgress,
                    decryptAuthenticatorKey = decryptAuthenticatorKey,
                    iconCardsEnabled = iconCardsEnabled,
                    enableSharedBounds = enableSharedBounds
                )
            }
        }
        return
    }

    // 单个密码直接显示，不堆叠 (且不是合并卡片)
    if (passwords.size == 1 && !isMergedPasswordCard) {
        val password = leadPassword
        PasswordListSingleCardItem(
            entry = password,
            onClick = {
                if (isSelectionMode) {
                    onToggleSelection(password.id)
                } else {
                    onPasswordClick(password)
                }
            },
            onLongClick = { onLongClick(password) },
            onSwipeLeft = { onSwipeLeft(password) },
            onSwipeRight = { onSwipeRight(password) },
            isSwiped = password.id == swipedItemId,
            isSelectionMode = isSelectionMode,
            isSelected = selectedPasswords.contains(password.id),
            onToggleFavorite = { onToggleFavorite(password) },
            unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
            passwordCardDisplayMode = passwordCardDisplayMode,
            passwordCardDisplayFields = passwordCardDisplayFields,
            showAuthenticator = showAuthenticator,
            hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
            totpTimeOffsetSeconds = totpTimeOffsetSeconds,
            smoothAuthenticatorProgress = smoothAuthenticatorProgress,
            decryptAuthenticatorKey = decryptAuthenticatorKey,
            iconCardsEnabled = iconCardsEnabled,
            enableSharedBounds = enableSharedBounds
        )
        return
    }

    // Keep the project row and its swipe state mounted when only its action changes.
    if (isMergedPasswordCard) {
        val displayEntry = leadPassword.copy(
            isFavorite = passwords.all { it.isFavorite }
        )
        takagi.ru.monica.ui.gestures.SwipeActions(
            onSwipeLeft = { onSwipeLeft(leadPassword) },
            onSwipeRight = { onGroupSwipeRight(passwords) },
            isSwiped = leadPassword.id == swipedItemId,
            enabled = true
        ) {
            PasswordEntryCard(
                entry = displayEntry,
                onClick = {
                    if (isSelectionMode) onToggleSelection(leadPassword.id) else onOpenMultiPasswordDialog(passwords)
                },
                onLongClick = { onLongClick(leadPassword) },
                onToggleFavorite = { passwords.forEach(onToggleFavorite) },
                onToggleGroupCover = null,
                isSelectionMode = isSelectionMode,
                isSelected = isSelectionMode && passwords.any { it.id in selectedPasswords },
                checked = passwords.all { it.id in selectedPasswords },
                rowModifier = Modifier.testTag("password_project_card"),
                canSetGroupCover = false,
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
                enableSharedBounds = enableSharedBounds
            )
        }
        return
    }

    // 否则使用原有的堆叠逻辑
    val isGroupFavorited = summary.isGroupFavorited

    // ALWAYS_EXPANDED has returned above, so the stack transition only follows
    // the actual expanded state. One transition clock keeps all properties in sync.
    val effectiveExpanded = isExpanded
    val animateExpansion = LocalExpansionAnimationsEnabled.current
    val stackTransition = updateTransition(
        targetState = effectiveExpanded,
        label = "password_stack_transition"
    )
    HighRefreshDuringMotion(
        active = stackTransition.currentState != stackTransition.targetState || stackTransition.isRunning,
        enabled = animateExpansion,
    )
    val stackMotion = stackTransition.rememberPasswordStackMotion()

    // Keep the expanded list mounted only while expanded or actively collapsing;
    // collapsed stacks and reduced-motion snaps immediately drop hidden credentials.
    val showExpandedBody = if (animateExpansion) {
        effectiveExpanded || stackTransition.currentState || stackTransition.isRunning
    } else {
        effectiveExpanded
    }

    // 🎯 下滑手势状态
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    val haptic = rememberHapticFeedback()

    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Background layers remain structurally stable during the transition.
        // ModulateAlpha avoids an offscreen buffer for every visible stack.
        val stackCount = passwords.size.coerceAtMost(3)
        for (i in (stackCount - 1) downTo 1) {
            val offsetDp = (i * 4).dp
            val scaleFactor = 1f - (i * 0.02f)
            val baseLayerAlpha = 0.7f - (i * 0.2f)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = offsetDp)
                    .graphicsLayer {
                        val p = stackMotion.spatialProgress().coerceIn(0f, 1f)
                        val currentStackAlpha = 1f - smoothstep(0f, 0.45f, p)
                        scaleX = scaleFactor
                        scaleY = scaleFactor
                        alpha = baseLayerAlpha * currentStackAlpha
                        translationY = (i * 4).dp.toPx() * (1f - currentStackAlpha)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                elevation = CardDefaults.cardElevation(defaultElevation = (i * 1.5).dp),
                colors = CardDefaults.cardColors(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Box(modifier = Modifier.height(76.dp))
            }
        }

        // 🎯 主卡片 (持续存在，头部连续形变，单层高度展开列表)
        val isSelected = selectedPasswords.contains(leadPassword.id)
        val cardColors = if (isSelected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        }

        takagi.ru.monica.ui.gestures.SwipeActions(
            onSwipeLeft = {
                if (!effectiveExpanded) onSwipeLeft(leadPassword)
            },
            onSwipeRight = {
                if (!effectiveExpanded) onGroupSwipeRight(passwords)
            },
            isSwiped = leadPassword.id == swipedItemId,
            enabled = !effectiveExpanded
        ) {
            AnimatedStackCard(
                motion = stackMotion,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        // 展开时的下滑手势
                        if (effectiveExpanded && passwords.size > 1) {
                            Modifier.pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { haptic.performLongPress() },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (dragAmount.y > 0) {
                                            swipeOffset = (swipeOffset + dragAmount.y).coerceAtMost(150f)
                                        }
                                    },
                                    onDragEnd = {
                                        if (swipeOffset > 80f) {
                                            haptic.performSuccess()
                                            onToggleExpand()
                                        }
                                        swipeOffset = 0f
                                    },
                                    onDragCancel = { swipeOffset = 0f }
                                )
                            }
                        } else Modifier
                    )
                    .graphicsLayer {
                        // 下滑时的位移效果
                        if (effectiveExpanded) {
                            translationY = swipeOffset * 0.5f
                        }
                    },
                colors = cardColors
            ) {
                PasswordStackCardLayout(
                    motion = stackMotion,
                    header = {
                        PasswordStackHeader(
                            collapsedTitle = collapsedTitle,
                            website = leadPassword.website,
                            passwordCount = passwords.size,
                            effectiveExpanded = effectiveExpanded,
                            isGroupFavorited = isGroupFavorited,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            motion = stackMotion,
                            onToggleExpand = onToggleExpand,
                            onToggleGroupSelection = { onGroupSwipeRight(passwords) },
                        )
                    },
                    body = if (showExpandedBody) {
                        {
                            val edgeInteractionSource = remember { MutableInteractionSource() }
                            val edgeContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
                            val edgeBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            val edgeHitWidth = 14.dp
                            val edgeHitHeight = 12.dp
                            val edgeTapModifier = Modifier.clickable(
                                interactionSource = edgeInteractionSource,
                                indication = null,
                                onClick = onToggleExpand
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!effectiveExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                            ) {
                                // 分隔线：贴齐变形中的头部下缘，随展开进度平滑浮现
                                HorizontalDivider(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .graphicsLayer {
                                            val p = stackMotion.spatialProgress().coerceIn(0f, 1f)
                                            alpha = smoothstep(0.18f, 0.58f, p)
                                        },
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )

                                // 📦 密码列表内容：从头部下方柔和舒展展开，不与头部重叠
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val p = stackMotion.spatialProgress().coerceIn(0f, 1f)
                                            alpha = smoothstep(0.06f, 0.50f, p)
                                            translationY = -10.dp.toPx() * (1f - p)
                                            // Nested card surfaces need normal group alpha compositing.
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(edgeContainerColor)
                                        .border(
                                            width = 1.dp,
                                            color = edgeBorderColor,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = edgeHitWidth, vertical = edgeHitHeight),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val groupedByInfo = remember(passwords) {
                                            passwords
                                                .groupBy { getPasswordInfoKey(it) }
                                                .values
                                                .mapNotNull { group ->
                                                    group
                                                        .sortedBy { it.sortOrder }
                                                        .takeIf { it.isNotEmpty() }
                                                }
                                        }

                                        groupedByInfo.forEach { passwordGroup ->
                                            val groupLeadPassword = passwordGroup.firstOrNull()
                                                ?: return@forEach
                                            key("stack_group_${groupLeadPassword.id}_${passwordGroup.size}") {
                                                takagi.ru.monica.ui.gestures.SwipeActions(
                                                    onSwipeLeft = { onSwipeLeft(groupLeadPassword) },
                                                    onSwipeRight = { onSwipeRight(groupLeadPassword) },
                                                    enabled = true
                                                ) {
                                                    if (passwordGroup.size == 1) {
                                                        val password = groupLeadPassword
                                                        PasswordEntryCard(
                                                            entry = password,
                                                            onClick = {
                                                                if (isSelectionMode) {
                                                                    onToggleSelection(password.id)
                                                                } else {
                                                                    onPasswordClick(password)
                                                                }
                                                            },
                                                            onLongClick = { onLongClick(password) },
                                                            onToggleFavorite = { onToggleFavorite(password) },
                                                            onToggleGroupCover = if (passwords.size > 1) {
                                                                { onToggleGroupCover(password) }
                                                            } else null,
                                                            isSelectionMode = isSelectionMode,
                                                            isSelected = selectedPasswords.contains(password.id),
                                                            canSetGroupCover = passwords.size > 1,
                                                            isInExpandedGroup = true, // We are inside the expanded container
                                                            isSingleCard = false,
                                                            iconCardsEnabled = iconCardsEnabled,
                                                            unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
                                                            passwordCardDisplayMode = passwordCardDisplayMode,
                                                            passwordCardDisplayFields = passwordCardDisplayFields,
                                                            showAuthenticator = showAuthenticator,
                                                            hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
                                                            totpTimeOffsetSeconds = totpTimeOffsetSeconds,
                                                            smoothAuthenticatorProgress = smoothAuthenticatorProgress,
                                                            decryptAuthenticatorKey = decryptAuthenticatorKey,
                                                            enableSharedBounds = enableSharedBounds
                                                        )
                                                    } else {
                                                        val displayEntry = groupLeadPassword.copy(
                                                            isFavorite = passwordGroup.all { it.isFavorite },
                                                            isGroupCover = passwordGroup.any { it.isGroupCover }
                                                        )
                                                        PasswordEntryCard(
                                                            entry = displayEntry,
                                                            onClick = {
                                                                if (isSelectionMode) onToggleSelection(groupLeadPassword.id)
                                                                else onOpenMultiPasswordDialog(passwordGroup)
                                                            },
                                                            onLongClick = { onLongClick(groupLeadPassword) },
                                                            onToggleFavorite = { passwordGroup.forEach(onToggleFavorite) },
                                                            onToggleGroupCover = if (passwords.size > 1) {
                                                                {
                                                                    val coverTarget = passwordGroup.firstOrNull { it.isGroupCover }
                                                                        ?: groupLeadPassword
                                                                    onToggleGroupCover(coverTarget)
                                                                }
                                                            } else null,
                                                            isSelectionMode = isSelectionMode,
                                                            isSelected = isSelectionMode && passwordGroup.any { it.id in selectedPasswords },
                                                            checked = passwordGroup.all { it.id in selectedPasswords },
                                                            rowModifier = Modifier.testTag("password_project_card"),
                                                            canSetGroupCover = passwords.size > 1,
                                                            isInExpandedGroup = true, // We are inside the expanded container
                                                            isSingleCard = false,
                                                            iconCardsEnabled = iconCardsEnabled,
                                                            unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
                                                            passwordCardDisplayMode = passwordCardDisplayMode,
                                                            passwordCardDisplayFields = passwordCardDisplayFields,
                                                            showAuthenticator = showAuthenticator,
                                                            hideOtherContentWhenAuthenticator = hideOtherContentWhenAuthenticator,
                                                            totpTimeOffsetSeconds = totpTimeOffsetSeconds,
                                                            smoothAuthenticatorProgress = smoothAuthenticatorProgress,
                                                            decryptAuthenticatorKey = decryptAuthenticatorKey,
                                                            enableSharedBounds = enableSharedBounds
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Expanded state edge zones: only these non-card areas collapse the stack.
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .height(edgeHitHeight)
                                            .then(edgeTapModifier)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(edgeHitHeight)
                                            .then(edgeTapModifier)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .width(edgeHitWidth)
                                            .fillMaxHeight()
                                            .then(edgeTapModifier)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(edgeHitWidth)
                                            .fillMaxHeight()
                                            .then(edgeTapModifier)
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

internal data class PasswordStackSummary(
    val isMergedPasswordCard: Boolean,
    val isGroupFavorited: Boolean,
    val hasGroupCover: Boolean
)

@Composable
private fun AnimatedStackCard(
    motion: PasswordStackMotion,
    modifier: Modifier,
    colors: CardColors,
    content: @Composable ColumnScope.() -> Unit
) {
    // Read animated decoration in the drawing phase. Passing a new elevation to
    // Card on every frame also starts Material's own elevation animation.
    Card(
        modifier = modifier.graphicsLayer {
            val p = motion.spatialProgress().coerceIn(0f, 1f)
            shape = RoundedCornerShape(lerp(14.dp, 16.dp, p))
            shadowElevation = lerp(6.dp, 4.dp, p).toPx()
            clip = true
        },
        shape = RectangleShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = colors,
        content = content
    )
}

internal fun summarizePasswordStack(
    passwords: List<takagi.ru.monica.data.PasswordEntry>
): PasswordStackSummary {
    val leadPassword = passwords.firstOrNull()
        ?: return PasswordStackSummary(
            isMergedPasswordCard = false,
            isGroupFavorited = false,
            hasGroupCover = false
        )
    val leadInfoKey = if (passwords.size > 1) getPasswordInfoKey(leadPassword) else null
    var isMergedPasswordCard = passwords.size > 1
    var isGroupFavorited = true
    var hasGroupCover = false

    passwords.forEachIndexed { index, password ->
        isGroupFavorited = isGroupFavorited && password.isFavorite
        hasGroupCover = hasGroupCover || password.isGroupCover
        if (
            index > 0 &&
            isMergedPasswordCard &&
            getPasswordInfoKey(password) != leadInfoKey
        ) {
            isMergedPasswordCard = false
        }
    }

    return PasswordStackSummary(
        isMergedPasswordCard = isMergedPasswordCard,
        isGroupFavorited = isGroupFavorited,
        hasGroupCover = hasGroupCover
    )
}
