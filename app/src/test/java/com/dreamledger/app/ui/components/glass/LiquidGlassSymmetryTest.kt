package com.dreamledger.app.ui.components.glass

import com.dreamledger.app.core.logging.DreamLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassSymmetryTest {

    @Test
    fun jellyScaleStretchesWhileMovingAndCompressesOnBrakingBounce() {
        val pressed = 78f / 56f
        // Positive stretch during fast travel (identical for left or right since driven by abs(velocity))
        val moving = computeSymmetricJellyScale(
            pos = 1.5f,
            maxIndex = 3f,
            baseScaleX = pressed,
            baseScaleY = pressed,
            stretch = +0.20f
        )
        assertTrue(moving.first > pressed)
        assertTrue(moving.second < pressed)

        // Negative stretch during under-damped arrival braking overshoot: horizontal squash + vertical pop
        val braking = computeSymmetricJellyScale(
            pos = 1.5f,
            maxIndex = 3f,
            baseScaleX = pressed,
            baseScaleY = pressed,
            stretch = -0.08f
        )
        assertTrue(braking.first < pressed)
        assertTrue(braking.second > pressed)
    }

    @Test
    fun edgeGuardIsStrictlySymmetricOnLeftAndRightOuterTabs() {
        val pressed = 78f / 56f
        val middle = computeSymmetricJellyScale(
            pos = 1.5f,
            maxIndex = 3f,
            baseScaleX = pressed,
            baseScaleY = pressed,
            stretch = 0.22f
        )
        val rightEdge = computeSymmetricJellyScale(
            pos = 3.0f,
            maxIndex = 3f,
            baseScaleX = pressed,
            baseScaleY = pressed,
            stretch = 0.22f
        )
        val leftEdge = computeSymmetricJellyScale(
            pos = 0.0f,
            maxIndex = 3f,
            baseScaleX = pressed,
            baseScaleY = pressed,
            stretch = 0.22f
        )

        assertEquals(leftEdge.first, rightEdge.first, 0.0001f)
        assertEquals(leftEdge.second, rightEdge.second, 0.0001f)
        assertTrue(rightEdge.first < middle.first)
        assertTrue(rightEdge.first in 1.32f..1.56f)
    }

    @Test
    fun flingProjectionCarriesForwardInertiaIntoNeighborTab() {
        // Quick flick right from 0.32 carries forward to tab 1 instead of snapping back to 0
        assertEquals(1, projectFlingTargetTab(currentValue = 0.32f, releaseVelocity = +4.5f, tabsCount = 4))
        // Quick flick left from 2.68 carries backward to tab 2 instead of snapping back to 3
        assertEquals(2, projectFlingTargetTab(currentValue = 2.68f, releaseVelocity = -4.5f, tabsCount = 4))
        // Stationary release snaps cleanly to nearest tab
        assertEquals(0, projectFlingTargetTab(currentValue = 0.32f, releaseVelocity = 0f, tabsCount = 4))
        // Clamped within valid range
        assertEquals(3, projectFlingTargetTab(currentValue = 2.9f, releaseVelocity = +12f, tabsCount = 4))
        assertEquals(0, projectFlingTargetTab(currentValue = 0.1f, releaseVelocity = -12f, tabsCount = 4))
    }

    @Test
    fun dreamLoggerMasksSensitiveCredentials() {
        val masked = DreamLogger.sanitizeMessage("Authorization: Basic dXNlcjpwYXNz password=mysecret123")
        assertFalse(masked.contains("dXNlcjpwYXNz"))
        assertFalse(masked.contains("mysecret123"))
        assertTrue(masked.contains("***"))
    }
}
