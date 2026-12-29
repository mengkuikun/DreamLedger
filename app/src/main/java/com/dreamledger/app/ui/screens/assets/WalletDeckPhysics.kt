package com.dreamledger.app.ui.screens.assets

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Pure Kotlin 3D High-Arc Loop-Back physics driven by Compose's official `VerticalPager` and
 * `HorizontalPager`:
 * - Restores the rich 3-rear-layer stack thickness (up to 4 cards simultaneously visible) and
 *   physical "arc over & tuck back to the rear of the deck" circular feel of DreamLedger's
 *   original Wallet Deck.
 * - Eliminates the old mid-overlap Z-pop flash by lifting the departing card high enough along
 *   an unclipped 3D spatial arc (over the top in vertical mode, out to the left in horizontal
 *   mode) so it clears the emerging card before handing off `zIndex` at `t = 0.50f`.
 * - Powered by continuous `Pager` page position (`currentPage + currentPageOffsetFraction`) for
 *   rock-solid bidirectional swiping, native Android fling inertia, and zero bounce-back.
 */
const val WALLET_VIRTUAL_PAGE_COUNT = 10_000

data class VerticalArcCardPose(
    val offsetYDp: Float,
    val scale: Float,
    val alpha: Float,
    val zIndex: Float,
    val dimAlpha: Float,
    val rotationXDeg: Float
)

data class HorizontalArcCardPose(
    val offsetXDp: Float,
    val offsetYDp: Float,
    val scale: Float,
    val alpha: Float,
    val zIndex: Float,
    val dimAlpha: Float,
    val rotationYDeg: Float,
    val rotationZDeg: Float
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
 * Number of visible rear deck layers peeking behind the active front card (0..3, showing up to 4 cards).
 */
fun visibleStackedRearLayers(totalCards: Int): Int = (totalCards - 1).coerceIn(0, 3)

/**
 * Computes a centered virtual Pager starting page aligned to a multiple of [totalCards] plus
 * [initialCardIndex], so `wrapCardIndex(page, totalCards)` always equals the exact card index.
 */
fun computeInitialVirtualPage(initialCardIndex: Int, totalCards: Int): Int {
    if (totalCards <= 1) return 0
    val half = WALLET_VIRTUAL_PAGE_COUNT / 2
    val alignedBase = half - (half % totalCards)
    return alignedBase + wrapCardIndex(initialCardIndex, totalCards)
}

/**
 * Decomposes a continuous Pager position (`currentPage + currentPageOffsetFraction`) into
 * `(floorPage, localPhase)` where `localPhase` is strictly in `[0f, 1f)`.
 * Rendering virtual pages `floorPage + k` for `k in 0 until min(totalCards, rearLayers + 2)`
 * guarantees every card appears at most once with exact pixel continuity across integers.
 */
fun decomposeContinuousPagerPosition(continuousPage: Float): Pair<Int, Float> {
    val floorPage = floor(continuousPage.toDouble()).toInt()
    val localPhase = (continuousPage - floorPage.toFloat()).coerceIn(0f, 1f)
    return floorPage to localPhase
}

/**
 * Computes the 3D high-arc loop-back pose for a card at slot `k` (`pageOffset = k - localPhase`)
 * in the **Vertical Stacked Deck**:
 * - `pageOffset == 0f`: front card at rest (`y = frontYDp`, `scale = 1f`).
 * - `pageOffset ∈ (-1f, 0f)`: front card soaring over a tall 3D top arc (`t = -pageOffset`) to
 *   clear the card underneath before switching `zIndex` at `t = 0.50f` and tucking into the rear
 *   slot (or reverse when swiping down to pull the rear-most card back to the front).
 * - `pageOffset > 0f`: rear cards stacked cleanly above the front card, gliding forward linearly.
 */
fun computeVerticalArcDeckPose(
    pageOffset: Float,
    totalCards: Int,
    layerStepDp: Float = 22f
): VerticalArcCardPose {
    if (totalCards <= 0) {
        return VerticalArcCardPose(0f, 1f, 0f, 0f, 0f, 0f)
    }
    if (totalCards == 1) {
        return VerticalArcCardPose(0f, 1f, 1f, 30f, 0f, 0f)
    }

    val rearLayers = visibleStackedRearLayers(totalCards)
    val frontYDp = rearLayers * layerStepDp
    val rearScale = (1f - rearLayers * 0.052f).coerceIn(0.82f, 1f)
    val rearDim = (rearLayers * 0.068f).coerceAtMost(0.24f)

    if (pageOffset < -0.0005f) {
        val t = (-pageOffset).coerceIn(0f, 1f)
        val arc = sin(PI * t).toFloat()
        // Adaptive high lift clears the emerging card's top edge at apex (t = 0.5) for 2, 3, and 4+ cards
        val effectiveLiftDp = 182f - frontYDp * 0.45f
        val baseY = lerpFloat(frontYDp, 0f, t)
        val y = baseY - arc * effectiveLiftDp
        val scale = (lerpFloat(1f, rearScale, t) - arc * 0.04f).coerceIn(0.80f, 1f)
        val dim = lerpFloat(0f, rearDim, t)
        val z = if (t < 0.5f) 42f else 4f
        val alpha = if (totalCards > rearLayers + 1 && t > 0.72f) {
            lerpFloat(1f, 0f, (t - 0.72f) / 0.28f)
        } else {
            1f
        }
        return VerticalArcCardPose(
            offsetYDp = y,
            scale = scale,
            alpha = alpha,
            zIndex = z,
            dimAlpha = dim,
            rotationXDeg = -arc * 10f
        )
    }

    val clampedDepth = pageOffset.coerceIn(0f, rearLayers.toFloat() + 0.6f)
    val y = (frontYDp - clampedDepth * layerStepDp).coerceAtLeast(0f)
    val scale = (1f - clampedDepth * 0.052f).coerceIn(0.82f, 1f)
    val dim = (clampedDepth * 0.068f).coerceIn(0f, 0.24f)
    val alpha = when {
        pageOffset > rearLayers + 0.5f -> 0f
        pageOffset > rearLayers -> (1f - (pageOffset - rearLayers) * 2f).coerceIn(0f, 1f)
        else -> 1f
    }

    return VerticalArcCardPose(
        offsetYDp = y,
        scale = scale,
        alpha = alpha,
        zIndex = 30f - clampedDepth * 5f,
        dimAlpha = dim,
        rotationXDeg = 0f
    )
}

/**
 * Computes the 3D side-arc loop-back pose for a card at slot `k` (`pageOffset = k - localPhase`)
 * in the **Horizontal Right-Stacked Deck**:
 * - `pageOffset == 0f`: front card flush on the left (`x = 0dp`, `scale = 1f`).
 * - `pageOffset > 0f`: up to 3 rear cards neatly stacked to the right with exact scale-compensated
 *   [layerStepDp] peeking strips.
 * - `pageOffset ∈ (-1f, 0f)`: front card swings smoothly LEFT along a 3D arc (`t = -pageOffset`),
 *   clears the deck edge before handing off `zIndex` at `t = 0.50f`, and tucks gracefully back into
 *   the rear-most right slot (or exact reverse when swiping right to bring the rear card forward).
 */
fun computeHorizontalArcDeckPose(
    pageOffset: Float,
    totalCards: Int,
    cardWidthDp: Float = 319f,
    layerStepDp: Float = 14f
): HorizontalArcCardPose {
    if (totalCards <= 0) {
        return HorizontalArcCardPose(0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f)
    }
    if (totalCards == 1) {
        return HorizontalArcCardPose(0f, 0f, 1f, 1f, 30f, 0f, 0f, 0f)
    }

    val rearLayers = visibleStackedRearLayers(totalCards)
    val rearScale = (1f - rearLayers * 0.052f).coerceIn(0.82f, 1f)
    val rearDim = (rearLayers * 0.068f).coerceAtMost(0.24f)
    val rearX = rearLayers * layerStepDp + cardWidthDp * (1f - rearScale) * 0.5f

    if (pageOffset < -0.0005f) {
        val t = (-pageOffset).coerceIn(0f, 1f)
        val arc = sin(PI * t).toFloat()
        val baseX = lerpFloat(0f, rearX, t)
        val swingLeftDp = cardWidthDp * 0.88f
        val x = baseX - arc * swingLeftDp
        val y = -arc * 16f
        val scale = (lerpFloat(1f, rearScale, t) - arc * 0.04f).coerceIn(0.80f, 1f)
        val dim = lerpFloat(0f, rearDim, t)
        val z = if (t < 0.5f) 42f else 4f
        val alpha = if (totalCards > rearLayers + 1 && t > 0.72f) {
            lerpFloat(1f, 0f, (t - 0.72f) / 0.28f)
        } else {
            1f
        }
        return HorizontalArcCardPose(
            offsetXDp = x,
            offsetYDp = y,
            scale = scale,
            alpha = alpha,
            zIndex = z,
            dimAlpha = dim,
            rotationYDeg = -arc * 16f,
            rotationZDeg = -arc * 4.5f
        )
    }

    val clampedDepth = pageOffset.coerceIn(0f, rearLayers.toFloat() + 0.6f)
    val scale = (1f - clampedDepth * 0.052f).coerceIn(0.82f, 1f)
    val scaleRightEdgeComp = cardWidthDp * (1f - scale) * 0.5f
    val x = clampedDepth * layerStepDp + scaleRightEdgeComp
    val dim = (clampedDepth * 0.068f).coerceIn(0f, 0.24f)
    val alpha = when {
        pageOffset > rearLayers + 0.5f -> 0f
        pageOffset > rearLayers -> (1f - (pageOffset - rearLayers) * 2f).coerceIn(0f, 1f)
        else -> 1f
    }

    return HorizontalArcCardPose(
        offsetXDp = x,
        offsetYDp = 0f,
        scale = scale,
        alpha = alpha,
        zIndex = 30f - clampedDepth * 5f,
        dimAlpha = dim,
        rotationYDeg = 0f,
        rotationZDeg = 0f
    )
}
