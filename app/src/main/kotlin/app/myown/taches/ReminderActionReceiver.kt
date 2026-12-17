package app.myown.taches

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import app.myown.core.android.util.Reminders
import kotlinx.coroutines.launch

/** Bouton « Terminée » d'une notification de rappel : coche la tâche sans ouvrir l'appli. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val href = intent.getStringExtra(EXTRA_HREF) ?: return
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        NotificationManagerCompat.from(context).cancel(Reminders.notificationId(id))
        val app = context.applicationContext as TachesApp
        val done = goAsync()
        app.scope.launch {
            try { app.repository.completeFromReminder(href) } finally { done.finish() }
        }
    }

    companion object {
        const val ACTION_DONE = "app.myown.taches.REMINDER_DONE"
        const val EXTRA_HREF = "href"
        const val EXTRA_ID = "id"
    }
}
