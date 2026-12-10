package dev.vertexlauncher.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vertexlauncher.core.model.LauncherSettings
import dev.vertexlauncher.core.model.RendererType
import dev.vertexlauncher.core.util.DeviceInspector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.vertexSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "vertex_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deviceInspector: DeviceInspector
) {
    private object Keys {
        val ACCENT_COLOR = longPreferencesKey("accent_color")
        val DEFAULT_RAM_MB = intPreferencesKey("default_ram_mb")
        val DEFAULT_RENDERER = stringPreferencesKey("default_renderer")
        val DEFAULT_JVM_ARGS = stringPreferencesKey("default_jvm_args")
        val RESOLUTION_SCALE = floatPreferencesKey("resolution_scale")
        val SHOW_FPS_OVERLAY = booleanPreferencesKey("show_fps_overlay")
        val ENABLE_GYRO = booleanPreferencesKey("enable_gyro")
        val GYRO_SENSITIVITY = floatPreferencesKey("gyro_sensitivity")
        val CURSEFORGE_API_KEY = stringPreferencesKey("curseforge_api_key")
        val MS_CLIENT_ID = stringPreferencesKey("ms_client_id")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SELECTED_INSTANCE_ID = stringPreferencesKey("selected_instance_id")
    }

    val settingsFlow: Flow<LauncherSettings> = context.vertexSettingsStore.data.map { prefs ->
        val recommendedRam = deviceInspector.recommendedHeapMb()
        LauncherSettings(
            accentColorHex = prefs[Keys.ACCENT_COLOR] ?: 0xFF38BDF8L,
            defaultRamMb = prefs[Keys.DEFAULT_RAM_MB] ?: recommendedRam,
            defaultRenderer = prefs[Keys.DEFAULT_RENDERER]?.let {
                runCatching { RendererType.valueOf(it) }.getOrNull()
            } ?: RendererType.GL4ES,
            defaultJvmArgs = prefs[Keys.DEFAULT_JVM_ARGS]
                ?: "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions",
            resolutionScale = prefs[Keys.RESOLUTION_SCALE] ?: 0.85f,
            showFpsOverlay = prefs[Keys.SHOW_FPS_OVERLAY] ?: true,
            enableGyro = prefs[Keys.ENABLE_GYRO] ?: false,
            gyroSensitivity = prefs[Keys.GYRO_SENSITIVITY] ?: 1.0f,
            curseForgeApiKey = prefs[Keys.CURSEFORGE_API_KEY] ?: "",
            msClientId = prefs[Keys.MS_CLIENT_ID] ?: "00000000402b5328",
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true
        )
    }

    val selectedInstanceIdFlow: Flow<String?> = context.vertexSettingsStore.data.map { prefs ->
        prefs[Keys.SELECTED_INSTANCE_ID]
    }

    suspend fun currentSettings(): LauncherSettings = settingsFlow.first()

    suspend fun setSelectedInstanceId(id: String?) {
        context.vertexSettingsStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.SELECTED_INSTANCE_ID) else prefs[Keys.SELECTED_INSTANCE_ID] = id
        }
    }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val updated = transform(currentSettings())
        context.vertexSettingsStore.edit { prefs ->
            prefs[Keys.ACCENT_COLOR] = updated.accentColorHex
            prefs[Keys.DEFAULT_RAM_MB] = updated.defaultRamMb
            prefs[Keys.DEFAULT_RENDERER] = updated.defaultRenderer.name
            prefs[Keys.DEFAULT_JVM_ARGS] = updated.defaultJvmArgs
            prefs[Keys.RESOLUTION_SCALE] = updated.resolutionScale.coerceIn(0.35f, 1.0f)
            prefs[Keys.SHOW_FPS_OVERLAY] = updated.showFpsOverlay
            prefs[Keys.ENABLE_GYRO] = updated.enableGyro
            prefs[Keys.GYRO_SENSITIVITY] = updated.gyroSensitivity.coerceIn(0.1f, 4.0f)
            prefs[Keys.CURSEFORGE_API_KEY] = updated.curseForgeApiKey.trim()
            prefs[Keys.MS_CLIENT_ID] = updated.msClientId.trim().ifEmpty { "00000000402b5328" }
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
        }
    }
}
