package com.max.ai.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.resume

class AuthRepository(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    private val authService = AuthorizationService(context)

    private val encryptedPrefs by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "max_ai_secure_auth",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private var currentAuthState: AuthState = loadAuthState()

    private val _authStatus = MutableStateFlow<AuthStatus>(buildInitialStatus())
    val authStatus: StateFlow<AuthStatus> = _authStatus.asStateFlow()

    fun createSignInIntent(): Intent? {
        if (!GoogleOAuthConfig.isConfigured) {
            _authStatus.value = AuthStatus.Error(
                "Set your Google Android OAuth Client ID in GoogleOAuthConfig.kt first."
            )
            return null
        }

        _authStatus.value = AuthStatus.SigningIn
        val serviceConfig = AuthorizationServiceConfiguration(
            GoogleOAuthConfig.AUTH_ENDPOINT,
            GoogleOAuthConfig.TOKEN_ENDPOINT
        )

        val request = AuthorizationRequest.Builder(
            serviceConfig,
            GoogleOAuthConfig.CLIENT_ID,
            ResponseTypeValues.CODE,
            GoogleOAuthConfig.REDIRECT_URI
        )
            .setScopes(GoogleOAuthConfig.SCOPES)
            .build()

        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()

        return authService.getAuthorizationRequestIntent(request, customTabsIntent)
    }

    suspend fun handleSignInResult(intent: Intent?) {
        if (intent == null) {
            _authStatus.value = buildInitialStatus()
            return
        }

        val response = AuthorizationResponse.fromIntent(intent)
        val exception = AuthorizationException.fromIntent(intent)
        currentAuthState.update(response, exception)
        persistAuthState()

        if (response == null) {
            _authStatus.value = AuthStatus.Error(
                exception?.errorDescription ?: "Google sign-in was cancelled."
            )
            return
        }

        val tokenSuccess = exchangeCodeForToken(response)
        if (!tokenSuccess) return

        val profile = fetchUserProfile()
        if (profile != null) {
            saveProfile(profile)
            _authStatus.value = AuthStatus.Ready(
                profile = profile,
                tokenExpiresAtMillis = currentAuthState.accessTokenExpirationTime
            )
        } else {
            _authStatus.value = AuthStatus.Error("Signed in, but failed to load Google profile.")
        }
    }

    suspend fun getFreshAccessToken(): String? {
        if (!currentAuthState.isAuthorized) return null
        return suspendCancellableCoroutine { continuation ->
            currentAuthState.performActionWithFreshTokens(authService) { accessToken, _, ex ->
                if (ex != null || accessToken == null) {
                    continuation.resume(null)
                } else {
                    persistAuthState()
                    continuation.resume(accessToken)
                }
            }
        }
    }

    fun signOut() {
        currentAuthState = AuthState()
        encryptedPrefs.edit().clear().apply()
        _authStatus.value = AuthStatus.SignedOut
    }

    fun dispose() {
        authService.dispose()
    }

    private suspend fun exchangeCodeForToken(response: AuthorizationResponse): Boolean =
        suspendCancellableCoroutine { continuation ->
            authService.performTokenRequest(response.createTokenExchangeRequest()) { tokenResp, ex ->
                currentAuthState.update(tokenResp, ex)
                persistAuthState()
                if (tokenResp != null) {
                    continuation.resume(true)
                } else {
                    _authStatus.value = AuthStatus.Error(
                        ex?.errorDescription ?: "Token exchange failed."
                    )
                    continuation.resume(false)
                }
            }
        }

    private suspend fun fetchUserProfile(): UserProfile? = withContext(Dispatchers.IO) {
        val token = getFreshAccessToken() ?: return@withContext null
        val request = Request.Builder()
            .url(GoogleOAuthConfig.USERINFO_URL)
            .header("Authorization", "Bearer $token")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val json = Json.parseToJsonElement(body).jsonObject
                UserProfile(
                    name = json["name"]?.jsonPrimitive?.content ?: "Google User",
                    email = json["email"]?.jsonPrimitive?.content ?: "",
                    pictureUrl = json["picture"]?.jsonPrimitive?.content
                )
            }
        }.getOrNull()
    }

    private fun buildInitialStatus(): AuthStatus {
        val profile = loadProfile()
        return if (currentAuthState.isAuthorized && profile != null) {
            AuthStatus.Ready(
                profile = profile,
                tokenExpiresAtMillis = currentAuthState.accessTokenExpirationTime
            )
        } else {
            AuthStatus.SignedOut
        }
    }

    private fun persistAuthState() {
        encryptedPrefs.edit()
            .putString(KEY_AUTH_STATE, currentAuthState.jsonSerializeString())
            .apply()
    }

    private fun loadAuthState(): AuthState {
        val raw = encryptedPrefs.getString(KEY_AUTH_STATE, null) ?: return AuthState()
        return runCatching { AuthState.jsonDeserialize(raw) }.getOrElse { AuthState() }
    }

    private fun saveProfile(profile: UserProfile) {
        encryptedPrefs.edit()
            .putString(KEY_USER_NAME, profile.name)
            .putString(KEY_USER_EMAIL, profile.email)
            .putString(KEY_USER_PIC, profile.pictureUrl)
            .apply()
    }

    private fun loadProfile(): UserProfile? {
        val name = encryptedPrefs.getString(KEY_USER_NAME, null) ?: return null
        val email = encryptedPrefs.getString(KEY_USER_EMAIL, null) ?: return null
        val pic = encryptedPrefs.getString(KEY_USER_PIC, null)
        return UserProfile(name = name, email = email, pictureUrl = pic)
    }

    private companion object {
        const val KEY_AUTH_STATE = "auth_state_json"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_USER_PIC = "user_pic"
    }
}
