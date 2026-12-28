package com.dreamledger.app.ui.screens.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletDeckPhysicsTest {

    @Test
    fun wrapCardIndexWrapsBothPositiveAndNegativeCleanly() {
        assertEquals(0, wrapCardIndex(5, 5))
        assertEquals(4, wrapCardIndex(-1, 5))
        assertEquals(2, wrapCardIndex(-3, 5))
        assertEquals(0, wrapCardIndex(0, 1))
    }

    @Test
    fun commitFlipThresholdRespondsToDragAndVelocitySymmetrically() {
        assertEquals(1, shouldCommitDeckFlip(phase = 0.45f, velocityCardsPerSec = 0f))
        assertEquals(-1, shouldCommitDeckFlip(phase = -0.45f, velocityCardsPerSec = 0f))
        assertEquals(1, shouldCommitDeckFlip(phase = 0.15f, velocityCardsPerSec = 2.0f))
        assertEquals(-1, shouldCommitDeckFlip(phase = -0.15f, velocityCardsPerSec = -2.0f))
        assertEquals(0, shouldCommitDeckFlip(phase = 0.10f, velocityCardsPerSec = 0f))
    }

    @Test
    fun swipeUpArcLiftsFrontCardOverApexAndHandsOffZOrderCleanly() {
        val restFront = computeCircularDeckCardPose(circularDepth = 0, totalCards = 5, phase = 0f)
        val midPreApex = computeCircularDeckCardPose(circularDepth = 0, totalCards = 5, phase = 0.45f)
        val midPostApex = computeCircularDeckCardPose(circularDepth = 0, totalCards = 5, phase = 0.55f)
        val nextEmerging = computeCircularDeckCardPose(circularDepth = 1, totalCards = 5, phase = 0.55f)

        // Front card lifts noticeably upward at mid-arc
        assertTrue("Front card must arc upward", midPreApex.offsetYDp < restFront.offsetYDp)
        // Before apex front card is strictly on top; after apex it tucks cleanly behind emerging next card
        assertTrue(midPreApex.zIndex > nextEmerging.zIndex)
        assertTrue(midPostApex.zIndex < nextEmerging.zIndex)
        // Emerging next card finishes at full front scale when phase reaches 1.0
        val nextAtFront = computeCircularDeckCardPose(circularDepth = 1, totalCards = 5, phase = 1f)
        assertEquals(1f, nextAtFront.scale, 0.001f)
        assertEquals(restFront.offsetYDp, nextAtFront.offsetYDp, 0.01f)
    }

    @Test
    fun swipeDownArcBringsRearCardOverTopToFrontCleanly() {
        val restFront = computeCircularDeckCardPose(circularDepth = 0, totalCards = 5, phase = 0f)
        val returningPre = computeCircularDeckCardPose(circularDepth = 4, totalCards = 5, phase = -0.45f)
        val returningPost = computeCircularDeckCardPose(circularDepth = 4, totalCards = 5, phase = -0.55f)
        val returningLanded = computeCircularDeckCardPose(circularDepth = 4, totalCards = 5, phase = -1f)

        assertTrue(returningPre.zIndex < restFront.zIndex)
        assertTrue(returningPost.zIndex > restFront.zIndex)
        assertEquals(1f, returningLanded.scale, 0.001f)
        assertEquals(restFront.offsetYDp, returningLanded.offsetYDp, 0.01f)
    }

    @Test
    fun visibleRearLayersIsCappedAtThreeEvenForLargeDecks() {
        assertEquals(0, visibleRearLayers(1))
        assertEquals(1, visibleRearLayers(2))
        assertEquals(3, visibleRearLayers(4))
        assertEquals(3, visibleRearLayers(15))
    }

    @Test
    fun zHandoffOccursStrictlyAtZeroOpacityToPreventOverlapFlicker() {
        for (totalCards in listOf(2, 3, 4, 5, 10)) {
            val atHandoff = computeCircularDeckCardPose(circularDepth = 0, totalCards = totalCards, phase = 0.50f)
            val justAfterHandoff = computeCircularDeckCardPose(circularDepth = 0, totalCards = totalCards, phase = 0.54f)
            assertEquals("Card must be invisible at Z-handoff (total=$totalCards)", 0f, atHandoff.alpha, 0.001f)
            assertEquals("Card must stay invisible right after Z-handoff (total=$totalCards)", 0f, justAfterHandoff.alpha, 0.001f)
        }
    }

    @Test
    fun continuousDeckPositionIsPixelContinuousAcrossIntegerBoundaryForTwoAndFiveCards() {
        for (totalCards in listOf(2, 5)) {
            val (baseBefore, phaseBefore) = decomposeDeckPosition(0.9999f, totalCards)
            val (baseAfter, phaseAfter) = decomposeDeckPosition(1.0000f, totalCards)
            for (rawIndex in 0 until totalCards) {
                val poseBefore = computeCircularDeckCardPose(
                    circularDepth = wrapCardIndex(rawIndex - baseBefore, totalCards),
                    totalCards = totalCards,
                    phase = phaseBefore
                )
                val poseAfter = computeCircularDeckCardPose(
                    circularDepth = wrapCardIndex(rawIndex - baseAfter, totalCards),
                    totalCards = totalCards,
                    phase = phaseAfter
                )
                assertEquals("Alpha mismatch for card $rawIndex (total=$totalCards)", poseBefore.alpha, poseAfter.alpha, 0.01f)
                if (poseBefore.alpha > 0.001f || poseAfter.alpha > 0.001f) {
                    assertEquals("Y mismatch for card $rawIndex (total=$totalCards)", poseBefore.offsetYDp, poseAfter.offsetYDp, 0.1f)
                    assertEquals("Scale mismatch for card $rawIndex (total=$totalCards)", poseBefore.scale, poseAfter.scale, 0.005f)
                }
            }
        }
    }

    @Test
    fun largeDragRubberBandStaysWithinSingleCardAndCommitsReliably() {
        assertEquals(0.50f, dampDeckDragDelta(0.50f), 0.0001f)
        val hugeDrag = dampDeckDragDelta(3.5f)
        assertTrue("Large upward drag must stay < 1.0 to avoid double-wrap", hugeDrag in 0.95f..0.9995f)
        val hugeDownDrag = dampDeckDragDelta(-3.5f)
        assertTrue("Large downward drag must stay > -1.0 to avoid double-wrap", hugeDownDrag in -0.9995f..-0.95f)

        // Small opposite thumb-lift jitter after dragging past halfway must still commit
        assertEquals(1, shouldCommitDeckFlip(phase = 0.85f, velocityCardsPerSec = -1.5f))
        assertEquals(-1, shouldCommitDeckFlip(phase = -0.85f, velocityCardsPerSec = 1.5f))
    }
}
