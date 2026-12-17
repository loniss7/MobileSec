package edu.androidsec.notes.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import edu.androidsec.notes.appContainer
import edu.androidsec.notes.deeplink.NoteDeepLink

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, 0)
        if (noteId <= 0 || intent.data != NoteDeepLink.uriFor(noteId)) return

        context.appContainer.reminderScheduler.cancel(noteId)
        Log.i(TAG, "DONE received for note $noteId")
    }

    companion object {
        const val TAG = "ReminderActionReceiver"
        const val ACTION_DONE = "edu.androidsec.notes.action.DONE"
        const val EXTRA_NOTE_ID = "edu.androidsec.notes.extra.NOTE_ID"
    }
}
