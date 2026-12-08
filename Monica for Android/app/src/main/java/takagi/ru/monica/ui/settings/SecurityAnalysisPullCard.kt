package takagi.ru.monica.ui.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

internal val SecurityAnalysisPullTriggerDistance = 72.dp
internal val SecurityAnalysisPullMaxDistance = 112.dp

internal fun calculateSecurityAnalysisPullProgress(
    currentOffset: Float,
    triggerDistance: Float
): Float {
    if (triggerDistance <= 0f) return 0f
    return (currentOffset / triggerDistance).coerceIn(0f, 1f)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecurityAnalysisPullCard(
    pullOffset: Float,
    triggerDistance: Float,
    isArmed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val compactLayout = LocalDensity.current.fontScale >= 1.35f
    val motionEnabled = localExpressiveMotionEnabled()

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val progress = calculateSecurityAnalysisPullProgress(
        currentOffset = pullOffset,
        triggerDistance = triggerDistance
    )
    val compactContentAlpha = (1f - progress * 1.8f).coerceIn(0f, 1f)
    val expandedContentAlpha = ((progress - 0.18f) / 0.82f).coerceIn(0f, 1f)
    val compactHeight = 88.dp
    val expandedHeight = 236.dp
    val cardHeight = compactHeight + (expandedHeight - compactHeight) * progress

    val restingCornerRadius by animateDpAsState(
        targetValue = if (isPressed && motionEnabled) 22.dp else 28.dp,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.72f, stiffness = 550f) else snap(),
        label = "analysisCardCorner",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled && progress <= 0.001f) 0.985f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.75f, stiffness = 600f) else snap(),
        label = "analysisCardScale",
    )
    val emblemRotation by animateFloatAsState(
        targetValue = if (isPressed && motionEnabled) 8f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.70f, stiffness = 520f) else snap(),
        label = "analysisEmblemRotation",
    )

    val cornerRadius = restingCornerRadius + 16.dp * progress
    val startContainer = lerp(
        colors.surfaceContainerHigh,
        colors.primaryContainer,
        progress
    )
    val restingEndContainer = lerp(
        colors.surfaceContainerHigh,
        colors.primaryContainer,
        if (isDark) 0.36f else 0.56f
    )
    val endContainer = lerp(restingEndContainer, colors.primaryContainer, progress)
    val gradientColors = if (isRtl) listOf(endContainer, startContainer) else listOf(startContainer, endContainer)
    val foregroundColor = lerp(
        colors.onSurface,
        colors.onPrimaryContainer,
        progress
    )

    val emblemShape = MaterialShapes.Sunny.toShape()
    val primaryBackdropShape = MaterialShapes.Clover4Leaf.toShape()
    val secondaryBackdropShape = MaterialShapes.Sunny.toShape()
    val rtlSign = if (isRtl) -1f else 1f

    val securityTitle = stringResource(R.string.security_analysis)
    val securityDescription = stringResource(R.string.security_analysis_description)
    val hintText = stringResource(
        if (isArmed) {
            R.string.security_analysis_pull_release
        } else {
            R.string.security_analysis_pull_hint
        }
    )

    Card(
        onClick = onOpen,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clearAndSetSemantics {
                contentDescription = "$securityTitle. $securityDescription. $hintText"
                role = Role.Button
                onClick(label = securityTitle) {
                    onOpen()
                    true
                }
            },
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = startContainer,
            contentColor = foregroundColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interactionSource
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = cardHeight)
                .background(Brush.horizontalGradient(gradientColors)),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            translationX = rtlSign * 24.dp.toPx()
                            translationY = 14.dp.toPx()
                            rotationZ = 14f * rtlSign
                        }
                        .size(116.dp)
                        .background(
                            color = colors.primary.copy(alpha = if (isDark) 0.14f else 0.08f),
                            shape = primaryBackdropShape,
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            translationX = rtlSign * (-46).dp.toPx()
                            translationY = (-18).dp.toPx()
                            rotationZ = -12f * rtlSign
                        }
                        .size(46.dp)
                        .background(
                            color = colors.secondary.copy(alpha = if (isDark) 0.12f else 0.07f),
                            shape = secondaryBackdropShape,
                        ),
                )
            }

            if (compactContentAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (compactLayout) 14.dp else 18.dp,
                            vertical = if (compactLayout) 16.dp else 18.dp,
                        )
                        .graphicsLayer {
                            alpha = compactContentAlpha
                            translationY = progress * -8.dp.toPx()
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .size(if (compactLayout) 46.dp else 52.dp)
                            .graphicsLayer { rotationZ = emblemRotation },
                        shape = emblemShape,
                        color = colors.primaryContainer,
                        contentColor = colors.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(if (compactLayout) 22.dp else 25.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(if (compactLayout) 12.dp else 14.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = securityTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = foregroundColor,
                        )
                        Text(
                            text = securityDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Surface(
                        modifier = Modifier.size(if (compactLayout) 30.dp else 34.dp),
                        shape = CircleShape,
                        color = colors.onSurface.copy(alpha = if (isDark) 0.10f else 0.07f),
                        contentColor = colors.onSurfaceVariant,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (progress > 0.01f) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .graphicsLayer {
                            alpha = expandedContentAlpha
                            val contentScale = 0.9f + 0.1f * progress
                            scaleX = contentScale
                            scaleY = contentScale
                            translationY = (1f - progress) * 18.dp.toPx()
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = emblemShape,
                        color = colors.primary.copy(alpha = 0.14f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = securityTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = foregroundColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            letterSpacing = 0.1.sp
                        ),
                        color = foregroundColor.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
