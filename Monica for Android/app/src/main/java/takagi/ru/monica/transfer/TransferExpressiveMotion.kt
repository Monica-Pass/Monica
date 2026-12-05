package takagi.ru.monica.transfer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion

/**
 * Geometric outline produced by morphing between two Material 3 Expressive [RoundedPolygon]s.
 * Centered and scaled cleanly into the host composable's bounds.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class MorphingPolygonShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * Smoothly morphs between [from] and [to] when [morphed] toggles, using M3 Expressive
 * spatial spring physics and snapping immediately when reduced motion is enabled.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberMorphingPolygonShape(
    from: RoundedPolygon,
    to: RoundedPolygon,
    morphed: Boolean,
    label: String = "transferShapeMorph",
): Shape {
    val reduceAnimations = LocalReduceAnimations.current || !LocalExpansionAnimationsEnabled.current
    if (from === to) return from.toShape()
    val morph = remember(from, to) { Morph(from, to) }
    val target = if (morphed) 1f else 0f
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduceAnimations) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = label,
    )
    HighRefreshDuringMotion(!reduceAnimations && kotlin.math.abs(progress - target) > 0.001f)
    return if (reduceAnimations) (if (morphed) to else from).toShape()
    else remember(morph, progress) { MorphingPolygonShape(morph, progress) }
}

/**
 * Dynamically morphs from the previously displayed [RoundedPolygon] into [target]
 * whenever [target] changes (for example, switching transfer formats or vaults).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberDynamicPolygonShape(
    target: RoundedPolygon,
): Shape {
    val reduceAnimations = LocalReduceAnimations.current || !LocalExpansionAnimationsEnabled.current
    var previous by remember { mutableStateOf(target) }
    var currentTarget by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    LaunchedEffect(target, reduceAnimations) {
        if (target !== currentTarget) {
            previous = currentTarget
            currentTarget = target
            if (reduceAnimations) {
                progress.snapTo(1f)
            } else {
                progress.snapTo(0f)
                progress.animateTo(1f, animationSpec = spatialSpec)
            }
        } else if (reduceAnimations && progress.value < 1f) {
            progress.snapTo(1f)
        }
    }

    HighRefreshDuringMotion(!reduceAnimations && progress.isRunning)
    val targetShape = target.toShape()
    val currentShape = currentTarget.toShape()
    if (reduceAnimations) {
        return targetShape
    }
    if (previous === currentTarget || progress.value >= 0.999f) {
        return currentShape
    }
    val morph = remember(previous, currentTarget) { Morph(previous, currentTarget) }
    val currentProgress = progress.value
    return remember(morph, currentProgress) { MorphingPolygonShape(morph, currentProgress) }
}

/**
 * Tactile Material 3 Expressive icon badge whose silhouette morphs between [fromPolygon]
 * and [toPolygon] based on [morphed], with smooth tonal container and icon color transitions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMorphingBadge(
    icon: ImageVector,
    fromPolygon: RoundedPolygon,
    toPolygon: RoundedPolygon,
    morphed: Boolean,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
) {
    val reduceAnimations = LocalReduceAnimations.current || !LocalExpansionAnimationsEnabled.current
    val effectsSpec = if (reduceAnimations) snap<Color>() else MaterialTheme.motionScheme.fastEffectsSpec()
    val animatedContainer by animateColorAsState(containerColor, effectsSpec, label = "badgeContainer")
    val animatedContent by animateColorAsState(contentColor, effectsSpec, label = "badgeContent")
    val shape = rememberMorphingPolygonShape(from = fromPolygon, to = toPolygon, morphed = morphed)

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = animatedContent,
            )
        }
    }
}

/**
 * Tactile Material 3 Expressive icon badge that morphs dynamically whenever [polygon] changes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveDynamicBadge(
    icon: ImageVector,
    polygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
) {
    val reduceAnimations = LocalReduceAnimations.current || !LocalExpansionAnimationsEnabled.current
    val effectsSpec = if (reduceAnimations) snap<Color>() else MaterialTheme.motionScheme.fastEffectsSpec()
    val animatedContainer by animateColorAsState(containerColor, effectsSpec, label = "dynBadgeContainer")
    val animatedContent by animateColorAsState(contentColor, effectsSpec, label = "dynBadgeContent")
    val shape = rememberDynamicPolygonShape(target = polygon)

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = animatedContent,
            )
        }
    }
}

/**
 * Grouped list corner shape following M3 Expressive outer-large / inner-tight radii,
 * with smooth corner expansion when an item is selected.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberTransferGroupedShape(
    index: Int,
    count: Int,
    selected: Boolean = false,
    outerRadius: Dp = 24.dp,
    innerRadius: Dp = 6.dp,
    selectedInnerRadius: Dp = 18.dp,
): RoundedCornerShape {
    val reduceAnimations = LocalReduceAnimations.current || !LocalExpansionAnimationsEnabled.current
    val spec = if (reduceAnimations) snap<Dp>() else MaterialTheme.motionScheme.fastSpatialSpec()
    val targetTop = when {
        count <= 1 || index == 0 -> outerRadius
        selected -> selectedInnerRadius
        else -> innerRadius
    }
    val targetBottom = when {
        count <= 1 || index == count - 1 -> outerRadius
        selected -> selectedInnerRadius
        else -> innerRadius
    }
    val top by animateDpAsState(targetTop, spec, label = "groupTopRadius")
    val bottom by animateDpAsState(targetBottom, spec, label = "groupBottomRadius")
    HighRefreshDuringMotion(!reduceAnimations && (top != targetTop || bottom != targetBottom))
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Tonal circular navigation icon button for transfer screens, preserving the `go_back`
 * content description expected by accessibility services and UI tests.
 */
@Composable
fun TransferTopBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.padding(start = 6.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.go_back),
        )
    }
}

/**
 * Section label with an optional compact tonal pill counter (e.g. selected scope count).
 */
@Composable
fun TransferSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/**
 * Expressive tonal callout strip with a subtle geometric M3E icon badge.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferTonalNoticeCard(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    badgeContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    badgeContentColor: Color = MaterialTheme.colorScheme.primary,
    iconPolygon: RoundedPolygon = MaterialShapes.Cookie6Sided,
    border: BorderStroke? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = iconPolygon.toShape(),
                color = badgeContainerColor,
                contentColor = badgeContentColor,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = badgeContentColor,
                    )
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Docked bottom bar surface used by Import and Export screens for primary CTA buttons.
 */
@Composable
fun TransferExpressiveBottomBar(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}
