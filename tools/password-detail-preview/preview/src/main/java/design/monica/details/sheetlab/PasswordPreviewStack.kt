package design.monica.details.sheetlab

import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import sh.calvin.reorderable.ReorderableColumn
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.AndroidInteractionHapticDevice
import takagi.ru.monica.ui.haptic.dispatchInteractionHaptic
import takagi.ru.monica.ui.password.*

// Mirrors StackedPasswordGroup's frame. Header, measurement and motion use the app sources.
@Composable
internal fun PasswordPreviewStack(
    order: List<Int>,
    effectiveExpanded: Boolean,
    choosing: Boolean,
    onToggleExpand: () -> Unit,
    onOrder: (List<Int>) -> Unit,
    entry: @Composable (Int, Modifier) -> Unit,
) {
    val view = LocalView.current
    val haptics = remember(view) { AndroidInteractionHapticDevice(view.context, view) }
    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val animateExpansion = LocalExpansionAnimationsEnabled.current
    val stackTransition = updateTransition(
        targetState = effectiveExpanded,
        label = "password_stack_transition"
    )
    HighRefreshDuringMotion(
        active = stackTransition.currentState != stackTransition.targetState || stackTransition.isRunning,
        enabled = animateExpansion,
    )
    val stackMotion = stackTransition.rememberPasswordStackMotion()

    // Keep the expanded list mounted only while expanded or actively collapsing;
    // collapsed stacks and reduced-motion snaps immediately drop hidden credentials.
    val showExpandedBody = if (animateExpansion) {
        effectiveExpanded || stackTransition.currentState || stackTransition.isRunning
    } else {
        effectiveExpanded
    }

    Box(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
    ) {
        // Two shallow layers follow the front card's measured height, regardless
        // of item count, subtitle presence or font size. Reserve their 4dp overhang above.
        // ModulateAlpha avoids an offscreen buffer for every visible stack.
        for (i in 2 downTo 1) {
            val scaleFactor = 1f - (i * 0.02f)
            val baseLayerAlpha = 0.7f - (i * 0.2f)

            Card(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val p = stackMotion.spatialProgress().coerceIn(0f, 1f)
                        val currentStackAlpha = 1f - smoothstep(0f, 0.45f, p)
                        scaleX = scaleFactor
                        alpha = baseLayerAlpha * currentStackAlpha
                        translationY = (i * 2).dp.toPx()
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                elevation = CardDefaults.cardElevation(defaultElevation = (i * 1.5).dp),
                colors = cardColors,
                shape = RoundedCornerShape(14.dp)
            ) {}
        }

        AnimatedStackCard(stackMotion, Modifier.fillMaxWidth(), cardColors) {
            PasswordStackCardLayout(
                motion = stackMotion,
                header = {
                    PasswordStackHeader(
                        collapsedTitle = "accounts.google.com",
                        website = "https://accounts.google.com/",
                        passwordCount = order.size,
                        effectiveExpanded = effectiveExpanded,
                        isGroupFavorited = false,
                        isSelectionMode = false,
                        isSelected = false,
                        motion = stackMotion,
                        onToggleExpand = onToggleExpand,
                        onToggleGroupSelection = {  },
                    )
                },
                body = if (showExpandedBody) {
                    {
                        val edgeInteractionSource = remember { MutableInteractionSource() }
                        val edgeContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
                        val edgeBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        val edgeHitWidth = 14.dp
                        val edgeHitHeight = 12.dp
                        val edgeTapModifier = Modifier.clickable(
                            interactionSource = edgeInteractionSource,
                            indication = null,
                            onClick = onToggleExpand
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (!effectiveExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                        ) {
                            // 分隔线：贴齐变形中的头部下缘，随展开进度平滑浮现
                            HorizontalDivider(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .graphicsLayer {
                                        val p = stackMotion.spatialProgress().coerceIn(0f, 1f)
                                        alpha = smoothstep(0.18f, 0.58f, p)
                                    },
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )

                            // 📦 密码列表内容：从头部下方柔和舒展展开，不与头部重叠
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val p = stackMotion.spatialProgress().coerceIn(0f, 1f)
                                        alpha = smoothstep(0.06f, 0.50f, p)
                                        translationY = -10.dp.toPx() * (1f - p)
                                        // Nested card surfaces need normal group alpha compositing.
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(edgeContainerColor)
                                    .border(
                                        width = 1.dp,
                                        color = edgeBorderColor,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                            ) {
                                ReorderableColumn(
                                    list = order,
                                    onSettle = { from, to ->
                                        if (from != to) onOrder(order.toMutableList().apply { add(to, removeAt(from)) })
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(edgeHitWidth, edgeHitHeight),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) { _, id, _ ->
                                    ReorderableItem {
                                        // A fresh press is required after entering selection mode.
                                        val handle = if (choosing) Modifier.longPressDraggableHandle(
                                            onDragStarted = { dispatchInteractionHaptic(true, 1, haptics) },
                                        ) else Modifier
                                        key(id) { entry(id, handle) }
                                    }
                                }
                                // Expanded state edge zones: only these non-card areas collapse the stack.
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(edgeHitHeight)
                                        .then(edgeTapModifier)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(edgeHitHeight)
                                        .then(edgeTapModifier)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(edgeHitWidth)
                                        .fillMaxHeight()
                                        .then(edgeTapModifier)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(edgeHitWidth)
                                        .fillMaxHeight()
                                        .then(edgeTapModifier)
                                )
                            }
                        }
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun AnimatedStackCard(
    motion: PasswordStackMotion,
    modifier: Modifier,
    colors: CardColors,
    content: @Composable ColumnScope.() -> Unit
) {
    // Read animated decoration in the drawing phase. Passing a new elevation to
    // Card on every frame also starts Material's own elevation animation.
    Card(
        modifier = modifier.graphicsLayer {
            val p = motion.spatialProgress().coerceIn(0f, 1f)
            shape = RoundedCornerShape(lerp(14.dp, 16.dp, p))
            shadowElevation = lerp(6.dp, 4.dp, p).toPx()
            clip = true
        },
        shape = RectangleShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = colors,
        content = content
    )
}
