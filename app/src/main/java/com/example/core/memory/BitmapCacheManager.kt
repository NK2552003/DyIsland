package com.example.core.memory

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.palette.graphics.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Bounded LruCache for downsampled album art and adaptive app icons (<80 MB PSS idle target).
 * Exposes a reactive [cacheRevision] flow so Compose thumbnails update immediately whenever
 * asynchronous artwork or updated app icons finish caching.
 */
@Singleton
class BitmapCacheManager @Inject constructor() {

    private val bitmapCache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val accentColorCache = object : LruCache<String, Int>(64) {}

    private val _cacheRevision = MutableStateFlow(0L)
    val cacheRevision: StateFlow<Long> = _cacheRevision.asStateFlow()

    fun getBitmap(key: String?): Bitmap? {
        if (key.isNullOrBlank()) return null
        return bitmapCache.get(key)
    }

    fun putDownsampledBitmap(
        key: String,
        source: Bitmap,
        targetSizePx: Int = DEFAULT_ART_SIZE_PX
    ): Bitmap {
        val scaled = downsampleBitmap(source, targetSizePx)
        bitmapCache.put(key, scaled)
        accentColorCache.remove(key)
        _cacheRevision.value = _cacheRevision.value + 1L
        return scaled
    }

    fun putDrawable(
        key: String,
        drawable: Drawable,
        targetSizePx: Int = DEFAULT_ICON_SIZE_PX,
        forceRefresh: Boolean = false
    ): Bitmap {
        if (!forceRefresh) {
            bitmapCache.get(key)?.let { return it }
        }
        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            downsampleBitmap(drawable.bitmap, targetSizePx, preserveAlpha = true)
        } else {
            val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetSizePx
            val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetSizePx
            val scale = targetSizePx.toFloat() / max(w, h).toFloat()
            val outW = (w * scale).roundToInt().coerceIn(24, targetSizePx)
            val outH = (h * scale).roundToInt().coerceIn(24, targetSizePx)
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { bmp ->
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
            }
        }
        bitmapCache.put(key, bitmap)
        _cacheRevision.value = _cacheRevision.value + 1L
        return bitmap
    }

    fun evictKey(key: String) {
        bitmapCache.remove(key)
        accentColorCache.remove(key)
        _cacheRevision.value = _cacheRevision.value + 1L
    }

    fun evictPackage(packageName: String) {
        evictKey("app_icon_$packageName")
        evictKey("notif_icon_$packageName")
    }

    fun extractAccentColor(key: String, bitmap: Bitmap, fallbackArgb: Int): Int {
        accentColorCache.get(key)?.let { return it }
        return try {
            val palette = Palette.from(bitmap).maximumColorCount(12).generate()
            val color = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getLightMutedColor(
                        palette.getDominantColor(fallbackArgb)
                    )
                )
            )
            accentColorCache.put(key, color)
            color
        } catch (t: Throwable) {
            Timber.w(t, "Palette extraction failed for key=%s", key)
            fallbackArgb
        }
    }

    fun downsampleBitmap(
        source: Bitmap,
        maxDimensionPx: Int,
        preserveAlpha: Boolean = source.hasAlpha()
    ): Bitmap {
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val targetConfig = if (preserveAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        if (width <= maxDimensionPx && height <= maxDimensionPx) {
            return runCatching { source.copy(targetConfig, false) }.getOrNull() ?: source
        }
        val ratio = maxDimensionPx.toFloat() / max(width, height).toFloat()
        val targetW = (width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        return if (!preserveAlpha && scaled.config != Bitmap.Config.RGB_565) {
            runCatching { scaled.copy(Bitmap.Config.RGB_565, false) }.getOrNull() ?: scaled
        } else {
            scaled
        }
    }

    fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
                Timber.d("onTrimMemory(%d): evicting all cached bitmaps", level)
                bitmapCache.evictAll()
                accentColorCache.evictAll()
                _cacheRevision.value = _cacheRevision.value + 1L
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                Timber.d("onTrimMemory(%d): trimming bitmap cache to half", level)
                bitmapCache.trimToSize(MAX_CACHE_BYTES / 2)
                _cacheRevision.value = _cacheRevision.value + 1L
            }
        }
    }

    fun cacheSizeKb(): Int = bitmapCache.size() / 1024

    companion object {
        private const val MAX_CACHE_BYTES = 4 * 1024 * 1024 // 4 MB
        const val DEFAULT_ART_SIZE_PX = 256
        const val DEFAULT_ICON_SIZE_PX = 96
    }
}
