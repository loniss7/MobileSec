package com.google.firebase.example.makeitso.data.model

sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val uid: String) : AuthState
}
