package com.galaxyvision.os.gestures

import com.galaxyvision.os.tracking.Hand
import com.galaxyvision.os.tracking.HandFrame
import com.galaxyvision.os.tracking.LM
import kotlin.math.abs
import kotlin.math.hypot

interface GestureListener {
    fun onCursor(x: Float, y: Float, visible: Boolean, pinching: Boolean)
    fun onPinchDown(x: Float, y: Float)
    fun onPinchMove(x: Float, y: Float)
    fun onPinchUp(x: Float, y: Float)
    fun onPalmToggle()
    fun onSwipe(dx: Int)                       // -1 left, +1 right
    fun onTwoHandResize(scale: Float, ended: Boolean)
}

/**
 * Turns hand landmarks into UI gestures. Pure Kotlin, no Android deps (unit-testable).
 * Screen coordinates are in px; call [setScreen] on layout.
 */
class GestureEngine(private val l: GestureListener) {
    var sensitivity = 0.5f      // 0..1; higher = larger cursor gain and easier pinch
    private var sw = 1f; private var sh = 1f
    fun setScreen(w: Float, h: Float) { sw = w; sh = h }

    // cursor smoothing
    private var cx = 0f; private var cy = 0f; private var hasCursor = false
    private var pinching = false
    private var twoHand = false
    private var twoStartDist = 0f
    private var lastScale = 1f

    // open palm
    private var palmSince = 0L; private var palmFired = false; private var lastPalmAt = 0L
    // swipe
    private val trail = ArrayDeque<Triple<Long, Float, Float>>()
    private var lastSwipeAt = 0L

    private fun d(a: com.galaxyvision.os.tracking.Pt, b: com.galaxyvision.os.tracking.Pt) =
        hypot(a.x - b.x, a.y - b.y)

    private fun handSize(h: Hand) = d(h.lm[LM.WRIST], h.lm[LM.MIDDLE_MCP]).coerceAtLeast(0.01f)

    fun pinchRatio(h: Hand) = d(h.lm[LM.THUMB_TIP], h.lm[LM.INDEX_TIP]) / handSize(h)

    private fun isPinching(h: Hand, was: Boolean): Boolean {
        val r = pinchRatio(h)
        val on = 0.22f + 0.14f * sensitivity     // 0.22..0.36
        val off = on + 0.14f                     // hysteresis
        return if (was) r < off else r < on
    }

    private fun fingerUp(h: Hand, tip: Int, pip: Int) =
        d(h.lm[tip], h.lm[LM.WRIST]) > d(h.lm[pip], h.lm[LM.WRIST]) * 1.08f

    /** Number of extended fingers among index, middle, ring, pinky. */
    fun extendedFingers(h: Hand): Int =
        listOf(LM.INDEX_TIP to LM.INDEX_PIP, LM.MIDDLE_TIP to LM.MIDDLE_PIP,
            LM.RING_TIP to LM.RING_PIP, LM.PINKY_TIP to LM.PINKY_PIP).count { fingerUp(h, it.first, it.second) }

    fun isOpenPalm(h: Hand) = extendedFingers(h) == 4 && pinchRatio(h) > 0.6f

    fun onFrame(f: HandFrame) {
        val now = f.timestampMs
        val hands = f.hands
        if (hands.isEmpty()) { lost(); return }

        // ---- two-hand resize: both hands pinching ----
        if (hands.size >= 2) {
            val a = hands[0]; val b = hands[1]
            val both = isPinching(a, twoHand) && isPinching(b, twoHand)
            if (both) {
                val pa = a.lm[LM.INDEX_TIP]; val pb = b.lm[LM.INDEX_TIP]
                val dist = d(pa, pb)
                if (!twoHand) {
                    if (pinching) { l.onPinchUp(cx, cy); pinching = false }
                    twoHand = true; twoStartDist = dist.coerceAtLeast(0.02f); lastScale = 1f
                }
                lastScale = (dist / twoStartDist).coerceIn(0.4f, 2.5f)
                l.onTwoHandResize(lastScale, false)
                l.onCursor(cx, cy, false, true)
                return
            } else if (twoHand) {
                twoHand = false; l.onTwoHandResize(lastScale, true)
            }
        } else if (twoHand) {
            twoHand = false; l.onTwoHandResize(lastScale, true)
        }

        // ---- primary hand: the one with highest confidence order (first) ----
        val h = hands[0]
        val tip = h.lm[LM.INDEX_TIP]
        val gain = 1.1f + 0.9f * sensitivity     // map central region of camera to whole screen
        val nx = (0.5f + (tip.x - 0.5f) * gain).coerceIn(0f, 1f)
        val ny = (0.5f + (tip.y - 0.5f) * gain).coerceIn(0f, 1f)
        val tx = nx * sw; val ty = ny * sh
        val alpha = if (pinching) 0.55f else 0.4f   // smoothing
        if (!hasCursor) { cx = tx; cy = ty; hasCursor = true } else { cx += (tx - cx) * alpha; cy += (ty - cy) * alpha }

        val nowPinch = isPinching(h, pinching)
        if (nowPinch && !pinching) { pinching = true; l.onPinchDown(cx, cy) }
        else if (nowPinch && pinching) l.onPinchMove(cx, cy)
        else if (!nowPinch && pinching) { pinching = false; l.onPinchUp(cx, cy) }
        l.onCursor(cx, cy, true, pinching)

        if (pinching) { palmSince = 0L; trail.clear(); return }

        // ---- open palm hold (0.7 s) toggles controls ----
        if (isOpenPalm(h)) {
            if (palmSince == 0L) { palmSince = now; palmFired = false }
            if (!palmFired && now - palmSince > 700 && now - lastPalmAt > 1500) {
                palmFired = true; lastPalmAt = now; l.onPalmToggle()
            }
        } else { palmSince = 0L }

        // ---- swipe: open-ish hand moving fast horizontally ----
        if (extendedFingers(h) >= 3) {
            val c = h.lm[LM.MIDDLE_MCP]
            trail.addLast(Triple(now, c.x, c.y))
            while (trail.isNotEmpty() && now - trail.first().first > 350) trail.removeFirst()
            if (trail.size >= 4 && now - lastSwipeAt > 800) {
                val first = trail.first(); val last = trail.last()
                val dx = last.second - first.second; val dy = last.third - first.third
                if (abs(dx) > 0.30f && abs(dy) < abs(dx) * 0.5f) {
                    lastSwipeAt = now; trail.clear()
                    l.onSwipe(if (dx > 0) 1 else -1)
                }
            }
        } else trail.clear()
    }

    /** No hands visible: release anything held. */
    private fun lost() {
        if (pinching) { pinching = false; l.onPinchUp(cx, cy) }
        if (twoHand) { twoHand = false; l.onTwoHandResize(lastScale, true) }
        hasCursor = false; palmSince = 0L; trail.clear()
        l.onCursor(cx, cy, false, false)
    }

    fun reset() = lost()
}
