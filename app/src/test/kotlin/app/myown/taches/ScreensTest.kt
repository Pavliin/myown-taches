package app.myown.taches

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

    private fun row(name: String, done: Boolean = false) = TaskRow(
        href = name, listUrl = "l", uid = name, etag = null, ics = "", baseIcs = null, summary = name, description = null,
        startDay = null, startMinute = null, dueDay = null, dueMinute = null, completed = done, completedAt = null,
        priority = 0, parentUid = null, categories = "", recurring = false, hasAlarm = false, created = null, pending = 0,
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
}
