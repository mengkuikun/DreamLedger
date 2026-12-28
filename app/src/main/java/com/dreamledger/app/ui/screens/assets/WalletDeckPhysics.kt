package com.dreamledger.app.ui.screens.assets

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure Kotlin circular-arc flip-deck physics for DreamLedger's Assets Wallet Deck.
 *
 * Conceptual model (100% original implementation):
 * - Cards stack cleanly in a compact circular deck showing up to 3 subtle peeking rear layers
 *   above the front card (total deck height stays compact regardless of having 2 or 15 cards).
 * - Driven by a single continuous [deckPosition] (infinite wrap-around in both directions with
 *   exact C0 continuity at every integer boundary, eliminating any state/snapTo 1-frame flash).
 * - Swiping UP (`phase: 0f -> +1f`) lifts the front card monotonically upward while smoothly
 *   dissolving to alpha = 0 right before the Z-handoff at `t = 0.50f`, then quietly settles it
 *   into the rear peeking slot (for decks of 2..4 cards) so overlapping cards NEVER Z-pop/flicker.
 * - Swiping DOWN (`phase: 0f -> -1f`) is the exact symmetric reverse of swiping UP.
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

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Wraps any signed index cleanly into `0 until totalCards`.
 */
fun wrapCardIndex(index: Int, totalCards: Int): Int {
    if (totalCards <= 0) return 0
    val mod = index % totalCards
    return if (mod < 0) mod + totalCards else mod
}

/**
 * Decomposes a continuous [deckPosition] into `(baseIndex, phase)` where `baseIndex` is in
 * `0 until totalCards` and `phase` is in `[0f, 1f)`.
 */
fun decomposeDeckPosition(deckPosition: Float, totalCards: Int): Pair<Int, Float> {
    if (totalCards <= 0) return 0 to 0f
    val baseFloor = floor(deckPosition.toDouble()).toInt()
    val phase = (deckPosition - baseFloor.toFloat()).coerceIn(0f, 1f)
    return wrapCardIndex(baseFloor, totalCards) to phase
}

/**
 * Number of visible rear deck layers peeking above the active front card (0..3).
 */
fun visibleRearLayers(totalCards: Int): Int = (totalCards - 1).coerceIn(0, 3)

/**
 * Maps an unbounded drag fraction (in card units) into `(-1f, +1f)` with exact 1:1 tracking up to
 * `±0.78` and C1-smooth asymptotic rubber-band resistance beyond that, so large drags never hit a
 * hard wall, jitter, or accidentally double-wrap a 2-card deck.
 */
fun dampDeckDragDelta(rawDelta: Float): Float {
    val absDelta = abs(rawDelta)
    val linearLimit = 0.78f
    if (absDelta <= linearLimit) return rawDelta
    val headroom = 1f - linearLimit
    val damped = linearLimit + headroom * tanh(((absDelta - linearLimit) / headroom).toDouble()).toFloat()
    return sign(rawDelta) * damped.coerceAtMost(0.999f)
}

/**
 * Decides whether a vertical drag gesture should commit a card flip based on drag fraction and
 * release velocity (positive velocity = swiping UP toward next card).
 */
fun shouldCommitDeckFlip(phase: Float, velocityCardsPerSec: Float): Int {
    // Once dragged clearly past halfway, ignore tiny opposite-direction release jitters
    if (phase >= 0.52f && velocityCardsPerSec > -2.2f) return 1
    if (phase <= -0.52f && velocityCardsPerSec < 2.2f) return -1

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
 * - `phase > 0f`: swiping UP (front card `0` lifts & dissolves before Z-handoff, then tucks to rear)
 * - `phase < 0f`: swiping DOWN (exact symmetric reverse bringing rear-most card to front)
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

    val clampedPhase = phase.coerceIn(-1f, 1f)

    // Negative phase is mathematically identical to the reverse of positive phase from base - 1
    if (clampedPhase < -0.0005f) {
        val shiftedDepth = wrapCardIndex(circularDepth + 1, totalCards)
        val equivalentPhase = (1f + clampedPhase).coerceIn(0f, 1f)
        return computeCircularDeckCardPose(
            circularDepth = shiftedDepth,
            totalCards = totalCards,
            phase = equivalentPhase,
            layerStepDp = layerStepDp,
            arcLiftDp = arcLiftDp
        )
    }

    val rearLayers = visibleRearLayers(totalCards)
    val frontY = rearLayers * layerStepDp
    val rearScale = (1f - rearLayers * 0.052f).coerceIn(0.82f, 1f)
    val rearDim = (rearLayers * 0.068f).coerceAtMost(0.24f)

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

    if (clampedPhase > 0.0005f) {
        val t = clampedPhase
        if (circularDepth == 0) {
            return if (t <= 0.50f) {
                // Phase 1: Lift monotonically upward with finger and dissolve cleanly to alpha=0 before Z-swap
                val u = (t / 0.50f).coerceIn(0f, 1f)
                val liftEase = sin(PI * 0.5 * u).toFloat()
                val y = frontY - liftEase * arcLiftDp
                val scale = lerpFloat(1f, 0.92f, u)
                val dim = lerpFloat(0f, 0.08f, u)
                val alpha = 1f - smoothstep(0.32f, 0.98f, u)
                CircularDeckCardPose(
                    offsetYDp = y,
                    scale = scale,
                    alpha = alpha,
                    zIndex = 42f,
                    dimAlpha = dim,
                    rotationXDeg = -liftEase * 6.5f
                )
            } else {
                // Phase 2: Z-handoff already completed at alpha=0; quietly settle into rear peeking slot
                val v = ((t - 0.50f) / 0.50f).coerceIn(0f, 1f)
                val showInRearSlot = totalCards <= rearLayers + 1
                if (showInRearSlot) {
                    val settle = 1f - (1f - v) * (1f - v)
                    val y = lerpFloat(-14f, 0f, settle)
                    val scale = lerpFloat(rearScale * 0.96f, rearScale, settle)
                    val alpha = smoothstep(0.16f, 0.92f, v)
                    CircularDeckCardPose(
                        offsetYDp = y,
                        scale = scale,
                        alpha = alpha,
                        zIndex = 4f,
                        dimAlpha = rearDim,
                        rotationXDeg = 0f
                    )
                } else {
                    CircularDeckCardPose(
                        offsetYDp = 0f,
                        scale = rearScale,
                        alpha = 0f,
                        zIndex = 4f,
                        dimAlpha = rearDim,
                        rotationXDeg = 0f
                    )
                }
            }
        }
        // All remaining cards smoothly glide forward by `t` slots
        return restPoseForDepth(circularDepth.toFloat() - t)
    }

    // At rest
    return restPoseForDepth(circularDepth.toFloat())
}
