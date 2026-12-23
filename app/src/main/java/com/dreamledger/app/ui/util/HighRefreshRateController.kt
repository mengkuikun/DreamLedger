package com.dreamledger.app.ui.util

import android.app.Activity
import android.os.Build
import android.view.Display
import kotlin.math.roundToInt

/**
 * Unlocks the display's highest supported refresh rate (90Hz / 120Hz / 144Hz+) for smooth
 * Liquid Glass scrolling and spring dock animations, overcoming OEM 60Hz defaults on devices
 * such as HyperOS / MIUI, ColorOS, and OneUI.
 */
object HighRefreshRateController {

    fun queryMaxRefreshRateHz(activity: Activity): Int {
        val display = getActiveDisplay(activity) ?: return 60
        val currentMode = display.mode
        val maxRate = display.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxOfOrNull { it.refreshRate }
            ?: display.refreshRate
        return maxRate.roundToInt().coerceAtLeast(60)
    }

    fun applyPreferredRefreshRate(activity: Activity, enableHighRefreshRate: Boolean) {
        val display = getActiveDisplay(activity) ?: return
        val window = activity.window ?: return
        val params = window.attributes

        if (!enableHighRefreshRate) {
            if (params.preferredDisplayModeId != 0 || params.preferredRefreshRate != 0f) {
                params.preferredDisplayModeId = 0
                params.preferredRefreshRate = 0f
                window.attributes = params
            }
            return
        }

        val currentMode = display.mode
        val bestMode = display.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }

        if (bestMode != null) {
            val needsUpdate = params.preferredDisplayModeId != bestMode.modeId ||
                params.preferredRefreshRate != bestMode.refreshRate
            if (needsUpdate) {
                params.preferredDisplayModeId = bestMode.modeId
                params.preferredRefreshRate = bestMode.refreshRate
                window.attributes = params
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getActiveDisplay(activity: Activity): Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager?.defaultDisplay
        }
    }
}
