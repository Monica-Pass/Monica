package takagi.ru.monica.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.credentialexchange.ImportDestinationKind
import java.util.UUID

internal suspend fun transferMdbxSelection(repository: DatabaseManagerRepository, source: DatabaseManagerLocation,
    target: DatabaseManagerLocation, snapshot: DatabaseManagerSnapshot, rows: List<MdbxStructureNode>, copy: Boolean,
    progress: suspend (Int,Int)->Unit): DatabaseManagerReport {
    require(source.database.kind==ImportDestinationKind.MDBX && target.database.kind==ImportDestinationKind.MDBX)
    val authorize=mdbxAttachmentAuthorization()
    val native=repository.mdbx
    val expected=native.nativeBrowser(source.database.databaseId).objects
    check(native.getCurrentHeadCommitId(source.database.databaseId).orEmpty()==snapshot.revision) { "The source changed; refresh before transfer" }
    val groups=mutableMapOf<String,String>()
    val failures=mutableListOf<DatabaseManagerFailure>()
    var completed=0; var attempted=0
    val batch=mutableListOf<MdbxManagerObject>()
    var bytes=0L; var payload=0L; var assets=0; var commands=1
    suspend fun flush() {
        if(batch.isEmpty()) return
        try {
            currentCoroutineContext().ensureActive(); authorize()
            val ids=native.managerBatch.copy(target.database.databaseId,batch,target.folderId,groups)
            if(!copy) {
                native.managerBatch.verify(target.database.databaseId,ids,batch,target.folderId,groups)
                currentCoroutineContext().ensureActive(); authorize()
                native.managerBatch.delete(source.database.databaseId,batch)
            }
            native.managerBatch.complete(target.database.databaseId,ids)
            completed+=batch.size
        } catch(cancelled: CancellationException) { throw cancelled }
        catch(error: Exception) { batch.forEach { failures+=DatabaseManagerFailure(it.summary.title,error.message.orEmpty()) } }
        finally {
            attempted+=batch.size; batch.forEach { it.clear() }; batch.clear()
            bytes=0; payload=0; assets=0; commands=1
        }
        progress(attempted,rows.size)
    }
    if(!copy && source.database==target.database) {
        for(chunk in rows.chunked(128)) {
            try {
                currentCoroutineContext().ensureActive(); authorize()
                native.managerBatch.move(source.database.databaseId,chunk.map { expected.getValue(it.id) },target.folderId)
                completed+=chunk.size
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(error: Exception) { chunk.forEach { failures+=DatabaseManagerFailure(it.name,error.message.orEmpty()) } }
            attempted+=chunk.size; progress(attempted,rows.size)
        }
    } else try {
        for(row in rows) {
            currentCoroutineContext().ensureActive(); authorize()
            val value=try {
                native.managerCapture(source.database.databaseId,row.id).copy(retainIdentity=!copy).also {
                    if(it.summary!=expected.getValue(row.id)) { it.clear(); error("The source changed; both copies were retained") }
                }
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(error: Exception) { failures+=DatabaseManagerFailure(row.name,error.message.orEmpty()); attempted++; continue }
            var owned=false
            try {
                val size=value.assets.sumOf { it.content.size.toLong() }
                val data=value.payload.toByteArray(Charsets.UTF_8).size.toLong()
                val count=1+2*value.labels.size
                if(batch.isNotEmpty() && (batch.size>=128 || bytes+size>8*1024*1024 || payload+data>128*1024 ||
                        assets+value.assets.size>64 || commands+count>256)) flush()
                batch+=value; owned=true; bytes+=size; payload+=data; assets+=value.assets.size; commands+=count
            } finally { if(!owned) value.clear() }
        }
        flush()
    } finally { batch.forEach { it.clear() } }
    return DatabaseManagerReport(completed,failures)
}
