package com.galaxyvision.os.performance

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import com.galaxyvision.os.data.Prefs

/** Central place for low-memory decisions. */
object Perf {
    /** Camera analysis frame size for the given setting; low-memory mode caps at 320x240. */
    fun analysisSize(prefs: Prefs): Pair<Int, Int> {
        val idx = if (prefs.lowMemory) 0 else prefs.cameraRes
        return when (idx) { 0 -> 320 to 240; 1 -> 480 to 360; else -> 640 to 480 }
    }
    fun trackingFps(prefs: Prefs): Int = if (prefs.lowMemory) minOf(prefs.trackingFps, 24) else prefs.trackingFps
    fun animMillis(prefs: Prefs): Int = if (prefs.lowMemory) 120 else 320
    fun iconCacheEntries(prefs: Prefs): Int = if (prefs.lowMemory) 48 else 160
    fun maxVideoHeight(prefs: Prefs): Int = if (prefs.lowMemory) 720 else 1080

    // Icon cache shared by the launcher; trimmed when the system asks.
    val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun trim(level: Int) {
        if (level >= 20) iconCache.evictAll() // TRIM_MEMORY_UI_HIDDEN and above
        else if (level >= 10) iconCache.trimToSize(iconCache.maxSize() / 2)
    }
    @Suppress("unused") fun onLowMemory(ctx: Context) { iconCache.evictAll() }
}
