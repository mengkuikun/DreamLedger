package com.dreamledger.app.ui.components.onboarding

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.abs

enum class OnboardingTarget {
    LEDGER_PERIOD_BAR,
    DOCK_TABS,
    DOCK_QUICK_ADD,
    ASSETS_WALLET_DECK,
    SETTINGS_DATA_CARD
}

/**
 * Zero-overhead anchor coordinate registry for the spotlight onboarding overlay.
 * Writes to a plain map unconditionally, and only notifies Compose observers while
 * [isCapturing] is true so steady-state 120/144Hz scrolling incurs zero recompositions.
 */
@Stable
class OnboardingAnchorRegistry {
    private val anchors = LinkedHashMap<OnboardingTarget, Rect>()
    var isCapturing: Boolean = false
    var revision by mutableIntStateOf(0)
        private set

    fun update(target: OnboardingTarget, rect: Rect) {
        if (rect.width <= 1f || rect.height <= 1f) return
        val prev = anchors[target]
        val changed = prev == null ||
            abs(prev.left - rect.left) > 1f ||
            abs(prev.top - rect.top) > 1f ||
            abs(prev.right - rect.right) > 1f ||
            abs(prev.bottom - rect.bottom) > 1f
        if (changed) {
            anchors[target] = rect
            if (isCapturing) {
                revision++
            }
        }
    }

    fun remove(target: OnboardingTarget) {
        if (anchors.remove(target) != null && isCapturing) {
            revision++
        }
    }

    fun get(target: OnboardingTarget): Rect? {
        // Touch revision so active SpotlightOverlay recalculates when bounds settle
        @Suppress("UNUSED_EXPRESSION")
        revision
        return anchors[target]
    }
}

val LocalOnboardingRegistry = compositionLocalOf<OnboardingAnchorRegistry?> { null }

fun Modifier.onboardingTarget(
    target: OnboardingTarget,
    registry: OnboardingAnchorRegistry?
): Modifier {
    if (registry == null) return this
    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            registry.update(target, coords.boundsInRoot())
        }
    }
}
