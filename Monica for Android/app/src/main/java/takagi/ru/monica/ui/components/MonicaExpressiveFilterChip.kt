package takagi.ru.monica.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private data class ChipStyle(
    val container: Color,
    val content: Color,
    val border: Color,
    val width: Dp,
)

@Composable
fun MonicaExpressiveFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource? = null,
    leadingIcon: ImageVector? = null,
    selectedLeadingIcon: ImageVector? = leadingIcon,
    statusDotColor: Color? = null,
    animated: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme
    val source = if (animated) interactionSource ?: remember { MutableInteractionSource() } else null
    val isPressed = source?.collectIsPressedAsState()?.value == true
    val targetCornerRadius = if (selected || isPressed) 12.dp else 20.dp
    val cornerRadius = if (animated) {
        animateDpAsState(
            targetValue = targetCornerRadius,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "monicaExpressiveFilterChipCornerRadius"
        ).value
    } else {
        targetCornerRadius
    }
    val style = if (selected) {
        ChipStyle(colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Color.Transparent, 0.dp)
    } else {
        ChipStyle(
            colorScheme.surfaceContainerLow,
            colorScheme.onSurfaceVariant,
            colorScheme.outlineVariant.copy(alpha = 0.88f),
            1.dp,
        )
    }
    val transition = rememberChangeTransition(style, animated, "monicaExpressiveFilterChip")
    val containerColor = transition?.animateColor(
        transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow) },
        label = "container",
    ) { it.container }?.value ?: style.container
    val contentColor = transition?.animateColor(
        transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
        label = "content",
    ) { it.content }?.value ?: style.content
    val borderColor = transition?.animateColor(
        transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
        label = "border",
    ) { it.border }?.value ?: style.border
    val borderWidth = transition?.animateDp(
        transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
        label = "width",
    ) { it.width }?.value ?: style.width

    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        label = {
            MonicaExpressiveFilterChipLabel(
                label = label,
                statusDotColor = statusDotColor
            )
        },
        leadingIcon = (selectedLeadingIcon ?: leadingIcon)?.let { icon ->
            {
                Icon(
                    imageVector = if (selected) icon else (leadingIcon ?: icon),
                    contentDescription = null
                )
            }
        },
        interactionSource = source,
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = borderColor,
            selectedBorderColor = borderColor,
            borderWidth = borderWidth,
            selectedBorderWidth = borderWidth
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = containerColor,
            labelColor = contentColor,
            iconColor = contentColor,
            selectedContainerColor = containerColor,
            selectedLabelColor = contentColor,
            selectedLeadingIconColor = contentColor
        ),
        modifier = modifier
    )
}

@Composable
private fun MonicaExpressiveFilterChipLabel(
    label: String,
    statusDotColor: Color?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (statusDotColor != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(statusDotColor, CircleShape)
            )
        }
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
