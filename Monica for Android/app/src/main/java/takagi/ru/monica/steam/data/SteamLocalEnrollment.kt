package takagi.ru.monica.steam.data

import takagi.ru.monica.R
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.importer.SteamMaFileParser
import takagi.ru.monica.steam.importer.SteamMaFilePayload
import takagi.ru.monica.steam.service.SteamLoginImportService.Enrollment
import takagi.ru.monica.utils.StringResolver

internal fun localSteamEnrollment(
    strings: StringResolver,
    displayName: String?,
    keepSession: Boolean = true,
    repository: () -> SteamAccountRepository
): Enrollment {
    val generation = SessionManager.lockGeneration.value
    fun current() = SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation
    var verifiedDraft: SteamMaFilePayload? = null
    return Enrollment(::current) { result, pendingId, pending ->
        val payload = SteamMaFileParser().parseSteamGuardJson(
            steamId = result.steamId,
            deviceId = result.payload.deviceId,
            steamGuardJson = result.payload.steamGuardJson,
            accessToken = result.accessToken.takeUnless { pending || !keepSession },
            refreshToken = result.refreshToken.takeUnless { pending || !keepSession },
            displayNameOverride = displayName
        )
        // A recovery copy can generate codes, but must not authorize online actions.
        val local = if (pending) {
            payload.copy(displayName = strings.get(R.string.steam_activation_pending_name, payload.displayName))
        } else payload
        val id = repository().saveEnrollment(local, pendingId, pending, verifiedDraft, ::current)
        if (pending) verifiedDraft = local
        id
    }
}
