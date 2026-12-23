package com.dreamledger.app.ui.components.debug

import android.view.Choreographer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import java.util.Locale

/**
 * Lightweight Choreographer-based real-time FPS and P95 frame-time HUD for on-device
 * 120Hz/144Hz verification. Off by default and toggleable in Settings -> 外观与性能.
 */
@Composable
fun FpsOverlayHud(
    maxRefreshRateHz: Int,
    modifier: Modifier = Modifier
) {
    var currentFps by remember { mutableIntStateOf(maxRefreshRateHz) }
    var p95FrameMs by remember { mutableDoubleStateOf(1000.0 / maxRefreshRateHz.coerceAtLeast(60)) }

    DisposableEffect(Unit) {
        val choreographer = Choreographer.getInstance()
        val windowSize = 60
        val frameDurationsNs = LongArray(windowSize)
        var sampleCount = 0
        var writeIndex = 0
        var lastFrameNs = 0L
        var lastPublishNs = 0L

        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (lastFrameNs != 0L) {
                    val delta = frameTimeNanos - lastFrameNs
                    if (delta in 1_000_000L..500_000_000L) {
                        frameDurationsNs[writeIndex] = delta
                        writeIndex = (writeIndex + 1) % windowSize
                        if (sampleCount < windowSize) sampleCount++
                    }
                    if (frameTimeNanos - lastPublishNs >= 250_000_000L && sampleCount >= 8) {
                        lastPublishNs = frameTimeNanos
                        var sumNs = 0L
                        val copy = LongArray(sampleCount)
                        for (i in 0 until sampleCount) {
                            val d = frameDurationsNs[i]
                            sumNs += d
                            copy[i] = d
                        }
                        copy.sort()
                        val avgNs = sumNs.toDouble() / sampleCount
                        val p95Index = ((sampleCount - 1) * 0.95).toInt().coerceIn(0, sampleCount - 1)
                        currentFps = (1_000_000_000.0 / avgNs).toInt().coerceIn(1, maxRefreshRateHz + 10)
                        p95FrameMs = copy[p95Index] / 1_000_000.0
                    }
                }
                lastFrameNs = frameTimeNanos
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(callback)
        onDispose {
            choreographer.removeFrameCallback(callback)
        }
    }

    val targetBudgetMs = 1000.0 / maxRefreshRateHz.coerceAtLeast(60)
    val indicatorColor = when {
        p95FrameMs <= targetBudgetMs * 1.15 -> Color(0xFF34D399)
        p95FrameMs <= targetBudgetMs * 1.6 -> Color(0xFFFBBF24)
        else -> Color(0xFFF87171)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xCC111827))
            .border(0.75.dp, Color(0x40FFFFFF), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(indicatorColor)
        )
        BasicText(
            text = String.format(
                Locale.US,
                "%d/%dHz · P95 %.1fms",
                currentFps,
                maxRefreshRateHz,
                p95FrameMs
            ),
            style = TextStyle(
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            )
        )
    }
}
