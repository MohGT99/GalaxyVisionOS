package com.galaxyvision.os.spatial

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class WindowType(val title: String, val minW: Float, val minH: Float) {
    LAUNCHER("Apps", 300f, 320f),
    CINEMA("Cinema", 320f, 260f),
    ASSISTANT("Assistant", 300f, 320f),
    SETTINGS("Settings", 300f, 360f),
    GESTURES("Gestures", 280f, 300f),
    BROWSER("Web", 300f, 220f),
    MONITOR("System", 280f, 300f)
}

class SpatialWindow(val id: Int, val type: WindowType, x: Float, y: Float, w: Float, h: Float) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var w by mutableFloatStateOf(w)
    var h by mutableFloatStateOf(h)
    var minimized by mutableStateOf(false)
    var maximized by mutableStateOf(false)
    var dragging by mutableStateOf(false)
    var z by mutableIntStateOf(0)
    // bounds to restore after maximize
    var rx = x; var ry = y; var rw = w; var rh = h
}

/**
 * In-app window manager. These are Compose windows inside Galaxy Vision OS. Real Android apps
 * opened from the launcher run as normal full-screen activities (see README).
 */
class SpatialWindowManager {
    val windows = mutableStateListOf<SpatialWindow>()
    private var nextId = 1
    private var zCounter = 1
    var screenW = 1080f; var screenH = 1920f
    // "remember window positions during the session"
    private val remembered = HashMap<WindowType, FloatArray>()
    var focusedId by mutableIntStateOf(-1)
        private set

    fun setScreen(w: Float, h: Float) {
        screenW = w; screenH = h
        windows.forEach { clamp(it) }
    }

    fun open(type: WindowType): SpatialWindow {
        windows.firstOrNull { it.type == type }?.let { it.minimized = false; focus(it); return it }
        val r = remembered[type]
        val dw = (screenW * 0.86f).coerceAtMost(if (screenW > screenH) 560f * 2 else 720f).coerceAtLeast(type.minW)
        val dh = (screenH * 0.55f).coerceAtLeast(type.minH).coerceAtMost(screenH - 40f)
        val off = (windows.size % 5) * 44f
        val win = SpatialWindow(
            nextId++, type,
            r?.get(0) ?: ((screenW - dw) / 2f + off).coerceAtLeast(0f),
            r?.get(1) ?: (screenH * 0.12f + off),
            r?.get(2) ?: dw, r?.get(3) ?: dh
        )
        clamp(win); windows.add(win); focus(win); return win
    }

    fun focus(w: SpatialWindow) { w.z = ++zCounter; focusedId = w.id }

    fun close(w: SpatialWindow) { remember(w); windows.remove(w); if (focusedId == w.id) focusedId = windows.maxByOrNull { it.z }?.id ?: -1 }
    fun closeAll() { windows.toList().forEach { close(it) } }
    fun minimize(w: SpatialWindow) { w.minimized = true; remember(w); if (focusedId == w.id) focusedId = windows.filter { !it.minimized }.maxByOrNull { it.z }?.id ?: -1 }
    fun restore(w: SpatialWindow) { w.minimized = false; focus(w) }

    fun toggleMaximize(w: SpatialWindow) {
        if (w.maximized) { w.x = w.rx; w.y = w.ry; w.w = w.rw; w.h = w.rh; w.maximized = false }
        else { w.rx = w.x; w.ry = w.y; w.rw = w.w; w.rh = w.h; w.x = 0f; w.y = 0f; w.w = screenW; w.h = screenH; w.maximized = true }
        focus(w)
    }

    fun move(w: SpatialWindow, dx: Float, dy: Float) {
        if (w.maximized) return
        w.x = (w.x + dx).coerceIn(-w.w + 120f, screenW - 120f)
        w.y = (w.y + dy).coerceIn(0f, screenH - 60f)
    }

    fun resize(w: SpatialWindow, dw: Float, dh: Float) {
        if (w.maximized) return
        w.w = (w.w + dw).coerceIn(w.type.minW, screenW * 1.5f)
        w.h = (w.h + dh).coerceIn(w.type.minH, screenH * 1.5f)
    }

    fun scaleFocused(base: SpatialWindow, scale: Float) {
        if (base.maximized) return
        val cx = base.x + base.w / 2f; val cy = base.y + base.h / 2f
        base.w = (twoStartW * scale).coerceIn(base.type.minW, screenW)
        base.h = (twoStartH * scale).coerceIn(base.type.minH, screenH)
        base.x = cx - base.w / 2f; base.y = cy - base.h / 2f
        clamp(base)
    }
    private var twoStartW = 0f; private var twoStartH = 0f
    fun beginScale(base: SpatialWindow) { twoStartW = base.w; twoStartH = base.h }

    fun focused(): SpatialWindow? = windows.firstOrNull { it.id == focusedId && !it.minimized }

    /** Cycle focus across open windows (used by swipe navigation). */
    fun cycle(dir: Int) {
        val vis = windows.filter { !it.minimized }.sortedBy { it.id }
        if (vis.isEmpty()) return
        val i = vis.indexOfFirst { it.id == focusedId }
        focus(vis[((if (i < 0) 0 else i) + dir + vis.size) % vis.size])
    }

    private fun remember(w: SpatialWindow) {
        if (!w.maximized) remembered[w.type] = floatArrayOf(w.x, w.y, w.w, w.h)
        else remembered[w.type] = floatArrayOf(w.rx, w.ry, w.rw, w.rh)
    }

    private fun clamp(w: SpatialWindow) {
        if (w.maximized) { w.w = screenW; w.h = screenH; w.x = 0f; w.y = 0f; return }
        w.w = w.w.coerceAtMost(screenW); w.h = w.h.coerceAtMost(screenH)
        w.x = w.x.coerceIn(-w.w + 120f, screenW - 120f)
        w.y = w.y.coerceIn(0f, (screenH - 60f).coerceAtLeast(0f))
    }
}
