package com.dreamledger.app.ui.components.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * Resolves the effective Liquid Glass rendering tier from the user setting and OS capabilities:
 * - API 33+ (Android 13+): Full AGSL RuntimeShader refraction + blur + specular highlight
 * - API 31-32 (Android 12): RenderEffect Gaussian blur + translucent surface
 * - API 26-30 (Android 8-11): High-craft frosted translucent surface with top-lit hairline border
 */
fun resolveEffectiveGlassTier(requestedMode: GlassMode): GlassMode {
    val sdk = Build.VERSION.SDK_INT
    return when (requestedMode) {
        GlassMode.FULL_LIQUID -> when {
            sdk >= Build.VERSION_CODES.TIRAMISU -> GlassMode.FULL_LIQUID
            sdk >= Build.VERSION_CODES.S -> GlassMode.LIGHT_BLUR
            else -> GlassMode.SOLID
        }
        GlassMode.LIGHT_BLUR -> if (sdk >= Build.VERSION_CODES.S) GlassMode.LIGHT_BLUR else GlassMode.SOLID
        GlassMode.SOLID -> GlassMode.SOLID
    }
}

fun describeDeviceGlassCapability(): String = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · 支持完整 AGSL 透镜折射"
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · 支持 RenderEffect 模糊毛玻璃"
    else ->
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · 自动降级高光半透明磨砂"
}

/**
 * Isolated background-only Liquid Glass layer.
 * IMPORTANT: Always place foreground icons/text as sibling composables on top of this box,
 * never inside drawBackdrop, so text remains razor-sharp and shader caches stay hot at 120/144Hz.
 */
@Composable
fun LiquidGlassBackdropLayer(
    backdrop: Backdrop,
    shape: Shape,
    glassMode: GlassMode,
    modifier: Modifier = Modifier,
    surfaceTint: Color = LocalDreamColors.current.glassSurfaceLightTint,
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 32.dp
) {
    val dreamColors = LocalDreamColors.current
    val effectiveTier = resolveEffectiveGlassTier(glassMode)

    when (effectiveTier) {
        GlassMode.FULL_LIQUID -> {
            Box(
                modifier = modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(blurRadius.toPx())
                        lens(
                            refractionHeight = refractionHeight.toPx(),
                            refractionAmount = refractionAmount.toPx(),
                            depthEffect = true,
                            chromaticAberration = false
                        )
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow.Default },
                    onDrawSurface = {
                        drawRect(surfaceTint)
                    }
                )
            )
        }

        GlassMode.LIGHT_BLUR -> {
            Box(
                modifier = modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        blur((blurRadius * 1.4f).toPx())
                    },
                    highlight = { Highlight.Ambient },
                    shadow = { Shadow.Default },
                    onDrawSurface = {
                        drawRect(surfaceTint.copy(alpha = (surfaceTint.alpha + 0.14f).coerceAtMost(0.92f)))
                    }
                )
            )
        }

        GlassMode.SOLID -> {
            val solidColor = if (dreamColors.isDark) {
                Color(0xEB1C1C1E)
            } else {
                Color(0xF0FFFFFF)
            }
            Box(
                modifier = modifier
                    .shadow(elevation = 10.dp, shape = shape, clip = false)
                    .clip(shape)
                    .background(solidColor)
                    .border(
                        width = 0.8.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                dreamColors.glassBorderTop,
                                dreamColors.glassBorderBottom
                            )
                        ),
                        shape = shape
                    )
            )
        }
    }
}
