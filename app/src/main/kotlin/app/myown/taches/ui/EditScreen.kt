package app.myown.taches.ui

import app.myown.core.android.util.Tr
import app.myown.core.android.util.tr
import app.myown.taches.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.myown.core.android.ui.ColorDot
import app.myown.core.android.ui.DatePickerModal
import app.myown.core.android.ui.RecurrenceDialog
import app.myown.core.android.ui.TimePickerModal
import app.myown.core.android.ui.describeRule
import app.myown.core.android.ui.parseColor
import app.myown.core.android.util.Dates
import app.myown.core.ical.Alarm
import app.myown.core.ical.ICalComponent
import app.myown.core.ical.ICalDate
import app.myown.core.ical.RRule
import app.myown.core.ical.TaskTiming
import app.myown.core.ical.alarms
import app.myown.core.ical.categories
import app.myown.core.ical.description
import app.myown.core.ical.dtStart
import app.myown.core.ical.due
import app.myown.core.ical.parentUid
import app.myown.core.ical.priority
import app.myown.core.ical.rrule
import app.myown.core.ical.summary
import app.myown.core.ical.taskTiming
import app.myown.core.text.QuickAdd
import app.myown.taches.TachesApp
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** État éditable d'une tâche, construit depuis le VTODO. */
private data class Draft(
    val title: String = "",
    val notes: String = "",
    val listUrl: String? = null,
    val timing: TaskTiming = TaskTiming.NONE,
    val start: LocalDate? = null,
    val startTime: LocalTime? = null,
    val due: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val rule: RRule? = null,
    val fromCompletion: Boolean = false,
    val priority: Int = 0,
    val tags: List<String> = emptyList(),
    val reminder: ReminderChoice = ReminderChoice.NONE,
    val parentUid: String? = null,
)

private enum class ReminderChoice(private val labelRes: Int, val trigger: Duration?) {
    NONE(R.string.none, null),
    AT(R.string.at_the_time_9_am_if_all_day, Duration.ZERO),
    M15(R.string.n15_minutes_before, Duration.ofMinutes(-15)),
    H1(R.string.n1_hour_before, Duration.ofHours(-1)),
    D1(R.string.the_day_before, Duration.ofDays(-1)),
    CUSTOM(R.string.custom_kept, null);

    val label: String get() = tr(labelRes)
}

private fun draftOf(t: ICalComponent?, row: TaskRow?, defaultList: String?, zone: ZoneId): Draft {
    if (t == null) return Draft(listUrl = defaultList)
    val s = t.dtStart
    val d = t.due
    fun time(x: ICalDate?) = x?.takeIf { !it.isAllDay }?.localDateTime(zone)?.toLocalTime()
    val alarms = t.alarms
    val reminder = when {
        alarms.isEmpty() -> ReminderChoice.NONE
        alarms.size == 1 && alarms[0].absolute == null -> ReminderChoice.entries.firstOrNull { it.trigger == alarms[0].trigger } ?: ReminderChoice.CUSTOM
        else -> ReminderChoice.CUSTOM
    }
    return Draft(
        title = t.summary ?: "", notes = t.description ?: "", listUrl = row?.listUrl ?: defaultList,
        timing = t.taskTiming(zone), start = s?.localDate(zone), startTime = time(s), due = d?.localDate(zone), dueTime = time(d),
        rule = t.rrule, fromCompletion = t.value("X-MYOWN-REPEAT-FROM").equals("COMPLETION", true),
        priority = t.priority, tags = t.categories, reminder = reminder, parentUid = t.parentUid,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(app: TachesApp, href: String?, initialList: String?, parentUid: String?, initialText: String? = null, initialNotes: String = "", onClose: () -> Unit, onOpenTask: (String) -> Unit) {
    val repo = app.repository
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()
    val lists by repo.lists.collectAsState(initial = emptyList())
    val allTasks by repo.tasks.collectAsState(initial = emptyList())
    var row by remember { mutableStateOf<TaskRow?>(null) }
    var loaded by remember { mutableStateOf(href == null) }
    var initial by remember { mutableStateOf(Draft()) }
    var draft by remember { mutableStateOf(Draft(listUrl = initialList, parentUid = parentUid)) }
    var currentHref by rememberSaveable { mutableStateOf(href) }

    LaunchedEffect(href) {
        if (href != null) {
            val r = app.db.dao().task(href)
            row = r
            val d = draftOf(r?.component(), r, initialList, zone)
            initial = d; draft = d
        } else {
            initial = Draft(listUrl = initialList, parentUid = parentUid)
            // Venu de la saisie rapide (« Plus d'options ») : on garde ce qui était déjà tapé.
            draft = initialText?.let { draftFromQuickAdd(QuickAdd.parse(it, lang = QuickAdd.Lang.of(Tr.locale)), initial) } ?: initial
            if (initialNotes.isNotEmpty()) draft = draft.copy(notes = initialNotes)
        }
        loaded = true
    }

    val list = lists.firstOrNull { it.url == draft.listUrl }
    val readOnly = list?.writable == false
    val subtasks = remember(allTasks, row) { row?.let { r -> allTasks.filter { it.parentUid == r.uid && it.listUrl == r.listUrl } }.orEmpty() }

    suspend fun persist(): TaskRow? {
        if (readOnly || draft == initial && row != null) return row
        if (draft.title.isBlank()) return row
        val listUrl = draft.listUrl ?: return row
        val datesChanged = listOf(draft.timing, draft.start, draft.startTime, draft.due, draft.dueTime) !=
            listOf(initial.timing, initial.start, initial.startTime, initial.due, initial.dueTime) || row == null
        val saved = repo.save(row, listUrl) { t ->
            t.summary = draft.title.trim()
            t.description = draft.notes
            if (datesChanged) applyTiming(t, draft, zone)
            t.rrule = if (draft.timing == TaskTiming.NONE) null else draft.rule
            t.set("X-MYOWN-REPEAT-FROM", if (draft.fromCompletion && draft.rule != null) "COMPLETION" else null)
            t.priority = draft.priority
            t.categories = draft.tags
            t.parentUid = draft.parentUid
            if (draft.reminder != ReminderChoice.CUSTOM && draft.reminder != initial.reminder || datesChanged && draft.reminder != ReminderChoice.CUSTOM) {
                t.alarms = draft.reminder.trigger?.takeIf { draft.timing != TaskTiming.NONE }
                    ?.let { listOf(Alarm(it, relatedToEnd = draft.timing != TaskTiming.DATE)) } ?: emptyList()
            }
        }
        row = saved; initial = draft
        currentHref = saved?.href
        return saved
    }

    fun close() { scope.launch { persist(); onClose() } }
    BackHandler { close() }

    var confirmDelete by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<String?>(null) }
    var recurrence by remember { mutableStateOf(false) }
    var listMenu by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    var reminderMenu by remember { mutableStateOf(false) }
    var priorityMenu by remember { mutableStateOf(false) }
    var newTag by remember { mutableStateOf("") }
    var newSub by remember { mutableStateOf("") }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (href == null) tr(R.string.new_task) else if (readOnly) tr(R.string.task_read_only) else tr(R.string.edit)) },
            navigationIcon = { IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.save_and_go_back)) } },
            actions = {
                if (row != null && !readOnly) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, tr(R.string.delete)) }
                // Bouton explicite : le retour enregistre aussi, mais ce n'est pas évident.
                if (!readOnly && (row == null || draft != initial)) {
                    TextButton(onClick = ::close, enabled = draft.title.isNotBlank() && draft.listUrl != null) {
                        Text(if (row == null) tr(R.string.add) else tr(R.string.save))
                    }
                }
            },
        )
    }) { pad ->
        if (!loaded) return@Scaffold
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            row?.let { r ->
                Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CheckCircle(r.completed, priorityColor(draft.priority), draft.title) {
                        scope.launch { persist()?.let { repo.toggle(it) }; onClose() }
                    }
                    Text(if (r.completed) tr(R.string.done) else tr(R.string.to_do), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextField(
                value = draft.title,
                onValueChange = { draft = draft.copy(title = it) },
                placeholder = { Text(tr(R.string.title)) },
                textStyle = MaterialTheme.typography.headlineSmall,
                readOnly = readOnly,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )

            // Liste
            Box {
                Field(Icons.Outlined.Label, list?.name ?: tr(R.string.choose_a_list), description = list?.let { tr(R.string.list_x, it.name) }, leading = { ColorDot(parseColor(list?.color, MaterialTheme.colorScheme.primary)) }) { if (!readOnly && row?.parentUid == null) listMenu = true }
                DropdownMenu(listMenu, { listMenu = false }) {
                    lists.filter { it.writable }.forEach { l ->
                        DropdownMenuItem(text = { Text(l.name) }, leadingIcon = { ColorDot(parseColor(l.color, MaterialTheme.colorScheme.primary)) }, onClick = { draft = draft.copy(listUrl = l.url); listMenu = false })
                    }
                    DropdownMenuItem(text = { Text(tr(R.string.new_list_2)) }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { listMenu = false; newList = true })
                }
            }
            HorizontalDivider()

            // Quand ? Le cœur du modèle date / échéance.
            Text(tr(R.string.when_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp))
            val options = listOf(TaskTiming.NONE to tr(R.string.no_date), TaskTiming.DATE to tr(R.string.on_the_day), TaskTiming.DEADLINE to tr(R.string.due_by), TaskTiming.RANGE to tr(R.string.period))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                options.forEachIndexed { i, (t, label) ->
                    SegmentedButton(
                        selected = draft.timing == t,
                        onClick = {
                            if (readOnly) return@SegmentedButton
                            val today = LocalDate.now()
                            draft = when (t) {
                                TaskTiming.NONE -> draft.copy(timing = t)
                                TaskTiming.DATE -> draft.copy(timing = t, start = draft.start ?: draft.due ?: today)
                                TaskTiming.DEADLINE -> draft.copy(timing = t, due = draft.due ?: draft.start ?: today.plusDays(1))
                                TaskTiming.RANGE -> draft.copy(timing = t, start = draft.start ?: today, due = draft.due ?: (draft.start ?: today).plusDays(7))
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }
            Text(
                when (draft.timing) {
                    TaskTiming.NONE -> tr(R.string.visible_in_no_date_and_in_its_list)
                    TaskTiming.DATE -> tr(R.string.to_do_on_that_day_only_appears_in_today)
                    TaskTiming.DEADLINE -> tr(R.string.to_do_any_time_before_appears_in_today_r)
                    TaskTiming.RANGE -> tr(R.string.appears_from_the_start_to_finish_before)
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            if (draft.timing == TaskTiming.DATE || draft.timing == TaskTiming.RANGE) {
                DateTimeRow(
                    icon = Icons.Outlined.Event,
                    label = if (draft.timing == TaskTiming.RANGE) tr(R.string.start) else tr(R.string.date),
                    date = draft.start, time = draft.startTime, enabled = !readOnly,
                    onDate = { pick = "start" }, onTime = { pick = "startTime" }, onClearTime = { draft = draft.copy(startTime = null) },
                )
            }
            if (draft.timing == TaskTiming.DEADLINE || draft.timing == TaskTiming.RANGE) {
                DateTimeRow(
                    icon = Icons.Outlined.Flag, label = tr(R.string.due),
                    date = draft.due, time = draft.dueTime, enabled = !readOnly,
                    onDate = { pick = "due" }, onTime = { pick = "dueTime" }, onClearTime = { draft = draft.copy(dueTime = null) },
                )
            }
            if (draft.timing != TaskTiming.NONE) {
                Field(Icons.Outlined.Repeat, describeRule(draft.rule)) { if (!readOnly) recurrence = true }
                if (draft.rule != null) {
                    ListItem(
                        headlineContent = { Text(tr(R.string.repeat_from_completion)) },
                        supportingContent = { Text(tr(R.string.the_next_occurrence_counts_from_the_day)) },
                        trailingContent = { Switch(draft.fromCompletion, { draft = draft.copy(fromCompletion = it) }, enabled = !readOnly) },
                        modifier = Modifier.padding(start = 40.dp),
                    )
                }
                Box {
                    Field(Icons.Outlined.Alarm, tr(R.string.reminder_2) + draft.reminder.label.lowercase()) { if (!readOnly) reminderMenu = true }
                    DropdownMenu(reminderMenu, { reminderMenu = false }) {
                        ReminderChoice.entries.filter { it != ReminderChoice.CUSTOM }.forEach { c ->
                            DropdownMenuItem(text = { Text(c.label) }, onClick = { draft = draft.copy(reminder = c); reminderMenu = false })
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))

            // Priorité
            Box {
                val pLabel = when (draft.priority) { 0 -> tr(R.string.no_priority); in 1..4 -> tr(R.string.high_priority); 5 -> tr(R.string.medium_priority); else -> tr(R.string.low_priority) }
                Field(Icons.Outlined.PriorityHigh, pLabel, tint = priorityColor(draft.priority)) { if (!readOnly) priorityMenu = true }
                DropdownMenu(priorityMenu, { priorityMenu = false }) {
                    listOf(0 to tr(R.string.none_2), 1 to tr(R.string.high), 5 to tr(R.string.medium), 9 to tr(R.string.low)).forEach { (v, l) ->
                        DropdownMenuItem(text = { Text(l) }, onClick = { draft = draft.copy(priority = v); priorityMenu = false })
                    }
                }
            }

            // Étiquettes (CATEGORIES)
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Label, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    draft.tags.forEach { tag ->
                        InputChip(selected = false, onClick = { if (!readOnly) draft = draft.copy(tags = draft.tags - tag) }, label = { Text(tag) },
                            trailingIcon = { if (!readOnly) Icon(Icons.Outlined.Close, tr(R.string.remove), Modifier.size(16.dp)) })
                    }
                    if (!readOnly) {
                        OutlinedTextField(
                            newTag, { newTag = it.replace(",", "") }, placeholder = { Text(tr(R.string.add_a_tag)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (newTag.isNotBlank()) draft = draft.copy(tags = (draft.tags + newTag.trim()).distinct()); newTag = ""
                            }),
                            modifier = Modifier.width(220.dp),
                        )
                    }
                }
            }

            // Notes
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Icon(Icons.AutoMirrored.Outlined.Notes, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
                Spacer(Modifier.width(16.dp))
                OutlinedTextField(
                    draft.notes, { draft = draft.copy(notes = it) }, placeholder = { Text(tr(R.string.notes)) }, readOnly = readOnly,
                    minLines = 3, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }

            // Sous-tâches
            if (draft.parentUid == null) {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                Text(tr(R.string.subtasks), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
                subtasks.forEach { s ->
                    Row(Modifier.fillMaxWidth().clickable { scope.launch { persist(); onOpenTask(s.href) } }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckCircle(s.completed, priorityColor(s.priority), s.summary) { scope.launch { repo.toggle(s) } }
                        Text(s.summary, style = MaterialTheme.typography.bodyLarge, color = if (s.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (!readOnly) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        OutlinedTextField(
                            newSub, { newSub = it }, placeholder = { Text(tr(R.string.add_a_subtask)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
                            keyboardActions = KeyboardActions(onDone = {
                                val text = newSub.trim()
                                if (text.isNotEmpty() && draft.title.isNotBlank()) scope.launch {
                                    val parent = persist() ?: return@launch
                                    val p = QuickAdd.parse(text, lang = QuickAdd.Lang.of(Tr.locale))
                                    repo.save(null, parent.listUrl) { t ->
                                        t.summary = p.title
                                        t.parentUid = parent.uid
                                        p.date?.let { d -> val v = ICalDate.Day(d); if (p.kind == QuickAdd.Kind.DATE) t.dtStart = v; t.due = v }
                                    }
                                    newSub = ""
                                }
                            }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Spacer(Modifier.size(48.dp))
        }
    }

    when (pick) {
        "start" -> DatePickerModal(draft.start, { pick = null }) { d ->
            draft = draft.copy(start = d, due = if (draft.timing == TaskTiming.RANGE && draft.due != null && draft.due!! < d) d else draft.due)
        }
        "due" -> DatePickerModal(draft.due, { pick = null }) { draft = draft.copy(due = it) }
        "startTime" -> TimePickerModal(draft.startTime, { pick = null }) { draft = draft.copy(startTime = it) }
        "dueTime" -> TimePickerModal(draft.dueTime, { pick = null }) { draft = draft.copy(dueTime = it) }
    }
    if (recurrence) RecurrenceDialog(draft.rule, draft.start ?: draft.due ?: LocalDate.now(), { recurrence = false }) { draft = draft.copy(rule = it) }
    if (newList) NewListDialog(onDismiss = { newList = false }, onCreate = { n, c ->
        scope.launch {
            try { repo.createList(n, c)?.let { url -> draft = draft.copy(listUrl = url) } }
            catch (e: Exception) { android.widget.Toast.makeText(app, tr(R.string.list_not_created_x, e.message), android.widget.Toast.LENGTH_LONG).show() }
        }
    })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr(R.string.delete_this_task)) },
            text = { Text(if (subtasks.isNotEmpty()) tr(R.string.its_x_subtasks_will_be_deleted_too, subtasks.size) else tr(R.string.it_will_be_deleted_from_the_server)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; row?.let { r -> scope.launch { repo.delete(r); onClose() } } }) { Text(tr(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr(R.string.cancel)) } },
        )
    }
}

private fun draftFromQuickAdd(p: QuickAdd.Result, base: Draft): Draft {
    val d = p.date
    return base.copy(
        title = p.title,
        timing = when { d == null -> TaskTiming.NONE; p.kind == QuickAdd.Kind.DEADLINE -> TaskTiming.DEADLINE; else -> TaskTiming.DATE },
        start = d.takeIf { p.kind == QuickAdd.Kind.DATE }, startTime = p.time.takeIf { p.kind == QuickAdd.Kind.DATE },
        due = d.takeIf { p.kind == QuickAdd.Kind.DEADLINE }, dueTime = p.time.takeIf { p.kind == QuickAdd.Kind.DEADLINE },
        rule = p.rrule.takeIf { d != null }, priority = p.priority, tags = p.tags,
    )
}

private fun applyTiming(t: ICalComponent, d: Draft, zone: ZoneId) {
    fun value(date: LocalDate?, time: LocalTime?): ICalDate? = date?.let { if (time != null) ICalDate.zoned(LocalDateTime.of(it, time), zone) else ICalDate.Day(it) }
    when (d.timing) {
        TaskTiming.NONE -> { t.dtStart = null; t.due = null }
        TaskTiming.DATE -> { val v = value(d.start, d.startTime); t.dtStart = v; t.due = v }
        TaskTiming.DEADLINE -> { t.dtStart = null; t.due = value(d.due, d.dueTime) }
        TaskTiming.RANGE -> { t.dtStart = value(d.start, d.startTime); t.due = value(d.due, d.dueTime) }
    }
}

@Composable
private fun Field(icon: ImageVector, text: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, description: String? = null, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { leading() } else Icon(icon, null, tint = tint)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
    }
}

@Composable
private fun DateTimeRow(icon: ImageVector, label: String, date: LocalDate?, time: LocalTime?, enabled: Boolean, onDate: () -> Unit, onTime: () -> Unit, onClearTime: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).clickable(enabled = enabled, onClick = onDate).padding(vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(date?.let { Dates.long(it) } ?: tr(R.string.choose), style = MaterialTheme.typography.bodyLarge)
        }
        if (time != null) {
            TextButton(onClick = onTime, enabled = enabled) { Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(Dates.time(time)) }
            IconButton(onClick = onClearTime, enabled = enabled) { Icon(Icons.Outlined.Close, tr(R.string.remove_the_time)) }
        } else {
            TextButton(onClick = onTime, enabled = enabled) { Text(tr(R.string.add_a_time)) }
        }
    }
}

@Composable
private fun Box(content: @Composable () -> Unit) = androidx.compose.foundation.layout.Box { content() }

@Composable
private fun Box(modifier: Modifier, contentAlignment: Alignment, content: @Composable () -> Unit) =
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = contentAlignment) { content() }

