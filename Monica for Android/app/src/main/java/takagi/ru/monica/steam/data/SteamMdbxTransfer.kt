package takagi.ru.monica.steam.data

import android.content.Context
import kotlinx.serialization.json.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.steam.importer.SteamMaFileBackupCodec

/** Reuse native manager transactions, including labels, attachment identities and future fields. */
internal suspend fun transferNativeSteam(context: Context, sourceId: Long, targetId: Long,
    accounts: List<SteamAccount>, folder: String?, copy: Boolean) {
    val manager=DatabaseManagerRepository(context)
    val source=DatabaseManagerLocation(ImportDestination(ImportDestinationKind.MDBX,sourceId))
    val target=DatabaseManagerLocation(ImportDestination(ImportDestinationKind.MDBX,targetId),folder)
    val snapshot=manager.browse(source)
    val summaries=manager.mdbx.nativeBrowser(sourceId).objects
    val selected=accounts.mapTo(linkedSetOf()) { account ->
        val ref=requireNotNull(MdbxNativeReference.decode(account.mdbxBaseline?.nativeRef))
        check(ref==MdbxNativeReference.from(sourceId,ref.vaultId,summaries.getValue(ref.objectId))) { "The Steam entry changed; reload it before transfer" }
        ref.objectId
    }
    val report=manager.transfer(source,target,selected,copy,snapshot.revision)
    check(report.failures.isEmpty() && report.completed==selected.size) {
        report.failures.joinToString("\n") { it.reason }.ifBlank { "Steam transfer is incomplete; original data was retained" }
    }
}

internal suspend fun requirePortableSteam(context: Context, databaseId: Long, accounts: List<SteamAccount>) {
    val manager=DatabaseManagerRepository(context)
    for(account in accounts) {
        val ref=requireNotNull(MdbxNativeReference.decode(account.mdbxBaseline?.nativeRef))
        val captured=manager.mdbx.managerCapture(databaseId,ref.objectId)
        try {
            check(ref==MdbxNativeReference.from(databaseId,ref.vaultId,captured.summary))
            check(captured.summary.version==1u && captured.assets.isEmpty() && captured.labels.isEmpty()) {
                "This Steam entry has native metadata or attachments. Transfer it to an MDBX database to preserve them."
            }
            val payload=Json.parseToJsonElement(captured.payload).jsonObject
            if (payload.keys.any { it in setOf("mafile_json","maFileJson","mafile","maFile","content","raw_json","rawJson") }) {
                check(payload.keys.all { it in setOf("kind","monica_entry_id","steamid","steam_id","account_name","mdbx_folder_id",
                    "mafile_json","maFileJson","mafile","maFile","content","raw_json","rawJson") }) {
                    "This Steam entry has unknown native fields. Transfer it to an MDBX database to preserve them."
                }
            }
            requireSteamMaFilePreserved(account.rawSteamGuardJson,SteamMaFileBackupCodec.encode(account))
        } finally { captured.clear() }
    }
}

internal fun requireSteamMaFilePreserved(original: String, destination: String) {
    fun contains(before: JsonElement,after: JsonElement): Boolean =
        if(before is JsonObject && after is JsonObject) before.all { (key,value) -> after[key]?.let { contains(value,it) }==true }
        else before==after
    check(contains(Json.parseToJsonElement(original),Json.parseToJsonElement(destination))) {
        "The destination cannot preserve the complete Steam record; the original was retained."
    }
}
