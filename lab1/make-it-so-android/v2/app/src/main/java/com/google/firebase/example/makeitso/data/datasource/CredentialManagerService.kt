package com.google.firebase.example.makeitso.data.datasource

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.example.makeitso.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class CredentialManagerService @Inject constructor(@ApplicationContext context: Context) {
    private val manager = CredentialManager.create(context)

    suspend fun signIn(
        activity: Activity,
        signInWithPassword: suspend (String, String) -> Unit,
        signInWithGoogle: suspend (String) -> Unit
    ) {
        val googleOption = GetGoogleIdOption.Builder()
            .setServerClientId(activity.getString(R.string.default_web_client_id))
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest(listOf(GetPasswordOption(), googleOption))
        val credential = manager.getCredential(activity, request).credential

        when (credential) {
            is PasswordCredential -> signInWithPassword(credential.id, credential.password)
            is CustomCredential -> {
                if (credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    throw GetCredentialUnsupportedException()
                }
                val googleCredential = try {
                    GoogleIdTokenCredential.createFrom(credential.data)
                } catch (_: GoogleIdTokenParsingException) {
                    throw GetCredentialUnsupportedException()
                }
                signInWithGoogle(googleCredential.idToken)
            }
            else -> throw GetCredentialUnsupportedException()
        }
    }

    suspend fun savePassword(activity: Activity, email: String, password: String) {
        manager.createCredential(activity, CreatePasswordRequest(id = email, password = password))
    }

    suspend fun clearSession() {
        manager.clearCredentialState(ClearCredentialStateRequest())
    }
}
