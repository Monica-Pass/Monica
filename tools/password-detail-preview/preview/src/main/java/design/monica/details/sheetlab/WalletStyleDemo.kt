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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import design.monica.details.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.cardwallet.*
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import kotlin.math.*

internal data class Pass(val title: Int, val code: String, val icon: ImageVector, val tone: Color)
internal val walletPasses = listOf(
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
internal fun WalletStyleDemo(onBack: () -> Unit) {
    val motion = LocalExpansionAnimationsEnabled.current
    val scope = rememberCoroutineScope()
    var layered by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(index.toFloat()) }
    var reveal by remember { mutableFloatStateOf(if (open) 1f else 0f) }
    var trail by remember { mutableFloatStateOf(reveal) }
    var shift by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val blend = animateFloatAsState(if (layered) 1f else 0f, if (motion) spring(1f, 155f) else snap(), label = "deck")
    val last = walletPasses.lastIndex
    fun settle(from: Float, to: Float, speed: Float, update: (Float) -> Unit) {
        job?.cancel()
        if (!motion) { update(to); job = null; return }
        job = scope.launch {
            val spec = if (layered) spring(0.86f, 310f, 0.001f) else spring(1f, 195f, 0.001f)
            animate(from, to, speed, spec) { v, _ -> update(v) }
            update(to)
            job = null
        }
    }
    fun expand(show: Boolean, speed: Float = 0f) {
        job?.cancel()
        open = show
        val end = if (show) 1f else 0f
        if (!motion || (reveal == end && trail == end && speed == 0f)) {
            reveal = end
            trail = end
            job = null
            return
        }
        job = scope.launch {
            coroutineScope {
                launch {
                    // On return the lower fan follows the face instead of moving in lockstep.
                    val lag = if (show) 0 else (165 * trail).toInt()
                    val curve = if (show) CubicBezierEasing(.35f, 0f, .68f, 1f)
                        else CubicBezierEasing(.22f, .72f, .29f, 1f)
                    animate(trail, end, animationSpec = tween(if (show) 245 else 485, lag, curve)) { v, _ -> trail = v }
                }
                val spec = if (show) spring(.76f, 198f, .0005f) else spring(.67f, 211f, .0005f)
                animate(reveal, end, speed, spec) { v, _ -> reveal = v.coerceIn(-.4f, 1.06f) }
                reveal = end
            }
            job = null
        }
    }
    fun focus(i: Int, velocity: Float = 0f) {
        index = i
        settle(position, i.toFloat(), velocity) { position = it.coerceIn(0f,last.toFloat()) }
    }
    val inDetail by remember { derivedStateOf { open || reveal != 0f || trail > 0f } }
    val selected by remember { derivedStateOf { if (layered) position.roundToInt() else index } }
    val styles = remember { mutableStateMapOf<Int, FaceStyle>() }
    var editing by remember { mutableIntStateOf(-1) }
    val favorites = remember { mutableStateListOf<Int>() }
    fun back() {
        if (!inDetail) onBack() else if (open || dragging) expand(false)
    }
    BackHandler(inDetail) { back() }
    val changing by remember { derivedStateOf { blend.value > 0f && blend.value < 1f } }
    HighRefreshDuringMotion(dragging || job != null || changing, motion)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp,end = 16.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.df_back)) }
            Box(Modifier.weight(1f).height(60.dp).clipToBounds()) {
                Row(Modifier.fillMaxSize().graphicsLayer { translationY = -size.height * reveal.coerceIn(0f,1f) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(str(R.string.ws_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    listOf(false,true).forEach { mode ->
                        val active = layered == mode
                        Surface(selected = active, onClick = {
                            if (!active && !dragging && !inDetail) {
                                job?.cancel()
                                if (layered) position = index.toFloat() else index = position.roundToInt()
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
                if (inDetail) {
                    Row(Modifier.fillMaxSize().graphicsLayer { translationY = size.height * (1f-reveal.coerceIn(0f,1f)) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(str(walletPasses[selected].title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    }
                }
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
            var raw by remember { mutableFloatStateOf(0f) }
            var initialTrail by remember { mutableFloatStateOf(0f) }
            var initialReveal by remember { mutableFloatStateOf(0f) }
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
                    !layered && !inDetail && initialReveal == 0f && initialTrail == 0f -> position = (position-dy/step*WALLET_STACK_DRAG_RESISTANCE).coerceIn(0f,last.toFloat())
                    paging -> position = (position-dy/pageTravel).coerceIn(max(0,index-1).toFloat(),min(last,index+1).toFloat())
                    extracting || open || reveal != 0f || trail > 0f -> {
                        raw -= dy / travel
                        val edge = raw.coerceIn(0f,1f)
                        val extra = raw-edge
                        val limit = if (raw < 0f) min(.4f, ch*.48f/travel) else .045f
                        reveal = edge + extra / (1f + abs(extra)/limit)
                        val delta = reveal - initialReveal
                        trail = (initialTrail + delta * if (open) .08f else 1f).coerceIn(0f,1f)
                    }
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
                    candidate = if (layered && !open && reveal == 0f && trail == 0f && overflow == 0f &&
                        touch.y >= start && abs(touch.x - constraints.maxWidth / 2f) <= cw / 2f
                    ) ((touch.y-start)/gap).toInt().coerceIn(0,last) else -1
                    val slot = if (candidate >= 0) candidate else index
                    val pose = walletStackPose(slot,position,cw,ch,cw,h*0.47f)
                    travel = max(ch * 0.35f, (if (layered) start + shift + slot*gap else pose.y) - top)
                    initialReveal = reveal
                    initialTrail = trail
                    raw = reveal
                },
                onDragStopped = { speed ->
                    dragging = false
                    if (!layered && !inDetail && initialReveal == 0f && initialTrail == 0f) {
                        val v = walletStackReleaseVelocity(speed,step)
                        focus(walletStackSettleTarget(position,v,last).toInt(),v)
                    } else if (paging) {
                        reveal = 1f
                        trail = 1f
                        val v = (-speed/pageTravel).coerceIn(-5f,5f)
                        val projected = position-index + v*0.19f
                        val direction = if (abs(projected) > 0.28f) projected.sign.toInt() else 0
                        focus((index+direction).coerceIn(0,last),v)
                    } else if (extracting || open || reveal != 0f || trail > 0f) {
                        val v = (-speed/travel).coerceIn(-6f,6f)
                        val threshold = if (extracting) .40f else .58f
                        val show = reveal + v*.145f > threshold
                        val cap = abs((if (show) 1f else 0f) - reveal)*14f
                        expand(show, v.coerceIn(-cap,cap))
                    } else settle(shift,(shift+speed*0.12f).coerceIn(-overflow,0f),0f) { shift = it }
                })) {
                val focused by remember { derivedStateOf { position.roundToInt() } }
                walletPasses.forEachIndexed { i, pass ->
                    val faceShape = RoundedCornerShape(18.dp)
                    WalletFace(pass, styles[i] ?: FaceStyle(), Modifier.align(Alignment.TopCenter).size(w,height)
                        .zIndex(if (layered) i+1f else -abs(i-focused).toFloat())
                        .graphicsLayer {
                            val pose = walletStackPose(i,position,cw,ch,cw,h*0.47f)
                            val p = blend.value
                            val offset = i - position
                            val behind = (-offset).coerceIn(0f,1f)
                            val depth = behind * reveal.coerceIn(0f,1f)
                            val classicY = pose.y - ch*(1f-pose.scale)/2f
                            val progress = reveal.coerceIn(0f,1f)
                            val classicProgress = if (i == index) reveal else if (i < index) progress else trail
                            val destination = when {
                                i == index -> top
                                i < index -> -ch - (index-i)*gap
                                else -> h + (i-index)*gap
                            }
                            val classicScale = pose.scale + ((if (i == index) 1f else .9f)-pose.scale)*classicProgress
                            scaleX = classicScale + (1f-0.055f*depth-classicScale)*p
                            scaleY = scaleX
                            val y = start + shift.coerceIn(-overflow,0f) + i*gap
                            // The outgoing face stays under its successor. Lower cards travel
                            // as a fan, crossing the bottom edge one after another.
                            val below = offset.coerceIn(0f,1f)
                            val target = top + below*pageTravel + max(0f,offset-1f)*gap - behind*top
                            val lead = if (offset == 0f) reveal else reveal.coerceIn(0f,1f)
                            val fan = lead + (trail-lead)*below
                            translationY = (classicY+(destination-classicY)*classicProgress)*(1f-p) + (y+(target-y)*fan)*p
                            alpha = pose.alpha + (1f-depth*depth-pose.alpha)*p
                            shadowElevation = 6.dp.toPx()
                            shape = faceShape
                            clip = true
                        }.clickable {
                            when {
                                open || reveal != 0f || trail > 0f -> expand(false)
                                else -> {
                                    index = i
                                    if (layered) position = i.toFloat()
                                    expand(true)
                                }
                            }
                        }, browsing = { 1f-reveal.coerceIn(0f,1f) }) {
                        val covered = (walletPasses.lastIndex-i).coerceAtMost(1)
                        val classic = (i-position).coerceIn(-1f,1f)
                        val edge = blend.value * covered - (1f-blend.value) * classic
                        edge * (1f-reveal.coerceIn(0f,1f))
                    }
                }
                if (inDetail) {
                    key(selected) {
                        WalletDetails(walletPasses[selected], selected in favorites, { if (it) favorites.add(selected) else favorites.remove(selected) }, { if (open && !dragging) editing = selected }, Modifier.align(Alignment.TopCenter).width(w)
                            .padding(top = height+28.dp).graphicsLayer {
                                val distance = if (layered) abs(position-selected) else 0f
                                val progress = ((reveal-.24f)/.76f).coerceIn(0f,1f)
                                alpha = progress * (1f-distance*2f).coerceIn(0f,1f)
                                translationY = (1f-progress)*size.height + distance*ch
                            })
                    }
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(visible = editing >= 0,
        enter = if (motion) androidx.compose.animation.slideInVertically { it } else androidx.compose.animation.EnterTransition.None,
        exit = if (motion) androidx.compose.animation.slideOutVertically { it } else androidx.compose.animation.ExitTransition.None) {
        val target = remember { editing }
        val neighbors = (1..2).map { offset ->
            val slot = (target + offset) % walletPasses.size
            walletPasses[slot] to (styles[slot] ?: FaceStyle())
        }
        WalletFaceEditor(walletPasses[target], styles[target] ?: FaceStyle(), neighbors, { editing = -1 }) {
            styles[target] = it
            editing = -1
        }
    }
}

@Composable
private fun WalletDetails(pass: Pass, starred: Boolean, star: (Boolean) -> Unit, customize: () -> Unit, modifier: Modifier) {
    val bank = pass.title == R.string.ws_bank
    val colors = MaterialTheme.colorScheme
    var visible by remember { mutableStateOf(false) }
    val number = "0000 0000 0000 " + pass.code
    val expiry = "09/29"
    val cvv = "000"
    Box(modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom=8.dp), verticalAlignment=Alignment.CenterVertically) {
                Surface(shape=CircleShape,color=colors.secondaryContainer) {
                    Row(Modifier.padding(horizontal=10.dp,vertical=5.dp),Arrangement.spacedBy(5.dp),Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CreditCard,null,Modifier.size(16.dp))
                        Text(str(pass.title),style=MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(customize, contentPadding=PaddingValues(horizontal=10.dp,vertical=4.dp)) {
                    Icon(Icons.Rounded.Palette,null,Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp)); Text(str(R.string.ws_customize))
                }
            }
            Surface(shape=groupShape(true,false),color=colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(start=14.dp,end=8.dp,top=6.dp,bottom=14.dp)) {
                    FieldHeading(Icons.Rounded.CreditCard,str(R.string.ws_card_number),number,true)
                    Text(number,style=MaterialTheme.typography.titleLarge.copy(textDirection=TextDirection.Ltr),fontWeight=FontWeight.SemiBold)
                }
            }
            if (bank) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    Surface(Modifier.weight(1f).fillMaxHeight(),shape=RoundedCornerShape(5.dp,5.dp,5.dp,24.dp),color=colors.surfaceContainerHigh) {
                        Column(Modifier.padding(start=12.dp,end=6.dp,top=6.dp,bottom=10.dp)) {
                            FieldHeading(Icons.Rounded.CalendarToday,str(R.string.ws_expiry),expiry,false)
                            Text(expiry,style=MaterialTheme.typography.titleLarge.copy(textDirection=TextDirection.Ltr))
                            Spacer(Modifier.height(8.dp))
                            Surface(shape=CircleShape,color=colors.secondaryContainer) {
                                Text(str(R.string.ws_valid),Modifier.padding(horizontal=10.dp,vertical=3.dp),style=MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Surface(Modifier.weight(1f).fillMaxHeight(),shape=RoundedCornerShape(5.dp,5.dp,24.dp,5.dp),color=colors.surfaceContainerHigh) {
                        Column(Modifier.padding(start=10.dp,end=4.dp,top=6.dp,bottom=6.dp)) {
                            Row(Modifier.height(40.dp),Arrangement.spacedBy(6.dp),Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock,null,Modifier.size(16.dp)); Text("CVV",style=MaterialTheme.typography.labelLarge)
                            }
                            Text(if (visible) cvv else "••••••••",style=MaterialTheme.typography.titleMedium)
                            Row(Modifier.align(Alignment.End)) {
                                IconToggleButton(visible,{visible=it},Modifier.size(40.dp)) {
                                    Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        str(if (visible) R.string.ws_hide else R.string.ws_show),Modifier.size(18.dp))
                                }
                                WalletActions(cvv,true)
                            }
                        }
                    }
                }
            } else WalletField(str(R.string.ws_expiry),expiry,Icons.Rounded.CalendarToday,false,true)
            Row(Modifier.padding(start=6.dp,top=12.dp,bottom=6.dp),Arrangement.spacedBy(8.dp),Alignment.CenterVertically) {
                Icon(Icons.Rounded.CreditCard,null,Modifier.size(18.dp)); Text(str(R.string.ws_info),style=MaterialTheme.typography.titleSmall)
            }
            WalletField(str(R.string.ws_holder), str(R.string.ws_person), Icons.Rounded.Person, true, false) {
                WalletActions(str(R.string.ws_person),true)
            }
            val issuer = str(if (bank) R.string.ws_issuer else pass.title)
            WalletField(str(if (bank) R.string.ws_bank_name else R.string.ws_name),issuer,pass.icon,false,true) {
                WalletActions(issuer,true)
            }
        }
        Surface(Modifier.align(Alignment.BottomEnd).padding(bottom=12.dp),shape=CircleShape,color=colors.tertiaryContainer,shadowElevation=4.dp) {
            Row(Modifier.padding(horizontal=8.dp,vertical=3.dp)) {
                IconToggleButton(starred,star) {
                    Icon(if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,str(R.string.ws_favorite))
                }
                IconButton({},enabled=false) { Icon(Icons.Rounded.Edit,str(R.string.bwp_edit)) }
                IconButton({},enabled=false) { Icon(Icons.Rounded.Delete,str(R.string.hist_delete),tint=colors.error) }
            }
        }
    }
}

@Composable
private fun FieldHeading(icon: ImageVector, title: String, value: String, more: Boolean) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(16.dp))
        Text(title,Modifier.weight(1f).padding(start=6.dp),style=MaterialTheme.typography.labelLarge)
        WalletActions(value,more)
    }
}

@Composable
private fun WalletActions(value: String, more: Boolean) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    IconButton({ clipboard.setText(androidx.compose.ui.text.AnnotatedString(value)) },Modifier.size(40.dp)) {
        Icon(Icons.Rounded.ContentCopy,str(R.string.autofill_dd_suggest_copy),Modifier.size(18.dp))
    }
    if (more) IconButton({},Modifier.size(40.dp),enabled=false) {
        Icon(Icons.Rounded.MoreVert,str(R.string.hist_more),Modifier.size(18.dp))
    }
}

@Composable
private fun WalletField(label: String, value: String, icon: ImageVector, first: Boolean, last: Boolean,
    action: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = groupShape(first,last), color = colors.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(colors.secondaryContainer, RoundedCornerShape(14.dp)), Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), colors.onSecondaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                val direction = if (value.any { it.isLetter() }) TextDirection.Content else TextDirection.Ltr
                Text(value, style = MaterialTheme.typography.titleSmall.copy(textDirection = direction),
                    fontWeight = FontWeight.SemiBold)
            }
            action()
        }
    }
}
