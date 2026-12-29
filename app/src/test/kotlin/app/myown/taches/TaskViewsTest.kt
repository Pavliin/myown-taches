package app.myown.taches

import app.myown.taches.data.SectionKind
import app.myown.taches.data.TaskList
import app.myown.taches.data.TaskRow
import app.myown.taches.data.TaskViews
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TaskViewsTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val t = today.toEpochDay()

    private fun row(
        name: String,
        listUrl: String = "l",
        start: Long? = null,
        due: Long? = null,
        done: Boolean = false,
        completedAt: Long? = null,
        parentUid: String? = null,
        notes: String? = null,
        tags: List<String> = emptyList(),
    ) = TaskRow(
        href = name, listUrl = listUrl, uid = name, etag = null, ics = "", baseIcs = null, summary = name, description = notes,
        startDay = start, startMinute = null, dueDay = due, dueMinute = null, completed = done, completedAt = completedAt,
        priority = 0, parentUid = parentUid, categories = tags.joinToString("\u001F"), recurring = false, hasAlarm = false, created = null, pending = 0,
    )

    @Test fun dateVersusDeadline() {
        val rows = listOf(
            row("date-dans-3-jours", start = t + 3, due = t + 3),
            row("deadline-dans-3-jours", due = t + 3),
            row("date-aujourdhui", start = t, due = t),
            row("en-retard", start = t - 2, due = t - 2),
            row("deadline-lointaine", due = t + 60),
            row("periode-commencee", start = t - 1, due = t + 5),
            row("periode-future", start = t + 2, due = t + 5),
            row("sans-date"),
            row("terminee", due = t, done = true),
        )
        val s = TaskViews.today(rows, today, horizonDays = 14)
        assertEquals(listOf(SectionKind.OVERDUE, SectionKind.TODAY, SectionKind.DEADLINES), s.map { it.kind })
        assertEquals(listOf("en-retard"), s[0].tasks.map { it.summary })
        assertEquals(listOf("date-aujourdhui"), s[1].tasks.map { it.summary })
        assertEquals(listOf("deadline-dans-3-jours", "periode-commencee"), s[2].tasks.map { it.summary })

        val noHorizon = TaskViews.today(rows, today, horizonDays = null)
        assertEquals(3, noHorizon.last().tasks.size) // l'échéance lointaine apparaît aussi
    }

    @Test fun upcomingPlacesDeadlinesOnTheirDay() {
        val rows = listOf(row("d", due = t + 3), row("a", start = t + 1, due = t + 1))
        val s = TaskViews.upcoming(rows, today)
        assertEquals(listOf(today.plusDays(1), today.plusDays(3)), s.map { it.day })
    }

    @Test fun listFiltersAndNests() {
        val rows = listOf(
            row("parent", parentUid = null),
            row("child", parentUid = "parent"),
            row("done", done = true, completedAt = 100L),
            row("other-list", listUrl = "other")
        )

        val sections = TaskViews.list(rows, "l", showDone = true)
        assertEquals(2, sections.size)
        assertEquals(SectionKind.LIST, sections[0].kind)
        assertEquals(listOf("parent", "child"), sections[0].tasks.map { it.summary })
        assertEquals(SectionKind.DONE, sections[1].kind)
        assertEquals(listOf("done"), sections[1].tasks.map { it.summary })

        val noDone = TaskViews.list(rows, "l", showDone = false)
        assertEquals(1, noDone.size)
        assertEquals(SectionKind.LIST, noDone[0].kind)
    }

    @Test fun allByListGroupsByVisibleLists() {
        val lists = listOf(
            TaskList(url = "l1", name = "List 1", color = null, writable = true, shared = false, owner = null, syncToken = null, position = 0, visible = true),
            TaskList(url = "l2", name = "List 2", color = null, writable = true, shared = false, owner = null, syncToken = null, position = 1, visible = false),
            TaskList(url = "l3", name = "List 3", color = null, writable = true, shared = false, owner = null, syncToken = null, position = 2, visible = true)
        )
        val rows = listOf(
            row("t1", listUrl = "l1"),
            row("t2", listUrl = "l2"),
            row("t3", listUrl = "l3"),
            row("t4", listUrl = "l1", done = true)
        )

        val sections = TaskViews.allByList(rows, lists)
        assertEquals(2, sections.size)
        assertEquals("List 1", sections[0].title)
        assertEquals(listOf("t1"), sections[0].tasks.map { it.summary })
        assertEquals("List 3", sections[1].title)
        assertEquals(listOf("t3"), sections[1].tasks.map { it.summary })
    }

    @Test fun noDateFiltersCorrectly() {
        val rows = listOf(
            row("no-date", start = null, due = null),
            row("with-date", start = t),
            row("done-no-date", start = null, due = null, done = true)
        )
        val sections = TaskViews.noDate(rows)
        assertEquals(1, sections.size)
        assertEquals(SectionKind.NODATE, sections[0].kind)
        assertEquals(listOf("no-date"), sections[0].tasks.map { it.summary })
    }

    @Test fun doneFiltersAndLimits() {
        val rows = listOf(
            row("done1", done = true, completedAt = 100L),
            row("done2", done = true, completedAt = 200L),
            row("open", done = false)
        )
        val sections = TaskViews.done(rows)
        assertEquals(1, sections.size)
        assertEquals(SectionKind.DONE, sections[0].kind)
        assertEquals(listOf("done2", "done1"), sections[0].tasks.map { it.summary })

        val many = (1..301).map { row("d$it", done = true, completedAt = it.toLong()) }
        assertEquals(300, TaskViews.done(many)[0].tasks.size)
    }

    @Test fun nestOrdersChildrenAfterParents() {
        val rows = listOf(
            row("child2", parentUid = "parent2"),
            row("parent1", parentUid = null),
            row("parent2", parentUid = null),
            row("child1", parentUid = "parent1"),
            row("orphan", parentUid = "unknown")
        )
        val nested = TaskViews.nest(rows)
        assertEquals(listOf("parent1", "child1", "parent2", "child2", "orphan"), nested.map { it.summary })
    }

    @Test fun depthCalculatesCorrectly() {
        val rows = listOf(
            row("root", parentUid = null),
            row("child", parentUid = "root"),
            row("grandchild", parentUid = "child"),
            row("orphan", parentUid = "unknown")
        )
        val byUid = rows.associateBy { it.uid }

        assertEquals(0, TaskViews.depth(byUid["root"]!!, byUid))
        assertEquals(1, TaskViews.depth(byUid["child"]!!, byUid))
        assertEquals(2, TaskViews.depth(byUid["grandchild"]!!, byUid))
        assertEquals(0, TaskViews.depth(byUid["orphan"]!!, byUid))
    }

    @Test fun countsCalculatesCorrectly() {
        val rows = listOf(
            row("today1", listUrl = "l1", start = t, due = t),
            row("today2", listUrl = "l1", start = t, due = t),
            row("list1", listUrl = "l1"),
            row("list2", listUrl = "l2"),
            row("done", listUrl = "l1", done = true)
        )
        val counts = TaskViews.counts(rows, today, horizon = 14)
        assertEquals(2, counts["today"])
        assertEquals(3, counts["l1"])
        assertEquals(1, counts["l2"])
    }

    // ------------------------------------------------------------ Onglet « À venir » du widget (TAC-08)

    @Test fun nextDaysStartsTomorrowAndStopsAfterThreeDays() {
        val rows = listOf(
            row("en-retard", due = t - 1), row("aujourdhui", start = t, due = t), row("datee-hier", start = t - 1, due = t - 1),
            row("j3", due = t + 3), row("demain", start = t + 1, due = t + 1), row("j4", due = t + 4),
            row("periode", start = t - 2, due = t + 2), row("faite", due = t + 1, done = true), row("sans-date"),
        )
        val s = TaskViews.nextDays(rows, today)
        assertEquals(listOf(1L, 2L, 3L), s.map { it.day!!.toEpochDay() - t })
        assertEquals(listOf("demain", "periode", "j3"), s.flatMap { it.tasks }.map { it.summary })
    }

    @Test fun nextDaysSkipsEmptyDays() {
        assertEquals(listOf(today.plusDays(3)), TaskViews.nextDays(listOf(row("a", due = t + 3)), today).map { it.day })
        assertEquals(emptyList<LocalDate?>(), TaskViews.nextDays(listOf(row("a", due = t)), today).map { it.day })
    }

    // ------------------------------------------------------------ Recherche et étiquettes (TAC-09, TAC-10)

    private val lists = listOf("maison", "travail").mapIndexed { i, u -> TaskList(u, u.replaceFirstChar { it.uppercase() }, null, true, false, null, null, i, visible = i == 0) }

    @Test fun searchLooksInTitleNotesAndTagsWithoutAccents() {
        val rows = listOf(
            row("Préparer la fête", "maison"), row("Appeler Zoé", "travail", notes = "Pour la FÊTE de vendredi"),
            row("Ballons", "maison", done = true, tags = listOf("fête")), row("Autre", "maison"),
        )
        val s = TaskViews.search(rows, lists, " fete ")
        assertEquals(listOf("Maison", "Travail"), s.map { it.title })
        // Les terminées sont trouvées aussi, après les autres.
        assertEquals(listOf("Préparer la fête", "Ballons"), s[0].tasks.map { it.summary })
        assertEquals(listOf("Appeler Zoé"), s[1].tasks.map { it.summary })
        assertEquals(1, TaskViews.search(rows, lists, "vend zoe").sumOf { it.tasks.size })
        assertEquals(0, TaskViews.search(rows, lists, "  ").size)
        assertEquals(0, TaskViews.search(rows, lists, "zzz").size)
    }

    @Test fun tagShowsAllItsOpenTasks() {
        val rows = listOf(
            row("a", "maison", tags = listOf("Courses", "urgent")), row("b", "travail", tags = listOf("courses")),
            row("c", "maison", tags = listOf("Courses"), done = true), row("d", "maison", tags = listOf("Courses longues")),
        )
        assertEquals(listOf("a", "b"), TaskViews.tag(rows, lists, "Courses").flatMap { it.tasks }.map { it.summary })
    }
}
