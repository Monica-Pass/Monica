@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.sheetlab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import takagi.ru.monica.ui.components.animateMonicaContentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.*
import kotlinx.coroutines.launch
import takagi.ru.monica.bitwarden.ui.BitwardenExpandableSection
import takagi.ru.monica.bitwarden.ui.rememberBitwardenVaultMotion

@Composable
internal fun Reveal(open: Boolean, content: @Composable () -> Unit) {
    BitwardenExpandableSection(rememberBitwardenVaultMotion(open), content = content)
}

internal fun groupShape(first: Boolean, last: Boolean): RoundedCornerShape {
    val top = if (first) 22.dp else 5.dp
    val bottom = if (last) 22.dp else 5.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
internal fun LabHeader(title: String, icon: ImageVector, active: Boolean, onDismiss: () -> Unit, count: Int? = null) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ApprovalMorphingBadge(icon, active, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf,
            cs.tertiaryContainer, cs.onTertiaryContainer, cs.primaryContainer, cs.onPrimaryContainer)
        Text(title, Modifier.weight(1f).padding(horizontal = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (count != null) Text("$count", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        IconButton(onDismiss, Modifier.testTag("close")) {
            Icon(Icons.Rounded.Close, stringResource(R.string.lab_close))
        }
    }
}

internal data class PanelAction(val id: String, val label: Int, val icon: ImageVector)

private val demos = listOf(
    *rulePages.toTypedArray(),
    PanelAction("history", R.string.hist_title, Icons.Rounded.History),
    PanelAction("picker", R.string.lab_pick_authenticator_title, Icons.Rounded.VerifiedUser),
    PanelAction("password", R.string.lab_pick_password_title, Icons.Rounded.Key),
    PanelAction("actions", R.string.lab_add, Icons.Rounded.AddCircle),
    PanelAction("groups", R.string.lab_group_list, Icons.Rounded.Folder),
    PanelAction("filters", R.string.filter_preview, Icons.Rounded.FilterList),
    PanelAction("form", R.string.lab_form_title, Icons.Rounded.CreateNewFolder),
    PanelAction("passkeys", R.string.lab_passkeys, Icons.Rounded.Key),
)
private val addActions = listOf(
    PanelAction("api", R.string.lab_api, Icons.Rounded.Key),
    PanelAction("token", R.string.lab_token, Icons.Rounded.Token),
    PanelAction("ssh", R.string.lab_ssh, Icons.Rounded.Terminal),
    PanelAction("qr", R.string.lab_qr, Icons.Rounded.QrCode),
    PanelAction("gpg", R.string.lab_gpg, Icons.Rounded.EnhancedEncryption),
    PanelAction("notes", R.string.lab_form_notes_label, Icons.AutoMirrored.Rounded.Notes),
    PanelAction("fields", R.string.lab_fields, Icons.Rounded.DataObject),
)

@Composable
internal fun SheetLab(view: String?, onBack: () -> Unit) {
    var rules by rememberSaveable { mutableStateOf(rulePages.find { it.id == view }?.id) }
    val page = rulePages.find { it.id == rules }
    if (page != null) {
        val back: () -> Unit = if (view == page.id) onBack else { { rules = null } }
        BackHandler(onBack = back)
        RuleScreen(page, back)
        return
    }
    when (view) {
        "folder-motion" -> return FolderMotion(onBack)
        "wallet-style" -> return WalletStyleDemo(onBack)
        "steam-confirm" -> return design.monica.details.steamdesign.SteamConfirmationsScreen(onBack)
        "steam-inventory" -> return design.monica.details.steamdesign.SteamInventoryScreen(onBack)
        "steam-market" -> return design.monica.details.steamdesign.SteamMarketScreen(onBack)
    }
    var groups by rememberSaveable { mutableStateOf(view == "groups" || view == "cards/keepass") }
    if (groups) {
        val back: () -> Unit = if (view == "groups" || view == "cards/keepass") onBack else { { groups = false } }
        BackHandler(onBack = back)
        PasswordCardsDemo(Rail.Pending, back, keepass = true)
        return
    }
    if (view == "cards" || view?.startsWith("cards/") == true) {
        val initial = Rail.entries.find { it.name == view.substringAfter('/') } ?: Rail.Mdbx
        PasswordCardsDemo(initial, onBack)
        return
    }
    var history by rememberSaveable { mutableStateOf(view == "history") }
    var passkeys by rememberSaveable { mutableStateOf(view == "passkeys") }
    var panel by rememberSaveable { mutableStateOf(demos.firstOrNull { it.id == view && !passkeys && !history }?.id) }
    val results = remember { mutableStateMapOf<String, String>() }
    val resources = androidx.compose.ui.platform.LocalResources.current
    if (panel == "filters") {
        val back: () -> Unit = if (view == "filters") onBack else { { panel = null } }
        BackHandler(onBack = back)
        FilterMenuDemo(back)
        return
    }
    if (history) {
        val back: () -> Unit = if (view == "history") onBack else { { history = false } }
        BackHandler(onBack = back)
        HistoryDemo(back)
    } else if (passkeys) {
        val back = { passkeys = false }
        BackHandler(onBack = back)
        PasskeyDemo(back)
    } else {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.lab_back)) }
                Text(stringResource(R.string.lab_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            demos.forEachIndexed { index, demo ->
                val title = stringResource(demo.label)
                Surface(onClick = {
                    when (demo.id) {
                        in rulePages.map { it.id } -> rules = demo.id
                        "groups" -> groups = true
                        "history" -> history = true
                        "passkeys" -> passkeys = true
                        else -> panel = demo.id
                    }
                },
                    modifier = Modifier.padding(bottom = 2.dp).testTag(demo.id), color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = groupShape(index == 0, index == demos.lastIndex)) {
                    Row(Modifier.fillMaxWidth().animateMonicaContentSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(demo.icon, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            results[demo.id]?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                    }
                }
            }
        }
    }
    val id = panel ?: return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(result: String? = null) {
        scope.launch {
            sheet.hide()
            if (!sheet.isVisible) {
                if (result != null) results[id] = result
                panel = null
            }
        }
    }
    ModalBottomSheet(onDismissRequest = { panel = null }, sheetState = sheet, containerColor = approvalSheetContainerColor()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).semantics { testTagsAsResourceId = true }) {
            when (id) {
                "picker", "password" -> PickerDemo(id == "password", results[id], { close() }) { close(it) }
                "actions" -> ActionPanel(stringResource(R.string.lab_add), Icons.Rounded.Add, addActions,
                    onDismiss = { close() }, onAction = { close(resources.getString(it.label)) })
                "form" -> FormDemo({ close() }) { close(it.name) }
            }
        }
    }
}

@Composable
internal fun ActionPanel(title: String, icon: ImageVector, actions: List<PanelAction>,
    onDismiss: () -> Unit, onAction: (PanelAction) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(bottom = 12.dp)) {
        LabHeader(title, icon, active = false, onDismiss = onDismiss)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            actions.forEachIndexed { index, action ->
                Surface(onClick = { onAction(action) }, shape = groupShape(index == 0, index == actions.lastIndex),
                    color = approvalRaisedCardColor(), modifier = Modifier.testTag("action_${action.id}")) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(action.icon, null, Modifier.size(22.dp), tint = cs.primary)
                        Text(stringResource(action.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
