@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import design.monica.details.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.cardwallet.*
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import kotlin.math.*

private data class Pass(val title: Int, val code: String, val icon: ImageVector, val tone: Color)
private val passes = listOf(
    Pass(R.string.ws_transit, "2086", Icons.Rounded.Train, Color(0xff3457d5)),
    Pass(R.string.ws_bank, "6931", Icons.Rounded.AccountBalance, Color(0xffbf3658)),
    Pass(R.string.ws_cafe, "4570", Icons.Rounded.LocalCafe, Color(0xff126859)),
    Pass(R.string.ws_member, "9284", Icons.Rounded.Loyalty, Color(0xff6943ad)),
    Pass(R.string.ws_library, "1638", Icons.Rounded.MenuBook, Color(0xffffbc81)),
    Pass(R.string.ws_gym, "5702", Icons.Rounded.FitnessCenter, Color(0xff244762)),
    Pass(R.string.ws_cinema, "3017", Icons.Rounded.Movie, Color(0xff9d3375)),
    Pass(R.string.ws_travel, "8042", Icons.Rounded.Flight, Color(0xffc5dc81)),
)

@Composable
private fun WalletFace(pass: Pass, modifier: Modifier) {
    val ink = if (pass.tone.luminance() > 0.36f) Color(0xff1a181f) else Color.White
    Box(modifier.background(pass.tone).drawBehind {
        drawCircle(ink.copy(0.06f), size.height * 0.72f, Offset(size.width * 0.94f, size.height))
        drawCircle(ink.copy(0.05f), size.height * 0.44f, Offset(size.width * 0.70f, size.height * 1.08f))
    }) {
        Icon(pass.icon, null, Modifier.align(Alignment.BottomEnd).offset(12.dp,14.dp).size(112.dp).rotate(-14f), ink.copy(0.12f))
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).background(ink.copy(0.14f), RoundedCornerShape(10.dp)), Alignment.Center) {
                Icon(pass.icon, null, Modifier.size(18.dp), ink)
            }
            Text(str(pass.title), Modifier.weight(1f), ink, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text("•• " + pass.code, color = ink, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge)
        }
        Text("Monica", Modifier.align(Alignment.BottomStart).padding(20.dp), ink, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun WalletStyleDemo(onBack: () -> Unit) {
    val motion = LocalExpansionAnimationsEnabled.current
    val scope = rememberCoroutineScope()
    var layered by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(index.toFloat()) }
    var reveal by remember { mutableFloatStateOf(if (open) 1f else 0f) }
    var shift by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val blend = animateFloatAsState(if (layered) 1f else 0f, if (motion) spring(1f, 155f) else snap(), label = "deck")
    val last = passes.lastIndex
    fun settle(from: Float, to: Float, speed: Float, update: (Float) -> Unit) {
        job?.cancel()
        if (!motion) { update(to); job = null; return }
        job = scope.launch {
            val spec = if (layered) spring(0.88f, 248f, 0.001f) else spring(1f, 195f, 0.001f)
            animate(from, to, speed, spec) { v, _ -> update(v) }
            update(to)
            job = null
        }
    }
    fun expand(show: Boolean, speed: Float = 0f) {
        open = show
        settle(reveal, if (show) 1f else 0f, speed) { reveal = it.coerceIn(0f,1f) }
    }
    fun focus(i: Int, velocity: Float = 0f) {
        index = i
        settle(position, i.toFloat(), velocity) { position = it.coerceIn(0f,last.toFloat()) }
    }
    fun back() { if (open || reveal > 0f) expand(false) else onBack() }
    BackHandler(open || reveal > 0f) { expand(false) }
    val changing by remember { derivedStateOf { blend.value > 0f && blend.value < 1f } }
    HighRefreshDuringMotion(dragging || job != null || changing, motion)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp,end = 16.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.df_back)) }
            Text(str(R.string.ws_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
            listOf(false,true).forEach { mode ->
                val active = layered == mode
                Surface(selected = active, onClick = {
                    if (!active && !dragging) {
                        job?.cancel()
                        position = index.toFloat()
                        expand(false)
                        layered = mode
                    }
                }, shape = if (active) CircleShape else RoundedCornerShape(if (mode) 6.dp else 24.dp, if (mode) 24.dp else 6.dp,
                    if (mode) 24.dp else 6.dp, if (mode) 6.dp else 24.dp),
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                        if (LocalDensity.current.fontScale <= 1.15f) {
                            Icon(if (mode) Icons.Rounded.Layers else Icons.Rounded.ViewCarousel, null, Modifier.size(18.dp))
                        }
                        Text(str(if (mode) R.string.ws_flat else R.string.ws_classic), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.width(3.dp))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            val w = minOf(maxWidth-32.dp, 490.dp, maxHeight*1.1f)
            val height = w/1.586f
            val h = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val ch = with(density) { height.toPx() }
            val cw = with(density) { w.toPx() }
            val gap = with(density) { 52.dp.toPx() }
            val top = with(density) { 12.dp.toPx() }
            val overflow = max(0f, 2*top + last*gap + ch - h)
            val start = max(top, h - top - ch - last*gap)
            val step = ch*0.9f
            var candidate by remember { mutableIntStateOf(-1) }
            var extracting by remember { mutableStateOf(false) }
            var paging by remember { mutableStateOf(false) }
            var fromCard by remember { mutableStateOf(false) }
            val pageTravel = max(ch, h - top)
            var travel by remember { mutableFloatStateOf(1f) }
            val drag = rememberDraggableState { dy ->
                // Pulling the active face down dismisses it. Swipe the space below to go back.
                if (layered && open && reveal >= 0.999f && !extracting &&
                    ((dy < 0 && index < last) || (!fromCard && dy > 0 && index > 0))) {
                    paging = true
                }
                if (candidate >= 0 && dy < 0f) {
                    index = candidate
                    position = index.toFloat()
                    candidate = -1
                    extracting = true
                }
                when {
                    !layered -> position = (position-dy/step*WALLET_STACK_DRAG_RESISTANCE).coerceIn(0f,last.toFloat())
                    paging -> position = (position-dy/pageTravel).coerceIn(max(0,index-1).toFloat(),min(last,index+1).toFloat())
                    extracting || open || reveal > 0f -> reveal = (reveal-dy/travel).coerceIn(0f,1f)
                    else -> shift = (shift+dy).coerceIn(-overflow,0f)
                }
            }
            Box(Modifier.fillMaxSize().draggable(drag, Orientation.Vertical,
                onDragStarted = { touch ->
                    job?.cancel()
                    job = null
                    dragging = true
                    extracting = false
                    fromCard = touch.y <= top + ch
                    paging = layered && open && abs(position-index) > 0.001f
                    // A scrollable deck keeps its scroll gesture until a card is tapped.
                    candidate = if (layered && !open && reveal == 0f && overflow == 0f &&
                        touch.y >= start && abs(touch.x - constraints.maxWidth / 2f) <= cw / 2f
                    ) ((touch.y-start)/gap).toInt().coerceIn(0,last) else -1
                    val slot = if (candidate >= 0) candidate else index
                    travel = max(ch * 0.65f, start + shift + slot*gap - top)
                },
                onDragStopped = { speed ->
                    dragging = false
                    if (!layered) {
                        val v = walletStackReleaseVelocity(speed,step)
                        focus(walletStackSettleTarget(position,v,last).toInt(),v)
                    } else if (paging) {
                        val v = (-speed/pageTravel).coerceIn(-5f,5f)
                        val projected = position-index + v*0.15f
                        val direction = if (abs(projected) > 0.23f) projected.sign.toInt() else 0
                        focus((index+direction).coerceIn(0,last),v)
                    } else if (extracting || open || reveal > 0f) {
                        val v = (-speed/travel).coerceIn(-4f,4f)
                        val threshold = if (extracting) 0.35f else 0.62f
                        expand(reveal + v*0.12f > threshold,v)
                    } else settle(shift,(shift+speed*0.12f).coerceIn(-overflow,0f),0f) { shift = it }
                })) {
                val focused by remember { derivedStateOf { position.roundToInt() } }
                passes.forEachIndexed { i, pass ->
                    val faceShape = RoundedCornerShape(18.dp)
                    WalletFace(pass, Modifier.align(Alignment.TopCenter).size(w,height)
                        .zIndex(if (layered) i+1f else -abs(i-focused).toFloat())
                        .graphicsLayer {
                            val pose = walletStackPose(i,position,cw,ch,cw,h*0.47f)
                            val p = blend.value
                            val offset = i - position
                            val behind = (-offset).coerceIn(0f,1f)
                            val depth = behind * reveal
                            scaleX = pose.scale + (1f-0.055f*depth-pose.scale)*p
                            scaleY = scaleX
                            val y = start + shift.coerceIn(-overflow,0f) + i*gap
                            // The outgoing face stays under its successor. Lower cards travel
                            // as a fan, crossing the bottom edge one after another.
                            val below = offset.coerceIn(0f,1f)
                            val target = top + below*pageTravel + max(0f,offset-1f)*gap - behind*top
                            val fan = reveal * (1f + (1f-reveal)*below*0.64f)
                            translationY = (pose.y-ch*(1f-pose.scale)/2f)*(1f-p) + (y+(target-y)*fan)*p
                            alpha = pose.alpha + (1f-depth*depth-pose.alpha)*p
                            shadowElevation = 6.dp.toPx()
                            shape = faceShape
                            clip = true
                        }.clickable {
                            when {
                                open || reveal > 0f -> expand(false)
                                layered -> { index = i; position = i.toFloat(); expand(true) }
                                else -> focus(i)
                            }
                        })
                }
                val details by remember { derivedStateOf { reveal > 0.48f } }
                if (details) {
                    val pass = passes[focused]
                    Column(Modifier.align(Alignment.TopCenter).padding(top = height+28.dp).width(w)
                        .graphicsLayer {
                            val visible = ((reveal-0.48f)/0.52f).coerceIn(0f,1f) *
                                (1f-abs(position-focused)*3f).coerceIn(0f,1f)
                            alpha = visible * blend.value
                            translationY = (1f-visible)*ch*0.55f
                        }.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(str(R.string.ws_name) to str(pass.title), str(R.string.ws_number) to "••••  " + pass.code).forEachIndexed { n, pair ->
                            Surface(shape = groupShape(n == 0,n == 1), color = MaterialTheme.colorScheme.surfaceContainer) {
                                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(pair.first, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(pair.second, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
