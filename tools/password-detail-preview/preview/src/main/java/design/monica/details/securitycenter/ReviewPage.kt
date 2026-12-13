@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package design.monica.details.securitycenter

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
import design.monica.details.R

private data class SiteSample(
    val entry: String, val saved: String, val similar: String, val encoded: String, val code: String,
)

private val samples = listOf(
    SiteSample("Monica", "m\u043Enica.example", "monica.example", "xn--mnica-jye.example", "U+043E"),
    SiteSample("Paper", "p\u0430per.example", "paper.example", "xn--pper-53d.example", "U+0430"),
)

@Composable
internal fun ReviewPage(issue: CenterIssue, scopeIndex: Int, motion: Boolean, back: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sites = issue.key == "sites"
    var expanded by rememberSaveable(scopeIndex) { mutableIntStateOf(-1) }
    BackHandler(expanded >= 0) { expanded = -1 }
    Scaffold(topBar = {
        TopAppBar(title = { Text(issue.label, style = MaterialTheme.typography.titleLarge) }, navigationIcon = {
            IconButton(onClick = back, modifier = Modifier.testTag("review_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.sc_back))
            }
        })
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (issue.count == 0) {
                Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Done, null, Modifier.size(72.dp).background(colors.primaryContainer,
                        MaterialShapes.Cookie9Sided.toShape()).padding(16.dp), tint = colors.onPrimaryContainer)
                    Text(stringResource(R.string.sc_clear), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                }
            } else if (sites) {
                Text(stringResource(R.string.sc_mixed), Modifier.padding(start = 8.dp, top = 6.dp, bottom = 12.dp),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                samples.drop(if (scopeIndex == 2) 1 else 0).take(issue.count).forEachIndexed { index, site ->
                    SiteCard(site, index, issue.count, expanded == index, motion) {
                        expanded = if (expanded == index) -1 else index
                    }
                }
            } else {
                val entries = listOf("Atlas", "Paper", "Monica", "Clover", "Acorn", "Ink", "Stone", "Lime", "Maple", "Sky", "Tea", "Forest", "Day", "Ruby")
                entries.take(issue.count).forEachIndexed { index, name ->
                    Surface(shape = groupShape(index, issue.count), color = colors.surfaceContainerLow) {
                        ListItem(headlineContent = { Text(name) }, supportingContent = { Text("${name.lowercase()}.example") },
                            leadingContent = { Icon(issue.icon, null, tint = colors.primary) },
                            colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 24.dp else 5.dp
    val bottom = if (index + 1 == count) 24.dp else 5.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun SiteCard(site: SiteSample, index: Int, count: Int, open: Boolean, motion: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val angle by animateFloatAsState(if (open) 180f else 0f, if (motion) spring(stiffness = 500f) else snap(), label = "chevron")
    val action = stringResource(if (open) R.string.sc_collapse else R.string.sc_compare)
    Surface(onClick = toggle, shape = groupShape(index, count), color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("site_$index").semantics { onClick(label = action, action = null) }) {
        Column {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Language, null, Modifier.size(42.dp).background(colors.tertiaryContainer,
                    MaterialShapes.Cookie9Sided.toShape()).padding(9.dp), tint = colors.onTertiaryContainer)
                Column(Modifier.weight(1f)) {
                    DomainText(site.saved, highlight = true)
                    Text(site.entry, style = type.bodyMedium, color = colors.onSurfaceVariant)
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Glyph(Modifier.weight(1f), site.saved[1], R.string.sc_cyrillic, site.code, true)
                        Glyph(Modifier.weight(1f), site.similar[1], R.string.sc_latin, if (site.code == "U+043E") "U+006F" else "U+0061", false)
                    }
                    listOf(R.string.sc_saved to site.saved, R.string.sc_similar to site.similar, R.string.sc_encoded to site.encoded).forEach { (label, value) ->
                        Column {
                            Text(stringResource(label), color = colors.onSurfaceVariant, style = type.labelMedium)
                            DomainText(value, highlight = label == R.string.sc_saved, encoded = label == R.string.sc_encoded)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainText(value: String, highlight: Boolean, encoded: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val text = buildAnnotatedString {
        append(value)
        if (highlight) addStyle(SpanStyle(color = colors.onErrorContainer, background = colors.errorContainer,
            fontWeight = FontWeight.Bold), 1, 2)
    }
    val style = if (encoded) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium
    Text(text, style = style.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr))
}

@Composable
private fun Glyph(modifier: Modifier, letter: Char, label: Int, code: String, marked: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (marked) colors.errorContainer else colors.secondaryContainer) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(letter.toString(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            Text(code, style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr))
        }
    }
}
