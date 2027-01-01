package com.example.overlay.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.example.core.haptics.IslandHaptics
import com.example.domain.model.GestureType
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Velocity-based, interruptible spring gesture modifier supporting all 7 remappable gestures:
 * Tap, Double Tap, Long Press, Swipe Left/Right/Up/Down, with rubber-band physics and haptics.
 */
fun Modifier.islandGestureInput(
    enabled: Boolean,
    haptics: IslandHaptics,
    hapticsEnabled: Boolean,
    animationSpeed: Float,
    onGesture: (GestureType) -> Unit
): Modifier = composed {
    if (!enabled) return@composed this

    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val pressScale = remember { Animatable(1f) }
    val stiffness = (Spring.StiffnessMediumLow * animationSpeed.coerceIn(0.5f, 1.8f))

    this
        .graphicsLayer {
            translationX = dragOffset.value.x
            translationY = dragOffset.value.y
            scaleX = pressScale.value
            scaleY = pressScale.value
        }
        .pointerInput(hapticsEnabled, animationSpeed) {
            detectTapGestures(
                onPress = {
                    scope.launch {
                        pressScale.animateTo(
                            targetValue = 0.965f,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = stiffness)
                        )
                    }
                    tryAwaitRelease()
                    scope.launch {
                        pressScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = stiffness)
                        )
                    }
                },
                onTap = {
                    haptics.click(hapticsEnabled)
                    onGesture(GestureType.TAP)
                },
                onDoubleTap = {
                    haptics.tick(hapticsEnabled)
                    onGesture(GestureType.DOUBLE_TAP)
                },
                onLongPress = {
                    haptics.heavyClick(hapticsEnabled)
                    onGesture(GestureType.LONG_PRESS)
                }
            )
        }
        .pointerInput(hapticsEnabled, animationSpeed) {
            val velocityTracker = VelocityTracker()
            var totalDrag = Offset.Zero

            detectDragGestures(
                onDragStart = {
                    velocityTracker.resetTracking()
                    totalDrag = Offset.Zero
                    scope.launch { dragOffset.stop() }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    totalDrag += dragAmount
                    // Rubber-band damping so pill stretches smoothly without flying off-screen
                    val damped = Offset(
                        x = (totalDrag.x * 0.32f).coerceIn(-46f, 46f),
                        y = (totalDrag.y * 0.32f).coerceIn(-34f, 42f)
                    )
                    scope.launch { dragOffset.snapTo(damped) }
                },
                onDragCancel = {
                    scope.launch {
                        dragOffset.animateTo(
                            targetValue = Offset.Zero,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = stiffness)
                        )
                    }
                },
                onDragEnd = {
                    val velocity = velocityTracker.calculateVelocity()
                    val distThreshold = 38f
                    val velThreshold = 360f

                    val triggeredGesture = when {
                        abs(totalDrag.x) >= abs(totalDrag.y) -> {
                            when {
                                totalDrag.x < -distThreshold || velocity.x < -velThreshold -> GestureType.SWIPE_LEFT
                                totalDrag.x > distThreshold || velocity.x > velThreshold -> GestureType.SWIPE_RIGHT
                                else -> null
                            }
                        }
                        else -> {
                            when {
                                totalDrag.y < -distThreshold || velocity.y < -velThreshold -> GestureType.SWIPE_UP
                                totalDrag.y > distThreshold || velocity.y > velThreshold -> GestureType.SWIPE_DOWN
                                else -> null
                            }
                        }
                    }

                    if (triggeredGesture != null) {
                        haptics.tick(hapticsEnabled)
                        onGesture(triggeredGesture)
                    }

                    scope.launch {
                        dragOffset.animateTo(
                            targetValue = Offset.Zero,
                            animationSpec = spring(
                                dampingRatio = 0.62f,
                                stiffness = stiffness
                            )
                        )
                    }
                }
            )
        }
}
