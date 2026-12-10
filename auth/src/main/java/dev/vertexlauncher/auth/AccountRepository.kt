package dev.vertexlauncher.auth

import dev.vertexlauncher.auth.model.AuthSessionTokens
import dev.vertexlauncher.auth.model.DeviceCodeChallenge
import dev.vertexlauncher.auth.model.PkceRequest
import dev.vertexlauncher.auth.service.MicrosoftAuthService
import dev.vertexlauncher.auth.service.MinecraftProfileService
import dev.vertexlauncher.auth.storage.SecureAccountStorage
import dev.vertexlauncher.core.model.AccountType
import dev.vertexlauncher.core.model.AppResult
import dev.vertexlauncher.core.model.LauncherAccount
import dev.vertexlauncher.core.model.MinecraftCape
import dev.vertexlauncher.core.prefs.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class LaunchAuthCredentials(
    val username: String,
    val uuid: String,
    val accessToken: String,
    val userType: String,
    val xuid: String,
    val demoMode: Boolean
)

@Singleton
class AccountRepository @Inject constructor(
    private val storage: SecureAccountStorage,
    private val msAuth: MicrosoftAuthService,
    private val profileService: MinecraftProfileService,
    private val settingsRepository: SettingsRepository
) {
    val accountsFlow: Flow<List<LauncherAccount>> = storage.accountsFlow

    val activeAccountFlow: Flow<LauncherAccount?> = storage.accountsFlow.map { accounts ->
        accounts.firstOrNull { it.isActive } ?: accounts.firstOrNull()
    }

    fun getActiveAccount(): LauncherAccount? =
        storage.getAccounts().firstOrNull { it.isActive } ?: storage.getAccounts().firstOrNull()

    suspend fun startDeviceCodeLogin(): AppResult<DeviceCodeChallenge> {
        val clientId = settingsRepository.currentSettings().msClientId
        return msAuth.requestDeviceCode(clientId)
    }

    suspend fun completeDeviceCodeLogin(challenge: DeviceCodeChallenge): AppResult<LauncherAccount> {
        val clientId = settingsRepository.currentSettings().msClientId
        return when (val result = msAuth.pollDeviceCodeAndSignIn(clientId, challenge)) {
            is AppResult.Success -> {
                storage.saveAccount(result.data.account, result.data.tokens)
                AppResult.Success(result.data.account)
            }
            is AppResult.Error -> result
        }
    }

    suspend fun createBrowserPkceLogin(): PkceRequest {
        val clientId = settingsRepository.currentSettings().msClientId
        return msAuth.buildBrowserPkceRequest(clientId)
    }

    suspend fun completeBrowserPkceLogin(code: String, pkce: PkceRequest): AppResult<LauncherAccount> {
        val clientId = settingsRepository.currentSettings().msClientId
        return when (val result = msAuth.exchangeBrowserCode(clientId, code, pkce)) {
            is AppResult.Success -> {
                storage.saveAccount(result.data.account, result.data.tokens)
                AppResult.Success(result.data.account)
            }
            is AppResult.Error -> result
        }
    }

    /**
     * Adds an official Demo Mode profile. Per Minecraft EULA, Demo accounts always launch with
     * the `--demo` flag and cannot authenticate to online-mode multiplayer servers.
     */
    fun addDemoAccount(displayName: String = "DemoPlayer"): LauncherAccount {
        val demoAccount = LauncherAccount(
            uuid = UUID.nameUUIDFromBytes("DemoPlayer:$displayName".toByteArray()).toString(),
            username = displayName.filter { it.isLetterOrDigit() || it == '_' }.take(16).ifEmpty { "DemoPlayer" },
            type = AccountType.DEMO,
            ownsGame = false,
            isActive = true
        )
        storage.saveAccount(demoAccount, tokens = null)
        return demoAccount
    }

    fun selectAccount(uuid: String) {
        storage.setActiveAccount(uuid)
    }

    fun removeAccount(uuid: String) {
        storage.removeAccount(uuid)
    }

    suspend fun resolveLaunchCredentials(
        requireMultiplayer: Boolean
    ): AppResult<LaunchAuthCredentials> {
        val account = getActiveAccount()
            ?: return AppResult.Error("No account selected. Sign in with your Microsoft account or add Demo Mode.")

        if (account.type == AccountType.DEMO || !account.ownsGame) {
            if (requireMultiplayer) {
                return AppResult.Error(
                    "Online multiplayer requires a verified Microsoft account that owns Minecraft: Java Edition."
                )
            }
            return AppResult.Success(
                LaunchAuthCredentials(
                    username = account.username,
                    uuid = account.uuid,
                    accessToken = "0",
                    userType = "legacy",
                    xuid = "",
                    demoMode = true
                )
            )
        }

        val tokens = ensureFreshTokens(account.uuid)
        return when (tokens) {
            is AppResult.Success -> AppResult.Success(
                LaunchAuthCredentials(
                    username = account.username,
                    uuid = account.uuid,
                    accessToken = tokens.data.mcAccessToken,
                    userType = "msa",
                    xuid = tokens.data.xuid,
                    demoMode = false
                )
            )
            is AppResult.Error -> tokens
        }
    }

    suspend fun uploadSkin(pngBytes: ByteArray, slimModel: Boolean): AppResult<LauncherAccount> {
        val account = getActiveAccount()
            ?: return AppResult.Error("Sign in with a Microsoft account to change your skin.")
        if (account.type != AccountType.MICROSOFT) {
            return AppResult.Error("Skin changes require a verified Microsoft account.")
        }
        val tokens = when (val res = ensureFreshTokens(account.uuid)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> return res
        }
        return when (val upload = profileService.uploadSkinPng(tokens.mcAccessToken, pngBytes, slimModel)) {
            is AppResult.Success -> refreshProfile(account, tokens)
            is AppResult.Error -> upload
        }
    }

    suspend fun setCape(capeId: String?): AppResult<LauncherAccount> {
        val account = getActiveAccount()
            ?: return AppResult.Error("Sign in with a Microsoft account to manage capes.")
        if (account.type != AccountType.MICROSOFT) {
            return AppResult.Error("Capes require a verified Microsoft account.")
        }
        val tokens = when (val res = ensureFreshTokens(account.uuid)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> return res
        }
        return when (val capeRes = profileService.setActiveCape(tokens.mcAccessToken, capeId)) {
            is AppResult.Success -> refreshProfile(account, tokens)
            is AppResult.Error -> capeRes
        }
    }

    private suspend fun ensureFreshTokens(uuid: String): AppResult<AuthSessionTokens> {
        val stored = storage.getTokens(uuid)
            ?: return AppResult.Error("Session tokens missing. Please sign in again.")
        if (!stored.isMinecraftTokenExpired()) {
            return AppResult.Success(stored)
        }
        val clientId = settingsRepository.currentSettings().msClientId
        return when (val refreshed = msAuth.refreshSession(clientId, stored.msRefreshToken)) {
            is AppResult.Success -> {
                storage.saveAccount(refreshed.data.account, refreshed.data.tokens)
                AppResult.Success(refreshed.data.tokens)
            }
            is AppResult.Error -> AppResult.Error(
                "Microsoft token expired and could not be refreshed: ${refreshed.message}",
                refreshed.cause
            )
        }
    }

    private suspend fun refreshProfile(
        existing: LauncherAccount,
        tokens: AuthSessionTokens
    ): AppResult<LauncherAccount> {
        return when (val profileRes = profileService.fetchProfile(tokens.mcAccessToken)) {
            is AppResult.Success -> {
                val p = profileRes.data
                val activeSkin = p.skins.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
                    ?: p.skins.firstOrNull()
                val activeCape = p.capes.firstOrNull { it.state.equals("ACTIVE", ignoreCase = true) }
                val updated = existing.copy(
                    username = p.name,
                    skinUrl = activeSkin?.url,
                    skinVariant = activeSkin?.variant ?: "CLASSIC",
                    activeCapeId = activeCape?.id,
                    capes = p.capes.map { MinecraftCape(it.id, it.state, it.url, it.alias) }
                )
                storage.saveAccount(updated, tokens)
                AppResult.Success(updated)
            }
            is AppResult.Error -> profileRes
        }
    }
}
