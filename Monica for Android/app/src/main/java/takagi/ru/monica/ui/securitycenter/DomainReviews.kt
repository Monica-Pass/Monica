@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package takagi.ru.monica.ui.securitycenter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import takagi.ru.monica.security.DomainReview

@Composable
internal fun DomainReviews(sites: List<DomainReview>, modifier: Modifier) {
    val motion = takagi.ru.monica.ui.components.localExpressiveMotionEnabled()
    var expanded by remember(sites) { mutableStateOf<DomainReview?>(null) }
    BackHandler(expanded != null) { expanded = null }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item { Text(stringResource(if (sites.isEmpty()) R.string.center_clear else R.string.center_mixed),
            Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium) }
        itemsIndexed(sites, key = { _, site -> site.encoded }) { index, site ->
            SiteCard(site, index, sites.size, expanded == site, motion) {
                expanded = if (expanded == site) null else site
            }
        }
    }
}

private fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 24.dp else 5.dp
    val bottom = if (index + 1 == count) 24.dp else 5.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun SiteCard(site: DomainReview, index: Int, count: Int, open: Boolean, motion: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val angle by animateFloatAsState(if (open) 180f else 0f, if (motion) spring(stiffness = 500f) else snap(), label = "chevron")
    val action = stringResource(if (open) R.string.collapse else R.string.expand)
    Surface(onClick = toggle, shape = groupShape(index, count), color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("site_$index").semantics { onClick(label = action, action = null) }) {
        Column {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Language, null, Modifier.size(42.dp).background(colors.tertiaryContainer,
                    MaterialShapes.Cookie9Sided.toShape()).padding(9.dp), tint = colors.onTertiaryContainer)
                Column(Modifier.weight(1f)) {
                    DomainText(site.saved, site.similar)
                    Text(site.encoded, style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
                Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(angle), tint = colors.onSurfaceVariant)
            }
            AnimatedVisibility(
                visible = open,
                enter = if (motion) expandVertically(spring(0.92f, 460f), Alignment.Top) else EnterTransition.None,
                exit = if (motion) shrinkVertically(spring(0.92f, 460f), Alignment.Top) else ExitTransition.None,
            ) {
                Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .fillMaxWidth().background(colors.surfaceContainerLowest, RoundedCornerShape(18.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    site.saved.indices.filter { site.saved[it] != site.similar[it] }.distinctBy { site.saved[it] }.forEach { index ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Glyph(Modifier.weight(1f), site.saved[index], R.string.center_saved, true)
                            Glyph(Modifier.weight(1f), site.similar[index], R.string.center_similar, false)
                        }
                    }
                    listOf(R.string.center_saved to site.saved, R.string.center_similar to site.similar, R.string.center_encoded to site.encoded).forEach { (label, value) ->
                        Column {
                            Text(stringResource(label), color = colors.onSurfaceVariant, style = type.labelMedium)
                            DomainText(value, if (label == R.string.center_saved) site.similar else null, encoded = label == R.string.center_encoded)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainText(value: String, comparison: String?, encoded: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val text = buildAnnotatedString {
        append(value)
        if (comparison != null) value.indices.filter { value[it] != comparison[it] }.forEach { index ->
            addStyle(SpanStyle(color = colors.onErrorContainer, background = colors.errorContainer,
            fontWeight = FontWeight.Bold), index, index + 1)
        }
    }
    val style = if (encoded) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium
    Text(text, style = style.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr))
}

@Composable
private fun Glyph(modifier: Modifier, letter: Char, label: Int, marked: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (marked) colors.errorContainer else colors.secondaryContainer) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(letter.toString(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            Text("U+%04X".format(java.util.Locale.ROOT, letter.code), style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr))
        }
    }
}
