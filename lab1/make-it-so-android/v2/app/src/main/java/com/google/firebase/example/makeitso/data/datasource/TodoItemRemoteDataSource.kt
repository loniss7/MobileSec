package com.google.firebase.example.makeitso.data.datasource

import com.google.firebase.example.makeitso.data.model.TodoItem
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.dataObjects
import com.google.firebase.firestore.toObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class TodoItemRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTodoItems(currentUserIdFlow: Flow<String?>): Flow<List<TodoItem>> {
        return currentUserIdFlow.flatMapLatest { ownerId ->
            flow {
                emit(emptyList())
                if (ownerId != null) {
                    emitAll(firestore.collection(TODO_ITEMS_COLLECTION)
                        .whereEqualTo(OWNER_ID_FIELD, ownerId)
                        .dataObjects<TodoItem>())
                }
            }
        }.buffer(0)
    }

    suspend fun getTodoItem(itemId: String): TodoItem? {
        return firestore.collection(TODO_ITEMS_COLLECTION).document(itemId).get().await().toObject()
    }

    suspend fun create(todoItem: TodoItem): String {
        return firestore.collection(TODO_ITEMS_COLLECTION).add(todoItem).await().id
    }

    suspend fun update(todoItem: TodoItem) {
        firestore.collection(TODO_ITEMS_COLLECTION).document(todoItem.id).update(
            mapOf(
                "title" to todoItem.title,
                "priority" to todoItem.priority,
                "flagged" to todoItem.flagged
            )
        ).await()
    }

    suspend fun updateCompleted(itemId: String, completed: Boolean) {
        firestore.collection(TODO_ITEMS_COLLECTION).document(itemId).update("completed", completed).await()
    }

    suspend fun delete(itemId: String) {
        firestore.collection(TODO_ITEMS_COLLECTION).document(itemId).delete().await()
    }

    companion object {
        private const val OWNER_ID_FIELD = "ownerId"
        private const val TODO_ITEMS_COLLECTION = "todoitems"
    }
}