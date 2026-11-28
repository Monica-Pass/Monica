package takagi.ru.monica.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.transfer.*
import takagi.ru.monica.viewmodel.MdbxViewModel

class MdbxImportResumeUiTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun retryInLargeTextDetailCommitsAndRemovesPendingAction() = runBlocking {
        compose.runOnUiThread {
            compose.activity.setTurnScreenOn(true);compose.activity.setShowWhenLocked(true)
        }
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
        compose.waitUntil(10_000) { compose.activity.hasWindowFocus() }
        val f=TransferFixture(); val target=f.mdbx(); val db=f.db
        val model=MdbxViewModel(f.context.applicationContext as Application,db.localMdbxDatabaseDao(),db.mdbxRemoteSourceDao(),
            db.passwordEntryDao(),db.secureItemDao(),db.passkeyDao(),db.attachmentDao(),db.customFieldDao(),f.security,backgroundOnly=true)
        var mounted by mutableStateOf(true)
        try {
            val writer=ImportDestinationWriter(f.context,target,f.passwords,f.secureItems,TransferProgressReporter {
                throw CancellationException("synthetic pending import")
            })
            writer.validate();writer.insertPassword(PasswordEntry(title=f.prefix,username="synthetic",website="",password=f.security.encryptData("original")))
            runCatching { writer.finish() };model.refreshPendingImport(target.databaseId)
            val record=requireNotNull(db.localMdbxDatabaseDao().getDatabaseById(target.databaseId))
            compose.setContent {
                val pending by model.pendingImports.collectAsState()
                val state by model.operationState.collectAsState()
                val scope=rememberCoroutineScope()
                MaterialTheme(colorScheme=darkColorScheme()) {
                    androidx.compose.material3.Surface {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.5f)) {
                        if (mounted) MdbxVaultDetailPage(record,false,0,null,{}, {}, {}, {}, {}, {}, {}, null, {}, {},
                            onResumeImport=if(target.databaseId in pending) ({ scope.launch { model.resumeImport(target.databaseId) };Unit }) else null,
                            importBusy=state is MdbxViewModel.OperationState.Loading)
                    }
                    }
                }
            }
            compose.onNodeWithText(f.context.getString(R.string.retry)).performScrollTo().assertIsDisplayed()
            val image=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            java.io.File(f.context.filesDir,"mdbx-import-resume-ui.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
            image.recycle()
            compose.onNodeWithText(f.context.getString(R.string.retry)).performClick()
            compose.waitUntil(15_000) { target.databaseId !in model.pendingImports.value && model.operationState.value is MdbxViewModel.OperationState.Success }
            compose.onNodeWithText(f.context.getString(R.string.retry)).assertDoesNotExist()
            assertTrue(model.operationState.value is MdbxViewModel.OperationState.Success)
            assertEquals(1,f.mdbx.nativeBrowser(target.databaseId).objects.size)
        } finally {
            compose.runOnIdle { mounted = false }
            model.viewModelScope.cancel();f.close()
        }
    }

    @Test fun cancelledRetryRemainsAvailableAndRevokedClickDoesNotEscape() = runBlocking {
        compose.runOnUiThread {
            compose.activity.setTurnScreenOn(true); compose.activity.setShowWhenLocked(true)
        }
        compose.waitUntil(10_000) { compose.activity.hasWindowFocus() }
        val f = TransferFixture()
        val target = f.mdbx()
        val db = f.db
        val model = MdbxViewModel(f.context.applicationContext as Application, db.localMdbxDatabaseDao(), db.mdbxRemoteSourceDao(),
            db.passwordEntryDao(), db.secureItemDao(), db.passkeyDao(), db.attachmentDao(), db.customFieldDao(), f.security, backgroundOnly = true)
        val release = CompletableDeferred<Unit>()
        var holder: Job? = null
        try {
            val writer = ImportDestinationWriter(f.context, target, f.passwords, f.secureItems, TransferProgressReporter {
                throw CancellationException("synthetic prepared import")
            })
            writer.validate()
            writer.insertPassword(PasswordEntry(title = f.prefix, username = "synthetic", website = "", password = f.security.encryptData("original")))
            runCatching { writer.finish() }
            model.refreshPendingImport(target.databaseId)
            val held = CompletableDeferred<Unit>()
            holder = launch(Dispatchers.IO) {
                takagi.ru.monica.repository.MdbxOperationJournal(f.context, f.security, "import-resume").withLock(target.databaseId) {
                    held.complete(Unit); release.await()
                }
            }
            held.await()
            val retry = launch(Dispatchers.Main) { model.resumeImport(target.databaseId) }
            withTimeout(5_000) { model.operationState.first { it is MdbxViewModel.OperationState.Loading } }
            retry.cancelAndJoin()
            assertTrue(model.operationState.value is MdbxViewModel.OperationState.Idle)
            assertTrue(target.databaseId in model.pendingImports.value)
            assertTrue(MdbxImportResumeStore(f.context).list(target.databaseId).isNotEmpty())
            takagi.ru.monica.repository.Mdbx2NativeReadSessions.updateForeground(false)
            model.resumeImport(target.databaseId)
            assertTrue(model.operationState.value is MdbxViewModel.OperationState.Idle)
        } finally {
            release.complete(Unit); holder?.join()
            takagi.ru.monica.repository.Mdbx2NativeReadSessions.updateForeground(true)
            model.viewModelScope.cancel(); f.close()
        }
    }
}
