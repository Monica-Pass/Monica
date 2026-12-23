@file:OptIn(ExperimentalMaterial3Api::class)
package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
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
    val base = if (vector) template.tone else if (style.art == walletPasses.size+1) Color(0xff29467a) else Color(0xff98443f)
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
            } else {
                drawCircle(if (style.art == walletPasses.size+1) Color(0xfff4d793) else Color(0xffffb484), h*.21f,
                    androidx.compose.ui.geometry.Offset(w*.74f,h*.4f))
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
                    val zoom=1f+(1f-folded())*.26f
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
    Column(Modifier.fillMaxSize().background(colors.surface).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }.safeDrawingPadding(),horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(start=4.dp,end=12.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(close) { Icon(Icons.Rounded.Close,str(R.string.cancel)) }
            Text(str(R.string.ws_customize),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,
                maxLines=1,overflow=TextOverflow.Ellipsis)
            Button({ save(draft) },enabled=!busy) { Text(str(R.string.ws_save)) }
        }
        BoxWithConstraints(Modifier.weight(1f).widthIn(max=522.dp).fillMaxWidth().padding(horizontal=16.dp)) {
            val width=minOf(maxWidth,maxHeight*.69f)
            Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.width(width).aspectRatio(1.586f).clip(RoundedCornerShape(18.dp))) {
                    WalletFace(pass,draft,Modifier.fillMaxSize()) { progress.value }
                    neighbors.forEachIndexed { index, (other, appearance) ->
                        WalletFace(other, appearance, Modifier.fillMaxSize().graphicsLayer {
                            translationY = size.height + ((index+1)*52.dp.toPx()-size.height)*progress.value
                        }.clip(RoundedCornerShape(18.dp))) { progress.value }
                    }
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(str(R.string.ws_peek),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                    IconToggleButton(stack,{stack=it},Modifier,
                        colors=IconButtonDefaults.filledIconToggleButtonColors(containerColor=colors.surface.copy(.92f),contentColor=colors.onSurface)) {
                        Icon(Icons.Rounded.Layers,str(if (stack) R.string.ws_flat else R.string.ws_peek))
                    }
                }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        listOf(R.string.ws_sources,R.string.ws_change).forEachIndexed { i,label ->
                            FilledTonalButton({ if (i==0) gallery=true else picker.launch(arrayOf("image/jpeg","image/png","image/webp")) },
                                Modifier.weight(1f),enabled=!busy,contentPadding=PaddingValues(8.dp)) {
                                Icon(if (i==0) Icons.Rounded.Collections else Icons.Rounded.AddPhotoAlternate,null,Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp)); Text(str(label))
                            }
                        }
                    }
                    if (error) Text(str(R.string.ws_error),color=colors.error)
                    Text(str(R.string.ws_content),style=MaterialTheme.typography.titleSmall,color=colors.primary)
                    FaceChoices(listOf(str(R.string.ws_all),str(R.string.ws_only),str(R.string.ws_image)),draft.mode.ordinal) {
                        draft=draft.copy(mode=FaceMode.entries[it])
                    }
                    val bank=pass.title==R.string.ws_bank
                    val fields=buildList {
                        if (draft.mode==FaceMode.All) {
                            if (bank) add(R.string.ws_bank_name to draft.subtitle)
                            add(R.string.ws_holder to draft.holder)
                            add(R.string.ws_expiry to draft.expiry)
                        }
                        if (bank && draft.mode!=FaceMode.Image) add(R.string.ws_brand to draft.brand)
                    }
                    Column(Modifier.fillMaxWidth().then(if (motion) Modifier.animateContentSize(spring(.9f,380f)) else Modifier),
                        verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        fields.forEachIndexed { i,(label,value) ->
                            Row(Modifier.fillMaxWidth().clip(groupShape(i==0,i==fields.lastIndex)).background(colors.surfaceContainer)
                                .toggleable(value,role=Role.Switch) { checked -> draft=when(label) {
                                    R.string.ws_holder -> draft.copy(holder=checked)
                                    R.string.ws_expiry -> draft.copy(expiry=checked)
                                    R.string.ws_bank_name -> draft.copy(subtitle=checked)
                                    else -> draft.copy(brand=checked)
                                }}.padding(horizontal=16.dp).heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text(str(label),Modifier.weight(1f)); Switch(value,null)
                            }
                        }
                    }
                    TextButton({ draft=FaceStyle(); stack=false; error=false },Modifier.align(Alignment.CenterHorizontally),enabled=!busy) { Text(str(R.string.ws_reset)) }
                }
            }
        }
    }
    if (gallery) ModalBottomSheet({gallery=false}) {
        Text(str(R.string.ws_samples),Modifier.padding(horizontal=16.dp),style=MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            (1..walletPasses.size+2).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    pair.forEach { art ->
                        WalletFace(pass,FaceStyle(mode=FaceMode.Image,art=art),
                            Modifier.weight(1f).aspectRatio(1.586f).clip(RoundedCornerShape(12.dp)).clickable {
                                draft=draft.copy(art=art,photo=null); gallery=false; error=false
                            }) { 0f }
                    }
                }
            }
        }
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
