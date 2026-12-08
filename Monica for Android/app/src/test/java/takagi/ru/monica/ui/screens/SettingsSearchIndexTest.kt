package takagi.ru.monica.ui.screens

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {
    private fun entry(
        id: String,
        title: String,
        summary: String = "",
        path: String = "设置",
        keywords: String = "",
        category: SettingsSearchCategory = SettingsSearchCategory.TOP_ENTRY,
    ) = SettingsSearchEntry(id, title, summary, path, "test", keywords = keywords, category = category)

    @Test fun specificTitleRanksBeforeDescriptionAndParentPathMatches() {
        val entries = listOf(
            entry("parent", "显示方式", path = "设置 › 图标"),
            entry("description", "主应用外观", summary = "更换图标"),
            entry("title", "图标"),
        )
        assertEquals(listOf("title", "description", "parent"), searchSettings(entries, "图标").map { it.id })
    }

    @Test fun wordsCanMatchASettingAndItsLocationTogether() {
        val entries = listOf(
            entry("keyboard", "隐藏数字按键预览", path = "设置 › 自动填充", keywords = "键盘 PIN keyboard"),
            entry("number", "随机排列数字键", keywords = "键盘 PIN keyboard"),
        )
        assertEquals(listOf("keyboard"), searchSettings(entries, " 键盘   隐藏 ").map { it.id })
        assertEquals(listOf("keyboard"), searchSettings(entries, "自动填充 隐藏").map { it.id })
    }

    @Test fun englishCaseAndFullWidthInputAreNormalized() {
        val entries = listOf(entry("icon", "主应用图标", keywords = "Grok bot"))
        assertEquals(listOf("icon"), searchSettings(entries, "  ＧＲＯＫ　ＢＯＴ  ").map { it.id })
    }

    @Test fun blankAndUnmatchedQueriesDoNotReturnEverySetting() {
        val entries = listOf(entry("one", "自动锁定"))
        assertTrue(searchSettings(entries, "  \n ").isEmpty())
        assertTrue(searchSettings(entries, "不存在的设置").isEmpty())
    }

    @Test fun aliasesDoNotDiscardOtherRequiredWordsAndDuplicatesAreRemoved() {
        val original = entry("clipboard", "剪贴板自动清除", keywords = "清理 clipboard")
        assertEquals(1, searchSettings(listOf(original, original), "clipboard 清理").size)
        assertTrue(searchSettings(listOf(original), "clipboard 键盘").isEmpty())
    }

    @Test fun groupedResultsFollowOriginalCategoryOrderAndPreserveRankWithinEachCategory() {
        val results = listOf(
            entry("dev", "开发者设置", category = SettingsSearchCategory.DEVELOPER),
            entry("about", "版本", category = SettingsSearchCategory.ABOUT),
            entry("sec_first", "安全分析", category = SettingsSearchCategory.SECURITY),
            entry("data", "回收站", category = SettingsSearchCategory.DATA_MANAGEMENT),
            entry("sec_second", "主密码与锁定", category = SettingsSearchCategory.SECURITY),
            entry("theme", "外观", category = SettingsSearchCategory.APPEARANCE),
        )
        val grouped = groupSettingsSearchResults(results)
        assertEquals(
            listOf(
                SettingsSearchCategory.SECURITY,
                SettingsSearchCategory.DATA_MANAGEMENT,
                SettingsSearchCategory.APPEARANCE,
                SettingsSearchCategory.ABOUT,
                SettingsSearchCategory.DEVELOPER,
            ),
            grouped.map { it.category },
        )
        assertEquals(listOf("sec_first", "sec_second"), grouped.first().items.map { it.id })
    }

    @Test fun highlightQueryMatchesNormalizesCaseAndFullWidthAndMergesAdjacentSpans() {
        val highlighted = highlightSettingsQueryMatches(
            text = "HyperOS 兼容设置",
            query = "  ＨＹＰＥＲ OS ",
            highlightColor = Color.Blue,
        )
        assertEquals("HyperOS 兼容设置", highlighted.text)
        assertEquals(1, highlighted.spanStyles.size)
        assertEquals(0, highlighted.spanStyles.single().start)
        assertEquals(7, highlighted.spanStyles.single().end)
        assertTrue(highlightSettingsQueryMatches("HyperOS 兼容设置", "   ", Color.Blue).spanStyles.isEmpty())
    }

    @Test fun searchHighlightUsesOriginalCharacterOffsetsAfterUnicodeFolding() {
        listOf(
            Triple("İzin Yönetimi", "yönetimi", "Yönetimi"),
            Triple("Ａﬃcher", "affi", "Ａﬃ"),
            Triple("Cafe\u0301", "fé", "fe\u0301"),
        ).forEach { (title, query, expected) ->
            val span = highlightSettingsQueryMatches(title, query, Color.Blue).spanStyles.single()
            assertEquals(expected, title.substring(span.start, span.end))
        }
    }

    @Test fun paidSecurityOverviewIsPlusOnlyWhileDetailSecurityOptionRemainsOrdinary() {
        assertTrue(Setting.SECURITY_ANALYSIS.plusOnly)
        assertEquals(SettingsSearchCategory.SECURITY, Setting.SECURITY_ANALYSIS.toSearchCategory())
        assertFalse(Setting.PASSWORD_DETAIL_SECURITY_ANALYSIS_TITLE.plusOnly)
        assertEquals(SettingsSearchCategory.APPEARANCE, Setting.PASSWORD_DETAIL_SECURITY_ANALYSIS_TITLE.toSearchCategory())
    }
}
