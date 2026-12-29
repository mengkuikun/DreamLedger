package com.dreamledger.app.ui.screens.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletDeckPhysicsTest {

    @Test
    fun wrapCardIndexAndVirtualStartPageAlignCleanly() {
        assertEquals(0, wrapCardIndex(5, 5))
        assertEquals(4, wrapCardIndex(-1, 5))
        assertEquals(2, wrapCardIndex(-3, 5))
        assertEquals(0, wrapCardIndex(0, 1))

        for (totalCards in listOf(2, 3, 5, 7)) {
            for (startIdx in 0 until totalCards) {
                val page = computeInitialVirtualPage(startIdx, totalCards)
                assertEquals(startIdx, wrapCardIndex(page, totalCards))
                assertEquals(wrapCardIndex(startIdx + 1, totalCards), wrapCardIndex(page + 1, totalCards))
                assertEquals(wrapCardIndex(startIdx - 1, totalCards), wrapCardIndex(page - 1, totalCards))
            }
        }
    }

    @Test
    fun visibleRearLayersShowsUpToThreeRearCardsForStackThickness() {
        assertEquals(0, visibleStackedRearLayers(1))
        assertEquals(1, visibleStackedRearLayers(2))
        assertEquals(2, visibleStackedRearLayers(3))
        assertEquals(3, visibleStackedRearLayers(4))
        assertEquals(3, visibleStackedRearLayers(15))
    }

    @Test
    fun verticalHighArcLiftsClearAndContinuouslyTucksToRearForTwoAndFiveCards() {
        for (totalCards in listOf(2, 5)) {
            val restFront = computeVerticalArcDeckPose(pageOffset = 0f, totalCards = totalCards)
            val preApex = computeVerticalArcDeckPose(pageOffset = -0.45f, totalCards = totalCards)
            val postApex = computeVerticalArcDeckPose(pageOffset = -0.55f, totalCards = totalCards)
            val incoming = computeVerticalArcDeckPose(pageOffset = 0.45f, totalCards = totalCards)

            assertTrue("Departing card must lift high upward at apex", preApex.offsetYDp < restFront.offsetYDp - 100f)
            assertEquals("Departing card stays 100% solid across apex", 1f, preApex.alpha, 0.001f)
            assertTrue("Before apex departing card stays above incoming", preApex.zIndex > incoming.zIndex)
            assertTrue("After apex departing card tucks behind incoming", postApex.zIndex < incoming.zIndex)

            // Exact pixel continuity across integer page boundary (0.9999 -> 1.0000)
            val (floorBefore, phaseBefore) = decomposeContinuousPagerPosition(5000.9999f)
            val (floorAfter, phaseAfter) = decomposeContinuousPagerPosition(5001.0000f)
            val count = minOf(totalCards, visibleStackedRearLayers(totalCards) + 2)
            for (rawIdx in 0 until totalCards) {
                val kBefore = wrapCardIndex(rawIdx - wrapCardIndex(floorBefore, totalCards), totalCards)
                val kAfter = wrapCardIndex(rawIdx - wrapCardIndex(floorAfter, totalCards), totalCards)
                if (kBefore < count && kAfter < count) {
                    val poseBefore = computeVerticalArcDeckPose(kBefore - phaseBefore, totalCards)
                    val poseAfter = computeVerticalArcDeckPose(kAfter - phaseAfter, totalCards)
                    assertEquals(poseBefore.alpha, poseAfter.alpha, 0.01f)
                    if (poseBefore.alpha > 0.01f || poseAfter.alpha > 0.01f) {
                        assertEquals(poseBefore.offsetYDp, poseAfter.offsetYDp, 0.2f)
                        assertEquals(poseBefore.scale, poseAfter.scale, 0.005f)
                    }
                }
            }
        }
    }

    @Test
    fun horizontalArcSwingsLeftClearAndTucksToRightRearSlotCleanly() {
        val cardWidth = 319f
        val step = 14f
        for (totalCards in listOf(2, 4, 5)) {
            val front = computeHorizontalArcDeckPose(0f, totalCards, cardWidth, step)
            val rear1 = computeHorizontalArcDeckPose(1f, totalCards, cardWidth, step)
            val preApex = computeHorizontalArcDeckPose(-0.45f, totalCards, cardWidth, step)
            val postApex = computeHorizontalArcDeckPose(-0.55f, totalCards, cardWidth, step)
            val incoming = computeHorizontalArcDeckPose(0.45f, totalCards, cardWidth, step)

            assertEquals(0f, front.offsetXDp, 0.001f)
            val rear1RightEdge = rear1.offsetXDp + cardWidth - cardWidth * (1f - rear1.scale) * 0.5f
            assertEquals(cardWidth + step, rear1RightEdge, 0.05f)
            assertTrue("Departing card swings far left at apex", preApex.offsetXDp < -cardWidth * 0.6f)
            assertEquals(1f, preApex.alpha, 0.001f)
            assertTrue(preApex.zIndex > incoming.zIndex)
            assertTrue(postApex.zIndex < incoming.zIndex)

            // Exact pixel continuity across integer page boundary
            val (floorBefore, phaseBefore) = decomposeContinuousPagerPosition(5000.9999f)
            val (floorAfter, phaseAfter) = decomposeContinuousPagerPosition(5001.0000f)
            val count = minOf(totalCards, visibleStackedRearLayers(totalCards) + 2)
            for (rawIdx in 0 until totalCards) {
                val kBefore = wrapCardIndex(rawIdx - wrapCardIndex(floorBefore, totalCards), totalCards)
                val kAfter = wrapCardIndex(rawIdx - wrapCardIndex(floorAfter, totalCards), totalCards)
                if (kBefore < count && kAfter < count) {
                    val poseBefore = computeHorizontalArcDeckPose(kBefore - phaseBefore, totalCards, cardWidth, step)
                    val poseAfter = computeHorizontalArcDeckPose(kAfter - phaseAfter, totalCards, cardWidth, step)
                    assertEquals(poseBefore.alpha, poseAfter.alpha, 0.01f)
                    if (poseBefore.alpha > 0.01f || poseAfter.alpha > 0.01f) {
                        assertEquals(poseBefore.offsetXDp, poseAfter.offsetXDp, 0.2f)
                        assertEquals(poseBefore.scale, poseAfter.scale, 0.005f)
                    }
                }
            }
        }
    }
}
