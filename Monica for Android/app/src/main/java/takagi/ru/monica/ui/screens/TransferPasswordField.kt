package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.rememberBringIntoViewOnFocusModifier

internal enum class TransferFieldGroupPosition {
    Single,
    Top,
    Bottom,
}

internal fun transferFieldShape(position: TransferFieldGroupPosition): Shape = when (position) {
    TransferFieldGroupPosition.Single -> RoundedCornerShape(20.dp)
    TransferFieldGroupPosition.Top -> RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 8.dp,
        bottomEnd = 8.dp,
    )
    TransferFieldGroupPosition.Bottom -> RoundedCornerShape(
        topStart = 8.dp,
        topEnd = 8.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )
}

@Composable
internal fun transferFieldUnfocusedContainerColor(): Color {
    val colorScheme = MaterialTheme.colorScheme
    return colorScheme.secondaryContainer
        .copy(alpha = 0.32f)
        .compositeOver(colorScheme.surfaceContainerHighest)
}

/**
 * Material 3 Expressive filled password field for import/export dialogs.
 *
 * Uses a transient in-memory [TextFieldValue] (never `rememberSaveable`) to preserve
 * cursor/selection scrolling on long single-line secrets while keeping passwords masked
 * by default with `KeyboardType.Password` and `autoCorrectEnabled = false`.
 */
@Composable
internal fun TransferPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    passwordVisible: Boolean = false,
    onTogglePasswordVisible: (() -> Unit)? = null,
    showVisibilityToggle: Boolean = onTogglePasswordVisible != null,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorMessage: String? = null,
    helperText: String? = null,
    groupPosition: TransferFieldGroupPosition = TransferFieldGroupPosition.Single,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    val displayedValue = if (value == fieldValue.text) {
        fieldValue
    } else {
        TextFieldValue(
            text = value,
            selection = TextRange(
                fieldValue.selection.start.coerceIn(0, value.length),
                fieldValue.selection.end.coerceIn(0, value.length),
            ),
        )
    }
    SideEffect {
        if (fieldValue != displayedValue) {
            fieldValue = displayedValue
        }
    }

    val effectiveError = isError || errorMessage != null
    val colorScheme = MaterialTheme.colorScheme
    val unfocusedContainer = transferFieldUnfocusedContainerColor()
    val focusedContainer = colorScheme.primaryContainer
        .copy(alpha = 0.44f)
        .compositeOver(colorScheme.surfaceContainerHighest)
    val errorContainer = colorScheme.errorContainer
        .copy(alpha = 0.46f)
        .compositeOver(colorScheme.surfaceContainerHighest)
    val disabledContainer = colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)

    TextField(
        value = displayedValue,
        onValueChange = { newValue ->
            val previousText = fieldValue.text
            fieldValue = newValue
            if (newValue.text != previousText) {
                onValueChange(newValue.text)
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .then(rememberBringIntoViewOnFocusModifier()),
        enabled = enabled,
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
        label = { Text(label) },
        isError = effectiveError,
        visualTransformation = if (passwordVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        keyboardActions = keyboardActions,
        trailingIcon = if (showVisibilityToggle && onTogglePasswordVisible != null) {
            {
                IconButton(
                    onClick = onTogglePasswordVisible,
                    enabled = enabled,
                    modifier = Modifier.padding(end = 4.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (passwordVisible) {
                            colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        contentColor = when {
                            passwordVisible -> colorScheme.onPrimaryContainer
                            effectiveError -> colorScheme.error
                            else -> colorScheme.onSurfaceVariant
                        },
                    ),
                ) {
                    Icon(
                        imageVector = if (passwordVisible) {
                            Icons.Default.VisibilityOff
                        } else {
                            Icons.Default.Visibility
                        },
                        contentDescription = stringResource(
                            if (passwordVisible) R.string.hide_password else R.string.show_password
                        ),
                    )
                }
            }
        } else {
            null
        },
        supportingText = when {
            errorMessage != null -> {
                {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = colorScheme.error,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(16.dp),
                        )
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.error,
                        )
                    }
                }
            }
            helperText != null -> {
                {
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> null
        },
        shape = transferFieldShape(groupPosition),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = focusedContainer,
            unfocusedContainerColor = unfocusedContainer,
            disabledContainerColor = disabledContainer,
            errorContainerColor = errorContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            focusedLabelColor = colorScheme.primary,
            unfocusedLabelColor = colorScheme.onSurfaceVariant,
            errorLabelColor = colorScheme.error,
            focusedTextColor = colorScheme.onSurface,
            unfocusedTextColor = colorScheme.onSurface,
            errorTextColor = colorScheme.onSurface,
            cursorColor = colorScheme.primary,
            errorCursorColor = colorScheme.error,
            focusedTrailingIconColor = colorScheme.primary,
            unfocusedTrailingIconColor = colorScheme.onSurfaceVariant,
            errorTrailingIconColor = colorScheme.error,
            focusedSupportingTextColor = colorScheme.onSurfaceVariant,
            unfocusedSupportingTextColor = colorScheme.onSurfaceVariant,
            errorSupportingTextColor = colorScheme.error,
        ),
    )
}
