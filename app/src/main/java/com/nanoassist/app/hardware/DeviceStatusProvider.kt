package com.nanoassist.app.hardware

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.nanoassist.app.model.DeviceStatusSnapshot

/**
 * Reads live on-device hardware stats (battery, RAM, storage, network state) offline.
 */
class DeviceStatusProvider(private val context: Context) {

    fun snapshot(flashlightAvailable: Boolean, flashlightOn: Boolean): DeviceStatusSnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPercent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempCelsius = if (rawTemp != null && rawTemp != Int.MIN_VALUE) rawTemp / 10f else null

        val statFs = try {
            StatFs(Environment.getDataDirectory().path)
        } catch (_: Exception) {
            null
        }
        val freeStorage = statFs?.availableBytes ?: 0L
        val totalStorage = statFs?.totalBytes ?: 0L

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        return DeviceStatusSnapshot(
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            batteryTempCelsius = tempCelsius,
            freeStorageBytes = freeStorage,
            totalStorageBytes = totalStorage,
            availableRamBytes = memInfo.availMem,
            totalRamBytes = memInfo.totalMem,
            isOnline = isOnline(),
            flashlightAvailable = flashlightAvailable,
            flashlightOn = flashlightOn
        )
    }

    fun freeInternalStorageBytes(): Long {
        return try {
            StatFs(context.filesDir.path).availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
