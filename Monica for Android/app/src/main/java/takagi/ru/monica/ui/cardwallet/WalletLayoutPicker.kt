package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceLayout as FaceLayout
import takagi.ru.monica.data.model.CardFaceDisplayMode
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

private val FaceLayout.label: Int
    get() = when (this) {
        FaceLayout.Brand -> R.string.card_style_layout_brand
        FaceLayout.Bank -> R.string.card_style_layout_bank
        FaceLayout.Ticket -> R.string.card_style_layout_ticket
        FaceLayout.Poster -> R.string.card_style_layout_poster
        FaceLayout.Badge -> R.string.card_style_layout_badge
        FaceLayout.Rail -> R.string.card_style_layout_rail
    }

@Composable
internal fun FaceLayoutPicker(pass: CardFacePreviewData, current: FaceLayout, enabled: Boolean, select: (FaceLayout) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalExpansionAnimationsEnabled.current
    Text(stringResource(R.string.card_style_layout), Modifier.padding(start = 4.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = if (maxWidth < 312.dp || LocalDensity.current.fontScale > 1.35f) 2 else 3
        val rows = FaceLayout.entries.chunked(columns)
        val gap = 4.dp
        val width = minOf(100.dp, (maxWidth - gap * (columns - 1)) / columns - 16.dp)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEachIndexed { row, items ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    items.forEachIndexed { column, layout ->
                        val selected = current == layout
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val corner by animateDpAsState(when {
                            pressed -> 13.dp
                            selected -> 20.dp
                            else -> 6.dp
                        }, if (motion) spring(.85f, 540f) else snap(), label = "layout corner")
                        fun radius(outside: Boolean) = if (outside) 22.dp else corner
                        val shape = RoundedCornerShape(
                            radius(row == 0 && column == 0), radius(row == 0 && column == items.lastIndex),
                            radius(row == rows.lastIndex && column == items.lastIndex), radius(row == rows.lastIndex && column == 0)
                        )
                        val surface by animateColorAsState(if (selected) colors.primaryContainer else colors.surfaceContainer,
                            if (motion) spring() else snap(), label = "layout selection")
                        Column(Modifier.weight(1f).clip(shape).background(surface)
                            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                            .selectable(selected, enabled = enabled, role = Role.RadioButton, interactionSource = interaction) { select(layout) }
                            .padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            CardFaceArtwork(
                                previewData = pass.copy(config = CardFaceConfig(layout = layout)),
                                bitmap = null,
                                displayMode = CardFaceDisplayMode.ALL,
                                modifier = Modifier.size(width, width / CardFaceImageProcessor.CARD_ASPECT_RATIO)
                                    .clip(RoundedCornerShape(9.dp)).clearAndSetSemantics {},
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(layout.label), textAlign = TextAlign.Center,
                                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
