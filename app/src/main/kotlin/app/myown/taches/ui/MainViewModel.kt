package app.myown.taches.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.myown.core.android.auth.describe
import app.myown.core.ical.ICalDate
import app.myown.core.ical.categories
import app.myown.core.ical.description
import app.myown.core.ical.dtStart
import app.myown.core.ical.due
import app.myown.core.ical.parentUid
import app.myown.core.ical.priority
import app.myown.core.ical.rrule
import app.myown.core.ical.summary
import app.myown.core.text.QuickAdd
import app.myown.taches.TachesApp
import app.myown.taches.data.Section
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRepository
import app.myown.taches.data.TaskRow
import app.myown.taches.data.TaskViews
import app.myown.taches.data.View
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MainViewModel(private val app: TachesApp) : ViewModel() {
    private val repo = app.repository
    val view = MutableStateFlow<View>(View.Today)
    val syncState: StateFlow<TaskRepository.SyncState> = repo.state
    val messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)

    val lists: StateFlow<List<TaskList>> = repo.lists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tasks: StateFlow<List<TaskRow>> = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val today = MutableStateFlow(LocalDate.now())

    data class Screen(val sections: List<Section>, val counts: Map<String, Int>, val loaded: Boolean)

    val screen: StateFlow<Screen> = combine(view, tasks, lists, app.prefs.horizon, combine(app.prefs.showDone, today) { a, b -> a to b }) { v, all, ls, horizon, (showDone, day) ->
        val visibleUrls = ls.filter { it.visible }.map { it.url }.toSet()
        val visible = all.filter { it.listUrl in visibleUrls }
        val sections = when (v) {
            View.Today -> TaskViews.today(visible, day, horizon)
            View.Upcoming -> TaskViews.upcoming(visible, day)
            View.All -> TaskViews.allByList(visible, ls)
            View.NoDate -> TaskViews.noDate(visible)
            View.Done -> TaskViews.done(visible)
            is View.List -> TaskViews.list(all, v.url, showDone)
            is View.Tag -> TaskViews.tag(all, ls, v.name)
        }
        Screen(sections, TaskViews.counts(visible, day, horizon), loaded = ls.isNotEmpty() || all.isNotEmpty())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Screen(emptyList(), emptyMap(), false))

    sealed class UiMessage {
        data class Completed(val title: String, val undo: TaskRepository.Undo) : UiMessage()
        data class Deleted(val title: String, val rows: List<TaskRow>) : UiMessage()
        data class Error(val text: String) : UiMessage()
    }

    private var beforeTag: View = View.Today

    /** Affiche les tâches d'une étiquette ; [leaveTag] revient à la vue d'avant. */
    fun openTag(tag: String) {
        if (view.value !is View.Tag) beforeTag = view.value
        view.value = View.Tag(tag)
    }

    fun leaveTag() { view.value = beforeTag }

    fun refreshDay() { today.value = LocalDate.now() }

    fun refresh() = viewModelScope.launch { repo.sync() }

    fun toggle(row: TaskRow) = viewModelScope.launch {
        val u = repo.toggle(row) ?: return@launch
        if (!row.completed) messages.tryEmit(UiMessage.Completed(row.summary, u))
    }

    fun undo(u: TaskRepository.Undo) = viewModelScope.launch { repo.undo(u) }

    fun delete(row: TaskRow) = viewModelScope.launch {
        messages.tryEmit(UiMessage.Deleted(row.summary, repo.delete(row)))
    }

    fun restore(rows: List<TaskRow>) = viewModelScope.launch { repo.restore(rows) }

    /** Liste où créer une nouvelle tâche selon la vue courante. */
    fun targetList(): String? {
        val writable = lists.value.filter { it.writable }
        (view.value as? View.List)?.url?.let { u -> if (writable.any { it.url == u }) return u }
        app.prefs.defaultList.value?.let { u -> if (writable.any { it.url == u }) return u }
        return writable.firstOrNull { it.name.trim().lowercase() in TASK_LIST_NAMES }?.url ?: writable.firstOrNull()?.url
    }

    /** Création depuis la saisie rapide. Depuis « Aujourd'hui », une tâche sans date est datée du jour. */
    fun quickAdd(listUrl: String, parsed: QuickAdd.Result, notes: String = "", parentUid: String? = null) = viewModelScope.launch {
        if (parsed.title.isBlank()) return@launch
        val date = parsed.date ?: if (view.value == View.Today && parentUid == null) LocalDate.now() else null
        repo.save(null, listUrl) { t ->
            t.summary = parsed.title
            if (notes.isNotEmpty()) t.description = notes
            if (date != null) {
                val d: ICalDate = parsed.time?.let { ICalDate.zoned(LocalDateTime.of(date, it), ZoneId.systemDefault()) } ?: ICalDate.Day(date)
                if (parsed.kind == QuickAdd.Kind.DATE) t.dtStart = d
                t.due = d
            }
            if (parsed.priority > 0) t.priority = parsed.priority
            if (parsed.tags.isNotEmpty()) t.categories = parsed.tags
            parsed.rrule?.let { t.rrule = it }
            parentUid?.let { t.parentUid = it }
        }
    }

    /** Crée la liste ; par défaut on l'ouvre, sinon [onCreated] reçoit son adresse (choix de liste d'une tâche). */
    fun createList(name: String, color: String, onCreated: ((String) -> Unit)? = null) = viewModelScope.launch {
        try {
            repo.createList(name, color)?.let { url -> if (onCreated != null) onCreated(url) else view.value = View.List(url) }
        } catch (e: Exception) {
            messages.tryEmit(UiMessage.Error(describe(e)))
        }
    }

    fun setListVisible(url: String, visible: Boolean) = viewModelScope.launch { repo.setListVisible(url, visible) }
}

/** Nom de la liste prise par défaut, en français ou en anglais. */
private val TASK_LIST_NAMES = setOf("tâches", "taches", "tasks")
