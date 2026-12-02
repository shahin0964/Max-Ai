package com.max.ai.auth

import android.net.Uri

/**
 * Google OAuth 2.0 PKCE configuration for Max Ai (com.max.ai).
 *
 * Replace [CLIENT_ID] with your Android OAuth 2.0 Client ID from Google Cloud Console
 * (APIs & Services -> Credentials -> Create Credentials -> OAuth client ID -> Android,
 * package name: com.max.ai). No client secret or API key is needed for PKCE on Android.
 */
object GoogleOAuthConfig {
    const val CLIENT_ID = "969794629738-tn4vls6t912d53d56euovncid7cak4et.apps.googleusercontent.com"

    val AUTH_ENDPOINT: Uri = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth")
    val TOKEN_ENDPOINT: Uri = Uri.parse("https://oauth2.googleapis.com/token")
    val REDIRECT_URI: Uri = Uri.parse("com.max.ai:/oauth2redirect")
    const val USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"

    val SCOPES = listOf(
        "openid",
        "email",
        "profile",
        "https://www.googleapis.com/auth/generative-language.retriever"
    )

    val isConfigured: Boolean
        get() = CLIENT_ID.isNotBlank() && !CLIENT_ID.startsWith("YOUR_GOOGLE_")
}
