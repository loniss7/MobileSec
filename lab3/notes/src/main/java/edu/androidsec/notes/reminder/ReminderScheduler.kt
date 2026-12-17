package edu.androidsec.notes.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import edu.androidsec.notes.MainActivity
import edu.androidsec.notes.R
import edu.androidsec.notes.data.NotesRepository
import edu.androidsec.notes.deeplink.NoteDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Напоминания с задержкой в корутине уровня процесса. */
class ReminderScheduler(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: NotesRepository,
) {
    private val jobs = HashMap<Long, Job>()
    private val redactTitle = mutableSetOf<Long>()
    private val notifications = NotificationManagerCompat.from(context)

    fun schedule(noteId: Long, hideTitle: Boolean, delayMillis: Long = DEFAULT_DELAY_MILLIS) {
        synchronized(jobs) {
            jobs.remove(noteId)?.cancel()
            redactTitle.remove(noteId)
            if (hideTitle) redactTitle.add(noteId)
            jobs[noteId] = scope.launch {
                delay(delayMillis)
                val note = repository.get(noteId)
                synchronized(jobs) {
                    ensureActive()
                    jobs.remove(noteId)
                    val hide = redactTitle.remove(noteId)
                    if (note != null) {
                        val text = if (hide || note.isSecret) {
                            context.getString(R.string.reminder_secret_note)
                        } else {
                            note.title.ifBlank { context.getString(R.string.note_untitled) }
                        }
                        showNotification(noteId, text)
                    }
                }
            }
        }
    }

    fun hideTitle(noteId: Long) {
        synchronized(jobs) {
            if (noteId in jobs) redactTitle.add(noteId)
            notifications.cancel(noteId.toString(), NOTIFICATION_ID)
        }
    }

    fun cancel(noteId: Long) {
        synchronized(jobs) {
            jobs.remove(noteId)?.cancel()
            redactTitle.remove(noteId)
            notifications.cancel(noteId.toString(), NOTIFICATION_ID)
        }
    }

    private fun showNotification(noteId: Long, title: String) {
        if (!context.hasNotificationPermission()) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted, reminder for note $noteId dropped")
            return
        }

        val uri = NoteDeepLink.uriFor(noteId)
        val openNote = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = uri
        }
        val markDone = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_DONE
            data = uri
            putExtra(ReminderActionReceiver.EXTRA_NOTE_ID, noteId)
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_notification_title))
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, openNote, flags))
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.reminder_action_done),
                PendingIntent.getBroadcast(context, 0, markDone, flags),
            )
            .build()

        try {
            notifications.notify(noteId.toString(), NOTIFICATION_ID, notification)
        } catch (failure: SecurityException) {
            Log.w(TAG, "Notification permission changed before delivery", failure)
        }
    }

    companion object {
        const val TAG = "ReminderScheduler"
        const val CHANNEL_ID = "reminders"
        const val DEFAULT_DELAY_MILLIS = 10_000L
        private const val NOTIFICATION_ID = 1
    }
}
