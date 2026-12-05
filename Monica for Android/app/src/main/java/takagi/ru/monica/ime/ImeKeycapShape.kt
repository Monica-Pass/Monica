package takagi.ru.monica.ime

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.toPath

/** Small smoothed corners keep the straight key edges and soften their transition into each curve. */
internal object ImeKeycapShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (size.width <= 0 || size.height <= 0) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val radius = minOf(with(density) { 6.5.dp.toPx() }, size.minDimension * 0.22f)
        return Outline.Generic(RoundedPolygon.rectangle(
            width = size.width,
            height = size.height,
            centerX = size.width / 2f,
            centerY = size.height / 2f,
            rounding = CornerRounding(radius = radius, smoothing = 0.65f),
        ).toPath().asComposePath())
    }
}
