package com.dreamledger.app.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun parseHandlesOptionalVPrefixPreReleaseAndBuildMetadata() {
        val v1 = SemVer.parse("v1.0.0-beta.2+20261227")
        assertNotNull(v1)
        assertEquals(1, v1!!.major)
        assertEquals(0, v1.minor)
        assertEquals(0, v1.patch)
        assertEquals(listOf("beta", "2"), v1.preRelease)
        assertEquals("20261227", v1.buildMetadata)
        assertTrue(v1.isPreRelease)
        assertEquals("1.0.0-beta.2", v1.normalizedString)

        val stable = SemVer.parse("1.2.3")
        assertNotNull(stable)
        assertFalse(stable!!.isPreRelease)
        assertEquals("1.2.3", stable.normalizedString)
    }

    @Test
    fun parseRejectsInvalidTagsSafely() {
        assertNull(SemVer.parse(""))
        assertNull(SemVer.parse("nightly"))
        assertNull(SemVer.parse("v1.0"))
        assertNull(SemVer.parse("v1.0.0.1"))
        assertNull(SemVer.parse("release-2026"))
    }

    @Test
    fun comparesCoreAndPreReleasePrecedencePerSemVer2() {
        val ordered = listOf(
            "1.0.0-alpha.1",
            "1.0.0-alpha.beta",
            "1.0.0-beta",
            "1.0.0-beta.2",
            "1.0.0-beta.10",
            "1.0.0-rc.1",
            "1.0.0",
            "1.0.1",
            "1.1.0-beta.1",
            "1.1.0",
            "2.0.0"
        ).map { SemVer.parse(it)!! }

        for (i in 0 until ordered.lastIndex) {
            assertTrue(
                "Expected ${ordered[i]} < ${ordered[i + 1]}",
                ordered[i] < ordered[i + 1]
            )
            assertTrue(
                "Expected ${ordered[i + 1]} > ${ordered[i]}",
                ordered[i + 1] > ordered[i]
            )
        }
    }

    @Test
    fun ignoresBuildMetadataDuringComparison() {
        val a = SemVer.parse("v1.0.0+build.1")!!
        val b = SemVer.parse("1.0.0+build.99")!!
        assertEquals(0, a.compareTo(b))
        assertFalse(SemVer.isNewer("v1.0.0+build.99", "1.0.0+build.1"))
    }

    @Test
    fun helperMethodsDetectPreReleaseAndNewerVersions() {
        assertTrue(SemVer.isPreReleaseVersion("1.0.0-beta.2"))
        assertTrue(SemVer.isPreReleaseVersion("v1.0.0-rc.1"))
        assertFalse(SemVer.isPreReleaseVersion("1.0.0"))
        assertFalse(SemVer.isPreReleaseVersion("invalid"))

        assertTrue(SemVer.isNewer("v1.0.0", "1.0.0-beta.2"))
        assertTrue(SemVer.isNewer("v1.0.0-beta.3", "1.0.0-beta.2"))
        assertFalse(SemVer.isNewer("v1.0.0-beta.2", "1.0.0-beta.2"))
        assertFalse(SemVer.isNewer("v1.0.0-beta.1", "1.0.0-beta.2"))
    }
}
