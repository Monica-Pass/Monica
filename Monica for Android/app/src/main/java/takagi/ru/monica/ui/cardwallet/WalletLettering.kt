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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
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

@Composable
internal fun WalletLettering(
    pass: CardFacePreviewData, style: CardFaceConfig, ink: Color, accent: Color, shadow: Shadow?,
    reservedTopEndWidth: Dp, folded: () -> Float, bottom: () -> Float,
) {
    val font = cardFont(style.weight, style.width)
    val theme = MaterialTheme.typography
    val digits = theme.labelLarge.copy(fontFamily = font, fontWeight = FontWeight.Normal,
        textDirection = TextDirection.Ltr, letterSpacing = 0.sp, shadow = shadow)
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

    @Composable fun symbol(size: Int = 30) {
        Box(Modifier.size(size.dp).background(ink.copy(.15f), RoundedCornerShape((size / 3).dp)), Alignment.Center) {
            Icon(pass.icon, null, Modifier.size((size * .62f).dp), ink)
        }
    }
    @Composable fun number(text: String, points: Int, face: FontFamily = font, color: Color = ink) {
        Text(text, color = color, overflow = TextOverflow.Ellipsis, style = digits.copy(fontFamily = face, fontSize = points.sp, lineHeight = (points * 1.12f).sp), maxLines = 1)
    }
    @Composable fun heading(icon: Boolean = true, subtitle: Boolean = showIssuer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (icon) symbol()
            Column {
                Text(name, color = ink, style = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle) Text(issuer, color = ink, style = caption.copy(fontSize = 12.sp), maxLines = 1)
            }
        }
    }
    @Composable fun networkMark() {
        if (style.showBrandIcon && pass.brand != null) {
            CardBrandIcon(pass.brand, tint = ink, modifier = Modifier.size(48.dp, 28.dp))
        }
    }
    @Composable fun identity() {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { if (all) heading(subtitle = false) }
            if (pass.maskIdentifier) {
                number(if (all) suffix else fullNumber, 14)
            } else {
                Box(Modifier.weight(1f)) { number(suffix, 14) }
            }
        }
    }
    @Composable fun metadata() {
        if (all) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                if (holder) Text(person, color = ink, style = caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (expiry) number(pass.footerEnd, 14)
        }
    }
    // Only the exposed edge of a stacked card has room for its identity.
    val currentFold by rememberUpdatedState(folded)
    val compact by remember { derivedStateOf { currentFold() >= .5f } }
    val showEdge by remember { derivedStateOf { currentFold() > .25f } }
    val showBody by remember { derivedStateOf { currentFold() < .75f } }
    if (showEdge) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            translationY = (size.height - 52.dp.toPx()).coerceAtLeast(0f) * bottom().coerceIn(0f, 1f)
            alpha = (folded() * 2f - .5f).coerceIn(0f, 1f)
        }.then(if (compact) Modifier else Modifier.clearAndSetSemantics {})) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 14.dp), Alignment.Center) { identity() }
        }
    }
    if (!showBody) return
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
        alpha = (1.5f - folded() * 2f).coerceIn(0f, 1f)
    }.then(if (compact) Modifier.clearAndSetSemantics {} else Modifier)) {
        // A common design width scales the entire composition, including gallery thumbnails.
        val density = LocalDensity.current
        val factor = maxWidth.value / 328f
        if (factor <= 0f) return@BoxWithConstraints
        val reserved = reservedTopEndWidth / factor
        CompositionLocalProvider(LocalDensity provides Density(density.density * factor, density.fontScale.coerceAtMost(1.2f))) {
            Box(Modifier.fillMaxSize()) {
                when (style.layout) {
                    FaceLayout.Brand -> {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp).padding(end = reserved)) { identity() }
                        if (all) {
                            Row(Modifier.align(Alignment.BottomStart).padding(18.dp),
                                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(if (showIssuer) issuer else str(R.string.app_name), Modifier.weight(1f), ink,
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
                            number(fullNumber, 20)
                            if (all) {
                                Spacer(Modifier.height(16.dp))
                                HorizontalDivider(color = ink.copy(.32f))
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
                            Canvas(Modifier.fillMaxHeight().width(1.dp)) {
                                drawLine(ink.copy(.6f), Offset.Zero, Offset(0f, size.height), 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                            }
                            Box(Modifier.width(112.dp).fillMaxHeight().background(accent.copy(.14f)), Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    number(suffix.take(2), 42, cardFont(style.weight - 230, style.width - 18))
                                    number(suffix.drop(2), 42, cardFont(style.weight + 350, style.width + 10, 90), accent)
                                }
                                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { networkMark() }
                            }
                        }
                    }
                    FaceLayout.Poster -> {
                        if (style.autoMatch) PosterShapes()
                        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
                            Row(Modifier.padding(end = reserved), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { if (all) heading(icon = false) }
                                networkMark()
                            }
                            PosterNumber(suffix, style, digits, ink, accent, Modifier.weight(1f).fillMaxWidth())
                            metadata()
                        }
                    }
                    FaceLayout.Badge -> {
                        Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            if (all) {
                                Box(Modifier.size(52.dp).border(1.dp, accent.copy(.7f), CircleShape)
                                    .background(ink.copy(.14f), CircleShape), Alignment.Center) {
                                    Icon(pass.icon, null, Modifier.size(30.dp), accent)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(if (holder) person else name, color = ink, style = title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (holder || showIssuer) Text(listOfNotNull(name.takeIf { holder }, issuer.takeIf { showIssuer })
                                    .joinToString(" · "), color = ink, style = caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(8.dp))
                            }
                            Row(Modifier.background(ink.copy(.15f), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                number(suffix, 18, cardFont(style.weight + 180, style.width, 100), accent)
                                if (all && expiry) number(pass.footerEnd, 14)
                            }
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(14.dp).padding(end = reserved)) { networkMark() }
                    }
                    FaceLayout.Rail -> {
                        Row(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxHeight().width(76.dp).background(accent.copy(.18f)).padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                if (all) symbol(42)
                                networkMark()
                            }
                            Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                                if (all) Box(Modifier.padding(end = reserved)) { heading(icon = false) }
                                Spacer(Modifier.weight(1f))
                                number(suffix, 36, cardFont(style.weight + 280, style.width - 26, 40, -10), accent)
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
private fun PosterShapes() {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 31.dp, y = 37.dp).size(180.dp)
            .rotate(-12f).background(Color(0xff4b2b54), MaterialShapes.SoftBurst.toShape()))
        Box(Modifier.align(Alignment.TopCenter).offset(x = 20.dp, y = 10.dp).size(width = 37.dp, height = 26.dp)
            .rotate(-23f).background(Color(0xffae8ac9), MaterialShapes.Pill.toShape()))
        Box(Modifier.align(Alignment.BottomCenter).offset(x = (-26).dp, y = (-13).dp).size(23.dp)
            .rotate(16f).background(Color(0xffed9695), MaterialShapes.Cookie6Sided.toShape()))
    }
}

@Composable
private fun PosterNumber(code: String, style: CardFaceConfig, digits: TextStyle, ink: Color, accent: Color, modifier: Modifier) {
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
        Text(number, style = preferred.copy(fontSize = preferred.fontSize * scale, lineHeight = preferred.lineHeight * scale),
            softWrap = false, maxLines = 1)
    }
}
