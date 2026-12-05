package com.galaxyvision.os.tracking

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

/**
 * Wraps MediaPipe Hand Landmarker (LIVE_STREAM). Runs on-device; frames never leave the phone.
 * Landmarks are delivered in upright display coordinates. For the front camera x is mirrored so
 * the cursor moves like a mirror.
 */
class HandTracker(
    private val ctx: Context,
    private val onFrame: (HandFrame) -> Unit,
    private val onError: (String) -> Unit
) {
    private var landmarker: HandLandmarker? = null
    private var bitmap: Bitmap? = null
    private var lastTs = 0L
    @Volatile private var mirror = true
    @Volatile private var lastInputAt = 0L

    fun start(mirrorX: Boolean, sensitivityConfidence: Float) {
        mirror = mirrorX
        stop()
        try {
            val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
            val opts = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(sensitivityConfidence)
                .setMinHandPresenceConfidence(sensitivityConfidence)
                .setMinTrackingConfidence(sensitivityConfidence)
                .setResultListener { r: HandLandmarkerResult, _ -> deliver(r) }
                .setErrorListener { e: RuntimeException -> onError(e.message ?: "MediaPipe error") }
                .build()
            landmarker = HandLandmarker.createFromOptions(ctx, opts)
        } catch (t: Throwable) {
            landmarker = null
            onError("Hand model failed to load: ${t.message}. Is assets/hand_landmarker.task present?")
        }
    }

    val isReady: Boolean get() = landmarker != null

    /** Called from the CameraX analyzer thread. Always closes the proxy. */
    fun analyze(proxy: ImageProxy) {
        try {
            val lm = landmarker ?: return
            val plane = proxy.planes[0]
            val w = proxy.width; val h = proxy.height
            val stride = plane.rowStride / 4
            var bmp = bitmap
            if (bmp == null || bmp.width != stride || bmp.height != h) {
                bmp?.recycle()
                bmp = Bitmap.createBitmap(stride, h, Bitmap.Config.ARGB_8888)
                bitmap = bmp
            }
            plane.buffer.rewind()
            bmp!!.copyPixelsFromBuffer(plane.buffer)
            val input = if (stride != w) Bitmap.createBitmap(bmp, 0, 0, w, h) else bmp
            val opts = ImageProcessingOptions.builder()
                .setRotationDegrees(proxy.imageInfo.rotationDegrees).build()
            var ts = SystemClock.uptimeMillis()
            if (ts <= lastTs) ts = lastTs + 1
            lastTs = ts
            lastInputAt = ts
            lm.detectAsync(BitmapImageBuilder(input).build(), opts, ts)
        } catch (t: Throwable) {
            onError("Tracking frame failed: ${t.message}")
        } finally {
            proxy.close()
        }
    }

    private fun deliver(r: HandLandmarkerResult) {
        val hands = ArrayList<Hand>()
        for (i in r.landmarks().indices) {
            val pts = r.landmarks()[i].map { Pt(if (mirror) 1f - it.x() else it.x(), it.y(), it.z()) }
            // MediaPipe assumes a mirrored (selfie) input. We feed the unmirrored camera frame,
            // so the reported label is inverted relative to the user's real hand: swap it.
            val label = r.handednesses().getOrNull(i)?.firstOrNull()?.categoryName() ?: "Left"
            hands.add(Hand(isRight = label == "Left", lm = pts))
        }
        val now = SystemClock.uptimeMillis()
        onFrame(HandFrame(hands, now, now - lastInputAt))
    }

    fun stop() {
        runCatching { landmarker?.close() }
        landmarker = null
        bitmap?.recycle(); bitmap = null
    }
}
