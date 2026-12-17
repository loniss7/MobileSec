package edu.androidsec.notes.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.BaseColumns
import edu.androidsec.notes.appContainer

class TitlesProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        requireNotesUri(uri)
        require(selection == null && selectionArgs == null && sortOrder == null) {
            "Filtering and sorting are unsupported"
        }
        val columns = projection?.toList() ?: COLUMNS
        require(columns.isNotEmpty() && columns.all { it in COLUMNS }) { "Unsupported projection" }

        val titles = checkNotNull(context).appContainer.database.noteDao().titlesBlocking()
        return MatrixCursor(columns.toTypedArray(), titles.size).apply {
            for (note in titles) {
                addRow(columns.map { column -> if (column == BaseColumns._ID) note.id else note.title })
            }
        }
    }

    override fun getType(uri: Uri): String {
        requireNotesUri(uri)
        return "vnd.android.cursor.dir/vnd.edu.androidsec.notes.title"
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = unsupported()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        unsupported()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = unsupported()
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle = unsupported()

    private fun requireNotesUri(uri: Uri) {
        require(uri == NOTES_URI) { "Unsupported URI" }
    }

    private fun unsupported(): Nothing = throw UnsupportedOperationException("TitlesProvider is read-only")

    companion object {
        const val AUTHORITY = "edu.androidsec.notes.provider"
        const val PERMISSION = "edu.androidsec.notes.permission.READ_NOTES"
        const val PATH_NOTES = "notes"
        const val COLUMN_TITLE = "title"
        private val NOTES_URI = Uri.parse("content://$AUTHORITY/$PATH_NOTES")
        private val COLUMNS = listOf(BaseColumns._ID, COLUMN_TITLE)
    }
}
