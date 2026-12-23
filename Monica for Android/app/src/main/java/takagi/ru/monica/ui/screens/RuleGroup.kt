@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.components.MonicaExpandableContent
import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@Composable
internal fun RuleGroup(
    index: Int,
    total: Int,
    expanded: Boolean,
    count: Int,
    onToggle: () -> Unit,
    identity: @Composable RowScope.() -> Unit,
    fields: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val motion = remember { MotionScheme.expressive() }
    val motionOn = LocalExpansionAnimationsEnabled.current &&
        LocalApprovalMotionEnabled.current &&
        ValueAnimator.areAnimatorsEnabled()

    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()

    val cardColor by animateColorAsState(
        targetValue = if (expanded) {
            lerp(cs.surfaceContainer, cs.secondaryContainer, 0.34f)
        } else {
            cs.surfaceContainer
        },
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "ruleGroupBg",
    )

    // Keep outer group corners invariant across expand/collapse transitions.
    Surface(
        shape = settingsSectionItemShape(index, total),
        color = cardColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = headerInteraction,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = onToggle,
                    )
                    .heightIn(min = 56.dp)
                    .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                identity()
                RuleExpandCapsule(
                    count = count,
                    expanded = expanded,
                    pressed = headerPressed,
                    motionOn = motionOn,
                    motion = motion,
                )
            }

            MonicaExpandableContent(expanded = expanded) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        content = fields,
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleExpandCapsule(
    count: Int,
    expanded: Boolean,
    pressed: Boolean,
    motionOn: Boolean,
    motion: MotionScheme,
) {
    val cs = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 8.dp
            expanded -> 16.dp
            else -> 11.dp
        },
        animationSpec = if (motionOn) motion.fastSpatialSpec() else snap(),
        label = "ruleCapsuleCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (expanded) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "ruleCapsuleBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (expanded) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = if (motionOn) motion.fastEffectsSpec() else snap(),
        label = "ruleCapsuleFg",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motionOn) motion.fastSpatialSpec() else snap(),
        label = "ruleCapsuleChevron",
    )

    Surface(
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AnimatedContent(
                targetState = count,
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    if (!motionOn) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val dir = if (targetState >= initialState) -1 else 1
                        (slideInVertically(motion.fastSpatialSpec()) { dir * it / 2 } +
                            fadeIn(motion.fastEffectsSpec()))
                            .togetherWith(
                                slideOutVertically(motion.fastSpatialSpec()) { -dir * it / 2 } +
                                    fadeOut(motion.fastEffectsSpec()),
                            )
                    }
                },
                label = "ruleGroupCount",
            ) { value ->
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }
    }
}
