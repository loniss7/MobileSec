package edu.androidsec.notes.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import edu.androidsec.notes.R
import edu.androidsec.notes.domain.Note
import java.io.IOException

object ShareNote {
    const val AUTHORITY = "edu.androidsec.notes.files"

    fun shareNoteAsFile(context: Context, note: Note) {
        try {
            val file = NoteExporter.export(context, note)
            val uri = FileProvider.getUriForFile(context, AUTHORITY, file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser_title)))
        } catch (failure: IOException) {
            showFailure(context, failure)
        } catch (failure: ActivityNotFoundException) {
            showFailure(context, failure)
        }
    }

    private fun showFailure(context: Context, failure: Exception) {
        Log.w("ShareNote", "Cannot share note", failure)
        Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
    }
}
