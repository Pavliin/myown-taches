package app.myown.taches.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import app.myown.core.android.ui.EmptyState
import app.myown.core.android.util.tr
import app.myown.taches.R
import app.myown.taches.data.Section
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRow
import app.myown.taches.data.TaskViews
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recherche dans les titres, notes et étiquettes de ce qui est sur le téléphone, donc aussi hors ligne. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    tasks: List<TaskRow>, lists: List<TaskList>, onBack: () -> Unit, onOpen: (TaskRow) -> Unit,
    onToggle: (TaskRow) -> Unit, onDelete: (TaskRow) -> Unit, onTag: (String) -> Unit, snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Null : pas encore cherché, pour ne pas annoncer « aucun résultat » pendant la frappe.
    var results by remember { mutableStateOf<List<Section>?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(query, tasks, lists) {
        results = if (query.isBlank()) null else withContext(Dispatchers.Default) { TaskViews.search(tasks, lists, query) }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            title = {
                // Ici et pas plus haut : la barre est composée après l'écran, le champ n'existerait pas encore.
                LaunchedEffect(Unit) { focus.requestFocus() }
                TextField(
                    query, { query = it }, placeholder = { Text(tr(R.string.search_hint)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus), textStyle = MaterialTheme.typography.bodyLarge,
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, tr(R.string.clear)) } },
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                )
            },
        )
    }) { pad ->
        val found = results
        when {
            found == null -> {}
            found.isEmpty() -> EmptyState(Icons.Outlined.Search, tr(R.string.no_result), modifier = Modifier.padding(pad))
            else -> TaskSections(found, tasks, lists, showList = false, modifier = Modifier.padding(pad).imePadding(), onOpen, onToggle, onDelete, onTag)
        }
    }
}
