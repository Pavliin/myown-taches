package app.myown.taches.ui

import app.myown.core.android.util.tr
import app.myown.taches.R
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.myown.core.android.auth.LoginScreen
import app.myown.core.android.ui.MyOwnTheme
import app.myown.core.android.ui.ExactAlarmSetting
import app.myown.core.android.ui.SectionHeader
import app.myown.core.android.ui.SettingsScreen
import app.myown.taches.BuildConfig
import app.myown.taches.Launch
import app.myown.taches.QuickDraft
import app.myown.taches.TachesApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pending = mutableStateOf<Launch?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as TachesApp
        // Recréée (rotation, retour après une mise en veille) : la demande a déjà été traitée.
        if (savedInstanceState == null) pending.value = Launch.of(intent)
        // Autorisation des notifications demandée une fois connecté, pas par-dessus l'écran de connexion.
        val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        setContent {
            MyOwnTheme(app.uiPrefs) {
                val account by app.store.current.collectAsState()
                if (account == null) {
                    LoginScreen(tr(R.string.tasks), Icons.Outlined.TaskAlt, app.store, app.userAgent, otherServers = "CalDAV")
                } else {
                    LaunchedEffect(account) { if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS); app.repository.requestSync(); app.repository.schedulePeriodic() }
                    AppNav(app, pending)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Launch.of(intent)?.let { pending.value = it }
    }
}

private fun enc(s: String) = Uri.encode(s)

@Composable
private fun AppNav(app: TachesApp, pending: androidx.compose.runtime.MutableState<Launch?>) {
    val nav = rememberNavController()
    val vm: MainViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(app) as T
    })
    val scope = rememberCoroutineScope()
    // La saisie rapide s'ouvre par-dessus n'importe quel écran, sans perdre ce qui y est en cours.
    var quickAdd by rememberSaveable { mutableStateOf<QuickDraft?>(null) }
    LaunchedEffect(pending.value) {
        when (val l = pending.value) {
            is Launch.Open -> nav.navigate("edit?href=${enc(l.href)}")
            is Launch.New -> quickAdd = l.draft
            null -> return@LaunchedEffect
        }
        pending.value = null
    }
    fun openEditor(href: String?, list: String?, text: String?, notes: String? = null) =
        nav.navigate("edit?href=${href?.let(::enc) ?: ""}&list=${list?.let(::enc) ?: ""}&text=${text?.let(::enc) ?: ""}&notes=${notes?.let(::enc) ?: ""}")
    NavHost(nav, startDestination = "main") {
        composable("main") {
            LaunchedEffect(Unit) { vm.refreshDay() }
            MainScreen(
                vm,
                onOpen = { href, list -> openEditor(href, list, null) },
                onQuickAdd = { quickAdd = QuickDraft() },
                onSearch = { nav.navigate("search") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable(
            "edit?href={href}&list={list}&parent={parent}&text={text}&notes={notes}",
            arguments = listOf(
                navArgument("href") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("list") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("parent") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("text") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("notes") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { e ->
            val href = e.arguments?.getString("href")?.ifEmpty { null }
            val list = e.arguments?.getString("list")?.ifEmpty { null } ?: vm.targetList()
            EditScreen(
                app, href, list, e.arguments?.getString("parent")?.ifEmpty { null },
                initialText = e.arguments?.getString("text")?.ifBlank { null },
                initialNotes = e.arguments?.getString("notes").orEmpty(),
                onClose = { nav.popBackStack() },
                onOpenTask = { nav.navigate("edit?href=${enc(it)}") },
            )
        }
        composable("search") {
            val tasks by vm.tasks.collectAsState()
            val lists by vm.lists.collectAsState()
            val snackbar = remember { SnackbarHostState() }
            TaskMessages(vm, snackbar)
            SearchScreen(
                tasks, lists, onBack = { nav.popBackStack() }, onOpen = { openEditor(it.href, it.listUrl, null) },
                onToggle = { vm.toggle(it) }, onDelete = { vm.delete(it) },
                onTag = { vm.openTag(it); nav.popBackStack("main", inclusive = false) }, snackbar = snackbar,
            )
        }
        composable("settings") {
            SettingsScreen(
                app.store, app.uiPrefs, BuildConfig.VERSION_NAME,
                onBack = { nav.popBackStack() },
                onLogout = { scope.launch { app.repository.clearLocal(); app.store.clear() } },
            ) { TaskSettings(app, vm) }
        }
    }
    val lists by vm.lists.collectAsState()
    val writable = lists.filter { it.writable }
    // Sans liste (première synchro en cours), la saisie attend : rien n'est perdu.
    quickAdd?.takeIf { writable.isNotEmpty() }?.let { q ->
        key(q) {
            QuickAddSheet(
                lists = writable,
                initialList = vm.targetList(),
                draft = q,
                onDismiss = { quickAdd = null },
                onAdd = { list, parsed, notes -> vm.quickAdd(list, parsed, notes); if (notes.isNotEmpty()) quickAdd = null },
                onDetails = { list, text, notes -> quickAdd = null; openEditor(null, list, text, notes) },
                onNewList = { n, c, done -> vm.createList(n, c, done) },
            )
        }
    }
}

@Composable
private fun TaskSettings(app: TachesApp, vm: MainViewModel) {
    val lists by vm.lists.collectAsState()
    val defaultList by app.prefs.defaultList.collectAsState()
    val horizon by app.prefs.horizon.collectAsState()
    val showDone by app.prefs.showDone.collectAsState()
    var listMenu by remember { mutableStateOf(false) }
    var horizonMenu by remember { mutableStateOf(false) }
    SectionHeader(tr(R.string.tasks))
    ExactAlarmSetting()
    Box {
        ListItem(
            headlineContent = { Text(tr(R.string.default_list)) },
            supportingContent = { Text(lists.firstOrNull { it.url == defaultList }?.name ?: tr(R.string.automatic_tasks_if_it_exists)) },
            modifier = Modifier.clickable { listMenu = true },
        )
        DropdownMenu(listMenu, { listMenu = false }) {
            DropdownMenuItem(text = { Text(tr(R.string.automatic)) }, onClick = { app.prefs.setDefaultList(null); listMenu = false })
            lists.filter { it.writable }.forEach { l -> DropdownMenuItem(text = { Text(l.name) }, onClick = { app.prefs.setDefaultList(l.url); listMenu = false }) }
        }
    }
    Box {
        ListItem(
            headlineContent = { Text(tr(R.string.deadlines_in_today)) },
            supportingContent = { Text(horizon?.let { tr(R.string.those_of_the_next_x_days, it) } ?: tr(R.string.all_even_far_off)) },
            modifier = Modifier.clickable { horizonMenu = true },
        )
        DropdownMenu(horizonMenu, { horizonMenu = false }) {
            listOf(3, 7, 14, 30, null).forEach { h ->
                DropdownMenuItem(text = { Text(h?.let { "$it jours" } ?: tr(R.string.all)) }, onClick = { app.prefs.setHorizon(h); horizonMenu = false })
            }
        }
    }
    ListItem(
        headlineContent = { Text(tr(R.string.show_completed_tasks_in_lists)) },
        trailingContent = { Switch(showDone, app.prefs::setShowDone) },
        modifier = Modifier.clickable { app.prefs.setShowDone(!showDone) },
    )
}
