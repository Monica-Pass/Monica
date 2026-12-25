package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

private fun Modifier.artworkBrightness(gain: Float): Modifier {
    if (gain == 1f) return this
    return drawWithCache {
        val matrix = ColorMatrix().apply { setToScale(gain, gain, gain, 1f) }
        val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(matrix) }
        val bounds = Rect(androidx.compose.ui.geometry.Offset.Zero, size)
        onDrawWithContent {
            drawContext.canvas.withSaveLayer(bounds, paint) { this@onDrawWithContent.drawContent() }
        }
    }
}

@Composable
internal fun CardFaceBackground(
    photo: Bitmap?, template: WalletFaceTemplate?, base: Color, gain: Float, blur: Int,
) {
    val legacy = Build.VERSION.SDK_INT < 31 && blur > 0
    val radius = (blur * .18f).dp
    val layer = Modifier.fillMaxSize().artworkBrightness(gain)
        .then(if (!legacy && blur > 0) Modifier.blur(radius) else Modifier)
    Box(layer.background(base)) {
        val blurred = if (legacy) rememberBlurredBackground(photo, template, base, blur) else null
        val image = blurred ?: photo
        if (image != null) {
            Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            template?.Background(Modifier.fillMaxSize(), base)
        }
    }
}

@Composable
private fun rememberBlurredBackground(photo: Bitmap?, template: WalletFaceTemplate?, base: Color, blur: Int): Bitmap? {
    val direction = LocalLayoutDirection.current
    val painter = template?.icon?.let { rememberVectorPainter(it) }
    val source = remember(photo, template, base, direction, painter) {
        photo ?: template?.render(painter, direction, width = 256, base = base)
    } ?: return null
    var result by remember(source) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(source, blur) { result = blurCardBackground(source, blur) }
    return result
}

// Android 8–11 lack RenderEffect. Only sample the artwork, never the rendered text or controls.
internal suspend fun blurCardBackground(source: Bitmap, blur: Int): Bitmap = withContext(Dispatchers.Default) {
    val scale = minOf(1f, 256f / maxOf(source.width, source.height))
    val width = (source.width * scale).roundToInt().coerceAtLeast(1)
    val height = (source.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(source, width, height, true)
    val input = IntArray(width * height)
    val temp = IntArray(input.size)
    scaled.getPixels(input, 0, width, 0, 0, width, height)
    val sigma = maxOf(.5f, blur.coerceIn(0, 100) * width / 3600f)
    val radius = ceil(3 * sigma).toInt()
    val weights = FloatArray(2 * radius + 1) { i ->
        val x = (i - radius) / sigma
        exp(-.5f * x * x)
    }
    val sum = weights.sum()
    for (i in weights.indices) weights[i] /= sum
    // Transpose each pass. Clamping the edge and normalizing the kernel keeps flat tones stable.
    fun pass(src: IntArray, dst: IntArray, w: Int, h: Int) {
        for (y in 0 until h) {
            ensureActive()
            for (x in 0 until w) {
                var red = 0f
                var green = 0f
                var blue = 0f
                var alpha = 0f
                for (i in weights.indices) {
                    val pixel = src[y * w + (x + i - radius).coerceIn(0, w - 1)]
                    val weight = weights[i] * (pixel ushr 24)
                    alpha += weight
                    red += weight * ((pixel ushr 16) and 255)
                    green += weight * ((pixel ushr 8) and 255)
                    blue += weight * (pixel and 255)
                }
                dst[x * h + y] = if (alpha <= 0f) 0 else android.graphics.Color.argb(
                    alpha.roundToInt(), (red / alpha).roundToInt(), (green / alpha).roundToInt(), (blue / alpha).roundToInt()
                )
            }
        }
    }
    pass(input, temp, width, height)
    pass(temp, input, height, width)
    Bitmap.createBitmap(input, width, height, Bitmap.Config.ARGB_8888)
}
