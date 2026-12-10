package dev.vertexlauncher.auth.service

import android.net.Uri
import android.util.Base64
import dev.vertexlauncher.auth.model.AuthSessionTokens
import dev.vertexlauncher.auth.model.DeviceCodeChallenge
import dev.vertexlauncher.auth.model.McEntitlementsResponse
import dev.vertexlauncher.auth.model.McProfileResponse
import dev.vertexlauncher.auth.model.McXboxLoginRequest
import dev.vertexlauncher.auth.model.McXboxLoginResponse
import dev.vertexlauncher.auth.model.MsTokenResponse
import dev.vertexlauncher.auth.model.PkceRequest
import dev.vertexlauncher.auth.model.XboxAuthResponse
import dev.vertexlauncher.auth.model.XblAuthProperties
import dev.vertexlauncher.auth.model.XblAuthRequest
import dev.vertexlauncher.auth.model.XstsAuthProperties
import dev.vertexlauncher.auth.model.XstsAuthRequest
import dev.vertexlauncher.core.model.AccountType
import dev.vertexlauncher.core.model.AppResult
import dev.vertexlauncher.core.model.LauncherAccount
import dev.vertexlauncher.core.model.MinecraftCape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

data class AuthenticatedBundle(
    val account: LauncherAccount,
    val tokens: AuthSessionTokens
)

@Singleton
class MicrosoftAuthService @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun requestDeviceCode(clientId: String): AppResult<DeviceCodeChallenge> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", SCOPE)
                .build()
            val request = Request.Builder()
                .url(MS_DEVICE_CODE_URL)
                .post(body)
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Microsoft device-code request failed (${resp.code}): $text")
                }
                json.decodeFromString<DeviceCodeChallenge>(text)
            }
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Failed to start Microsoft sign-in", it) }
        )
    }

    suspend fun pollDeviceCodeAndSignIn(
        clientId: String,
        challenge: DeviceCodeChallenge
    ): AppResult<AuthenticatedBundle> = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + (challenge.expiresInSec * 1000L)
        var intervalMs = (challenge.intervalSec.coerceAtLeast(3)) * 1000L

        while (System.currentTimeMillis() < deadline) {
            delay(intervalMs)
            val body = FormBody.Builder()
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .add("client_id", clientId)
                .add("device_code", challenge.deviceCode)
                .build()
            val request = Request.Builder()
                .url(MS_TOKEN_URL)
                .post(body)
                .build()

            val tokenResp = runCatching {
                httpClient.newCall(request).execute().use { resp ->
                    json.decodeFromString<MsTokenResponse>(resp.body?.string().orEmpty())
                }
            }.getOrElse { ex ->
                return@withContext AppResult.Error("Network error while polling sign-in: ${ex.message}", ex)
            }

            when (tokenResp.error) {
                null -> {
                    if (tokenResp.accessToken.isNotBlank()) {
                        return@withContext completeMinecraftChain(tokenResp)
                    }
                }
                "authorization_pending" -> continue
                "slow_down" -> intervalMs += 2500L
                "authorization_declined" -> return@withContext AppResult.Error("Sign-in was declined on Microsoft.")
                "expired_token" -> return@withContext AppResult.Error("Sign-in code expired. Please request a new code.")
                else -> return@withContext AppResult.Error(
                    tokenResp.errorDescription ?: "Microsoft OAuth error: ${tokenResp.error}"
                )
            }
        }
        AppResult.Error("Microsoft sign-in timed out. Please try again.")
    }

    fun buildBrowserPkceRequest(
        clientId: String,
        redirectUri: String = "vertexlauncher://auth/callback"
    ): PkceRequest {
        val randomBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(randomBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val stateBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val state = Base64.encodeToString(stateBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val uri = Uri.parse(MS_AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_mode", "query")
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()

        return PkceRequest(
            authUrl = uri.toString(),
            codeVerifier = verifier,
            state = state,
            redirectUri = redirectUri
        )
    }

    suspend fun exchangeBrowserCode(
        clientId: String,
        code: String,
        pkce: PkceRequest
    ): AppResult<AuthenticatedBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", pkce.redirectUri)
                .add("code_verifier", pkce.codeVerifier)
                .add("scope", SCOPE)
                .build()
            val request = Request.Builder().url(MS_TOKEN_URL).post(body).build()
            httpClient.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val parsed = json.decodeFromString<MsTokenResponse>(text)
                if (!resp.isSuccessful || parsed.accessToken.isBlank()) {
                    error(parsed.errorDescription ?: "Authorization code exchange failed (${resp.code})")
                }
                parsed
            }
        }.fold(
            onSuccess = { completeMinecraftChain(it) },
            onFailure = { AppResult.Error(it.message ?: "Browser login failed", it) }
        )
    }

    suspend fun refreshSession(clientId: String, refreshToken: String): AppResult<AuthenticatedBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = FormBody.Builder()
                    .add("client_id", clientId)
                    .add("grant_type", "refresh_token")
                    .add("refresh_token", refreshToken)
                    .add("scope", SCOPE)
                    .build()
                val request = Request.Builder().url(MS_TOKEN_URL).post(body).build()
                httpClient.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    val parsed = json.decodeFromString<MsTokenResponse>(text)
                    if (!resp.isSuccessful || parsed.accessToken.isBlank()) {
                        error(parsed.errorDescription ?: "Session refresh failed (${resp.code})")
                    }
                    parsed
                }
            }.fold(
                onSuccess = { completeMinecraftChain(it) },
                onFailure = { AppResult.Error(it.message ?: "Failed to refresh Microsoft session", it) }
            )
        }

    private suspend fun completeMinecraftChain(msTokens: MsTokenResponse): AppResult<AuthenticatedBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                // 1. Authenticate with Xbox Live (XBL)
                val xblPayload = json.encodeToString(
                    XblAuthRequest(
                        properties = XblAuthProperties(rpsTicket = "d=${msTokens.accessToken}")
                    )
                )
                val xblResp = postJson<XboxAuthResponse>(XBL_AUTH_URL, xblPayload)
                val uhs = xblResp.displayClaims?.xui?.firstOrNull()?.uhs
                    ?: error("Xbox Live response missing user hash (uhs).")
                if (xblResp.token.isBlank()) error("Xbox Live did not return a token.")

                // 2. Authorize XSTS for Minecraft Services
                val xstsPayload = json.encodeToString(
                    XstsAuthRequest(
                        properties = XstsAuthProperties(userTokens = listOf(xblResp.token))
                    )
                )
                val xstsResp = postJson<XboxAuthResponse>(XSTS_AUTH_URL, xstsPayload, allowNon2xxParse = true)
                if (xstsResp.xErr != null) {
                    error(mapXstsError(xstsResp.xErr))
                }
                val xstsToken = xstsResp.token.ifBlank { error("XSTS token missing.") }
                val xuid = xstsResp.displayClaims?.xui?.firstOrNull()?.xid.orEmpty()

                // 3. Exchange XSTS token for Minecraft Services bearer token
                val mcLoginPayload = json.encodeToString(
                    McXboxLoginRequest(identityToken = "XBL3.0 x=$uhs;$xstsToken")
                )
                val mcLogin = postJson<McXboxLoginResponse>(MC_LOGIN_XBOX_URL, mcLoginPayload)

                // 4. Verify Minecraft: Java Edition ownership
                val ownsGame = verifyGameOwnership(mcLogin.accessToken)
                if (!ownsGame) {
                    error(
                        "This Microsoft account does not own Minecraft: Java Edition. " +
                            "Purchase the game on minecraft.net or launch in official Demo Mode."
                    )
                }

                // 5. Fetch Minecraft Profile (UUID, username, skins, capes)
                val profile = fetchProfile(mcLogin.accessToken)
                val formattedUuid = formatUuid(profile.id)
                val activeSkin = profile.skins.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
                    ?: profile.skins.firstOrNull()
                val activeCape = profile.capes.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }

                val account = LauncherAccount(
                    uuid = formattedUuid,
                    username = profile.name,
                    type = AccountType.MICROSOFT,
                    ownsGame = true,
                    skinUrl = activeSkin?.url,
                    skinVariant = activeSkin?.variant ?: "CLASSIC",
                    activeCapeId = activeCape?.id,
                    capes = profile.capes.map {
                        MinecraftCape(id = it.id, state = it.state, url = it.url, alias = it.alias)
                    },
                    isActive = true,
                    lastUsedEpochMs = now
                )
                val tokens = AuthSessionTokens(
                    uuid = formattedUuid,
                    msAccessToken = msTokens.accessToken,
                    msRefreshToken = msTokens.refreshToken,
                    msExpiresAtMs = now + (msTokens.expiresInSec * 1000L),
                    mcAccessToken = mcLogin.accessToken,
                    mcExpiresAtMs = now + (mcLogin.expiresInSec * 1000L),
                    xuid = xuid
                )
                AuthenticatedBundle(account = account, tokens = tokens)
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Error(it.message ?: "Minecraft authentication chain failed", it) }
            )
        }

    private fun verifyGameOwnership(mcAccessToken: String): Boolean {
        val request = Request.Builder()
            .url(MC_ENTITLEMENTS_URL)
            .header("Authorization", "Bearer $mcAccessToken")
            .get()
            .build()
        return httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val parsed = json.decodeFromString<McEntitlementsResponse>(resp.body?.string().orEmpty())
            parsed.items.any { it.name == "product_minecraft" || it.name == "game_minecraft" }
        }
    }

    private fun fetchProfile(mcAccessToken: String): McProfileResponse {
        val request = Request.Builder()
            .url(MC_PROFILE_URL)
            .header("Authorization", "Bearer $mcAccessToken")
            .get()
            .build()
        return httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Failed to fetch Minecraft profile (${resp.code}): $body")
            }
            json.decodeFromString(body)
        }
    }

    private inline fun <reified T> postJson(
        url: String,
        payload: String,
        allowNon2xxParse: Boolean = false
    ): T {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && !allowNon2xxParse) {
                error("HTTP ${resp.code} from $url: $body")
            }
            json.decodeFromString(body)
        }
    }

    private fun mapXstsError(xErr: Long): String = when (xErr) {
        2148916233L -> "This Microsoft account has no Xbox profile. Sign in at xbox.com once to create a Gamertag."
        2148916235L -> "Xbox Live is not available in your country/region."
        2148916236L, 2148916237L -> "Adult verification is required on your Xbox Live account."
        2148916238L -> "Child accounts must be added to a Microsoft Family group by an adult before signing in."
        else -> "Xbox XSTS authorization failed (XErr $xErr)."
    }

    private fun formatUuid(raw: String): String {
        val clean = raw.replace("-", "")
        if (clean.length != 32) return raw
        return "${clean.substring(0, 8)}-${clean.substring(8, 12)}-${clean.substring(12, 16)}-${clean.substring(16, 20)}-${clean.substring(20)}"
    }

    companion object {
        private const val SCOPE = "XboxLive.signin offline_access"
        private const val MS_DEVICE_CODE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
        private const val MS_AUTHORIZE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize"
        private const val MS_TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
        private const val XBL_AUTH_URL = "https://user.auth.tile.xboxlive.com/user/authenticate"
        private const val XSTS_AUTH_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
        private const val MC_LOGIN_XBOX_URL = "https://api.minecraftservices.com/authentication/login_with_xbox"
        private const val MC_ENTITLEMENTS_URL = "https://api.minecraftservices.com/entitlements/mcstore"
        private const val MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"
    }
}
