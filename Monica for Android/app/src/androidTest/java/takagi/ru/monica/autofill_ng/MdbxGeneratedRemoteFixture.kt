package takagi.ru.monica.autofill_ng

import android.content.Context
import android.content.ContextWrapper
import java.io.File
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.*

/** Uses the production incremental coordinator with a synthetic file transport, no cloud account. */
internal class MdbxGeneratedRemoteFixture(private val context: Context, private val database: PasswordDatabase,
    private val security: SecurityManager, private val databaseId: Long) {
    private val root = File(context.cacheDir,"generated-roundtrip-${UUID.randomUUID()}").apply { mkdirs() }
    private val peerFile = File(root,"receiver.mdbx")
    private val state = MdbxSyncStateStore(database.mdbxSyncStateDao())
    private val sender = Mdbx2RemoteSyncCoordinator(File(root,"sender"),
        Mdbx2RepositorySyncSessionProvider(Mdbx2Repository(context,database.localMdbxDatabaseDao(),security)),state)
    private val transport = DirectoryTransport(File(root,"remote").apply { mkdirs() })
    private var peerId: Long? = null
    private val preferencesName = "mdbx-generated-peer-${UUID.randomUUID()}"
    suspend fun prepare() {
        sender.publishBootstrap(databaseId,"vault.mdbx",transport)
        sender.downloadBootstrapTo("vault.mdbx",transport,peerFile)
    }
    suspend fun verify(objectId: String, password: String, vaultPassword: String) {
        val sent=sender.synchronize(databaseId,"vault.mdbx",transport)
        assertEquals(0,sent.blockedStreams); assertEquals(0,sent.conflicts); assertTrue(sent.uploadedSegments>0)
        val original=database.localMdbxDatabaseDao().getDatabaseById(databaseId)!!
        val id=database.localMdbxDatabaseDao().insertDatabase(original.copy(id=0L,filePath=peerFile.path,workingCopyPath=peerFile.path,cacheCopyPath=peerFile.path))
        peerId=id
        val peerContext=object:ContextWrapper(context) {
            override fun getApplicationContext(): Context=this
            override fun getSharedPreferences(name:String,mode:Int)=super.getSharedPreferences(if(name=="mdbx2_vault_sessions") preferencesName else name,mode)
        }
        val receiver=Mdbx2RemoteSyncCoordinator(File(root,"receiver"),
            Mdbx2RepositorySyncSessionProvider(Mdbx2Repository(peerContext,database.localMdbxDatabaseDao(),security)),state)
        receiver.registerDownloadedBootstrap(id,"vault.mdbx")
        val received=receiver.synchronize(id,"vault.mdbx",transport)
        assertEquals(0,received.blockedStreams); assertEquals(0,received.conflicts); assertTrue(received.downloadedSegments>0)
        Mdbx2NativeReadSessions.invalidate(id)
        uniffi.mdbx_ffi.openVault(peerFile.path,vaultPassword,"generated-independent-reader").use { vault ->
            val payload=Json.parseToJsonElement(readMdbxNativeObject(vault,objectId).payload).jsonObject
            assertEquals(password,payload["password_plain"]!!.jsonPrimitive.content)
        }
        assertEquals(0,sender.synchronize(databaseId,"vault.mdbx",transport).uploadedSegments)
    }
    suspend fun close() {
        listOfNotNull(databaseId,peerId).forEach { Mdbx2NativeReadSessions.invalidate(it); state.delete(it) }
        peerId?.let { database.localMdbxDatabaseDao().deleteDatabaseById(it) }
        context.deleteSharedPreferences(preferencesName)
        root.deleteRecursively()
    }
    private class DirectoryTransport(private val root: File):MdbxRemoteTransport {
        private fun file(path:String)=File(root,MdbxRemoteSyncPaths.normalizePath(path))
        private fun info(f:File)=MdbxRemoteObject(f.relativeTo(root).invariantSeparatorsPath,f.isDirectory,f.length(),
            if(f.isFile) MdbxRemoteSyncPaths.sha256Hex(f) else null)
        override suspend fun testConnection()=Unit
        override suspend fun stat(path:String)=file(path).takeIf { it.exists() }?.let(::info)
        override suspend fun list(path:String?)=(path?.let(::file)?:root).listFiles().orEmpty().map(::info)
        override suspend fun ensureDirectory(path:String) { check(file(path).let { it.isDirectory||it.mkdirs() }) }
        override suspend fun readTo(path:String,destination:File) { destination.parentFile!!.mkdirs();file(path).copyTo(destination,true) }
        override suspend fun writeFrom(path:String,source:File,mode:MdbxRemoteWriteMode,expectedVersion:String?):MdbxRemoteObject {
            val target=file(path)
            if(mode==MdbxRemoteWriteMode.IF_MATCH) check(target.isFile&&info(target).versionToken==expectedVersion)
            if(mode==MdbxRemoteWriteMode.CREATE_ONLY&&target.exists()) check(MdbxRemoteSyncPaths.sha256Hex(source)==MdbxRemoteSyncPaths.sha256Hex(target))
            else { target.parentFile!!.mkdirs();source.copyTo(target,true) }
            return info(target)
        }
    }
}
