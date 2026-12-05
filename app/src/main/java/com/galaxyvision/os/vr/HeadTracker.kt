package com.galaxyvision.os.vr

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Head orientation from TYPE_ROTATION_VECTOR, falling back to integrating the gyroscope.
 * yaw/pitch are radians relative to the last [recenter]. Registered only while VR is visible.
 */
class HeadTracker(private val ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    var yaw by mutableFloatStateOf(0f)
        private set
    var pitch by mutableFloatStateOf(0f)
        private set
    var source by mutableStateOf("none")
        private set

    private val rot = FloatArray(9); private val remapped = FloatArray(9); private val ori = FloatArray(3)
    private var refYaw = Float.NaN
    private var refPitch = Float.NaN
    private var lastGyroNs = 0L
    private var useGyro = false

    fun start() {
        val rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gy = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        refYaw = Float.NaN; refPitch = Float.NaN; lastGyroNs = 0L
        if (rv != null) { useGyro = false; source = "rotation vector"; sm.registerListener(this, rv, SensorManager.SENSOR_DELAY_GAME) }
        else if (gy != null) { useGyro = true; yaw = 0f; pitch = 0f; source = "gyroscope"; sm.registerListener(this, gy, SensorManager.SENSOR_DELAY_GAME) }
        else source = "no motion sensor"
    }

    fun stop() { sm.unregisterListener(this) }
    fun recenter() { refYaw = Float.NaN; refPitch = Float.NaN; if (useGyro) { yaw = 0f; pitch = 0f } }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int =
        (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rot, e.values)
            val (ax, ay) = when (displayRotation()) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(rot, ax, ay, remapped)
            SensorManager.getOrientation(remapped, ori)
            val a = ori[0]
            if (refYaw.isNaN()) refYaw = a
            var d = a - refYaw
            while (d > Math.PI) d -= (2 * Math.PI).toFloat()
            while (d < -Math.PI) d += (2 * Math.PI).toFloat()
            if (refPitch.isNaN()) refPitch = ori[1]
            yaw = d
            pitch = ori[1] - refPitch
        } else if (e.sensor.type == Sensor.TYPE_GYROSCOPE) {
            if (lastGyroNs != 0L) {
                val dt = (e.timestamp - lastGyroNs) / 1e9f
                // Landscape: device Y axis ~ yaw (about vertical), X axis ~ pitch.
                yaw += e.values[1] * dt
                pitch += e.values[0] * dt
            }
            lastGyroNs = e.timestamp
        }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
