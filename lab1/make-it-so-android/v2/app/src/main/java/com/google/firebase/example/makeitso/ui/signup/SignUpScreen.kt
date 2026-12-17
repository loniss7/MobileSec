package com.google.firebase.example.makeitso.ui.signup

import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.google.firebase.example.makeitso.R
import com.google.firebase.example.makeitso.ui.shared.EmailAuthForm
import kotlinx.serialization.Serializable

@Serializable
object SignUpRoute

@Composable
fun SignUpScreen(busy: Boolean, returnToSignIn: () -> Unit, signUp: (String, String, String) -> Unit) {
    BackHandler(enabled = busy) {}
    EmailAuthForm(registration = true, busy = busy, onSubmit = signUp) {
        TextButton(onClick = returnToSignIn, enabled = !busy) { Text(stringResource(R.string.sign_in)) }
    }
}
