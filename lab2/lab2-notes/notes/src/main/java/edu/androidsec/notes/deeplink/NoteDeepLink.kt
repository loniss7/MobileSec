package edu.androidsec.notes.deeplink

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri

sealed interface IncomingNote {
    data class Open(val id: Long) : IncomingNote
    data object Invalid : IncomingNote
    data object None : IncomingNote
}

object NoteDeepLink {
    const val SCHEME = "notes"
    const val HOST = "note"
    private val idPath = Regex("/[0-9]+")

    fun uriFor(noteId: Long): Uri = "$SCHEME://$HOST/$noteId".toUri()

    fun parse(intent: Intent?): IncomingNote {
        if (intent == null || intent.action != Intent.ACTION_VIEW) return IncomingNote.None
        val uri = intent.data ?: return IncomingNote.Invalid
        if (uri.scheme != SCHEME || uri.encodedAuthority != HOST ||
            uri.encodedQuery != null || uri.encodedFragment != null
        ) {
            return IncomingNote.Invalid
        }

        val path = uri.encodedPath ?: return IncomingNote.Invalid
        if (!idPath.matches(path)) return IncomingNote.Invalid
        val id = path.substring(1).toLongOrNull() ?: return IncomingNote.Invalid
        return if (id > 0) IncomingNote.Open(id) else IncomingNote.Invalid
    }
}
