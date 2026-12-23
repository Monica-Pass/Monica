package takagi.ru.monica.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import takagi.ru.monica.data.model.PasswordContentBlocks
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R

/** Presentation choices only. Every section edits the existing password record. */
enum class PasswordContentSection(@StringRes val title: Int, @StringRes val description: Int, val icon: ImageVector) {
    NOTES(R.string.password_content_notes, R.string.password_content_notes_description, Icons.Default.Description),
    AUTHENTICATOR(R.string.section_security_verification, R.string.password_content_otp_description, Icons.Default.Shield),
    DOCUMENT(R.string.password_content_document, R.string.password_content_document_description, Icons.Default.Badge),
    PAYMENT(R.string.payment_info, R.string.password_content_payment_description, Icons.Default.CreditCard),
    CONTACT(R.string.personal_info, R.string.password_content_contact_description, Icons.Default.Person),
    ADDRESS(R.string.billing_address, R.string.password_content_address_description, Icons.Default.Home),
    TAGS(R.string.keepass_native_tags, R.string.note_tags_placeholder, Icons.Default.Label),
    CUSTOM_FIELDS(R.string.custom_fields, R.string.password_content_fields_description, Icons.Default.List),
    ATTACHMENTS(R.string.attachments, R.string.password_content_attachments_description, Icons.Default.AttachFile),
}

@Composable
fun PasswordContentAddButton(onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag("password_content_add")) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.password_content_add))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordContentMenu(
    sections: List<PasswordContentSection>,
    onAdd: (PasswordContentSection) -> Unit,
    onDismiss: () -> Unit,
    onAddBlock: ((PasswordContentBlocks.Kind) -> Unit)? = null,
    onAddCredential: (() -> Unit)? = null,
) {
    EditorSheet(stringResource(R.string.password_content_add), onDismiss) {
        if (onAddCredential != null) {
            EditorAction(R.string.project_credential, Icons.Default.Person, 0, 1,
                Modifier.testTag("add_project_credential"), onClick = onAddCredential)
            Spacer(Modifier.height(8.dp))
        }
        if (onAddBlock != null) {
            val kinds = listOf(PasswordContentBlocks.Kind.API_KEY, PasswordContentBlocks.Kind.API_TOKEN,
                PasswordContentBlocks.Kind.SSH_KEY, PasswordContentBlocks.Kind.QR_CODE, PasswordContentBlocks.Kind.GPG_KEY)
            kinds.forEachIndexed { index, kind ->
                EditorAction(kind.labelRes(), kind.blockIcon(), index, kinds.size,
                    Modifier.testTag("block_add_${kind.name}")) { onAddBlock(kind) }
            }
            Spacer(Modifier.height(8.dp))
        }
        sections.forEachIndexed { index, section ->
            EditorAction(section.title, section.icon, index, sections.size,
                Modifier.testTag("password_content_choose_${section.name}")) { onAdd(section) }
        }
    }
}
