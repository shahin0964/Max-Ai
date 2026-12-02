package com.max.ai.auth

data class UserProfile(
    val name: String,
    val email: String,
    val pictureUrl: String? = null
)

sealed interface AuthStatus {
    data object SignedOut : AuthStatus
    data object SigningIn : AuthStatus
    data class Ready(
        val profile: UserProfile,
        val tokenExpiresAtMillis: Long?
    ) : AuthStatus

    data class Error(val message: String) : AuthStatus
}
