package app.myown.taches.data

import app.myown.core.android.util.tr
import app.myown.taches.R
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.myown.core.android.auth.AccountStore
import app.myown.core.android.util.Reminders
import app.myown.core.dav.CalDavClient
import app.myown.core.dav.DavException
import app.myown.core.ical.ICalComponent
import app.myown.core.ical.ICalDate
import app.myown.core.ical.ICalFactory
import app.myown.core.ical.ICalMerge
import app.myown.core.ical.ICalParser
import app.myown.core.ical.alarms
import app.myown.core.ical.completeOccurrence
import app.myown.core.ical.dtStart
import app.myown.core.ical.due
import app.myown.core.ical.markCompleted
import app.myown.core.ical.master
import app.myown.core.ical.summary
import app.myown.core.ical.touch
import app.myown.taches.TachesApp
import app.myown.taches.widget.TasksWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Source de vérité de l'appli : la base locale. Chaque modification y est écrite tout de suite
 * (l'écran réagit sans attendre le réseau) et marquée « à envoyer » ; la synchro pousse ensuite
 * les changements puis récupère ceux du serveur.
 */
class TaskRepository(private val context: Context, private val db: TaskDb, private val store: AccountStore) {

    private val dao = db.dao()
    private val mutex = Mutex()
    val snoozes = Snoozes(context)

    sealed class SyncState {
        data object Idle : SyncState()
        data object Running : SyncState()
        data class Failed(val message: String) : SyncState()
    }

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state

    val lists = dao.observeLists()
    val tasks = dao.observeTasks()
    fun task(href: String) = dao.observeTask(href)

    // ------------------------------------------------------------ Modifications locales

    /** Crée ou modifie une tâche. [edit] reçoit le VTODO à modifier (nouveau ou existant). */
    suspend fun save(existing: TaskRow?, listUrl: String, edit: (ICalComponent) -> Unit): TaskRow? {
        val cal = existing?.let { runCatching { ICalParser.parse(it.ics) }.getOrNull() }
            ?: ICalFactory.newCalendar(ICalFactory.newComponent("VTODO"))
        val todo = cal.master("VTODO") ?: return null
        edit(todo)
        todo.touch(bumpSequence = existing != null)
        val ics = cal.serialize()
        if (existing != null && existing.listUrl != listUrl) {
            // Changement de liste : même UID, nouvel objet dans l'autre collection, ancien supprimé.
            markDeleted(existing)
            val href = listUrl + existing.uid + ".ics"
            val row = TaskRow.from(href, listUrl, null, ics, null, Pending.UPSERT) ?: return null
            dao.upsert(row)
            changedLocally()
            return row
        }
        val href = existing?.href ?: (listUrl + todo.value("UID") + ".ics")
        val row = TaskRow.from(href, listUrl, existing?.etag, ics, existing?.baseIcs, Pending.UPSERT) ?: return null
        dao.upsert(row)
        changedLocally()
        return row
    }

    /** Après chaque modification : les rappels suivent tout de suite, même hors ligne, puis l'envoi est demandé. */
    private suspend fun changedLocally() {
        scheduleReminders()
        TasksWidget.refresh(context)
        requestSync()
    }

    /**
     * Coche / décoche. Une tâche récurrente avance à l'occurrence suivante et une copie terminée
     * est créée pour l'historique. Renvoie de quoi annuler.
     */
    suspend fun toggle(row: TaskRow): Undo? {
        val cal = runCatching { ICalParser.parse(row.ics) }.getOrNull() ?: return null
        val todo = cal.master("VTODO") ?: return null
        var created: TaskRow? = null
        if (row.completed) {
            todo.markCompleted(false)
        } else {
            val history = todo.completeOccurrence()
            if (history != null) {
                val hcal = ICalFactory.newCalendar(history)
                // Les VTIMEZONE de l'original suivent la copie.
                cal.children("VTIMEZONE").forEach { hcal.components.add(0, it.deepCopy()) }
                val href = row.listUrl + history.value("UID") + ".ics"
                created = TaskRow.from(href, row.listUrl, null, hcal.serialize(), null, Pending.UPSERT)
                created?.let { dao.upsert(it) }
            }
        }
        val updated = TaskRow.from(row.href, row.listUrl, row.etag, cal.serialize(), row.baseIcs, Pending.UPSERT) ?: return null
        dao.upsert(updated)
        if (!row.completed) snoozes.clear(row.href)
        changedLocally()
        return Undo(row, created?.href)
    }

    /** « Terminée » depuis une notification ou le widget : coche la tâche (si elle ne l'est pas déjà) et retire ses autres rappels. */
    suspend fun complete(href: String) {
        val row = dao.task(href) ?: return
        if (!row.completed) toggle(row)
    }

    /** Fait revenir un rappel plus tard. La tâche ne change pas, rien ne part au serveur. */
    suspend fun snooze(reminderId: String, href: String, delay: SnoozeDelay, now: ZonedDateTime = ZonedDateTime.now()) {
        snoozes.add(reminderId, delay.from(now).toInstant().toEpochMilli(), href)
        scheduleReminders()
    }

    data class Undo(val previous: TaskRow, val createdHref: String?)

    suspend fun undo(u: Undo) {
        u.createdHref?.let { h -> dao.task(h)?.let { markDeleted(it) } }
        val cal = ICalParser.parse(u.previous.ics)
        cal.master("VTODO")?.touch()
        // La coche a pu partir au serveur entre-temps : on repart de sa version, sinon la fusion la garderait.
        val now = dao.task(u.previous.href)
        dao.upsert(u.previous.copy(ics = cal.serialize(), etag = now?.etag, baseIcs = now?.baseIcs, pending = Pending.UPSERT))
        changedLocally()
    }

    /** Supprime la tâche et ses sous-tâches, comme sur le web. Renvoie tout ce qui a été retiré, pour [restore]. */
    suspend fun delete(row: TaskRow): List<TaskRow> {
        val gone = dao.tasks().filter { it.parentUid == row.uid && it.listUrl == row.listUrl } + row
        gone.forEach { markDeleted(it) }
        changedLocally()
        return gone
    }

    /** Annule une suppression, même déjà envoyée au serveur. */
    suspend fun restore(rows: List<TaskRow>) {
        rows.forEach { row ->
            val now = dao.task(row.href)
            dao.upsert(row.copy(etag = now?.etag, baseIcs = now?.baseIcs, pending = Pending.UPSERT))
        }
        changedLocally()
    }

    private suspend fun markDeleted(row: TaskRow) {
        if (row.etag == null && row.baseIcs == null) dao.delete(row.href) // jamais envoyée
        else dao.upsert(row.copy(pending = Pending.DELETE))
    }

    suspend fun setListVisible(url: String, visible: Boolean) { dao.setListVisible(url, visible); TasksWidget.refresh(context) }

    suspend fun createList(name: String, color: String): String? {
        val dav = store.client() ?: return null
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "liste" } + "-" + UUID.randomUUID().toString().take(6)
        val url = CalDavClient(dav).createCalendar(slug, name, color, listOf("VTODO"))
        sync()
        return url
    }

    suspend fun clearLocal() {
        dao.clearTasks(); dao.clearLists(); snoozes.clearAll()
        Reminders.replaceAll(context, emptyList())
        TasksWidget.refresh(context)
    }

    // ------------------------------------------------------------ Synchronisation

    fun requestSync() = app.myown.core.android.util.SyncNow.request(context, SyncWorker::class.java, 30)

    fun schedulePeriodic() {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("sync-periodic", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    suspend fun sync(): Boolean = mutex.withLock {
        val dav = store.client() ?: return false
        val cal = CalDavClient(dav)
        _state.value = SyncState.Running
        try {
            val remote = cal.listCalendars().filter { it.supportsTodos }
            val local = dao.lists().associateBy { it.url }
            remote.forEachIndexed { i, r ->
                val l = local[r.url]
                dao.upsertList(
                    TaskList(r.url, r.displayName, r.color, r.writable, r.isShared, r.ownerDisplayName, l?.syncToken, r.order ?: (100 + i), l?.visible ?: true),
                )
            }
            (local.keys - remote.map { it.url }.toSet()).forEach { gone -> dao.deleteTasksOf(gone); dao.deleteList(gone) }

            // Des tâches partent vers Nextcloud : l'Agenda sera prévenu après la synchro.
            val sentTasks = dao.pending().isNotEmpty()
            push(cal)

            for (list in dao.lists()) {
                val res = cal.sync(list.url, list.syncToken)
                val pendingHrefs = dao.tasksOf(list.url).filter { it.pending != Pending.NONE }.map { it.href }.toSet()
                if (res.fullResync) {
                    // Synchro complète : tout ce qui n'est plus sur le serveur disparaît (sauf nos envois en attente).
                    val serverHrefs = res.changed.map { dav.resolve(it.href).toString() }.toSet()
                    dao.tasksOf(list.url).filter { it.pending == Pending.NONE && it.href !in serverHrefs }.forEach { dao.delete(it.href) }
                }
                val rows = res.changed.mapNotNull { o ->
                    val href = dav.resolve(o.href).toString()
                    if (href in pendingHrefs || o.data == null) null
                    else TaskRow.from(href, list.url, o.etag, o.data!!, o.data, Pending.NONE)
                }
                dao.upsertAll(rows)
                res.deletedHrefs.map { dav.resolve(it).toString() }.filter { it !in pendingHrefs }.forEach { dao.delete(it) }
                dao.upsertList(list.copy(syncToken = res.newToken ?: list.syncToken))
            }
            scheduleReminders()
            TasksWidget.refresh(context)
            _state.value = SyncState.Idle
            if (sentTasks) app.myown.core.android.util.SyncNudge.send(context, app.myown.core.android.util.SyncNudge.AGENDA)
            return true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _state.value = SyncState.Failed(app.myown.core.android.auth.describe(e))
            if (e is DavException && e.code == 401) throw e
            return false
        }
    }

    internal suspend fun push(cal: CalDavClient) {
        for (row in dao.pending()) {
            try {
                if (row.pending == Pending.DELETE) {
                    try { cal.delete(row.href, row.etag) } catch (e: DavException) {
                        if (e.code == 412) cal.delete(row.href, null) else throw e
                    }
                    dao.delete(row.href)
                    continue
                }
                val etag = try {
                    cal.put(row.href, row.ics, row.etag)
                } catch (e: DavException) {
                    if (e.code != 412) throw e
                    // Modifiée ailleurs entre-temps : fusion propriété par propriété puis nouvel essai.
                    val remote = cal.multiget(row.listUrl, listOf(cal.dav.resolve(row.href).encodedPath)).firstOrNull()
                    if (remote?.data == null) {
                        cal.put(row.href, row.ics, null)
                    } else {
                        val merged = ICalMerge.merge(row.baseIcs ?: remote.data!!, row.ics, remote.data!!)
                        val e2 = cal.put(row.href, merged, remote.etag)
                        dao.upsert(TaskRow.from(row.href, row.listUrl, e2, merged, merged, Pending.NONE) ?: row)
                        continue
                    }
                }
                val current = dao.task(row.href)
                // Si l'utilisateur a encore modifié la tâche pendant l'envoi, elle reste « à envoyer ».
                if (current != null && current.ics == row.ics) {
                    dao.upsert(current.copy(etag = etag ?: current.etag, baseIcs = row.ics, pending = Pending.NONE))
                }
            } catch (e: DavException) {
                if (e.code == 401) throw e
                if (e.code == 403 || e.code == 404) dao.upsert(row.copy(pending = Pending.NONE)) // liste en lecture seule ou supprimée : on abandonne l'envoi
            }
        }
    }

    /** Programme les rappels (VALARM) des tâches ouvertes. Les jours entiers sonnent à 9 h. */
    suspend fun scheduleReminders() {
        val zone = ZoneId.systemDefault()
        val open = dao.tasks().filter { !it.completed }
        val list = open.filter { it.hasAlarm }.flatMap { row ->
            val t = row.component() ?: return@flatMap emptyList()
            t.alarms.mapIndexedNotNull { i, a ->
                val at = a.absolute?.epochMillis(zone) ?: run {
                    val base: ICalDate = (if (a.relatedToEnd) t.due ?: t.dtStart else t.dtStart ?: t.due) ?: return@mapIndexedNotNull null
                    val ldt = if (base.isAllDay) base.localDate(zone).atTime(LocalTime.of(9, 0)) else base.localDateTime(zone)
                    ldt.plus(a.trigger).atZone(zone).toInstant().toEpochMilli()
                }
                Reminders.Reminder("${row.uid}#$i", at, t.summary ?: tr(R.string.task), tr(R.string.task_reminder), row.href)
            }
        }
        Reminders.replaceAll(context, list + snoozed(open.associateBy { it.href }))
    }

    /** Reports à programmer. Ceux dont la tâche est terminée, supprimée ou en retard de plus d'un jour sont oubliés. */
    private fun snoozed(open: Map<String, TaskRow>): List<Reminders.Reminder> {
        val now = System.currentTimeMillis()
        val (keep, drop) = snoozes.all().partition { it.href in open && it.atMillis > now - TimeUnit.DAYS.toMillis(1) }
        snoozes.remove(drop)
        // L'heure est passée téléphone éteint : le rappel s'affiche dès que possible.
        return keep.map { Reminders.Reminder(it.id, maxOf(it.atMillis, now + 5_000), open.getValue(it.href).summary.ifEmpty { tr(R.string.task) }, tr(R.string.task_reminder), it.href) }
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TachesApp
        return try {
            if (app.repository.sync()) Result.success() else Result.retry()
        } catch (e: DavException) {
            Result.failure() // 401 : accès révoqué, l'écran propose de se reconnecter
        }
    }
}
