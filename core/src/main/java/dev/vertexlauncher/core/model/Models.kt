package dev.vertexlauncher.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ModLoaderType(val displayName: String, val modrinthSlug: String) {
    VANILLA("Vanilla", "minecraft"),
    FABRIC("Fabric", "fabric"),
    QUILT("Quilt", "quilt"),
    FORGE("Forge", "forge"),
    NEOFORGE("NeoForge", "neoforge")
}

@Serializable
enum class RendererType(
    val displayName: String,
    val libName: String,
    val description: String,
    val requiresVulkan: Boolean = false
) {
    GL4ES(
        displayName = "GL4ES (OpenGL ES 2/3)",
        libName = "libgl4es_114.so",
        description = "Broadest compatibility across Mali, Adreno, and PowerVR GPUs."
    ),
    ZINK(
        displayName = "Zink (Vulkan)",
        libName = "libzink_dri.so",
        description = "Full OpenGL 4.6 over Vulkan for modern shaders and Adreno/Turnip GPUs.",
        requiresVulkan = true
    ),
    MOBILE_GLUES(
        displayName = "MobileGlues (OpenGL 4.x)",
        libName = "libmobileglues.so",
        description = "High-performance OpenGL 4.x translation layer optimized for 1.17–1.21+ and Iris/Sodium."
    )
}

@Serializable
enum class JavaRuntimeVersion(val major: Int, val displayName: String, val dirName: String) {
    JAVA_8(8, "Java 8 (LTS)", "jre8"),
    JAVA_17(17, "Java 17 (LTS)", "jre17"),
    JAVA_21(21, "Java 21 (LTS)", "jre21");

    companion object {
        fun forMinecraftVersion(mcVersion: String, declaredMajor: Int? = null): JavaRuntimeVersion {
            if (declaredMajor != null) {
                return when {
                    declaredMajor >= 21 -> JAVA_21
                    declaredMajor >= 17 -> JAVA_17
                    else -> JAVA_8
                }
            }
            val parts = mcVersion.split(".").mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
            val minor = parts.getOrNull(1) ?: 21
            val patch = parts.getOrNull(2) ?: 0
            return when {
                minor >= 21 || (minor == 20 && patch >= 5) -> JAVA_21
                minor >= 17 -> JAVA_17
                else -> JAVA_8
            }
        }
    }
}

@Serializable
enum class AccountType {
    MICROSOFT,
    DEMO
}

@Serializable
data class MinecraftCape(
    val id: String,
    val state: String,
    val url: String,
    val alias: String
)

@Serializable
data class LauncherAccount(
    val uuid: String,
    val username: String,
    val type: AccountType,
    val ownsGame: Boolean,
    val skinUrl: String? = null,
    val skinVariant: String = "CLASSIC",
    val activeCapeId: String? = null,
    val capes: List<MinecraftCape> = emptyList(),
    val isActive: Boolean = false,
    val lastUsedEpochMs: Long = System.currentTimeMillis()
)

data class GameInstance(
    val id: String,
    val name: String,
    val minecraftVersion: String,
    val loaderType: ModLoaderType,
    val loaderVersion: String? = null,
    val javaVersion: JavaRuntimeVersion? = null,
    val renderer: RendererType = RendererType.GL4ES,
    val allocatedRamMb: Int? = null,
    val customJvmArgs: String = "",
    val resolutionScale: Float = 1.0f,
    val controlLayoutId: String = "default",
    val iconKey: String = "prism",
    val gameDirPath: String,
    val lastPlayedEpochMs: Long = 0L,
    val totalPlayTimeSec: Long = 0L,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class SavedServer(
    val id: String,
    val name: String,
    val address: String,
    val port: Int = 25565,
    val iconBase64: String? = null,
    val motd: String = "",
    val onlinePlayers: Int = -1,
    val maxPlayers: Int = -1,
    val latencyMs: Long = -1L,
    val protocolVersion: Int = -1,
    val versionName: String = "",
    val lastPingEpochMs: Long = 0L
)

data class LauncherSettings(
    val accentColorHex: Long = 0xFF38BDF8L,
    val defaultRamMb: Int = 2048,
    val defaultRenderer: RendererType = RendererType.GL4ES,
    val defaultJvmArgs: String = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions",
    val resolutionScale: Float = 0.85f,
    val showFpsOverlay: Boolean = true,
    val enableGyro: Boolean = false,
    val gyroSensitivity: Float = 1.0f,
    val curseForgeApiKey: String = "",
    val msClientId: String = "00000000402b5328",
    val keepScreenOn: Boolean = true
)

enum class DownloadStatus {
    IDLE,
    QUEUED,
    RUNNING,
    VERIFYING,
    EXTRACTING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadProgress(
    val taskId: String,
    val title: String,
    val currentFile: String = "",
    val completedFiles: Int = 0,
    val totalFiles: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val errorMessage: String? = null
) {
    val fraction: Float
        get() = when {
            totalBytes > 0L -> (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalFiles > 0 -> (completedFiles.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Error(val message: String, val cause: Throwable? = null) : AppResult<Nothing>()

    inline fun <R> map(transform: (T) -> R): AppResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> this
    }

    fun getOrNull(): T? = (this as? Success)?.data
}
