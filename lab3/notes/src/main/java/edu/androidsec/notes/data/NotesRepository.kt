package edu.androidsec.notes.data

import edu.androidsec.notes.data.db.NoteDao
import edu.androidsec.notes.data.db.toDomain
import edu.androidsec.notes.data.db.toEntity
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteSort
import edu.androidsec.notes.domain.NoteValidation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Порт доступа к заметкам. ViewModel-и зависят только от него. */
interface NotesRepository {
    fun observeAll(): Flow<List<Note>>
    fun search(query: String, sort: NoteSort): Flow<List<Note>>
    suspend fun get(id: Long): Note?
    /** Сохраняет заметку и возвращает её id (для новой заметки — только что выданный). */
    suspend fun save(note: Note): Long
    suspend fun delete(id: Long)
}

class RoomNotesRepository(private val dao: NoteDao) : NotesRepository {

    override fun observeAll(): Flow<List<Note>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun search(query: String, sort: NoteSort): Flow<List<Note>> {
        val pattern = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        val results = when (sort) {
            NoteSort.TITLE -> dao.searchByTitle(pattern)
            NoteSort.NEWEST -> dao.searchNewest(pattern)
            NoteSort.OLDEST -> dao.searchOldest(pattern)
        }
        return results.map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun get(id: Long): Note? = dao.getById(id)?.toDomain()

    override suspend fun save(note: Note): Long {
        val errors = NoteValidation.validate(note)
        if (errors.isNotEmpty()) throw InvalidNoteException(errors)

        val entity = note.copy(updatedAt = System.currentTimeMillis()).toEntity()
        if (note.isNew) return dao.insert(entity)
        if (dao.update(entity) == 0) throw NoSuchElementException("Note ${note.id} no longer exists")
        return note.id
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)
}
