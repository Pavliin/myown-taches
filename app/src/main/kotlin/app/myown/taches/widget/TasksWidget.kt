package app.myown.taches.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.myown.core.android.util.Dates
import app.myown.core.android.util.tr
import app.myown.core.ical.TaskTiming
import app.myown.taches.Launch
import app.myown.taches.R
import app.myown.taches.TachesApp
import app.myown.taches.data.Section
import app.myown.taches.data.SectionKind
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRow
import app.myown.taches.data.TaskViews
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Contenu des deux onglets. [readOnly] : listes où rien ne peut être coché. */
data class WidgetContent(val today: List<Section>, val upcoming: List<Section>, val readOnly: Set<String> = emptySet())

/** « Aujourd'hui » suit la vue de l'appli, listes masquées comprises ; « À venir » montre les 3 jours suivants. */
internal fun widgetContent(tasks: List<TaskRow>, lists: List<TaskList>, horizon: Int?, day: LocalDate): WidgetContent {
    val shown = lists.filter { it.visible }.map { it.url }.toSet()
    val visible = tasks.filter { it.listUrl in shown }
    return WidgetContent(TaskViews.today(visible, day, horizon), TaskViews.nextDays(visible, day), lists.filter { !it.writable }.map { it.url }.toSet())
}

/** Widget des tâches, avec les onglets « Aujourd'hui » et « À venir ». Couleurs claires ou sombres selon le téléphone. */
class TasksWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val content = content(context.applicationContext as TachesApp)
        val initial = content.first()
        provideContent {
            val current by content.collectAsState(initial)
            GlanceTheme { TasksContent(current, currentState<Preferences>()[UPCOMING] == true) }
        }
    }

    /** Suit la base locale, l'horizon choisi et les demandes de [refresh] : un widget déjà actif se met à jour aussi. */
    private fun content(app: TachesApp): Flow<WidgetContent> =
        combine(tick, app.repository.tasks, app.repository.lists, app.prefs.horizon) { _, tasks, lists, horizon ->
            widgetContent(tasks, lists, horizon, LocalDate.now())
        }.flowOn(Dispatchers.Default)

    companion object {
        internal val UPCOMING = booleanPreferencesKey("upcoming")
        private val tick = MutableStateFlow(0)

        /** Après une modification, une synchro ou un changement de jour. Sans effet s'il n'y a pas de widget. */
        suspend fun refresh(context: Context) {
            tick.value++
            try {
                TasksWidget().updateAll(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Un widget en échec ne doit jamais empêcher un enregistrement ou une synchro.
            }
        }
    }
}

private val HREF = ActionParameters.Key<String>("href")
private val TAB = ActionParameters.Key<Boolean>("upcoming")

/** Coche la tâche comme dans l'appli : occurrence suivante, rappels et envoi compris. */
class CompleteTask : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val href = parameters[HREF] ?: return
        (context.applicationContext as TachesApp).repository.complete(href)
    }
}

/** Change d'onglet. Chaque widget posé garde le sien. */
class ChooseTab : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { it[TasksWidget.UPCOMING] = parameters[TAB] == true }
        TasksWidget().update(context, glanceId)
    }
}

private sealed class Line {
    data class Title(val section: Section) : Line()
    data class Task(val section: Section, val row: TaskRow) : Line()
}

@Composable
internal fun TasksContent(content: WidgetContent, upcoming: Boolean) {
    val context = LocalContext.current
    val sections = if (upcoming) content.upcoming else content.today
    val lines = sections.flatMap { s -> listOf(Line.Title(s)) + s.tasks.map { Line.Task(s, it) } }.take(80)
    Column(GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(start = 8.dp, top = 4.dp, end = 4.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Tab(tr(R.string.today), !upcoming, GlanceModifier.clickable(actionRunCallback<ChooseTab>(actionParametersOf(TAB to false))))
            Tab(tr(R.string.upcoming), upcoming, GlanceModifier.clickable(actionRunCallback<ChooseTab>(actionParametersOf(TAB to true))))
            Spacer(GlanceModifier.defaultWeight())
            Box(GlanceModifier.size(48.dp).clickable(actionStartActivity(Launch.newTask(context))), contentAlignment = Alignment.Center) {
                Image(ImageProvider(R.drawable.ic_add), tr(R.string.new_task), GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(GlanceTheme.colors.primary))
            }
        }
        if (lines.isEmpty()) {
            Text(
                tr(if (upcoming) R.string.nothing_in_3_days else R.string.nothing_for_today), modifier = GlanceModifier.fillMaxSize().padding(8.dp).clickable(actionStartActivity(Launch.open(context, null))),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            )
        } else LazyColumn(GlanceModifier.fillMaxSize()) {
            items(lines) { l ->
                when (l) {
                    is Line.Title -> SectionLine(l.section)
                    is Line.Task -> TaskLine(context, l.section, l.row, l.row.listUrl !in content.readOnly)
                }
            }
        }
    }
}

@Composable
private fun Tab(label: String, selected: Boolean, modifier: GlanceModifier) {
    val description = if (selected) tr(R.string.x_selected, label) else label
    Box(modifier.padding(horizontal = 8.dp, vertical = 12.dp).semantics { contentDescription = description }) {
        Text(label, maxLines = 1, style = TextStyle(
            color = if (selected) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant, fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        ))
    }
}

@Composable
private fun SectionLine(s: Section) {
    val title = s.day?.let { d -> Dates.relativeDay(d).let { if (it == Dates.short(d)) it else it + " · " + Dates.short(d) } } ?: s.titleRes?.let { tr(it, s.tasks.size) } ?: s.title
    Text(
        title, modifier = GlanceModifier.padding(start = 8.dp, top = 6.dp, bottom = 2.dp),
        style = TextStyle(color = if (s.kind == SectionKind.OVERDUE) GlanceTheme.colors.error else GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
    )
}

@Composable
private fun TaskLine(context: Context, section: Section, row: TaskRow, writable: Boolean) {
    val title = row.summary.ifEmpty { tr(R.string.untitled) }
    val detail = detail(section, row)
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val box = GlanceModifier.size(width = 40.dp, height = 44.dp)
        Box(if (writable) box.clickable(actionRunCallback<CompleteTask>(actionParametersOf(HREF to row.href))) else box, contentAlignment = Alignment.Center) {
            val color = when (row.priority) { in 1..4 -> GlanceTheme.colors.error; 0 -> GlanceTheme.colors.outline; else -> GlanceTheme.colors.primary }
            if (writable) Image(ImageProvider(R.drawable.ic_circle), tr(R.string.complete_x, title), GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(color))
        }
        Column(GlanceModifier.defaultWeight().padding(vertical = 4.dp).clickable(actionStartActivity(Launch.open(context, row.href)))) {
            Text(title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
            if (detail != null) Text(detail, maxLines = 1, style = TextStyle(color = if (section.kind == SectionKind.OVERDUE) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
        }
    }
}

/** Heure, ou échéance quand le titre de la section ne la dit pas déjà. */
private fun detail(section: Section, row: TaskRow): String? {
    val time = (row.dueMinute ?: row.startMinute)?.let { Dates.time(LocalTime.of(it / 60, it % 60)) }
    val due = row.dueDay?.let(LocalDate::ofEpochDay)
    return when {
        due != null && section.kind in setOf(SectionKind.OVERDUE, SectionKind.DEADLINES) -> listOfNotNull(Dates.relativeDay(due), time).joinToString(" ")
        section.kind == SectionKind.DAY && row.timing != TaskTiming.DATE -> listOfNotNull(tr(R.string.due), time).joinToString(" ")
        else -> time
    }
}

class TasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasksWidget()

    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetDayWorker.schedule(context)
    }
}

/** Met le widget à jour au changement de jour, puis se reprogramme tant qu'un widget est posé. */
class WidgetDayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        TasksWidget.refresh(applicationContext)
        if (GlanceAppWidgetManager(applicationContext).getGlanceIds(TasksWidget::class.java).isNotEmpty()) schedule(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            val wait = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).plusSeconds(30)
            WorkManager.getInstance(context).enqueueUniqueWork("widget-day", ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<WidgetDayWorker>().setInitialDelay(wait.toMillis(), TimeUnit.MILLISECONDS).build())
        }
    }
}
