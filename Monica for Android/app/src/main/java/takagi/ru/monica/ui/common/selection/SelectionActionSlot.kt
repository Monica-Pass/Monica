package takagi.ru.monica.ui.common.selection

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@Composable
internal fun selectionModeProgress(active: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (active) 1f else 0f,
    animationSpec = if (LocalExpansionAnimationsEnabled.current) spring(dampingRatio = .92f, stiffness = 510f) else snap(),
    label = "selectionMode"
)

internal fun Modifier.selectionRotation(progress: State<Float>, checkbox: Boolean) = graphicsLayer {
    val fraction = progress.value.coerceIn(0f, 1f)
    scaleX = if (checkbox) fraction else 1f - fraction
    scaleY = scaleX
    rotationZ = 55f * (if (checkbox) fraction - 1f else fraction)
}

/** Only the glyphs rotate. The new action owns the whole touch target from the first frame. */
@Composable
internal fun SelectionActionSlot(
    selecting: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    size: Dp = 48.dp,
    enabled: Boolean = true,
    colors: CheckboxColors = CheckboxDefaults.colors(),
    browseAction: @Composable () -> Unit
) {
    val progress = selectionModeProgress(selecting)
    val showBrowse by remember(progress) { derivedStateOf { progress.value < 1f } }
    val showCheck by remember(progress) { derivedStateOf { progress.value > 0f } }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (!selecting || showBrowse) {
            Box(
                Modifier.selectionRotation(progress, checkbox = false)
                    .then(if (selecting) Modifier.clearAndSetSemantics {} else Modifier),
                contentAlignment = Alignment.Center
            ) { browseAction() }
        }
        if (selecting || showCheck) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = colors,
                modifier = Modifier.selectionRotation(progress, checkbox = true)
            )
        }
        if (selecting) {
            Box(Modifier.matchParentSize().toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = null,
                indication = ripple(bounded = false, radius = 24.dp),
                onValueChange = { onToggle() }
            ))
        }
    }
}
