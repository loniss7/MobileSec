package edu.androidsec.notes.domain

import edu.androidsec.notes.domain.NoteValidation.Error
import edu.androidsec.notes.domain.NoteValidation.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteValidationTest {
    @Test
    fun acceptsEmptyFieldsAndValuesOnTheLimit() {
        assertTrue(NoteValidation.validate(Note()).isEmpty())
        val note = Note(
            title = "🙂".repeat(100),
            body = "я".repeat(4_998) + "\n\t",
            tags = "a " + "x".repeat(20) + " b-2 42 last",
        )
        assertTrue(NoteValidation.validate(note).isEmpty())
    }

    @Test
    fun rejectsTitleAndBodyOverTheirLimits() {
        assertEquals(
            mapOf(Field.TITLE to Error.TITLE_LENGTH, Field.BODY to Error.BODY_LENGTH),
            NoteValidation.validate(Note(title = "я".repeat(101), body = "🙂".repeat(5001))),
        )
    }

    @Test
    fun rejectsLineBreaksAndControlCharactersInTitle() {
        for (invalid in listOf('\n', '\r', '\t', '\u0000', '\u2028', '\u2029')) {
            assertEquals(Error.TITLE_CHARACTER, NoteValidation.error(Field.TITLE, "а${invalid}б"))
        }
    }

    @Test
    fun rejectsInvalidTextCharacters() {
        for (invalid in listOf('\u0000', '\u007f', '\u202e', '\ud800')) {
            assertEquals(Error.BODY_CHARACTER, NoteValidation.error(Field.BODY, "а${invalid}б"))
        }
        assertNull(NoteValidation.error(Field.BODY, "строка\nвторая\tстрока"))
    }

    @Test
    fun rejectsInvalidTagsAndSeparators() {
        for (invalid in listOf("Word", "тег", "a_b", "a\tb", " a", "a  b", "a ", "x".repeat(21))) {
            assertEquals(invalid, Error.TAG_FORMAT, NoteValidation.error(Field.TAGS, invalid))
        }
    }

    @Test
    fun rejectsMoreThanFiveTags() {
        assertEquals(Error.TAG_COUNT, NoteValidation.error(Field.TAGS, "a b c d e f"))
    }

    @Test
    fun allowsTypingSeparatorBeforeTheNextTag() {
        assertNull(NoteValidation.error(Field.TAGS, "a b c d ", editing = true))
        assertEquals(Error.TAG_COUNT, NoteValidation.error(Field.TAGS, "a b c d e ", editing = true))
        assertEquals(Error.TAG_FORMAT, NoteValidation.error(Field.TAGS, "a  ", editing = true))
    }
}
