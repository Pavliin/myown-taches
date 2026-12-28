package app.myown.taches

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.myown.core.android.auth.AccountStore
import app.myown.core.android.util.Reminders
import app.myown.core.dav.CalDavClient
import app.myown.core.dav.DavClient
import app.myown.core.dav.NcAccount
import app.myown.core.ical.Alarm
import app.myown.core.ical.ICalDate
import app.myown.core.ical.ICalParser
import app.myown.core.ical.alarms
import app.myown.core.ical.description
import app.myown.core.ical.due
import app.myown.core.ical.isCompleted
import app.myown.core.ical.master
import app.myown.core.ical.parentUid
import app.myown.core.ical.priority
import app.myown.core.ical.summary
import app.myown.core.ical.touch
import app.myown.taches.data.Pending
import app.myown.taches.data.SnoozeDelay
import app.myown.taches.data.TaskDb
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRepository
import app.myown.taches.data.TaskRow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Travail hors ligne, envoi au serveur, rappels et reports, avec un Android simulé et un faux serveur. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class RepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fake = FakeCalDav()
    private lateinit var db: TaskDb
    private lateinit var repo: TaskRepository
    private lateinit var url: String
    private val due = LocalDateTime.now().plusHours(5).withNano(0)

    @Before fun setUp() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        fake.server.start()
        url = fake.server.url("/cal/perso/").toString()
        db = Room.inMemoryDatabaseBuilder(context, TaskDb::class.java).allowMainThreadQueries().build()
        repo = TaskRepository(context, db, AccountStore(context, "test"))
        db.dao().upsertList(TaskList(url, "Perso", "#3366CC", true, false, null, "jeton", 0))
    }

    @After fun tearDown() { db.close(); fake.server.shutdown() }

    private suspend fun push() = repo.push(CalDavClient(DavClient(NcAccount(fake.server.url("/").toString(), "u", "p"), "test")))
    private suspend fun create(title: String = "Appeler Paul", parent: String? = null) = repo.save(null, url) { it.summary = title; it.parentUid = parent }!!
    private suspend fun synced(title: String = "Appeler Paul") = create(title).let { push(); fake.writes.clear(); now(it)!! }
    private suspend fun now(row: TaskRow) = db.dao().task(row.href)
    private fun path(row: TaskRow) = row.href.removePrefix(fake.server.url("/").toString().removeSuffix("/"))
    private fun onServer(row: TaskRow) = fake.objects[path(row)]?.second?.let { ICalParser.parse(it).master("VTODO") }

    /** Une autre appli modifie la tâche sur le serveur. */
    private fun changeElsewhere(row: TaskRow, edit: (app.myown.core.ical.ICalComponent) -> Unit) {
        val cal = ICalParser.parse(fake.objects.getValue(path(row)).second)
        cal.master("VTODO")!!.let { edit(it); it.touch() }
        fake.store(path(row), cal.serialize())
    }

    // ------------------------------------------------------------ Hors ligne puis envoi (TAC-13)

    @Test fun taskCreatedOfflineIsSentOnce() = runBlocking {
        val row = create()
        assertEquals(Pending.UPSERT, now(row)!!.pending)
        assertTrue(fake.objects.isEmpty())

        push(); push()
        assertEquals(listOf("PUT ${path(row)}"), fake.writes)
        assertEquals("Appeler Paul", onServer(row)!!.summary)
        assertEquals(Pending.NONE, now(row)!!.pending)
        assertEquals("\"1\"", now(row)!!.etag)
    }

    @Test fun conflictingEditsAreMerged() = runBlocking {
        val row = synced()
        repo.save(row, url) { it.summary = "Appeler Paul et Anne" }
        changeElsewhere(row) { it.priority = 1; it.description = "Au bureau" }

        push()
        for (t in listOf(onServer(row)!!, now(row)!!.component()!!)) {
            assertEquals("Appeler Paul et Anne", t.summary)
            assertEquals(1, t.priority)
            assertEquals("Au bureau", t.description)
        }
        assertEquals(Pending.NONE, now(row)!!.pending)
        // La version enregistrée est la bonne : la modification suivante part sans nouveau conflit.
        fake.writes.clear()
        repo.save(now(row), url) { it.summary = "Fini" }
        push()
        assertEquals(1, fake.writes.size)
        assertEquals("Fini", onServer(row)!!.summary)
    }

    @Test fun taskDeletedElsewhereButEditedHereComesBack() = runBlocking {
        val row = synced()
        repo.save(row, url) { it.summary = "Toujours utile" }
        fake.objects.clear()
        push()
        assertEquals("Toujours utile", onServer(row)!!.summary)
    }

    @Test fun offlineDeletionIsSentEvenIfTheTaskChangedElsewhere() = runBlocking {
        val row = synced()
        val sub = create("Trouver le numéro", parent = row.uid)
        push(); fake.writes.clear()
        changeElsewhere(row) { it.priority = 1 }

        repo.delete(now(row)!!)
        assertTrue(db.dao().tasks().isEmpty())
        assertEquals(2, fake.objects.size)
        push()
        assertTrue(fake.objects.isEmpty())
        assertNull(now(row)); assertNull(now(sub))
    }

    @Test fun taskDeletedBeforeBeingSentLeavesNoTrace() = runBlocking {
        repo.delete(create())
        push()
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun undoStillWorksOnceTheChangeWasSent() = runBlocking {
        val row = synced()
        val undo = repo.toggle(row)!!
        push()
        assertTrue(onServer(row)!!.isCompleted)
        repo.undo(undo); push()
        assertFalse(onServer(row)!!.isCompleted)
        assertFalse(now(row)!!.completed)
    }

    /** Case du widget et bouton de notification : un double appui ne rouvre pas la tâche. */
    @Test fun completingTwiceKeepsTheTaskDone() = runBlocking {
        val row = create()
        repo.complete(row.href); repo.complete(row.href)
        assertTrue(now(row)!!.completed)
    }

    @Test fun undoingADeletionBringsBackSubtasks() = runBlocking {
        val row = synced()
        create("Trouver le numéro", parent = row.uid)
        push()
        val gone = repo.delete(now(row)!!)
        push()
        assertTrue(fake.objects.isEmpty())
        repo.restore(gone); push()
        assertEquals(setOf("Appeler Paul", "Trouver le numéro"), db.dao().tasks().map { it.summary }.toSet())
        assertEquals(2, fake.objects.size)
    }

    // ------------------------------------------------------------ Rappels et reports (TAC-11)

    private fun alarms() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.action == "app.myown.REMINDER" }

    private suspend fun withReminder() = repo.save(null, url) {
        it.summary = "Appeler Paul"; it.due = ICalDate.zoned(due); it.alarms = listOf(Alarm(Duration.ofHours(-1), relatedToEnd = true))
    }!!

    @Test fun remindersFollowChangesOffline() = runBlocking {
        val row = withReminder()
        assertEquals(listOf(ICalDate.zoned(due.minusHours(1)).epochMillis()), alarms().map { it.triggerAtTime })
        repo.toggle(row)
        assertTrue(alarms().isEmpty())
    }

    @Test fun snoozeDelays() {
        val now = ZonedDateTime.of(2026, 12, 28, 23, 30, 0, 0, ZoneId.of("Europe/Paris"))
        assertEquals(now.plusHours(1), SnoozeDelay.HOUR.from(now))
        assertEquals(LocalDateTime.of(2026, 12, 29, 9, 0), SnoozeDelay.TOMORROW.from(now).toLocalDateTime())
    }

    @Test fun snoozeSurvivesRestartAndLeavesTheTaskAlone() = runBlocking {
        val row = withReminder()
        push()
        val before = now(row)!!
        val at = ZonedDateTime.now().withNano(0)
        repo.snooze("${row.uid}#0", row.href, SnoozeDelay.TOMORROW, at)
        val expected = SnoozeDelay.TOMORROW.from(at).toInstant().toEpochMilli()
        assertTrue(expected in alarms().map { it.triggerAtTime })
        assertEquals(before, now(row))

        // Redémarrage : Android oublie les alarmes, l'appli repart de ce qu'elle a gardé.
        Reminders.replaceAll(context, emptyList())
        assertTrue(alarms().isEmpty())
        TaskRepository(context, db, AccountStore(context, "test")).scheduleReminders()
        assertTrue(expected in alarms().map { it.triggerAtTime })

        // Reporter encore le même rappel remplace le premier report.
        val id = repo.snoozes.all().single().id
        repo.snooze(id, row.href, SnoozeDelay.HOUR, at)
        assertEquals(id, repo.snoozes.all().single().id)
        assertFalse(expected in alarms().map { it.triggerAtTime })
    }

    @Test fun missedSnoozeRingsSoonAndCompletedTaskStaysQuiet() = runBlocking {
        val row = create()
        repo.snooze("${row.uid}#0", row.href, SnoozeDelay.HOUR, ZonedDateTime.now().minusHours(3))
        assertTrue(alarms().single().triggerAtTime <= System.currentTimeMillis() + 5_000)
        repo.toggle(row)
        assertTrue(alarms().isEmpty())
        assertTrue(repo.snoozes.all().isEmpty())
    }

    @Test fun shownSnoozeIsForgottenAndOffersThreeButtons() = runBlocking {
        val row = create()
        val app = context as TachesApp
        app.repository.snoozes.add("${row.uid}#0", 1, row.href)
        val id = app.repository.snoozes.all().single().id
        Reminders.show(context, id, row.summary, "", row.href)
        assertTrue(app.repository.snoozes.all().isEmpty())

        val n = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals(3, n.actions.size)
        assertEquals(3, n.actions.map { shadowOf(it.actionIntent).savedIntent.action }.toSet().size)
    }
}
