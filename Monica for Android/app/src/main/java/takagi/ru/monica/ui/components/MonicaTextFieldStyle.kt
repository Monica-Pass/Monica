package takagi.ru.monica.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection

/**
 * Base text style for Monica form fields.
 *
 * Keep the Material bodyLarge metrics inherited from MaterialTheme (16sp /
 * lineHeight 24sp) while allowing protocol or secret fields to force a text
 * direction without constructing a bare TextStyle that would fall back to 14sp.
 */
@Composable
internal fun monicaFieldTextStyle(
    textDirection: TextDirection? = null,
): TextStyle {
    val base = LocalTextStyle.current
    return if (textDirection == null) base else base.copy(textDirection = textDirection)
}
