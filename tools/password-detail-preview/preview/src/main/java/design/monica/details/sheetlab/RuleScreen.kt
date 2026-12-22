package design.monica.details.sheetlab

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import design.monica.details.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import takagi.ru.monica.ui.components.animateMonicaContentSize

internal val rulePages = listOf(
    PanelAction("excluded", R.string.rules_fields, Icons.Rounded.TextFields),
    PanelAction("blocked", R.string.rules_blocked, Icons.Rounded.Block),
    PanelAction("neverSave", R.string.rules_save, Icons.Rounded.BookmarkRemove),
)

private const val mail = "net.thunderbird.android"
private const val contacts = "com.google.android.contacts"
private const val settings = "com.android.settings"
private data class Rule(val key: String, val pkg: String? = null, val domain: String? = null,
    val hint: String = "", val time: String = "") {
    val owner get() = pkg ?: requireNotNull(domain)
}

private val examples = listOf(
    Rule("e71b2a", mail, hint = "EMAIL_ADDRESS", time = "12/22  15:38"),
    Rule("a412fd", contacts, hint = "PHONE", time = "12/22  14:05"),
    Rule("8f5dc1", mail, hint = "EMAIL_ADDRESS", time = "12/21  09:16"),
    Rule("bd293a", mail, hint = "USERNAME", time = "12/20  11:25"),
    Rule("e4126f", contacts, hint = "EMAIL_ADDRESS", time = "12/19  19:02"),
    Rule("cab619", domain = "accounts.example.org", hint = "USERNAME", time = "12/18  12:58"),
    Rule("aa37d5", domain = "shop.example.com", hint = "PHONE", time = "12/17  08:47"),
)
private val saveExamples = listOf(Rule(mail, mail), Rule(contacts, contacts), Rule(settings, settings),
    Rule("example.org", domain = "example.org"), Rule("shop.example.com", domain = "shop.example.com"))

private data class AppLabel(val title: String, val info: android.content.pm.ApplicationInfo?)

private fun PackageManager.resolve(pkg: String): AppLabel {
    val info = runCatching { getApplicationInfo(pkg, 0) }.getOrNull()
    val title = info?.loadLabel(this)?.toString() ?: when (pkg) {
        mail -> "Thunderbird"
        else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
    return AppLabel(title, info)
}

@Composable
private fun RowScope.Identity(rule: Rule, app: AppLabel?) {
    val cs = MaterialTheme.colorScheme
    val pm = LocalContext.current.packageManager
    val icon by produceState<ImageBitmap?>(null, app) {
        value = withContext(Dispatchers.IO) {
            runCatching { app?.info?.loadIcon(pm)?.toBitmap(120, 120)?.asImageBitmap() }.getOrNull()
        }
    }
    val bitmap = icon
    if (bitmap != null) Image(bitmap, null, Modifier.size(40.dp))
    else Box(Modifier.size(40.dp).background(if (rule.pkg == null) cs.tertiaryContainer else cs.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(when (rule.pkg) { null -> Icons.Rounded.Language; mail -> Icons.Rounded.Email; else -> Icons.Rounded.Android },
            null, tint = if (rule.pkg == null) cs.onTertiaryContainer else cs.onPrimaryContainer)
    }
    Column(Modifier.weight(1f).padding(start = 10.dp)) {
        Text(app?.title ?: rule.owner, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        rule.pkg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun RemoveRule(label: String, remove: () -> Unit) {
    IconButton(remove) { Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.rules_remove, label),
        Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun FieldRow(rule: Rule, duplicate: Boolean, remove: () -> Unit) {
    val (title, icon) = when (rule.hint) {
        "EMAIL_ADDRESS" -> R.string.rules_email to Icons.Rounded.AlternateEmail
        "USERNAME" -> R.string.rules_name to Icons.Rounded.Person
        "PHONE" -> R.string.rules_phone to Icons.Rounded.Phone
        else -> R.string.rules_field to Icons.Rounded.TextFields
    }
    val label = stringResource(title) + if (duplicate) "  ·  \u2066#" + rule.key.takeLast(6) + "\u2069" else ""
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 5.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(listOfNotNull(rule.domain.takeIf { rule.pkg != null }, rule.time).joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RemoveRule(label, remove)
    }
}

@Composable
internal fun RuleScreen(page: PanelAction, back: () -> Unit) {
    val fields = page.id == "excluded"
    val blocked = page.id == "blocked"
    val context = LocalContext.current
    val res = LocalResources.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var query by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var removed by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var selected by rememberSaveable { mutableStateOf(arrayListOf(contacts, settings)) }
    val samples = if (fields) examples else saveExamples
    // Keep each app in its original position when its newest field is removed.
    val ownerOrder = remember(samples) { samples.map { it.owner }.distinct() }
    val apps by produceState<Map<String, AppLabel>?>(null, page.id) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val names = if (blocked) {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.distinct()
                    .filterNot { it == context.packageName }.plus(selected).distinct()
            } else samples.mapNotNull { it.pkg }.distinct()
            names.associateWith { pm.resolve(it) }.toList().sortedBy { it.second.title }.toMap()
        }
    }
    val records = if (blocked) apps.orEmpty().keys.map { Rule(it, it) } else samples.filterNot { it.key in removed }
    val matches = records.filter { rule ->
        listOfNotNull(rule.owner, apps?.get(rule.owner)?.title, rule.domain).any { it.contains(query.trim(), true) }
    }.groupBy { it.owner }
    val sections = if (blocked) listOf(R.string.rules_selected, R.string.rules_other) else listOf(R.string.rules_apps, R.string.rules_web)
    fun remove(rule: Rule) {
        removed = ArrayList(removed + rule.key)
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            if (snackbar.showSnackbar(res.getString(R.string.rules_removed), res.getString(R.string.rules_undo),
                    duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                removed = ArrayList(removed - rule.key)
            }
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = cs.surface) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.lab_back)) }
                Text(stringResource(page.label), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (!blocked && records.isNotEmpty()) {
                    if (fields) IconButton({
                        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                            records.joinToString("\n") { listOfNotNull(it.pkg, it.domain, it.hint, it.key, it.time).joinToString(" · ") })
                        context.startActivity(Intent.createChooser(share, res.getString(R.string.rules_share)))
                    }) { Icon(Icons.Rounded.Share, stringResource(R.string.rules_share)) }
                    IconButton({ confirm = true }) { Icon(Icons.Rounded.DeleteSweep, stringResource(R.string.rules_clear)) }
                }
            }
            if (records.isNotEmpty()) {
                TextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = CircleShape,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text(stringResource(if (blocked) R.string.rules_find else R.string.rules_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = if (query.isEmpty()) null else { { IconButton({ query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.lab_close)) } } },
                    colors = TextFieldDefaults.colors(focusedContainerColor = cs.surfaceContainerHigh, unfocusedContainerColor = cs.surfaceContainerHigh,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
            }
            if (apps == null || matches.isEmpty()) {
                Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    if (apps == null) CircularProgressIndicator() else {
                        Surface(shape = CircleShape, color = cs.secondaryContainer) {
                            Icon(if (records.isEmpty()) page.icon else Icons.Rounded.SearchOff, null, Modifier.padding(18.dp).size(32.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(when { records.isNotEmpty() || blocked -> R.string.rules_none
                            fields -> R.string.rules_empty_fields; else -> R.string.rules_empty_save }), style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                sections.forEachIndexed { section, label ->
                    val ordered = if (blocked) matches.values else ownerOrder.mapNotNull(matches::get)
                    val groups = ordered.filter { group ->
                        val primary = if (blocked) group.first().owner in selected else group.first().pkg != null
                        primary == (section == 0)
                    }
                    if (groups.isNotEmpty()) item(key = label) {
                        Text(stringResource(label) + "  ·  " + groups.size, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    }
                    itemsIndexed(groups, key = { _, group -> group.first().owner }) { index, group ->
                        val rule = group.first()
                        val owner = rule.owner
                        val app = apps?.get(owner)
                        val first = index == 0
                        val last = index == groups.lastIndex
                        if (fields) {
                            var expanded by rememberSaveable { mutableStateOf(owner == mail) }
                            RuleGroup(first, last, expanded, group.size, { expanded = !expanded },
                                identity = { Identity(rule, app) }, fields = {
                                    Column(Modifier.animateMonicaContentSize()) {
                                        group.forEach { field -> key(field.key) {
                                            FieldRow(field, samples.count { it.owner == owner && it.hint == field.hint } > 1) { remove(field) }
                                        } }
                                    }
                                })
                        } else {
                            val checked = owner in selected
                            val toggle = { selected = ArrayList(if (checked) selected - owner else selected + owner) }
                            Surface(Modifier.fillMaxWidth().animateItem(), shape = groupShape(first, last),
                                color = if (blocked && checked) cs.secondaryContainer else cs.surfaceContainer) {
                                Row(Modifier.then(if (blocked) Modifier.toggleable(checked, role = Role.Switch) { toggle() } else Modifier)
                                    .heightIn(min = 68.dp).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Identity(rule, app)
                                    if (blocked) Switch(checked, onCheckedChange = null, modifier = Modifier.padding(horizontal = 6.dp))
                                    else RemoveRule(app?.title ?: owner) { remove(rule) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.rules_clear)) },
        text = { Text(stringResource(R.string.rules_confirm, records.size)) },
        confirmButton = { Button({
            snackbar.currentSnackbarData?.dismiss()
            removed = ArrayList(samples.map { it.key })
            query = ""
            confirm = false
        }, colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)) { Text(stringResource(R.string.rules_clear)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.rules_cancel)) } })
}
