package com.frantsiles.aiimagelab.core.ai.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Datos del equipo relevantes para comparar resultados entre teléfonos. */
data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val socManufacturer: String,
    val socModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val largeHeapLimitMb: Int,
    val glEsVersion: String,
)

class DeviceInfoProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun current(): DeviceInfo {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        return DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            socManufacturer = Build.SOC_MANUFACTURER,
            socModel = Build.SOC_MODEL,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = memory.totalMem / BYTES_PER_MB,
            availableRamMb = memory.availMem / BYTES_PER_MB,
            largeHeapLimitMb = activityManager.largeMemoryClass,
            glEsVersion = activityManager.deviceConfigurationInfo.glEsVersion,
        )
    }

    private companion object {
        const val BYTES_PER_MB = 1024L * 1024L
    }
}
