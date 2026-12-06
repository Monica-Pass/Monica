package takagi.ru.monica.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.credentialexchange.ImportDestinationKind
import java.util.UUID

internal suspend fun transferMdbxSelection(repository: DatabaseManagerRepository, source: DatabaseManagerLocation,
    target: DatabaseManagerLocation, snapshot: DatabaseManagerSnapshot, rows: List<MdbxStructureNode>, copy: Boolean,
    progress: suspend (Int,Int)->Unit, onSourceCommitted: (String) -> Unit = {}): DatabaseManagerReport {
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
        var copyConfirmed=false
        var sourceDeleted=false
        var finalized=false
        try {
            currentCoroutineContext().ensureActive(); authorize()
            val ids=native.managerBatch.copy(target.database.databaseId,batch,target.folderId,groups)
            copyConfirmed=true
            if(!copy) {
                native.managerBatch.deleteAfterCopy(source.database.databaseId,target.database.databaseId,
                    ids,batch,target.folderId,groups,afterSourceCommitted = {
                        // The source deletion is final for this batch even if publication or
                        // target-journal finalization fails afterwards.
                        sourceDeleted=true
                        completed+=batch.size
                        batch.forEach { onSourceCommitted(it.summary.id) }
                    })
            }
            native.managerBatch.complete(target.database.databaseId,ids)
            finalized=true
            // Copies have no source-deletion milestone, so count them only after finalization.
            if(copy && finalized) completed+=batch.size
        } catch(cancelled: CancellationException) { throw cancelled }
        catch(error: MdbxNativeCommitStateUnknownException) { throw error }
        catch(error: Exception) {
            val sourceRetainedAfterCopy=!copy && copyConfirmed && !sourceDeleted
            if(!sourceDeleted) batch.forEach { failures+=DatabaseManagerFailure(it.summary.title,error.message.orEmpty(),sourceRetainedAfterCopy) }
        }
        finally {
            attempted+=batch.size; batch.forEach { it.clear() }; batch.clear()
            bytes=0; payload=0; assets=0; commands=1
        }
        progress(attempted,rows.size)
    }
    try {
        if(!copy && source.database==target.database) {
            for(chunk in rows.chunked(128)) {
                var committedInChunk=0
                try {
                    currentCoroutineContext().ensureActive(); authorize()
                    withContext(NonCancellable) {
                        native.managerBatch.move(source.database.databaseId,chunk.map { expected.getValue(it.id) },target.folderId) {
                            committedInChunk=chunk.size
                            completed+=chunk.size
                            chunk.forEach { onSourceCommitted(it.id) }
                        }
                    }
                    completed+=chunk.size-committedInChunk
                } catch(cancelled: CancellationException) { throw cancelled }
                catch(error: MdbxNativeCommitStateUnknownException) { throw error }
                catch(error: Exception) { if(committedInChunk<chunk.size) chunk.forEach { failures+=DatabaseManagerFailure(it.name,error.message.orEmpty()) } }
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
    } catch (cancelled: CancellationException) {
        if (completed <= 0 && failures.isEmpty()) throw cancelled
        throw DatabaseManagerTransferCancelledException(DatabaseManagerReport(completed, failures), cancelled)
    }
    return DatabaseManagerReport(completed,failures)
}
