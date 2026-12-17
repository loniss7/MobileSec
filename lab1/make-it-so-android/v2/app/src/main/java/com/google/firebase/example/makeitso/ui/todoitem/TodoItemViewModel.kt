package com.google.firebase.example.makeitso.ui.todoitem

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import com.google.firebase.example.makeitso.MainViewModel
import com.google.firebase.example.makeitso.R
import com.google.firebase.example.makeitso.data.model.ErrorMessage
import com.google.firebase.example.makeitso.data.model.TodoItem
import com.google.firebase.example.makeitso.data.repository.AuthRepository
import com.google.firebase.example.makeitso.data.repository.TodoItemRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class TodoItemEditorState(
    val loading: Boolean = true,
    val item: TodoItem? = null,
    val saving: Boolean = false,
    val done: Boolean = false
)

@HiltViewModel
class TodoItemViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val todoItemRepository: TodoItemRepository
) : MainViewModel() {
    private val itemId = savedStateHandle.toRoute<TodoItemRoute>().itemId
    private val _state = MutableStateFlow(TodoItemEditorState())
    val state = _state.asStateFlow()

    init {
        launchCatching {
            val ownerId = authRepository.currentUser?.uid
            val item = try {
                when {
                    ownerId == null -> null
                    itemId.isBlank() -> TodoItem(ownerId = ownerId)
                    else -> todoItemRepository.getTodoItem(itemId)?.takeIf { it.ownerId == ownerId }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            _state.value = TodoItemEditorState(
                loading = false,
                item = item?.takeIf { authRepository.currentUser?.uid == ownerId }
            )
        }
    }

    fun saveItem(item: TodoItem, showError: (ErrorMessage) -> Unit) {
        if (item.title.isBlank()) return showError(ErrorMessage.IdError(R.string.item_without_title))

        mutate(item, showError) {
            if (itemId.isBlank()) todoItemRepository.create(item)
            else todoItemRepository.update(item)
        }
    }

    fun deleteItem(item: TodoItem, showError: (ErrorMessage) -> Unit) {
        mutate(item, showError) {
            if (itemId.isNotBlank()) todoItemRepository.delete(itemId)
        }
    }

    private fun mutate(item: TodoItem, showError: (ErrorMessage) -> Unit, operation: suspend () -> Unit) {
        val current = _state.value
        if (current.saving || current.done || current.item?.id != item.id) return
        if (item.ownerId.isBlank() || authRepository.currentUser?.uid != item.ownerId) {
            return showError(ErrorMessage.IdError(R.string.could_not_find_account))
        }

        _state.value = current.copy(saving = true)
        launchCatching(showError) {
            try {
                operation()
                _state.update { it.copy(done = true) }
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }
}
