package takagi.ru.monica.security

import org.junit.Assert.*
import org.junit.Test

class DomainReviewTest {
    @Test fun decodesAndComparesOnlyTheHost() {
        val site = reviewDomain("https://user@xn--mnica-jye.example:443/private?q=hidden")!!
        assertEquals("mоnica.example", site.saved)
        assertEquals("monica.example", site.similar)
        assertEquals("xn--mnica-jye.example", site.encoded)
        assertEquals(site, reviewDomain("mоnica.example"))
    }

    @Test fun ignoresPathsAndLegitimateSingleScriptLabels() {
        listOf("example.org/а", "пример.example", "παράδειγμα.test", "中文.example", "https://bad host", "androidapp://sample").forEach {
            assertNull(reviewDomain(it))
        }
    }

    @Test fun checksEveryWebsiteAndEveryLookalike() {
        assertEquals(listOf("paper.example", "monica.example"),
            reviewWebsites("normal.example, pарer.example, mоnica.example, mоnica.example").map { it.similar })
    }
}
