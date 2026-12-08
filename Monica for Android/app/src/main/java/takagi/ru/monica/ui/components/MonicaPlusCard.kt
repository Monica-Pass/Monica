package takagi.ru.monica.ui.components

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations

/**
 * Monica Plus入口卡片
 * 显示在设置或扩展页面顶部的Plus功能入口
 *
 * @param isPlusActivated Plus是否已激活
 * @param onClick 点击回调
 * @param modifier Modifier
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonicaPlusCard(
    isPlusActivated: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceAnimations = LocalReduceAnimations.current
    val compactLayout = LocalDensity.current.fontScale >= 1.35f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed && !reduceAnimations) 22.dp else 28.dp,
        animationSpec = if (reduceAnimations) snap() else spring(dampingRatio = 0.72f, stiffness = 550f),
        label = "monicaPlusCardCorner"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceAnimations) 0.985f else 1f,
        animationSpec = if (reduceAnimations) snap() else spring(dampingRatio = 0.75f, stiffness = 600f),
        label = "monicaPlusCardScale"
    )
    val emblemRotation by animateFloatAsState(
        targetValue = if (isPressed && !reduceAnimations) 10f else 0f,
        animationSpec = if (reduceAnimations) snap() else spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "monicaPlusEmblemRotation"
    )

    val startContainer = if (isPlusActivated) {
        lerp(colors.surfaceContainerHigh, colors.primaryContainer, if (isDark) 0.58f else 0.72f)
    } else {
        colors.primaryContainer
    }
    val endContainer = if (isPlusActivated) {
        lerp(colors.primaryContainer, colors.tertiaryContainer, 0.52f)
    } else {
        lerp(colors.primaryContainer, colors.tertiaryContainer, 0.72f)
    }
    val gradientColors = if (isRtl) {
        listOf(endContainer, startContainer)
    } else {
        listOf(startContainer, endContainer)
    }

    val emblemShape = if (isPlusActivated) {
        MaterialShapes.Sunny.toShape()
    } else {
        MaterialShapes.Cookie7Sided.toShape()
    }
    val primaryBackdropShape = if (isPlusActivated) {
        MaterialShapes.Sunny.toShape()
    } else {
        MaterialShapes.SoftBurst.toShape()
    }
    val secondaryBackdropShape = if (isPlusActivated) {
        MaterialShapes.Clover4Leaf.toShape()
    } else {
        MaterialShapes.Cookie6Sided.toShape()
    }

    val primaryBackdropTint = if (isPlusActivated) {
        colors.primary.copy(alpha = if (isDark) 0.14f else 0.09f)
    } else {
        colors.tertiary.copy(alpha = if (isDark) 0.18f else 0.12f)
    }
    val secondaryBackdropTint = if (isPlusActivated) {
        colors.tertiary.copy(alpha = if (isDark) 0.16f else 0.11f)
    } else {
        colors.primary.copy(alpha = if (isDark) 0.14f else 0.09f)
    }

    val horizontalPadding = if (compactLayout) 14.dp else 16.dp
    val verticalPadding = if (compactLayout) 16.dp else 18.dp
    val emblemSize = if (compactLayout) 46.dp else 52.dp
    val emblemIconSize = if (compactLayout) 22.dp else 25.dp
    val leadingGap = if (compactLayout) 12.dp else 14.dp
    val trailingDiscSize = if (compactLayout) 30.dp else 34.dp
    val trailingGap = 10.dp

    val titleText = stringResource(R.string.plus_title)
    val statusText = stringResource(
        if (isPlusActivated) R.string.plus_subtitle_active
        else R.string.plus_subtitle_inactive
    )

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = startContainer,
            contentColor = colors.onPrimaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interactionSource
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = Brush.horizontalGradient(colors = gradientColors))
        ) {
            // Expressive geometric backdrop clipped to the card without inflating height.
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 26.dp, y = 14.dp)
                        .size(if (isPlusActivated) 118.dp else 122.dp)
                        .graphicsLayer { rotationZ = if (isPlusActivated) 14f else -18f }
                        .background(color = primaryBackdropTint, shape = primaryBackdropShape)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-42).dp, y = (-18).dp)
                        .size(if (isPlusActivated) 48.dp else 50.dp)
                        .graphicsLayer { rotationZ = if (isPlusActivated) -12f else 22f }
                        .background(color = secondaryBackdropTint, shape = secondaryBackdropShape)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .size(emblemSize)
                        .graphicsLayer { rotationZ = emblemRotation },
                    shape = emblemShape,
                    color = colors.primary,
                    contentColor = colors.onPrimary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlusActivated) {
                                Icons.Rounded.Check
                            } else {
                                Icons.Rounded.AutoAwesome
                            },
                            contentDescription = null,
                            modifier = Modifier.size(emblemIconSize),
                            tint = colors.onPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(leadingGap))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (isPlusActivated) 6.dp else 3.dp)
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp
                        ),
                        color = colors.onPrimaryContainer
                    )

                    if (isPlusActivated) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.primary.copy(alpha = if (isDark) 0.24f else 0.14f),
                            contentColor = colors.onPrimaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(color = colors.primary, shape = CircleShape)
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onPrimaryContainer
                                )
                            }
                        }
                    } else {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.onPrimaryContainer.copy(alpha = if (isDark) 0.86f else 0.82f)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(trailingGap))

                Surface(
                    modifier = Modifier.size(trailingDiscSize),
                    shape = CircleShape,
                    color = colors.onPrimaryContainer.copy(
                        alpha = if (isPlusActivated) {
                            if (isDark) 0.12f else 0.08f
                        } else {
                            if (isDark) 0.14f else 0.10f
                        }
                    ),
                    contentColor = colors.onPrimaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colors.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}
