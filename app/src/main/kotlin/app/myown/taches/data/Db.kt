package app.myown.taches.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import app.myown.core.ical.ICalComponent
import app.myown.core.ical.ICalParser
import app.myown.core.ical.TaskTiming
import app.myown.core.ical.alarms
import app.myown.core.ical.date
import app.myown.core.ical.categories
import app.myown.core.ical.description
import app.myown.core.ical.dtStart
import app.myown.core.ical.due
import app.myown.core.ical.isCompleted
import app.myown.core.ical.isRecurring
import app.myown.core.ical.master
import app.myown.core.ical.parentUid
import app.myown.core.ical.priority
import app.myown.core.ical.summary
import app.myown.core.ical.ICalDate
import kotlinx.coroutines.flow.Flow
import java.time.ZoneId

/** Une liste de tâches = un agenda CalDAV qui accepte les VTODO. */
@Entity(tableName = "lists")
data class TaskList(
    @PrimaryKey val url: String,
    val name: String,
    val color: String?,
    val writable: Boolean,
    val shared: Boolean,
    val owner: String?,
    val syncToken: String?,
    val position: Int,
    val visible: Boolean = true,
)

object Pending { const val NONE = 0; const val UPSERT = 1; const val DELETE = 2 }

/**
 * Une tâche. [ics] est l'objet complet tel qu'il sera renvoyé au serveur ; [baseIcs] la dernière
 * version connue du serveur (pour fusionner en cas de modification concurrente). Les autres
 * colonnes sont dérivées de [ics] pour l'affichage et le tri.
 */
@Entity(tableName = "tasks", indices = [Index("listUrl"), Index("uid")])
data class TaskRow(
    @PrimaryKey val href: String,
    val listUrl: String,
    val uid: String,
    val etag: String?,
    val ics: String,
    val baseIcs: String?,
    val summary: String,
    val description: String?,
    val startDay: Long?,
    val startMinute: Int?,
    val dueDay: Long?,
    val dueMinute: Int?,
    val completed: Boolean,
    val completedAt: Long?,
    val priority: Int,
    val parentUid: String?,
    val categories: String,
    val recurring: Boolean,
    val hasAlarm: Boolean,
    val created: Long?,
    val pending: Int,
) {
    val timing: TaskTiming get() = when {
        startDay == null && dueDay == null -> TaskTiming.NONE
        startDay == null -> TaskTiming.DEADLINE
        dueDay == null || dueDay == startDay -> TaskTiming.DATE
        else -> TaskTiming.RANGE
    }
    val tags: List<String> get() = if (categories.isEmpty()) emptyList() else categories.split('\u001F')

    fun component(): ICalComponent? = runCatching { ICalParser.parse(ics).master("VTODO") }.getOrNull()

    companion object {
        fun from(href: String, listUrl: String, etag: String?, ics: String, baseIcs: String?, pending: Int, zone: ZoneId = ZoneId.systemDefault()): TaskRow? {
            val cal = runCatching { ICalParser.parse(ics) }.getOrNull() ?: return null
            val t = cal.master("VTODO") ?: return null
            val s = t.dtStart
            val d = t.due
            fun minute(x: ICalDate?) = x?.takeIf { !it.isAllDay }?.localDateTime(zone)?.toLocalTime()?.let { it.hour * 60 + it.minute }
            return TaskRow(
                href = href, listUrl = listUrl, uid = t.value("UID") ?: href.substringAfterLast('/').removeSuffix(".ics"),
                etag = etag, ics = ics, baseIcs = baseIcs,
                summary = t.summary ?: "", description = t.description,
                startDay = s?.localDate(zone)?.toEpochDay(), startMinute = minute(s),
                dueDay = d?.localDate(zone)?.toEpochDay(), dueMinute = minute(d),
                completed = t.isCompleted,
                completedAt = t.date("COMPLETED")?.epochMillis(zone),
                priority = t.priority, parentUid = t.parentUid,
                categories = t.categories.joinToString("\u001F"),
                recurring = t.isRecurring, hasAlarm = t.alarms.isNotEmpty(),
                created = t.date("CREATED")?.epochMillis(zone),
                pending = pending,
            )
        }
    }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM lists ORDER BY position, name")
    fun observeLists(): Flow<List<TaskList>>

    @Query("SELECT * FROM lists")
    suspend fun lists(): List<TaskList>

    @Upsert suspend fun upsertList(l: TaskList)

    @Query("DELETE FROM lists WHERE url = :url")
    suspend fun deleteList(url: String)

    @Query("UPDATE lists SET visible = :visible WHERE url = :url")
    suspend fun setListVisible(url: String, visible: Boolean)

    @Query("SELECT * FROM tasks WHERE pending != 2")
    fun observeTasks(): Flow<List<TaskRow>>

    @Query("SELECT * FROM tasks WHERE pending != 2")
    suspend fun tasks(): List<TaskRow>

    @Query("SELECT * FROM tasks WHERE href = :href")
    suspend fun task(href: String): TaskRow?

    @Query("SELECT * FROM tasks WHERE href = :href")
    fun observeTask(href: String): Flow<TaskRow?>

    @Query("SELECT * FROM tasks WHERE pending != 0")
    suspend fun pending(): List<TaskRow>

    @Query("SELECT * FROM tasks WHERE listUrl = :listUrl")
    suspend fun tasksOf(listUrl: String): List<TaskRow>

    @Upsert suspend fun upsert(t: TaskRow)

    @Upsert suspend fun upsertAll(t: List<TaskRow>)

    @Query("DELETE FROM tasks WHERE href = :href")
    suspend fun delete(href: String)

    @Query("DELETE FROM tasks WHERE listUrl = :listUrl")
    suspend fun deleteTasksOf(listUrl: String)

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM lists")
    suspend fun clearLists()
}

@Database(entities = [TaskList::class, TaskRow::class], version = 1, exportSchema = true)
abstract class TaskDb : RoomDatabase() {
    abstract fun dao(): TaskDao

    companion object {
        fun create(context: Context) = Room.databaseBuilder(context, TaskDb::class.java, "taches.db").build()
    }
}
