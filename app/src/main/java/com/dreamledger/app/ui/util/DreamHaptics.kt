package com.dreamledger.app.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/**
 * Raw platform `HapticFeedback` preserved at the root shell so independent haptic channels
 * (such as list scroll-end boundary haptics) continue working even when dock/control haptics
 * are switched off via `LocalHapticFeedback`.
 */
val LocalSystemHapticFeedback = compositionLocalOf<HapticFeedback> { NoOpHapticFeedback }

/**
 * Independent preference controlling KernelSU/Miuix-style top/bottom list scroll-end haptics.
 */
val LocalScrollEndHapticsEnabled = compositionLocalOf { true }

private enum class EdgeHapticState {
    IDLE,
    TOP_HIT,
    BOTTOM_HIT
}

/**
 * KernelSU / Miuix-calibrated top & bottom boundary scroll-end haptic modifier.
 * Uses the same velocity & rearm state machine as Miuix's `ScrollEndHapticNode`
 * (`abs(consumed.y) >= 25f`, `available.y > 1f / < -1f`, rearm on >1px away scroll)
 * while reading [LocalScrollEndHapticsEnabled] and [LocalSystemHapticFeedback] so it is
 * 100% independent from the dock/control haptics toggle.
 */
@Composable
fun Modifier.dreamScrollEndHaptic(
    hapticFeedbackType: HapticFeedbackType = HapticFeedbackType.TextHandleMove
): Modifier {
    val enabled by rememberUpdatedState(LocalScrollEndHapticsEnabled.current)
    val systemHaptic = LocalSystemHapticFeedback.current
    val fallbackHaptic = LocalHapticFeedback.current
    val activeHaptic by rememberUpdatedState(
        if (systemHaptic !== NoOpHapticFeedback) systemHaptic else fallbackHaptic
    )
    val feedbackType by rememberUpdatedState(hapticFeedbackType)

    val connection = remember {
        object : NestedScrollConnection {
            private var state = EdgeHapticState.IDLE

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (state == EdgeHapticState.TOP_HIT && available.y < -1f) {
                    state = EdgeHapticState.IDLE
                } else if (state == EdgeHapticState.BOTTOM_HIT && available.y > 1f) {
                    state = EdgeHapticState.IDLE
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!enabled) return Velocity.Zero
                if (available.y > 1f && abs(consumed.y) >= 25f) {
                    if (state != EdgeHapticState.TOP_HIT) {
                        activeHaptic.performHapticFeedback(feedbackType)
                        state = EdgeHapticState.TOP_HIT
                    }
                } else if (available.y < -1f && abs(consumed.y) >= 25f) {
                    if (state != EdgeHapticState.BOTTOM_HIT) {
                        activeHaptic.performHapticFeedback(feedbackType)
                        state = EdgeHapticState.BOTTOM_HIT
                    }
                }
                return Velocity.Zero
            }
        }
    }

    return this.nestedScroll(connection)
}
