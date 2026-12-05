package takagi.ru.monica.ui.password

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.text.DecimalFormatSymbols
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.R

/**
 * U7/R5 复数解析（Robolectric）：确认门与复制汇总的三条计数文案在全部支持语言、
 * 各复数类别上都能经 Android 复数表解析出对应形式。缺类别会在运行时抛
 * NotFoundException，而确认门抛出等同移动中止——必须在 JVM 侧钉死。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = Application::class)
class MappingDegradationPluralsResolutionTest {

    private val countResources = listOf(
        R.plurals.entry_mapping_degradation_dialog_message,
        R.plurals.entry_mapping_copy_degradation_summary,
        R.plurals.entry_mapping_degradation_dialog_overflow,
    )

    /** 与 LocaleResourceCoverageTest 的语言目录一一对应。 */
    private val languageTags = listOf(
        "zh", "zh-Hant", "zh-Hant-TW", "lzh", "vi", "ja", "ru", "ko", "de", "es", "fr",
        "pl", "it", "pt", "pt-BR", "id", "tr", "ar",
    )

    @Test
    fun `every supported language resolves every plural category count`() {
        // 覆盖各语言复数规则的全部类别入口（俄/波 one-few-many、阿语 zero-one-two-few-many-other）。
        val counts = listOf(0, 1, 2, 3, 5, 11, 21, 100)
        languageTags.forEach { tag ->
            val resources = localizedResources(tag)
            val zeroDigit = DecimalFormatSymbols.getInstance(Locale.forLanguageTag(tag)).zeroDigit
            countResources.forEach { id ->
                counts.forEach { count ->
                    val text = resources.getQuantityString(id, count, count)
                    val localizedCount = count.toString().map { digit -> (zeroDigit + (digit - '0')).toChar() }.joinToString("")
                    assertTrue(
                        "$tag/${resources.getResourceEntryName(id)}/$count must render its count, got: $text",
                        text.contains(localizedCount),
                    )
                }
            }
        }
    }

    @Test
    fun `english distinguishes one entry from several entries`() {
        val resources = localizedResources("en")
        assertEquals(
            "1 entry carries semantics the target vault has no channel for. The original entry will be deleted only after you confirm.",
            resources.getQuantityString(R.plurals.entry_mapping_degradation_dialog_message, 1, 1),
        )
        assertEquals(
            "2 entries carry semantics the target vault has no channel for. The original entries will be deleted only after you confirm.",
            resources.getQuantityString(R.plurals.entry_mapping_degradation_dialog_message, 2, 2),
        )
        assertEquals("1 more entry", resources.getQuantityString(R.plurals.entry_mapping_degradation_dialog_overflow, 1, 1))
        assertEquals("3 more entries", resources.getQuantityString(R.plurals.entry_mapping_degradation_dialog_overflow, 3, 3))
        assertEquals(
            "Copied. 1 entry carries semantics the target vault has no channel for.",
            resources.getQuantityString(R.plurals.entry_mapping_copy_degradation_summary, 1, 1),
        )
        assertEquals(
            "Copied. 2 entries carry semantics the target vault has no channel for.",
            resources.getQuantityString(R.plurals.entry_mapping_copy_degradation_summary, 2, 2),
        )
    }

    @Test
    fun `each language selects the grammatical form of its plural category`() {
        // 阿语片段不含数字：%d 按该语言的数字系统输出。
        val expectedFragments = listOf(
            "de" to listOf(1 to "1 Eintrag enthält", 2 to "2 Einträge enthalten"),
            "es" to listOf(1 to "1 entrada contiene", 2 to "2 entradas contienen"),
            "fr" to listOf(0 to "0 entrée comporte", 2 to "2 entrées comportent"),
            "it" to listOf(1 to "1 voce contiene", 2 to "2 voci contengono"),
            "pt" to listOf(1 to "1 entrada contém", 2 to "2 entradas contêm"),
            "pt-BR" to listOf(1 to "1 entrada contém", 2 to "2 entradas contêm"),
            "tr" to listOf(1 to "kayıt, hedef kasa için kanalı olmayan bir anlam", 2 to "kayıt, hedef kasa için kanalı olmayan anlamlar"),
            "pl" to listOf(1 to "wpis zawiera", 2 to "wpisy zawierają", 5 to "wpisów zawiera", 22 to "wpisy zawierają"),
            "ru" to listOf(1 to "запись содержит", 2 to "записи содержат", 5 to "записей содержат", 21 to "запись содержит"),
            "ar" to listOf(
                1 to "الإدخال الأصلي",
                2 to "الإدخالان الأصليان",
                3 to "إدخالات دلالات",
                11 to "إدخالًا دلالات",
                100 to "إدخال دلالات",
            ),
            "zh" to listOf(1 to "个条目携带"),
            "zh-Hant" to listOf(1 to "個條目攜帶"),
            "lzh" to listOf(1 to "条所载之义"),
            "ja" to listOf(1 to "件のエントリには"),
            "ko" to listOf(1 to "개 항목에"),
            "vi" to listOf(1 to "mục chứa ngữ nghĩa"),
            "id" to listOf(1 to "entri membawa semantik"),
        )
        expectedFragments.forEach { (tag, fragments) ->
            val resources = localizedResources(tag)
            fragments.forEach { (count, fragment) ->
                val text = resources.getQuantityString(R.plurals.entry_mapping_degradation_dialog_message, count, count)
                assertTrue("$tag@$count must use \"$fragment\", got: $text", text.contains(fragment))
            }
        }
    }

    private fun localizedResources(tag: String): Resources {
        val context: android.content.Context = RuntimeEnvironment.getApplication()
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList.forLanguageTags(tag))
        return context.createConfigurationContext(configuration).resources
    }
}
