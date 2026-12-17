package com.google.firebase.example.makeitso.ui.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.example.makeitso.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

data class UserProfile(
    val uid: String,
    val name: String?,
    val email: String?,
    val photo: Uri?,
    val isEmailVerified: Boolean,
    val providers: List<String>,
    val signInProvider: String? = null,
    val loadingProvider: Boolean = true
)

@HiltViewModel
class ProfileViewModel @Inject constructor(auth: AuthRepository) : ViewModel() {
    private val currentUser = auth.currentUser
    private val _profile = MutableStateFlow(currentUser?.let { user ->
        UserProfile(
            uid = user.uid,
            name = user.displayName,
            email = user.email,
            photo = user.photoUrl,
            isEmailVerified = user.isEmailVerified,
            providers = user.providerData.map { it.providerId }.filter { it != "firebase" }.distinct()
        )
    })
    val profile = _profile.asStateFlow()

    init {
        viewModelScope.launch {
            val user = currentUser ?: return@launch
            val provider = try {
                user.getIdToken(false).await().signInProvider
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (auth.currentUser?.uid == user.uid) {
                _profile.value = _profile.value?.copy(signInProvider = provider, loadingProvider = false)
            }
        }
    }
}
