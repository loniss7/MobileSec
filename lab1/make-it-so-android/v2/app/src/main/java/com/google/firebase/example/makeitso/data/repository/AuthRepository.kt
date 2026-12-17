package com.google.firebase.example.makeitso.data.repository

import com.google.firebase.example.makeitso.data.datasource.AuthRemoteDataSource
import com.google.firebase.example.makeitso.data.model.AuthState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AuthRepository @Inject constructor(private val remote: AuthRemoteDataSource) {
    val currentUser get() = remote.currentUser
    val authState = remote.authState.distinctUntilChanged()
    val currentUserIdFlow = authState.map { (it as? AuthState.Authenticated)?.uid }.distinctUntilChanged()

    suspend fun signIn(email: String, password: String) = remote.signIn(email, password)
    suspend fun signUp(email: String, password: String) = remote.signUp(email, password)
    suspend fun signInWithGoogle(idToken: String) = remote.signInWithGoogle(idToken)
    fun signOut() = remote.signOut()
    suspend fun deleteAccount() = remote.deleteAccount()
}
