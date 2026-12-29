@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.password

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

internal val PasswordActionEndInset = 20.dp
internal val PasswordActionSize = 36.dp
private val CapabilityBadgeShape = RoundedCornerShape(7.dp)

/** Favorites, disclosure and selection have the same logical end column, including in RTL. */
@Composable
internal fun PasswordCardEndAction(
    selecting: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    browseAction: @Composable () -> Unit,
) {
    val slot = Modifier.size(PasswordActionSize)
    Box(
        modifier = if (selecting) slot.toggleable(
            value = checked,
            role = Role.Checkbox,
            interactionSource = null,
            indication = ripple(bounded = false, radius = 24.dp),
            onValueChange = { onToggle() },
        ) else slot,
        contentAlignment = Alignment.Center,
    ) {
        // The slot owns the action, so the glyph needs no second interactive layout.
        if (selecting) Checkbox(checked = checked, onCheckedChange = null)
        else browseAction()
    }
}

@Composable
internal fun PasswordKeePassSourceIcon(
    modifier: Modifier = Modifier,
) {
    Icon(
        imageVector = Icons.Rounded.VpnKey,
        contentDescription = stringResource(R.string.filter_keepass),
        tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
        modifier = modifier.size(16.dp),
    )
}

@Composable
internal fun PasswordCapabilityBadge(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CapabilityBadgeShape,
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier
                .size(width = 24.dp, height = 22.dp)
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
    } else {
        Surface(
            shape = CapabilityBadgeShape,
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier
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
}

@Composable
internal fun PasswordFavoriteButton(
    favorite: Boolean,
    label: String,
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
        modifier = modifier
            .size(PasswordActionSize)
            .semantics {
                contentDescription = label
                selected = favorite
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Most rows never change favorite state. Only mount the transition while it is needed.
            val state = remember(motionOn) { MutableTransitionState(favorite) }
            if (!motionOn || (state.isIdle && state.currentState == favorite)) {
                FavoriteGlyph(favorite)
            } else {
                state.targetState = favorite
                rememberTransition(state, label = "favBtnIcon").AnimatedContent(
                    transitionSpec = {
                        (scaleIn(motion.fastSpatialSpec(), initialScale = 0.68f) +
                            fadeIn(motion.fastEffectsSpec()))
                            .togetherWith(
                                scaleOut(motion.fastSpatialSpec(), targetScale = 0.68f) +
                                    fadeOut(motion.fastEffectsSpec()),
                            )
                    },
                ) { FavoriteGlyph(it) }
            }
        }
    }
}

@Composable
private fun FavoriteGlyph(favorite: Boolean) {
    Icon(
        imageVector = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        contentDescription = null,
        modifier = Modifier.size(19.dp),
    )
}
