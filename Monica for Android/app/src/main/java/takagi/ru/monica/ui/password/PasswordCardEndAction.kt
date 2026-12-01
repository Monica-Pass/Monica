package takagi.ru.monica.ui.password

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal val PasswordActionEndInset = 20.dp
internal val PasswordActionSize = 36.dp

/** Favorites, disclosure and selection have the same logical end column, including in RTL. */
@Composable
internal fun PasswordCardEndAction(
    selecting: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    browseAction: @Composable () -> Unit,
) {
    val slot = Modifier.size(PasswordActionSize)
    Box(
        modifier = if (selecting) slot.toggleable(
            value = checked,
            role = Role.Checkbox,
            interactionSource = null,
            indication = ripple(bounded = false, radius = 24.dp),
            onValueChange = { onToggle() },
        ) else slot,
        contentAlignment = Alignment.Center,
    ) {
        // The slot owns the action, so the glyph needs no second interactive layout.
        if (selecting) Checkbox(checked = checked, onCheckedChange = null)
        else browseAction()
    }
}
