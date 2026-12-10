package dev.vertexlauncher.auth.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vertexlauncher.auth.model.AuthSessionTokens
import dev.vertexlauncher.core.model.LauncherAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureAccountStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "vertex_secure_accounts",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _accountsFlow = MutableStateFlow<List<LauncherAccount>>(emptyList())
    val accountsFlow: Flow<List<LauncherAccount>> = _accountsFlow.asStateFlow()

    init {
        _accountsFlow.value = readAccountsLocked()
    }

    @Synchronized
    fun getAccounts(): List<LauncherAccount> = _accountsFlow.value

    @Synchronized
    fun saveAccount(account: LauncherAccount, tokens: AuthSessionTokens?) {
        val current = readAccountsLocked().toMutableList()
        val updatedList = current.map { it.copy(isActive = if (account.isActive) false else it.isActive) }
            .filterNot { it.uuid == account.uuid }
            .toMutableList()
        updatedList.add(0, account)

        prefs.edit().apply {
            putString(KEY_ACCOUNTS, json.encodeToString(updatedList))
            if (tokens != null) {
                putString(tokenKey(account.uuid), json.encodeToString(tokens))
            }
        }.apply()

        _accountsFlow.value = updatedList
    }

    @Synchronized
    fun setActiveAccount(uuid: String) {
        val updated = readAccountsLocked().map {
            it.copy(
                isActive = it.uuid == uuid,
                lastUsedEpochMs = if (it.uuid == uuid) System.currentTimeMillis() else it.lastUsedEpochMs
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS, json.encodeToString(updated)).apply()
        _accountsFlow.value = updated
    }

    @Synchronized
    fun getTokens(uuid: String): AuthSessionTokens? {
        val raw = prefs.getString(tokenKey(uuid), null) ?: return null
        return runCatching { json.decodeFromString<AuthSessionTokens>(raw) }.getOrNull()
    }

    @Synchronized
    fun saveTokens(tokens: AuthSessionTokens) {
        prefs.edit().putString(tokenKey(tokens.uuid), json.encodeToString(tokens)).apply()
    }

    @Synchronized
    fun removeAccount(uuid: String) {
        val remaining = readAccountsLocked().filterNot { it.uuid == uuid }.toMutableList()
        if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
            remaining[0] = remaining[0].copy(isActive = true)
        }
        prefs.edit()
            .putString(KEY_ACCOUNTS, json.encodeToString(remaining))
            .remove(tokenKey(uuid))
            .apply()
        _accountsFlow.value = remaining
    }

    private fun readAccountsLocked(): List<LauncherAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<LauncherAccount>>(raw) }.getOrDefault(emptyList())
    }

    private fun tokenKey(uuid: String): String = "tokens_$uuid"

    companion object {
        private const val KEY_ACCOUNTS = "accounts_json"
    }
}
