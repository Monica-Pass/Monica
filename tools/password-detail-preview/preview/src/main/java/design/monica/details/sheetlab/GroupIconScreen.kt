@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.sheetlab

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import design.monica.details.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@Composable
internal fun GroupIconScreen(
    art: GroupArt, bitmap: ImageBitmap?, importing: Boolean, invalid: Boolean,
    page: GroupIconPage?, onPage: (GroupIconPage) -> Unit,
    onImport: () -> Unit, onSelect: (GroupArt) -> Unit, onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val light = colors.surface.luminance() > .5f
    LaunchedEffect(view, light) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
    val names = stringArrayResource(R.array.lab_form_icon_names)
    val selected = art.icon
    var custom by rememberSaveable { mutableStateOf(selected.vector == null) }
    val standardGrid = rememberLazyGridState()
    val customGrid = rememberLazyGridState()
    val motion = LocalExpansionAnimationsEnabled.current
    Scaffold(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, topBar = {
        TopAppBar(
            title = { Text(stringResource(page?.title ?: R.string.lab_form_icon), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.lab_back)) }
            },
            actions = {
                val showName = page == null && (selected != GroupIcon.Imported || art.source !is GroupArtwork.Emoji)
                val currentName = art.label(names)
                Surface(Modifier.padding(end = 12.dp).clearAndSetSemantics { contentDescription = currentName },
                    shape = CircleShape, color = colors.primaryContainer) {
                    Row(Modifier.padding(horizontal = if (showName) 12.dp else 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        art.Glyph(Modifier.size(20.dp), bitmap)
                        if (showName) Text(currentName, Modifier.widthIn(max = 88.dp), style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
        )
    }) { insets ->
        Column(Modifier.padding(insets).padding(horizontal = 14.dp).widthIn(max = 640.dp).fillMaxSize()) {
            if (page != null) {
                GroupIconBrowser(page, art, onSelect)
                return@Column
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (isCustom in listOf(false, true)) {
                    val active = custom == isCustom
                    val text = if (isCustom) R.string.lab_form_icon_vault else R.string.lab_form_icon_builtin
                    val icon = if (isCustom) Icons.Rounded.PhotoLibrary else Icons.Rounded.GridView
                    Surface(onClick = { custom = isCustom }, enabled = !importing,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .testTag(if (isCustom) "icons_custom" else "icons_standard")
                            .semantics { this.selected = active; role = Role.Tab },
                        shape = when {
                            active -> CircleShape
                            isCustom -> RoundedCornerShape(8.dp, 28.dp, 28.dp, 8.dp)
                            else -> RoundedCornerShape(28.dp, 8.dp, 8.dp, 28.dp)
                        },
                        color = if (active) colors.primary else colors.surfaceContainerHigh,
                    ) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                            Icon(icon, null, Modifier.size(20.dp))
                            Text(stringResource(text), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Crossfade(custom, animationSpec = if (motion) tween(180) else snap(), label = "iconSource") { vault ->
                val icons = remember(vault, bitmap, art.source) {
                    GroupIcon.entries.filter { icon ->
                        if (vault) icon.drawable != null || (icon == GroupIcon.Imported && (bitmap != null || art.source is GroupArtwork.Emoji))
                        else icon.vector != null
                    }
                }
                LazyVerticalGrid(GridCells.Adaptive(56.dp), state = if (vault) customGrid else standardGrid,
                    verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)) {
                    if (vault) item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(bottom = 10.dp)) {
                            GroupSourceTiles(!importing, onPage)
                            Spacer(Modifier.height(8.dp))
                            FilledTonalButton(onImport, enabled = !importing, shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("icon_import")) {
                                if (importing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.lab_form_icon_device))
                            }
                            if (invalid) Text(stringResource(R.string.lab_form_icon_error), color = colors.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite })
                            Text(stringResource(R.string.lab_group_vault), style = MaterialTheme.typography.titleSmall,
                                color = colors.primary, modifier = Modifier.padding(start = 6.dp, top = 22.dp))
                        }
                    }
                    items(icons, key = { it.name }) { icon ->
                        val chosen = selected == icon
                        val option = art.copy(icon = icon, thumbnail = bitmap)
                        Box {
                            Surface(onClick = { onSelect(option) }, enabled = !importing,
                                shape = if (chosen) MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(18.dp),
                                color = if (chosen) colors.primaryContainer else colors.surfaceContainer,
                                contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).testTag("icon_${icon.name}")
                                    .semantics { contentDescription = option.label(names); this.selected = chosen }) {
                                Box(contentAlignment = Alignment.Center) {
                                    option.Glyph(Modifier.size(if (vault) 32.dp else 26.dp), bitmap)
                                }
                            }
                            if (chosen) Surface(Modifier.align(Alignment.BottomEnd), shape = CircleShape, color = colors.primary) {
                                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp).padding(2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
