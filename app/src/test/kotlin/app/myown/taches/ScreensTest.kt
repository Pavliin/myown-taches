package app.myown.taches

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.myown.taches.data.TaskViews
import app.myown.taches.ui.SearchScreen
import app.myown.taches.widget.TasksContent
import app.myown.taches.widget.WidgetContent
import app.myown.taches.widget.widgetContent
import kotlinx.coroutines.runBlocking
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRow
import app.myown.taches.ui.QuickAddForm
import app.myown.taches.ui.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Écrans avec un Android simulé, vus comme un lecteur d'écran les voit. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "fr-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val list = TaskList("l", "Courses", "#3366CC", true, false, null, null, 0)

    private fun row(name: String, done: Boolean = false, due: Long? = null, tags: String = "") = TaskRow(
        href = name, listUrl = "l", uid = name, etag = null, ics = "", baseIcs = null, summary = name, description = null,
        startDay = null, startMinute = null, dueDay = due, dueMinute = null, completed = done, completedAt = null,
        priority = 0, parentUid = null, categories = tags, recurring = false, hasAlarm = false, created = null, pending = 0,
    )

    // ------------------------------------------------------------ Lecteur d'écran (TAC-14)

    private fun item(row: TaskRow, writable: Boolean = true, log: MutableList<String> = mutableListOf()) = compose.setContent {
        TaskItem(row, list.copy(writable = writable), true, 0, null, { log += "coche" }, { log += "ouvre" }, { log += "supprime" })
    }

    private fun actions(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    @Test fun swipeActionsExistWithoutSwiping() {
        val log = mutableListOf<String>()
        item(row("Pain"), log = log)
        val actions = actions("Pain")
        assertEquals(listOf("Terminer", "Supprimer"), actions.map { it.label })
        compose.runOnUiThread { actions.forEach { it.action() } }
        assertEquals(listOf("coche", "supprime"), log)
    }

    @Test fun completedTaskOffersReopen() {
        item(row("Pain", done = true))
        assertEquals("Rouvrir", actions("Pain").first().label)
    }

    @Test fun readOnlyTaskOffersNothing() {
        item(row("Pain"), writable = false)
        assertTrue(actions("Pain").isEmpty())
    }

    @Test fun checkboxSaysWhichTask() {
        item(row("Pain"))
        val node = compose.onNodeWithContentDescription("Pain").fetchSemanticsNode()
        assertEquals("À faire", node.config[SemanticsProperties.StateDescription])
    }

    // ------------------------------------------------------------ Partage et tuile (TAC-05, TAC-06)

    @Test fun sharedPageIsShownAndNothingIsAddedBeforeValidation() {
        val added = mutableListOf<String>()
        compose.setContent {
            QuickAddForm(listOf(list), "l", QuickDraft("Recette de crêpes", "https://exemple.org/crepes"),
                onAdd = { l, p, notes -> added += "$l ${p.title} $notes" }, onDetails = { _, _, _ -> }, onNewList = { _, _, _ -> })
        }
        assertNotNull(compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].takeIf { it.text == "Recette de crêpes" })
        compose.onNodeWithText("https://exemple.org/crepes").assertExists()
        assertTrue(added.isEmpty())
        compose.onNodeWithContentDescription("Ajouter").performClick()
        assertEquals(listOf("l Recette de crêpes https://exemple.org/crepes"), added)
    }

    @Test fun tileOpensQuickAdd() {
        Robolectric.buildService(NewTaskTile::class.java).create().get().onClick()
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Launch.New(), Launch.of(started))
    }

    // ------------------------------------------------------------ Étiquettes, recherche, widget (TAC-08 à TAC-10)

    @Test fun touchingATagOpensIt() {
        val tags = mutableListOf<String>()
        compose.setContent { TaskItem(row("Pain", tags = "courses"), list, true, 0, null, {}, {}, {}, { tags += it }) }
        compose.onNodeWithText("courses").performClick()
        assertEquals(listOf("courses"), tags)
        assertEquals("Voir l'étiquette courses", actions("Pain").last().label)
    }

    @Test fun searchScreenShowsResultsByList() {
        compose.setContent { SearchScreen(listOf(row("Crème fraîche"), row("Pain")), listOf(list), {}, {}, {}, {}, {}) }
        compose.onNode(hasSetTextAction()).performTextInput("creme")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Crème fraîche").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Courses").assertExists()
        compose.onNodeWithText("Pain").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement("zzz")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Aucun résultat").fetchSemanticsNodes().isNotEmpty() }
    }

    private val day = java.time.LocalDate.now()

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun widget(content: WidgetContent, upcoming: Boolean): android.view.View = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val views = GlanceRemoteViews().compose(context, DpSize(300.dp, 400.dp)) { GlanceTheme { TasksContent(content, upcoming) } }.remoteViews
        views.apply(context, android.widget.FrameLayout(context))
    }

    private fun texts(v: android.view.View): List<String> = when (v) {
        is android.widget.TextView -> listOf(v.text.toString()).filter { it.isNotEmpty() }
        is android.view.ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun widgetFollowsTheAppAndHidesHiddenLists() {
        val t = day.toEpochDay()
        val rows = listOf(row("Retard", due = t - 1), row("Demain", due = t + 1), row("Masquée", due = t).copy(listUrl = "m"))
        val lists = listOf(list, list.copy(url = "m", visible = false), list.copy(url = "r", writable = false))
        val c = widgetContent(rows, lists, 14, day)
        assertEquals(TaskViews.today(rows.filter { it.listUrl == "l" }, day, 14), c.today)
        assertEquals(listOf("Demain"), c.upcoming.single().tasks.map { it.summary })
        assertEquals(setOf("r"), c.readOnly)
    }

    @Test fun emptyWidgetSaysSoInBothTabs() {
        val empty = WidgetContent(emptyList(), emptyList())
        assertEquals(listOf("Aujourd'hui", "À venir", "Rien pour aujourd'hui"), texts(widget(empty, false)))
        assertEquals("Rien dans les 3 prochains jours", texts(widget(empty, true)).last())
    }
}
