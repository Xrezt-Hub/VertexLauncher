package dev.vertexlauncher.auth.service

import dev.vertexlauncher.auth.model.McProfileResponse
import dev.vertexlauncher.core.model.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MinecraftProfileService @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchProfile(mcAccessToken: String): AppResult<McProfileResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(PROFILE_URL)
                .header("Authorization", "Bearer $mcAccessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Profile fetch failed (${resp.code}): $body")
                json.decodeFromString<McProfileResponse>(body)
            }
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Unable to fetch profile", it) }
        )
    }

    suspend fun uploadSkinPng(
        mcAccessToken: String,
        pngBytes: ByteArray,
        slimModel: Boolean
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val variant = if (slimModel) "slim" else "classic"
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("variant", variant)
                .addFormDataPart(
                    "file",
                    "skin.png",
                    pngBytes.toRequestBody("image/png".toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url(SKINS_URL)
                .header("Authorization", "Bearer $mcAccessToken")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Skin upload failed (${resp.code}): ${resp.body?.string().orEmpty()}")
                }
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Failed to upload skin", it) }
        )
    }

    suspend fun setSkinByUrl(
        mcAccessToken: String,
        skinUrl: String,
        slimModel: Boolean
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("variant", if (slimModel) "slim" else "classic")
                put("url", skinUrl)
            }.toString()
            val req = Request.Builder()
                .url(SKINS_URL)
                .header("Authorization", "Bearer $mcAccessToken")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Skin URL update failed (${resp.code}): ${resp.body?.string().orEmpty()}")
                }
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Failed to update skin", it) }
        )
    }

    suspend fun setActiveCape(mcAccessToken: String, capeId: String?): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(ACTIVE_CAPE_URL)
                .header("Authorization", "Bearer $mcAccessToken")
            val req = if (capeId.isNullOrBlank()) {
                builder.delete().build()
            } else {
                val payload = buildJsonObject { put("capeId", capeId) }.toString()
                builder.put(payload.toRequestBody(jsonMediaType)).build()
            }
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Cape update failed (${resp.code}): ${resp.body?.string().orEmpty()}")
                }
            }
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Failed to update cape", it) }
        )
    }

    companion object {
        private const val PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"
        private const val SKINS_URL = "https://api.minecraftservices.com/minecraft/profile/skins"
        private const val ACTIVE_CAPE_URL = "https://api.minecraftservices.com/minecraft/profile/capes/active"
    }
}
