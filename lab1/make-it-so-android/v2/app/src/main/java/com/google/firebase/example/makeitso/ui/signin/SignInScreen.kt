package com.google.firebase.example.makeitso.ui.signin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.firebase.example.makeitso.R
import com.google.firebase.example.makeitso.ui.shared.EmailAuthForm
import kotlinx.serialization.Serializable

@Serializable
object SignInRoute

@Composable
fun SignInScreen(
    busy: Boolean,
    openSignUpScreen: () -> Unit,
    signIn: (String, String) -> Unit,
    chooseCredential: () -> Unit
) {
    BackHandler(enabled = busy) {}
    EmailAuthForm(
        registration = false,
        busy = busy,
        onSubmit = { email, password, _ -> signIn(email, password) }
    ) {
        OutlinedButton(
            onClick = chooseCredential,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        ) {
            Text(stringResource(R.string.choose_credential))
        }
        TextButton(onClick = openSignUpScreen, enabled = !busy) {
            Text(stringResource(R.string.sign_up_text))
        }
    }
}
