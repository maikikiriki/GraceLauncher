package com.galaxyrio.gracelauncher.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Local, on-demand measurements. No service, periodic sampling or telemetry. */
internal data class VistaHealthSample(
    val capturedAt: Long,
    val elapsedMs: Long,
    val processCpuMs: Long,
    val processPssKiB: Long?,
    val heapUsedBytes: Long,
    val batteryPercent: Int?,
    val batteryTemperatureTenthsC: Int?,
    val batteryCharging: Boolean?,
    val systemPowerSave: Boolean,
    val thermalStatus: Int?,
)

internal fun vistaCpuPercent(previous: VistaHealthSample, current: VistaHealthSample): Double? {
    val elapsed = current.elapsedMs - previous.elapsedMs
    val cpu = current.processCpuMs - previous.processCpuMs
    if (elapsed <= 0L || cpu < 0L) return null
    // CPU time is accumulated across threads; 100% is one logical core.
    return cpu.toDouble() * 100.0 / elapsed
}

internal suspend fun Context.captureVistaHealth(): VistaHealthSample = withContext(Dispatchers.IO) {
    val app = applicationContext
    val activity = app.getSystemService(ActivityManager::class.java)
    val power = app.getSystemService(PowerManager::class.java)
    val battery = runCatching {
        app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val runtime = Runtime.getRuntime()
    VistaHealthSample(
        capturedAt = System.currentTimeMillis(),
        elapsedMs = SystemClock.elapsedRealtime(),
        processCpuMs = Process.getElapsedCpuTime(),
        processPssKiB = runCatching {
            val info = activity?.getProcessMemoryInfo(intArrayOf(Process.myPid()))?.firstOrNull()
            info?.totalPss?.toLong()?.takeIf { it > 0L }
                ?: Debug.getPss().takeIf { it > 0L }
        }.getOrNull(),
        heapUsedBytes = runtime.totalMemory() - runtime.freeMemory(),
        batteryPercent = if (level in 0..scale && scale > 0) (level * 100L / scale).toInt() else null,
        batteryTemperatureTenthsC = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it in -400..1000 },
        batteryCharging = status?.takeIf { it in BatteryManager.BATTERY_STATUS_CHARGING..BatteryManager.BATTERY_STATUS_FULL }
            ?.let { it == BatteryManager.BATTERY_STATUS_CHARGING || it == BatteryManager.BATTERY_STATUS_FULL },
        systemPowerSave = power?.isPowerSaveMode == true,
        thermalStatus = if (android.os.Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus else null,
    )
}
