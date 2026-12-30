package takagi.ru.monica.ui.screens

import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.ProjectCredentialGroup
import takagi.ru.monica.data.model.TemplateCredentialDraft
import takagi.ru.monica.ui.components.EntryTypeChipOption

/** Lives only in the current save request. A cleared field is also a draft. */
internal class AutofillTemplateDrafts {
    private val templates = mutableMapOf<String, TemplateCredentialDraft>()
    private var commonTitle = ""
    private var apiKeys: List<ProjectCredentialGroup.Password>? = null
    private var originalPasswords = emptyList<ProjectCredentialGroup.Password>()

    fun select(
        option: EntryTypeChipOption,
        current: TemplateCredentialDraft?,
        title: String,
        website: String,
        passwords: List<String>,
        group: ProjectCredentialGroup.Group,
        apply: (TemplateCredentialDraft?, String, ProjectCredentialGroup.Group) -> Unit,
    ) {
        if (current != null) templates[current.type] = current
        if (current?.type != "WIFI") commonTitle = title
        var nextGroup = group
        if (current?.type == "API_KEY") {
            apiKeys = group.passwords
            nextGroup = group.copy(passwords = originalPasswords)
        }
        if (option == EntryTypeChipOption.API_KEY) {
            originalPasswords = group.passwords
            nextGroup = group.copy(passwords = apiKeys ?: passwords.map { ProjectCredentialGroup.Password(value = it) })
        }
        val next = templates[option.name] ?: initialTemplate(option, website, passwords.firstOrNull().orEmpty())
        val nextTitle = next?.takeIf { it.type == "WIFI" }?.value("ssid") ?: commonTitle
        apply(next, nextTitle, nextGroup)
    }

    private fun initialTemplate(option: EntryTypeChipOption, website: String, password: String): TemplateCredentialDraft? {
        // Never expose captured passwords as barcode text or interpret them as key material.
        val secret = when (option) {
            EntryTypeChipOption.API_KEY, EntryTypeChipOption.API_TOKEN, EntryTypeChipOption.WIFI -> password
            else -> ""
        }
        val entry = PasswordEntry(title = commonTitle, website = website, username = "", password = secret,
            loginType = option.name)
        val draft = TemplateCredentialDraft.load(entry, emptyList()) ?: return null
        return when (option) {
            EntryTypeChipOption.API_KEY -> draft.change("url", website)
            EntryTypeChipOption.API_TOKEN -> draft.change("api_base", website)
            else -> draft
        }
    }
}
