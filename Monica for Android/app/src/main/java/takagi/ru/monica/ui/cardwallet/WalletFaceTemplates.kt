package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Loyalty
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Train
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil

internal enum class WalletFaceTemplate(val tone: Color, val icon: ImageVector? = null) {
    Transit(Color(0xff3457d5), Icons.Rounded.Train),
    Bank(Color(0xffbf3658), Icons.Rounded.AccountBalance),
    Cafe(Color(0xff126859), Icons.Rounded.LocalCafe),
    Membership(Color(0xff6943ad), Icons.Rounded.Loyalty),
    Library(Color(0xffffbc81), Icons.Rounded.MenuBook),
    Fitness(Color(0xff244762), Icons.Rounded.FitnessCenter),
    Cinema(Color(0xff9d3375), Icons.Rounded.Movie),
    Travel(Color(0xffc5dc81), Icons.Rounded.Flight),
    Sunset(Color(0xffa54b60)),
    Dusk(Color(0xff354782));

    val ink: Color get() = if (this == Library || this == Travel) Color.Black else Color.White
}

@Composable
internal fun WalletFaceTemplate.Background(modifier: Modifier, base: Color = tone) {
    val painter = icon?.let { rememberVectorPainter(it) }
    Canvas(modifier) { drawTemplate(this@Background, painter, base) }
}

// Only draw decorative paths here. No card data is passed to the attachment encoder.
internal fun WalletFaceTemplate.render(painter: Painter?, direction: LayoutDirection, width: Int = 1280, base: Color = tone): Bitmap {
    val height = ceil(width / CardFaceImageProcessor.CARD_ASPECT_RATIO).toInt()
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(1f), direction, Canvas(image), Size(width.toFloat(), height.toFloat())) {
        drawTemplate(this@render, painter, base)
    }
    return image.asAndroidBitmap()
}

private fun DrawScope.drawTemplate(template: WalletFaceTemplate, painter: Painter?, base: Color) {
    val w = size.width
    val h = size.height
    drawRect(base)
    if (painter != null) {
        val ink = if (base == template.tone) template.ink else Color.White
        val ltr = layoutDirection == LayoutDirection.Ltr
        drawCircle(ink.copy(0.06f), h * 0.72f, Offset(w * if (ltr) 0.94f else 0.06f, h))
        drawCircle(ink.copy(0.05f), h * 0.44f, Offset(w * if (ltr) 0.7f else 0.3f, h * 1.08f))
        val side = h * 0.54f
        translate(if (ltr) w - side + h * 0.06f else -h * 0.06f, h * 0.53f) {
            rotate(-14f, Offset(side / 2, side / 2)) {
                with(painter) { draw(Size(side, side), alpha = 0.15f, colorFilter = ColorFilter.tint(ink)) }
            }
        }
    } else {
        val sun = if (template == WalletFaceTemplate.Dusk) Color(0xfff4d793) else Color(0xffffb484)
        drawCircle(sun, h * 0.21f, Offset(w * 0.74f, h * 0.4f))
        repeat(4) { i ->
            val y = h * (0.42f + i * 0.14f)
            val ridge = Path().apply {
                moveTo(0f, y)
                cubicTo(w * 0.35f, y - h * 0.43f, w * 0.45f, y + h * 0.49f, w, y - h * 0.12f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(ridge, if (i == 0) Color.White.copy(0.17f) else Color.Black.copy(0.18f))
        }
    }
}
