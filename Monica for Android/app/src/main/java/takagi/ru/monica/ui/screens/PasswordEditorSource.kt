package takagi.ru.monica.ui.screens

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.passwordProjectKey
import takagi.ru.monica.data.model.ProjectCredentialGroup
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.TemplateCredentialDraft
import takagi.ru.monica.data.model.isBarcodeEntry
import takagi.ru.monica.data.model.toStorageTarget
import takagi.ru.monica.domain.provider.PasswordSource
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.model.SecretValueState
import takagi.ru.monica.ui.model.plainValueOrEmpty
import takagi.ru.monica.viewmodel.PasswordViewModel

/** Raw inputs, for comparing the displayed detail with a fresh editor read before enabling Save. */
internal data class PasswordEditorInputs(
    val selected: PasswordEntry,
    val members: List<PasswordEntry>,
    val fields: Map<Long, List<CustomField>>,
    val targets: List<StorageTarget>,
)

internal class PasswordEditorSource(
    val inputs: PasswordEditorInputs,
    val entry: PasswordEntry,
    val primary: ProjectCredentialGroup.Group,
    val otherAccounts: List<ProjectCredentialGroup.Group>,
    val grouped: Boolean,
    val hasMetadata: Boolean,
    val groupsFailed: Boolean,
    val unreadable: Set<Long>,
    val otp: PasswordScreenAuthenticatorDraft,
    val template: TemplateCredentialDraft?,
    val templateFailed: Boolean,
    val ownerFields: List<CustomField>,
    val nativeTags: List<String> = emptyList(),
) {
    val primaryIds get() = primary.passwords.mapNotNull { it.originalEntryId }
}

/** No I/O on composition. Call on a worker; the selected row is not necessarily the primary account. */
internal fun preparePasswordEditorSource(
    input: PasswordEditorInputs,
    states: Map<Long, SecretValueState>,
    selectedFields: List<CustomField>?,
    decodeOtp: (String) -> String,
    decodeUsername: (String) -> String = { it },
    nativeReady: Boolean = true,
): PasswordEditorSource {
    val raw = input.selected
    val selectedState = states.getValue(raw.id)
    val entry = raw.copy(password = selectedState.plainValueOrEmpty(), username = decodeUsername(raw.username))
    val fields = input.fields.mapValues { (_, value) -> value.map(CustomFieldDraft::fromCustomField) }
    val metadata = fields.values.any { values -> values.any { it.title == ProjectCredentialGroup.FIELD } }
    var templateFailed = selectedFields == null || selectedState is SecretValueState.Unreadable || selectedState == SecretValueState.Hidden
    val template = try { TemplateCredentialDraft.load(entry, selectedFields.orEmpty().map(CustomFieldDraft::fromCustomField)) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { templateFailed = true; null }
    val members = input.members
    val needsGroups = metadata || (template == null && !entry.isBarcodeEntry() &&
        !entry.loginType.equals("SSO", true) && ProjectCredentialGroup.rowGroups(members, emptyMap()).size > 1)
    var groupsFailed = !nativeReady
    val restored = if (needsGroups) try {
        ProjectCredentialGroup.restoreForEditing(members.map { row ->
            val state = states.getValue(row.id)
            check(state is SecretValueState.Available || state == SecretValueState.Empty)
            row.copy(password = state.plainValueOrEmpty(), username = decodeUsername(row.username),
                authenticatorKey = decodeOtp(row.authenticatorKey))
        }, fields)
    } catch (e: CancellationException) { throw e }
      catch (e: Exception) {
          groupsFailed = true
          takagi.ru.monica.security.RuntimeDiagnostics.credentialLoadFailure(
              takagi.ru.monica.security.RuntimeDiagnostics.CredentialLoadStage.RESTORE, e)
          emptyList()
      } else emptyList()
    // An ambiguous group has no known primary username or authenticator. Never fall back
    // to displaying the tapped row's secret in that slot, even for a single frame.
    val primary = restored.firstOrNull() ?: ProjectCredentialGroup.Group(
        username = if (groupsFailed) "" else entry.username,
        otp = if (groupsFailed) "" else decodeOtp(entry.authenticatorKey),
        // A lone row still owns its own password, even when its metadata conflicts.
        // With several rows there is no basis for putting them all under the primary account.
        passwords = members.ifEmpty { listOf(raw) }.filter { !groupsFailed || (members.size <= 1 && it.id == raw.id) }.map { row ->
            ProjectCredentialGroup.Password(value = states.getValue(row.id).plainValueOrEmpty(), originalEntryId = row.id)
        },
    )
    val unreadable = states.filterValues { it is SecretValueState.Unreadable && it.source is PasswordSource.Bitwarden }.keys
    return PasswordEditorSource(input, entry, primary, restored.drop(1), restored.isNotEmpty(), metadata, groupsFailed,
        unreadable, resolvePasswordScreenAuthenticatorDraft(primary.otp, entry.title, primary.username),
        template, templateFailed, input.fields[primary.passwords.firstOrNull()?.originalEntryId ?: raw.id].orEmpty())
}

internal fun editorStorageTargets(selected: PasswordEntry, entries: List<PasswordEntry>): List<StorageTarget> = buildList {
    val current = selected.toStorageTarget()
    add(current)
    if (!selected.replicaGroupId.isNullOrBlank()) addAll(entries.asSequence()
        .filter { !it.isDeleted && !it.isArchived && it.replicaGroupId == selected.replicaGroupId }
        .map(PasswordEntry::toStorageTarget).distinctBy(StorageTarget::stableKey)
        .filter { it.stableKey != current.stableKey }.sortedBy(StorageTarget::stableKey).toList())
}

/** The detail reader already has these rows, fields and inspected secrets; never open a vault for a preview. */
internal fun editorReadAccess(selected: PasswordEntry, context: android.content.Context, generation: Long): PasswordEditorAccess? {
    if (selected.isLocalOnlyEntry()) return PasswordEditorAccess(generation)
    if (!selected.isBitwardenEntry()) return null
    val vault = selected.bitwardenVaultId ?: return null
    val repo = takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context.applicationContext)
    return PasswordEditorAccess(generation, repo.getVaultSessionGenerationFlow(vault)) { repo.isVaultUnlocked(vault) }
}

internal fun prepareDetailEditorOpenings(
    selected: PasswordEntry, members: List<PasswordEntry>, fields: Map<Long, List<CustomField>>,
    states: Map<Long, SecretValueState>, index: List<PasswordEntry>, settings: AppSettings,
    security: SecurityManager, access: PasswordEditorAccess,
): Map<Long, PasswordEditorOpening> {
    val key = selected.passwordProjectKey()
    if (!access.current() || members.any { it.passwordProjectKey() != key } ||
        selected.id !in fields || states.values.any { it !is SecretValueState.Available && it != SecretValueState.Empty } ||
        index.asSequence().filter { it.passwordProjectKey() == key }.map { it.id }.toSet() != fields.keys) return emptyMap()
    val targets = mutableMapOf<Pair<String?, String>, List<StorageTarget>>()
    fun targetsFor(row: PasswordEntry) = targets.getOrPut(row.replicaGroupId to row.toStorageTarget().stableKey) {
        editorStorageTargets(row, index)
    }
    val input = PasswordEditorInputs(selected, members.sortedBy { it.id }, fields, targetsFor(selected))
    return try {
        val source = preparePasswordEditorSource(input, states, fields[selected.id], security::decryptDataIfMonicaCiphertext)
        if (source.groupsFailed || source.templateFailed) return emptyMap()
        buildMap {
            put(selected.id, PasswordEditorOpening(source, settings, access))
            // A code's own Edit menu targets its row. Reuse the resolved accounts and field order;
            // only the selected entry, its storage targets and title-dependent OTP draft differ.
            if (source.grouped && source.template == null) for (row in members) {
                if (row.id == selected.id || row.authenticatorKey.isBlank() ||
                    row.isBarcodeEntry() || row.loginType.equals("SSO", true)) continue
                val entry = row.copy(password = states.getValue(row.id).plainValueOrEmpty())
                if (TemplateCredentialDraft.load(entry, fields.getValue(row.id).map(CustomFieldDraft::fromCustomField)) != null) continue
                val forRow = PasswordEditorSource(input.copy(selected = row, targets = targetsFor(row)), entry,
                    source.primary, source.otherAccounts, source.grouped, source.hasMetadata, source.groupsFailed,
                    source.unreadable, resolvePasswordScreenAuthenticatorDraft(source.primary.otp, entry.title, source.primary.username),
                    source.template, source.templateFailed, source.ownerFields)
                put(row.id, PasswordEditorOpening(forRow, settings, access))
            }
        }
    } catch (e: CancellationException) { throw e }
      catch (_: Exception) { emptyMap() } // The ordinary source reader handles unsupported/missing data.
}

internal suspend fun readPasswordEditorSource(
    model: PasswordViewModel, security: SecurityManager, id: Long, autofill: Boolean,
): PasswordEditorSource = withContext(Dispatchers.IO) {
    val selected = requireNotNull(model.getRawPasswordEntryById(kotlin.math.abs(id), forEdit = true))
    val editing = id > 0
    val selectedFields = try { model.getCustomFieldsByEntryIdSync(selected.id) }
        catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    val entries = if (editing) model.getRawActivePasswordEntries() else emptyList()
    val key = selected.passwordProjectKey()
    val members = if (editing) entries.filter { it.passwordProjectKey() == key }.sortedBy { it.id } else emptyList()
    val ids = members.map { it.id }
    val nativeReady = !editing || model.prepareNativeEditorSiblings(selected.id, ids)
    if (!nativeReady) takagi.ru.monica.security.RuntimeDiagnostics.credentialLoadFailure(
        takagi.ru.monica.security.RuntimeDiagnostics.CredentialLoadStage.NATIVE_BASELINE)
    val fields = if (editing) model.getCustomFieldsByEntryIds(ids) else emptyMap()
    val targets = editorStorageTargets(selected, entries)
    val input = PasswordEditorInputs(selected, members, ids.associateWith { fields[it].orEmpty() }, targets)
    val states = (members + selected).associateBy { it.id }.mapValues { model.inspectSecretState(it.value) }
    val source = preparePasswordEditorSource(input, states, selectedFields, security::decryptDataIfMonicaCiphertext,
        { name -> if (autofill) takagi.ru.monica.autofill_ng.AutofillSecretResolver.decryptPasswordOrNull(security, name) ?: name else name }, nativeReady)
    if (editing) {
        val owner = source.primaryIds.firstOrNull() ?: selected.id
        val ownerFields = model.getCustomFieldsByEntryIdSync(owner)
        check((owner !in ids || ownerFields == source.ownerFields) && (selectedFields == null ||
            selected.id !in ids || selectedFields == input.fields[selected.id])) { "Credential fields changed while opening the editor" }
        val ownerEntry = members.firstOrNull { it.id == owner } ?: selected
        val databaseId = ownerEntry.keepassDatabaseId
        if (databaseId != null) {
            val tags = if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(owner)) {
                requireNotNull(model.monicaKeePassStore).tags(owner)
            } else {
                takagi.ru.monica.utils.KeePassKdbxService.cachedNativeTags(databaseId, ownerEntry.keepassEntryUuid, null)
            }
            return@withContext source.withOwnerFields(ownerFields, tags)
        }
        if (owner !in ids) return@withContext source.withOwnerFields(ownerFields)
    }
    source
}

private fun PasswordEditorSource.withOwnerFields(fields: List<CustomField>, tags: List<String> = emptyList()) = PasswordEditorSource(
    inputs, entry, primary, otherAccounts, grouped, hasMetadata, groupsFailed, unreadable, otp, template, templateFailed, fields, tags)
