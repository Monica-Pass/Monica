@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.screens

import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.ui.haptic.hapticClick
import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import kotlinx.coroutines.delay
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize

@Composable
internal fun HistoryVersionCard(
    entry: PasswordHistoryEntry,
    formattedTime: String,
    isLatest: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    revealed: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val motionOn = LocalExpansionAnimationsEnabled.current && LocalApprovalMotionEnabled.current && ValueAnimator.areAnimatorsEnabled()
    var copied by remember(entry.id) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    val cornerSpec = if (motionOn) motion.defaultSpatialSpec<Dp>() else snap()
    val colorSpec = if (motionOn) motion.fastEffectsSpec<Color>() else snap()

    val topRadius by animateDpAsState(
        targetValue = if (isFirst) 22.dp else 6.dp,
        animationSpec = cornerSpec,
        label = "histTopR",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (isLast) 22.dp else 6.dp,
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
                        enabled = entry.password.isNotEmpty(),
                        role = Role.Button,
                        onClick = onToggleReveal,
                    )
                    .padding(vertical = 2.dp)
                    .testTag("history_password_${entry.id}"),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLatest) {
                        val latest = stringResource(R.string.password_history_latest)
                        Text(latest, style = MaterialTheme.typography.labelSmall, color = cs.primary,
                            modifier = Modifier.testTag("history_latest_badge"))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLatest) cs.primary else cs.onSurfaceVariant,
                    )
                }
                if (entry.password.isEmpty()) {
                    Text(stringResource(R.string.password_history_unavailable), style = MaterialTheme.typography.bodySmall)
                } else {
                    PasswordValueText(entry.password, revealed)
                }
            }
            if (entry.password.isNotEmpty()) {
                CompactRevealButton(revealed, motionOn, motion, hapticClick(onToggleReveal),
                    Modifier.testTag("history_toggle_${entry.id}"))
                CompactCopyPillButton(copied, motionOn, motion, hapticClick {
                    onCopy()
                    copied = true
                }, Modifier.testTag("history_copy_${entry.id}"))
            }
            IconButton(onClick = onRequestDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete), Modifier.size(19.dp), tint = cs.error)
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
    val desc = stringResource(if (revealed) R.string.hide else R.string.show)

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
    val desc = stringResource(if (copied) R.string.password_copied else R.string.copy)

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
