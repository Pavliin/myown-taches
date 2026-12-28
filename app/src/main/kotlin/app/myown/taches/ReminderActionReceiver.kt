package app.myown.taches

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import app.myown.core.android.util.Reminders
import app.myown.taches.data.SnoozeDelay
import kotlinx.coroutines.launch

/** Boutons d'une notification de rappel : terminer la tâche ou reporter le rappel, sans ouvrir l'appli. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val href = intent.getStringExtra(EXTRA_HREF) ?: return
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        NotificationManagerCompat.from(context).cancel(Reminders.notificationId(id))
        val app = context.applicationContext as TachesApp
        val done = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    ACTION_HOUR -> app.repository.snooze(id, href, SnoozeDelay.HOUR)
                    ACTION_TOMORROW -> app.repository.snooze(id, href, SnoozeDelay.TOMORROW)
                    else -> app.repository.completeFromReminder(href)
                }
            } finally { done.finish() }
        }
    }

    companion object {
        const val ACTION_DONE = "app.myown.taches.REMINDER_DONE"
        const val ACTION_HOUR = "app.myown.taches.REMINDER_HOUR"
        const val ACTION_TOMORROW = "app.myown.taches.REMINDER_TOMORROW"
        const val EXTRA_HREF = "href"
        const val EXTRA_ID = "id"
    }
}
