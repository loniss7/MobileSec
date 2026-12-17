package edu.androidsec.notes.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import edu.androidsec.notes.data.db.NoteEntity
import edu.androidsec.notes.data.db.NotesDatabase
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteSort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotesRoomTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: NotesDatabase
    private lateinit var repository: NotesRepository

    @Before
    fun openRoom() {
        db = Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java).build()
        repository = RoomNotesRepository(db.noteDao())
    }

    @After
    fun closeRoom() = db.close()

    @Test
    fun matchesBothFieldsAndTreatsLikeMetacharactersLiterally() = runBlocking {
        val percent = add(title = "скидка 50%")
        val underscore = add(body = "имя_файла")
        val backslash = add(body = "путь\\файл")
        val combined = add(title = "символы \\%_")
        val quoted = add(body = "O'Brien")
        add(title = "скидка 500", body = "имяXфайла путьXфайл")

        assertEquals(setOf(percent, combined), ids("%").toSet())
        assertEquals(setOf(underscore, combined), ids("_").toSet())
        assertEquals(setOf(backslash, combined), ids("\\").toSet())
        assertEquals(listOf(combined), ids("\\%_"))
        assertEquals(listOf(quoted), ids("O'Brien"))
        assertEquals(emptyList<Long>(), ids("совпадений нет"))
    }

    @Test
    fun appliesEachFixedSortToMatches() = runBlocking {
        val newest = add(title = "Zulu", body = "match", time = 30)
        val oldest = add(title = "bravo", body = "match", time = 10)
        val middle = add(title = "Alpha match", time = 20)
        add(title = "unrelated", time = 40)

        assertEquals(listOf(middle, oldest, newest), ids("match", NoteSort.TITLE))
        assertEquals(listOf(newest, middle, oldest), ids("match", NoteSort.NEWEST))
        assertEquals(listOf(oldest, middle, newest), ids("match", NoteSort.OLDEST))
    }

    @Test
    fun rejectsInvalidInsertAndLeavesOriginalRecordAfterInvalidUpdate() = runBlocking {
        assertThrows(InvalidNoteException::class.java) {
            runBlocking { repository.save(Note(title = "первая\nвторая")) }
        }
        assertEquals(emptyList<Note>(), repository.observeAll().first())

        val id = repository.save(Note(title = "Секрет", body = "Текст", tags = "first", isSecret = true))
        val original = repository.get(id)
        assertThrows(InvalidNoteException::class.java) {
            runBlocking { repository.save(checkNotNull(original).copy(tags = "FIRST")) }
        }
        assertEquals(original, repository.get(id))
        repository.delete(id)
        assertNull(repository.get(id))
    }

    @Test
    fun migratesVersionOneDataWithSafeDefaults() = runBlocking {
        val name = "notes-migration-test.db"
        val file = context.getDatabasePath(name)
        context.deleteDatabase(name)
        file.parentFile?.mkdirs()
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { legacy ->
                legacy.execSQL(
                    """CREATE TABLE notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL,
                        body TEXT NOT NULL, photo_path TEXT, updated_at INTEGER NOT NULL
                    )""",
                )
                legacy.execSQL(
                    "INSERT INTO notes VALUES (?, ?, ?, ?, ?)",
                    arrayOf<Any>(42L, "Старая заметка", "Старый текст", "/photo.jpg", 123L),
                )
                legacy.version = 1
            }

            val migrated = Room.databaseBuilder(context, NotesDatabase::class.java, name)
                .addMigrations(NotesDatabase.MIGRATION_1_2)
                .build()
            try {
                val notes = RoomNotesRepository(migrated.noteDao())
                val expected = Note(42, "Старая заметка", "Старый текст", "/photo.jpg", 123)
                assertEquals(expected, notes.get(42))
                notes.save(expected.copy(tags = "migrated", isSecret = true))
                assertEquals("migrated", notes.get(42)?.tags)
                assertEquals(true, notes.get(42)?.isSecret)
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private suspend fun add(title: String = "", body: String = "", time: Long = 0): Long =
        db.noteDao().insert(NoteEntity(title = title, body = body, photoPath = null, updatedAt = time))

    private suspend fun ids(query: String, sort: NoteSort = NoteSort.NEWEST): List<Long> =
        repository.search(query, sort).first().map { it.id }
}
