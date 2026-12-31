package com.dreamledger.app.ui.screens.settings

import com.dreamledger.app.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogRegistryTest {

    @Test
    fun releasesAreOrderedLatestFirstAndPopulated() {
        val releases = ChangelogRegistry.releases
        assertTrue(releases.isNotEmpty())
        assertEquals("v${BuildConfig.VERSION_NAME}", releases.first().version)
        releases.forEach { release ->
            assertTrue(release.version.startsWith("v"))
            assertTrue(release.summary.isNotBlank())
            assertTrue(release.items.isNotEmpty())
        }
    }

    @Test
    fun openSourceCreditsHaveValidLicensesAndHttpsUrls() {
        val credits = ChangelogRegistry.openSourceCredits
        assertTrue(credits.size >= 6)
        credits.forEach { credit ->
            assertTrue(credit.name.isNotBlank())
            assertTrue(credit.license.isNotBlank())
            assertTrue(credit.url.startsWith("https://"))
        }
    }
}
