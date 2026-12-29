package app.myown.taches

import app.myown.core.android.util.Tr
import app.myown.core.android.util.tr
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.myown.core.android.auth.AccountStore
import app.myown.core.android.ui.UiPrefs
import app.myown.core.android.util.ReminderHost
import app.myown.core.android.util.Reminders
import app.myown.taches.data.TaskDb
import app.myown.taches.data.TaskRepository
import app.myown.taches.widget.TasksWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class TachesApp : Application(), ReminderHost {
    val userAgent by lazy { "MyOwn Tâches/${BuildConfig.VERSION_NAME} (Android)" }
    val store by lazy { AccountStore(this, userAgent) }
    val uiPrefs by lazy { UiPrefs(this) }
    val prefs by lazy { TaskPrefs(this) }
    val db by lazy { TaskDb.create(this) }
    val repository by lazy { TaskRepository(this, db, store) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Tr.init(this)
        Reminders.ensureChannel(this, tr(R.string.task_reminders))
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (store.current.value != null) repository.requestSync()
            }
        })
        if (store.current.value != null) repository.schedulePeriodic()
        // L'horizon des échéances change ce que montre le widget.
        scope.launch { prefs.horizon.drop(1).collect { TasksWidget.refresh(this@TachesApp) } }
    }

    override fun rescheduleReminders() { scope.launch { repository.scheduleReminders() } }
    override val notificationIcon: Int get() = R.drawable.ic_notification
    override fun launchIntent(context: Context, deepLink: String?): Intent = Launch.open(context, deepLink)

    /** Appelé quand un rappel s'affiche. Android montre trois boutons au plus. */
    override fun reminderActions(context: Context, id: String, deepLink: String?): List<NotificationCompat.Action> {
        val href = deepLink ?: return emptyList()
        repository.snoozes.shown(id)
        fun button(action: String, label: Int): NotificationCompat.Action {
            val i = Intent(context, ReminderActionReceiver::class.java)
                .setAction(action)
                .setData(Uri.fromParts("myown-reminder-done", id, null))
                .putExtra(ReminderActionReceiver.EXTRA_HREF, href)
                .putExtra(ReminderActionReceiver.EXTRA_ID, id)
            val pi = PendingIntent.getBroadcast(context, id.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Action.Builder(0, tr(label), pi).build()
        }
        return listOf(
            button(ReminderActionReceiver.ACTION_DONE, R.string.done),
            button(ReminderActionReceiver.ACTION_HOUR, R.string.in_1_hour),
            button(ReminderActionReceiver.ACTION_TOMORROW, R.string.tomorrow_9am),
        )
    }
}

/** Réglages propres à l'appli Tâches. */
class TaskPrefs(context: Context) {
    private val p = context.getSharedPreferences("taches", Context.MODE_PRIVATE)
    val defaultList = MutableStateFlow(p.getString("defaultList", null))
    /** Horizon des échéances dans « Aujourd'hui », en jours (null = toutes). */
    val horizon = MutableStateFlow(p.getInt("horizon", 14).takeIf { it > 0 })
    val showDone = MutableStateFlow(p.getBoolean("showDone", true))

    fun setDefaultList(url: String?) { p.edit().putString("defaultList", url).apply(); defaultList.value = url }
    fun setHorizon(days: Int?) { p.edit().putInt("horizon", days ?: 0).apply(); horizon.value = days }
    fun setShowDone(b: Boolean) { p.edit().putBoolean("showDone", b).apply(); showDone.value = b }
}
