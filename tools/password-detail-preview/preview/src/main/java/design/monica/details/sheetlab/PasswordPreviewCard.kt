@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package design.monica.details.sheetlab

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
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import design.monica.details.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import design.monica.details.approvaldesign.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.animateMonicaContentSize
import java.util.Locale

private const val MAX_COLLAPSED_TAGS = 2
private val CARD_SHAPE = RoundedCornerShape(14.dp)
private val AVATAR_SHAPE = RoundedCornerShape(12.dp)
private val TAG_SHAPE = RoundedCornerShape(8.dp)
private val BADGE_SHAPE = RoundedCornerShape(7.dp)

@Immutable
private data class SoftTone(
    val container: Color,
    val content: Color,
)

private val LIGHT_SOFT_TONES = listOf(
    SoftTone(Color(0xFFFCE4EC), Color(0xFF8C2D4F)), // Rose
    SoftTone(Color(0xFFFFE8D8), Color(0xFF8A421C)), // Peach
    SoftTone(Color(0xFFFFF0C6), Color(0xFF735100)), // Amber
    SoftTone(Color(0xFFDDF3E4), Color(0xFF1F5D3A)), // Sage
    SoftTone(Color(0xFFD6F1EE), Color(0xFF155C57)), // Teal
    SoftTone(Color(0xFFD8ECFF), Color(0xFF1A527A)), // Sky
    SoftTone(Color(0xFFE0EAFF), Color(0xFF28488A)), // Cobalt
    SoftTone(Color(0xFFE6E2FF), Color(0xFF423A8C)), // Periwinkle
    SoftTone(Color(0xFFF0E1FF), Color(0xFF60328A)), // Lavender
    SoftTone(Color(0xFFF9DFF0), Color(0xFF7D2E64)), // Plum
)

private val DARK_SOFT_TONES = listOf(
    SoftTone(Color(0xFF4B2634), Color(0xFFFFC2D4)), // Rose
    SoftTone(Color(0xFF4C301F), Color(0xFFFFCBA8)), // Peach
    SoftTone(Color(0xFF463718), Color(0xFFFCE09B)), // Amber
    SoftTone(Color(0xFF1F3D2C), Color(0xFFAEE8C2)), // Sage
    SoftTone(Color(0xFF1B3B39), Color(0xFFA2E6DF)), // Teal
    SoftTone(Color(0xFF1E374C), Color(0xFFB0DAFF)), // Sky
    SoftTone(Color(0xFF243353), Color(0xFFBDD0FF)), // Cobalt
    SoftTone(Color(0xFF312C53), Color(0xFFCCC4FF)), // Periwinkle
    SoftTone(Color(0xFF3F2A53), Color(0xFFE0C4FF)), // Lavender
    SoftTone(Color(0xFF4A2740), Color(0xFFF7BEE2)), // Plum
)

@Composable
internal fun PasswordPreviewCard(
    title: String,
    username: String?,
    tags: List<String>,
    icon: ImageVector?,
    passkey: Boolean,
    otp: Boolean,
    favorite: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onFavorite: () -> Unit,
    favoriteLabel: String,
    keyLabel: String,
    otpLabel: String,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    checked: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    inGroup: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val motion = remember { MotionScheme.expressive() }
    val motionOn = LocalExpansionAnimationsEnabled.current &&
        LocalApprovalMotionEnabled.current &&
        ValueAnimator.areAnimatorsEnabled()

    val cleanTags = remember(tags) { tags.map { it.trim() }.filter { it.isNotEmpty() } }
    val cleanUsername = remember(username) { username?.trim()?.takeIf { it.isNotEmpty() } }
    val isDark = cs.surface.luminance() < 0.5f

    val shape = if (inGroup) RoundedCornerShape(12.dp) else CARD_SHAPE
    val cardColor by animateColorAsState(
        targetValue = if (checked) cs.secondaryContainer else if (expanded && cleanTags.isNotEmpty()) {
            lerp(cs.surfaceContainer, cs.secondaryContainer, 0.22f)
        } else {
            cs.surfaceContainer
        },
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "passwordCardBg",
    )

    // Keep outer corners strictly stable and animate height on one inner container only.
    Surface(
        shape = shape,
        color = cardColor,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onLongClick = onLongClick,
                enabled = selecting || onLongClick != null || cleanTags.size > 1,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                role = Role.Button,
                onClick = onToggle,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateMonicaContentSize()
                .padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LeadingIdentityBadge(
                    title = title,
                    icon = icon,
                    colorScheme = cs,
                    isDark = isDark,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (passkey) {
                            CapabilityBadge(
                                icon = Icons.Rounded.Key,
                                label = keyLabel,
                                containerColor = Color.Transparent,
                                contentColor = cs.onSurfaceVariant,
                            )
                        }
                        if (otp) {
                            CapabilityBadge(
                                icon = Icons.Rounded.VerifiedUser,
                                label = otpLabel,
                                containerColor = Color.Transparent,
                                contentColor = cs.onSurfaceVariant,
                            )
                        }
                    }

                    if (cleanUsername != null) {
                        Text(
                            text = "\u2066$cleanUsername\u2069",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (selecting) {
                    Checkbox(checked, onCheckedChange = null, modifier = Modifier.size(40.dp))
                } else FavoriteButton(
                    favorite = favorite,
                    label = favoriteLabel,
                    motionOn = motionOn,
                    motion = motion,
                    onClick = onFavorite,
                )
            }

            if (cleanTags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp, end = 4.dp),
                ) {
                    if (expanded) {
                        ExpandedTagFlow(
                            tags = cleanTags,
                            colorScheme = cs,
                            isDark = isDark,
                            showCollapse = cleanTags.size > 1,
                            onCollapse = onToggle,
                        )
                    } else {
                        CollapsedTagStrip(
                            tags = cleanTags,
                            maxVisible = MAX_COLLAPSED_TAGS,
                            colorScheme = cs,
                            isDark = isDark,
                            onExpand = onToggle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeadingIdentityBadge(
    title: String,
    icon: ImageVector?,
    colorScheme: ColorScheme,
    isDark: Boolean,
) {
    val tone = remember(title, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
        stableSoftTone(title, colorScheme, isDark)
    }
    val initial = remember(title) { extractInitial(title) }

    Surface(
        shape = AVATAR_SHAPE,
        color = tone.container,
        contentColor = tone.content,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun CapabilityBadge(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = BADGE_SHAPE,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .size(width = 22.dp, height = 20.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun FavoriteButton(
    favorite: Boolean,
    label: String,
    motionOn: Boolean,
    motion: MotionScheme,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 9.dp
            favorite -> 18.dp
            else -> 12.dp
        },
        animationSpec = if (motionOn) motion.fastSpatialSpec() else snap(),
        label = "favBtnCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (favorite) cs.primaryContainer else Color.Transparent,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "favBtnBg",
    )
    val fg by animateColorAsState(
        targetValue = if (favorite) cs.onPrimaryContainer else cs.onSurfaceVariant.copy(alpha = 0.62f),
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "favBtnFg",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg,
        modifier = Modifier
            .size(36.dp)
            .semantics {
                contentDescription = label
                selected = favorite
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = favorite,
                transitionSpec = {
                    if (!motionOn) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (scaleIn(motion.fastSpatialSpec(), initialScale = 0.68f) +
                            fadeIn(motion.fastEffectsSpec()))
                            .togetherWith(
                                scaleOut(motion.fastSpatialSpec(), targetScale = 0.68f) +
                                    fadeOut(motion.fastEffectsSpec()),
                            )
                    }
                },
                label = "favBtnIcon",
            ) { isFavorite ->
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpandedTagFlow(
    tags: List<String>,
    colorScheme: ColorScheme,
    isDark: Boolean,
    showCollapse: Boolean,
    onCollapse: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        tags.forEach { tag ->
            SoftTagPill(
                name = tag,
                colorScheme = colorScheme,
                isDark = isDark,
            )
        }
        if (showCollapse) {
            CollapseTagsPill(onClick = onCollapse)
        }
    }
}

@Composable
private fun CollapsedTagStrip(
    tags: List<String>,
    maxVisible: Int,
    colorScheme: ColorScheme,
    isDark: Boolean,
    onExpand: () -> Unit,
) {
    SubcomposeLayout(modifier = Modifier.fillMaxWidth()) { constraints ->
        val gapPx = 6.dp.roundToPx()
        val maxWidth = constraints.maxWidth
        val relaxed = constraints.copy(minWidth = 0, minHeight = 0)
        val candidateCount = minOf(tags.size, maxVisible)
        val tagConstraints = if (maxWidth == Constraints.Infinity) {
            relaxed
        } else {
            relaxed.copy(maxWidth = maxWidth)
        }

        val candidatePlaceables = List(candidateCount) { index ->
            subcompose("tag_$index") {
                SoftTagPill(
                    name = tags[index],
                    colorScheme = colorScheme,
                    isDark = isDark,
                )
            }.first().measure(tagConstraints)
        }

        val chosen = mutableListOf<Placeable>()

        if (maxWidth == Constraints.Infinity) {
            chosen.addAll(candidatePlaceables)
            if (tags.size > maxVisible) {
                val hidden = tags.size - maxVisible
                val badge = subcompose("overflow_$hidden") {
                    OverflowCountPill(count = hidden, onClick = onExpand)
                }.first().measure(relaxed)
                chosen.add(badge)
            }
        } else {
            val allCandidateWidth = candidatePlaceables.sumOf { it.width } +
                ((candidatePlaceables.size - 1).coerceAtLeast(0) * gapPx)
            if (tags.size == 1 || (tags.size <= maxVisible && allCandidateWidth <= maxWidth)) {
                chosen.addAll(candidatePlaceables)
            } else {
                val maxShownWithBadge = minOf(tags.size - 1, maxVisible)
                var placed = false
                var lastBadge: Placeable? = null

                for (shown in maxShownWithBadge downTo 1) {
                    val hidden = tags.size - shown
                    val badge = subcompose("overflow_$hidden") {
                        OverflowCountPill(count = hidden, onClick = onExpand)
                    }.first().measure(relaxed)
                    lastBadge = badge

                    val tagsWidth = (0 until shown).sumOf { candidatePlaceables[it].width } +
                        ((shown - 1).coerceAtLeast(0) * gapPx)
                    if (tagsWidth + gapPx + badge.width <= maxWidth) {
                        for (i in 0 until shown) chosen.add(candidatePlaceables[i])
                        chosen.add(badge)
                        placed = true
                        break
                    }
                }

                if (!placed) {
                    val badge = lastBadge ?: subcompose("overflow_fallback") {
                        OverflowCountPill(count = tags.size - 1, onClick = onExpand)
                    }.first().measure(relaxed)
                    val clampedWidth = (maxWidth - gapPx - badge.width).coerceAtLeast(0)
                    val clampedFirst = subcompose("tag_0_clamped") {
                        SoftTagPill(
                            name = tags[0],
                            colorScheme = colorScheme,
                            isDark = isDark,
                        )
                    }.first().measure(relaxed.copy(maxWidth = clampedWidth))
                    chosen.add(clampedFirst)
                    chosen.add(badge)
                }
            }
        }

        val rowHeight = chosen.maxOfOrNull { it.height } ?: 0
        val rowWidth = if (maxWidth == Constraints.Infinity) {
            chosen.sumOf { it.width } + ((chosen.size - 1).coerceAtLeast(0) * gapPx)
        } else {
            maxWidth
        }

        layout(rowWidth, rowHeight) {
            var x = 0
            chosen.forEach { placeable ->
                val y = (rowHeight - placeable.height) / 2
                placeable.placeRelative(x, y)
                x += placeable.width + gapPx
            }
        }
    }
}

@Composable
private fun SoftTagPill(
    name: String,
    colorScheme: ColorScheme,
    isDark: Boolean,
) {
    val tone = remember(name, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
        stableSoftTone(name, colorScheme, isDark)
    }
    Surface(
        shape = TAG_SHAPE,
        color = tone.container,
        contentColor = tone.content,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun OverflowCountPill(
    count: Int,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clip(TAG_SHAPE).clickable(onClick = onClick),
        shape = TAG_SHAPE,
        color = cs.surfaceContainerHighest,
        contentColor = cs.onSurfaceVariant,
    ) {
        Text(
            text = "\u2066+$count\u2069",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CollapseTagsPill(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clip(TAG_SHAPE).clickable(onClick = onClick),
        shape = TAG_SHAPE,
        color = cs.surfaceContainerHighest,
        contentColor = cs.onSurfaceVariant,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.pc_collapse),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

private fun stableSoftTone(
    name: String,
    colorScheme: ColorScheme,
    isDark: Boolean,
): SoftTone {
    val normalized = name.trim().lowercase(Locale.ROOT)
    val palette = if (isDark) DARK_SOFT_TONES else LIGHT_SOFT_TONES
    val raw = palette[(fnv1a32(normalized).toUInt() % palette.size.toUInt()).toInt()]
    val surfaceAnchor = if (isDark) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainer
    return SoftTone(
        container = lerp(raw.container, surfaceAnchor, if (isDark) 0.16f else 0.14f),
        content = raw.content,
    )
}

private fun fnv1a32(value: String): Int {
    var hash = 0x811c9dc5.toInt()
    for (i in value.indices) {
        hash = hash xor value[i].code
        hash *= 0x01000193
    }
    return hash
}

private fun extractInitial(title: String): String {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return "?"
    val cp = trimmed.codePointAt(0)
    return String(Character.toChars(cp)).uppercase(Locale.ROOT)
}
