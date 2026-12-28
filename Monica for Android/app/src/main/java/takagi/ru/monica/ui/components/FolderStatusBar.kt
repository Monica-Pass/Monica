package takagi.ru.monica.ui.components

import takagi.ru.monica.ui.haptic.hapticClick
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal enum class FolderTone { Normal, Notice, Error, Locked }

@Composable
internal fun FolderStatusBar(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: FolderTone = FolderTone.Normal,
    busy: Boolean = false,
    action: Modifier = Modifier,
    compactPath: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val motion = localExpressiveMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val (surface, ink) = when (tone) {
        FolderTone.Normal -> colors.primaryContainer to colors.onPrimaryContainer
        FolderTone.Notice -> colors.tertiaryContainer to colors.onTertiaryContainer
        FolderTone.Error -> lerp(colors.surfaceContainer, colors.errorContainer, .55f) to colors.onErrorContainer
        FolderTone.Locked -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    val color by animateColorAsState(surface, if (motion) tween(220) else snap(), label = "folder tone")
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = color, contentColor = ink) {
        Row(
            Modifier.fillMaxWidth().then(action).heightIn(min = 42.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FolderMark(icon, busy, tone == FolderTone.Notice || tone == FolderTone.Error, motion)
            AnimatedContent(
                targetState = label,
                modifier = Modifier.weight(1f).clipToBounds(),
                transitionSpec = {
                    val duration = if (motion) 220 else 0
                    (slideIntoContainer(SlideDirection.Up, tween(duration)) togetherWith
                        slideOutOfContainer(SlideDirection.Up, tween(duration))).using(null)
                },
                label = "folder status text",
            ) { text ->
                Text(
                    text = text,
                    modifier = Modifier.padding(vertical = 7.dp),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = if (compactPath) 1 else Int.MAX_VALUE,
                    overflow = if (compactPath) TextOverflow.MiddleEllipsis else TextOverflow.Clip,
                )
            }
            trailing()
        }
    }
}

@Composable
internal fun FolderBatchStatus(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    running: Boolean,
    processed: Int,
    total: Int,
    onClick: (() -> Unit)?,
    compactPath: Boolean = false,
    tone: FolderTone = FolderTone.Normal,
) {
    FolderStatusBar(
        label = label,
        icon = icon,
        modifier = modifier,
        busy = running,
        tone = tone,
        action = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = hapticClick(onClick)) else Modifier,
        compactPath = compactPath,
    ) {
        if (running) Text("$processed / $total", style = MaterialTheme.typography.labelMedium)
        if (onClick != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp))
    }
}
