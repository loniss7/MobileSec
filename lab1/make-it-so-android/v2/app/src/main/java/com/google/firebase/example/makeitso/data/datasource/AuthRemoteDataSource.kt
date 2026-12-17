package com.google.firebase.example.makeitso.data.datasource

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.example.makeitso.data.model.AuthState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class AuthRemoteDataSource @Inject constructor(private val auth: FirebaseAuth) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser?.takeUnless { it.isAnonymous }

    val authState = callbackFlow<AuthState> {
        val listener = FirebaseAuth.AuthStateListener {
            val user = currentUser
            trySend(if (user == null) AuthState.Unauthenticated else AuthState.Authenticated(user.uid))
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun signUp(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).await()
    }

    suspend fun signInWithGoogle(idToken: String) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    fun signOut() = auth.signOut()

    suspend fun deleteAccount() {
        checkNotNull(currentUser).delete().await()
    }
}
