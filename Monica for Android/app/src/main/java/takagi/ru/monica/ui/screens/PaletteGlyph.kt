package takagi.ru.monica.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val badgeMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class BadgeOutline(private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = badgeMorph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/** The same three pigments stay in place as the outer contour changes. */
@Composable
internal fun PaletteGlyph(colors: ColorScheme, selected: Boolean, modifier: Modifier = Modifier, motion: Boolean = true) {
    val target = if (selected) 1f else 0f
    val progress = if (motion) {
        val animated by animateFloatAsState(target, tween(300), label = "paletteBadge")
        animated
    } else target
    val shape = remember(progress) { BadgeOutline(progress) }
    Column(modifier.aspectRatio(1f).clip(shape)
        .border((.5f + progress).dp, colors.outline.copy(alpha = .35f + .55f * progress), shape)) {
        Spacer(Modifier.fillMaxWidth().weight(1f).background(colors.surfaceContainerHigh))
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Spacer(Modifier.fillMaxHeight().weight(1f).background(colors.primary))
            Spacer(Modifier.fillMaxHeight().weight(1f).background(colors.tertiary))
        }
    }
}
