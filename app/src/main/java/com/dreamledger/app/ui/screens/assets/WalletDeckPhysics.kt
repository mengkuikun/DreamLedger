package com.dreamledger.app.ui.screens.assets

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Pure Kotlin circular-arc flip-deck physics for DreamLedger's Assets Wallet Deck.
 *
 * Conceptual model (100% original implementation):
 * - Cards stack cleanly in a compact circular deck showing up to 3 subtle peeking rear layers
 *   above the front card (total deck height stays compact regardless of having 2 or 15 cards).
 * - Swiping UP (`phase: 0f -> +1f`) lifts the front card along a smooth sinusoidal arc over the
 *   top edge and tucks it to the back of the deck while the next card glides smoothly forward.
 * - Swiping DOWN (`phase: 0f -> -1f`) pulls the rear-most card over the top arc back to the front
 *   while existing cards recede one slot smoothly.
 * - Infinite wrap-around in both directions with zero dead walls and zero mid-overlap z-pop.
 */
data class CircularDeckCardPose(
    val offsetYDp: Float,
    val scale: Float,
    val alpha: Float,
    val zIndex: Float,
    val dimAlpha: Float,
    val rotationXDeg: Float
)

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * Wraps any signed index cleanly into `0 until totalCards`.
 */
fun wrapCardIndex(index: Int, totalCards: Int): Int {
    if (totalCards <= 0) return 0
    val mod = index % totalCards
    return if (mod < 0) mod + totalCards else mod
}

/**
 * Number of visible rear deck layers peeking above the active front card (0..3).
 */
fun visibleRearLayers(totalCards: Int): Int = (totalCards - 1).coerceIn(0, 3)

/**
 * Decides whether a vertical drag gesture should commit a card flip based on drag fraction and
 * release velocity (positive velocity = swiping UP toward next card).
 */
fun shouldCommitDeckFlip(phase: Float, velocityCardsPerSec: Float): Int {
    val projected = phase + (velocityCardsPerSec * 0.16f).coerceIn(-0.65f, 0.65f)
    return when {
        projected >= 0.34f -> 1
        projected <= -0.34f -> -1
        else -> 0
    }
}

/**
 * Computes the exact visual pose for card at circular depth [circularDepth]
 * (`0` = current front card, `1` = next card directly behind front, ..., `totalCards - 1` = rear-most)
 * given continuous flip [phase] in `[-1f .. +1f]`:
 * - `phase == 0f`: resting stack
 * - `phase > 0f`: swiping UP (front card `0` arcs over top to rear; `1` glides forward to front)
 * - `phase < 0f`: swiping DOWN (rear-most card `totalCards - 1` arcs over top to front)
 */
fun computeCircularDeckCardPose(
    circularDepth: Int,
    totalCards: Int,
    phase: Float,
    layerStepDp: Float = 22f,
    arcLiftDp: Float = 76f
): CircularDeckCardPose {
    if (totalCards <= 0) {
        return CircularDeckCardPose(0f, 1f, 0f, 0f, 0f, 0f)
    }
    if (totalCards == 1) {
        return CircularDeckCardPose(0f, 1f, 1f, 30f, 0f, 0f)
    }

    val rearLayers = visibleRearLayers(totalCards)
    val clampedPhase = phase.coerceIn(-1f, 1f)
    val frontY = rearLayers * layerStepDp

    fun restPoseForDepth(depth: Float): CircularDeckCardPose {
        val clampedDepth = depth.coerceIn(0f, rearLayers.toFloat() + 0.6f)
        val y = (frontY - clampedDepth * layerStepDp).coerceAtLeast(0f)
        val scale = (1f - clampedDepth * 0.052f).coerceIn(0.82f, 1f)
        val dim = (clampedDepth * 0.068f).coerceIn(0f, 0.24f)
        val alpha = if (depth > rearLayers + 0.5f) {
            0f
        } else if (depth > rearLayers) {
            (1f - (depth - rearLayers) * 2f).coerceIn(0f, 1f)
        } else {
            1f
        }
        return CircularDeckCardPose(
            offsetYDp = y,
            scale = scale,
            alpha = alpha,
            zIndex = 30f - clampedDepth * 5f,
            dimAlpha = dim,
            rotationXDeg = 0f
        )
    }

    // Swiping UP: front card (depth 0) lifts along sinusoidal arc and tucks to the rear
    if (clampedPhase > 0.0005f) {
        val t = clampedPhase
        if (circularDepth == 0) {
            val arc = sin(PI * t).toFloat()
            val targetRearY = 0f
            val targetRearScale = (1f - rearLayers * 0.052f).coerceIn(0.82f, 1f)
            val baseY = lerpFloat(frontY, targetRearY, t)
            val y = baseY - arc * arcLiftDp
            val scale = lerpFloat(1f, targetRearScale, t)
            val dim = lerpFloat(0f, (rearLayers * 0.068f).coerceAtMost(0.24f), t)
            // Z-handoff happens strictly at the elevated arc apex (t = 0.5) so cards never flash through each other
            val z = if (t < 0.5f) 42f else 4f
            val alpha = if (totalCards > rearLayers + 1 && t > 0.72f) {
                lerpFloat(1f, 0f, (t - 0.72f) / 0.28f)
            } else {
                1f
            }
            return CircularDeckCardPose(
                offsetYDp = y,
                scale = scale,
                alpha = alpha,
                zIndex = z,
                dimAlpha = dim,
                rotationXDeg = -arc * 6.5f
            )
        }
        // All remaining cards smoothly glide forward by `t` slots
        return restPoseForDepth(circularDepth.toFloat() - t)
    }

    // Swiping DOWN: rear-most card (depth == totalCards - 1) arcs over top and lands at front
    if (clampedPhase < -0.0005f) {
        val t = abs(clampedPhase)
        if (circularDepth == totalCards - 1) {
            val arc = sin(PI * t).toFloat()
            val startRearScale = (1f - rearLayers * 0.052f).coerceIn(0.82f, 1f)
            val baseY = lerpFloat(0f, frontY, t)
            val y = baseY - arc * arcLiftDp
            val scale = lerpFloat(startRearScale, 1f, t)
            val dim = lerpFloat((rearLayers * 0.068f).coerceAtMost(0.24f), 0f, t)
            val z = if (t < 0.5f) 4f else 42f
            val alpha = if (totalCards > rearLayers + 1 && t < 0.25f) {
                lerpFloat(0f, 1f, t / 0.25f)
            } else {
                1f
            }
            return CircularDeckCardPose(
                offsetYDp = y,
                scale = scale,
                alpha = alpha,
                zIndex = z,
                dimAlpha = dim,
                rotationXDeg = arc * 6.5f
            )
        }
        // Existing cards recede smoothly by `t` slots
        return restPoseForDepth(circularDepth.toFloat() + t)
    }

    // At rest
    return restPoseForDepth(circularDepth.toFloat())
}
