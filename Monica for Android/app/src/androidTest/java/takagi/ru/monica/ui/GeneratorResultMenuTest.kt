package takagi.ru.monica.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.After
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.R
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.ui.screens.ResultCard
import takagi.ru.monica.ui.screens.SshKeyResult

class GeneratorResultMenuTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun openSyntheticSession() {
        val isolated = InstrumentationRegistry.getArguments().getString("isolatedPackage")
        check(android.os.Process.myUid() / 100000 > 0 ||
            (context.packageName.endsWith(".pickertest") && isolated == context.packageName))
        SessionManager.attachAppContext(context)
        SessionManager.markUnlocked()
    }

    @After fun closeSyntheticSession() { SessionManager.markLocked() }

    @Test fun menuFollowsTapsAcrossTheResultCard() {
        compose.setContent {
            MaterialTheme { ResultCard("Synthetic", onCopy = {}) }
        }
        assertMenuFollowsTap("generator_result", "generator_result_menu")
    }

    @Test fun sshMenuFollowsTapsAcrossTheResultCard() {
        val key = SshKeyData(algorithm = "ED25519", publicKeyOpenSsh = "synthetic-public",
            privateKeyOpenSsh = "synthetic-private", fingerprintSha256 = "SHA256:fixture")
        compose.setContent { MaterialTheme { SshKeyResult(key) { _, _ -> } } }
        assertMenuFollowsTap("ssh_result", "ssh_actions")
    }

    @Test fun gpgMenuFollowsTapsAcrossTheResultCard() {
        val key = takagi.ru.monica.utils.GpgKeyGenerator.Key("public", "private", "AB12CD34", "Synthetic")
        compose.setContent {
            MaterialTheme {
                takagi.ru.monica.ui.screens.GpgKeyResult(key, false, {}, { _, _ -> }, {}, {})
            }
        }
        assertMenuFollowsTap("gpg_result", "gpg_actions")
    }

    private fun assertMenuFollowsTap(cardTag: String, menuTag: String) {
        val card = compose.onNodeWithTag(cardTag)
        fun openAt(fraction: Float): Float {
            card.performTouchInput { click(Offset(width * fraction, height * 0.7f)) }
            val popup = compose.onNodeWithTag(menuTag).assertIsDisplayed()
            val x = popup.fetchSemanticsNode().positionOnScreen.x
            androidx.test.espresso.Espresso.pressBack()
            compose.onNode(isPopup()).assertDoesNotExist()
            return x
        }
        val left = openAt(0.08f)
        val right = openAt(0.92f)
        assertTrue("The popup should follow the tap across the card", right > left)
    }

    @Test fun everyTextResultCopiesWholeValueAndOffersBothDraftFields() {
        val result = androidx.compose.runtime.mutableStateOf("symbols-%42-".repeat(16))
        var copied = ""
        var username = ""
        var password = ""
        compose.setContent { MaterialTheme {
            ResultCard(result.value, onCopy = { copied = it },
                onCreateUsername = { username = it }, onCreatePassword = { password = it })
        } }
        for (value in listOf(result.value, "word-example", "a long phrase with spaces", "004291", "  合成\nvalue 🔑  ")) {
            compose.runOnIdle { result.value = value }
            compose.onNodeWithTag("generator_result").performClick()
            compose.onNode(isPopup()).assertExists()
            compose.onAllNodes(hasText(value) and hasAnyAncestor(isPopup())).assertCountEquals(0)
            if (value == "004291") captureMenu("pin-menu.png")
            compose.onAllNodesWithText(context.getString(R.string.copy)).filterToOne(hasAnyAncestor(isPopup())).performClick()
            assertEquals(value, copied)
            compose.onNodeWithTag("generator_result").performClick()
            compose.onNodeWithText(context.getString(R.string.generator_create_username)).performClick()
            assertEquals(value, username)
            compose.onNodeWithTag("generator_result").performClick()
            compose.onNodeWithText(context.getString(R.string.generator_create_password)).performClick()
            assertEquals(value, password)
        }
    }

    @Test fun dismissReplacementAndLockNeverDispatchStaleActions() {
        val result = androidx.compose.runtime.mutableStateOf("Synthetic-before")
        var callbacks = 0
        compose.setContent { MaterialTheme {
            ResultCard(result.value, onCopy = { callbacks++ },
                onCreateUsername = { callbacks++ }, onCreatePassword = { callbacks++ })
        } }
        compose.onNodeWithTag("generator_result").performClick()
        androidx.test.espresso.Espresso.pressBack()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.onNodeWithTag("generator_result").performClick()
        compose.runOnIdle { result.value = "Synthetic-after" }
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.onNodeWithTag("generator_result").performClick()
        val staleCopy = compose.onNodeWithTag("generator_result_menu_copy")
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        compose.runOnIdle { SessionManager.markLocked(); staleCopy() }
        compose.onNode(isPopup()).assertDoesNotExist()
        assertEquals(0, callbacks)
    }

    @Test fun sshCardAndOverflowCopyDistinctCompleteMaterials() {
        val key = SshKeyData(algorithm = "ED25519", publicKeyOpenSsh = "ssh-ed25519 AAAA-test comment",
            privateKeyOpenSsh = "-----BEGIN OPENSSH PRIVATE KEY-----\nfixture\n-----END OPENSSH PRIVATE KEY-----",
            fingerprintSha256 = "SHA256:fixture")
        var copied: Pair<String, Boolean>? = null
        compose.setContent { MaterialTheme { SshKeyResult(key) { text, secret -> copied = text to secret } } }
        for ((label, value, secret) in listOf(
            Triple(R.string.ssh_key_copy_public, key.publicKeyOpenSsh, false),
            Triple(R.string.ssh_key_copy_fingerprint, key.fingerprintSha256, false),
            Triple(R.string.ssh_key_copy_private, key.privateKeyOpenSsh, true)
        )) {
            compose.onNodeWithTag("ssh_result").performClick()
            compose.onNodeWithText(key.privateKeyOpenSsh).assertDoesNotExist()
            for (material in listOf(key.publicKeyOpenSsh, key.fingerprintSha256, key.privateKeyOpenSsh)) {
                compose.onAllNodes(hasText(material) and hasAnyAncestor(isPopup())).assertCountEquals(0)
            }
            compose.onNodeWithText(context.getString(label)).performClick()
            assertEquals(value to secret, copied)
        }
        compose.onNodeWithContentDescription(context.getString(R.string.more_options)).performClick()
        compose.onNodeWithText(context.getString(R.string.ssh_key_copy_public)).assertIsDisplayed()
        captureMenu("ssh-menu.png")
    }

    @Test fun sshPublicOnlyAndChangedKeyNeverExposeStalePrivateActions() {
        val key = androidx.compose.runtime.mutableStateOf(SshKeyData(algorithm = "ED25519",
            publicKeyOpenSsh = "synthetic-public", privateKeyOpenSsh = "synthetic-private", fingerprintSha256 = "SHA256:one"))
        var copies = 0
        compose.setContent { MaterialTheme { SshKeyResult(key.value) { _, _ -> copies++ } } }
        compose.onNodeWithTag("ssh_result").performClick()
        compose.runOnIdle { key.value = key.value.copy(privateKeyOpenSsh = "", fingerprintSha256 = "SHA256:two") }
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.onNodeWithTag("ssh_result").performClick()
        compose.onNodeWithText(context.getString(R.string.ssh_key_copy_private)).assertDoesNotExist()
        val stale = compose.onNodeWithText(context.getString(R.string.ssh_key_copy_public))
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        compose.runOnIdle { SessionManager.markLocked(); stale() }
        compose.onNode(isPopup()).assertDoesNotExist()
        assertEquals(0, copies)
    }

    private fun captureMenu(name: String) {
        val output = File(context.filesDir, "generator-menus/$name")
        output.parentFile?.mkdirs()
        output.outputStream().use {
            compose.onNode(isPopup()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
