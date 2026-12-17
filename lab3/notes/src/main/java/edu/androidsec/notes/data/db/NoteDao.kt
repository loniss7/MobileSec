package edu.androidsec.notes.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import edu.androidsec.notes.domain.NoteTitle
import kotlinx.coroutines.flow.Flow

private const val SEARCH = """SELECT * FROM notes
    WHERE title LIKE :pattern ESCAPE '\' OR body LIKE :pattern ESCAPE '\'"""

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query(SEARCH + " ORDER BY title COLLATE NOCASE ASC, id ASC")
    fun searchByTitle(pattern: String): Flow<List<NoteEntity>>

    @Query(SEARCH + " ORDER BY updated_at DESC, id ASC")
    fun searchNewest(pattern: String): Flow<List<NoteEntity>>

    @Query(SEARCH + " ORDER BY updated_at ASC, id ASC")
    fun searchOldest(pattern: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): NoteEntity?

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity): Int

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * Синхронный запрос заголовков: вызывается из `ContentProvider.query()`,
     * который работает в binder-потоке, а не в главном.
     */
    @Query("SELECT id, title FROM notes ORDER BY id")
    fun titlesBlocking(): List<NoteTitle>
}
