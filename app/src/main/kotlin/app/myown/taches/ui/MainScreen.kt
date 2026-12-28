package app.myown.taches.ui

import app.myown.core.android.util.Tr
import app.myown.core.android.util.tr
import app.myown.taches.QuickDraft
import app.myown.taches.R
import app.myown.taches.data.TaskRow
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.myown.core.android.ui.CalendarPalette
import app.myown.core.android.ui.ColorDot
import app.myown.core.android.ui.EmptyState
import app.myown.core.android.ui.parseColor
import app.myown.core.android.util.Dates
import app.myown.core.text.QuickAdd
import app.myown.core.text.RRuleText
import app.myown.taches.data.SectionKind
import app.myown.taches.data.TaskRepository
import app.myown.taches.data.TaskViews
import app.myown.taches.data.View
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun View.title(lists: List<app.myown.taches.data.TaskList>) = when (this) {
    View.Today -> tr(R.string.today)
    View.Upcoming -> tr(R.string.upcoming)
    View.All -> tr(R.string.all_tasks)
    View.NoDate -> tr(R.string.no_date)
    View.Done -> tr(R.string.completed)
    is View.List -> lists.firstOrNull { it.url == url }?.name ?: tr(R.string.list)
    is View.Tag -> name
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen(vm: MainViewModel, onOpen: (href: String, listUrl: String) -> Unit, onQuickAdd: () -> Unit, onSearch: () -> Unit, onSettings: () -> Unit) {
    val view by vm.view.collectAsState()
    val lists by vm.lists.collectAsState()
    val screen by vm.screen.collectAsState()
    val sync by vm.syncState.collectAsState()
    val all by vm.tasks.collectAsState()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var newList by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()

    TaskMessages(vm, snackbar)
    BackHandler(enabled = view is View.Tag && drawer.isClosed) { vm.leaveTag() }

    ModalNavigationDrawer(drawerState = drawer, drawerContent = {
        ModalDrawerSheet {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                Text(tr(R.string.tasks), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                fun go(v: View) { vm.view.value = v; scope.launch { drawer.close() } }
                DrawerEntry(tr(R.string.today), Icons.Outlined.Today, view == View.Today, screen.counts["today"]) { go(View.Today) }
                DrawerEntry(tr(R.string.upcoming), Icons.Outlined.CalendarMonth, view == View.Upcoming) { go(View.Upcoming) }
                DrawerEntry(tr(R.string.all), Icons.Outlined.Inbox, view == View.All) { go(View.All) }
                DrawerEntry(tr(R.string.no_date), Icons.Outlined.EventBusy, view == View.NoDate) { go(View.NoDate) }
                DrawerEntry(tr(R.string.completed), Icons.Outlined.DoneAll, view == View.Done) { go(View.Done) }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(tr(R.string.lists), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp, 8.dp))
                lists.forEach { l ->
                    NavigationDrawerItem(
                        label = { Text(l.name, color = if (l.visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) },
                        icon = { ColorDot(parseColor(l.color, MaterialTheme.colorScheme.primary)) },
                        badge = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (l.shared) Icon(Icons.Outlined.People, tr(R.string.shared), Modifier.size(16.dp))
                                Text(screen.counts[l.url]?.toString() ?: "", modifier = Modifier.padding(start = 6.dp))
                                IconButton(onClick = { vm.setListVisible(l.url, !l.visible) }, modifier = Modifier.size(36.dp)) {
                                    Icon(if (l.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        if (l.visible) tr(R.string.hide_from_overall_views) else tr(R.string.show_in_overall_views), Modifier.size(18.dp))
                                }
                            }
                        },
                        selected = view == View.List(l.url),
                        onClick = { go(View.List(l.url)) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
                DrawerEntry(tr(R.string.new_list), Icons.Outlined.Add, false) { newList = true; scope.launch { drawer.close() } }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DrawerEntry(tr(R.string.settings), Icons.Outlined.Settings, false) { scope.launch { drawer.close() }; onSettings() }
                Spacer(Modifier.height(16.dp))
            }
        }
    }) {
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text(view.title(lists)) },
                        navigationIcon = {
                            if (view is View.Tag) IconButton(onClick = vm::leaveTag) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) }
                            else IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, tr(R.string.menu)) }
                        },
                        actions = {
                            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, tr(R.string.search)) }
                            if (sync is TaskRepository.SyncState.Failed) Icon(Icons.Outlined.CloudOff, tr(R.string.offline), Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        scrollBehavior = scroll,
                    )
                    if (sync is TaskRepository.SyncState.Running && !screen.loaded) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            floatingActionButton = {
                if (lists.any { it.writable }) FloatingActionButton(onClick = onQuickAdd) { Icon(Icons.Filled.Add, tr(R.string.new_task)) }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { pad ->
            PullToRefreshBox(
                isRefreshing = sync is TaskRepository.SyncState.Running && screen.loaded,
                onRefresh = { vm.refresh() },
                modifier = Modifier.padding(pad).fillMaxSize(),
            ) {
                val empty = screen.sections.all { it.tasks.isEmpty() }
                if (empty) {
                    when {
                        !screen.loaded -> EmptyState(Icons.Outlined.Schedule, "Synchronisation…", tr(R.string.fetching_your_lists))
                        view == View.Today -> EmptyState(Icons.Outlined.TaskAlt, tr(R.string.nothing_for_today), tr(R.string.enjoy_or_add_a_task_with))
                        else -> EmptyState(Icons.AutoMirrored.Outlined.List, tr(R.string.no_tasks_here))
                    }
                } else {
                    TaskSections(
                        screen.sections, all, lists, showList = view !is View.List && view !is View.Tag,
                        onOpen = { onOpen(it.href, it.listUrl) }, onToggle = { vm.toggle(it) }, onDelete = { vm.delete(it) }, onTag = { vm.openTag(it) },
                    )
                }
            }
        }
    }

    if (newList) NewListDialog(onDismiss = { newList = false }, onCreate = { n, c -> vm.createList(n, c) })
}

/** « Terminée » et « Supprimée », avec Annuler. */
@Composable
internal fun TaskMessages(vm: MainViewModel, snackbar: SnackbarHostState) {
    LaunchedEffect(Unit) {
        vm.messages.collect { m ->
            when (m) {
                is MainViewModel.UiMessage.Completed -> {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(tr(R.string.x_completed, m.title), tr(R.string.cancel), duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.undo(m.undo)
                }
                is MainViewModel.UiMessage.Deleted -> {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(tr(R.string.x_deleted, m.title), tr(R.string.cancel), duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.restore(m.rows)
                }
                is MainViewModel.UiMessage.Error -> snackbar.showSnackbar(m.text)
            }
        }
    }
}

/** Sections de tâches, communes aux vues et à la recherche. */
@Composable
internal fun TaskSections(
    sections: List<app.myown.taches.data.Section>, all: List<TaskRow>, lists: List<app.myown.taches.data.TaskList>, showList: Boolean, modifier: Modifier = Modifier,
    onOpen: (TaskRow) -> Unit, onToggle: (TaskRow) -> Unit, onDelete: (TaskRow) -> Unit, onTag: (String) -> Unit,
) {
    val byUid = remember(all) { all.associateBy { it.uid } }
    val children = remember(all) { all.filter { it.parentUid != null }.groupBy { it.parentUid!! } }
    val listsByUrl = remember(lists) { lists.associateBy { it.url } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        sections.forEach { section ->
            val header = when (section.kind) {
                SectionKind.DAY -> section.day?.let { Dates.relativeDay(it) + if (it.toEpochDay() - LocalDate.now().toEpochDay() >= 2) "" else " · " + Dates.short(it) }
                else -> section.titleRes?.let { tr(it, section.tasks.size) } ?: section.title.ifEmpty { null }
            }
            if (header != null) {
                item(key = "h-" + section.kind + section.day + section.listUrl) {
                    SectionTitle(header, section.kind, section.tasks.size, Modifier.animateItem())
                }
            }
            items(section.tasks, key = { section.kind.name + (section.day ?: "") + it.href }) { row ->
                val kids = children[row.uid]
                TaskItem(
                    row = row,
                    list = listsByUrl[row.listUrl],
                    showList = showList,
                    depth = if (section.kind == SectionKind.LIST || section.kind == SectionKind.NODATE) TaskViews.depth(row, byUid) else 0,
                    subtaskCount = kids?.let { k -> k.count { it.completed } to k.size },
                    onToggle = { onToggle(row) },
                    onOpen = { onOpen(row) },
                    onDelete = { onDelete(row) },
                    onTag = onTag,
                )
            }
        }
    }
}

@Composable
private fun DrawerEntry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, badge: Int? = null, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label) },
        icon = { Icon(icon, null) },
        badge = badge?.takeIf { it > 0 }?.let { { Text(it.toString()) } },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
    )
}

@Composable
private fun SectionTitle(text: String, kind: SectionKind, count: Int, modifier: Modifier = Modifier) {
    val color = when (kind) {
        SectionKind.OVERDUE -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (kind == SectionKind.DEADLINES) Icon(Icons.Outlined.Flag, null, Modifier.size(16.dp).padding(end = 2.dp), tint = color)
        if (kind == SectionKind.TODAY) Icon(Icons.Outlined.Event, null, Modifier.size(16.dp).padding(end = 2.dp), tint = color)
        Spacer(Modifier.width(4.dp))
        Text(text, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.weight(1f))
        Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheet(
    lists: List<app.myown.taches.data.TaskList>,
    initialList: String?,
    draft: QuickDraft,
    onDismiss: () -> Unit,
    onAdd: (listUrl: String, parsed: QuickAdd.Result, notes: String) -> Unit,
    onDetails: (listUrl: String?, text: String, notes: String) -> Unit,
    onNewList: (name: String, color: String, onCreated: (String) -> Unit) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        QuickAddForm(lists, initialList, draft, onAdd, onDetails, onNewList)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickAddForm(
    lists: List<app.myown.taches.data.TaskList>,
    initialList: String?,
    draft: QuickDraft,
    onAdd: (listUrl: String, parsed: QuickAdd.Result, notes: String) -> Unit,
    onDetails: (listUrl: String?, text: String, notes: String) -> Unit,
    onNewList: (name: String, color: String, onCreated: (String) -> Unit) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(draft.text) }
    var listUrl by rememberSaveable { mutableStateOf(initialList) }
    var pickList by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val parsed = remember(text) { QuickAdd.parse(text, lang = QuickAdd.Lang.of(Tr.locale)) }
    val list = lists.firstOrNull { it.url == listUrl } ?: lists.firstOrNull()

    fun submit() {
        if (text.isBlank() || list == null) return
        onAdd(list.url, parsed, draft.notes)
        text = ""
    }

    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                // Entrée (clavier physique) valide aussi : une tâche tient sur une ligne.
                onValueChange = { if (it.contains('\n')) { text = it.replace("\n", " ").trim(); submit() } else text = it },
                placeholder = { Text(tr(R.string.e_g_call_paul_tomorrow_2pm)) },
                modifier = Modifier.weight(1f).focusRequester(focus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                maxLines = 3,
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(onClick = ::submit, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Outlined.Send, tr(R.string.add)) }
        }
        if (draft.notes.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Outlined.Notes, tr(R.string.notes), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(draft.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        // Aperçu de ce qui a été compris dans la phrase.
        AnimatedVisibility(parsed.date != null || parsed.rrule != null || parsed.priority > 0 || parsed.tags.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                parsed.date?.let { d ->
                    val time = parsed.time?.let { " " + Dates.time(it) } ?: ""
                    if (parsed.kind == QuickAdd.Kind.DEADLINE) AssistChip({}, { Text(tr(R.string.due_xx, Dates.relativeDay(d).lowercase(), time)) }, leadingIcon = { Icon(Icons.Outlined.Flag, null, Modifier.size(16.dp)) })
                    else AssistChip({}, { Text(Dates.relativeDay(d) + time) }, leadingIcon = { Icon(Icons.Outlined.Event, null, Modifier.size(16.dp)) })
                }
                parsed.rrule?.let { AssistChip({}, { Text(RRuleText.describe(it, Tr.french)) }, leadingIcon = { Icon(Icons.Outlined.Repeat, null, Modifier.size(16.dp)) }) }
                if (parsed.priority > 0) AssistChip({}, { Text(when (parsed.priority) { 1 -> tr(R.string.high); 5 -> tr(R.string.medium); else -> tr(R.string.low) }) }, leadingIcon = { Icon(Icons.Outlined.PriorityHigh, null, Modifier.size(16.dp)) })
                parsed.tags.forEach { AssistChip({}, { Text(it) }, leadingIcon = { Icon(Icons.Outlined.Label, null, Modifier.size(16.dp)) }) }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (list != null) AssistChip(onClick = { pickList = true }, label = { Text(list.name) }, leadingIcon = { ColorDot(parseColor(list.color, MaterialTheme.colorScheme.primary)) })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onDetails(list?.url, text, draft.notes) }) { Text(tr(R.string.more_options)) }
        }
        Text(
            tr(R.string.tips_tomorrow_monday_9am_by_friday_deadl),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    if (pickList) {
        AlertDialog(
            onDismissRequest = { pickList = false },
            title = { Text(tr(R.string.list)) },
            confirmButton = {},
            text = {
                Column {
                    lists.forEach { l ->
                        Row(Modifier.fillMaxWidth().clickable { listUrl = l.url; pickList = false }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(parseColor(l.color, MaterialTheme.colorScheme.primary))
                            Spacer(Modifier.width(12.dp))
                            Text(l.name)
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable { pickList = false; newList = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(tr(R.string.new_list_2), color = MaterialTheme.colorScheme.primary)
                    }
                }
            },
        )
    }
    if (newList) NewListDialog(onDismiss = { newList = false }, onCreate = { n, c -> onNewList(n, c) { url -> listUrl = url } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewListDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(CalendarPalette.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.new_list)) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim(), color); onDismiss() }) { Text(tr(R.string.create)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(tr(R.string.name)) }, singleLine = true)
                FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarPalette.forEach { c ->
                        val selected = c == color
                        val name = tr(R.string.color_x, CalendarPalette.indexOf(c) + 1)
                        IconButton(onClick = { color = c }, modifier = Modifier.size(36.dp).semantics { contentDescription = name; this.selected = selected }) {
                            ColorDot(parseColor(c, MaterialTheme.colorScheme.primary), if (selected) 30.dp else 22.dp)
                        }
                    }
                }
                Text(tr(R.string.the_list_is_created_on_the_server_with_n), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
    )
}
