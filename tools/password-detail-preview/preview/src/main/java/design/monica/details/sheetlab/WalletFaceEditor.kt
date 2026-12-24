@file:OptIn(ExperimentalMaterial3Api::class)
package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import design.monica.details.R
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.cardwallet.*
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

internal enum class FaceMode { All, Number, Image }
private val blueHills = walletPasses.size + 1
private val redHills = blueHills + 1
private val subscriptionColors = listOf(
    Color(0xff124e56) to Color(0xff77ead1),
    Color(0xff443272) to Color(0xffefb2ff),
    Color(0xff763551) to Color(0xffffbd85),
    Color(0xff1b394c) to Color(0xff7cbfff)
)
private val subscriptionArt = subscriptionColors.indices.map { redHills + 1 + it }

internal data class FaceStyle(
    val mode: FaceMode = FaceMode.All, val holder: Boolean = true, val expiry: Boolean = true,
    val brand: Boolean = true, val subtitle: Boolean = true, val art: Int = 0, val photo: ImageBitmap? = null
)

// The same face is drawn in the deck, the detail header and the live editor.
@Composable
internal fun WalletFace(pass: Pass, style: FaceStyle, modifier: Modifier, browsing: () -> Float = { 0f }, compact: () -> Float) {
    // Positive exposes the top edge (layered), negative the bottom (classic).
    val amount = { kotlin.math.abs(compact()).coerceIn(0f, 1f) }
    val bottom = { (-compact()).coerceIn(0f, 1f) }
    val bank = pass.title == R.string.ws_bank
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val template = walletPasses.getOrNull(style.art - 1) ?: pass
    val vector = style.photo == null && style.art in 0..walletPasses.size
    val subscription = subscriptionColors.getOrNull(style.art - subscriptionArt.first())
    val base = when {
        vector -> template.tone
        style.art == blueHills -> Color(0xff29467a)
        style.art == redHills -> Color(0xff98443f)
        else -> subscription?.first ?: Color(0xff182316)
    }
    val ink = if (vector && base.luminance() > .36f) Color(0xff182316) else Color.White
    val simple = { if (vector && style.mode == FaceMode.All) browsing() else 0f }
    val folded = { maxOf(amount(),simple()) }
    Box(modifier.background(base)) {
        if (style.photo != null) Image(style.photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (vector) {
                val end = if (layoutDirection == LayoutDirection.Ltr) 1f else 0f
                drawCircle(ink.copy(.06f), h*.72f, androidx.compose.ui.geometry.Offset(w*if(end==1f) .94f else .06f,h))
                drawCircle(ink.copy(.05f), h*.44f, androidx.compose.ui.geometry.Offset(w*if(end==1f) .70f else .30f,h*1.08f))
            } else if (subscription != null) {
                val accent = subscription.second
                val center = androidx.compose.ui.geometry.Offset(w * .84f, h * .48f)
                drawRect(Brush.linearGradient(listOf(base, base, accent.copy(.40f))))
                repeat(7) { ring ->
                    drawCircle(accent.copy(.32f), h * (.19f + .097f * ring), center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(h * .014f))
                }
                drawCircle(accent, h * .065f, androidx.compose.ui.geometry.Offset(w * .76f, h * .22f))
            } else {
                val sunX = if (layoutDirection == LayoutDirection.Ltr) .64f else .36f
                drawCircle(if (style.art == blueHills) Color(0xfff4d793) else Color(0xffffb484), h * .16f,
                    androidx.compose.ui.geometry.Offset(w * sunX, h * .31f))
                repeat(4) { i ->
                    val y = h*(.42f+i*.14f)
                    val ridge = Path().apply {
                        moveTo(0f,y); cubicTo(w*.35f,y-h*.43f,w*.45f,y+h*.49f,w,y-h*.12f)
                        lineTo(w,h); lineTo(0f,h); close()
                    }
                    drawPath(ridge,if (i == 0) Color.White.copy(.17f) else Color.Black.copy(.18f))
                }
            }
        }
        if (vector) BoxWithConstraints(Modifier.fillMaxSize()) {
            Icon(template.icon,null,Modifier.align(Alignment.BottomEnd).offset(maxHeight*.06f,maxHeight*.07f)
                .size(maxHeight*.54f).rotate(-14f),ink.copy(.12f))
        }
        if (style.mode == FaceMode.Image) return@Box
        if (style.photo != null) Box(Modifier.fillMaxSize().background(Color.Black.copy(.48f)))
        val large = LocalDensity.current.fontScale > 1.18f
        if (style.mode == FaceMode.All) {
            if (vector) Text("Monica",Modifier.align(Alignment.BottomStart).padding(20.dp)
                .graphicsLayer { alpha = simple()*(1f-amount()) },ink,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.headlineSmall)
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationY = (size.height - 52.dp.toPx()) * bottom()
            }) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 14.dp,end = if (large) 110.dp else 96.dp),
                Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).background(ink.copy(.15f),RoundedCornerShape(11.dp)),Alignment.Center) {
                    Icon(pass.icon,null,Modifier.size(18.dp),ink)
                }
                Text(str(pass.title),color=ink,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            }
            if (bank && style.subtitle) Text(str(R.string.ws_issuer),Modifier.padding(start=53.dp,top=52.dp).graphicsLayer { alpha = 1f-folded() },
                ink, style=MaterialTheme.typography.labelMedium,maxLines=1)
            Row(Modifier.align(Alignment.BottomStart).graphicsLayer { alpha = 1f-folded() }.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(if (style.holder) str(R.string.ws_person) else "",Modifier.weight(1f),ink,
                    maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelLarge)
                if (style.expiry) Text("09 / 29",color=ink,style=MaterialTheme.typography.labelLarge.copy(textDirection=TextDirection.Ltr))
            }
        }
        if (bank && style.brand) Text("VISA",Modifier.align(Alignment.TopEnd).padding(end=16.dp,top=15.dp)
            .graphicsLayer { alpha = 1f-folded() },ink,fontWeight=FontWeight.Black,fontStyle=FontStyle.Italic)
        // Reserve the suffix before laying out the mask. Never ellipsize the identifying digits.
        Box(Modifier.fillMaxSize().padding(horizontal=16.dp).graphicsLayer {
            translationY = (size.height*.57f - 26.dp.toPx()) * (1f-folded()) + (size.height - 52.dp.toPx()) * bottom()
        }) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment=Alignment.CenterVertically) {
                Text(if (large) "••••" else "••••   ••••",Modifier.weight(1f).graphicsLayer { alpha=1f-folded() },
                    ink,style=MaterialTheme.typography.titleMedium,maxLines=1)
                Text("•• "+pass.code,Modifier.graphicsLayer {
                    val zoom=1f+(1f-folded())*(if (large) .06f else .26f)
                    transformOrigin=TransformOrigin(if (layoutDirection==LayoutDirection.Ltr) 1f else 0f,.5f)
                    scaleX=zoom; scaleY=zoom
                },ink,fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.labelLarge.copy(textDirection=TextDirection.Ltr),maxLines=1)
            }
        }
    }
}
@Composable
internal fun WalletFaceEditor(pass: Pass, initial: FaceStyle, neighbors: List<Pair<Pass, FaceStyle>>, close: () -> Unit, save: (FaceStyle)->Unit) {
    var draft by remember { mutableStateOf(initial) }
    var stack by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val motion = LocalExpansionAnimationsEnabled.current
    val progress = animateFloatAsState(if (stack) 1f else 0f,if (motion) spring(.86f,280f) else snap(),label="stack sample")
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy=true
            crop=CardFaceImageProcessor.decode(context,uri).getOrNull()
            error=crop==null
            busy=false
        }
    }
    BackHandler { if (crop!=null) { if (!busy) crop=null } else close() }
    crop?.let { source ->
        CardFaceCropper(source,busy,if (error) R.string.ws_error else null,{ crop=null; error=false },{ region ->
            scope.launch {
                busy=true
                CardFaceImageProcessor.crop(source,region).onSuccess {
                    draft=draft.copy(photo=it.preview.asImageBitmap(),art=0)
                    it.bytes.fill(0)
                    crop=null; error=false
                }.onFailure { error=true }
                busy=false
            }
        })
        return
    }
    val colors = MaterialTheme.colorScheme
    var contentTab by remember { mutableStateOf(false) }
    var subscriptions by remember { mutableStateOf(false) }
    val builtIns = remember(pass) {
        listOf(0, blueHills, redHills) + walletPasses.indices.filter { walletPasses[it] != pass }.map { it + 1 }
    }
    val selectedArt = if (draft.photo == null) draft.art else -1
    fun choose(art: Int) {
        draft = draft.copy(art = art, photo = null)
        error = false
        gallery = false
    }
    Column(
        Modifier.fillMaxSize().background(colors.surface).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent() }
        }.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(close) { Icon(Icons.Rounded.Close, str(R.string.cancel)) }
            Text(str(R.string.ws_customize), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FilledTonalIconToggleButton(stack, { stack = it }) {
                Icon(if (stack) Icons.Rounded.CreditCard else Icons.Rounded.Layers, str(R.string.ws_peek), Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            Button({ save(draft) }, enabled = !busy, contentPadding = PaddingValues(horizontal = 16.dp)) {
                Text(str(R.string.ws_save))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 522.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
            val short = maxHeight < 470.dp
            val tileWidth = (maxWidth - 16.dp) / 3
            val scroll = rememberScrollState()
            val width = if (short) minOf(maxWidth, 320.dp) else minOf(maxWidth, maxHeight * .67f)
            Column(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(scroll) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(width).aspectRatio(1.586f).clip(RoundedCornerShape(20.dp))) {
                    WalletFace(pass, draft, Modifier.fillMaxSize()) { progress.value }
                    neighbors.forEachIndexed { index, (other, appearance) ->
                        WalletFace(other, appearance, Modifier.fillMaxSize().graphicsLayer {
                            translationY = size.height + ((index + 1) * 52.dp.toPx() - size.height) * progress.value
                        }.clip(RoundedCornerShape(18.dp))) { progress.value }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(R.string.ws_artwork, R.string.ws_content).forEachIndexed { i, title ->
                        val active = contentTab == (i == 1)
                        val ink = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
                        val shape = if (active) CircleShape else if (i == 0) RoundedCornerShape(28.dp, 8.dp, 8.dp, 28.dp)
                            else RoundedCornerShape(8.dp, 28.dp, 28.dp, 8.dp)
                        Row(Modifier.weight(1f).fillMaxHeight().clip(shape)
                            .background(if (active) colors.primaryContainer else colors.surfaceContainerHigh)
                            .selectable(active, role = Role.Tab) { contentTab = i == 1 }
                            .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (i == 0) Icons.Rounded.Palette else Icons.Rounded.Tune, null, Modifier.size(19.dp), ink)
                            Text(str(title), color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                    }
                }
                key(contentTab) {
                    Column(Modifier.fillMaxWidth().then(if (short) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        .padding(top = 10.dp, bottom = 12.dp)) {
                        if (!contentTab) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(str(R.string.ws_builtin), Modifier.weight(1f).padding(start = 4.dp),
                                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                TextButton({ subscriptions = false; gallery = true }, enabled = !busy) {
                                    Text(str(R.string.ws_browse))
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                                }
                            }
                            val strip = rememberLazyListState()
                            LaunchedEffect(selectedArt) {
                                val index = builtIns.indexOf(selectedArt)
                                val fullyVisible = strip.layoutInfo.visibleItemsInfo.any {
                                    it.index == index && it.offset >= 0 && it.offset + it.size <= strip.layoutInfo.viewportEndOffset
                                }
                                if (index >= 0 && !fullyVisible) {
                                    if (motion) strip.animateScrollToItem(index) else strip.scrollToItem(index)
                                }
                            }
                            LazyRow(Modifier.fillMaxWidth().selectableGroup(), state = strip,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(builtIns, key = { it }) { art ->
                                    ArtworkTile(pass, art, selectedArt == art, !busy, Modifier.width(tileWidth)) { choose(art) }
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            ArtworkSource(Icons.Rounded.Subscriptions, R.string.ws_subscription, null,
                                first = true, enabled = !busy, active = selectedArt in subscriptionArt) {
                                subscriptions = true
                                gallery = true
                            }
                            Spacer(Modifier.height(3.dp))
                            ArtworkSource(Icons.Rounded.AddPhotoAlternate, R.string.ws_local, R.string.ws_formats,
                                first = false, enabled = !busy, active = draft.photo != null) {
                                picker.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
                            }
                            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (error) Text(str(R.string.ws_error), color = colors.error)
                        } else {
                            Spacer(Modifier.height(8.dp))
                            FaceChoices(listOf(str(R.string.ws_all), str(R.string.ws_only), str(R.string.ws_image)), draft.mode.ordinal) {
                                draft = draft.copy(mode = FaceMode.entries[it])
                            }
                            Spacer(Modifier.height(14.dp))
                            val bank = pass.title == R.string.ws_bank
                            val fields = buildList {
                                if (draft.mode == FaceMode.All) {
                                    if (bank) add(R.string.ws_bank_name to draft.subtitle)
                                    add(R.string.ws_holder to draft.holder)
                                    add(R.string.ws_expiry to draft.expiry)
                                }
                                if (bank && draft.mode != FaceMode.Image) add(R.string.ws_brand to draft.brand)
                            }
                            Column(Modifier.fillMaxWidth().then(if (motion) Modifier.animateContentSize() else Modifier),
                                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                fields.forEachIndexed { i, (label, value) ->
                                    Row(Modifier.fillMaxWidth().clip(groupShape(i == 0, i == fields.lastIndex)).background(colors.surfaceContainer)
                                        .toggleable(value, role = Role.Switch) { checked ->
                                            draft = when (label) {
                                                R.string.ws_holder -> draft.copy(holder = checked)
                                                R.string.ws_expiry -> draft.copy(expiry = checked)
                                                R.string.ws_bank_name -> draft.copy(subtitle = checked)
                                                else -> draft.copy(brand = checked)
                                            }
                                        }.padding(horizontal = 16.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(str(label), Modifier.weight(1f))
                                        Switch(value, null)
                                    }
                                }
                            }
                        }
                        TextButton({ draft = FaceStyle(); stack = false; error = false },
                            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), enabled = !busy) {
                            Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str(R.string.ws_reset))
                        }
                    }
                }
            }
        }
    }
    if (gallery) ModalBottomSheet(onDismissRequest = { gallery = false }) {
        val items = if (subscriptions) subscriptionArt else builtIns
        Text(str(if (subscriptions) R.string.ws_demo_sub else R.string.ws_builtin),
            Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { art ->
                        ArtworkTile(pass, art, selectedArt == art, !busy, Modifier.weight(1f)) { choose(art) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtworkSource(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, hint: Int?,
    first: Boolean, enabled: Boolean, active: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(groupShape(first, !first)).background(colors.surfaceContainer)
        .semantics { selected = active }.clickable(enabled = enabled, onClick = onClick)
        .heightIn(min = 66.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(if (first) colors.tertiaryContainer else colors.secondaryContainer,
            if (first) CircleShape else RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp), if (first) colors.onTertiaryContainer else colors.onSecondaryContainer)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(str(title), style = MaterialTheme.typography.titleSmall)
            if (hint != null) Text(str(hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (active) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), colors.primary)
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), colors.onSurfaceVariant)
    }
}

@Composable
private fun ArtworkTile(pass: Pass, art: Int, selected: Boolean, enabled: Boolean, modifier: Modifier, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = if (art == 0) str(R.string.ws_default_art) else str(R.string.ws_art_index, art)
    val shape = RoundedCornerShape(15.dp)
    Box(modifier.aspectRatio(1.586f).clip(shape)
        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = choose)
        .semantics { contentDescription = label }
        .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier).padding(4.dp)) {
        WalletFace(pass, FaceStyle(mode = FaceMode.Image, art = art), Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp))) { 0f }
        if (selected) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.BottomEnd).padding(5.dp)
            .background(colors.primary, CircleShape).size(22.dp).padding(3.dp), colors.onPrimary)
    }
}

@Composable
private fun FaceChoices(labels: List<String>, selected: Int, onSelect: (Int)->Unit) {
    val motion = LocalExpansionAnimationsEnabled.current
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        listOf(Icons.Rounded.CreditCard, Icons.Rounded.Pin, Icons.Rounded.Image).forEachIndexed { i,icon ->
            val active=i==selected
            val weight by animateFloatAsState(if(active) 1.12f else .94f,if(motion) spring(.8f,380f) else snap(),label="choice")
            val radius by animateDpAsState(if(active) 22.dp else 6.dp,if(motion) spring(.8f,380f) else snap(),label="corner")
            val start=if(i==0) 22.dp else radius
            val end=if(i==2) 22.dp else radius
            Column(Modifier.weight(weight).fillMaxHeight().clip(RoundedCornerShape(start,end,end,start))
                .background(if(active) colors.primaryContainer else colors.surfaceContainer)
                .selectable(active,role=Role.RadioButton) { onSelect(i) }.padding(vertical=10.dp,horizontal=3.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                val ink=if(active) colors.onPrimaryContainer else colors.onSurfaceVariant
                Icon(icon,null,Modifier.size(21.dp),ink)
                Text(labels[i],style=MaterialTheme.typography.labelLarge,color=ink,textAlign=TextAlign.Center)
            }
        }
    }
}
