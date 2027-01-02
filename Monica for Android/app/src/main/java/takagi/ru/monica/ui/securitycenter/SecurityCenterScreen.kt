package takagi.ru.monica.ui.securitycenter

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlin.math.PI
import kotlin.math.sin

internal data class StrengthBand(val label: String, val count: Int)
internal data class CenterIssue(val key: String, val label: String, val count: Int?, val icon: androidx.compose.ui.graphics.vector.ImageVector, val detail: String? = null)
internal data class CenterState(
    val title: String, val back: String, val scope: String, val score: Int?, val scoreLabel: String,
    val scan: String, val scanning: Boolean, val motion: Boolean, val strengthTitle: String,
    val strengths: List<StrengthBand>, val reviewTitle: String, val issues: List<CenterIssue>,
    val autoLabel: String, val auto: Boolean,
    val keyScope: takagi.ru.monica.data.SecurityAnalysisScopeOption? = null,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SecurityCenterScreen(
    state: CenterState,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onScope: () -> Unit,
    onAuto: (Boolean) -> Unit,
    onIssue: (CenterIssue) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val largeText = LocalDensity.current.fontScale >= 1.35f
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.background,
        contentColor = colors.onBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(state.title, style = if (largeText) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, state.back) }
                },
                actions = {
                    Surface(
                        onClick = onScope,
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                        modifier = Modifier.padding(end = 12.dp).heightIn(min = 36.dp).widthIn(max = 164.dp).testTag("center_scope"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(state.scope, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background, scrolledContainerColor = colors.surfaceContainerLow),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroCard(state, onScan)
                if (state.strengths.isNotEmpty()) StrengthCard(state)
                if (state.issues.isNotEmpty()) IssueGroup(state, onIssue)
                state.keyScope?.let { PasskeyOverviewCard(it) }
                AutoScanRow(state.autoLabel, state.auto, state.motion, onAuto)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroCard(state: CenterState, onScan: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val largeFont = LocalDensity.current.fontScale >= 1.35f
    val btnRadius by animateDpAsState(if (state.scanning) 14.dp else 24.dp, if (state.motion) spring(stiffness = Spring.StiffnessMediumLow) else snap(), label = "btnR")
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        val details: @Composable (Modifier) -> Unit = { mod ->
            Column(mod, horizontalAlignment = if (largeFont) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    state.scoreLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    textAlign = if (largeFont) TextAlign.Center else TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Button(
                    onClick = onScan,
                    enabled = !state.scanning,
                    shape = RoundedCornerShape(btnRadius),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(colors.primary, colors.onPrimary, colors.secondaryContainer, colors.onSecondaryContainer),
                    modifier = Modifier.testTag("center_scan"),
                ) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(state.scan, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (largeFont) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScoreMedallion(state.score, state.scanning, state.motion, true)
                details(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ScoreMedallion(state.score, state.scanning, state.motion, false)
                details(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScoreMedallion(score: Int?, scanning: Boolean, motion: Boolean, largeFont: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (targetBg, targetFg, targetPoly) = when {
        score == null -> Triple(colors.surfaceContainerHigh, colors.onSurfaceVariant, MaterialShapes.Clover4Leaf)
        score >= 80 -> Triple(colors.primaryContainer, colors.onPrimaryContainer, MaterialShapes.Sunny)
        score >= 55 -> Triple(colors.tertiaryContainer, colors.onTertiaryContainer, MaterialShapes.Cookie9Sided)
        else -> Triple(colors.errorContainer, colors.onErrorContainer, MaterialShapes.Cookie6Sided)
    }
    val cSpec = if (motion) tween<Color>(320) else snap()
    val bg by animateColorAsState(targetBg, cSpec, label = "mBg")
    val fg by animateColorAsState(targetFg, cSpec, label = "mFg")
    val shown by animateIntAsState(score ?: 0, if (motion) tween(480, easing = FastOutSlowInEasing) else snap(), label = "score")
    val progress by animateFloatAsState(if (scanning) 1f else 0f,
        if (motion) spring(0.85f, Spring.StiffnessLow) else snap(), label = "medallionMorph")
    val turn = remember { Animatable(0f) }
    LaunchedEffect(scanning, motion) {
        if (scanning && motion) turn.animateTo(turn.value + 90f, tween(1800, easing = FastOutSlowInEasing))
        else turn.snapTo(0f)
    }
    val morph = remember(targetPoly) { Morph(targetPoly, MaterialShapes.SoftBurst) }
    val shape = remember(morph, progress) { MorphPolygonShape(morph, progress) }
    Box(Modifier.size(if (largeFont) 104.dp else 92.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = turn.value
            scaleX = 1f - progress * 0.06f
            scaleY = scaleX
        }.background(bg, shape))
        if (scanning) {
            if (motion) LoadingIndicator(Modifier.size(44.dp), color = fg)
            else Icon(Icons.Rounded.Shield, null, Modifier.size(40.dp), tint = fg)
        } else {
            val scoreStyle = if (largeFont) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge
            Text(if (score != null) shown.toString() else "—", style = scoreStyle.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = fg, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun StrengthCard(state: CenterState) {
    val colors = MaterialTheme.colorScheme
    val maxCount = (state.strengths.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val wave = remember { Animatable(0f) }
    LaunchedEffect(state.scanning, state.motion) {
        if (state.scanning && state.motion) wave.animateTo(1f, tween(1750, easing = LinearEasing))
        else wave.snapTo(0f)
    }
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(state.strengthTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant, modifier = Modifier.semantics { heading() })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                state.strengths.forEachIndexed { index, band ->
                    val (activeFill, activeNum) = when (index) {
                        0 -> colors.errorContainer to colors.error
                        1 -> colors.tertiaryContainer to colors.tertiary
                        2 -> colors.secondaryContainer to colors.secondary
                        else -> colors.primaryContainer to colors.primary
                    }
                    val active = band.count > 0 || state.scanning
                    val ratio = if (band.count == 0) 0f else band.count.toFloat() / maxCount
                    val phase = (wave.value * 2f - index / 3f).coerceIn(0f, 1f)
                    val lift = (sin(phase * PI).toFloat() * (18f - 28f * ratio)).dp
                    val baseH by animateDpAsState(14.dp + (46.dp * ratio), if (state.motion) spring(0.72f, Spring.StiffnessMediumLow) else snap(), label = "h$index")
                    val shown by animateIntAsState(band.count, if (state.motion) tween(360) else snap(), label = "c$index")
                    val fill by animateColorAsState(if (active) activeFill else colors.surfaceContainerHigh, if (state.motion) tween(260) else snap(), label = "f$index")
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 88.dp), contentAlignment = Alignment.BottomCenter) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(shown.toString(), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = if (active) activeNum else colors.onSurfaceVariant, maxLines = 1)
                                Box(Modifier.fillMaxWidth().height((baseH + lift).coerceAtMost(64.dp)).clip(RoundedCornerShape(14.dp)).background(fill))
                            }
                        }
                        Text(band.label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center, minLines = if (LocalDensity.current.fontScale >= 1.35f) 2 else 1,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IssueGroup(state: CenterState, onIssue: (CenterIssue) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shapes = remember { listOf(MaterialShapes.SoftBurst, MaterialShapes.Cookie7Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided, MaterialShapes.Sunny, MaterialShapes.Circle) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(state.reviewTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp).semantics { heading() })
        state.issues.forEachIndexed { index, issue ->
            val top = if (index == 0) 24.dp else 6.dp
            val bottom = if (index == state.issues.lastIndex) 24.dp else 6.dp
            val rowShape = RoundedCornerShape(top, top, bottom, bottom)
            val flagged = (issue.count ?: 0) > 0
            val (badgeBg, badgeFg) = when {
                !flagged -> colors.surfaceContainerHighest to colors.onSurfaceVariant
                index <= 1 -> colors.errorContainer to colors.onErrorContainer
                index <= 3 -> colors.tertiaryContainer to colors.onTertiaryContainer
                else -> colors.primaryContainer to colors.onPrimaryContainer
            }
            Surface(
                shape = rowShape,
                color = if (index == 0 && flagged) colors.surfaceContainerHigh else colors.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().clip(rowShape).clickable(role = Role.Button) { onIssue(issue) }.testTag("issue_" + issue.key),
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(38.dp).background(badgeBg, shapes[index % shapes.size].toShape()), contentAlignment = Alignment.Center) {
                        Icon(issue.icon, null, tint = badgeFg, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(issue.label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (flagged) FontWeight.SemiBold else FontWeight.Medium)
                        issue.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                    }
                    Surface(shape = CircleShape, color = badgeBg, contentColor = badgeFg) {
                        Text(issue.count?.toString() ?: "–", style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), maxLines = 1)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutoScanRow(label: String, checked: Boolean, motion: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val bg by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceContainerHigh, if (motion) tween(220) else snap(), label = "aBg")
    val fg by animateColorAsState(if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant, if (motion) tween(220) else snap(), label = "aFg")
    Surface(
        shape = shape,
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clip(shape).toggleable(value = checked, role = Role.Switch, onValueChange = onToggle),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(bg, MaterialShapes.Clover4Leaf.toShape()), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, null, tint = fg, modifier = Modifier.size(20.dp))
            }
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class MorphPolygonShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}
