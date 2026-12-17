package edu.androidsec.notes.ui.note

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.androidsec.notes.R
import edu.androidsec.notes.data.NotesRepository
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteValidation
import edu.androidsec.notes.photo.PhotoStore
import edu.androidsec.notes.reminder.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Всё, что экран заметки рисует. `noteId == 0` — новая, ещё не сохранённая заметка. */
data class NoteUiState(
    val noteId: Long,
    val isLoading: Boolean = true,
    val isMissing: Boolean = false,
    val photoPath: String? = null,
    val isSecret: Boolean = false,
    val savedSecret: Boolean = false,
    val isSaving: Boolean = false,
) {
    val isNew: Boolean get() = noteId == 0L
    val protectContent: Boolean get() = isSecret || savedSecret
}

/** Одноразовые события для экрана: показать сообщение или закрыть экран. */
sealed interface NoteEvent {
    data class Message(@param:StringRes val resId: Int) : NoteEvent
}

class NoteViewModel(
    noteId: Long,
    private val repository: NotesRepository,
    private val photoStore: PhotoStore,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    val title = TextFieldState()
    val body = TextFieldState()
    val tags = TextFieldState()

    private val _errors = MutableStateFlow<Map<NoteValidation.Field, NoteValidation.Error>>(emptyMap())
    val errors = _errors.asStateFlow()

    private val _uiState = MutableStateFlow(NoteUiState(noteId = noteId))
    val uiState: StateFlow<NoteUiState> = _uiState.asStateFlow()

    private val _events = Channel<NoteEvent>(Channel.BUFFERED)
    val events: Flow<NoteEvent> = _events.receiveAsFlow()

    init {
        load(noteId)
    }

    private fun load(noteId: Long) {
        if (noteId == 0L) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }
        viewModelScope.launch {
            val note = repository.get(noteId)
            if (note == null) {
                _uiState.update { it.copy(isLoading = false, isMissing = true) }
                return@launch
            }
            title.setTextAndPlaceCursorAtEnd(note.title)
            body.setTextAndPlaceCursorAtEnd(note.body)
            tags.setTextAndPlaceCursorAtEnd(note.tags)
            _errors.value = NoteValidation.validate(note)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    photoPath = note.photoPath,
                    isSecret = note.isSecret,
                    savedSecret = note.isSecret,
                )
            }
        }
    }

    fun draft(): Note {
        val state = _uiState.value
        return Note(
            id = state.noteId,
            title = title.text.toString(),
            body = body.text.toString(),
            photoPath = state.photoPath,
            tags = tags.text.toString(),
            isSecret = state.isSecret,
        )
    }

    fun onInputChecked(field: NoteValidation.Field, error: NoteValidation.Error?) {
        _errors.update { if (error == null) it - field else it + (field to error) }
    }

    fun setSecret(secret: Boolean) {
        val state = _uiState.value
        if (state.isSaving) return
        if (secret && !state.isNew) reminderScheduler.hideTitle(state.noteId)
        _uiState.update { it.copy(isSecret = secret) }
    }

    fun save() {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isLoading || state.isMissing || state.isSaving) return@launch
            val note = draft()
            _uiState.update { it.copy(isSaving = true) }
            try {
                val id = repository.save(note)
                if (note.isSecret) reminderScheduler.hideTitle(id)
                _uiState.update { it.copy(noteId = id, savedSecret = note.isSecret) }
                _events.send(NoteEvent.Message(R.string.note_saved))
            } catch (failure: InvalidNoteException) {
                _errors.value = failure.errors
            } catch (failure: NoSuchElementException) {
                _uiState.update { it.copy(isMissing = true) }
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    /** Выбор фото вернул `content://`-URI: копируем файл к себе, право на чтение URI временное. */
    fun onPhotoPicked(uri: Uri) {
        viewModelScope.launch {
            runCatching { photoStore.copyToPrivateStorage(uri) }
                .onSuccess { path -> _uiState.update { it.copy(photoPath = path) } }
                .onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "Cannot store photo", it)
                    _events.send(NoteEvent.Message(R.string.note_photo_failed))
                }
        }
    }

    fun removePhoto() = _uiState.update { it.copy(photoPath = null) }

    /** Вызывается экраном, когда разрешение на уведомления уже получено. */
    fun scheduleReminder() {
        val state = _uiState.value
        if (state.isNew || state.isLoading || state.isMissing) return
        reminderScheduler.schedule(state.noteId, hideTitle = state.protectContent)
        _events.trySend(NoteEvent.Message(R.string.reminder_scheduled))
    }

    private companion object {
        const val TAG = "NoteViewModel"
    }
}
