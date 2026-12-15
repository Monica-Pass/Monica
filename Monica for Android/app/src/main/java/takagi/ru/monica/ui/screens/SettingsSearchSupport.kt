package takagi.ru.monica.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import takagi.ru.monica.R
import takagi.ru.monica.ui.haptic.hapticClick

/**
 * Bottom-end M3 Expressive Search FAB that continuously expands into a Gaussian-blurred floating
 * bottom search bar paired with a single matching circular close button right above the IME or
 * bottom navigation / system navigation bar.
 *
 * - Real API 31+ Gaussian blur of the recorded scrollable content ([SettingsGaussianBlurSurface]),
 *   solid M3E tonal surface fallback on API 26–30.
 * - Foreground input text, cursor and icons stay outside the blurred layer and remain crisp.
 * - Single close button only (no duplicate inline clear X inside the search field).
 */
@Composable
internal fun SettingsFloatingSearchDock(
    searchOpen: Boolean,
    expandProgress: State<Float>,
    query: String,
    blurState: SettingsBackdropBlurState,
    requestKeyboardOnOpen: Boolean,
    onKeyboardRequested: () -> Unit,
    drawInvalidationRead: () -> Int,
    onOpenSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onSubmitSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val p = expandProgress.value.coerceIn(0f, 1f)
    val searchHint = stringResource(R.string.settings_search_hint)
    val closeSearch = androidx.compose.runtime.rememberUpdatedState(onCloseSearch)
    val closeSearchLabel = stringResource(R.string.topbar_close_search)
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val blurTintColor = if (isDark) {
        colors.surfaceContainerHigh.copy(alpha = 0.48f)
    } else {
        lerp(colors.surfaceContainerHighest, colors.surfaceContainerLow, 0.28f).copy(alpha = 0.42f)
    }
    val fallbackSolidColor = if (isDark) {
        colors.surfaceContainerHigh
    } else {
        colors.surfaceContainerHighest
    }
    val shadowColor = colors.scrim.copy(alpha = if (isDark) 0.34f else 0.14f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        val fabSize = 56.dp
        val closeButtonSize = 56.dp
        val dockGap = 10.dp
        val expandedBarWidth = (maxWidth - closeButtonSize - dockGap).coerceAtLeast(160.dp)

        if (!searchOpen && p <= 0.001f) {
            Surface(
                onClick = hapticClick(onOpenSearch),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(fabSize)
                    .testTag("settings_search_fab")
                    .semantics {
                        contentDescription = searchHint
                        role = Role.Button
                    },
                shape = RoundedCornerShape(18.dp),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                shadowElevation = 4.dp,
                tonalElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        } else {
            val currentBarWidth = lerp(fabSize, expandedBarWidth, p)
            val currentEndGap = lerp(0.dp, closeButtonSize + dockGap, p)
            val currentCorner = lerp(18.dp, 28.dp, p)
            val barShape = RoundedCornerShape(currentCorner)
            val inputAlpha = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
            val closeAlpha = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
            val closeScale = 0.78f + 0.22f * closeAlpha
            val searchIconTint = lerp(colors.onPrimaryContainer, colors.onSurfaceVariant, p)
            val fabCarryOverlayAlpha = (1f - p * 1.25f).coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = fabSize),
                contentAlignment = Alignment.CenterEnd,
            ) {
                SettingsGaussianBlurSurface(
                    blurState = blurState,
                    shape = barShape,
                    baseBackdropColor = colors.surface,
                    tintColor = blurTintColor,
                    fallbackColor = fallbackSolidColor,
                    blurRadius = 16.dp,
                    shadowElevation = 3.dp,
                    shadowColor = shadowColor,
                    blurStrength = 1f,
                    drawInvalidationRead = drawInvalidationRead,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = currentEndGap)
                        .width(currentBarWidth)
                        .heightIn(min = fabSize)
                        .then(
                            if (searchOpen) Modifier.testTag("settings_search_bar").pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(false, PointerEventPass.Initial)
                                    val threshold = 48.dp.toPx()
                                    while (true) {
                                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                                        if (change.id != down.id || change.isConsumed) break
                                        val delta = change.position - down.position
                                        if (kotlin.math.abs(delta.y) > viewConfiguration.touchSlop &&
                                            kotlin.math.abs(delta.y) >= delta.x * .65f) break
                                        if (delta.x >= threshold) {
                                            change.consume()
                                            closeSearch.value()
                                            break
                                        }
                                        if (!change.pressed || delta.x < -viewConfiguration.touchSlop) break
                                    }
                                }
                            }
                            else Modifier,
                        ),
                ) {
                    if (fabCarryOverlayAlpha > 0.001f) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(colors.primaryContainer.copy(alpha = fabCarryOverlayAlpha)),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = fabSize)
                            .padding(
                                start = 16.dp,
                                end = 14.dp,
                                top = 6.dp,
                                bottom = 6.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = searchIconTint,
                            modifier = Modifier.size(22.dp),
                        )

                        if (searchOpen || inputAlpha > 0.01f) {
                            Spacer(Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer { alpha = inputAlpha },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                BasicTextField(
                                    value = query,
                                    enabled = searchOpen,
                                    onValueChange = onQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = colors.onSurface,
                                    ),
                                    cursorBrush = SolidColor(colors.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .then(
                                            if (searchOpen) Modifier.testTag("settings_search_input")
                                            else Modifier,
                                        ),
                                    decorationBox = { innerTextField ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            if (query.isEmpty()) {
                                                Text(
                                                    text = searchHint,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
                                // Request from the mounted input, without waiting for the reveal.
                                LaunchedEffect(searchOpen, requestKeyboardOnOpen) {
                                    if (searchOpen && requestKeyboardOnOpen) {
                                        if (focusRequester.requestFocus()) keyboard?.show()
                                        onKeyboardRequested()
                                    }
                                }
                            }
                        }
                    }
                }

                if (closeAlpha > 0.01f) {
                    val closeInteraction = remember { MutableInteractionSource() }
                    SettingsGaussianBlurSurface(
                        blurState = blurState,
                        shape = CircleShape,
                        baseBackdropColor = colors.surface,
                        tintColor = blurTintColor,
                        fallbackColor = fallbackSolidColor,
                        blurRadius = 16.dp,
                        shadowElevation = 3.dp,
                        shadowColor = shadowColor,
                        blurStrength = 1f,
                        drawInvalidationRead = drawInvalidationRead,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(closeButtonSize)
                            .graphicsLayer {
                                alpha = closeAlpha
                                scaleX = closeScale
                                scaleY = closeScale
                            }
                            .then(
                                if (searchOpen) {
                                    Modifier
                                        .testTag("settings_search_close")
                                        .clickable(
                                            interactionSource = closeInteraction,
                                            indication = ripple(bounded = true),
                                            role = Role.Button,
                                            onClickLabel = closeSearchLabel,
                                            onClick = hapticClick(onCloseSearch),
                                        )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = closeSearchLabel,
                                tint = colors.onSurface,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = (1f - closeAlpha) * -45f },
                            )
                        }
                    }
                }
            }
        }
    }
}
