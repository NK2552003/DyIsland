package com.example.core.cutout

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.DisplayCutout
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowManager
import com.example.domain.model.CutoutGeometry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Auto-detects front camera cutout geometry, floating punch-hole vs. top-attached waterdrop/bar notch,
 * live display density, rotation, and foldable unfolded metrics across all display sizes.
 */
@Singleton
class CutoutDetector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun detect(windowInsets: WindowInsets? = null): CutoutGeometry {
        val windowManager = context.getSystemService(WindowManager::class.java)
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val rotation = defaultDisplay?.rotation ?: Surface.ROTATION_0
        val isLandscape = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270

        val screenWidthPx: Int
        val screenHeightPx: Int
        val cutout: DisplayCutout?

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            val metrics = windowManager.currentWindowMetrics
            screenWidthPx = metrics.bounds.width().coerceAtLeast(1)
            screenHeightPx = metrics.bounds.height().coerceAtLeast(1)
            cutout = windowInsets?.displayCutout ?: metrics.windowInsets.displayCutout
        } else {
            val dm = context.resources.displayMetrics
            screenWidthPx = dm.widthPixels.coerceAtLeast(1)
            screenHeightPx = dm.heightPixels.coerceAtLeast(1)
            cutout = windowInsets?.displayCutout ?: defaultDisplay?.cutout
        }

        val minSide = minOf(screenWidthPx, screenHeightPx)
        val maxSide = maxOf(screenWidthPx, screenHeightPx)
        val aspectRatio = maxSide.toFloat() / minSide.toFloat()
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val smallestWidthDp = minSide / density
        val isFoldableUnfolded = smallestWidthDp >= 580f && aspectRatio < 1.45f

        val topRect = cutout?.boundingRectTop?.takeIf { !it.isEmpty }
            ?: cutout?.boundingRects?.firstOrNull { !it.isEmpty && it.top < screenHeightPx / 4 }

        if (topRect == null) {
            // No hardware punch-hole detected: default gracefully to Attached Top Notch
            return CutoutGeometry(
                hasCutout = false,
                isAttachedTopNotch = true,
                centerOffsetXPx = 0,
                topPx = 0,
                widthPx = (112 * density).toInt(),
                heightPx = (34 * density).toInt(),
                safeInsetTopPx = cutout?.safeInsetTop ?: 0,
                screenWidthPx = screenWidthPx,
                screenHeightPx = screenHeightPx,
                density = density,
                rotation = rotation,
                isLandscape = isLandscape,
                isFoldableUnfolded = isFoldableUnfolded,
                detectedPositionLabel = if (isFoldableUnfolded) "Auto: Attached (Unfolded)" else "Auto: Attached Top Notch"
            )
        }

        val screenCenterX = screenWidthPx / 2
        val cutoutCenterX = topRect.centerX()
        val offsetFromCenter = cutoutCenterX - screenCenterX
        val thresholdPx = (screenWidthPx * 0.10f).toInt()

        // Distinguish floating punch-hole from bezel-attached waterdrop/bar notch:
        // Android's DisplayCutout.boundingRectTop often reports top == 0 even for punch-holes on some OEMs,
        // while wide notches (> 54dp) or shallow/teardrop cutouts hugging top edge are attached.
        val wideNotchThresholdPx = (54 * density).toInt()
        val floatingGapThresholdPx = (3 * density).toInt()
        val isDetachedPunchHole = topRect.top > floatingGapThresholdPx && topRect.width() <= wideNotchThresholdPx
        val isAttached = !isDetachedPunchHole

        val label = when {
            isAttached && abs(offsetFromCenter) <= thresholdPx -> "Auto: Attached Top Notch"
            isAttached && offsetFromCenter < 0 -> "Auto: Attached Left Notch"
            isAttached -> "Auto: Attached Right Notch"
            abs(offsetFromCenter) <= thresholdPx -> "Auto: Center Punch-Hole"
            offsetFromCenter < 0 -> "Auto: Top-Left Punch-Hole"
            else -> "Auto: Top-Right Punch-Hole"
        }

        val resolvedTopPx = if (isAttached) {
            0
        } else {
            topRect.top.coerceAtLeast((4 * density).toInt())
        }

        return CutoutGeometry(
            hasCutout = true,
            isAttachedTopNotch = isAttached,
            centerOffsetXPx = if (isAttached && abs(offsetFromCenter) <= thresholdPx) 0 else offsetFromCenter,
            topPx = resolvedTopPx,
            widthPx = topRect.width(),
            heightPx = topRect.height(),
            safeInsetTopPx = cutout?.safeInsetTop ?: topRect.bottom,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            density = density,
            rotation = rotation,
            isLandscape = isLandscape,
            isFoldableUnfolded = isFoldableUnfolded,
            detectedPositionLabel = label
        )
    }
}
