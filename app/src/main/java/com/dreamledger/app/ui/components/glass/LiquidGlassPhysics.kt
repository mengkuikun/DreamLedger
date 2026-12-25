package com.dreamledger.app.ui.components.glass

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Inertial jelly drag & spring physics adapted from Kyant0/AndroidLiquidGlass
 * (Apache-2.0) and KernelSU's FloatingBottomBar.
 *
 * Key properties for 120Hz/144Hz tactile feel:
 * - Separate finger-tracking spring (`dragValueSpec`) and under-damped landing spring
 *   (`settleValueSpec`, `dampingRatio = 0.68f`) carrying real `initialVelocity` for
 *   forward inertial overshoot.
 * - Independent under-damped `stretchAnimation` (`dampingRatio = 0.42f`) driven by
 *   unsigned speed `abs(velocity)`: stretches horizontally during travel in EITHER
 *   direction, then overshoots negative on arrival for a true braking jelly squash-rebound.
 * - Whole-bar drag hotzone guarded by `viewConfiguration.touchSlop` so short taps still
 *   route cleanly to tab click handlers while swiping from anywhere on the bar immediately
 *   picks up and flings the droplet.
 */
internal class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float,
    val pressedScale: Float,
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    val onDragStopped: DampedDragAnimation.(releaseVelocity: Float) -> Unit,
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset, uptimeMillis: Long) -> Unit,
) {
    // Crisp finger tracking while dragging
    private val dragValueSpec = spring(0.85f, 900f, visibilityThreshold)
    // Under-damped inertial landing spring for genuine forward overshoot + smooth settle
    private val settleValueSpec = spring(0.68f, 440f, visibilityThreshold)
    // Under-damped jelly stretch spring: positive while moving, overshoots negative on brake!
    private val stretchAnimationSpec = spring(0.42f, 260f, 0.002f)
    private val pressProgressAnimationSpec = spring(1f, 950f, 0.001f)
    private val scaleXAnimationSpec = spring(0.58f, 240f, 0.001f)
    private val scaleYAnimationSpec = spring(0.68f, 240f, 0.001f)

    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val stretchAnimation = Animatable(0f, 0.002f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)

    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()
    @Volatile
    private var lastSignedVelocity: Float = 0f
    @Volatile
    private var currentDragValue: Float = initialValue

    val value: Float get() = valueAnimation.value
    val targetValue: Float get() = valueAnimation.targetValue
    /** Synchronous drag target updated immediately on every pointer move (no 120/144Hz intra-frame drop). */
    val dragValue: Float get() = currentDragValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    /** Signed jelly deformation: >0 stretches horizontally while moving, <0 compresses on brake rebound. */
    val stretch: Float get() = stretchAnimation.value
    /** Latest signed velocity in tab-units/sec (used for directional dock inertia). */
    val signedVelocity: Float get() = lastSignedVelocity

    /**
     * Whole-bar horizontal drag modifier guarded by `touchSlop` so tapping any tab still
     * triggers `clickable`, while swiping from anywhere on the dock immediately picks up the droplet.
     */
    val wholeBarDragModifier: Modifier = Modifier.pointerInput(this) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val pointer = down.id
            var totalDx = 0f
            var dragging = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.fastFirstOrNull { it.id == pointer } ?: break
                if (change.changedToUpIgnoreConsumed()) {
                    if (dragging) {
                        change.consume()
                        val releaseVel = velocityTracker.calculateVelocity().x.fastCoerceIn(-14f, 14f)
                        lastSignedVelocity = releaseVel
                        onDragStopped(releaseVel)
                    }
                    break
                }
                val delta = change.positionChange()
                if (delta == Offset.Zero) continue

                if (!dragging) {
                    totalDx += delta.x
                    if (abs(totalDx) >= touchSlop) {
                        dragging = true
                        currentDragValue = valueAnimation.value
                        velocityTracker.resetTracking()
                        onDragStarted(down.position)
                        press()
                        onDrag(size, Offset(totalDx, delta.y), change.uptimeMillis)
                        change.consume()
                    }
                } else {
                    onDrag(size, delta, change.uptimeMillis)
                    change.consume()
                }
            }
        }
    }

    fun syncDragAnchor(anchorValue: Float) {
        currentDragValue = anchorValue.coerceIn(valueRange)
    }

    fun press() {
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun updateDragValue(newValue: Float, uptimeMillis: Long) {
        val clamped = newValue.coerceIn(valueRange)
        currentDragValue = clamped
        velocityTracker.addPosition(uptimeMillis, Offset(clamped, 0f))
        val vel = velocityTracker.calculateVelocity().x.fastCoerceIn(-16f, 16f)
        lastSignedVelocity = vel
        driveStretchFromSpeed(abs(vel))
        animationScope.launch {
            valueAnimation.animateTo(clamped, dragValueSpec)
        }
    }

    fun animateToValue(newValue: Float, initialVelocity: Float = 0f) {
        val clamped = newValue.coerceIn(valueRange)
        currentDragValue = clamped
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val clampedVel = initialVelocity.fastCoerceIn(-12f, 12f)
                val travelJob = launch {
                    valueAnimation.animateTo(
                        targetValue = clamped,
                        animationSpec = settleValueSpec,
                        initialVelocity = clampedVel
                    ) {
                        val analyticalVel = this.velocity
                        lastSignedVelocity = analyticalVel
                        driveStretchFromSpeed(abs(analyticalVel))
                    }
                }
                // Wait until droplet arrives near target, then trigger braking jelly bounce + release
                if (abs(valueAnimation.value - clamped) > 0.08f) {
                    snapshotFlow { valueAnimation.value }
                        .filter { abs(it - clamped) < 0.14f }
                        .first()
                }
                launch { stretchAnimation.animateTo(0f, stretchAnimationSpec) }
                delay(60L)
                launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
                launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
                travelJob.join()
                lastSignedVelocity = 0f
            }
        }
    }

    private fun driveStretchFromSpeed(absSpeedTabsPerSec: Float) {
        // Unsigned speed ensures 100% left/right symmetry; under-damped spring creates braking squash (<0)
        val targetStretch = tanh(absSpeedTabsPerSec * 0.16f) * 0.24f
        animationScope.launch {
            stretchAnimation.animateTo(targetStretch, stretchAnimationSpec)
        }
    }
}

/**
 * Interactive radial touch-glow highlight adapted from Kyant0/AndroidLiquidGlass.
 * Uses AGSL RuntimeShader on Android 13+ and degrades gracefully on older APIs.
 * IMPORTANT: Never consumes pointer events so clickable / combinedClickable (long-press)
 * continue to receive clicks and long-presses cleanly.
 */
internal class InteractiveHighlight(
    val animationScope: CoroutineScope,
    val position: (size: Size, offset: Offset) -> Offset = { _, offset -> offset },
    val intensity: () -> Float = { 1f },
    val radiusMultiplier: () -> Float = { 1.5f }
) {
    private val pressProgressAnimationSpec = spring(0.5f, 300f, 0.001f)
    private val positionAnimationSpec = spring(0.5f, 300f, Offset.VisibilityThreshold)

    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val positionAnimation = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero
    val pressProgress: Float get() = pressProgressAnimation.value
    val offset: Offset get() = positionAnimation.value - startPosition

    private val shader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RuntimeShader(
            """
uniform float2 size;
layout(color) uniform half4 color;
uniform float radius;
uniform float2 position;

half4 main(float2 coord) {
    float dist = distance(coord, position);
    float intensity = smoothstep(radius, radius * 0.5, dist);
    return color * intensity;
}"""
        )
    } else {
        null
    }

    val modifier: Modifier = Modifier.drawWithContent {
        val progress = pressProgressAnimation.value
        val strength = intensity().coerceIn(0f, 1.5f)
        if (progress > 0f && strength > 0f) {
            if (shader != null) {
                drawRect(
                    Color.White.copy(alpha = (0.08f * progress * strength).coerceIn(0f, 1f)),
                    blendMode = BlendMode.Plus
                )
                shader.apply {
                    val pos = position(size, positionAnimation.value)
                    setFloatUniform("size", size.width, size.height)
                    setColorUniform(
                        "color",
                        Color.White.copy(alpha = (0.16f * progress * strength).coerceIn(0f, 1f))
                    )
                    setFloatUniform("radius", size.minDimension * radiusMultiplier())
                    setFloatUniform(
                        "position",
                        pos.x.fastCoerceIn(0f, size.width),
                        pos.y.fastCoerceIn(0f, size.height)
                    )
                }
                drawRect(
                    ShaderBrush(shader.asComposeShader()),
                    blendMode = BlendMode.Plus
                )
            } else {
                drawRect(
                    Color.White.copy(alpha = (0.18f * progress * strength).coerceIn(0f, 1f)),
                    blendMode = BlendMode.Plus
                )
            }
        }
        drawContent()
    }

    val gestureModifier: Modifier = Modifier.pointerInput(animationScope) {
        inspectDragGestures(
            onDragStart = { down ->
                startPosition = down.position
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
                    launch { positionAnimation.snapTo(startPosition) }
                }
            },
            onDragEnd = {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                    launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                }
            },
            onDragCancel = {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                    launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                }
            }
        ) { change, _ ->
            animationScope.launch { positionAnimation.snapTo(change.position) }
        }
    }
}

internal suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val initialDown = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val down = awaitFirstDown(requireUnconsumed = false)
        val drag = initialDown

        onDragStart(down)
        onDrag(drag, Offset.Zero)
        val upEvent = drag(
            pointerId = drag.id,
            onDrag = { onDrag(it, it.positionChange()) }
        )
        if (upEvent == null) {
            onDragCancel()
        } else {
            onDragEnd(upEvent)
        }
    }
}

private suspend inline fun AwaitPointerEventScope.drag(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit
): PointerInputChange? {
    val isPointerUp = currentEvent.changes.fastFirstOrNull { it.id == pointerId }?.pressed != true
    if (isPointerUp) return null
    var pointer = pointerId
    while (true) {
        val change = awaitDragOrUp(pointer) ?: return null
        if (change.changedToUpIgnoreConsumed()) return change
        onDrag(change)
        pointer = change.id
    }
}

private suspend inline fun AwaitPointerEventScope.awaitDragOrUp(
    pointerId: PointerId
): PointerInputChange? {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val dragEvent = event.changes.fastFirstOrNull { it.id == pointer } ?: return null
        if (dragEvent.changedToUpIgnoreConsumed()) {
            val otherDown = event.changes.fastFirstOrNull { it.pressed }
            if (otherDown == null) return dragEvent
            pointer = otherDown.id
        } else if (dragEvent.previousPosition != dragEvent.position) {
            return dragEvent
        }
    }
}
