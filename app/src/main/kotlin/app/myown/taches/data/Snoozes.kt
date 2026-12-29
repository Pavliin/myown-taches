package app.myown.taches.data

import android.content.Context
import java.time.LocalTime
import java.time.ZonedDateTime

/** Report d'un rappel depuis sa notification. */
enum class SnoozeDelay {
    HOUR, TOMORROW;

    fun from(now: ZonedDateTime): ZonedDateTime = when (this) {
        HOUR -> now.plusHours(1)
        TOMORROW -> now.toLocalDate().plusDays(1).atTime(LocalTime.of(9, 0)).atZone(now.zone)
    }
}

/**
 * Rappels reportés, gardés sur le téléphone seulement : ni la tâche ni son échéance ne changent.
 * Ils survivent à un redémarrage, et disparaissent une fois affichés ou la tâche terminée.
 */
class Snoozes(context: Context) {
    private val p = context.getSharedPreferences("snoozes", Context.MODE_PRIVATE)

    data class Snooze(val id: String, val atMillis: Long, val href: String)

    fun all(): List<Snooze> = p.all.mapNotNull { (id, v) ->
        val (at, href) = (v as? String)?.split('|', limit = 2)?.takeIf { it.size == 2 } ?: return@mapNotNull null
        Snooze(id, at.toLongOrNull() ?: return@mapNotNull null, href)
    }

    /** [reminderId] peut être celui d'un rappel déjà reporté : le nouveau report remplace l'ancien. */
    fun add(reminderId: String, atMillis: Long, href: String) =
        p.edit().putString(reminderId.removeSuffix(SUFFIX) + SUFFIX, "$atMillis|$href").apply()

    /** Le rappel [id] vient de s'afficher. Sans effet pour un rappel ordinaire. */
    fun shown(id: String) { if (p.contains(id)) p.edit().remove(id).apply() }

    fun clear(href: String) = remove(all().filter { it.href == href })
    fun remove(list: List<Snooze>) { if (list.isNotEmpty()) p.edit().apply { list.forEach { remove(it.id) } }.apply() }
    fun clearAll() = p.edit().clear().apply()

    private companion object { const val SUFFIX = "~report" }
}
