package takagi.ru.monica.ui.scanner

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.ui.screens.ScannerFrame

@RunWith(AndroidJUnit4::class)
class ScannerFrameUiTest {
    @get:Rule val compose = createComposeRule()
    @Test fun frameKeepsCameraPixelsVisibleInLightTheme() = verify(false)
    @Test fun frameKeepsCameraPixelsVisibleInDarkTheme() = verify(true)

    private fun verify(dark: Boolean) {
        val backdrop = Color(0xFF713B59)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(backdrop), contentAlignment = Alignment.Center) { ScannerFrame() }
            }
        }
        val bitmap = compose.onNodeWithTag("scanner_frame").captureToImage().asAndroidBitmap()
        val background = android.graphics.Color.rgb(113, 59, 89)
        // The guide may change shape, but must not hide the camera pixels it asks users to scan.
        for (x in 30..70 step 10) for (y in 30..70 step 10) {
            assertEquals("Viewfinder must remain transparent in its scanning area", background,
                bitmap.getPixel(x * bitmap.width / 100, y * bitmap.height / 100))
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
        assertTrue("Guide must be visible against a camera background", pixels.count { it != background } > pixels.size / 100)
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "scanner-frame-${if (dark) "dark" else "light"}.png")
            .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
