package dev.vertexlauncher.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.vertexlauncher.core.model.GameInstance
import dev.vertexlauncher.core.model.JavaRuntimeVersion
import dev.vertexlauncher.core.model.ModLoaderType
import dev.vertexlauncher.core.model.RendererType
import dev.vertexlauncher.core.model.SavedServer

@Entity(tableName = "instances")
data class InstanceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val minecraftVersion: String,
    val loaderType: String,
    val loaderVersion: String?,
    val javaVersionMajor: Int?,
    val renderer: String,
    val allocatedRamMb: Int?,
    val customJvmArgs: String,
    val resolutionScale: Float,
    val controlLayoutId: String,
    val iconKey: String,
    val gameDirPath: String,
    val lastPlayedEpochMs: Long,
    val totalPlayTimeSec: Long,
    val createdAtEpochMs: Long
) {
    fun toDomain(): GameInstance = GameInstance(
        id = id,
        name = name,
        minecraftVersion = minecraftVersion,
        loaderType = runCatching { ModLoaderType.valueOf(loaderType) }.getOrDefault(ModLoaderType.VANILLA),
        loaderVersion = loaderVersion,
        javaVersion = javaVersionMajor?.let { major ->
            JavaRuntimeVersion.entries.firstOrNull { it.major == major }
        },
        renderer = runCatching { RendererType.valueOf(renderer) }.getOrDefault(RendererType.GL4ES),
        allocatedRamMb = allocatedRamMb,
        customJvmArgs = customJvmArgs,
        resolutionScale = resolutionScale,
        controlLayoutId = controlLayoutId,
        iconKey = iconKey,
        gameDirPath = gameDirPath,
        lastPlayedEpochMs = lastPlayedEpochMs,
        totalPlayTimeSec = totalPlayTimeSec,
        createdAtEpochMs = createdAtEpochMs
    )

    companion object {
        fun fromDomain(instance: GameInstance): InstanceEntity = InstanceEntity(
            id = instance.id,
            name = instance.name,
            minecraftVersion = instance.minecraftVersion,
            loaderType = instance.loaderType.name,
            loaderVersion = instance.loaderVersion,
            javaVersionMajor = instance.javaVersion?.major,
            renderer = instance.renderer.name,
            allocatedRamMb = instance.allocatedRamMb,
            customJvmArgs = instance.customJvmArgs,
            resolutionScale = instance.resolutionScale,
            controlLayoutId = instance.controlLayoutId,
            iconKey = instance.iconKey,
            gameDirPath = instance.gameDirPath,
            lastPlayedEpochMs = instance.lastPlayedEpochMs,
            totalPlayTimeSec = instance.totalPlayTimeSec,
            createdAtEpochMs = instance.createdAtEpochMs
        )
    }
}

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val port: Int,
    val iconBase64: String?,
    val motd: String,
    val onlinePlayers: Int,
    val maxPlayers: Int,
    val latencyMs: Long,
    val protocolVersion: Int,
    val versionName: String,
    val lastPingEpochMs: Long
) {
    fun toDomain(): SavedServer = SavedServer(
        id = id,
        name = name,
        address = address,
        port = port,
        iconBase64 = iconBase64,
        motd = motd,
        onlinePlayers = onlinePlayers,
        maxPlayers = maxPlayers,
        latencyMs = latencyMs,
        protocolVersion = protocolVersion,
        versionName = versionName,
        lastPingEpochMs = lastPingEpochMs
    )

    companion object {
        fun fromDomain(server: SavedServer): ServerEntity = ServerEntity(
            id = server.id,
            name = server.name,
            address = server.address,
            port = server.port,
            iconBase64 = server.iconBase64,
            motd = server.motd,
            onlinePlayers = server.onlinePlayers,
            maxPlayers = server.maxPlayers,
            latencyMs = server.latencyMs,
            protocolVersion = server.protocolVersion,
            versionName = server.versionName,
            lastPingEpochMs = server.lastPingEpochMs
        )
    }
}

@Entity(tableName = "control_layouts")
data class ControlLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val jsonPayload: String,
    val updatedAtEpochMs: Long
)
