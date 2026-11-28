package com.example.github

import android.content.Context
import com.example.authentication.SecretVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Manages GitHub authentication (PAT or OAuth Device Flow) securely via Android Keystore.
 * Tokens are stored exclusively inside [SecretVault] and never exposed to conversation logs or LLM prompts.
 */
class GitHubAuthManager(
    context: Context,
    private val vault: SecretVault
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _authState = MutableStateFlow(loadInitialAuthState())
    val authState: StateFlow<GitHubAuthState> = _authState.asStateFlow()

    private fun loadInitialAuthState(): GitHubAuthState {
        val token = vault.getSecret(KEY_GITHUB_TOKEN)
        val login = prefs.getString(KEY_LOGIN, null)
        if (!token.isNullOrBlank() && !login.isNullOrBlank()) {
            return GitHubAuthState.Authenticated(
                login = login,
                displayName = prefs.getString(KEY_DISPLAY_NAME, login) ?: login,
                scopeSummary = prefs.getString(KEY_SCOPE_SUMMARY, "read:user") ?: "read:user",
                authMethod = prefs.getString(KEY_AUTH_METHOD, "PAT") ?: "PAT"
            )
        }
        return GitHubAuthState.SignedOut
    }

    internal fun getTokenForTransport(): String? = vault.getSecret(KEY_GITHUB_TOKEN)?.takeIf { it.isNotBlank() }

    suspend fun signInWithToken(rawToken: String): Result<GitHubAuthState.Authenticated> =
        withContext(Dispatchers.IO) {
            val token = rawToken.trim()
            if (token.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("GitHub token cannot be empty."))
            }
            verifyAndPersistToken(token, authMethod = "Personal Access Token")
        }

    suspend fun startOAuthDeviceFlow(clientId: String, requestWriteScope: Boolean): Result<GitHubAuthState.DeviceFlowPending> =
        withContext(Dispatchers.IO) {
            val cleanClientId = clientId.trim()
            if (cleanClientId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("GitHub OAuth App Client ID is required for Device Flow."))
            }
            val scope = if (requestWriteScope) "repo read:user" else "public_repo read:user"
            val form = FormBody.Builder()
                .add("client_id", cleanClientId)
                .add("scope", scope)
                .build()
            val req = Request.Builder()
                .url("https://github.com/login/device/code")
                .header("Accept", "application/json")
                .post(form)
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("GitHub Device Flow error HTTP ${resp.code}: $body")
                    }
                    val obj = json.parseToJsonElement(body).jsonObject
                    val deviceCode = obj["device_code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val userCode = obj["user_code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val verificationUri = obj["verification_uri"]?.jsonPrimitive?.contentOrNull
                        ?: "https://github.com/login/device"
                    val interval = obj["interval"]?.jsonPrimitive?.intOrNull ?: 5
                    if (deviceCode.isBlank() || userCode.isBlank()) {
                        error("Unexpected response from GitHub Device Flow.")
                    }
                    val pending = GitHubAuthState.DeviceFlowPending(
                        clientId = cleanClientId,
                        deviceCode = deviceCode,
                        userCode = userCode,
                        verificationUri = verificationUri,
                        intervalSeconds = interval.coerceIn(5, 30)
                    )
                    _authState.value = pending
                    pending
                }
            }
        }

    suspend fun pollOAuthDeviceToken(pending: GitHubAuthState.DeviceFlowPending): Result<GitHubAuthState.Authenticated> =
        withContext(Dispatchers.IO) {
            val form = FormBody.Builder()
                .add("client_id", pending.clientId)
                .add("device_code", pending.deviceCode)
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .build()
            val req = Request.Builder()
                .url("https://github.com/login/oauth/access_token")
                .header("Accept", "application/json")
                .post(form)
                .build()

            val tokenResult = runCatching {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val obj = json.parseToJsonElement(body).jsonObject
                    val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull
                    if (!accessToken.isNullOrBlank()) {
                        accessToken
                    } else {
                        val err = obj["error"]?.jsonPrimitive?.contentOrNull ?: "authorization_pending"
                        val desc = obj["error_description"]?.jsonPrimitive?.contentOrNull ?: err
                        error(desc)
                    }
                }
            }
            val token = tokenResult.getOrElse { return@withContext Result.failure(it) }
            verifyAndPersistToken(token, authMethod = "OAuth Device Flow")
        }

    private fun verifyAndPersistToken(token: String, authMethod: String): Result<GitHubAuthState.Authenticated> {
        return runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/user")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("GitHub rejected credentials (HTTP ${resp.code}).")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val login = obj["login"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: error("GitHub user login missing from response.")
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: login
                val scopes = resp.header("X-OAuth-Scopes")?.takeIf { it.isNotBlank() }
                    ?: "fine-grained / scoped"

                vault.putSecret(KEY_GITHUB_TOKEN, token)
                prefs.edit()
                    .putString(KEY_LOGIN, login)
                    .putString(KEY_DISPLAY_NAME, name)
                    .putString(KEY_SCOPE_SUMMARY, scopes)
                    .putString(KEY_AUTH_METHOD, authMethod)
                    .apply()

                val auth = GitHubAuthState.Authenticated(
                    login = login,
                    displayName = name,
                    scopeSummary = scopes,
                    authMethod = authMethod
                )
                _authState.value = auth
                auth
            }
        }
    }

    fun signOut() {
        vault.removeSecret(KEY_GITHUB_TOKEN)
        prefs.edit().clear().apply()
        _authState.value = GitHubAuthState.SignedOut
    }

    companion object {
        private const val PREFS_NAME = "agent_studio_github_prefs"
        private const val KEY_GITHUB_TOKEN = "github_access_token"
        private const val KEY_LOGIN = "github_login"
        private const val KEY_DISPLAY_NAME = "github_display_name"
        private const val KEY_SCOPE_SUMMARY = "github_scope_summary"
        private const val KEY_AUTH_METHOD = "github_auth_method"
    }
}
