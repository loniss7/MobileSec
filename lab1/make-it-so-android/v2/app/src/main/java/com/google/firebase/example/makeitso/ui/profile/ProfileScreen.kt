package com.google.firebase.example.makeitso.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.google.firebase.example.makeitso.R
import com.google.firebase.example.makeitso.ui.shared.CenterTopAppBar
import com.google.firebase.example.makeitso.ui.shared.StandardButton
import kotlinx.serialization.Serializable

@Serializable
object ProfileRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    openSettings: () -> Unit,
    signOut: () -> Unit,
    busy: Boolean,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val user = profile ?: return
    Scaffold(
        topBar = {
            CenterTopAppBar(
                title = stringResource(R.string.profile),
                icon = Icons.Filled.Settings,
                iconDescription = stringResource(R.string.settings),
                action = openSettings,
                scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val unavailable = stringResource(R.string.profile_unavailable)
            if (user.photo != null) {
                AsyncImage(
                    model = user.photo,
                    contentDescription = stringResource(R.string.profile_photo),
                    modifier = Modifier.size(80.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                    error = painterResource(R.mipmap.ic_launcher_round)
                )
            }
            ProfileField(R.string.profile_name, user.name?.takeIf { it.isNotBlank() } ?: unavailable)
            ProfileField(R.string.email, user.email?.takeIf { it.isNotBlank() } ?: unavailable)
            ProfileField(R.string.profile_uid, user.uid)
            ProfileField(
                R.string.profile_sign_in_provider,
                if (user.loadingProvider) stringResource(R.string.profile_loading)
                else user.signInProvider?.let { providerLabel(it) } ?: unavailable
            )
            ProfileField(
                R.string.profile_linked_providers,
                user.providers.map { providerLabel(it) }.joinToString().ifEmpty { unavailable }
            )
            ProfileField(
                R.string.profile_verification,
                when {
                    user.email.isNullOrBlank() -> unavailable
                    user.isEmailVerified -> stringResource(R.string.profile_verified)
                    else -> stringResource(R.string.profile_unverified)
                }
            )
            StandardButton(label = R.string.sign_out, enabled = !busy, onButtonClick = signOut)
        }
    }
}

@Composable
private fun ProfileField(label: Int, value: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun providerLabel(id: String): String = when (id) {
    "password" -> stringResource(R.string.provider_password)
    "google.com" -> stringResource(R.string.provider_google)
    else -> id
}
