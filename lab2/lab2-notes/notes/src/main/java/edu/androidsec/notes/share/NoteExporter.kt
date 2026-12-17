package edu.androidsec.notes.share

import android.content.Context
import edu.androidsec.notes.domain.Note
import java.io.File

/** Создаёт отдельный текстовый файл для каждой отправки. */
object NoteExporter {
    const val DIR = "exports"

    fun export(context: Context, note: Note): File {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val file = File.createTempFile("note-${note.id}-", ".txt", dir)
        try {
            file.writeText(
                buildString {
                    appendLine(note.title)
                    appendLine()
                    append(note.body)
                },
            )
        } catch (failure: java.io.IOException) {
            file.delete()
            throw failure
        }
        return file
    }
}
