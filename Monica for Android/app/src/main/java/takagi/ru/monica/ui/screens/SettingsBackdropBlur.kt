package takagi.ru.monica.ui.screens

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader as AndroidShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Holds a live offscreen [GraphicsLayer] of the scrollable settings/search-results content
 * so floating search dock surfaces drawn above it can sample and Gaussian-blur only the underlying
 * region on API 31+ (`RenderEffect.createBlurEffect` via `asComposeRenderEffect()`), keeping
 * foreground text and icons completely sharp and avoiding any duplicate content composition.
 */
@Stable
internal class SettingsBackdropBlurState internal constructor(
    internal val layer: GraphicsLayer,
    val supportsRealBlur: Boolean,
) {
    internal var contentOriginInRoot by mutableStateOf(Offset.Zero)
}

@Composable
internal fun rememberSettingsBackdropBlurState(): SettingsBackdropBlurState {
    val layer = rememberGraphicsLayer()
    val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return remember(layer, supportsRealBlur) {
        SettingsBackdropBlurState(
            layer = layer,
            supportsRealBlur = supportsRealBlur,
        )
    }
}

/**
 * Records the content subtree into [state] on API 31+ before drawing it crisp to screen.
 */
internal fun Modifier.recordSettingsBackdropForBlur(state: SettingsBackdropBlurState): Modifier =
    if (!state.supportsRealBlur) {
        this
    } else {
        this
            .onGloballyPositioned { coords ->
                state.contentOriginInRoot = coords.positionInRoot()
            }
            .drawWithContent {
                state.layer.record {
                    this@drawWithContent.drawContent()
                }
                drawLayer(state.layer)
            }
    }

/**
 * Floating surface with real backdrop Gaussian blur on API 31+ and a solid M3E tonal fallback
 * on API 26–30. Foreground [content] is drawn outside the blurred layer so text stays sharp.
 */
@Composable
internal fun SettingsGaussianBlurSurface(
    blurState: SettingsBackdropBlurState,
    shape: Shape,
    baseBackdropColor: Color,
    tintColor: Color,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 16.dp,
    shadowElevation: Dp = 3.dp,
    shadowColor: Color = Color.Black.copy(alpha = 0.14f),
    blurStrength: Float = 1f,
    drawInvalidationRead: () -> Int = { 0 },
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val effectiveBlurPx = with(density) { (blurRadius * blurStrength.coerceIn(0f, 1f)).toPx() }
    val blurRenderEffect = remember(blurState.supportsRealBlur, effectiveBlurPx) {
        if (blurState.supportsRealBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveBlurPx > 0.5f) {
            AndroidRenderEffect.createBlurEffect(
                effectiveBlurPx,
                effectiveBlurPx,
                AndroidShader.TileMode.CLAMP,
            ).asComposeRenderEffect()
        } else {
            null
        }
    }
    var surfaceOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .graphicsLayer {
                this.shadowElevation = with(density) { shadowElevation.toPx() }
                this.shape = shape
                this.clip = false
                this.ambientShadowColor = shadowColor
                this.spotShadowColor = shadowColor
            }
            .onGloballyPositioned { coords ->
                surfaceOriginInRoot = coords.positionInRoot()
            }
            .clip(shape),
    ) {
        if (blurRenderEffect != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        renderEffect = blurRenderEffect
                    }
                    .drawBehind {
                        drawInvalidationRead()
                        drawRect(color = baseBackdropColor)
                        if (blurState.layer.size.width > 0 && blurState.layer.size.height > 0) {
                            val origin = blurState.contentOriginInRoot
                            val dx = origin.x - surfaceOriginInRoot.x
                            val dy = origin.y - surfaceOriginInRoot.y
                            translate(left = dx, top = dy) {
                                drawLayer(blurState.layer)
                            }
                        }
                    },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(tintColor),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(fallbackColor),
            )
        }

        content()
    }
}
