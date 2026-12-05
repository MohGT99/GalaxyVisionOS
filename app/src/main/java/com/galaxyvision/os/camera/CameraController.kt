package com.galaxyvision.os.camera

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.galaxyvision.os.tracking.HandTracker
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Owns the CameraX session. The camera is only bound while the app requested it
 * (hand tracking enabled and/or AR preview visible) and is unbound otherwise.
 */
class CameraController(private val ctx: Context, private val tracker: HandTracker) {
    private var provider: ProcessCameraProvider? = null
    private var executor: ExecutorService? = null
    @Volatile private var minIntervalMs = 41L
    @Volatile private var lastFrameAt = 0L

    var isActive = false
        private set

    fun configure(
        owner: LifecycleOwner, front: Boolean, analysis: Boolean,
        previewProvider: Preview.SurfaceProvider?, width: Int, height: Int, fps: Int,
        onBound: (Boolean, String?) -> Unit
    ) {
        minIntervalMs = (1000L / fps.coerceAtLeast(1))
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            try {
                val p = future.get(); provider = p
                p.unbindAll()
                if (!analysis && previewProvider == null) { isActive = false; onBound(false, null); return@addListener }
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                if (!p.hasCamera(selector)) { isActive = false; onBound(false, "Selected camera not available"); return@addListener }
                val cases = ArrayList<androidx.camera.core.UseCase>()
                if (previewProvider != null) {
                    cases += Preview.Builder().build().also { it.setSurfaceProvider(previewProvider) }
                }
                if (analysis) {
                    val ex = executor ?: Executors.newSingleThreadExecutor().also { executor = it }
                    val rs = ResolutionSelector.Builder()
                        .setResolutionStrategy(ResolutionStrategy(Size(width, height),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
                    val ia = ImageAnalysis.Builder()
                        .setResolutionSelector(rs)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                    ia.setAnalyzer(ex) { proxy ->
                        val now = System.currentTimeMillis()
                        if (now - lastFrameAt < minIntervalMs) proxy.close()
                        else { lastFrameAt = now; tracker.analyze(proxy) }
                    }
                    cases += ia
                }
                p.bindToLifecycle(owner, selector, *cases.toTypedArray())
                isActive = true
                onBound(true, null)
            } catch (t: Throwable) {
                isActive = false
                onBound(false, t.message ?: "Camera error")
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    fun release() {
        runCatching { provider?.unbindAll() }
        isActive = false
        executor?.shutdown(); executor = null
    }
}
