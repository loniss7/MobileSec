package edu.androidsec.notes.ui.navigation

import android.widget.Toast
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import edu.androidsec.notes.R
import edu.androidsec.notes.appContainer
import edu.androidsec.notes.data.PendingNoteDeletions.Stage
import edu.androidsec.notes.deeplink.IncomingNote
import edu.androidsec.notes.ui.list.NotesListScreen
import edu.androidsec.notes.ui.list.NotesSearchScreen
import edu.androidsec.notes.ui.note.NoteScreen
import kotlinx.coroutines.flow.StateFlow

/**
 * Граф навигации. [incoming] — результат разбора входящего интента Activity
 * (deep link или нажатие на уведомление); после обработки вызывается [onIncomingConsumed].
 */
@Composable
fun NotesNavHost(
    incoming: StateFlow<IncomingNote>,
    onIncomingConsumed: () -> Unit,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val incomingValue by incoming.collectAsStateWithLifecycle()
    val pending = context.appContainer.pendingDeletions
    val deletions by pending.deletions.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val canUndo = Stage.UNDOABLE in deletions.values

    LaunchedEffect(canUndo) {
        if (canUndo) {
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.note_deleted),
                actionLabel = context.getString(R.string.note_undo_delete),
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) pending.undo()
        }
    }

    LaunchedEffect(pending) {
        pending.failures.collect {
            Toast.makeText(context, R.string.note_delete_failed, Toast.LENGTH_SHORT).show()
        }
    }

    val openNote: (Long) -> Unit = { id ->
        if (id !in pending.deletions.value) navController.navigate(NoteRoute(id))
    }

    LaunchedEffect(incomingValue) {
        when (val value = incomingValue) {
            is IncomingNote.Open -> {
                openNote(value.id)
                onIncomingConsumed()
            }

            IncomingNote.Invalid -> {
                Toast.makeText(context, R.string.deeplink_invalid, Toast.LENGTH_LONG).show()
                onIncomingConsumed()
            }

            IncomingNote.None -> Unit
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
    ) { _ ->
        NavHost(
            navController = navController,
            startDestination = ListRoute,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable<ListRoute> {
                NotesListScreen(
                    excludedIds = deletions.keys,
                    onOpenNote = openNote,
                    onSearch = { navController.navigate(SearchRoute) },
                    onDelete = pending::request,
                )
            }
            composable<SearchRoute> {
                NotesSearchScreen(
                    excludedIds = deletions.keys,
                    onBack = { navController.popBackStack() },
                    onOpen = openNote,
                    onDelete = pending::request,
                )
            }
            composable<NoteRoute> { entry ->
                val route = entry.toRoute<NoteRoute>()
                NoteScreen(
                    noteId = route.id,
                    onBack = { navController.popBackStack() },
                    onDelete = pending::request,
                )
            }
        }
    }
}
