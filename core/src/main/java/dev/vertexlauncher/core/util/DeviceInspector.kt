package dev.vertexlauncher.core.util

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceCapabilities(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val minSafeHeapMb: Int,
    val maxSafeHeapMb: Int,
    val recommendedHeapMb: Int,
    val primaryAbi: String,
    val is64Bit: Boolean,
    val supportsVulkan11: Boolean
)

@Singleton
class DeviceInspector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun inspect(): DeviceCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)
        val availMb = (memInfo.availMem / (1024L * 1024L)).toInt().coerceAtLeast(256)
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val is64Bit = primaryAbi.contains("64")

        val maxSafe = if (is64Bit) {
            ((totalMb * 0.65f).toInt()).coerceIn(1024, 8192)
        } else {
            ((totalMb * 0.45f).toInt()).coerceIn(512, 1024)
        }
        val minSafe = 512
        val recommended = when {
            !is64Bit -> 768
            totalMb >= 12000 -> 4096
            totalMb >= 8000 -> 3072
            totalMb >= 6000 -> 2048
            totalMb >= 4000 -> 1536
            else -> 1024
        }.coerceIn(minSafe, maxSafe)

        val vulkanSupported = context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_VULKAN_HARDWARE_VERSION,
            0x00401000 // Vulkan 1.1.0
        )

        return DeviceCapabilities(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            minSafeHeapMb = minSafe,
            maxSafeHeapMb = maxSafe,
            recommendedHeapMb = recommended,
            primaryAbi = primaryAbi,
            is64Bit = is64Bit,
            supportsVulkan11 = vulkanSupported
        )
    }

    fun recommendedHeapMb(): Int = inspect().recommendedHeapMb
}

@Singleton
class VertexPaths @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val rootDir: File get() = context.filesDir
    val sharedGameDir: File get() = File(rootDir, "minecraft").apply { mkdirs() }
    val versionsDir: File get() = File(sharedGameDir, "versions").apply { mkdirs() }
    val librariesDir: File get() = File(sharedGameDir, "libraries").apply { mkdirs() }
    val assetsDir: File get() = File(sharedGameDir, "assets").apply { mkdirs() }
    val instancesDir: File get() = File(rootDir, "instances").apply { mkdirs() }
    val runtimesDir: File get() = File(rootDir, "runtimes").apply { mkdirs() }
    val renderersDir: File get() = File(rootDir, "renderers").apply { mkdirs() }
    val logsDir: File get() = File(rootDir, "logs").apply { mkdirs() }
    val cacheDir: File get() = File(context.cacheDir, "vertex_downloads").apply { mkdirs() }

    fun instanceDir(instanceId: String): File = File(instancesDir, instanceId).apply {
        mkdirs()
        File(this, "mods").mkdirs()
        File(this, "resourcepacks").mkdirs()
        File(this, "shaderpacks").mkdirs()
        File(this, "saves").mkdirs()
        File(this, "config").mkdirs()
    }

    fun runtimeDir(dirName: String): File = File(runtimesDir, dirName)
    fun latestLogFile(): File = File(logsDir, "latest.log")
}
