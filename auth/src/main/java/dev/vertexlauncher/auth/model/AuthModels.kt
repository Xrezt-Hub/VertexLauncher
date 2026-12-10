package dev.vertexlauncher.auth.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DeviceCodeChallenge(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresInSec: Int = 900,
    @SerialName("interval") val intervalSec: Int = 5,
    val message: String = ""
)

@Serializable
data class MsTokenResponse(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresInSec: Long = 3600L,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null
)

@Serializable
data class AuthSessionTokens(
    val uuid: String,
    val msAccessToken: String,
    val msRefreshToken: String,
    val msExpiresAtMs: Long,
    val mcAccessToken: String,
    val mcExpiresAtMs: Long,
    val xuid: String = ""
) {
    fun isMinecraftTokenExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs >= (mcExpiresAtMs - 120_000L)
}

@Serializable
internal data class XblAuthRequest(
    @SerialName("Properties") val properties: XblAuthProperties,
    @SerialName("RelyingParty") val relyingParty: String = "http://auth.xboxlive.com",
    @SerialName("TokenType") val tokenType: String = "JWT"
)

@Serializable
internal data class XblAuthProperties(
    @SerialName("AuthMethod") val authMethod: String = "RPS",
    @SerialName("SiteName") val siteName: String = "user.auth.tile.xboxlive.com",
    @SerialName("RpsTicket") val rpsTicket: String
)

@Serializable
internal data class XstsAuthRequest(
    @SerialName("Properties") val properties: XstsAuthProperties,
    @SerialName("RelyingParty") val relyingParty: String = "rp://api.minecraftservices.com/",
    @SerialName("TokenType") val tokenType: String = "JWT"
)

@Serializable
internal data class XstsAuthProperties(
    @SerialName("SandboxId") val sandboxId: String = "RETAIL",
    @SerialName("UserTokens") val userTokens: List<String>
)

@Serializable
internal data class XboxAuthResponse(
    @SerialName("Token") val token: String = "",
    @SerialName("DisplayClaims") val displayClaims: XboxDisplayClaims? = null,
    @SerialName("XErr") val xErr: Long? = null,
    @SerialName("Message") val message: String? = null
)

@Serializable
internal data class XboxDisplayClaims(
    val xui: List<XboxXuiClaim> = emptyList()
)

@Serializable
internal data class XboxXuiClaim(
    val uhs: String = "",
    val xid: String = ""
)

@Serializable
internal data class McXboxLoginRequest(
    val identityToken: String
)

@Serializable
internal data class McXboxLoginResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresInSec: Long = 86400L,
    val username: String = ""
)

@Serializable
internal data class McEntitlementsResponse(
    val items: List<McEntitlementItem> = emptyList()
)

@Serializable
internal data class McEntitlementItem(
    val name: String = ""
)

@Serializable
data class McProfileResponse(
    val id: String,
    val name: String,
    val skins: List<McSkinDto> = emptyList(),
    val capes: List<McCapeDto> = emptyList()
)

@Serializable
data class McSkinDto(
    val id: String = "",
    val state: String = "",
    val url: String = "",
    val variant: String = "CLASSIC"
)

@Serializable
data class McCapeDto(
    val id: String = "",
    val state: String = "",
    val url: String = "",
    val alias: String = ""
)

data class PkceRequest(
    val authUrl: String,
    val codeVerifier: String,
    val state: String,
    val redirectUri: String
)
