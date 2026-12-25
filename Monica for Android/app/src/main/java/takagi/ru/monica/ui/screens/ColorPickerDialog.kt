package takagi.ru.monica.ui.screens

import android.graphics.Color as AndroidColor
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.MonicaSliderTrackThickness
import takagi.ru.monica.ui.components.MonicaSliderWheelDiameter
import takagi.ru.monica.ui.components.MonicaSliderWheelPathCache
import takagi.ru.monica.ui.components.MonicaSliderWheelRollTweenMs
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.ui.components.SliderTickGate
import takagi.ru.monica.ui.components.drawMonicaSliderWheel
import takagi.ru.monica.ui.components.monicaSliderWheelRotation
import takagi.ru.monica.ui.components.rememberMonicaSliderMotionEnabled
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import java.util.Locale
import kotlin.math.roundToInt

private val PickerSwatches = listOf(0xFF6650A4, 0xFF1565C0, 0xFFE65100, 0xFF1B5E20,
    0xFF4A148C, 0xFF552583, 0xFFFDB927, 0xFF616161, 0xFF26C6DA, 0xFFFFA726,
    0xFF388E3C, 0xFF8E24AA).map { Color(it) }
private val HueColors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan,
    Color.Blue, Color.Magenta, Color.Red)
private fun Color.pickerHex() = String.format(Locale.ROOT, "#%06X", toArgb() and 0xFFFFFF)
private fun Color.pickerHsv() = FloatArray(3).also { AndroidColor.colorToHSV(toArgb(), it) }
private fun pickerColor(hue: Float, saturation: Float, value: Float) =
    Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)))
internal fun parsePickerHex(text: String): Color? {
    val rgb = text.trim().removePrefix("#")
    if (rgb.length != 6 || rgb.any { it !in '0'..'9' && it.uppercaseChar() !in 'A'..'F' }) return null
    return Color(0xFF000000.toInt() or (rgb.toIntOrNull(16) ?: return null))
}

/** Page-local draft: callbacks only run for user edits; the caller owns commit and rollback. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(
    initialColor: Color,
    onColorChanged: (Color) -> Unit,
    onColorSelected: (Color) -> Unit,
    onCancel: () -> Unit,
) {
    val initialHsv = remember(initialColor) { initialColor.pickerHsv() }
    var hue by rememberSaveable(initialColor.toArgb()) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by rememberSaveable(initialColor.toArgb()) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by rememberSaveable(initialColor.toArgb()) { mutableFloatStateOf(initialHsv[2]) }
    var hex by rememberSaveable(initialColor.toArgb()) { mutableStateOf(initialColor.pickerHex()) }
    val selected = pickerColor(hue, saturation, brightness)
    val valid = parsePickerHex(hex) != null
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val hueLabel = stringResource(R.string.custom_color_hue)
    val saturationLabel = stringResource(R.string.custom_color_saturation)
    val brightnessLabel = stringResource(R.string.custom_color_value)

    fun editHsv(h: Float = hue, s: Float = saturation, v: Float = brightness) {
        hue = h.coerceIn(0f, 360f); saturation = s.coerceIn(0f, 1f); brightness = v.coerceIn(0f, 1f)
        val color = pickerColor(hue, saturation, brightness)
        hex = color.pickerHex()
        onColorChanged(color)
    }
    fun editColor(color: Color, reset: Boolean = false) {
        val hsv = color.pickerHsv()
        // Gray and black carry no hue. Retain the user's chosen hue until color returns.
        if (reset || hsv[1] > 0f) hue = hsv[0]
        saturation = hsv[1]; brightness = hsv[2]
        hex = color.pickerHex()
        onColorChanged(color)
    }
    fun editHex(input: String) {
        hex = input.trim().uppercase(Locale.ROOT).take(64)
        parsePickerHex(hex)?.let { editColor(it) }
    }

    ModalBottomSheet(
        modifier = Modifier.testTag("palette_color_picker"),
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 600.dp,
        containerColor = colors.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .88f).dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(16.dp), color = colors.secondaryContainer) {
                    Icon(Icons.Filled.Palette, null, Modifier.padding(12.dp).size(24.dp))
                }
                Text(stringResource(R.string.select_color), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
            }
            val scrollState = rememberScrollState()
            Column(Modifier.weight(1f, fill = false).verticalScroll(scrollState)
                .padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerHigh) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(onClick = { focus.clearFocus(); editColor(initialColor, reset = true) },
                                modifier = Modifier.size(56.dp).testTag("picker_reset"),
                                shape = RoundedCornerShape(18.dp), color = selected) {
                                Box {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(.35f).background(initialColor))
                                    Icon(Icons.Filled.RestartAlt, stringResource(R.string.reset_custom_colors),
                                        Modifier.align(Alignment.Center).size(24.dp),
                                        tint = if (selected.luminance() > .45f) Color.Black else Color.White)
                                }
                            }
                            OutlinedTextField(value = hex, onValueChange = ::editHex,
                                modifier = Modifier.weight(1f).testTag("picker_hex"),
                                label = { Text(stringResource(R.string.custom_color_hex_label)) },
                                textStyle = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                                singleLine = true, isError = !valid, shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(selected.pickerHex())) },
                                modifier = Modifier.testTag("picker_copy")) {
                                Icon(Icons.Filled.ContentCopy, stringResource(android.R.string.copy))
                            }
                            IconButton(onClick = { clipboard.getText()?.text?.let(::editHex) },
                                modifier = Modifier.testTag("picker_paste")) {
                                Icon(Icons.Filled.ContentPaste, stringResource(android.R.string.paste))
                            }
                        }
                        if (!valid) Text(stringResource(R.string.custom_color_invalid_hex),
                            color = colors.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // Both controls consume vertical drags. Keep their full range within the scroll viewport.
                    val viewportHeight = with(LocalDensity.current) { scrollState.viewportSize.toDp() }
                    val planeHeight = (maxWidth - 60.dp).coerceIn(180.dp, 280.dp)
                        .coerceAtMost(viewportHeight.coerceAtLeast(96.dp))
                    Row(Modifier.fillMaxWidth().height(planeHeight), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SaturationValuePlane(hue, saturation, brightness,
                            onChange = { s, v -> focus.clearFocus(); editHsv(s = s, v = v) },
                            modifier = Modifier.weight(1f).fillMaxHeight())
                        HueStrip(hue, hueLabel, onChange = { editHsv(h = it) },
                            modifier = Modifier.width(48.dp).fillMaxHeight())
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickerValue(saturationLabel, saturation * 100f, 100f, "picker_saturation") { editHsv(s = it / 100f) }
                    PickerValue(brightnessLabel, brightness * 100f, 100f, "picker_brightness") { editHsv(v = it / 100f) }
                }
                Text(stringResource(R.string.custom_color_quick_swatches), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PickerSwatches.forEach { swatch ->
                        val checked = swatch.toArgb() == selected.toArgb()
                        Box(Modifier.size(48.dp).clip(CircleShape)
                            .selectable(checked, role = Role.RadioButton) { focus.clearFocus(); editColor(swatch) }
                            .semantics { contentDescription = swatch.pickerHex() }
                            .testTag("picker_swatch_${swatch.pickerHex()}").padding(4.dp)
                            .border(if (checked) 3.dp else 1.dp, if (checked) colors.onSurface else colors.outlineVariant, CircleShape)
                            .padding(4.dp).background(swatch, CircleShape), contentAlignment = Alignment.Center) {
                            if (checked) Icon(Icons.Filled.Check, null, Modifier.size(20.dp),
                                tint = if (swatch.luminance() > .45f) Color.Black else Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Surface(color = colors.surfaceContainer, modifier = Modifier.testTag("picker_footer")) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                    Button(onClick = { focus.clearFocus(); onColorSelected(selected) }, enabled = valid,
                        modifier = Modifier.weight(1f)) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}

/** Consume from down, so the scrolling sheet cannot steal a color drag. */
@Composable
private fun Modifier.colorDrag(
    onDragStateChange: (Boolean) -> Unit = {},
    onPosition: (Offset, Size) -> Unit,
): Modifier {
    val latest by rememberUpdatedState(onPosition)
    val latestDragState by rememberUpdatedState(onDragStateChange)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            latestDragState(true)
            try {
                latest(down.position, Size(size.width.toFloat(), size.height.toFloat()))
                do {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.pressed) {
                        change.consume()
                        latest(change.position, Size(size.width.toFloat(), size.height.toFloat()))
                    }
                } while (change.pressed)
            } finally {
                latestDragState(false)
            }
        }
    }
}

@Composable
private fun SaturationValuePlane(hue: Float, saturation: Float, brightness: Float,
    onChange: (Float, Float) -> Unit, modifier: Modifier) {
    val inset = with(LocalDensity.current) { 12.dp.toPx() }
    Canvas(modifier.clip(RoundedCornerShape(20.dp)).testTag("picker_sv")
        .colorDrag { p, size ->
            onChange(((p.x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f),
                (1f - (p.y - inset) / (size.height - 2 * inset)).coerceIn(0f, 1f))
        }) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, pickerColor(hue, 1f, 1f)),
            startX = inset, endX = size.width - inset))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black),
            startY = inset, endY = size.height - inset))
        val center = Offset(inset + saturation * (size.width - 2 * inset),
            inset + (1f - brightness) * (size.height - 2 * inset))
        drawCircle(Color.Black.copy(alpha = .75f), 11.dp.toPx(), center, style = Stroke(3.dp.toPx()))
        drawCircle(Color.White, 9.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        drawCircle(pickerColor(hue, saturation, brightness), 7.dp.toPx(), center)
    }
}

private fun Modifier.pickerProgress(label: String, value: Float, max: Float, change: (Float) -> Unit) =
    semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..max)
        setProgress { requested ->
            if (requested.isFinite()) { change(requested.coerceIn(0f, max)); true } else false
        }
    }.onKeyEvent {
        if (it.type != KeyEventType.KeyDown) false else when (it.key) {
            Key.DirectionRight, Key.DirectionUp -> { change((value + 1f).coerceAtMost(max)); true }
            Key.DirectionLeft, Key.DirectionDown -> { change((value - 1f).coerceAtLeast(0f)); true }
            Key.MoveHome -> { change(0f); true }
            Key.MoveEnd -> { change(max); true }
            else -> false
        }
    }.focusable()

@Composable
private fun HueStrip(hue: Float, label: String, onChange: (Float) -> Unit, modifier: Modifier) {
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val currentHaptic by rememberUpdatedState(rememberHapticFeedback())
    val currentOnChange by rememberUpdatedState(onChange)
    val ticks = remember { SliderTickGate(hue, 0f..360f, 359) }
    // External updates (initial load, hex input, swatch, reset) never produce a vibration.
    SideEffect { ticks.synchronize(hue) }

    val motion = rememberMonicaSliderMotionEnabled()
    var stripWidthPx by remember { mutableIntStateOf(0) }
    var stripHeightPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }

    val trackThicknessPx = with(density) { MonicaSliderTrackThickness.toPx() }
    val baseWheelDiameterPx = with(density) { MonicaSliderWheelDiameter.toPx() }
    val measuredTrackWidthPx = if (stripWidthPx > 0) minOf(stripWidthPx.toFloat(), trackThicknessPx) else trackThicknessPx
    val insetPx = if (stripHeightPx > 0) {
        (measuredTrackWidthPx / 2f).coerceAtMost((stripHeightPx / 2f - 1f).coerceAtLeast(0f))
    } else {
        measuredTrackWidthPx / 2f
    }
    val travelPx = (stripHeightPx - 2f * insetPx).coerceAtLeast(0f)
    val fraction = (hue / 360f).coerceIn(0f, 1f)
    val targetRotation = monicaSliderWheelRotation(
        fraction = fraction,
        travelPx = travelPx,
        wheelDiameterPx = baseWheelDiameterPx,
    )
    val wheelRotation by if (motion && travelPx > 0f) {
        animateFloatAsState(
            targetValue = targetRotation,
            animationSpec = tween(MonicaSliderWheelRollTweenMs, easing = LinearEasing),
            label = "hueWheelRotation",
        )
    } else {
        rememberUpdatedState(0f)
    }
    val pressScale by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = if (motion) tween(140, easing = FastOutSlowInEasing) else snap(),
        label = "hueWheelPress",
    )
    val wheelPathCache = remember { MonicaSliderWheelPathCache() }
    val outlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    val userChange: (Float) -> Unit = { raw ->
        val next = raw.coerceIn(0f, 360f)
        if (ticks.onUserValue(next, SystemClock.uptimeMillis())) {
            currentHaptic.performSliderTick()
        }
        currentOnChange(next)
    }

    Canvas(
        modifier
            .testTag("picker_hue")
            .onSizeChanged {
                stripWidthPx = it.width
                stripHeightPx = it.height
            }
            .pickerProgress(label, hue, 360f, userChange)
            .colorDrag(onDragStateChange = { isDragging = it }) { p, size ->
                focus.clearFocus()
                val trackW = minOf(size.width, trackThicknessPx)
                val inset = (trackW / 2f).coerceAtMost((size.height / 2f - 1f).coerceAtLeast(0f))
                val travel = (size.height - 2f * inset).coerceAtLeast(1f)
                userChange(((p.y - inset) / travel).coerceIn(0f, 1f) * 360f)
            },
    ) {
        val trackW = minOf(size.width, trackThicknessPx)
        val trackRadius = trackW / 2f
        val inset = trackRadius.coerceAtMost((size.height / 2f - 1f).coerceAtLeast(0f))
        val trackLeft = (size.width - trackW) / 2f
        val travel = (size.height - 2f * inset).coerceAtLeast(0f)

        drawRoundRect(
            brush = Brush.verticalGradient(HueColors, startY = inset, endY = size.height - inset),
            topLeft = Offset(trackLeft, 0f),
            size = Size(trackW, size.height),
            cornerRadius = CornerRadius(trackRadius),
        )
        drawRoundRect(
            color = outlineColor,
            topLeft = Offset(trackLeft, 0f),
            size = Size(trackW, size.height),
            cornerRadius = CornerRadius(trackRadius),
            style = Stroke(1.dp.toPx()),
        )

        val y = inset + fraction * travel
        val thumbCenter = Offset(size.width / 2f, y)
        val wheelDiameter = baseWheelDiameterPx + pressScale * 2.dp.toPx()
        val pureHue = pickerColor(hue, 1f, 1f)
        drawMonicaSliderWheel(
            center = thumbCenter,
            diameterPx = wheelDiameter,
            rotationDegrees = wheelRotation,
            color = Color.White,
            pathCache = wheelPathCache,
            shadowColor = Color.Black.copy(alpha = 0.26f),
            shadowOffsetY = 1.dp.toPx(),
            haloColor = if (pressScale > 0.01f) pureHue.copy(alpha = pressScale * 0.28f) else Color.Transparent,
            haloRadiusPx = wheelDiameter / 2f + 5.dp.toPx(),
            borderColor = Color.Black.copy(alpha = 0.34f),
            borderWidthPx = 1.dp.toPx(),
        )
        drawCircle(
            color = pureHue,
            radius = 4.dp.toPx(),
            center = thumbCenter,
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.22f),
            radius = 4.dp.toPx(),
            center = thumbCenter,
            style = Stroke(1.dp.toPx()),
        )
    }
}

@Composable
private fun PickerValue(label: String, value: Float, max: Float, tag: String, change: (Float) -> Unit) {
    Surface(modifier = Modifier.testTag(tag).pickerProgress(label, value, max, change),
        color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(14.dp)) {
        Text("$label ${value.roundToInt()}%", Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}
