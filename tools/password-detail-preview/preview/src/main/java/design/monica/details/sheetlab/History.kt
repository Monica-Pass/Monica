@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.sheetlab

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalMorphingBadge
import design.monica.details.approvaldesign.ApprovalShapedBadge
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import kotlinx.coroutines.delay
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Immutable
private data class PasswordVersion(
    val id: String,
    val password: String,
    val modifiedAt: LocalDateTime,
)

private const val CURRENT_PASSWORD_ID = "current"
private const val CURRENT_PASSWORD_VALUE = "N7\$kQ9!vM2#xR4&pL8@w"
private val CURRENT_MODIFIED_AT: LocalDateTime = LocalDateTime.of(2026, 12, 20, 14, 35)

private val INITIAL_HISTORY = listOf(
    PasswordVersion(
        id = "v5",
        password = "W4@tB9#mK2\$pV6!nH8&z",
        modifiedAt = LocalDateTime.of(2026, 12, 12, 21, 18),
    ),
    PasswordVersion(
        id = "v4",
        password = "Tr9#mK2\$vP7!xQ4&nR8@wJ5^cL3*fD6%bS1+hY9=gE4~uA2?zW7",
        modifiedAt = LocalDateTime.of(2026, 10, 3, 9, 42),
    ),
    PasswordVersion(
        id = "v3",
        password = "cR8!qM3#kT5\$vN2@pX7",
        modifiedAt = LocalDateTime.of(2026, 7, 19, 16, 5),
    ),
    PasswordVersion(
        id = "v2",
        password = "aurora-velvet-harbor-quartz-7419-cobalt-meadow-prism",
        modifiedAt = LocalDateTime.of(2026, 4, 8, 11, 27),
    ),
    PasswordVersion(
        id = "v1",
        password = "P6\$nL2!wK9@mB4#v",
        modifiedAt = LocalDateTime.of(2026, 1, 14, 8, 50),
    ),
)

@Composable
internal fun HistoryDemo(back: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val motion = remember { MotionScheme.expressive() }
    val motionOn = LocalExpansionAnimationsEnabled.current &&
        LocalApprovalMotionEnabled.current &&
        ValueAnimator.areAnimatorsEnabled()
    val locale = LocalResources.current.configuration.locales[0]
    val dateTimeFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
    }

    var versions by remember { mutableStateOf(INITIAL_HISTORY) }
    var currentRevealed by remember { mutableStateOf(false) }
    var revealedIds by remember { mutableStateOf(emptySet<String>()) }
    var copiedId by remember { mutableStateOf<String?>(null) }
    var copySequence by remember { mutableStateOf(0) }
    var pendingDelete by remember { mutableStateOf<PasswordVersion?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(copiedId, copySequence) {
        if (copiedId != null) {
            delay(1800L)
            copiedId = null
        }
    }

    fun triggerCopy(id: String) {
        copiedId = id
        copySequence++
    }

    fun toggleVersion(id: String) {
        revealedIds = if (id in revealedIds) revealedIds - id else revealedIds + id
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.surface)
            .safeDrawingPadding()
            .testTag("history_screen"),
    ) {
        DetailCompactTopBar(
            title = "GitHub",
            account = "alex@studio.dev",
            onBack = back,
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        ) {
            item(key = "current_credential") {
                CurrentCredentialCard(
                    password = CURRENT_PASSWORD_VALUE,
                    lastModifiedFormatted = remember(dateTimeFormatter) {
                        dateTimeFormatter.format(CURRENT_MODIFIED_AT)
                    },
                    revealed = currentRevealed,
                    copied = copiedId == CURRENT_PASSWORD_ID,
                    motionOn = motionOn,
                    motion = motion,
                    onToggleReveal = { currentRevealed = !currentRevealed },
                    onCopy = { triggerCopy(CURRENT_PASSWORD_ID) },
                )
            }

            item(key = "history_header") {
                Spacer(Modifier.height(6.dp))
                HistorySectionHeader(
                    count = versions.size,
                    anyRevealed = revealedIds.isNotEmpty(),
                    motionOn = motionOn,
                    motion = motion,
                    onClearClick = { showClearConfirm = true },
                )
            }

            if (versions.isEmpty()) {
                item(key = "history_empty") {
                    HistoryEmptyCard(
                        modifier = Modifier.animateItem(
                            fadeInSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
                            placementSpec = if (motionOn) {
                                spring(dampingRatio = 0.86f, stiffness = 440f)
                            } else {
                                snap()
                            },
                            fadeOutSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
                        ),
                    )
                }
            } else {
                itemsIndexed(versions, key = { _, entry -> entry.id }) { index, entry ->
                    val isFirst = index == 0
                    val isLast = index == versions.lastIndex
                    val isRevealed = entry.id in revealedIds
                    val isCopied = copiedId == entry.id
                    val formattedTime = remember(entry.modifiedAt, dateTimeFormatter) {
                        dateTimeFormatter.format(entry.modifiedAt)
                    }

                    HistoryVersionCard(
                        entry = entry,
                        formattedTime = formattedTime,
                        isLatest = isFirst,
                        isFirst = isFirst,
                        isLast = isLast,
                        revealed = isRevealed,
                        copied = isCopied,
                        motionOn = motionOn,
                        motion = motion,
                        onToggleReveal = { toggleVersion(entry.id) },
                        onCopy = { triggerCopy(entry.id) },
                        onRequestDelete = { pendingDelete = entry },
                        modifier = Modifier
                            .padding(bottom = if (isLast) 0.dp else 2.dp)
                            .animateItem(
                                fadeInSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
                                placementSpec = if (motionOn) {
                                    spring<IntOffset>(dampingRatio = 0.86f, stiffness = 440f)
                                } else {
                                    snap()
                                },
                                fadeOutSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
                            ),
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        val formattedTime = remember(target.modifiedAt, dateTimeFormatter) {
            dateTimeFormatter.format(target.modifiedAt)
        }
        HistoryConfirmDialog(
            dialogTag = "history_delete_dialog",
            icon = Icons.Rounded.DeleteOutline,
            title = stringResource(R.string.hist_delete),
            message = stringResource(R.string.hist_delete_confirm),
            metaChip = formattedTime,
            confirmLabel = stringResource(R.string.hist_delete),
            cancelLabel = stringResource(R.string.hist_cancel),
            onDismiss = { pendingDelete = null },
            onConfirm = {
                versions = versions.filterNot { it.id == target.id }
                revealedIds = revealedIds - target.id
                if (copiedId == target.id) copiedId = null
                pendingDelete = null
            },
        )
    }

    if (showClearConfirm) {
        HistoryConfirmDialog(
            dialogTag = "history_clear_dialog",
            icon = Icons.Rounded.DeleteSweep,
            title = stringResource(R.string.hist_clear),
            message = stringResource(R.string.hist_clear_confirm),
            metaChip = null,
            confirmLabel = stringResource(R.string.hist_clear),
            cancelLabel = stringResource(R.string.hist_cancel),
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                versions = emptyList()
                revealedIds = emptySet()
                if (copiedId != CURRENT_PASSWORD_ID) copiedId = null
                showClearConfirm = false
            },
        )
    }
}

@Composable
private fun DetailCompactTopBar(
    title: String,
    account: String,
    onBack: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("history_back"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.hist_back),
            )
        }
        ApprovalShapedBadge(
            icon = Icons.Rounded.Code,
            polygon = MaterialShapes.Cookie9Sided,
            containerColor = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            size = 38.dp,
            iconSize = 19.dp,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "\u2066$account\u2069",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CurrentCredentialCard(
    password: String,
    lastModifiedFormatted: String,
    revealed: Boolean,
    copied: Boolean,
    motionOn: Boolean,
    motion: MotionScheme,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val cardColor by animateColorAsState(
        targetValue = if (revealed) lerp(cs.surfaceContainerLow, cs.primaryContainer, 0.24f) else cs.surfaceContainerLow,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "currentCardBg",
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_current_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateMonicaContentSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(if (revealed) R.string.hist_hide else R.string.hist_show),
                            onClick = onToggleReveal,
                        )
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    PasswordValueText(
                        password = password,
                        revealed = revealed,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactRevealButton(
                        revealed = revealed,
                        motionOn = motionOn,
                        motion = motion,
                        onClick = onToggleReveal,
                        modifier = Modifier.testTag("history_current_toggle"),
                    )
                    CompactCopyPillButton(
                        copied = copied,
                        motionOn = motionOn,
                        motion = motion,
                        onClick = onCopy,
                        modifier = Modifier.testTag("history_current_copy"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "${stringResource(R.string.hist_last_modified)} · $lastModifiedFormatted",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HistorySectionHeader(
    count: Int,
    anyRevealed: Boolean,
    motionOn: Boolean,
    motion: MotionScheme,
    onClearClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .testTag("history_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ApprovalMorphingBadge(
            icon = Icons.Rounded.History,
            active = anyRevealed,
            inactivePolygon = MaterialShapes.Cookie9Sided,
            activePolygon = MaterialShapes.Clover4Leaf,
            activeContainer = cs.primaryContainer,
            activeContent = cs.onPrimaryContainer,
            inactiveContainer = cs.secondaryContainer,
            inactiveContent = cs.onSecondaryContainer,
            size = 34.dp,
            iconSize = 18.dp,
        )

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.hist_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .semantics { heading() },
            )
            AnimatedVisibility(
                visible = count > 0,
                enter = if (motionOn) {
                    scaleIn(motion.fastSpatialSpec(), initialScale = 0.72f) + fadeIn(motion.fastEffectsSpec())
                } else {
                    EnterTransition.None
                },
                exit = if (motionOn) {
                    scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec())
                } else {
                    ExitTransition.None
                },
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.secondaryContainer,
                    contentColor = cs.onSecondaryContainer,
                    modifier = Modifier.testTag("history_count"),
                ) {
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = {
                            if (!motionOn) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                (slideInVertically(motion.fastSpatialSpec()) { -it / 2 } + fadeIn(motion.fastEffectsSpec()))
                                    .togetherWith(
                                        slideOutVertically(motion.fastSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec()),
                                    )
                            }
                        },
                        label = "historyCountRoll",
                    ) { value ->
                        Text(
                            text = value.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = count > 0,
            enter = if (motionOn) {
                scaleIn(motion.fastSpatialSpec(), initialScale = 0.85f) + fadeIn(motion.fastEffectsSpec())
            } else {
                EnterTransition.None
            },
            exit = if (motionOn) {
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.85f) + fadeOut(motion.fastEffectsSpec())
            } else {
                ExitTransition.None
            },
        ) {
            IconButton(onClick = onClearClick, modifier = Modifier.testTag("history_clear")) {
                Icon(Icons.Rounded.DeleteSweep, stringResource(R.string.hist_clear),
                    modifier = Modifier.size(21.dp), tint = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HistoryVersionCard(
    entry: PasswordVersion,
    formattedTime: String,
    isLatest: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    revealed: Boolean,
    copied: Boolean,
    motionOn: Boolean,
    motion: MotionScheme,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var menuExpanded by remember { mutableStateOf(false) }

    val cornerSpec = if (motionOn) motion.defaultSpatialSpec<Dp>() else snap()
    val colorSpec = if (motionOn) motion.fastEffectsSpec<Color>() else snap()

    val topRadius by animateDpAsState(
        targetValue = when {
            isFirst -> 22.dp
            revealed -> 16.dp
            else -> 6.dp
        },
        animationSpec = cornerSpec,
        label = "histTopR",
    )
    val bottomRadius by animateDpAsState(
        targetValue = when {
            isLast -> 22.dp
            revealed -> 16.dp
            else -> 6.dp
        },
        animationSpec = cornerSpec,
        label = "histBotR",
    )
    val cardColor by animateColorAsState(
        targetValue = when {
            copied -> lerp(cs.surfaceContainer, cs.primaryContainer, 0.28f)
            revealed -> lerp(cs.surfaceContainer, cs.secondaryContainer, 0.36f)
            else -> cs.surfaceContainer
        },
        animationSpec = colorSpec,
        label = "histCardBg",
    )

    val shape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )

    Surface(
        shape = shape,
        color = cardColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_item_${entry.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().animateMonicaContentSize()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(if (revealed) R.string.hist_hide else R.string.hist_show),
                        onClick = onToggleReveal,
                    )
                    .padding(vertical = 2.dp)
                    .testTag("history_password_${entry.id}"),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLatest) {
                        val latest = stringResource(R.string.hist_latest)
                        Box(Modifier.size(7.dp).background(cs.primary, CircleShape)
                            .semantics { contentDescription = latest }.testTag("history_latest_badge"))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLatest) cs.primary else cs.onSurfaceVariant,
                    )
                }
                PasswordValueText(entry.password, revealed)
            }
            CompactRevealButton(
                revealed = revealed,
                motionOn = motionOn,
                motion = motion,
                onClick = onToggleReveal,
                modifier = Modifier.testTag("history_toggle_${entry.id}"),
            )
            CompactCopyPillButton(
                copied = copied,
                motionOn = motionOn,
                motion = motion,
                onClick = onCopy,
                modifier = Modifier.testTag("history_copy_${entry.id}"),
            )
            Box {
                val moreLabel = stringResource(R.string.hist_more)
                Surface(
                    onClick = { menuExpanded = true },
                    shape = CircleShape,
                    color = Color.Transparent,
                    contentColor = cs.onSurfaceVariant,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("history_more_${entry.id}")
                        .semantics { contentDescription = moreLabel },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = cs.surfaceContainerHigh,
                    modifier = Modifier.semantics { testTagsAsResourceId = true },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.hist_delete),
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = cs.error,
                                modifier = Modifier.size(19.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRequestDelete()
                        },
                        modifier = Modifier.testTag("history_delete_${entry.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordValueText(
    password: String,
    revealed: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    // Only the outer card animates its size. Never keep the outgoing plaintext composed.
    if (revealed) {
        val styledPassword = remember(password, cs.onSurface, cs.primary, cs.tertiary) {
            buildSyntaxColoredPassword(password, cs.onSurface, cs.primary, cs.tertiary)
        }
        Text(
            text = styledPassword,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                textDirection = TextDirection.Ltr,
                lineHeight = 20.sp,
            ),
            softWrap = true,
        )
    } else {
        Text(
            text = "\u2066••••••••••••\u2069",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                textDirection = TextDirection.Ltr,
                letterSpacing = 1.6.sp,
            ),
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

private fun buildSyntaxColoredPassword(
    password: String,
    letterColor: Color,
    digitColor: Color,
    symbolColor: Color,
): AnnotatedString = buildAnnotatedString {
    append('\u2066')
    password.forEach { ch ->
        when {
            ch.isDigit() -> withStyle(SpanStyle(color = digitColor, fontWeight = FontWeight.Medium)) {
                append(ch)
            }
            ch.isLetter() -> withStyle(SpanStyle(color = letterColor)) {
                append(ch)
            }
            else -> withStyle(SpanStyle(color = symbolColor, fontWeight = FontWeight.SemiBold)) {
                append(ch)
            }
        }
    }
    append('\u2069')
}

@Composable
private fun CompactRevealButton(
    revealed: Boolean,
    motionOn: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 8.dp
            revealed -> 17.dp
            else -> 11.dp
        },
        animationSpec = if (motionOn) motion.fastSpatialSpec() else snap(),
        label = "revealBtnCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (revealed) cs.secondaryContainer else cs.surfaceContainerHigh,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "revealBtnBg",
    )
    val fg by animateColorAsState(
        targetValue = if (revealed) cs.onSecondaryContainer else cs.onSurfaceVariant,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "revealBtnFg",
    )
    val desc = stringResource(if (revealed) R.string.hist_hide else R.string.hist_show)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg,
        modifier = modifier
            .size(34.dp)
            .semantics { contentDescription = desc },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = revealed,
                transitionSpec = {
                    if (!motionOn) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (scaleIn(motion.fastSpatialSpec(), initialScale = 0.72f) + fadeIn(motion.fastEffectsSpec()))
                            .togetherWith(
                                scaleOut(motion.fastSpatialSpec(), targetScale = 0.72f) + fadeOut(motion.fastEffectsSpec()),
                            )
                    }
                },
                label = "revealBtnIcon",
            ) { shown ->
                Icon(
                    imageVector = if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun CompactCopyPillButton(
    copied: Boolean,
    motionOn: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 8.dp
            copied -> 17.dp
            else -> 11.dp
        },
        animationSpec = if (motionOn) motion.fastSpatialSpec() else snap(),
        label = "copyBtnCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (copied) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "copyBtnBg",
    )
    val fg by animateColorAsState(
        targetValue = if (copied) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "copyBtnFg",
    )
    val desc = stringResource(if (copied) R.string.hist_copied else R.string.hist_copy)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg,
        modifier = modifier
            .size(34.dp)
            .semantics {
                contentDescription = desc
                if (copied) liveRegion = LiveRegionMode.Polite
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = {
                    if (!motionOn) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (scaleIn(motion.fastSpatialSpec(), initialScale = 0.68f) + fadeIn(motion.fastEffectsSpec()))
                            .togetherWith(
                                scaleOut(motion.fastSpatialSpec(), targetScale = 0.68f) + fadeOut(motion.fastEffectsSpec()),
                            )
                    }
                },
                label = "copyBtnIcon",
            ) { isCopied ->
                Icon(
                    imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }

        }
    }
}

@Composable
private fun HistoryEmptyCard(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_empty"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = MaterialShapes.SoftBurst.toShape(),
                color = cs.surfaceContainerHigh,
                contentColor = cs.primary,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.hist_empty),
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HistoryConfirmDialog(
    dialogTag: String,
    icon: ImageVector,
    title: String,
    message: String,
    metaChip: String?,
    confirmLabel: String,
    cancelLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .semantics { testTagsAsResourceId = true }
            .testTag(dialogTag),
        containerColor = cs.surfaceContainerHigh,
        shape = RoundedCornerShape(26.dp),
        icon = {
            ApprovalShapedBadge(
                icon = icon,
                polygon = MaterialShapes.Cookie7Sided,
                containerColor = cs.errorContainer,
                contentColor = cs.onErrorContainer,
                size = 44.dp,
                iconSize = 22.dp,
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
                if (metaChip != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerHighest,
                        contentColor = cs.onSurfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = metaChip,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("history_dialog_cancel"),
            ) {
                Text(cancelLabel)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.error,
                    contentColor = cs.onError,
                ),
                modifier = Modifier.testTag("history_dialog_confirm"),
            ) {
                Text(confirmLabel)
            }
        },
    )
}
