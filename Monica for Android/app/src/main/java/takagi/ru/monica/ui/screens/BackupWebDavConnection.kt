package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.OutlinedTextField
import takagi.ru.monica.utils.WebDavHelper

// Keep each login together. Never put the backup password into editable or saveable state.
internal class WebDavLogin(val serverUrl: String = "", val username: String = "", val password: String = "")

internal class WebDavLoginForm {
    var manual by mutableStateOf(WebDavLogin())
    var useBackup by mutableStateOf(false)
    var backup by mutableStateOf<WebDavLogin?>(null)
    private val pending = WebDavLogin()
    val canConnectToMdbx get() = login.serverUrl.isNotBlank() &&
        (useBackup || (login.username.isNotBlank() && login.password.isNotBlank()))
    val login get() = if (useBackup) backup ?: pending else manual
}

@Composable
internal fun WebDavLoginSession(content: @Composable (WebDavLoginForm) -> Unit) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    if (!unlocked) return
    val context = LocalContext.current.applicationContext
    key(generation) {
        val form = remember { WebDavLoginForm() }
        LaunchedEffect(form.useBackup) {
            if (!form.useBackup) return@LaunchedEffect
            val login = try {
                withContext(Dispatchers.IO) {
                    val helper = WebDavHelper(context)
                    helper.getCurrentConfig()?.let {
                        WebDavLogin(it.serverUrl, it.username, helper.getCurrentPasswordForEdit())
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            SessionManager.publishAtGeneration(generation) {
                if (form.useBackup) form.backup = login ?: WebDavLogin()
            }
        }
        content(form)
    }
}

@Composable
internal fun WebDavLoginFields(
    form: WebDavLoginForm,
    optionalCredentials: Boolean,
    onConnectionChanged: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val backupAvailable by produceState(false, form) {
        value = withContext(Dispatchers.IO) {
            runCatching { !WebDavHelper.savedServerAddress(context).isNullOrBlank() }.getOrDefault(false)
        }
    }
    val login = form.login
    var showPassword by remember(form.useBackup) { mutableStateOf(false) }
    fun edit(update: WebDavLogin.() -> WebDavLogin) {
        if (form.useBackup) return
        onConnectionChanged()
        form.manual = form.manual.update()
    }
    Column(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (backupAvailable || form.useBackup) {
            Row(
                modifier = Modifier.fillMaxWidth().toggleable(
                    value = form.useBackup,
                    role = Role.Switch,
                    onValueChange = {
                        onConnectionChanged()
                        form.backup = null
                        form.useBackup = it
                    },
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.webdav_reuse_backup), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = form.useBackup, onCheckedChange = null)
            }
        }
        if (form.useBackup) {
            if (form.backup == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else if (login.serverUrl.isBlank()) {
                Text(stringResource(R.string.keepass_webdav_not_configured))
            } else {
                Text(login.serverUrl, style = MaterialTheme.typography.bodyMedium)
                if (login.username.isNotBlank()) {
                    Text(login.username, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            OutlinedTextField(
                saveTextState = false,
                shape = DatabaseManagementFieldShape,
                value = login.serverUrl,
                onValueChange = { if (it != login.serverUrl) edit { WebDavLogin(it, username, password) } },
                label = { Text(stringResource(if (optionalCredentials) R.string.webdav_server_url else R.string.mdbx_webdav_url)) },
                placeholder = { Text("https://example.com/webdav") },
                leadingIcon = { Icon(Icons.Default.Cloud, null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                saveTextState = false,
                shape = DatabaseManagementFieldShape,
                value = login.username,
                onValueChange = { if (it != login.username) edit { WebDavLogin(serverUrl, it, password) } },
                label = { Text(stringResource(if (optionalCredentials) R.string.webdav_username_optional else R.string.mdbx_webdav_username)) },
                leadingIcon = { Icon(Icons.Default.Person, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                saveTextState = false,
                shape = DatabaseManagementFieldShape,
                value = login.password,
                onValueChange = { if (it != login.password) edit { WebDavLogin(serverUrl, username, it) } },
                label = { Text(stringResource(if (optionalCredentials) R.string.webdav_password_optional else R.string.mdbx_webdav_password)) },
                leadingIcon = { Icon(Icons.Default.Lock, null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = stringResource(if (showPassword) R.string.hide_password else R.string.show_password),
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    LocalServerPermission(login.serverUrl)
}
