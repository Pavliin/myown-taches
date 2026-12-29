package app.myown.taches

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ouvertures de l'appli : rappel, raccourci, partage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LaunchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun shared(subject: String?, text: String?) = Launch.of(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text))

    @Test fun sharedPageGivesTitleAndLink() {
        assertEquals(Launch.New(QuickDraft("Recette de crêpes", "https://exemple.org/crepes?a=1")), shared("Recette de crêpes", "https://exemple.org/crepes?a=1"))
        // Certaines applis mettent le titre dans le texte.
        assertEquals(Launch.New(QuickDraft("Recette de crêpes", "https://exemple.org/crepes")), shared(null, "Recette de crêpes https://exemple.org/crepes"))
    }

    @Test fun sharedLinkAloneUsesTheSiteName() =
        assertEquals(Launch.New(QuickDraft("exemple.org", "https://exemple.org/a/b")), shared(null, "https://exemple.org/a/b"))

    @Test fun sharedTextAlone() {
        assertEquals(Launch.New(QuickDraft("Acheter du pain")), shared(null, " Acheter du pain\n"))
        // Plusieurs lignes : la première fait le titre, tout reste dans les notes.
        assertEquals(Launch.New(QuickDraft("Courses", "Courses\npain\nlait")), shared(null, "Courses\npain\nlait"))
    }

    @Test fun longSharedTextIsCutInTheTitleOnly() {
        val text = "mot ".repeat(100).trim()
        val draft = (shared(null, text) as Launch.New).draft
        assertTrue(draft.text.length <= 121 && draft.text.endsWith("…"))
        assertEquals(text, draft.notes)
    }

    @Test fun emptyShareAndPlainOpeningDoNothingSpecial() {
        assertNull(shared(null, " "))
        assertNull(Launch.of(Intent(Intent.ACTION_MAIN)))
    }

    @Test fun shortcutAndReminder() {
        assertEquals(Launch.New(), Launch.of(Launch.newTask(context)))
        assertEquals(Launch.Open("https://x/a.ics"), Launch.of(Launch.open(context, "https://x/a.ics")))
        assertNull(Launch.of(Launch.open(context, null)))
    }
}
