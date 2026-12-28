package com.dreamledger.app.domain.util

import java.math.BigInteger

/**
 * Pure Kotlin SemVer 2.0.0 parser and comparator.
 *
 * Supports optional leading `v`/`V` prefix (e.g. `v1.0.0-beta.2`), pre-release precedence
 * (`1.0.0 > 1.0.0-rc.1 > 1.0.0-beta.10 > 1.0.0-beta.2`), and ignores `+build` metadata
 * when comparing precedence per SemVer 2.0.0 Section 10 & 11.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
    val buildMetadata: String? = null
) : Comparable<SemVer> {

    val isPreRelease: Boolean
        get() = preRelease.isNotEmpty()

    val normalizedString: String
        get() = buildString {
            append(major).append('.').append(minor).append('.').append(patch)
            if (preRelease.isNotEmpty()) {
                append('-').append(preRelease.joinToString("."))
            }
        }

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val thisHasPre = preRelease.isNotEmpty()
        val otherHasPre = other.preRelease.isNotEmpty()
        if (!thisHasPre && !otherHasPre) return 0
        if (!thisHasPre) return 1
        if (!otherHasPre) return -1

        val maxLen = maxOf(preRelease.size, other.preRelease.size)
        for (i in 0 until maxLen) {
            val a = preRelease.getOrNull(i)
            val b = other.preRelease.getOrNull(i)
            if (a == null) return -1
            if (b == null) return 1
            if (a == b) continue

            val aNum = a.toNumericOrNull()
            val bNum = b.toNumericOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers always have lower precedence than non-numeric
                bNum != null -> 1
                else -> a.compareTo(b)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    companion object {
        private val SEMVER_REGEX = Regex(
            pattern = """^[vV]?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$"""
        )

        fun parse(raw: String): SemVer? {
            val trimmed = raw.trim()
            val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val preRaw = match.groupValues[4]
            val preParts = if (preRaw.isEmpty()) emptyList() else preRaw.split('.')
            val buildMeta = match.groupValues[5].ifEmpty { null }
            return SemVer(
                major = major,
                minor = minor,
                patch = patch,
                preRelease = preParts,
                buildMetadata = buildMeta
            )
        }

        fun isPreReleaseVersion(raw: String): Boolean {
            return parse(raw)?.isPreRelease == true
        }

        fun isNewer(candidate: String, current: String): Boolean {
            val c = parse(candidate) ?: return false
            val cur = parse(current) ?: return false
            return c > cur
        }

        private fun String.toNumericOrNull(): BigInteger? {
            if (isEmpty() || any { !it.isDigit() }) return null
            return runCatching { BigInteger(this) }.getOrNull()
        }
    }
}
