package com.example.overlay.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.MusicVisualizerStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated iOS 27 Music Visualizer supporting 4 visual styles + OFF.
 * Halts all frame animations cleanly whenever paused, hidden, or screen is off.
 */
@Composable
fun LiveEqualizerBars(
    isPlaying: Boolean,
    shouldAnimate: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    style: MusicVisualizerStyle = MusicVisualizerStyle.IOS27_FLUID_WAVE,
    barCount: Int = 6
) {
    if (style == MusicVisualizerStyle.OFF) return

    val active = isPlaying && shouldAnimate
    val phase = if (active) {
        val transition = rememberInfiniteTransition(label = "island_visualizer")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "visualizer_phase"
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier.graphicsLayer()) {
        when (style) {
            MusicVisualizerStyle.IOS27_FLUID_WAVE -> {
                val count = barCount.coerceAtLeast(6)
                val gap = size.width * 0.085f
                val barWidth = (size.width - gap * (count - 1)) / count
                val minH = size.height * 0.18f
                val maxH = size.height * 0.96f
                val centerIndex = (count - 1) / 2f

                for (i in 0 until count) {
                    val envelope = 1f - (abs(i - centerIndex) / (centerIndex + 0.9f)) * 0.42f
                    val factor = if (active) {
                        val primary = sin(phase * 1.4f + i * 0.92f) * 0.5f + 0.5f
                        val harmonic = cos(phase * 2.3f - i * 1.15f) * 0.5f + 0.5f
                        ((primary * 0.62f + harmonic * 0.38f) * envelope).coerceIn(0.16f, 1f)
                    } else {
                        (0.24f * envelope + (i % 2) * 0.08f).coerceIn(0.16f, 0.42f)
                    }
                    val barH = minH + (maxH - minH) * factor
                    val x = i * (barWidth + gap)
                    val y = (size.height - barH) / 2f
                    val barBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f),
                            color,
                            color.copy(alpha = 0.68f)
                        ),
                        startY = y,
                        endY = y + barH
                    )
                    drawRoundRect(
                        brush = barBrush,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            MusicVisualizerStyle.SPECTRUM_BARS -> {
                val count = barCount.coerceAtLeast(5)
                val gap = size.width * 0.10f
                val barWidth = (size.width - gap * (count - 1)) / count
                val minH = size.height * 0.18f
                val maxH = size.height * 0.94f

                for (i in 0 until count) {
                    val factor = if (active) {
                        val wave = sin(phase * 1.6f + i * 1.25f) * 0.5f + 0.5f
                        val secondary = sin(phase * 2.1f - i * 0.7f) * 0.25f + 0.25f
                        (wave * 0.65f + secondary * 0.35f).coerceIn(0.14f, 1f)
                    } else {
                        0.26f + (i % 2) * 0.12f
                    }
                    val barH = minH + (maxH - minH) * factor
                    val x = i * (barWidth + gap)
                    val y = size.height - barH
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            MusicVisualizerStyle.MONOCHROME_PULSE -> {
                val count = 5
                val gap = size.width * 0.11f
                val barWidth = (size.width - gap * (count - 1)) / count
                val minH = size.height * 0.20f
                val maxH = size.height * 0.92f
                for (i in 0 until count) {
                    val factor = if (active) {
                        (sin(phase * 1.3f + i * 1.05f) * 0.5f + 0.5f).coerceIn(0.15f, 1f)
                    } else {
                        0.25f
                    }
                    val barH = minH + (maxH - minH) * factor
                    val x = i * (barWidth + gap)
                    val y = (size.height - barH) / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.55f + factor * 0.45f),
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            MusicVisualizerStyle.MINIMAL_DOTS -> {
                val count = 4
                val step = size.width / count
                val baseRadius = (size.height * 0.16f).coerceAtMost(step * 0.30f)
                for (i in 0 until count) {
                    val lift = if (active) {
                        sin(phase * 1.5f + i * 1.1f) * (size.height * 0.24f)
                    } else {
                        0f
                    }
                    val radiusScale = if (active) 0.85f + (sin(phase * 1.5f + i * 1.1f) * 0.22f) else 0.85f
                    drawCircle(
                        color = color,
                        radius = (baseRadius * radiusScale).coerceAtLeast(1.5f),
                        center = Offset(step * (i + 0.5f), size.height / 2f + lift)
                    )
                }
            }

            MusicVisualizerStyle.OFF -> Unit
        }
    }
}

/**
 * Circular sweep progress ring for timers, charging, and downloads.
 */
@Composable
fun ProgressRingIndicator(
    progress: Float,
    color: Color,
    trackColor: Color = Color.White.copy(alpha = 0.14f),
    strokeWidth: Dp = 2.5.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.graphicsLayer()) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

/**
 * Real-time microphone-reactive audio waveform visualizer driven directly by live MediaRecorder
 * amplitude samples, smoothly interpolated at 60/120 Hz and cleanly halted when paused or hidden.
 */
@Composable
fun RealTimeVoiceWaveform(
    levels: kotlinx.collections.immutable.ImmutableList<Float>,
    currentAmplitude: Float,
    isActive: Boolean,
    shouldAnimate: Boolean,
    color: Color,
    barCount: Int = 16,
    modifier: Modifier = Modifier
) {
    val live = isActive && shouldAnimate
    val smoothAmp by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (live) currentAmplitude.coerceIn(0.10f, 1.0f) else 0.14f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.72f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "voice_amp"
    )
    val microPhase = if (live) {
        val transition = rememberInfiniteTransition(label = "voice_wave_micro")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "voice_wave_phase"
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier.graphicsLayer()) {
        val count = barCount.coerceAtLeast(5)
        val gap = (size.width * 0.055f).coerceAtLeast(2.dp.toPx())
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val minH = size.height * 0.16f
        val maxH = size.height * 0.96f
        val centerIdx = (count - 1) / 2f

        for (i in 0 until count) {
            val sample = if (levels.isNotEmpty()) {
                val mappedIdx = ((i.toFloat() / (count - 1).coerceAtLeast(1)) * (levels.size - 1)).toInt()
                    .coerceIn(0, levels.lastIndex)
                levels[mappedIdx]
            } else {
                smoothAmp
            }
            val envelope = 1f - (abs(i - centerIdx) / (centerIdx + 1.2f)) * 0.28f
            val level = if (live) {
                // Subtle micro-ripple blended with real mic amplitude so quiet rooms stay alive without faking peaks
                val ripple = (sin(microPhase + i * 0.85f) * 0.08f)
                ((sample * 0.82f + smoothAmp * 0.18f + ripple) * envelope).coerceIn(0.12f, 1.0f)
            } else {
                (0.20f * envelope).coerceIn(0.14f, 0.28f)
            }

            val barH = minH + (maxH - minH) * level
            val x = i * (barWidth + gap)
            val y = (size.height - barH) / 2f
            val barAlpha = if (live) (0.55f + level * 0.45f).coerceIn(0.55f, 1f) else 0.42f

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (live) 0.92f else 0.35f),
                        color.copy(alpha = barAlpha),
                        color.copy(alpha = barAlpha * 0.72f)
                    ),
                    startY = y,
                    endY = y + barH
                ),
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Smooth pulsing live REC dot with expanding halo ring for active Screen & Voice Recording.
 * Stops animating immediately when paused, hidden, or screen is off.
 */
@Composable
fun LiveRecordingPulseIndicator(
    isActive: Boolean,
    shouldAnimate: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val live = isActive && shouldAnimate
    val pulse = if (live) {
        val transition = rememberInfiniteTransition(label = "rec_pulse")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rec_pulse_progress"
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier.graphicsLayer()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f
        val dotR = maxR * 0.46f

        if (live) {
            val haloR = dotR + (maxR - dotR) * pulse
            val haloAlpha = (1f - pulse) * 0.58f
            drawCircle(
                color = color.copy(alpha = haloAlpha),
                radius = haloR,
                center = center
            )
        }
        drawCircle(
            color = color.copy(alpha = if (isActive) 1f else 0.55f),
            radius = dotR,
            center = center
        )
    }
}

/**
 * Lottie pulse indicator for live calls and active sensors; stops animating when screen is off or hidden.
 */
@Composable
fun LivePulseBadge(
    shouldAnimate: Boolean,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.lottie_pulse))
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        isPlaying = shouldAnimate,
        modifier = modifier
    )
}

/**
 * Downsampled cached bitmap thumbnail (album art / app icon) with reactive cache observation
 * so delayed artwork & updated app icons always refresh immediately.
 */
@Composable
fun CachedBitmapThumb(
    cacheKey: String?,
    bitmapCache: BitmapCacheManager,
    contentDescription: String,
    fallbackIcon: ImageVector = Icons.Rounded.MusicNote,
    fallbackTint: Color = Color.White,
    cornerRadius: Dp = 8.dp,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val cacheRevision by bitmapCache.cacheRevision.collectAsState()
    val imageBitmap = remember(cacheKey, cacheRevision) {
        bitmapCache.getBitmap(cacheKey)?.asImageBitmap()
    }
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(fallbackTint.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = fallbackTint,
                modifier = Modifier.size(size * 0.58f)
            )
        }
    }
}

fun formatDurationMmSs(ms: Long): String {
    val safeSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = safeSec / 3600L
    val mins = (safeSec % 3600L) / 60L
    val secs = safeSec % 60L
    return if (hrs > 0L) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}
