package takagi.ru.monica.ui.screens

import android.util.DisplayMetrics
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.scale.LocalInterfaceScaleMoving
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import takagi.ru.monica.ui.components.MonicaSlider as Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import takagi.ru.monica.ui.scale.LocalInterfaceScalePreview
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import takagi.ru.monica.R
import takagi.ru.monica.data.InterfaceScale

@Composable
fun InterfaceScaleSettingsItem(
    scalePercent: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sectionShape: androidx.compose.ui.graphics.Shape? = null,
    displayPercent: Int? = null
) {
    val baseDensityDpi = LocalConfiguration.current.densityDpi
    val normalizedPercent = InterfaceScale.resolveSystemPercent(scalePercent, displayPercent)
    val effectiveDpi = InterfaceScale.calculateEffectiveDpi(
        baseDensityDpi = baseDensityDpi,
        percent = normalizedPercent
    )

    SettingsItem(
        icon = Icons.Default.Tune,
        setting = Setting.INTERFACE_SCALE_TITLE,
        subtitle = stringResource(
            R.string.interface_scale_current,
            InterfaceScale.displayPercent(normalizedPercent).roundToInt(),
            effectiveDpi
        ),
        onClick = onClick,
        modifier = modifier,
        sectionShape = sectionShape
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterfaceScaleSelectionSheet(
    currentPercent: Int,
    onDisplayPercentChanged: (Int) -> Unit,
    onDismiss: () -> Unit,
    currentDisplayPercent: Int? = null
) {
    val preview = LocalInterfaceScalePreview.current
    DisposableEffect(preview) { onDispose { preview?.value = null } }
    val configuration = LocalConfiguration.current
    val systemDensity = remember(configuration.densityDpi, configuration.fontScale) {
        Density(
            density = configuration.densityDpi / DisplayMetrics.DENSITY_DEFAULT.toFloat(),
            fontScale = configuration.fontScale
        )
    }

    CompositionLocalProvider(LocalDensity provides systemDensity) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            InterfaceScaleSheetContent(
                currentPercent = currentPercent,
                baseDensityDpi = configuration.densityDpi,
                onDisplayPercentChanged = onDisplayPercentChanged,
                currentDisplayPercent = currentDisplayPercent,
                onPreview = { preview?.value = it },
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun InterfaceScaleSheetContent(
    currentPercent: Int,
    baseDensityDpi: Int,
    onDisplayPercentChanged: (Int) -> Unit,
    onDismiss: () -> Unit,
    onPreview: (Int) -> Unit,
    currentDisplayPercent: Int? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    HighRefreshDuringMotion(dragging || LocalInterfaceScaleMoving.current)
    val normalizedCurrentPercent = InterfaceScale.resolveSystemPercent(currentPercent, currentDisplayPercent)
    var draftPercent by remember(normalizedCurrentPercent) {
        mutableIntStateOf(currentDisplayPercent ?: InterfaceScale.displayPercent(normalizedCurrentPercent).roundToInt())
    }
    var edited by remember(normalizedCurrentPercent) { mutableStateOf(false) }
    val effectiveDpi = InterfaceScale.calculateEffectiveDpi(
        baseDensityDpi = baseDensityDpi,
        percent = if (edited) InterfaceScale.resolveSystemPercent(currentPercent, draftPercent)
            else normalizedCurrentPercent
    )
    val displayPercent = draftPercent
    val currentStateDescription = stringResource(
        R.string.interface_scale_current,
        displayPercent,
        effectiveDpi
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.interface_scale_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.interface_scale_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cancel)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${displayPercent}%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "$effectiveDpi DPI",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Slider(
            interactionSource = interaction,
            value = InterfaceScale.normalizeDisplayPercent(displayPercent).toFloat(),
            onValueChange = { value ->
                edited = true
                draftPercent = InterfaceScale.normalizeDisplayPercent(value.roundToInt())
                onPreview(draftPercent)
            },
            onValueChangeFinished = {
                if (currentDisplayPercent != draftPercent) {
                    onDisplayPercentChanged(draftPercent)
                }
            },
            valueRange = InterfaceScale.MIN_DISPLAY_PERCENT.toFloat()..InterfaceScale.MAX_DISPLAY_PERCENT.toFloat(),
            steps = InterfaceScale.MAX_DISPLAY_PERCENT - InterfaceScale.MIN_DISPLAY_PERCENT - 1,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    stateDescription = currentStateDescription
                }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${InterfaceScale.MIN_DISPLAY_PERCENT}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${InterfaceScale.MAX_DISPLAY_PERCENT}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(
            onClick = {
                edited = true
                draftPercent = 100
                onPreview(100)
                onDisplayPercentChanged(100)
            },
            enabled = draftPercent != 100,
            modifier = Modifier.align(Alignment.End)
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.interface_scale_reset))
        }
    }
}
