package com.google.firebase.example.makeitso

import android.app.Activity
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.example.makeitso.data.datasource.CredentialManagerService
import com.google.firebase.example.makeitso.data.model.AuthState
import com.google.firebase.example.makeitso.data.model.ErrorMessage
import com.google.firebase.example.makeitso.data.repository.AuthRepository
import com.google.firebase.example.makeitso.ui.signup.isValidEmail
import com.google.firebase.example.makeitso.ui.signup.isValidPassword
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthStateViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val credentials: CredentialManagerService
) : ViewModel() {
    private enum class Operation { SignIn, SignUp, SignOut, DeleteAccount }

    private val operation = MutableStateFlow<Operation?>(null)
    private val firebaseSession = auth.authState.stateIn(viewModelScope, SharingStarted.Eagerly, AuthState.Loading)

    val busy = operation.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val authState = combine(firebaseSession, operation) { session, activeOperation ->
        when (activeOperation) {
            Operation.SignUp -> AuthState.Unauthenticated
            Operation.SignOut -> AuthState.Loading
            else -> session
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AuthState.Loading)

    fun signIn(email: String, password: String, showError: (ErrorMessage) -> Unit) {
        val address = email.trim()
        if (!address.isValidEmail()) return showError(ErrorMessage.IdError(R.string.invalid_email))
        if (password.isEmpty()) return showError(ErrorMessage.IdError(R.string.enter_password))

        runOperation(Operation.SignIn, showError) { auth.signIn(address, password) }
    }

    fun chooseCredential(activity: Activity, showError: (ErrorMessage) -> Unit) {
        runOperation(Operation.SignIn, showError) {
            credentials.signIn(activity, auth::signIn, auth::signInWithGoogle)
        }
    }

    fun signUp(
        activity: Activity,
        email: String,
        password: String,
        repeatPassword: String,
        showError: (ErrorMessage) -> Unit
    ) {
        val address = email.trim()
        val validationError = when {
            !address.isValidEmail() -> R.string.invalid_email
            !password.isValidPassword() -> R.string.invalid_password
            password != repeatPassword -> R.string.passwords_do_not_match
            else -> null
        }
        if (validationError != null) return showError(ErrorMessage.IdError(validationError))

        runOperation(Operation.SignUp, showError) {
            auth.signUp(address, password)
            try {
                credentials.savePassword(activity, address, password)
            } catch (_: CreateCredentialCancellationException) {
                // The user can keep the Firebase session without saving the password.
            } catch (_: CreateCredentialException) {
                showError(ErrorMessage.IdError(R.string.could_not_save_password))
            }
        }
    }

    fun signOut(showError: (ErrorMessage) -> Unit) {
        runOperation(Operation.SignOut, showError) { endSession() }
    }

    fun deleteAccount(showError: (ErrorMessage) -> Unit) {
        runOperation(Operation.DeleteAccount, showError) {
            auth.deleteAccount()
            endSession()
        }
    }

    private suspend fun endSession() {
        auth.signOut()
        try {
            credentials.clearSession()
        } catch (_: ClearCredentialException) {
            // Local Firebase sign-out has already completed.
        }
        firebaseSession.first { it == AuthState.Unauthenticated }
    }

    private fun runOperation(
        kind: Operation,
        showError: (ErrorMessage) -> Unit,
        action: suspend () -> Unit
    ) {
        if (!operation.compareAndSet(null, kind)) return

        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: GetCredentialCancellationException) {
                // Leave the manual sign-in form available.
            } catch (failure: Exception) {
                showError(ErrorMessage.IdError(authErrorMessage(failure)))
            } finally {
                operation.value = null
            }
        }
    }

    private fun authErrorMessage(failure: Exception): Int = when (failure) {
        is FirebaseNetworkException -> R.string.auth_network_error
        is FirebaseTooManyRequestsException -> R.string.auth_rate_limit
        is FirebaseAuthWeakPasswordException -> R.string.invalid_password
        is FirebaseAuthUserCollisionException -> R.string.auth_account_conflict
        is FirebaseAuthRecentLoginRequiredException -> R.string.auth_recent_login
        is NoCredentialException -> R.string.no_saved_credentials
        is GetCredentialException -> R.string.credential_sign_in_error
        is FirebaseAuthException -> when (failure.errorCode) {
            "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS",
            "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> R.string.auth_invalid_credentials
            "ERROR_OPERATION_NOT_ALLOWED" -> R.string.auth_provider_disabled
            "ERROR_USER_DISABLED" -> R.string.auth_user_disabled
            else -> R.string.generic_error
        }
        else -> R.string.generic_error
    }
}
