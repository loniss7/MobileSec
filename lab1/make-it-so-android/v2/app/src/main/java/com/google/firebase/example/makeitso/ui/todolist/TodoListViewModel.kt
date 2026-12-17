package com.google.firebase.example.makeitso.ui.todolist

import com.google.firebase.example.makeitso.MainViewModel
import com.google.firebase.example.makeitso.R
import com.google.firebase.example.makeitso.data.model.ErrorMessage
import com.google.firebase.example.makeitso.data.model.TodoItem
import com.google.firebase.example.makeitso.data.repository.AuthRepository
import com.google.firebase.example.makeitso.data.repository.TodoItemRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

@HiltViewModel
class TodoListViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val todoItemRepository: TodoItemRepository
) : MainViewModel() {
    private val _loadError = MutableStateFlow<ErrorMessage?>(null)
    val loadError = _loadError.asStateFlow()

    val todoItems = todoItemRepository.getTodoItems(authRepository.currentUserIdFlow)
        .onStart { _loadError.value = null }
        .catch {
            emit(emptyList())
            _loadError.value = ErrorMessage.IdError(R.string.todo_load_failed)
        }

    fun updateItem(item: TodoItem, showError: (ErrorMessage) -> Unit) {
        launchCatching(showError) {
            if (authRepository.currentUser?.uid == item.ownerId) {
                todoItemRepository.updateCompleted(item.id, item.completed)
            }
        }
    }
}
