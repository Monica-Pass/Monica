@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package design.monica.details.bitwardendesign

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import design.monica.details.approvaldesign.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.bitwarden.ui.BitwardenExpandableSection
import takagi.ru.monica.bitwarden.ui.bitwardenActionEntrance
import takagi.ru.monica.bitwarden.ui.rememberBitwardenVaultMotion

// Fixtures only: no account, vault, network or persistence dependencies.
internal data class Issue(val title: String, val id: String, val phase: Int, val conflict: Boolean = true)

private val examples = listOf(
    Issue("GitHub", "13a72e91-98d1-4000-8000-000000000001", R.string.bwp_download),
    Issue("GitHub", "81e26b40-98d1-4000-8000-000000000002", R.string.bwp_update),
    Issue("Figma", "9c0528bf-98d1-4000-8000-000000000003", R.string.bwp_download),
    Issue("Invoice.pdf", "67435d72-98d1-4000-8000-000000000004", R.string.bwp_attachment, false),
)

private enum class Panel { Server, Register, Hint, Issues, Compare, Details, Edit }

@Composable
internal fun BitwardenPreview(view: String?, onBack: () -> Unit) {
    var login by remember { mutableStateOf(view == null || view in listOf("login", "error", "server")) }
    var server by remember { mutableStateOf("https://vault.bitwarden.eu") }
    var items by remember { mutableStateOf(if (view == "empty") emptyList() else examples) }
    var resolved by remember { mutableStateOf(emptySet<String>()) }
    val issues = items.filterNot { it.id in resolved }
    var panel by remember { mutableStateOf(when (view) {
        "issues", "empty" -> Panel.Issues
        "conflict", "compare", "readonly" -> Panel.Compare
        "server" -> Panel.Server
        else -> null
    }) }
    var selected by remember { mutableStateOf(examples.first()) }
    var available by remember { mutableStateOf(view == "compare" || view == "readonly") }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun sync() {
        if (running) return
        running = true
        scope.launch {
            delay(1000)
            available = true
            running = false
        }
    }
    fun compare(issue: Issue) {
        selected = issue
        panel = Panel.Compare
    }
    if (login) {
        BitwardenLogin(view == "error", onBack, { login = false }, { panel = Panel.Server }, server,
            { panel = Panel.Register }, { panel = Panel.Hint })
    } else {
        SyncQueue(items, resolved, view == "locked", running, onBack, ::sync, { panel = Panel.Issues }, ::compare)
    }
    if (panel == null) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun dismiss() {
        scope.launch { sheet.hide(); if (!sheet.isVisible) panel = null }
    }
    val motion = LocalApprovalMotionEnabled.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scheme = LocalApprovalMotion.current
    val issueState = remember { IssuePanelState() }
    var previous by remember { mutableStateOf(Panel.Issues) }
    fun open(issue: Issue, edit: Boolean) {
        selected = issue
        previous = panel ?: Panel.Issues
        panel = if (edit) Panel.Edit else Panel.Details
    }
    ModalBottomSheet(
        onDismissRequest = { panel = null }, sheetState = sheet,
        containerColor = approvalSheetContainerColor(),
        dragHandle = { BottomSheetDefaults.DragHandle(Modifier.padding(top = 2.dp)) },
    ) {
        BackHandler(panel == Panel.Details || panel == Panel.Edit) { panel = previous }
        AnimatedContent(
            targetState = panel ?: return@ModalBottomSheet,
            modifier = Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true },
            transitionSpec = {
                if (!motion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                else {
                    val sign = if ((targetState > initialState) xor rtl) 1 else -1
                    (slideInHorizontally(scheme.defaultSpatialSpec()) { it * sign } togetherWith
                        slideOutHorizontally(scheme.defaultSpatialSpec()) { -it * sign })
                        .using(SizeTransform { _, _ -> scheme.defaultSpatialSpec() })
                }
            }, label = "bitwardenPanel",
        ) { page ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, bottom = 16.dp)) {
                when (page) {
                    Panel.Issues -> IssuesPanel(issues, issueState, running, ::sync, ::compare, ::open)
                    Panel.Compare -> Comparison(selected, available, running, view == "readonly", ::sync, ::dismiss,
                        { open(selected, it) }, {
                            resolved = resolved + selected.id
                            dismiss()
                        })
                    Panel.Server -> ServerPanel(server) { server = it; dismiss() }
                    Panel.Register, Panel.Hint -> {
                        val action = if (page == Panel.Register) R.string.bwl_register else R.string.bwl_hint
                        PanelTitle(stringResource(action), server)
                        var email by remember { mutableStateOf("") }
                        Input(email, { email = it }, R.string.bwl_email)
                        Button(::dismiss, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = email.isNotBlank()) {
                            Text(stringResource(action))
                        }
                    }
                    Panel.Details, Panel.Edit -> {
                        var title by remember(selected.id) { mutableStateOf(selected.title) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton({ panel = previous }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.bwl_back))
                            }
                            Text(stringResource(if (page == Panel.Edit) R.string.bwp_edit else R.string.bwp_details),
                                style = MaterialTheme.typography.titleLarge)
                        }
                        if (page == Panel.Edit) Input(title, { title = it }, R.string.bwp_title)
                        else Text(title, Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
                        ItemId(selected)
                        Button({
                            if (page == Panel.Edit) {
                                selected = selected.copy(title = title.trim())
                                items = items.map { if (it.id == selected.id) selected else it }
                            }
                            panel = previous
                        }, Modifier.fillMaxWidth(), enabled = title.isNotBlank()) { Text(stringResource(R.string.bwp_done)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerPanel(server: String, onDone: (String) -> Unit) {
    val hosts = listOf("https://vault.bitwarden.com", "https://vault.bitwarden.eu")
    var choice by remember { mutableIntStateOf(hosts.indexOf(server).let { if (it < 0) 2 else it }) }
    var custom by remember { mutableStateOf(if (choice == 2) server else "") }
    PanelTitle(stringResource(R.string.bwl_server), null)
    (hosts + stringResource(R.string.bwp_custom)).forEachIndexed { index, host ->
        Surface({ choice = index }, shape = staticGroupedShape(index, 3),
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            color = if (index == choice) MaterialTheme.colorScheme.primaryContainer else approvalRaisedCardColor()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(host, Modifier.weight(1f))
                Box(Modifier.size(24.dp)) {
                    if (index == choice) Icon(Icons.Rounded.Check, null)
                }
            }
        }
    }
    val customMotion = rememberBitwardenVaultMotion(choice == 2)
    BitwardenExpandableSection(customMotion) {
        Box(Modifier.bitwardenActionEntrance(customMotion).padding(top = 6.dp)) {
            Input(custom, { custom = it }, R.string.bwp_url)
        }
    }
    Button({ onDone(hosts.getOrNull(choice) ?: custom.trim()) }, Modifier.fillMaxWidth().padding(top = 10.dp),
        enabled = choice != 2 || custom.isNotBlank()) { Text(stringResource(R.string.bwp_done)) }
}

@Composable
internal fun Input(value: String, change: (String) -> Unit, label: Int, search: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    TextField(value, change, singleLine = true, modifier = Modifier.fillMaxWidth().testTag(if (search) "search" else "input"),
        shape = RoundedCornerShape(if (search) 32.dp else 16.dp),
        placeholder = { Text(stringResource(label)) },
        leadingIcon = if (search) ({ Icon(Icons.Rounded.Search, null) }) else null,
        trailingIcon = if (search && value.isNotEmpty()) ({
            IconButton({ change("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.bwp_clear)) }
        }) else null,
        colors = TextFieldDefaults.colors(focusedContainerColor = cs.surfaceContainerHighest,
            unfocusedContainerColor = cs.surfaceContainerHigh, focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent))
}
