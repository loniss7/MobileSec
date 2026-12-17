package com.google.firebase.example.makeitso

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.firebase.example.makeitso.data.model.AuthState
import com.google.firebase.example.makeitso.data.model.ErrorMessage
import com.google.firebase.example.makeitso.ui.profile.ProfileRoute
import com.google.firebase.example.makeitso.ui.profile.ProfileScreen
import com.google.firebase.example.makeitso.ui.settings.SettingsRoute
import com.google.firebase.example.makeitso.ui.settings.SettingsScreen
import com.google.firebase.example.makeitso.ui.shared.LoadingIndicator
import com.google.firebase.example.makeitso.ui.signin.SignInRoute
import com.google.firebase.example.makeitso.ui.signin.SignInScreen
import com.google.firebase.example.makeitso.ui.signup.SignUpRoute
import com.google.firebase.example.makeitso.ui.signup.SignUpScreen
import com.google.firebase.example.makeitso.ui.theme.MakeItSoTheme
import com.google.firebase.example.makeitso.ui.todoitem.TodoItemRoute
import com.google.firebase.example.makeitso.ui.todoitem.TodoItemScreen
import com.google.firebase.example.makeitso.ui.todolist.TodoListRoute
import com.google.firebase.example.makeitso.ui.todolist.TodoListScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val auth: AuthStateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by auth.authState.collectAsStateWithLifecycle()
            val busy by auth.busy.collectAsStateWithLifecycle()
            val snackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val showError: (ErrorMessage) -> Unit = { error ->
                val message = when (error) {
                    is ErrorMessage.IdError -> getString(error.message)
                    is ErrorMessage.StringError -> error.message
                }
                scope.launch { snackbar.showSnackbar(message) }
            }

            MakeItSoTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(snackbar) }
                ) { padding ->
                    when (val session = state) {
                        AuthState.Loading -> LoadingIndicator()
                        AuthState.Unauthenticated -> SessionGraph {
                            GuestGraph(Modifier.padding(padding), busy, showError)
                        }
                        is AuthState.Authenticated -> key(session.uid) {
                            SessionGraph {
                                ProtectedGraph(Modifier.padding(padding), busy, showError)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun GuestGraph(modifier: Modifier, busy: Boolean, showError: (ErrorMessage) -> Unit) {
        val nav = rememberNavController()
        NavHost(nav, startDestination = SignInRoute, modifier = modifier) {
            composable<SignInRoute> {
                SignInScreen(
                    busy = busy,
                    openSignUpScreen = { nav.navigate(SignUpRoute) { launchSingleTop = true } },
                    signIn = { email, password -> auth.signIn(email, password, showError) },
                    chooseCredential = { auth.chooseCredential(this@MainActivity, showError) }
                )
            }
              composable<SignUpRoute> {
                SignUpScreen(busy = busy, returnToSignIn = { nav.popBackStack() }) { email, password, repeated ->
                    auth.signUp(this@MainActivity, email, password, repeated, showError)
                }
            }
        }
    }

    @Composable
    private fun ProtectedGraph(modifier: Modifier, busy: Boolean, showError: (ErrorMessage) -> Unit) {
        val nav = rememberNavController()
        NavHost(nav, startDestination = TodoListRoute, modifier = modifier) {
            composable<TodoListRoute> {
                TodoListScreen(
                    openProfileScreen = { nav.navigate(ProfileRoute) { launchSingleTop = true } },
                    openTodoItemScreen = { id -> nav.navigate(TodoItemRoute(id)) { launchSingleTop = true } },
                    showErrorSnackbar = showError
                )
            }
            composable<TodoItemRoute> {
                TodoItemScreen(openTodoListScreen = { nav.popBackStack() }, showErrorSnackbar = showError)
            }
            composable<ProfileRoute> {
                ProfileScreen(
                    openSettings = { nav.navigate(SettingsRoute) { launchSingleTop = true } },
                    signOut = { auth.signOut(showError) },
                    busy = busy
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    busy = busy,
                    signOut = { auth.signOut(showError) },
                    deleteAccount = { auth.deleteAccount(showError) }
                )
            }
        }
    }
}

@Composable
private fun SessionGraph(content: @Composable () -> Unit) {
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
