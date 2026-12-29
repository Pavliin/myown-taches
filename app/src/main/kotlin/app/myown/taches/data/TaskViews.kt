package app.myown.taches.data

import androidx.annotation.StringRes
import app.myown.taches.R
import app.myown.core.ical.TaskTiming
import java.time.LocalDate

/** Les vues de l'appli. */
sealed class View {
    data object Today : View()
    data object Upcoming : View()
    data object All : View()
    data object NoDate : View()
    data object Done : View()
    data class List(val url: String) : View()
    data class Tag(val name: String) : View()
}

enum class SectionKind { OVERDUE, TODAY, DEADLINES, DAY, LIST, NODATE, DONE }

/**
 * [title] : nom d'une liste, tel quel. [titleRes] : titre traduit par l'écran (le nombre de tâches
 * en paramètre) ; la logique reste ainsi testable sans Android.
 */
data class Section(
    val kind: SectionKind, val title: String, val tasks: kotlin.collections.List<TaskRow>,
    val day: LocalDate? = null, val listUrl: String? = null, @param:StringRes val titleRes: Int? = null,
)

/**
 * Règles d'affichage, indépendantes d'Android (testées en JVM).
 *
 * « Aujourd'hui » =
 *  - **En retard** : échéance (DUE) passée ;
 *  - **Aujourd'hui** : tâches *datées* (DTSTART) dont le jour est arrivé ;
 *  - **Échéances** : tâches *à faire avant* (DUE seul) dans l'horizon choisi, et périodes commencées,
 *    triées par urgence.
 * Une tâche datée dans 3 jours n'apparaît pas ; une échéance dans 3 jours, si.
 */
object TaskViews {

    private val byUrgency = compareBy<TaskRow>(
        { it.dueDay ?: it.startDay ?: Long.MAX_VALUE },
        { it.dueMinute ?: it.startMinute ?: Int.MAX_VALUE },
        { if (it.priority == 0) 10 else it.priority },
        { it.created ?: Long.MAX_VALUE },
    )

    private val byDate = compareBy<TaskRow>(
        { it.startDay ?: it.dueDay ?: Long.MAX_VALUE },
        { it.startMinute ?: it.dueMinute ?: Int.MAX_VALUE },
        { if (it.priority == 0) 10 else it.priority },
        { it.created ?: Long.MAX_VALUE },
    )

    fun today(all: kotlin.collections.List<TaskRow>, today: LocalDate, horizonDays: Int?): kotlin.collections.List<Section> {
        val t = today.toEpochDay()
        val open = all.filter { !it.completed }
        val overdue = open.filter { it.dueDay != null && it.dueDay < t }
        val rest = open - overdue.toSet()
        val dated = rest.filter { it.timing == TaskTiming.DATE && it.startDay!! <= t }
        val deadlines = rest.filter {
            (it.timing == TaskTiming.DEADLINE && (horizonDays == null || it.dueDay!! <= t + horizonDays)) ||
                (it.timing == TaskTiming.RANGE && it.startDay!! <= t)
        }
        return listOfNotNull(
            overdue.takeIf { it.isNotEmpty() }?.let { Section(SectionKind.OVERDUE, "", it.sortedWith(byUrgency), titleRes = R.string.overdue) },
            dated.takeIf { it.isNotEmpty() }?.let { Section(SectionKind.TODAY, "", it.sortedWith(byDate), titleRes = R.string.today) },
            deadlines.takeIf { it.isNotEmpty() }?.let { Section(SectionKind.DEADLINES, "", it.sortedWith(byUrgency), titleRes = R.string.deadlines) },
        )
    }

    /** Les 30 prochains jours, jour par jour (tâches datées à leur date, échéances à leur échéance). */
    fun upcoming(all: kotlin.collections.List<TaskRow>, today: LocalDate, days: Int = 30): kotlin.collections.List<Section> {
        val t = today.toEpochDay()
        val open = all.filter { !it.completed }
        val overdue = open.filter { it.dueDay != null && it.dueDay < t }
        val byDay = (open - overdue.toSet()).mapNotNull { r ->
            val d = when (r.timing) {
                TaskTiming.DATE -> maxOf(r.startDay!!, t)
                TaskTiming.DEADLINE, TaskTiming.RANGE -> r.dueDay
                TaskTiming.NONE -> null
            }
            if (d == null || d > t + days) null else d to r
        }.groupBy({ it.first }, { it.second })
        val sections = byDay.toSortedMap().map { (d, rows) ->
            val date = LocalDate.ofEpochDay(d)
            Section(SectionKind.DAY, "", rows.sortedWith(byDate), day = date)
        }
        return listOfNotNull(overdue.takeIf { it.isNotEmpty() }?.let { Section(SectionKind.OVERDUE, "", it.sortedWith(byUrgency), titleRes = R.string.overdue) }) + sections
    }

    /** Les [days] jours après aujourd'hui, « Demain » en premier : ni les retards, ni le jour même. */
    fun nextDays(all: kotlin.collections.List<TaskRow>, today: LocalDate, days: Int = 3): kotlin.collections.List<Section> =
        upcoming(all, today, days).filter { it.day != null && it.day > today }

    /** Les tâches ouvertes d'une étiquette, liste par liste, listes masquées comprises. */
    fun tag(all: kotlin.collections.List<TaskRow>, lists: kotlin.collections.List<TaskList>, tag: String): kotlin.collections.List<Section> {
        val key = tag.folded()
        return byList(all.filter { r -> !r.completed && r.tags.any { it.folded() == key } }.sortedWith(byDate), lists)
    }

    /**
     * Les tâches dont le titre, les notes ou les étiquettes contiennent tous les mots de [query], sans
     * tenir compte des accents ni des majuscules. Liste par liste, les terminées à la fin.
     */
    fun search(all: kotlin.collections.List<TaskRow>, lists: kotlin.collections.List<TaskList>, query: String): kotlin.collections.List<Section> {
        val words = query.folded().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val found = all.filter { r ->
            val text = (listOfNotNull(r.summary, r.description) + r.tags).joinToString("\n").folded()
            words.all { it in text }
        }
        return byList(found.sortedWith(compareBy<TaskRow> { it.completed }.then(byDate)), lists)
    }

    private fun byList(rows: kotlin.collections.List<TaskRow>, lists: kotlin.collections.List<TaskList>) =
        rows.groupBy { it.listUrl }.let { g -> lists.mapNotNull { l -> g[l.url]?.let { Section(SectionKind.LIST, l.name, it, listUrl = l.url) } } }

    /** Une liste : tâches ouvertes (parents puis sous-tâches), puis terminées. */
    fun list(all: kotlin.collections.List<TaskRow>, listUrl: String, showDone: Boolean): kotlin.collections.List<Section> {
        val mine = all.filter { it.listUrl == listUrl }
        val open = nest(mine.filter { !it.completed }.sortedWith(byDate))
        val done = mine.filter { it.completed }.sortedByDescending { it.completedAt ?: 0 }
        return listOfNotNull(
            Section(SectionKind.LIST, "", open, listUrl = listUrl),
            done.takeIf { showDone && it.isNotEmpty() }?.let { Section(SectionKind.DONE, "", it, titleRes = R.string.completed_x) },
        )
    }

    fun allByList(all: kotlin.collections.List<TaskRow>, lists: kotlin.collections.List<TaskList>): kotlin.collections.List<Section> =
        lists.filter { it.visible }.mapNotNull { l ->
            val rows = nest(all.filter { it.listUrl == l.url && !it.completed }.sortedWith(byDate))
            if (rows.isEmpty()) null else Section(SectionKind.LIST, l.name, rows, listUrl = l.url)
        }

    fun noDate(all: kotlin.collections.List<TaskRow>) = listOf(
        Section(SectionKind.NODATE, "", nest(all.filter { !it.completed && it.timing == TaskTiming.NONE }.sortedWith(byDate))),
    )

    fun done(all: kotlin.collections.List<TaskRow>) = listOf(
        Section(SectionKind.DONE, "", all.filter { it.completed }.sortedByDescending { it.completedAt ?: 0 }.take(300)),
    )

    /** Place chaque sous-tâche juste après son parent (si le parent est dans la liste). */
    fun nest(rows: kotlin.collections.List<TaskRow>): kotlin.collections.List<TaskRow> {
        val uids = rows.map { it.uid }.toSet()
        val children = rows.filter { it.parentUid != null && it.parentUid in uids }.groupBy { it.parentUid }
        val out = mutableListOf<TaskRow>()
        fun add(r: TaskRow, depth: Int) {
            out += r
            if (depth < 4) children[r.uid].orEmpty().forEach { add(it, depth + 1) }
        }
        rows.filter { it.parentUid == null || it.parentUid !in uids }.forEach { add(it, 0) }
        return out
    }

    fun depth(row: TaskRow, byUid: Map<String, TaskRow>): Int {
        var d = 0
        var p = row.parentUid
        while (p != null && d < 4) {
            val parent = byUid[p] ?: break
            d++
            p = parent.parentUid
        }
        return d
    }

    fun counts(all: kotlin.collections.List<TaskRow>, today: LocalDate, horizon: Int?): Map<String, Int> {
        val m = mutableMapOf<String, Int>()
        m["today"] = today(all, today, horizon).sumOf { it.tasks.size }
        all.filter { !it.completed }.groupBy { it.listUrl }.forEach { (k, v) -> m[k] = v.size }
        return m
    }
}

private val ACCENTS = Regex("\\p{Mn}+")

/** Sans accents ni majuscules, pour comparer. */
internal fun String.folded(): String = java.text.Normalizer.normalize(lowercase(), java.text.Normalizer.Form.NFD).replace(ACCENTS, "")
