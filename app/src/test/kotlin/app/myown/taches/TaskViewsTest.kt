package app.myown.taches

import app.myown.taches.data.SectionKind
import app.myown.taches.data.TaskRow
import app.myown.taches.data.TaskViews
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TaskViewsTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val t = today.toEpochDay()

    private fun row(name: String, start: Long? = null, due: Long? = null, done: Boolean = false) = TaskRow(
        href = name, listUrl = "l", uid = name, etag = null, ics = "", baseIcs = null, summary = name, description = null,
        startDay = start, startMinute = null, dueDay = due, dueMinute = null, completed = done, completedAt = null,
        priority = 0, parentUid = null, categories = "", recurring = false, hasAlarm = false, created = null, pending = 0,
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
}
