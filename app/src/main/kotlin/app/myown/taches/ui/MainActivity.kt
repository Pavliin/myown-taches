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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import app.myown.taches.TachesApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingTask = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as TachesApp
        pendingTask.value = intent.getStringExtra(EXTRA_TASK)
        // Autorisation des notifications demandée une fois connecté, pas par-dessus l'écran de connexion.
        val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        setContent {
            MyOwnTheme(app.uiPrefs) {
                val account by app.store.current.collectAsState()
                if (account == null) {
                    LoginScreen(tr(R.string.tasks), Icons.Outlined.TaskAlt, app.store, app.userAgent, otherServers = "CalDAV")
                } else {
                    LaunchedEffect(account) { if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS); app.repository.requestSync(); app.repository.schedulePeriodic() }
                    AppNav(app, pendingTask)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_TASK)?.let { pendingTask.value = it }
    }

    companion object { const val EXTRA_TASK = "task" }
}

private fun enc(s: String) = Uri.encode(s)

@Composable
private fun AppNav(app: TachesApp, pendingTask: androidx.compose.runtime.MutableState<String?>) {
    val nav = rememberNavController()
    val vm: MainViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(app) as T
    })
    val scope = rememberCoroutineScope()
    LaunchedEffect(pendingTask.value) {
        pendingTask.value?.let { nav.navigate("edit?href=${enc(it)}"); pendingTask.value = null }
    }
    NavHost(nav, startDestination = "main") {
        composable("main") {
            LaunchedEffect(Unit) { vm.refreshDay() }
            MainScreen(
                vm,
                onOpen = { href, list, text ->
                    nav.navigate("edit?href=${href?.let(::enc) ?: ""}&list=${list?.let(::enc) ?: ""}&text=${text?.let(::enc) ?: ""}")
                },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable(
            "edit?href={href}&list={list}&parent={parent}&text={text}",
            arguments = listOf(
                navArgument("href") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("list") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("parent") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("text") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { e ->
            val href = e.arguments?.getString("href")?.ifEmpty { null }
            val list = e.arguments?.getString("list")?.ifEmpty { null } ?: vm.targetList()
            EditScreen(
                app, href, list, e.arguments?.getString("parent")?.ifEmpty { null },
                initialText = e.arguments?.getString("text")?.ifBlank { null },
                onClose = { nav.popBackStack() },
                onOpenTask = { nav.navigate("edit?href=${enc(it)}") },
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
