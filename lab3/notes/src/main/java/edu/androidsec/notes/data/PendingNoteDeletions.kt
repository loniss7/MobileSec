package edu.androidsec.notes.data

import android.util.Log
import androidx.annotation.MainThread
import edu.androidsec.notes.reminder.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** До истечения таймера запись хранится в Room целиком. */
@MainThread
class PendingNoteDeletions(
    private val repository: NotesRepository,
    private val reminders: ReminderScheduler,
    private val scope: CoroutineScope,
) {
    private val timers = mutableMapOf<Long, Job>()
    private val stages = MutableStateFlow<Map<Long, Stage>>(emptyMap())
    val deletions = stages.asStateFlow()
    private val errors = Channel<Unit>(Channel.BUFFERED)
    val failures = errors.receiveAsFlow()

    fun request(id: Long) {
        if (id in stages.value) return
        stages.update { it + (id to Stage.UNDOABLE) }
        timers[id] = scope.launch(Dispatchers.Main.immediate) {
            delay(5_000)
            timers.remove(id)
            stages.update { it + (id to Stage.COMMITTING) }
            try {
                repository.delete(id)
                reminders.cancel(id)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                Log.w("PendingNoteDeletions", "Cannot delete note", failure)
                errors.trySend(Unit)
            } finally {
                stages.update { it - id }
            }
        }
    }

    fun undo() {
        val ids = timers.keys.toSet()
        timers.values.forEach { it.cancel() }
        timers.clear()
        stages.update { it - ids }
    }

    enum class Stage { UNDOABLE, COMMITTING }
}
