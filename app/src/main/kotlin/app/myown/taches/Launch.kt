package app.myown.taches

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.myown.taches.ui.MainActivity

/** Saisie rapide à ouvrir : [text] dans le champ, [notes] ajoutées à la tâche. Rien n'est enregistré avant validation. */
data class QuickDraft(val text: String = "", val notes: String = "") : java.io.Serializable

/** Ce que l'appli doit montrer à l'ouverture : depuis un rappel, un raccourci, la tuile ou un partage. */
sealed class Launch {
    data class Open(val href: String) : Launch()
    data class New(val draft: QuickDraft = QuickDraft()) : Launch()

    companion object {
        const val NEW_TASK = "app.myown.taches.action.NEW_TASK"
        private const val EXTRA_TASK = "task"

        fun newTask(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(NEW_TASK)

        /** [href] null : ouvre simplement l'appli. L'adresse rend l'intention unique, une par tâche. */
        fun open(context: Context, href: String?): Intent = Intent(context, MainActivity::class.java).apply {
            if (href != null) putExtra(EXTRA_TASK, href).setData(Uri.fromParts("myown-tache", href, null))
        }

        fun of(intent: Intent): Launch? = when (intent.action) {
            NEW_TASK -> New()
            Intent.ACTION_SEND -> sharedDraft(intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString(), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())?.let(::New)
            else -> intent.getStringExtra(EXTRA_TASK)?.let(::Open)
        }
    }
}

private val LINK = Regex("""https?://\S+""")
private const val MAX_TITLE = 120

/**
 * Titre et notes d'une tâche à partir d'un partage. Le titre vient de l'objet (titre de la page dans
 * un navigateur), sinon du texte ; les liens et le reste du texte vont dans les notes.
 */
internal fun sharedDraft(subject: String?, text: String?): QuickDraft? {
    val body = text?.trim().orEmpty()
    val links = LINK.findAll(body).map { it.value }.distinct().toList()
    val words = links.fold(body) { t, l -> t.replace(l, " ") }.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val title = subject?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null } ?: words.firstOrNull()
        ?: return links.firstOrNull()?.let { QuickDraft(Uri.parse(it).host ?: it, body) }
    // Texte d'une ligne, déjà en entier dans le titre : inutile de le répéter dans les notes.
    val rest = if (words.isEmpty() || (words.size == 1 && words[0] == title && title.length <= MAX_TITLE)) links.joinToString("\n") else body
    return QuickDraft(if (title.length <= MAX_TITLE) title else title.take(MAX_TITLE).substringBeforeLast(' ') + "…", rest)
}
