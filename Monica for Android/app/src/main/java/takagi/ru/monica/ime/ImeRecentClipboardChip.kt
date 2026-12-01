package takagi.ru.monica.ime

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

@Composable
internal fun ImeRecentClipboardChip(
    suggestion: ImeClipboardSuggestion,
    hidePreview: Boolean,
    onPaste: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.widthIn(max = 240.dp).testTag("ime_recent_clipboard")
            .semantics { testTagsAsResourceId = true },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 0.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f, fill = false).heightIn(min = 36.dp)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ime_clipboard_paste), onClick = onPaste)
                    .testTag("ime_clipboard_paste")
                    .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(Icons.Outlined.ContentPaste, null, Modifier.size(16.dp))
                Text(
                    text = if (hidePreview) stringResource(R.string.ime_clipboard_recent)
                        else suggestion.preview ?: stringResource(R.string.ime_clipboard_recent),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).testTag("ime_clipboard_dismiss")) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.ime_clipboard_dismiss), Modifier.size(16.dp))
                }
            }
        }
    }
}
