package takagi.ru.monica.bitwarden

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.core.Serializer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.bitwarden.BitwardenVault
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Local display metadata shared by the main app and :ime; never sent to Bitwarden. */
internal object BitwardenVaultLabels {
    @Volatile private var instance: DataStore<Map<String, String>>? = null

    fun get(context: Context): DataStore<Map<String, String>> = instance ?: synchronized(this) {
        instance ?: MultiProcessDataStoreFactory.create(
            serializer = BitwardenVaultLabelSerializer,
            produceFile = { context.applicationContext.filesDir.resolve("datastore/bitwarden_vault_labels.json") },
        ).also { instance = it }
    }

    fun accountKey(vault: BitwardenVault): String = BitwardenVaultIdentity.buildAccountKey(
        vault.serverUrl, vault.userId, BitwardenVaultIdentity.resolveCanonicalEmail(vault))

    suspend fun save(context: Context, vault: BitwardenVault, remark: String) {
        val value = remark.trim()
        get(context).updateData { existing ->
            val key = accountKey(vault)
            if (value.isEmpty()) existing - key else existing + (key to value)
        }
    }

    fun observe(context: Context) = get(context).data.catch { error ->
        if (error is IOException) emit(emptyMap()) else throw error
    }

    suspend fun label(context: Context, vault: BitwardenVault): String = vault.displayLabel(observe(context).first())
}

internal fun BitwardenVault.localRemark(remarks: Map<String, String>): String =
    remarks[BitwardenVaultLabels.accountKey(this)].orEmpty()

internal fun BitwardenVault.displayLabel(remarks: Map<String, String> = emptyMap()): String =
    localRemark(remarks).trim().takeIf(String::isNotEmpty)
        ?: displayName?.trim()?.takeIf(String::isNotEmpty)
        ?: email.trim().ifEmpty { "Bitwarden" }

@Composable
internal fun rememberBitwardenVaultRemarks(): Map<String, String> {
    val context = LocalContext.current
    val flow = remember(context.applicationContext) {
        BitwardenVaultLabels.observe(context)
    }
    val remarks by flow.collectAsState(initial = emptyMap())
    return remarks
}

internal object BitwardenVaultLabelSerializer : Serializer<Map<String, String>> {
    private val serializer = MapSerializer(String.serializer(), String.serializer())
    override val defaultValue: Map<String, String> = emptyMap()
    override suspend fun readFrom(input: InputStream): Map<String, String> = try {
        Json.decodeFromString(serializer, input.readBytes().decodeToString(throwOnInvalidSequence = true))
    } catch (error: SerializationException) {
        throw CorruptionException("Invalid vault display preferences", error)
    } catch (error: CharacterCodingException) {
        throw CorruptionException("Invalid vault display preferences", error)
    }
    override suspend fun writeTo(t: Map<String, String>, output: OutputStream) {
        output.write(Json.encodeToString(serializer, t).encodeToByteArray())
    }
}
