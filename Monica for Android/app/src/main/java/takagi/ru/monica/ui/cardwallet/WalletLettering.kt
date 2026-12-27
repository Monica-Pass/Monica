package takagi.ru.monica.ui.cardwallet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import takagi.ru.monica.R
import takagi.ru.monica.data.model.CardFaceConfig
import takagi.ru.monica.data.model.CardFaceLayout as FaceLayout
import takagi.ru.monica.data.model.CardFaceDisplayMode

internal data class FacePalette(val background: Color, val foreground: Color, val accent: Color)

internal val FaceLayout.palette: FacePalette?
    get() = when (this) {
        FaceLayout.Brand, FaceLayout.Bank -> null
        FaceLayout.Ticket -> FacePalette(Color(0xff103f39), Color(0xfffff9df), Color(0xffc6fa73))
        FaceLayout.Poster -> FacePalette(Color(0xff212020), Color(0xfffff1e7), Color(0xfff7adff))
        FaceLayout.Badge -> FacePalette(Color(0xff422851), Color(0xfffff3fc), Color(0xffffbd96))
        FaceLayout.Rail -> FacePalette(Color(0xff25294f), Color(0xfff5f1ff), Color(0xff9ae9ff))
    }

// Google Sans Flex 5.000, subset to the card marks, digits and punctuation (opsz 72).
@Composable
private fun cardFont(weight: Int, width: Int, roundness: Int = 0, slant: Int = 0) =
    remember(weight, width, roundness, slant) {
        FontFamily(Font(R.font.google_sans_flex_card, variationSettings = FontVariation.Settings(
            FontVariation.weight(weight.coerceIn(100, 1000)), FontVariation.width(width.coerceIn(25, 151).toFloat()),
            FontVariation.Setting("ROND", roundness.toFloat()), FontVariation.Setting("slnt", slant.toFloat())
        )))
    }

/** Both placements are in the same card, before the deck applies its own scale and translation. */
private class LetteringAnchor {
    private var edge: LayoutCoordinates? = null
    private var expanded: LayoutCoordinates? = null
    var distance by mutableStateOf(Offset.Zero)
        private set
    var ratio by mutableFloatStateOf(1f)
        private set

    fun record(coordinates: LayoutCoordinates, atEdge: Boolean) {
        if (atEdge) edge = coordinates else expanded = coordinates
        val from = edge?.takeIf { it.isAttached } ?: return
        val to = expanded?.takeIf { it.isAttached } ?: return
        val fromSize = from.size.toSize()
        val toSize = to.size.toSize()
        if (fromSize.isEmpty() || toSize.isEmpty()) return
        distance = from.localPositionOf(to, toSize.center) - fromSize.center
        ratio = minOf(fromSize.width / toSize.width, fromSize.height / toSize.height)
    }
}

@Composable
internal fun WalletLettering(
    pass: CardFacePreviewData, style: CardFaceConfig, ink: Color, accent: Color, shadow: Shadow?,
    reservedTopEndWidth: Dp, folded: () -> Float, bottom: () -> Float,
) {
    val font = cardFont(style.weight, style.width)
    val theme = MaterialTheme.typography
    val digits = theme.labelLarge.copy(fontFamily = font, fontWeight = FontWeight.Normal,
        textDirection = TextDirection.Ltr, textMotion = TextMotion.Animated, letterSpacing = 0.sp, shadow = shadow)
    val title = theme.titleMedium.copy(fontWeight = FontWeight.Bold, shadow = shadow)
    val caption = theme.labelLarge.copy(shadow = shadow)
    val all = style.displayMode == CardFaceDisplayMode.ALL
    val showIssuer = !style.hideSubtitle && pass.subtitle.isNotBlank() && all
    val holder = !style.hideFooterStart && pass.footerStart.isNotBlank()
    val expiry = !style.hideFooterEnd && pass.footerEnd.isNotBlank()
    val suffix = when {
        pass.identifier.isBlank() -> ""
        pass.maskIdentifier -> maskedCardFaceIdentifier(pass.identifier).takeLast(4)
        else -> pass.identifier
    }
    val fullNumber = if (pass.maskIdentifier && pass.identifier.isNotBlank()) {
        maskedCardFaceIdentifier(pass.identifier)
    } else pass.identifier
    val name = pass.title
    val issuer = pass.subtitle
    val person = pass.footerStart

    val currentFold by rememberUpdatedState(folded)
    val compact by remember { derivedStateOf { currentFold() >= .5f } }
    val showEdge by remember { derivedStateOf { currentFold() > 0f } }
    val showBody by remember { derivedStateOf { currentFold() < 1f } }
    val moving = showEdge && showBody
    val headingAnchor = remember(moving) { if (moving) LetteringAnchor() else null }
    val iconAnchor = remember(moving) { if (moving) LetteringAnchor() else null }
    val numberAnchor = remember(moving) { if (moving) LetteringAnchor() else null }
    val ticketEndAnchor = remember(moving, style.layout) {
        if (moving && style.layout == FaceLayout.Ticket) LetteringAnchor() else null
    }
    val edgeHeight = with(LocalDensity.current) { 52.dp.toPx() }
    var cardHeight by remember { mutableFloatStateOf(0f) }
    fun edgeOffset() = (cardHeight - edgeHeight).coerceAtLeast(0f) * bottom().coerceIn(0f, 1f)

    // The strip supplies the start positions. Draw only the moving labels, even when
    // the user reverses direction partway through a pull.
    fun Modifier.follow(anchor: LetteringAnchor?, atEdge: Boolean = false): Modifier {
        if (anchor == null) return this
        val measured = onPlaced { anchor.record(it, atEdge) }
        if (atEdge) {
            if (anchor != iconAnchor || style.layout != FaceLayout.Poster) return measured.drawWithContent { }
            // The poster omits the symbol, so let it retreat as the title moves over.
            return measured.graphicsLayer {
                val exit = smoothStackProgress((1f - folded()) * 3f)
                translationY = edgeOffset() + (bottom() * 2f - 1f) * edgeHeight * exit
                alpha = 1f - exit
            }
        }
        return measured.graphicsLayer {
            val fold = folded().coerceIn(0f, 1f)
            // On the badge, separate the rows vertically before they converge in the center.
            val badge = style.layout == FaceLayout.Badge
            val verticalFold = if (badge) fold * fold else fold
            val horizontalFold = if (badge && anchor == numberAnchor) verticalFold else fold
            translationX = -anchor.distance.x * horizontalFold
            translationY = (edgeOffset() - anchor.distance.y) * verticalFold
            scaleX = 1f + (anchor.ratio - 1f) * fold
            scaleY = scaleX
        }
    }

    fun Modifier.unfold(
        distance: Float = .28f,
        start: Float = 0f,
        strategy: CompositingStrategy = CompositingStrategy.Auto,
    ): Modifier {
        if (!moving) return this
        return graphicsLayer {
            val delay = if (bottom() > 0f) maxOf(start, .48f) else start
            val progress = ((1f - folded() - delay) / (1f - delay)).coerceIn(0f, 1f)
            translationY = (bottom() * 2f - 1f) * cardHeight * distance * (1f - progress)
            compositingStrategy = strategy
            alpha = smoothStackProgress(progress / .65f)
        }
    }

    @Composable fun symbol(size: Int = 30, atEdge: Boolean = false) {
        Box(Modifier.follow(iconAnchor, atEdge).size(size.dp).background(ink.copy(.15f), RoundedCornerShape((size / 3).dp)), Alignment.Center) {
            Icon(pass.icon, null, Modifier.size((size * .62f).dp), ink)
        }
    }
    @Composable fun number(text: String, points: Int, face: FontFamily = font, color: Color = ink, modifier: Modifier = Modifier) {
        Text(text, modifier, color = color, overflow = TextOverflow.Ellipsis, style = digits.copy(fontFamily = face, fontSize = points.sp, lineHeight = (points * 1.12f).sp), maxLines = 1)
    }
    @Composable fun heading(icon: Boolean = true, subtitle: Boolean = showIssuer, atEdge: Boolean = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (icon) symbol(atEdge = atEdge)
            Column {
                Text(name, Modifier.follow(headingAnchor, atEdge), color = ink, style = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle) Text(issuer, Modifier.unfold(distance = .045f, start = .5f),
                    color = ink, style = caption.copy(fontSize = 12.sp), maxLines = 1)
            }
        }
    }
    @Composable fun networkMark() {
        if (style.showBrandIcon && pass.brand != null) {
            CardBrandIcon(pass.brand, tint = ink, modifier = Modifier.size(48.dp, 28.dp).unfold())
        }
    }
    @Composable fun identity(atEdge: Boolean = false) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { if (all) heading(subtitle = false, atEdge = atEdge) }
            if (atEdge && style.layout == FaceLayout.Ticket && moving && pass.maskIdentifier) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row {
                        number(suffix.take(2), 14, modifier = Modifier.follow(numberAnchor, true))
                        number(suffix.drop(2), 14, modifier = Modifier.follow(ticketEndAnchor, true))
                    }
                }
            } else if (pass.maskIdentifier) {
                number(if (all) suffix else fullNumber, 14, modifier = Modifier.follow(numberAnchor, atEdge))
            } else {
                Box(Modifier.weight(1f)) { number(suffix, 14, modifier = Modifier.follow(numberAnchor, atEdge)) }
            }
        }
    }
    @Composable fun metadata() {
        if (all) Row(Modifier.fillMaxWidth().unfold(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                if (holder) Text(person, color = ink, style = caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (expiry) number(pass.footerEnd, 14)
        }
    }
    if (showEdge) {
        Box(Modifier.fillMaxSize().onPlaced { cardHeight = it.size.height.toFloat() }.graphicsLayer {
            translationY = if (moving) 0f else edgeOffset()
        }.then(if (compact) Modifier else Modifier.clearAndSetSemantics {})) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 14.dp), Alignment.Center) {
                identity(atEdge = true)
            }
        }
    }
    if (!showBody) return
    BoxWithConstraints(Modifier.fillMaxSize().then(if (compact) Modifier.clearAndSetSemantics {} else Modifier)) {
        // A common design width scales the entire composition, including gallery thumbnails.
        val density = LocalDensity.current
        val factor = maxWidth.value / 328f
        if (factor <= 0f) return@BoxWithConstraints
        val reserved = reservedTopEndWidth / factor
        CompositionLocalProvider(LocalDensity provides Density(density.density * factor, density.fontScale.coerceAtMost(1.2f))) {
            Box(Modifier.fillMaxSize()) {
                when (style.layout) {
                    FaceLayout.Brand -> {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp).padding(end = reserved)) {
                            // A stack capsule is wider than the single-card 64dp action slot.
                            // Keep the title and suffix on separate lines in both stack modes.
                            if (all && reservedTopEndWidth > 64.dp && suffix.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    symbol()
                                    Column(Modifier.weight(1f)) {
                                        heading(icon = false, subtitle = false)
                                        number(suffix, 14)
                                    }
                                }
                            } else identity()
                        }
                        if (all) {
                            Row(Modifier.align(Alignment.BottomStart).padding(18.dp),
                                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(if (showIssuer) issuer else str(R.string.app_name), Modifier.weight(1f).unfold(), ink,
                                    style = theme.headlineSmall.copy(shadow = shadow),
                                    fontFamily = if (showIssuer) FontFamily.Default else cardFont(800, 98, 38),
                                    fontWeight = if (showIssuer) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                networkMark()
                            }
                            Box(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 57.dp)) { metadata() }
                        } else Box(Modifier.align(Alignment.BottomStart).padding(18.dp)) { networkMark() }
                    }
                    FaceLayout.Bank -> {
                        Column(Modifier.fillMaxSize().padding(18.dp)) {
                            Row(Modifier.padding(end = reserved), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { if (all) heading() }
                                networkMark()
                            }
                            Spacer(Modifier.weight(1f))
                            if (all && pass.maskIdentifier && fullNumber != suffix) {
                                // The mask joins the travelling suffix from its left.
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Row {
                                        number(fullNumber.removeSuffix(suffix), 20, modifier = Modifier.unfold(.08f, .32f))
                                        number(suffix, 20, modifier = Modifier.follow(numberAnchor))
                                    }
                                }
                            } else {
                                number(fullNumber, 20, modifier = Modifier.follow(numberAnchor))
                            }
                            if (all) {
                                Spacer(Modifier.height(16.dp))
                                HorizontalDivider(modifier = Modifier.unfold(), color = ink.copy(.32f))
                                Spacer(Modifier.height(10.dp))
                                metadata()
                            }
                        }
                    }
                    FaceLayout.Ticket -> {
                        Row(Modifier.fillMaxSize()) {
                            Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                                if (all) symbol(38)
                                Spacer(Modifier.weight(1f))
                                if (all) heading(icon = false)
                                Spacer(Modifier.height(10.dp))
                                metadata()
                            }
                            Canvas(Modifier.fillMaxHeight().width(1.dp).unfold()) {
                                drawLine(ink.copy(.6f), Offset.Zero, Offset(0f, size.height), 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                            }
                            Box(Modifier.width(112.dp).fillMaxHeight().drawBehind { drawRect(accent.copy(.14f * (1f - folded()))) }, Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    number(suffix.take(2), 42, cardFont(style.weight - 230, style.width - 18),
                                        modifier = Modifier.follow(numberAnchor))
                                    number(suffix.drop(2), 42, cardFont(style.weight + 350, style.width + 10, 90), accent,
                                        if (pass.maskIdentifier) Modifier.follow(ticketEndAnchor) else Modifier.unfold())
                                }
                                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { networkMark() }
                            }
                        }
                    }
                    FaceLayout.Poster -> {
                        if (style.autoMatch) {
                            // Let the card clip the oversized burst, not the translated fade layer.
                            PosterShapes(Modifier.fillMaxSize().unfold(strategy = CompositingStrategy.ModulateAlpha))
                        }
                        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
                            Row(Modifier.padding(end = reserved), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { if (all) heading(icon = false) }
                                networkMark()
                            }
                            PosterNumber(suffix, style, digits, ink, accent, Modifier.weight(1f).fillMaxWidth(), Modifier.follow(numberAnchor))
                            metadata()
                        }
                    }
                    FaceLayout.Badge -> {
                        Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            if (all) {
                                Box(Modifier.size(52.dp).follow(iconAnchor).border(1.dp, accent.copy(.7f), CircleShape)
                                    .background(ink.copy(.14f), CircleShape), Alignment.Center) {
                                    Icon(pass.icon, null, Modifier.size(30.dp), accent)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(if (holder) person else name,
                                    if (holder) Modifier.unfold(.04f, .74f) else Modifier.follow(headingAnchor),
                                    color = ink, style = title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (holder || showIssuer) {
                                    Row {
                                        if (holder) Text(name, Modifier.follow(headingAnchor), color = ink,
                                            style = caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (showIssuer) Text(if (holder) " · $issuer" else issuer,
                                            Modifier.unfold(.04f, .72f), color = ink, style = caption,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            Row(Modifier.drawBehind {
                                val pill = smoothStackProgress((1f - folded()) * 2f - 1f)
                                drawRoundRect(ink.copy(.15f * pill), cornerRadius = CornerRadius(size.height / 2f))
                            }.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                number(suffix, 18, cardFont(style.weight + 180, style.width, 100), accent, Modifier.follow(numberAnchor))
                                if (all && expiry) number(pass.footerEnd, 14, modifier = Modifier.unfold(.04f, .72f))
                            }
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(14.dp).padding(end = reserved)) { networkMark() }
                    }
                    FaceLayout.Rail -> {
                        Row(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxHeight().width(76.dp).drawBehind { drawRect(accent.copy(.18f * (1f - folded()))) }.padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                if (all) symbol(42)
                                networkMark()
                            }
                            Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                                if (all) Box(Modifier.padding(end = reserved)) { heading(icon = false) }
                                Spacer(Modifier.weight(1f))
                                number(suffix, 36, cardFont(style.weight + 280, style.width - 26, 40, -10), accent, Modifier.follow(numberAnchor))
                                Spacer(Modifier.height(6.dp))
                                metadata()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PosterShapes(modifier: Modifier) {
    Box(modifier) {
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 31.dp, y = 37.dp).size(180.dp)
            .rotate(-12f).background(Color(0xff4b2b54), MaterialShapes.SoftBurst.toShape()))
        Box(Modifier.align(Alignment.TopCenter).offset(x = 20.dp, y = 10.dp).size(width = 37.dp, height = 26.dp)
            .rotate(-23f).background(Color(0xffae8ac9), MaterialShapes.Pill.toShape()))
        Box(Modifier.align(Alignment.BottomCenter).offset(x = (-26).dp, y = (-13).dp).size(23.dp)
            .rotate(16f).background(Color(0xffed9695), MaterialShapes.Cookie6Sided.toShape()))
    }
}

@Composable
private fun PosterNumber(code: String, style: CardFaceConfig, digits: TextStyle, ink: Color, accent: Color, modifier: Modifier, textModifier: Modifier) {
    if (code.isBlank()) {
        Spacer(modifier)
        return
    }
    val first = cardFont(style.weight - 300, style.width - 42)
    val last = cardFont(style.weight + 380, style.width + 25, 100, -8)
    val number = remember(code, first, last, ink, accent) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = ink, fontFamily = first)) { append(code.take(2)) }
            withStyle(SpanStyle(color = accent, fontFamily = last)) { append(code.drop(2)) }
        }
    }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val preferred = digits.copy(fontSize = 84.sp, lineHeight = 94.sp)
        val measured = measurer.measure(number, preferred, softWrap = false, maxLines = 1).size
        // Keep the two faces on one baseline and leave room for the slanted stroke overhang.
        val scale = with(density) {
            minOf(1f, (maxWidth - 3.dp).toPx() / measured.width, maxHeight.toPx() / measured.height)
                .coerceAtLeast(.01f)
        }
        Text(number, textModifier, style = preferred.copy(fontSize = preferred.fontSize * scale, lineHeight = preferred.lineHeight * scale),
            softWrap = false, maxLines = 1)
    }
}
