package design.monica.details.sheetlab

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import design.monica.details.approvaldesign.ApprovalMorphingPolygonShape
import kotlinx.coroutines.flow.conflate

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SectionLetterBadge(letter: Char, sectionIndex: Int, motion: Boolean) {
    val shapes = remember {
        listOf(
            MaterialShapes.Cookie7Sided, MaterialShapes.Diamond, MaterialShapes.Clover4Leaf,
            MaterialShapes.Square, MaterialShapes.Sunny, MaterialShapes.Cookie4Sided,
        )
    }
    val target by rememberUpdatedState(shapes[sectionIndex % shapes.size])
    val initial = remember(motion) { target }
    val progress = remember(motion) { Animatable(1f) }
    var transition by remember(motion) { mutableStateOf(Morph(initial, initial)) }
    LaunchedEffect(motion) {
        var current = initial
        // During flings the letter tracks the list immediately. Only the latest outline waits.
        snapshotFlow { target }.conflate().collect { next ->
            if (current == next) return@collect
            if (motion) progress.snapTo(0f)
            transition = Morph(current, next)
            if (motion) progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            current = next
        }
    }

    val colors = MaterialTheme.colorScheme
    val fontSize = with(LocalDensity.current) { minOf(15f, 18.dp.toSp().value).sp }
    Box(
        modifier = Modifier.size(32.dp).drawBehind {
            val shape = ApprovalMorphingPolygonShape(transition, progress.value)
            drawOutline(shape.createOutline(size, layoutDirection, this), colors.primaryContainer)
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter.toString(), color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            fontSize = fontSize, lineHeight = fontSize, maxLines = 1,
        )
    }
}
