package com.galaxyvision.os.performance

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug

data class MemSnapshot(
    val totalMb: Long, val availMb: Long, val lowMemory: Boolean,
    val appPssMb: Long, val javaHeapMb: Long, val nativeHeapMb: Long
)

object SystemInfo {
    fun memory(ctx: Context): MemSnapshot {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val dbg = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        val rt = Runtime.getRuntime()
        return MemSnapshot(
            mi.totalMem / MB, mi.availMem / MB, mi.lowMemory,
            dbg.totalPss / 1024L, (rt.totalMemory() - rt.freeMemory()) / MB, Debug.getNativeHeapAllocatedSize() / MB
        )
    }
    fun batteryTempC(ctx: Context): Float? {
        val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val t = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        return if (t == Int.MIN_VALUE) null else t / 10f
    }
    fun deviceLines(ctx: Context): List<String> = listOf(
        "Model: ${Build.MANUFACTURER} ${Build.MODEL}",
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "SoC: ${if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE}",
        "ABI: ${Build.SUPPORTED_ABIS.firstOrNull()}",
        "Build: ${Build.DISPLAY}",
        "Low-RAM device: ${(ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice}"
    )
    private const val MB = 1024L * 1024L
}
