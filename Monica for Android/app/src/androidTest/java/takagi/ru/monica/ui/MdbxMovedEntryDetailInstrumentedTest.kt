package takagi.ru.monica.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.ui.screens.PasswordDetailScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel

@RunWith(AndroidJUnit4::class)
class MdbxMovedEntryDetailInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun movedEntryDetailRemainsOpen(): Unit = runBlocking {
        val fixture = TransferFixture()
        val model = PasswordViewModel(
            fixture.passwords,
            fixture.security,
            context = fixture.context,
            secureItemRepository = SecureItemRepository(fixture.db.secureItemDao()),
            customFieldRepository = CustomFieldRepository(fixture.db.customFieldDao()),
            strings = AppLocaleStringResolver(fixture.context),
            runStartupMaintenance = false,
        )
        try {
            val sourceId = fixture.db.passwordEntryDao().insertPasswordEntry(PasswordEntry(
                title = "${fixture.prefix}-moved-detail",
                username = "moved-user",
                password = fixture.security.encryptData("synthetic-moved-secret"),
                website = "https://example.invalid",
            ))
            val target = fixture.mdbx()
            model.movePasswordsToMdbxDatabaseAwait(listOf(sourceId), target.databaseId)
            val moved = fixture.db.passwordEntryDao().getAllPasswordEntriesSync().single { entry ->
                entry.mdbxDatabaseId == target.databaseId && entry.title.startsWith(fixture.prefix)
            }
            val navigatedBack = AtomicBoolean(false)
            compose.setContent {
                MonicaTheme {
                    PasswordDetailScreen(
                        viewModel = model,
                        passwordId = moved.id,
                        biometricEnabled = false,
                        onNavigateBack = { navigatedBack.set(true) },
                        onEditPassword = {},
                    )
                }
            }
            compose.waitUntil(30_000) {
                navigatedBack.get() || compose.onAllNodesWithText("moved-user").fetchSemanticsNodes().isNotEmpty()
            }
            assertFalse("Moved MDBX detail must not immediately navigate back", navigatedBack.get())
            assertTrue(compose.onAllNodesWithText("moved-user").fetchSemanticsNodes().isNotEmpty())
        } finally {
            model.viewModelScope.cancel()
            fixture.close()
        }
    }
}
