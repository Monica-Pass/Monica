package takagi.ru.monica.ui.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PasswordCustomIconSupportTest {

    @Test
    fun firstWebsiteKeepsItsBrandWhenAnotherUrlIsAdded() {
        assertEquals(
            "github",
            resolveAutoMatchedSimpleIconSlugFromSlugs(
                availableSlugs = setOf("github", "steam"),
                website = "https://github.com/, https://steamcommunity.com/",
                title = "Steam"
            )
        )
    }

    @Test
    fun laterWebsitesAndAppsCannotOverrideTheFirstSitesFavicon() {
        assertNull(
            resolveAutoMatchedSimpleIconSlugFromSlugs(
                availableSlugs = setOf("github"),
                website = "https://linux.do，https://github.com/",
                appPackageName = "com.github.android"
            )
        )
    }

    @Test
    fun webDomainCannotInheritAnIconFromAnAssociatedAppPackage() {
        assertNull(
            resolveAutoMatchedSimpleIconSlugFromSlugs(
                availableSlugs = setOf("github"),
                website = "https://linux.do",
                title = "Linux.do论坛",
                appPackageName = "com.github.android"
            )
        )
    }

    @Test
    fun appOnlyEntryCanStillUseTheAssociatedAppIconSlug() {
        assertEquals(
            "github",
            resolveAutoMatchedSimpleIconSlugFromSlugs(
                availableSlugs = setOf("github"),
                website = "",
                title = "GitHub",
                appPackageName = "com.github.android"
            )
        )
    }
}
