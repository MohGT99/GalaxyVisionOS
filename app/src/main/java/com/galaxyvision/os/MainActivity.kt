package com.galaxyvision.os

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.galaxyvision.os.camera.CameraController
import com.galaxyvision.os.gestures.GestureEngine
import com.galaxyvision.os.gestures.GestureListener
import com.galaxyvision.os.performance.Perf
import com.galaxyvision.os.spatial.SpatialWindow
import com.galaxyvision.os.tracking.HandFrame
import com.galaxyvision.os.tracking.HandTracker
import com.galaxyvision.os.tracking.TrackerStatus
import com.galaxyvision.os.ui.Accents
import com.galaxyvision.os.ui.home.BootScreen
import com.galaxyvision.os.ui.home.Desktop
import com.galaxyvision.os.ui.home.Mode
import com.galaxyvision.os.ui.home.OsState
import com.galaxyvision.os.ui.windows.CinemaFullscreen
import com.galaxyvision.os.vr.VrScreen

class MainActivity : ComponentActivity() {
    private lateinit var os: OsState
    private lateinit var tracker: HandTracker
    private lateinit var camera: CameraController
    private lateinit var engine: GestureEngine
    private val main = Handler(Looper.getMainLooper())
    private var permCallback: ((Boolean) -> Unit)? = null
    private var lifecycleTick by mutableIntStateOf(0)

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        os.hasCameraPermission = ok
        permCallback?.invoke(ok); permCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        os = OsState(this)
        os.hasCameraPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        // Permission is requested only when the user turns on hands / AR – never at startup.
        os.requestCamera = { cb -> permCallback = cb; permLauncher.launch(Manifest.permission.CAMERA) }
        os.onModeChanged = { m ->
            requestedOrientation = if (m == Mode.VR || m == Mode.CINEMA) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (m == Mode.VR || m == Mode.CINEMA) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (m == Mode.DESKTOP || m == Mode.AR) os.cinema.pause() // keep playing only in cinema/VR
        }
        tracker = HandTracker(this,
            onFrame = { f -> main.post { handleFrame(f) } },
            onError = { msg -> main.post { os.trackerStatus = TrackerStatus.ERROR; os.trackerMessage = msg } })
        camera = CameraController(this, tracker)
        engine = GestureEngine(Bridge())

        setContent { GalaxyApp() }
    }

    override fun onStart() { super.onStart(); lifecycleTick++ }

    override fun onStop() {
        // Release camera + model while in the background (privacy and RAM).
        tracker.stop(); camera.release(); engine.reset()
        os.cameraOn = false; os.cursorVisible = false; os.trackerStatus = TrackerStatus.OFF
        os.cinema.pause()
        super.onStop()
    }

    override fun onDestroy() {
        tracker.stop(); camera.release(); os.cinema.release()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() { Perf.iconCache.evictAll(); super.onLowMemory() }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Perf.trim(level)
        // 15 = TRIM_MEMORY_RUNNING_CRITICAL: switch to the lightest settings automatically.
        if (level == 15 && !os.prefs.lowMemory) { os.prefs.lowMemory = true; os.notify("Memory is low – low-memory mode enabled") }
    }

    private fun handleFrame(f: HandFrame) {
        if (!os.prefs.handTracking) return
        os.handCount = f.hands.size
        os.latencyMs = f.latencyMs.toInt()
        os.trackerStatus = if (f.hands.isEmpty()) TrackerStatus.NO_HAND else TrackerStatus.TRACKING
        engine.sensitivity = os.prefs.sensitivity
        engine.onFrame(f)
    }

    /** Maps gestures onto the UI. Pinch is injected as real touch events so every Compose control works. */
    private inner class Bridge : GestureListener {
        private var downTime = 0L
        private var scaling: SpatialWindow? = null

        private fun send(action: Int, x: Float, y: Float) {
            val t = SystemClock.uptimeMillis()
            if (action == MotionEvent.ACTION_DOWN) downTime = t
            val e = MotionEvent.obtain(downTime, t, action, x, y, 0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            window.decorView.dispatchTouchEvent(e)
            e.recycle()
        }
        override fun onCursor(x: Float, y: Float, visible: Boolean, pinching: Boolean) {
            os.cursorX = x; os.cursorY = y; os.cursorVisible = visible; os.cursorPinching = pinching
        }
        override fun onPinchDown(x: Float, y: Float) {
            if (os.prefs.uiSounds) window.decorView.playSoundEffect(SoundEffectConstants.CLICK)
            send(MotionEvent.ACTION_DOWN, x, y)
        }
        override fun onPinchMove(x: Float, y: Float) = send(MotionEvent.ACTION_MOVE, x, y)
        override fun onPinchUp(x: Float, y: Float) = send(MotionEvent.ACTION_UP, x, y)
        override fun onPalmToggle() { os.controlCenter = !os.controlCenter }
        override fun onSwipe(dx: Int) { os.wm.cycle(dx); os.notify(if (dx > 0) "Swipe → next window" else "Swipe ← previous window") }
        override fun onTwoHandResize(scale: Float, ended: Boolean) {
            val w = scaling ?: os.wm.focused()?.also { os.wm.beginScale(it); scaling = it } ?: return
            os.wm.scaleFocused(w, scale)
            if (ended) scaling = null
        }
    }

    @Composable
    private fun GalaxyApp() {
        var booting by remember { mutableStateOf(true) }
        val p = os.prefs
        val accent = Accents[p.accent.coerceIn(0, Accents.lastIndex)]
        CameraEffect()
        MaterialTheme(colorScheme = darkColorScheme(primary = accent, secondary = accent)) {
            Box(Modifier.fillMaxSize()) {
                when (os.mode) {
                    Mode.DESKTOP -> Desktop(os, false) { w, h -> engine.setScreen(w, h) }
                    Mode.AR -> Desktop(os, true) { w, h -> engine.setScreen(w, h) }
                    Mode.VR -> VrScreen(os)
                    Mode.CINEMA -> CinemaFullscreen(os)
                }
                if (booting) BootScreen { booting = false }
            }
        }
    }

    /** Binds CameraX only while it is actually needed; unbinds (and frees the model) otherwise. */
    @Composable
    private fun CameraEffect() {
        val p = os.prefs
        val needTrack = p.handTracking && os.hasCameraPermission && (os.mode == Mode.DESKTOP || os.mode == Mode.AR)
        val needPreview = os.mode == Mode.AR && os.hasCameraPermission
        val pv = os.previewView
        val (w, h) = Perf.analysisSize(p)
        val fps = Perf.trackingFps(p)
        LaunchedEffect(needTrack, needPreview, pv, p.frontCamera, fps, w, lifecycleTick) {
            if (needPreview && pv == null) return@LaunchedEffect
            if (needTrack) {
                os.trackerStatus = TrackerStatus.STARTING
                tracker.start(mirrorX = p.frontCamera, sensitivityConfidence = 0.5f)
            } else {
                tracker.stop(); engine.reset()
                os.trackerStatus = TrackerStatus.OFF; os.handCount = 0; os.cursorVisible = false
            }
            camera.configure(this@MainActivity, p.frontCamera, needTrack, if (needPreview) pv?.surfaceProvider else null, w, h, fps) { on, err ->
                os.cameraOn = on
                if (err != null) os.notify("Camera: $err")
            }
        }
    }
}
