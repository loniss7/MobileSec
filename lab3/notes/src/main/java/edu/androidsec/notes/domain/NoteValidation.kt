package edu.androidsec.notes.domain

object NoteValidation {
    enum class Field { TITLE, BODY, TAGS }

    enum class Error {
        TITLE_LENGTH, TITLE_CHARACTER, BODY_LENGTH, BODY_CHARACTER, TAG_COUNT, TAG_FORMAT,
    }

    fun validate(note: Note): Map<Field, Error> = buildMap {
        error(Field.TITLE, note.title)?.let { put(Field.TITLE, it) }
        error(Field.BODY, note.body)?.let { put(Field.BODY, it) }
        error(Field.TAGS, note.tags)?.let { put(Field.TAGS, it) }
    }

    fun error(field: Field, value: String, editing: Boolean = false): Error? = when (field) {
        Field.TITLE -> when {
            value.codePointCount(0, value.length) > 100 -> Error.TITLE_LENGTH
            !containsOnlyText(value, multiline = false) -> Error.TITLE_CHARACTER
            else -> null
        }
        Field.BODY -> when {
            value.codePointCount(0, value.length) > 5000 -> Error.BODY_LENGTH
            !containsOnlyText(value, multiline = true) -> Error.BODY_CHARACTER
            else -> null
        }
        Field.TAGS -> validateTags(value, editing)
    }

    private fun validateTags(value: String, editing: Boolean): Error? {
        if (value.isEmpty()) return null
        val tags = value.split(' ')
        if (tags.size > 5) return Error.TAG_COUNT
        if (editing && tags.size > 1 && tags.last().isEmpty()) {
            return if (tags.dropLast(1).all(tag::matches)) null else Error.TAG_FORMAT
        }
        return if (tags.all(tag::matches)) null else Error.TAG_FORMAT
    }

    private fun containsOnlyText(value: String, multiline: Boolean): Boolean =
        value.codePoints().allMatch { codePoint ->
            when (Character.getType(codePoint)) {
                Character.CONTROL.toInt() -> multiline && (codePoint == '\n'.code || codePoint == '\t'.code)
                Character.LINE_SEPARATOR.toInt(), Character.PARAGRAPH_SEPARATOR.toInt() -> multiline
                Character.FORMAT.toInt() -> codePoint == 0x200C || codePoint == 0x200D ||
                    codePoint in 0xE0020..0xE007F
                Character.UPPERCASE_LETTER.toInt(),
                Character.LOWERCASE_LETTER.toInt(),
                Character.TITLECASE_LETTER.toInt(),
                Character.MODIFIER_LETTER.toInt(),
                Character.OTHER_LETTER.toInt(),
                Character.NON_SPACING_MARK.toInt(),
                Character.COMBINING_SPACING_MARK.toInt(),
                Character.ENCLOSING_MARK.toInt(),
                Character.DECIMAL_DIGIT_NUMBER.toInt(),
                Character.LETTER_NUMBER.toInt(),
                Character.OTHER_NUMBER.toInt(),
                Character.SPACE_SEPARATOR.toInt(),
                Character.CONNECTOR_PUNCTUATION.toInt(),
                Character.DASH_PUNCTUATION.toInt(),
                Character.START_PUNCTUATION.toInt(),
                Character.END_PUNCTUATION.toInt(),
                Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
                Character.FINAL_QUOTE_PUNCTUATION.toInt(),
                Character.OTHER_PUNCTUATION.toInt(),
                Character.MATH_SYMBOL.toInt(),
                Character.CURRENCY_SYMBOL.toInt(),
                Character.MODIFIER_SYMBOL.toInt(),
                Character.OTHER_SYMBOL.toInt(),
                Character.PRIVATE_USE.toInt(),
                -> true
                else -> false
            }
        }

    private val tag = Regex("[a-z0-9-]{1,20}")
}

class InvalidNoteException(val errors: Map<NoteValidation.Field, NoteValidation.Error>) :
    IllegalArgumentException("Invalid note fields: ${errors.keys}")
