package com.max.ai.auth

sealed interface AuthStatus {
    data object SignedOut : AuthStatus
    data object SigningIn : AuthStatus
    data class Ready(
        val label: String = "Antigravity Ready"
    ) : AuthStatus

    data class Error(val message: String) : AuthStatus
}
