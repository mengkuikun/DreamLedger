package com.dreamledger.app.ui.components.onboarding

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingGeometryTest {

    @Test
    fun cutoutClampsSafelyInsideViewportAndComputesCapsuleCorner() {
        val edgeTarget = Rect(left = 4f, top = 1800f, right = 1076f, bottom = 1916f)
        val cutout = computeSpotlightCutout(
            targetRect = edgeTarget,
            paddingPx = 16f,
            containerWidth = 1080f,
            containerHeight = 1920f,
            defaultCornerPx = 40f,
            isCapsule = true
        )
        assertNotNull(cutout)
        assertEquals(0f, cutout!!.left, 0.01f)
        assertEquals(1080f, cutout.left + cutout.width, 0.01f)
        assertEquals(1920f, cutout.top + cutout.height, 0.01f)
        assertEquals(cutout.height / 2f, cutout.cornerRadiusPx, 0.01f)
        assertTrue(shouldPlaceTooltipAbove(cutout, containerHeight = 1920f))
    }

    @Test
    fun tallSectionCutoutIsCappedSoTooltipNeverOverlaps() {
        val tallCard = Rect(left = 32f, top = 220f, right = 1048f, bottom = 1680f)
        val cutout = computeSpotlightCutout(
            targetRect = tallCard,
            paddingPx = 16f,
            containerWidth = 1080f,
            containerHeight = 1920f,
            defaultCornerPx = 40f,
            isCapsule = false
        )!!
        assertTrue("Tall cutout must be capped <= 44% viewport", cutout.height <= 1920f * 0.44f + 1f)
        val tooltipY = computeTooltipTopY(
            cutout = cutout,
            tooltipHeightPx = 420f,
            containerHeightPx = 1920f,
            safeTopPx = 100f,
            safeBottomPx = 90f,
            gapPx = 36f
        )
        // Tooltip must sit strictly BELOW the cutout with no overlap!
        assertTrue(
            "Tooltip top ($tooltipY) must be >= cutout bottom (${cutout.top + cutout.height})",
            tooltipY >= cutout.top + cutout.height
        )
    }

    @Test
    fun topTargetPlacesTooltipBelowAndNullTargetReturnsNull() {
        assertNull(computeSpotlightCutout(null, 12f, 1080f, 1920f, 32f, false))
        val topCutout = computeSpotlightCutout(
            targetRect = Rect(40f, 100f, 400f, 200f),
            paddingPx = 12f,
            containerWidth = 1080f,
            containerHeight = 1920f,
            defaultCornerPx = 32f,
            isCapsule = false
        )!!
        assertFalse(shouldPlaceTooltipAbove(topCutout, containerHeight = 1920f))
    }

    @Test
    fun onboardingStepCatalogCoversAllTargetsUniquely() {
        assertEquals(6, DreamOnboardingSteps.size)
        val targets = DreamOnboardingSteps.mapNotNull { it.target }
        assertEquals(OnboardingTarget.entries.size, targets.distinct().size)
        assertTrue(DreamOnboardingSteps.all { it.title.isNotBlank() && it.description.isNotBlank() })
    }
}
